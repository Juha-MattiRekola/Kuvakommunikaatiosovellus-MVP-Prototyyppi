package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AacBorderColorsTest {
    @Test fun `parses RGB or ARGB while preserving alpha`() {
        assertEquals(0xFF2E7D32.toInt(), parseColorOrNull("#2E7D32"))
        assertEquals(0x802E7D32.toInt(), parseColorOrNull("#802e7d32"))
        assertNull(parseColorOrNull("#2E7D3"))
        assertNull(parseColorOrNull("2E7D32"))
        assertNull(parseColorOrNull("#-12345"))
        assertNull(parseColorOrNull("#GG2E7D32"))
    }

    @Test fun `preserves the original stroke and adds a separate contrast edge only when needed`() {
        val green = Color(0xFF2E7D32)
        assertEquals(AacBorderColors(green, null), aacBorderColors(Color.White, green))
        val pastel = Color(0xFFC8E6C9)
        assertEquals(AacBorderColors(pastel, Color.Black), aacBorderColors(Color.White, pastel))
        val translucent = Color(0x202E7D32)
        assertEquals(AacBorderColors(translucent, Color.Black), aacBorderColors(Color.White, translucent))
    }
}
