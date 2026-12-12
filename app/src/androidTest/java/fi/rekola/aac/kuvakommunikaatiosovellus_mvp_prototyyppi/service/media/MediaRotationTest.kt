package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MediaRotationTest {
    @Test fun clockwiseRotationNormalizesEveryExifOrientationAndPreservesOriginal() = runBlocking {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
            "rotation-${UUID.randomUUID()}")
        check(directory.mkdir())
        val storage = MediaStorageManager(directory)
        val source = Bitmap.createBitmap(80, 48, Bitmap.Config.ARGB_8888)
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)
        for (y in 0 until 48) for (x in 0 until 80) source.setPixel(x, y, colors[(y / 24) * 2 + x / 40])
        val bytes = ByteArrayOutputStream().also { assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 100, it)) }.toByteArray()
        source.recycle()
        try {
            val expectedCorners = mapOf(
                1 to listOf(2, 0, 3, 1), 2 to listOf(3, 1, 2, 0),
                3 to listOf(1, 3, 0, 2), 4 to listOf(0, 2, 1, 3),
                5 to listOf(1, 0, 3, 2), 6 to listOf(3, 2, 1, 0),
                7 to listOf(2, 3, 0, 1), 8 to listOf(0, 1, 2, 3),
            )
            for ((orientation, expected) in expectedCorners) {
                val original = storage.copyImage(bytes.inputStream(), "jpg")
                ExifInterface(storage.resolve(original).absolutePath).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                    saveAttributes()
                }
                val before = storage.resolve(original).readBytes()
                val rotated = storage.rotateImageClockwise(original)
                assertNotEquals(original, rotated)
                assertArrayEquals(before, storage.resolve(original).readBytes())
                val result = android.graphics.BitmapFactory.decodeFile(storage.resolve(rotated).absolutePath)
                try {
                    assertEquals(if (orientation >= 5) 80 else 48, result.width)
                    assertEquals(if (orientation >= 5) 48 else 80, result.height)
                    for (i in 0..3) {
                        val pixel = result.getPixel(result.width * (if (i % 2 == 0) 1 else 3) / 4,
                            result.height * (if (i < 2) 1 else 3) / 4)
                        val color = colors[expected[i]]
                        assertTrue(kotlin.math.abs(Color.red(pixel) - Color.red(color)) < 40)
                        assertTrue(kotlin.math.abs(Color.green(pixel) - Color.green(color)) < 40)
                        assertTrue(kotlin.math.abs(Color.blue(pixel) - Color.blue(color)) < 40)
                    }
                } finally { result.recycle() }
            }
        } finally {
            check(directory.deleteRecursively())
        }
    }
}
