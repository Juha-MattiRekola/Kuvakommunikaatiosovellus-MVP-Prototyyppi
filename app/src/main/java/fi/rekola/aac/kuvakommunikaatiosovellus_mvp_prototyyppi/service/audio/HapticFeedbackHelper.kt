package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings

class HapticFeedbackHelper(context: Context) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            (appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        }
    }

    fun perform(settings: AppSettings) {
        if (!settings.hapticFeedbackEnabled) return
        val target = vibrator?.takeIf { it.hasVibrator() } ?: return
        // Samsungin laitteet vaimentavat lyhyen oletusvärinän ja kosketusluokan palautteen; käytetään
        // selkeää 45 ms värinää täydellä voimakkuudella ja saavutettavuuskäytön ominaisuuksia.
        val amplitude = if (target.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
        val effect = VibrationEffect.createOneShot(45, amplitude)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                target.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ACCESSIBILITY))
            } else {
                @Suppress("DEPRECATION")
                target.vibrate(
                    effect,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }
        } catch (_: SecurityException) {
            target.vibrate(effect)
        }
    }

    fun release() {
        vibrator?.cancel()
    }
}
