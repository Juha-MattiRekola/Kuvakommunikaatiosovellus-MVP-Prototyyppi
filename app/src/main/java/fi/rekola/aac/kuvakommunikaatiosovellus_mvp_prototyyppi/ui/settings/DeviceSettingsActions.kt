package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Vibrator
import android.provider.Settings

@Suppress("DEPRECATION")
internal fun readHapticWarning(context: Context): String? = try {
    val vibrator = context.getSystemService(Vibrator::class.java)
    val audio = context.getSystemService(AudioManager::class.java)
    hapticAvailabilityWarning(
        hasVibrator = vibrator?.hasVibrator(),
        systemHapticsEnabled = Settings.System.getInt(
            context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1,
        ) != 0,
        audioMode = audio?.mode,
        ringerMode = audio?.ringerMode,
    )
} catch (_: SecurityException) {
    "Laitteen värinän saatavuutta ei voitu tarkistaa. Laitteen asetukset voivat estää värinän."
}

internal fun hapticAvailabilityWarning(
    hasVibrator: Boolean?,
    systemHapticsEnabled: Boolean,
    audioMode: Int?,
    ringerMode: Int?,
): String? = when {
    hasVibrator == false -> "Värinä on käytössä sovelluksessa, mutta tässä laitteessa ei ole värinätoimintoa."
    hasVibrator == null -> "Laitteen värinän saatavuutta ei voitu tarkistaa. Laitteen asetukset voivat estää värinän."
    !systemHapticsEnabled -> "Värinä on käytössä sovelluksessa, mutta kosketusvärinä on pois laitteen asetuksissa. Laitteen asetukset voivat estää värinän."
    audioMode != null && audioMode != AudioManager.MODE_NORMAL ->
        "Laitteen puhelu- tai äänitila voi rajoittaa värinää, vaikka värinä on käytössä sovelluksessa."
    ringerMode == AudioManager.RINGER_MODE_SILENT ->
        "Laitteen äänetön tila voi estää värinän, vaikka värinä on käytössä sovelluksessa."
    else -> null
}

internal fun openDeviceSettings(
    context: Context,
    action: String,
    failureMessage: String,
    onFailure: (String) -> Unit,
) = launchDeviceSettings(action, failureMessage, onFailure) { target ->
    context.startActivity(Intent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

internal fun launchDeviceSettings(
    action: String,
    failureMessage: String,
    onFailure: (String) -> Unit,
    launch: (String) -> Unit,
) {
    for (target in listOf(action, Settings.ACTION_SETTINGS)) {
        try {
            launch(target)
            return
        } catch (_: ActivityNotFoundException) {
            // Vendor-specific settings activities may be missing.
        } catch (_: SecurityException) {
            // Device policy may block the direct settings activity.
        }
    }
    onFailure(failureMessage)
}
