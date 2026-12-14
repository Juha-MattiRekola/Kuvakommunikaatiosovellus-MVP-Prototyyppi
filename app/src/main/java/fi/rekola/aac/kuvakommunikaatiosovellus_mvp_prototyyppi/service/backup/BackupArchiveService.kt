package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.backup

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.SettingsDataStore
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.BackupRepository
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class BackupArchiveService(
    private val repository: BackupRepository,
    private val settings: SettingsDataStore,
    private val storage: MediaStorageManager,
    private val workDirectory: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutex = Mutex()

    suspend fun exportArchive(output: OutputStream) = withContext(dispatcher) {
        mutex.withLock {
            try {
                val data = BackupJson.validate(repository.exportContents())
                val currentSettings = settings.settings.first()
                val dataJson = BackupJson.encode(data).toByteArray(Charsets.UTF_8)
                val settingsJson = BackupJson.encodeSettings(currentSettings).toByteArray(Charsets.UTF_8)
                BackupJson.decodeSettings(settingsJson.toString(Charsets.UTF_8))
                require(dataJson.size <= MAX_JSON_BYTES && settingsJson.size <= MAX_JSON_BYTES &&
                    data.mediaPaths.size + 2 <= MAX_ENTRIES) { "Varmuuskopio on liian suuri." }
                var total = dataJson.size.toLong() + settingsJson.size
                data.mediaPaths.forEach {
                    val file = storage.resolve(it)
                    if (!file.isFile || file.length() == 0L) throw IOException("Varmuuskopiosta puuttuisi mediatiedosto.")
                    total += file.length()
                    require(total <= MAX_BYTES) { "Varmuuskopio on liian suuri." }
                }
                ZipOutputStream(LimitedOutputStream(output).buffered()).use { zip ->
                    fun write(name: String, action: () -> Unit) {
                        zip.putNextEntry(ZipEntry(name))
                        action()
                        zip.closeEntry()
                    }
                    write(DATA) { zip.write(dataJson) }
                    write(SETTINGS) { zip.write(settingsJson) }
                    data.mediaPaths.sorted().forEach { path ->
                        write(path) { storage.resolve(path).inputStream().use { it.copyTo(zip) } }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                throw IOException("Varmuuskopion luominen epäonnistui. Tarkista tiedostot ja tallennustila.", error)
            }
        }
    }

    suspend fun restoreArchive(input: InputStream) = withContext(dispatcher) {
        mutex.withLock {
            if (!workDirectory.isDirectory && !workDirectory.mkdirs()) {
                throw IOException("Palautukselle ei voitu varata tallennustilaa.")
            }
            val stage = File(workDirectory, "restore_${UUID.randomUUID()}")
            if (!stage.mkdir()) throw IOException("Palautuksen työkansiota ei voitu luoda.")
            val createdPaths = mutableSetOf<String>()
            var committed = false
            try {
                val archive = File(stage, "source.zip")
                input.use { source ->
                    archive.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var size = 0L
                        while (true) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            size += count
                            require(size <= MAX_BYTES) { "Varmuuskopio on liian suuri." }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val entryCount = ZipFile(archive).use { it.size() }
                require(entryCount in 2..MAX_ENTRIES) { "Varmuuskopio on puutteellinen tai liian suuri." }
                val entries = archive.inputStream().use { extract(it, stage) }
                val data = BackupJson.decode(required(entries, DATA).readText(Charsets.UTF_8))
                val restoredSettings = BackupJson.decodeSettings(required(entries, SETTINGS).readText(Charsets.UTF_8))
                data.mediaPaths.forEach { path ->
                    storage.resolve(path)
                    require(required(entries, path).length() > 0) { "Varmuuskopion mediatiedosto on tyhjä." }
                }
                val paths = data.mediaPaths.associateWith { path ->
                    val target = "${path.substringBefore('/')}/restore_${UUID.randomUUID()}/${path.substringAfterLast('/')}"
                    val file = storage.resolve(target)
                    check(file.parentFile?.mkdirs() == true) { "Mediakansiota ei voitu luoda." }
                    createdPaths += target
                    required(entries, path).inputStream().use { source ->
                        file.outputStream().use { destination -> source.copyTo(destination) }
                    }
                    target
                }
                val previousSettings = settings.settings.first()
                val previousPracticeCounts = settings.practiceCountsSnapshot()
                if (!stage.deleteRecursively()) throw IOException("Palautuksen väliaikaistiedostoja ei voitu poistaa.")
                // Room ja DataStore eivät jaa transaktiota. Säilytä vanha media ja peru
                // asetukset, jos tietokannan transaktio (myös commit) epäonnistuu.
                withContext(NonCancellable) {
                    var settingsAttempted = false
                    try {
                        repository.replaceContents(data.mapMedia(paths)) {
                            settingsAttempted = true
                            settings.restoreSettings(restoredSettings)
                        }
                        committed = true
                    } catch (error: Exception) {
                        if (settingsAttempted) {
                            try {
                                settings.restoreSettings(previousSettings, previousPracticeCounts)
                            } catch (rollback: Exception) {
                                error.addSuppressed(rollback)
                                throw IOException("Palautus keskeytyi. Asetusten palauttaminen epäonnistui. Tarkista tallennustila.", error)
                            }
                        }
                        throw error
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                throw IOException(
                    "Varmuuskopiota ei voitu palauttaa. Tiedosto on puutteellinen tai virheellinen, " +
                        "tai tallennustila ei riitä. Nykyiset kansiot ja kortit säilytettiin.", error,
                )
            } finally {
                if (!committed) storage.deleteFiles(createdPaths)
                // Vain tämän kutsun luoma, yksilöity työkansio poistetaan.
                if (stage.exists() && !stage.deleteRecursively()) throw IOException("Palautuksen väliaikaistiedostoja ei voitu poistaa.")
            }
        }
    }

    private fun required(entries: Map<String, File>, name: String): File =
        entries[name] ?: throw IOException("Varmuuskopiosta puuttuu tiedosto: $name")

    private fun extract(input: InputStream, stage: File): Map<String, File> {
        val entries = linkedMapOf<String, File>()
        val seen = mutableSetOf<String>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                val clean = if (entry.isDirectory) name.removeSuffix("/") else name
                require(seen.add(clean) && seen.size <= MAX_ENTRIES) { "Arkistossa on liikaa tai toistuvia tiedostoja." }
                val parts = clean.split('/')
                require(parts.none { it.isBlank() || it == "." || it == ".." } &&
                    clean.none { it == '\\' || it == ':' || it == '\u0000' }) { "Arkiston tiedostopolku ei ole turvallinen." }
                if (entry.isDirectory) {
                    require(parts.first() in setOf("images", "audio"))
                    require(zip.read() == -1) { "Arkiston kansiomerkintä sisältää tiedoston." }
                    zip.closeEntry()
                    continue
                }
                require(name == DATA || name == SETTINGS || (parts.size >= 2 && parts.first() in setOf("images", "audio"))) {
                    "Arkistossa on tuntematon tiedosto."
                }
                val file = File(stage, name)
                require(file.canonicalFile.toPath().startsWith(stage.canonicalFile.toPath()))
                val parent = checkNotNull(file.parentFile)
                if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Työkansiota ei voitu luoda.")
                var size = 0L
                file.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        size += read
                        total += read
                        require(total <= MAX_BYTES && (name != DATA && name != SETTINGS || size <= MAX_JSON_BYTES)) {
                            "Varmuuskopio on liian suuri."
                        }
                        output.write(buffer, 0, read)
                    }
                }
                entries[name] = file
                zip.closeEntry()
            }
        }
        return entries
    }

    private companion object {
        const val DATA = "backup_data.json"
        const val SETTINGS = "settings.json"
        const val MAX_ENTRIES = 20_000
        const val MAX_BYTES = 512L * 1024 * 1024
        const val MAX_JSON_BYTES = 16L * 1024 * 1024
    }

    private class LimitedOutputStream(output: OutputStream) : FilterOutputStream(output) {
        private var size = 0L
        override fun write(value: Int) {
            checkSize(1)
            out.write(value)
        }
        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            checkSize(length)
            out.write(bytes, offset, length)
        }
        private fun checkSize(length: Int) {
            size += length
            if (size > MAX_BYTES) throw IOException("Varmuuskopio on liian suuri.")
        }
    }
}
