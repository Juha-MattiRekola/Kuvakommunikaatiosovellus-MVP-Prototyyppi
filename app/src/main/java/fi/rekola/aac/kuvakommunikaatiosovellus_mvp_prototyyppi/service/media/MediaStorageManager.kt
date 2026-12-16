package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.UncheckedIOException
import java.util.UUID
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Roomiin tallennetaan vain palautettu suhteellinen polku, ei File.absolutePath-arvoa.
 * Tiedosto-operaatiot tehdään IO-säikeessä; File-konstruktori mahdollistaa tavalliset JVM-testit.
 */
class MediaStorageManager(filesDir: File, private val imageReader: (File) -> Boolean = ::hasImageBounds) {
    constructor(context: Context) : this(context.applicationContext.filesDir)

    private val root = filesDir.canonicalFile

    fun listImages(isReadableImage: (File) -> Boolean = imageReader): List<String> {
        val directory = File(root, "images")
        if (!directory.exists()) return emptyList()
        require(directory.canonicalFile == directory && !Files.isSymbolicLink(directory.toPath())) {
            "Kuvakirjaston polku ei ole turvallinen."
        }

        try {
            Files.walk(directory.toPath()).use { paths ->
                return paths.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }
                    .map { it.toFile() }
                    .filter { it.length() > 0 && it.extension.lowercase() in IMAGE_EXTENSIONS }
                    .filter { it.canonicalFile == it.absoluteFile && isReadableImage(it) }
                    .map { root.toPath().relativize(it.toPath()).toString().replace('\\', '/') }
                    .sorted().toArray().map { it.toString() }.distinct()
            }
        } catch (error: UncheckedIOException) {
            throw IOException("Kuvakirjastoa ei voitu lukea.", error.cause)
        }
    }

    internal fun isLibraryImage(path: String, file: File): Boolean =
        path.startsWith("images/") && path.substringAfterLast('.').lowercase() in IMAGE_EXTENSIONS &&
            file.isFile && file.length() > 0 && imageReader(file)

    fun deleteLibraryImages(paths: Set<String>) {
        require(paths.isNotEmpty() && paths.all { it.startsWith("images/") }) { "Valitse kirjaston kuvat." }
        paths.forEach { path ->
            val file = resolve(path)
            require(!file.exists() || file.isFile && file.extension.lowercase() in IMAGE_EXTENSIONS) {
                "Vain kirjaston kuvatiedoston voi poistaa."
            }
        }
        deleteFiles(paths)
    }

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

    /**
     * Kiertää kuvan 90° myötäpäivään ja tallentaa sen uuteen tiedostoon. Alkuperäinen säilyy, jotta
     * muokkauserän peruutus toimii. EXIF-suunta otetaan huomioon, joten tulos vastaa näkyvää kuvaa.
     */
    suspend fun rotateImageClockwise(relativePath: String, symbolBitmap: Bitmap? = null): String = withContext(Dispatchers.IO) {
        val extension = relativePath.substringAfterLast('.', "").lowercase()
        val decoded = if (relativePath.startsWith("icon:")) {
            requireNotNull(symbolBitmap) { "Symbolin kuva puuttuu." }
        } else {
            val source = resolve(relativePath)
            if (!source.isFile) throw IOException("Kuvaa ei löydy.")
            decodeUpright(source) ?: throw IOException("Kuvaa ei voitu lukea.")
        }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height,
            Matrix().apply { postRotate(90f) }, true)
        if (rotated !== decoded) decoded.recycle()
        val png = symbolBitmap != null || extension in setOf("png", "webp", "gif")
        try {
            val path = createPath("images", "img", if (png) "png" else "jpg")
            var completed = false
            try {
                resolve(path).outputStream().use { output ->
                    val ok = if (png) rotated.compress(Bitmap.CompressFormat.PNG, 100, output)
                        else rotated.compress(Bitmap.CompressFormat.JPEG, 92, output)
                    if (!ok) throw IOException("Käännettyä kuvaa ei voitu tallentaa.")
                }
                completed = true
                path
            } finally {
                if (!completed) delete(path)
            }
        } finally {
            rotated.recycle()
        }
    }

    /** Sama EXIF-oikaisu kierrolle ja tunnistukselle. Kutsuja vapauttaa oman kuvakopionsa. */
    internal fun decodeUpright(file: File, maxSide: Int = MAX_ROTATE_SIDE): Bitmap? {
        require(maxSide > 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > maxSide) decoder.setTargetSampleSize((longest - 1) / maxSide + 1)
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        val matrix = Matrix()
        // API 26:n EXIF-lukija ei tue kaikkia BitmapFactoryn kuvamuotoja. Tuettujen JPEG-kuvien virheet välitetään.
        val orientation = if (file.extension.lowercase() in setOf("jpg", "jpeg")) {
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } else ExifInterface.ORIENTATION_NORMAL
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(270f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        if (matrix.isIdentity) return bitmap
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
            matrix, true)
        if (upright !== bitmap) bitmap.recycle()
        return upright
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

    private companion object {
        const val MAX_ROTATE_SIDE = 4096
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif")

        fun hasImageBounds(file: File): Boolean {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            return bounds.outWidth > 0 && bounds.outHeight > 0
        }
    }
}
