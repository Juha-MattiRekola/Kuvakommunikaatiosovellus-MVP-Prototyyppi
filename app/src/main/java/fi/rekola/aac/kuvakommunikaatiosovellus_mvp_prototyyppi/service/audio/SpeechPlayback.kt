package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.TtsSyllablePronunciationSanitizer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

internal data class AudioPlaybackItem(
    val text: String,
    val path: String?,
    val startMs: Int,
    val endMs: Int,
    val card: KuvakorttiEntity? = null,
    private val withSyllables: Boolean = false,
) {
    fun syllables(): List<List<String>> = if (withSyllables) {
        FinnishSyllabifier.syllabify(text, WordFormsParser.parse(card?.wordForms))
    } else emptyList()

    companion object {
        fun card(card: KuvakorttiEntity, withSyllables: Boolean = false) = AudioPlaybackItem(
            card.speechText?.takeIf(String::isNotBlank) ?: card.label,
            card.audioPath, card.audioStartMs, card.audioEndMs, card, withSyllables,
        )

        fun folder(folder: KansioEntity, withSyllables: Boolean = false) = AudioPlaybackItem(
            folder.title, if (withSyllables) null else folder.audioPath,
            if (withSyllables) 0 else folder.audioStartMs,
            if (withSyllables) 0 else folder.audioEndMs,
            withSyllables = withSyllables,
        )
    }
}

/** Kutsuja sarjoittaa komennot. Uusi toisto odottaa myös edellisen finally-siivouksen. */
internal class ReplacingPlayback(private val scope: CoroutineScope) {
    private var playback: Job? = null

    suspend fun replace(play: suspend () -> Unit): Job {
        stop()
        return scope.launch { play() }.also { playback = it }
    }

    fun cancel() {
        playback?.cancel()
    }

    suspend fun stop() {
        playback?.cancelAndJoin()
        playback = null
    }
}

/**
 * Normaali ääni odotetaan loppuun ennen tavutusta. Yksitavuisia ilmauksia ei toisteta.
 * Monisanaisessa ilmauksessa toistetaan kaikki sanat, jos tavuja on yhteensä vähintään kaksi.
 */
internal suspend fun playWithSyllables(
    words: List<List<String>>,
    normal: suspend () -> Unit,
    speak: suspend (String) -> Unit,
    silence: suspend (Long) -> Unit,
) {
    normal()
    if (words.sumOf { it.size } < 2) return
    silence(400)
    words.forEachIndexed { wordIndex, syllables ->
        if (wordIndex > 0) silence(320)
        syllables.forEachIndexed { syllableIndex, syllable ->
            if (syllableIndex > 0) silence(210)
            speak(TtsSyllablePronunciationSanitizer.sanitize(syllable))
        }
    }
}
