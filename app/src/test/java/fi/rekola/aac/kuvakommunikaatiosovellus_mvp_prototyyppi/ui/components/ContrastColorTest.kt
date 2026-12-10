package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ContrastColorTest {
    @Test fun `unreadable text is replaced with opaque accessible black or white`() {
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) {
            val background = Color(r, g, b)
            val result = contrastingColor(background, background.copy(alpha = .2f))
            val stored = Color(result.toArgb())
            assertTrue("Kontrasti: $background / $stored", ratio(background, stored) >= 3f)
            assertEquals(1f, stored.alpha)
            assertTrue(stored == Color.Black || stored == Color.White)
        }
    }
    @Test fun `readable preferred text is preserved`() {
        assertEquals(Color.Black, contrastingColor(Color.White, Color.Black))
        assertEquals(Color.White, contrastingColor(Color.Black, Color.White))
        assertEquals(Color.Blue, contrastingColor(Color.White, Color.Blue))
    }
    @Test fun `color palette supports three to one contrast after Room integer conversion`() {
        listOf(0xFFFFFFFF, 0xFF000000, 0xFFFFF3CD, 0xFFB3D9FF, 0xFFC8E6C9, 0xFFFFCDD2, 0xFFE1BEE7, 0xFFFFCC80)
            .forEach { argb ->
                val background = Color(argb)
                assertTrue(ratio(background, Color(contrastingColor(background, background).toArgb())) >= 3f)
            }
    }
    private fun ratio(a: Color, b: Color) =
        (max(a.luminance(), b.luminance()) + .05f) / (min(a.luminance(), b.luminance()) + .05f)
}
