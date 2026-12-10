package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Roomiin tallennetaan vain palautettu suhteellinen polku, ei File.absolutePath-arvoa.
 * Tiedosto-operaatiot tehdään IO-säikeessä; File-konstruktori mahdollistaa tavalliset JVM-testit.
 */
class MediaStorageManager(filesDir: File) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val root = filesDir.canonicalFile

    fun resolve(relativePath: String): File {
        val parts = relativePath.split('/')
        require(parts.size >= 2 && parts.first() in setOf("images", "audio") &&
            parts.none { it.isBlank() || it == "." || it == ".." } &&
            relativePath.none { it == '\\' || it == ':' || it == '\u0000' }) {
            "Mediatiedoston polun on oltava suhteellinen images- tai audio-polku."
        }
        val file = File(root, relativePath).absoluteFile
        require(file.canonicalFile == file && file.toPath().startsWith(root.toPath())) {
            "Mediatiedoston polku ei saa kulkea linkin kautta tai tallennustilan ulkopuolelle."
        }
        return file
    }

    /** Varaa uniikin tyhjän tiedoston; peruuntunut nauhoitus on poistettava delete-kutsulla. */
    fun createAudioPath(): String = createPath("audio", "rec", "m4a")

    suspend fun copyImage(uri: Uri, resolver: ContentResolver): String = withContext(Dispatchers.IO) {
        val extension = when (resolver.getType(uri)) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/heic" -> "heic"
            "image/heif" -> "heif"
            "image/avif" -> "avif"
            else -> throw IOException("Kuvan tiedostomuotoa ei tueta.")
        }
        val input = resolver.openInputStream(uri) ?: throw IOException("Kuvaa ei voi avata.")
        input.use { copyImage(it, extension) }
    }

    /** Kopioi tavut sellaisinaan, joten päätteen on vastattava lähteen tiedostomuotoa. Ei sulje lähdettä. */
    fun copyImage(source: InputStream, extension: String): String {
        require(extension in setOf("jpg", "png", "webp", "gif", "heic", "heif", "avif")) {
            "Kuvan tiedostomuotoa ei tueta."
        }
        val path = createPath("images", "img", extension)
        var completed = false
        try {
            val size = resolve(path).outputStream().use { source.copyTo(it) }
            if (size == 0L) throw IOException("Kuvatiedosto on tyhjä.")
            completed = true
            return path
        } finally {
            if (!completed) delete(path)
        }
    }

    /** Puuttuva tiedosto palauttaa false; hakemistot ja virheelliset polut hylätään. */
    fun delete(relativePath: String): Boolean {
        val file = resolve(relativePath)
        if (!file.exists()) return false
        require(file.isFile) { "Vain yksittäisen mediatiedoston voi poistaa." }
        if (!file.delete()) throw IOException("Mediatiedostoa ei voitu poistaa: $relativePath")
        return true
    }

    /** Syötä vain repositoryn poistotoiminnon palauttamat, enää viittaamattomat polut. */
    fun deleteFiles(relativePaths: Collection<String>) {
        relativePaths.forEach { resolve(it) }
        relativePaths.toSet().forEach { delete(it) }
    }

    private fun createPath(directory: String, prefix: String, extension: String): String {
        val path = "$directory/${prefix}_${UUID.randomUUID()}.$extension"
        val file = resolve(path)
        val parent = file.parentFile ?: throw IOException("Mediakansiota ei löydy.")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Mediakansiota ei voitu luoda.")
        if (!file.createNewFile()) throw IOException("Mediatiedostoa ei voitu luoda.")
        return path
    }
}
