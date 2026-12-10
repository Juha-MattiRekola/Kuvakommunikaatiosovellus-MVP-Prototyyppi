package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AudioParamsTest {
    private val card = KuvakorttiEntity(folderId = 1, label = "Vesi", bgColor = 0, borderColor = 0, textColor = 0)

    @Test
    fun defaultsAreNeutralAndFoldersUseGlobalParameters() {
        assertEquals(AudioParams(1f, 1f, 1f), AudioParams.combine(AppSettings(), card))
        assertEquals(AudioParams(0.7f, 1.2f, 0.8f), AudioParams.combine(AppSettings(
            globalAudioVolume = 0.7f, globalSpeechRate = 1.2f, globalSpeechPitch = 0.8f,
        )))
    }

    @Test
    fun multipliesBeforeClampingRatherThanClampingEachFactor() {
        val result = AudioParams.combine(
            AppSettings(globalAudioVolume = 0.8f, globalSpeechRate = 4f, globalSpeechPitch = 0.25f),
            card.copy(audioVolume = 0.5f, speechRate = 0.25f, speechPitch = 4f),
        )
        assertEquals(0.4f, result.volume, 0.0001f)
        assertEquals(1f, result.speechRate, 0f)
        assertEquals(1f, result.speechPitch, 0f)
    }

    @Test
    fun clampsUpperAndLowerBoundsAndSupportsMute() {
        assertEquals(AudioParams(1f, 2f, 0.5f), AudioParams.combine(
            AppSettings(), card.copy(audioVolume = 9f, speechRate = 9f, speechPitch = 0.1f),
        ))
        assertEquals(AudioParams(0f, 0.5f, 2f), AudioParams.combine(
            AppSettings(globalAudioVolume = 0f),
            card.copy(speechRate = 0f, speechPitch = 9f),
        ))
        assertEquals(AudioParams(1f, 0.5f, 2f), AudioParams.combine(
            AppSettings(), card.copy(speechRate = 0.5f, speechPitch = 2f),
        ))
    }

    @Test
    fun finiteLargeProductsCannotOverflowToInvalidOutput() {
        val result = AudioParams.combine(
            AppSettings(globalSpeechRate = Float.MAX_VALUE, globalSpeechPitch = Float.MIN_VALUE),
            card.copy(speechRate = Float.MAX_VALUE, speechPitch = Float.MIN_VALUE),
        )
        assertEquals(AudioParams(1f, 2f, 0.5f), result)
    }

    @Test
    fun invalidLocalValuesAreReportedNotSilentlyReplaced() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1f).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) {
                AudioParams.combine(AppSettings(), card.copy(audioVolume = invalid))
            }
            assertThrows(IllegalArgumentException::class.java) {
                AudioParams.combine(AppSettings(), card.copy(speechRate = invalid))
            }
            assertThrows(IllegalArgumentException::class.java) {
                AudioParams.combine(AppSettings(), card.copy(speechPitch = invalid))
            }
        }
    }
}
