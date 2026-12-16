package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class TtsSyllablePronunciationSanitizerTest {
    @Test fun `keeps short safe syllables short and protects known problem syllables`() {
        "lo lu pa pu ne ni na hu ho ha ra re ri ro ru si sa se ta te tu va ve vi vo vu le li mo mu po pi ku ki ja jo"
            .split(" ").forEach { assertEquals(it, sanitize(it.uppercase())) }
        "ko ka to hy my ky ry py ma ti ke pe la su he me be we do go so by no ok ai au eu ie ui klo"
            .split(" ").forEach { assertEquals("${it}h", sanitize(it)) }
    }

    @Test fun `English homographs receive Finnish pronunciation support`() {
        mapOf("jump" to "jumpp", "just" to "justt", "jet" to "jett", "box" to "boks").forEach { (word, expected) ->
            assertEquals(expected, sanitize(word))
        }
        ("jump just jet job jam jog jug jazz ball play stop shop chat club bus cat dog car bar " +
            "run fun cup hat map top pop hot pot box bed red pen ten boy toy key ice web app").split(" ").forEach {
            assertNotEquals(it, sanitize(it))
            assertTrue(sanitize(it).all(Char::isLetter))
        }
    }

    @Test fun `every vowel consonant combination doubles its ending except safe native words`() {
        for (v in "aeiouyäö") for (c in "bcdfghjklmnpqrstvwxzšž") {
            val syllable = "$v$c"
            val expected = when (syllable) {
                "on", "en", "et" -> syllable
                "ok" -> "okh"
                else -> syllable + c
            }
            assertEquals(syllable, expected, sanitize(syllable))
        }
    }

    @Test fun `only known problem vowel pairs get modified`() {
        for (a in "aeiouyäö") for (b in "aeiouyäö") {
            val pair = "$a$b"
            val expected = if (pair in setOf("ai", "au", "eu", "ie", "ui", "oy", "ay", "ao")) "${pair}h" else pair
            assertEquals(pair, expected, sanitize(pair))
        }
    }

    @Test fun `every CCV syllable is protected without a word specific list`() {
        for (a in "bcdfghjklmnpqrstvwxzšž") for (b in "bcdfghjklmnpqrstvwxzšž") for (v in "aeiouyäö") {
            val syllable = "$a$b$v"
            assertEquals("${syllable}h", sanitize(syllable))
        }
    }

    @Test fun `Finnish and international abbreviations receive phonetic endings`() {
        mapOf(
            "min" to "minn", "max" to "maks", "sek" to "sekk", "esim" to "esimm",
            "per" to "perr", "tor" to "torr", "sun" to "sunn", "hel" to "hell", "mar" to "marr",
            "klo" to "kloh", "jne" to "jneh", "nro" to "nroh", "maa" to "maah",
            "eur" to "eurr", "huom" to "huomm", "oyj" to "oyjj", "eaa" to "eaah",
        ).forEach { (syllable, expected) -> assertEquals(expected, sanitize(syllable)) }
        ("jne esim tms yms kpl nro puh siv min max sek tun eur alv vrt huom alk lop kat kes " +
            "per lau sun maa tii tor tam hel huh tou hei elo syy lok mar jou mil mrd usd gbp " +
            "oyj eaa jaa ekr jkr tmi mm cm km kg dl ml cl mg kr ym ns ts vs oy ry ab ky ay tv cd pc wc ps vr pr " +
            "ks nk os ed ao ap ip kk vk pv yk").split(" ").forEach { syllable ->
            assertNotEquals(syllable, sanitize(syllable))
            assertTrue(sanitize(syllable).all(Char::isLetter))
        }
    }

    @Test fun `hymynaama has exactly four syllables and no repeated vowel nuclei`() {
        val words = FinnishSyllabifier.syllabify("hymynaama")
        assertEquals(listOf("hy", "my", "naa", "ma"), words.single())
        assertEquals(listOf("hyh", "myh", "naa", "mah"), words.single().map(::sanitize))
        assertEquals("hy-my-naa-ma", FinnishSyllabifier.display(words))
    }

    @Test fun `lowercases with Finnish locale and removes everything except letters`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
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
        listOf("mai", "ruo", "juo", "kou", "naa", "ja", "tai", "tois", "omena",
            "maito", "koti", "koulu", "ruoka", "juoma", "kissa", "kyllä", "äiti", "yö"
        ).forEach { assertEquals(it, sanitize(it)) }
    }

    @Test fun `pronunciation never changes original visible syllables`() {
        mapOf(
            "Mai-to" to listOf("mai", "toh"),
            "Ruo-ka ja juo-ma" to listOf("ruo", "kah", "ja", "juo", "mah"),
            "Ko-ti ja kou-lu" to listOf("koh", "tih", "ja", "kou", "lu"),
            "hy-my-naa-ma" to listOf("hyh", "myh", "naa", "mah"),
            "ai-ka au-to eu-ro ui-da" to listOf("aih", "kah", "auh", "toh", "euh", "ro", "uih", "da"),
            "o-lo-huo-ne jump-pa-pal-lo pis-to-ra-si-a" to
                listOf("o", "lo", "huo", "ne", "jumpp", "pa", "pal", "lo", "pis", "toh", "ra", "si", "a"),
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
