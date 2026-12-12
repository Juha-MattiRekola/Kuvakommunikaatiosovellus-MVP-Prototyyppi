package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Vibrator
import android.os.Bundle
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
) = launchDeviceSettingsIntents(deviceSettingsIntents(action), failureMessage, onFailure) { intent ->
    if (intent.resolveActivity(context.packageManager) == null) throw ActivityNotFoundException()
    context.startActivity(intent)
}

internal fun deviceSettingsIntents(action: String): List<Intent> {
    fun intent(target: String, key: String? = null) = Intent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
        if (key != null) {
            putExtra(":settings:fragment_args_key", key)
            putExtra(":settings:show_fragment_args", Bundle().apply {
                putString(":settings:fragment_args_key", key)
            })
        }
    }
    return when (action) {
        Settings.ACTION_DISPLAY_SETTINGS -> listOf(intent(action, "screen_timeout"), intent(action))
        Settings.ACTION_SOUND_SETTINGS -> listOf(
            intent(action, "vibrate_on_touch"), intent(action, "system_vibration"),
            intent(action), intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        )
        else -> listOf(intent(action))
    } + intent(Settings.ACTION_SETTINGS)
}

internal fun launchDeviceSettingsIntents(
    intents: List<Intent>, failureMessage: String, onFailure: (String) -> Unit, launch: (Intent) -> Unit,
) {
    for (intent in intents) {
        try {
            launch(intent)
            return
        } catch (_: ActivityNotFoundException) {
            // Valmistaja ei tarjoa tätä asetussivua.
        } catch (_: SecurityException) {
            // Laitteen käytäntö estää suoran siirtymän.
        }
    }
    onFailure(failureMessage)
}
