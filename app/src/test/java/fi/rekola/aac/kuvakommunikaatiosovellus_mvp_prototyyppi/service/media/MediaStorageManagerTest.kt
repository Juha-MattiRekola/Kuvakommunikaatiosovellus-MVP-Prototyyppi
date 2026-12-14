package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaStorageManagerTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun storage() = MediaStorageManager(temporary.root)

    @Test fun libraryListsOnlyReadableImagesIncludingRestoredSubdirectories() {
        val storage = storage()
        fun image(path: String, bytes: String) {
            storage.resolve(path).apply { parentFile!!.mkdirs(); writeText(bytes) }
        }
        image("images/one.jpg", "valid")
        image("images/restore_123/two.png", "valid")
        image("images/empty.jpg", "")
        image("images/broken.jpg", "broken")
        image("images/partial.tmp", "valid")
        image("audio/not-image.jpg", "valid")
        assertEquals(listOf("images/one.jpg", "images/restore_123/two.png"),
            storage.listImages { it.readText() == "valid" })
    }

    @Test fun libraryDeletionValidatesEntireSelectionAndNeverDeletesAudioOrDirectories() {
        val storage = storage()
        val image = storage.copyImage(ByteArrayInputStream(byteArrayOf(1)), "jpg")
        val audio = storage.createAudioPath()
        assertThrows(IllegalArgumentException::class.java) { storage.deleteLibraryImages(setOf(image, audio)) }
        assertTrue(storage.resolve(image).exists())
        assertTrue(storage.resolve(audio).exists())
        storage.resolve("images/folder").mkdirs()
        assertThrows(IllegalArgumentException::class.java) { storage.deleteLibraryImages(setOf(image, "images/folder")) }
        assertTrue(storage.resolve(image).exists())
        storage.deleteLibraryImages(setOf(image))
        assertFalse(storage.resolve(image).exists())
        assertTrue(storage.resolve(audio).exists())
    }

    @Test
    fun recordingPathsAreUniqueRelativeReservedAndResolvable() {
        val storage = storage()
        val paths = (1..100).map { storage.createAudioPath() }
        assertEquals(100, paths.toSet().size)
        paths.forEach {
            assertTrue(it.matches(Regex("audio/rec_[a-f0-9-]+\\.m4a")))
            assertFalse(File(it).isAbsolute)
            assertEquals(File(temporary.root, it).canonicalFile, storage.resolve(it))
            assertTrue(storage.resolve(it).isFile)
        }
    }

    @Test
    fun rejectsAbsoluteTraversalSymbolAndNonMediaPaths() {
        val storage = storage()
        listOf(
            "", "audio", "images/", "/audio/a.m4a", "../audio/a.m4a", "audio/../a.m4a",
            "audio/../../outside", "audio/./a", "audio//a", "audio\\a.m4a", "audio/a\u0000.m4a",
            "C:\\audio\\a.m4a", "C:/audio/a.m4a", "icon:home", "databases/aac.db", "audio/file:stream",
        ).forEach {
            assertThrows(it, IllegalArgumentException::class.java) { storage.resolve(it) }
        }
    }

    @Test
    fun copiesImageWithoutChangingBytesAndPreservesFileType() {
        val storage = storage()
        val bytes = byteArrayOf(1, 2, 3, 4)
        val first = storage.copyImage(ByteArrayInputStream(bytes), "png")
        val second = storage.copyImage(ByteArrayInputStream(bytes), "png")
        assertTrue(first.startsWith("images/img_") && first.endsWith(".png"))
        assertNotEquals(first, second)
        assertArrayEquals(bytes, storage.resolve(first).readBytes())
    }

    @Test
    fun failedAndEmptyImportsLeaveNoPartialImages() {
        val storage = storage()
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("Testin lukuvirhe.")
        }
        assertThrows(IOException::class.java) { storage.copyImage(broken, "jpg") }
        assertThrows(IOException::class.java) { storage.copyImage(ByteArrayInputStream(byteArrayOf()), "jpg") }
        assertTrue(File(temporary.root, "images").listFiles()!!.isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            storage.copyImage(ByteArrayInputStream(byteArrayOf(1)), "../db")
        }
    }

    @Test
    fun deletesOnlyExplicitFilesAndMissingFilesAreIdempotent() {
        val storage = storage()
        val removed = storage.createAudioPath()
        val retained = storage.createAudioPath()
        val image = storage.copyImage(ByteArrayInputStream(byteArrayOf(1)), "jpg")
        val database = temporary.newFile("aac.db")
        storage.deleteFiles(listOf(removed, image, removed, "audio/missing.m4a"))
        assertFalse(storage.resolve(removed).exists())
        assertFalse(storage.resolve(image).exists())
        assertTrue(storage.resolve(retained).exists())
        assertTrue(database.exists())
        assertFalse(storage.delete(removed))
        assertTrue(storage.delete(retained))
    }

    @Test
    fun invalidCleanupListIsValidatedBeforeDeletingAnything() {
        val storage = storage()
        val retained = storage.createAudioPath()
        assertThrows(IllegalArgumentException::class.java) {
            storage.deleteFiles(listOf(retained, "../aac.db"))
        }
        assertTrue(storage.resolve(retained).exists())
    }

    @Test
    fun neverRecursivelyDeletesDirectories() {
        val storage = storage()
        val directory = File(temporary.root, "images/nested").apply { mkdirs() }
        val child = File(directory, "retained.jpg").apply { writeText("kuva") }
        assertThrows(IllegalArgumentException::class.java) { storage.delete("images/nested") }
        assertTrue(child.exists())
    }

    @Test
    fun rejectsSymbolicLinksWhenPlatformAllowsCreatingThem() {
        val storage = storage()
        val outside = temporary.newFolder("outside")
        val retained = File(outside, "retained.m4a").apply { writeText("ääni") }
        File(temporary.root, "audio").mkdirs()
        try {
            Files.createSymbolicLink(File(temporary.root, "audio/link").toPath(), outside.toPath())
        } catch (error: IOException) {
            assumeNoException("Symbolisten linkkien luonti ei ole sallittu.", error)
        } catch (error: UnsupportedOperationException) {
            assumeNoException(error)
        }
        assertThrows(IllegalArgumentException::class.java) { storage.delete("audio/link/retained.m4a") }
        assertTrue(retained.exists())
    }
}
