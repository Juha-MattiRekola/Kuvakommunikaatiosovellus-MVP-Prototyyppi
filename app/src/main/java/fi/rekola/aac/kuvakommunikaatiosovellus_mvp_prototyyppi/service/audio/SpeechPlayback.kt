package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KansioEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvakorttiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.TtsSyllablePronunciationSanitizer
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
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

internal data class SyllableUtterance(
    val text: String,
    val rateMultiplier: Float = 1f,
    val trailingPauseMs: Long = 210L,
) {
    companion object {
        fun from(syllable: String): SyllableUtterance {
            val text = TtsSyllablePronunciationSanitizer.sanitize(syllable)
            return if (TtsSyllablePronunciationSanitizer.isSingleVowel(text)) {
                SyllableUtterance(text, rateMultiplier = 1.45f, trailingPauseMs = 120L)
            } else {
                SyllableUtterance(text)
            }
        }
    }
}

private val spokenWord = Regex("[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}]*(?:[-’'][\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N}]*)*")

/** Yhden lausuman UTF-16-merkkirajat. Ensimmäinen kelvollinen ajoitustieto syrjäyttää aika-arvion. */
internal suspend fun playUnifiedSpeech(
    text: String,
    speechRate: Float,
    onRange: (start: Int, endExclusive: Int) -> Unit,
    speak: suspend (onStart: () -> Unit, onRange: (Int, Int) -> Unit) -> Unit,
) = coroutineScope {
    var started = false
    var finished = false
    var lastEngineStart = -1
    var fallback: Job? = null
    try {
        speak(
            {
                if (!started && !finished && isActive && lastEngineStart == -1) {
                    started = true
                    fallback = launch {
                        // Odota hetki sanan alkua, ettei arvioitu korostus ehdi todellisen puheen edelle.
                        delay(180)
                        for (word in spokenWord.findAll(text)) {
                            onRange(word.range.first, word.range.last + 1)
                            val estimate = 110 + 48 * word.value.length
                            delay((estimate / speechRate).toLong().coerceIn(140L, 1600L))
                        }
                    }
                }
            },
            { start, end ->
                if (!finished && isActive && start >= 0 && start >= lastEngineStart &&
                    end > start && end <= text.length
                ) {
                    lastEngineStart = start
                    fallback?.cancel()
                    onRange(start, end)
                }
            },
        )
    } finally {
        finished = true
        fallback?.cancel()
    }
}

/**
 * Normaali ääni odotetaan loppuun ennen tavutusta. Yksitavuisia ilmauksia ei toisteta.
 * Monisanaisessa ilmauksessa toistetaan kaikki sanat, jos tavuja on yhteensä vähintään kaksi.
 */
internal suspend fun playWithSyllables(
    words: List<List<String>>,
    normal: suspend () -> Unit,
    speak: suspend (SyllableUtterance) -> Unit,
    silence: suspend (Long) -> Unit,
) {
    normal()
    if (words.sumOf { it.size } < 2) return
    silence(400)
    var previous: SyllableUtterance? = null
    for (syllables in words) {
        syllables.forEachIndexed { index, syllable ->
            previous?.let { silence(it.trailingPauseMs + if (index == 0) 110L else 0L) }
            val utterance = SyllableUtterance.from(syllable)
            speak(utterance)
            previous = utterance
        }
    }
}
