package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class TtsSyllablePronunciationSanitizerTest {
    @Test fun `known open syllables receive an h ending`() {
        val collisions = "ko ka to ma ti ke pe la su no do go so me he be we".split(" ")
        collisions.forEach { syllable ->
            assertEquals(syllable, "${syllable}h", sanitize(syllable))
        }
    }

    @Test fun `English tokens units and Finnish abbreviations have explicit safe pronunciations`() {
        val collisions = (
            "ok in on is it my by up us of or at as an if " +
                "mm cm km kg dl ml cl kr ym em es ns ts vs klo jne esim " +
                "ks nk os ed ao ap ip ry oy ab kk vk pv eu yk nro vrt tms yms mg ps"
            ).split(" ")
        collisions.forEach { syllable ->
            val vowelInitial = syllable in setOf("ok", "in", "on", "is", "it", "up", "us",
                "of", "or", "at", "as", "an", "if")
            assertEquals(syllable, if (vowelInitial) syllable + syllable.last() else "${syllable}h", sanitize(syllable))
            assertNotEquals(syllable, sanitize(syllable))
            assertTrue(sanitize(syllable).all(Char::isLetter))
        }
    }

    @Test fun `lowercases with Finnish locale and removes everything except letters`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale("tr", "TR"))
            assertEquals("tih", sanitize("TI"))
            assertEquals("äöå", sanitize(" Ä-Ö.Å!? 123\u00AD"))
            assertEquals("koh", sanitize("-KO.\u00AD"))
            assertEquals("mai", sanitize("Mai—!?"))
            listOf("", " \n\t ", "123!?-\u00AD", "🙂").forEach {
                assertEquals("", sanitize(it))
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test fun `normal words and noncolliding syllables remain unchanged`() {
        listOf("mai", "ruo", "juo", "kou", "lu", "ja", "tai", "tois", "omena",
            "maito", "koti", "koulu", "ruoka", "juoma", "kissa", "kyllä", "äiti", "yö"
        ).forEach { assertEquals(it, sanitize(it)) }
    }

    @Test fun `pronunciation never changes original visible syllables`() {
        mapOf(
            "Mai-to" to listOf("mai", "toh"),
            "Ruo-ka ja juo-ma" to listOf("ruo", "kah", "ja", "juo", "mah"),
            "Ko-ti ja kou-lu" to listOf("koh", "tih", "ja", "kou", "lu"),
        ).forEach { (display, expected) ->
            val words = FinnishSyllabifier.syllabify(
                "ignored",
                WordForms(syllables = display),
            )
            val original = words.map { it.toList() }
            assertEquals(expected, words.flatten().map(::sanitize))
            assertEquals(original, words)
            assertEquals(display, FinnishSyllabifier.display(words))
        }
    }

    private fun sanitize(syllable: String) = TtsSyllablePronunciationSanitizer.sanitize(syllable)
}
