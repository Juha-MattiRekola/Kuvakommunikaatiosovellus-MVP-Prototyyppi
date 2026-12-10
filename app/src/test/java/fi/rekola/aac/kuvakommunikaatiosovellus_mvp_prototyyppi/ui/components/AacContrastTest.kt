package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.theme.*
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AacContrastTest {
    @Test fun `foreground always meets three to one even for unreadable custom colors`() {
        val channels = listOf(0, 51, 102, 153, 204, 255)
        for (r in channels) for (g in channels) for (b in channels) {
            val background = Color(r, g, b)
            for (preferred in listOf(background, Color.White, Color.Black, Color.Red.copy(alpha = .1f))) {
                val result = contrastingColor(background, preferred)
                assertTrue("Kontrasti jäi alle 3:1: $background / $result", ratio(background, result) >= 3f)
                assertEquals(1f, result.alpha)
            }
        }
    }

    @Test fun `starter colors and calm theme text retain accessible contrast`() {
        StarterVocabulary.cards.forEach {
            assertTrue(ratio(Color(it.bgColor), Color(it.textColor)) >= 3f)
            assertTrue(ratio(Color(it.bgColor), Color(it.borderColor)) >= 3f)
        }
        StarterVocabulary.folders.forEach {
            assertTrue(ratio(Color(it.bgColor), Color(it.textColor)) >= 3f)
        }
        listOf(
            CalmLightBackground to CalmLightText, CalmLightSurface to CalmLightText,
            CalmLightPrimary to Color.White, CalmDarkBackground to CalmDarkText,
            CalmDarkSurface to CalmDarkText, CalmDarkPrimary to Color(0xFF00363C),
        ).forEach { (background, text) -> assertTrue(ratio(background, text) >= 3f) }
    }

    private fun ratio(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + .05f) / (min(a.luminance(), b.luminance()) + .05f)
}
