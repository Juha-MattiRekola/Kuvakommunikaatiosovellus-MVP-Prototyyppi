package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings

/** Tuntopalaute täydentää puhetta ja kuvaa. Värinän puuttuminen ei saa estää viestin kokoamista. */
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
        try {
            val target = vibrator?.takeIf { it.hasVibrator() } ?: return
            val amplitude = if (target.hasAmplitudeControl()) 255 else VibrationEffect.DEFAULT_AMPLITUDE
            val effect = VibrationEffect.createOneShot(45, amplitude)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                target.vibrate(effect, VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ACCESSIBILITY).build())
            } else {
                @Suppress("DEPRECATION")
                target.vibrate(
                    effect,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }
        } catch (error: SecurityException) {
            report(error)
        } catch (error: IllegalArgumentException) {
            report(error)
        } catch (error: IllegalStateException) {
            report(error)
        }
    }

    fun release() {
        try {
            vibrator?.cancel()
        } catch (error: SecurityException) {
            report(error)
        } catch (error: IllegalArgumentException) {
            report(error)
        } catch (error: IllegalStateException) {
            report(error)
        }
    }

    private fun report(error: Exception) {
        Log.e("HapticFeedbackHelper", "Värinäpalaute epäonnistui.", error)
    }
}
