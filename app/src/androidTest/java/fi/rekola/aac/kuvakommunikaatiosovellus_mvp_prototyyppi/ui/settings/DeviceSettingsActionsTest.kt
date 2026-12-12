package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.content.ActivityNotFoundException
import android.provider.Settings
import org.junit.Assert.*
import org.junit.Test

class DeviceSettingsActionsTest {
    @Test fun unavailableOrRestrictedSettingsFallBackToMainSettings() {
        for (error in listOf(ActivityNotFoundException(), SecurityException())) {
            val actions = mutableListOf<String>()
            launchDeviceSettings(Settings.ACTION_SOUND_SETTINGS, "Virhe", { fail(it) }) {
                actions += it
                if (actions.size == 1) throw error
            }
            assertEquals(listOf(Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS), actions)
        }
    }

    @Test fun bothFailuresProduceExplicitError() {
        var message: String? = null
        val actions = mutableListOf<String>()
        launchDeviceSettings(Settings.ACTION_DISPLAY_SETTINGS, "Asetuksia ei voitu avata.", { message = it }) {
            actions += it
            if (actions.size == 1) throw SecurityException() else throw ActivityNotFoundException()
        }
        assertEquals(listOf(Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS), actions)
        assertEquals("Asetuksia ei voitu avata.", message)
    }
}
