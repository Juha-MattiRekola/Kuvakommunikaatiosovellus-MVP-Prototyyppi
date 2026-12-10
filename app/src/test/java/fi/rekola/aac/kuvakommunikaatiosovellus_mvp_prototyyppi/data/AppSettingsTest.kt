package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test
    fun defaultsMatchSpecification() {
        val settings = AppSettings()
        assertEquals(3, settings.portraitColumns)
        assertEquals(5, settings.landscapeColumns)
        assertTrue(settings.showMessageBar)
        assertFalse(settings.showMessageBarArrows)
        assertEquals(NavBarPosition.BOTTOM, settings.navBarPosition)
        assertFalse(settings.showGridScrollArrows)
        assertEquals(0L, settings.minPressDurationMs)
        assertEquals(300L, settings.doubleTapBlockMs)
        assertEquals(EnlargeSpeed.MEDIUM, settings.enlargeSpeed)
        assertTrue(settings.hapticFeedbackEnabled)
        assertEquals(1f, settings.globalAudioVolume, 0f)
        assertEquals(1f, settings.globalSpeechRate, 0f)
        assertEquals(1f, settings.globalSpeechPitch, 0f)
        assertTrue(settings.speakOnCardTap)
        assertEquals(WordSupportMode.OFF, settings.wordSupportMode)
        assertEquals(EditProtectionType.MATH, settings.editProtectionType)
        assertEquals("1234", settings.editPinCode)
        assertEquals(KeepScreenOnMode.OFF, settings.keepScreenOnMode)
        assertEquals(30, settings.keepScreenOnMinutes)
        assertEquals(20, settings.keepScreenOnUntilHour)
        assertEquals(0, settings.keepScreenOnUntilMinute)
        assertFalse(settings.scanModeEnabled)
        assertEquals(2000L, settings.scanIntervalMs)
    }

    @Test
    fun invalidSettingsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { AppSettings(portraitColumns = 0) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(landscapeColumns = -1) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(minPressDurationMs = -1) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(doubleTapBlockMs = -1) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(scanIntervalMs = 0) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(globalAudioVolume = Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(globalAudioVolume = 1.1f) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(globalSpeechRate = 0f) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(globalSpeechPitch = Float.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(editPinCode = "abcd") }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(keepScreenOnMinutes = 0) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(keepScreenOnUntilHour = 24) }
        assertThrows(IllegalArgumentException::class.java) { AppSettings(keepScreenOnUntilMinute = 60) }
    }
}
