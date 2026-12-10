package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity

data class AudioParams(val volume: Float, val speechRate: Float, val speechPitch: Float) {
    companion object {
        /** Yleinen arvo * kortin arvo, sitten rajaus. Virheellistä dataa ei ohiteta hiljaa. */
        fun combine(settings: AppSettings, card: KuvakorttiEntity? = null): AudioParams {
            fun product(global: Float, local: Float, min: Float, max: Float): Float {
                require(global.isFinite() && local.isFinite() && global >= 0f && local >= 0f) {
                    "Ääniasetusten on oltava äärellisiä ja vähintään nolla."
                }
                return (global.toDouble() * local).coerceIn(min.toDouble(), max.toDouble()).toFloat()
            }
            return AudioParams(
                volume = product(settings.globalAudioVolume, card?.audioVolume ?: 1f, 0f, 1f),
                speechRate = product(settings.globalSpeechRate, card?.speechRate ?: 1f, 0.5f, 2f),
                speechPitch = product(settings.globalSpeechPitch, card?.speechPitch ?: 1f, 0.5f, 2f),
            )
        }
    }
}
