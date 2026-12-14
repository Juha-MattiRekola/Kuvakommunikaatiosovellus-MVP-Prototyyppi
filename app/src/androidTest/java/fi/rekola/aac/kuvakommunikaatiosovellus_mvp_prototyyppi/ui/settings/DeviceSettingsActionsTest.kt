package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.content.ActivityNotFoundException
import android.provider.Settings
import org.junit.Assert.*
import org.junit.Test

class DeviceSettingsActionsTest {
    @Test fun securitySettingsUseSafeMainSettingsFallback() {
        val intents = deviceSettingsIntents(Settings.ACTION_SECURITY_SETTINGS)
        assertEquals(listOf(Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS), intents.map { it.action })
        val attempts = mutableListOf<String>()
        launchDeviceSettingsIntents(intents, "Virhe", { fail(it) }) {
            attempts += requireNotNull(it.action)
            if (it.action == Settings.ACTION_SECURITY_SETTINGS) throw SecurityException()
        }
        assertEquals(listOf(Settings.ACTION_SECURITY_SETTINGS, Settings.ACTION_SETTINGS), attempts)
    }

    @Test fun displayIntentHighlightsTimeoutAndKeepsPlainFallback() {
        val intents = deviceSettingsIntents(Settings.ACTION_DISPLAY_SETTINGS)
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, intents.first().action)
        assertEquals("screen_timeout", intents.first().getStringExtra(":settings:fragment_args_key"))
        assertEquals("screen_timeout", intents.first().getBundleExtra(":settings:show_fragment_args")
            ?.getString(":settings:fragment_args_key"))
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, intents[1].action)
        assertNull(intents[1].extras)
    }

    @Test fun vibrationIntentProvidesVendorHighlightsAndSoundAccessibilityFallbacks() {
        val intents = deviceSettingsIntents(Settings.ACTION_SOUND_SETTINGS)
        assertEquals(Settings.ACTION_SOUND_SETTINGS, intents.first().action)
        assertEquals(listOf("vibrate_on_touch", "system_vibration"),
            intents.mapNotNull { it.getStringExtra(":settings:fragment_args_key") })
        assertEquals(Settings.ACTION_SOUND_SETTINGS, intents[2].action)
        assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, intents[3].action)
        assertEquals(Settings.ACTION_SETTINGS, intents.last().action)
    }

    @Test fun unavailableHighlightedIntentsReachPlainFallbackAndStopThere() {
        val attempts = mutableListOf<android.content.Intent>()
        launchDeviceSettingsIntents(deviceSettingsIntents(Settings.ACTION_DISPLAY_SETTINGS), "Virhe", { fail(it) }) {
            attempts += it
            if (it.hasExtra(":settings:fragment_args_key")) throw SecurityException()
        }
        assertEquals(2, attempts.size)
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, attempts.last().action)
        assertNull(attempts.last().extras)
    }

    @Test fun allIntentFallbackFailuresAreExplicit() {
        var error: String? = null
        launchDeviceSettingsIntents(deviceSettingsIntents(Settings.ACTION_SOUND_SETTINGS), "Virhe", { error = it }) {
            throw ActivityNotFoundException()
        }
        assertEquals("Virhe", error)
    }

    @Test fun unavailableOrRestrictedSettingsFallBackToMainSettings() {
        for (error in listOf(ActivityNotFoundException(), SecurityException())) {
            val actions = mutableListOf<String>()
            launchDeviceSettingsIntents(deviceSettingsIntents(Settings.ACTION_SOUND_SETTINGS), "Virhe", { fail(it) }) {
                actions += requireNotNull(it.action)
                if (it.action != Settings.ACTION_SETTINGS) throw error
            }
            assertEquals(Settings.ACTION_SETTINGS, actions.last())
            assertTrue(Settings.ACTION_ACCESSIBILITY_SETTINGS in actions)
        }
    }

    @Test fun bothFailuresProduceExplicitError() {
        var message: String? = null
        val actions = mutableListOf<String>()
        launchDeviceSettingsIntents(deviceSettingsIntents(Settings.ACTION_DISPLAY_SETTINGS),
            "Asetuksia ei voitu avata.", { message = it }) {
            actions += requireNotNull(it.action)
            if (actions.size == 1) throw SecurityException() else throw ActivityNotFoundException()
        }
        assertEquals(listOf(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS), actions)
        assertEquals("Asetuksia ei voitu avata.", message)
    }
}
