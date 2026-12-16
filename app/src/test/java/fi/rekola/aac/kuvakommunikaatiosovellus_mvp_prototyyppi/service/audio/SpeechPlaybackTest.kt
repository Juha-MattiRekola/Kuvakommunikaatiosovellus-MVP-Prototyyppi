package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpeechPlaybackTest {
    @Test fun `card plan keeps trimmed recording and card parameters before explicit syllables`() {
        val card = StarterVocabulary.cards.first().copy(
            label = "Omena", speechText = "Minun omena", audioPath = "audio/omena.m4a",
            audioStartMs = 100, audioEndMs = 900, audioVolume = .7f,
            speechRate = .8f, speechPitch = 1.2f, wordForms = """{"syllables":"o-me-na"}""",
        )
        val item = AudioPlaybackItem.card(card, withSyllables = true)
        assertEquals("Minun omena", item.text)
        assertEquals("audio/omena.m4a", item.path)
        assertEquals(100, item.startMs)
        assertEquals(900, item.endMs)
        assertEquals(card, item.card)
        assertEquals(listOf(listOf("o", "me", "na")), item.syllables())
        assertTrue(AudioPlaybackItem.card(card).syllables().isEmpty())
    }

    @Test fun `new cards fall back to speech text or label and sentence items never syllabify`() {
        val card = StarterVocabulary.cards.first().copy(label = "omena", speechText = null, wordForms = null)
        assertEquals(listOf(listOf("o", "me", "na")),
            AudioPlaybackItem.card(card, withSyllables = true).syllables())
        assertEquals(listOf(listOf("au", "to")),
            AudioPlaybackItem.card(card.copy(speechText = "auto"), withSyllables = true).syllables())
        assertEquals("omena", AudioPlaybackItem.card(card.copy(speechText = " \n ")).text)
        assertTrue(StarterVocabulary.cards.map { AudioPlaybackItem.card(it) }.all { it.syllables().isEmpty() })
    }

    @Test fun `syllable folder plan speaks its title while normal folder retains existing recording`() {
        val folder = StarterVocabulary.folders.first().copy(
            title = "Ruoka ja juoma", audioPath = "audio/kansio.m4a", audioStartMs = 50, audioEndMs = 500,
        )
        val normal = AudioPlaybackItem.folder(folder)
        assertEquals(folder.audioPath, normal.path)
        assertEquals(50, normal.startMs)
        assertEquals(500, normal.endMs)
        assertTrue(normal.syllables().isEmpty())
        val supported = AudioPlaybackItem.folder(folder, withSyllables = true)
        assertEquals(folder.title, supported.text)
        assertNull(supported.path)
        assertNull(supported.card)
        assertEquals(listOf(listOf("Ruo", "ka"), listOf("ja"), listOf("juo", "ma")), supported.syllables())
    }

    @Test fun `normal playback completes before whole word pause and separate syllable utterances`() = runTest {
        val events = mutableListOf<Pair<Long, String>>()
        val playback = launch {
            playWithSyllables(
                FinnishSyllabifier.syllabify("omena"),
                normal = { events += currentTime to "normal"; delay(1000) },
                speak = { events += currentTime to it.text; delay(100) },
                silence = { events += currentTime to "silence:$it"; delay(it) },
            )
        }
        runCurrent()
        assertEquals(listOf(0L to "normal"), events)
        advanceTimeBy(999)
        runCurrent()
        assertEquals(1, events.size)
        advanceUntilIdle()
        playback.join()
        assertEquals(listOf(
            0L to "normal", 1000L to "silence:400", 1400L to "o",
            1500L to "silence:120", 1620L to "meh", 1720L to "silence:210", 1930L to "na",
        ), events)
    }

    @Test fun `multiword folder has longer pauses between words and never speaks hyphens`() = runTest {
        val events = mutableListOf<String>()
        playWithSyllables(
            FinnishSyllabifier.syllabify("Ruoka ja juoma"),
            normal = { events += "Ruoka ja juoma" },
            speak = { events += it.text },
            silence = { events += "silence:$it" },
        )
        assertEquals(listOf(
            "Ruoka ja juoma", "silence:400", "ruo", "silence:210", "kah",
            "silence:320", "ja", "silence:320", "juo", "silence:210", "mah",
        ), events)
    }

    @Test fun `monosyllables and ordinary sentence playback have no repetition or extra pause`() = runTest {
        for (text in listOf("Ei", "Puu", "yö")) {
            val events = mutableListOf<String>()
            playWithSyllables(
                FinnishSyllabifier.syllabify(text),
                normal = { events += text },
                speak = { fail("Unexpected syllable: $it") },
                silence = { fail("Unexpected silence: $it") },
            )
            assertEquals(listOf(text), events)
        }
        var sentences = 0
        playWithSyllables(emptyList(), normal = { sentences++ },
            speak = { fail("Normal sequence must not be syllabified") },
            silence = { fail("Normal sequence must not add pauses") })
        assertEquals(1, sentences)
    }

    @Test fun `only separate syllable utterances are sanitized and visible plans remain unchanged`() = runTest {
        mapOf(
            "Maito" to ("Mai-to" to listOf("mai", "toh")),
            "Ruoka ja juoma" to ("Ruo-ka ja juo-ma" to listOf("ruo", "kah", "ja", "juo", "mah")),
            "Koti ja koulu" to ("Ko-ti ja kou-lu" to listOf("koh", "tih", "ja", "kou", "lu")),
            "hymynaama" to ("hy-my-naa-ma" to listOf("hyh", "myh", "naa", "mah")),
            "aika auto euro" to ("ai-ka au-to eu-ro" to listOf("aih", "kah", "auh", "toh", "euh", "ro")),
        ).forEach { (text, expectation) ->
            val words = FinnishSyllabifier.syllabify(text)
            val originalDisplay = FinnishSyllabifier.display(words)
            val spoken = mutableListOf<String>()
            playWithSyllables(
                words,
                normal = { spoken += text },
                speak = { spoken += it.text },
                silence = {},
            )
            assertEquals(listOf(text) + expectation.second, spoken)
            assertEquals(expectation.first, originalDisplay)
            assertEquals(originalDisplay, FinnishSyllabifier.display(words))
        }
    }

    @Test fun `normal playback failure propagates without speaking syllables`() = runTest {
        val failure = IOException("Recording failed")
        try {
            playWithSyllables(
                FinnishSyllabifier.syllabify("omena"),
                normal = { throw failure },
                speak = { fail("Must not continue after failed normal playback") },
                silence = { fail("Must not continue after failed normal playback") },
            )
            fail("Expected recording error")
        } catch (error: IOException) {
            assertSame(failure, error)
        }
    }

    @Test fun `replacement cancels every phase without stale syllables after the new command`() = runTest {
        // Normal recording/TTS, whole-word pause, syllable, inter-syllable and inter-word pauses.
        for (replaceAt in listOf(50L, 200L, 550L, 650L, 920L)) {
            val events = mutableListOf<String>()
            val queue = ReplacingPlayback(backgroundScope)
            queue.replace {
                try {
                    playWithSyllables(
                        FinnishSyllabifier.syllabify("auto ja"),
                        normal = { events += "normal"; delay(100) },
                        speak = { events += it.text; delay(100) },
                        silence = { events += "silence:$it"; delay(it) },
                    )
                } finally {
                    events += "old-stopped"
                }
            }
            runCurrent()
            advanceTimeBy(replaceAt)
            runCurrent()
            queue.replace { events += "new" }
            runCurrent()
            val afterReplacement = events.toList()
            advanceTimeBy(5000)
            runCurrent()
            assertEquals(afterReplacement, events)
            assertEquals(listOf("old-stopped", "new"), events.takeLast(2))
            queue.stop()
        }
    }

    @Test fun `only lone vowel syllables use faster rate and a shorter following pause`() = runTest {
        val syllables = mutableListOf<SyllableUtterance>()
        val pauses = mutableListOf<Long>()
        playWithSyllables(
            FinnishSyllabifier.syllabify("pistorasia olohuone"),
            normal = {},
            speak = { syllables += it },
            silence = { pauses += it },
        )
        assertEquals(
            listOf(1f, 1f, 1f, 1f, 1.45f, 1.45f, 1f, 1f, 1f),
            syllables.map { it.rateMultiplier },
        )
        assertEquals(listOf(400L, 210L, 210L, 210L, 210L, 230L, 120L, 210L, 210L), pauses)
        "aeiouyäö".forEach { assertEquals(1.45f, SyllableUtterance.from("$it").rateMultiplier) }
        assertEquals(1f, SyllableUtterance.from("oo").rateMultiplier)
    }

    @Test fun `real UTF-16 ranges cancel estimates and invalid or late ranges are ignored`() = runTest {
        val events = mutableListOf<Pair<Int, Int>>()
        var lateCallback: ((Int, Int) -> Unit)? = null
        val text = "🙂 Hei, mitä kuuluu?"
        playUnifiedSpeech(text, 1f, { start, end -> events += start to end }) { started, range ->
            lateCallback = range
            started()
            range(-1, 6)
            range(0, text.length + 1)
            delay(200)
            assertEquals(listOf(3 to 6), events)
            range(8, 12)
            delay(2000)
            range(3, 6)
            range(13, 19)
        }
        lateCallback?.invoke(13, 19)
        assertEquals(listOf(3 to 6, 8 to 12, 13 to 19), events)
    }

    @Test fun `unified fallback reports whole words after start and stops on replacement`() = runTest {
        val queue = ReplacingPlayback(backgroundScope)
        val events = mutableListOf<String>()
        val text = "Hei, mitä kuuluu?"
        lateinit var oldRange: (Int, Int) -> Unit
        queue.replace {
            playUnifiedSpeech(text, 1f, { start, end -> events += text.substring(start, end) }) { started, range ->
                oldRange = range
                delay(500)
                started()
                delay(2000)
            }
        }
        advanceTimeBy(600)
        assertTrue(events.isEmpty())
        advanceTimeBy(450)
        assertEquals(listOf("Hei", "mitä"), events)
        queue.replace { events += "new" }
        runCurrent()
        oldRange(10, 16)
        advanceTimeBy(2000)
        assertEquals(listOf("Hei", "mitä", "new"), events)
    }

    @Test fun `replacement waits for cleanup and stop prevents pending playback`() = runTest {
        val events = mutableListOf<String>()
        val queue = ReplacingPlayback(backgroundScope)
        queue.replace {
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                withContext(NonCancellable) {
                    delay(100)
                    events += "cleanup"
                }
            }
        }
        runCurrent()
        val replacement = launch { queue.replace { events += "new" } }
        runCurrent()
        assertTrue(events.isEmpty())
        advanceTimeBy(100)
        runCurrent()
        replacement.join()
        assertEquals(listOf("cleanup", "new"), events)
        queue.replace { delay(1000); events += "stale" }
        runCurrent()
        queue.stop()
        advanceTimeBy(1000)
        runCurrent()
        assertEquals(listOf("cleanup", "new"), events)
    }
}
