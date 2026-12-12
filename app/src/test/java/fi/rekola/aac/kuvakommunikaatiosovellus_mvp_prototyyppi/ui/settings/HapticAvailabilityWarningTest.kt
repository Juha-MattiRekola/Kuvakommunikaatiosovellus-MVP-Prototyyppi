package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.media.AudioManager
import org.junit.Assert.*
import org.junit.Test

class HapticAvailabilityWarningTest {
    @Test fun unavailableHardwareAndDisabledSystemFeedbackAreExplained() {
        assertTrue(hapticAvailabilityWarning(false, true, 0, 2)!!.contains("ei ole värinätoimintoa"))
        assertTrue(hapticAvailabilityWarning(true, false, 0, 2)!!.contains("pois laitteen asetuksissa"))
        assertNotNull(hapticAvailabilityWarning(null, true, 0, 2))
    }

    @Test fun restrictiveAudioModesAreExplainedWithoutClaimingVibrationIsGuaranteed() {
        assertNotNull(hapticAvailabilityWarning(true, true, AudioManager.MODE_IN_COMMUNICATION, 2))
        assertNotNull(hapticAvailabilityWarning(true, true, 0, AudioManager.RINGER_MODE_SILENT))
        assertNull(hapticAvailabilityWarning(true, true, AudioManager.MODE_NORMAL, AudioManager.RINGER_MODE_NORMAL))
        assertNull(hapticAvailabilityWarning(true, true, AudioManager.MODE_NORMAL, AudioManager.RINGER_MODE_VIBRATE))
    }
}
