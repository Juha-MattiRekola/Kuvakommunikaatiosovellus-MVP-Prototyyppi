package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.junit.Assert.*
import org.junit.Test

class FinnishSyllabifierTest {
    @Test fun `preserves medial diphthongs and splits doubles and hiatus`() {
        mapOf(
            "olohuone" to listOf("o", "lo", "huo", "ne"),
            "jumppapallo" to listOf("jump", "pa", "pal", "lo"),
            "pistorasia" to listOf("pis", "to", "ra", "si", "a"),
            "työhuone" to listOf("työ", "huo", "ne"),
            "sanomalehti" to listOf("sa", "no", "ma", "leh", "ti"),
            "puhelimien" to listOf("pu", "he", "li", "mi", "en"),
            "tien" to listOf("tien"),
            "kotimielinen" to listOf("ko", "ti", "mie", "li", "nen"),
        ).forEach { (word, expected) ->
            assertEquals(word, expected, FinnishSyllabifier.syllabify(word).single())
        }
    }

    @Test fun `splits vowel nuclei and consonants without losing letters or case`() {
        mapOf(
            "omena" to "o-me-na", "auto" to "au-to", "kissa" to "kis-sa",
            "Ruoka ja juoma" to "Ruo-ka ja juo-ma", "Ei" to "Ei", "Puu" to "Puu",
            "Juusto" to "Juus-to", "kyllä" to "kyl-lä", "yö" to "yö",
            "äiti" to "äi-ti", "öisin" to "öi-sin", "tyttö" to "tyt-tö",
            "saippua" to "saip-pu-a", "apua" to "a-pu-a", "koira" to "koi-ra",
            "koulu" to "kou-lu", "keittiö" to "keit-ti-ö", "tie" to "tie",
            "laulu" to "lau-lu", "kauan" to "kau-an", "vaikea" to "vai-ke-a",
            "antaa" to "an-taa", "pankki" to "pank-ki", "teatteri" to "te-at-te-ri",
            "paperien" to "pa-pe-ri-en", "saippuoita" to "saip-pu-oi-ta",
            "eriytyä" to "e-riy-ty-ä",
            "hymynaama" to "hy-my-naa-ma", "jalkapallo" to "jal-ka-pal-lo",
            "koululainen" to "kou-lu-lai-nen", "hammasharja" to "ham-mas-har-ja",
            "leikkipuisto" to "leik-ki-puis-to", "sateenvarjo" to "sa-teen-var-jo",
            "tietokone" to "tie-to-ko-ne",
        ).forEach { (text, expected) ->
            assertEquals(text, expected, FinnishSyllabifier.display(FinnishSyllabifier.syllabify(text)))
        }
    }

    @Test fun `syllables never duplicate or discard letters in common compounds`() {
        listOf("hymynaama", "jalkapallo", "hammasharja", "sateenvarjo", "tietokone", "leikkipuisto").forEach { word ->
            val syllables = FinnishSyllabifier.syllabify(word).single()
            assertTrue(syllables.all { it.isNotEmpty() })
            assertEquals(word, syllables.joinToString(""))
        }
    }

    @Test fun `explicit WordFormsParser syllables override rules including compound boundaries`() {
        val forms = WordFormsParser.parse("""{"syllables":"lin-ja-au-to, a-pu-a!","inflections":["auto"]}""")
        val actual = FinnishSyllabifier.syllabify("Linja-auto apua", forms)
        assertEquals(listOf(listOf("lin", "ja", "au", "to"), listOf("a", "pu", "a")), actual)
        assertEquals("lin-ja-au-to a-pu-a", FinnishSyllabifier.display(actual))
        assertEquals(listOf(listOf("o", "me", "na")),
            FinnishSyllabifier.syllabify("omena", WordFormsParser.parse("""{"syllables":"  "}""")))
    }

    @Test fun `handles whitespace punctuation hyphenated names and empty input`() {
        assertEquals("Ruo-ka ja juo-ma",
            FinnishSyllabifier.display(FinnishSyllabifier.syllabify("  Ruoka,\tja\njuoma! ")))
        assertEquals(listOf(listOf("An", "na"), listOf("Mai", "ja")),
            FinnishSyllabifier.syllabify("Anna-Maija"))
        listOf("", " \n ", "123!").forEach { assertTrue(FinnishSyllabifier.syllabify(it).isEmpty()) }
        assertEquals(listOf(listOf("brr")), FinnishSyllabifier.syllabify("brr"))
        val unicodeName = "İİİa"
        assertEquals(unicodeName, FinnishSyllabifier.syllabify(unicodeName).flatten().joinToString(""))
    }

    @Test fun `every Finnish diphthong and long vowel stays together`() {
        listOf(
            "ai", "ei", "oi", "ui", "yi", "äi", "öi", "au", "eu", "iu", "ou",
            "ey", "iy", "äy", "öy", "ie", "uo", "yö", "aa", "ee", "ii", "oo", "uu", "yy", "ää", "öö",
        ).forEach { assertEquals(listOf(listOf(it)), FinnishSyllabifier.syllabify(it)) }
    }

    @Test fun `speech text never sends abbreviation-like syllables or punctuation to TTS`() {
        assertEquals("koh", TtsSyllablePronunciationSanitizer.sanitize("ko"))
        assertEquals("koh", TtsSyllablePronunciationSanitizer.sanitize("-ko."))
        assertEquals("tois", TtsSyllablePronunciationSanitizer.sanitize("Tois-"))
        assertEquals("tai", TtsSyllablePronunciationSanitizer.sanitize("tai"))
        val syllables = FinnishSyllabifier.syllabify("Toistaisitko uudelleen").flatten()
        assertTrue(syllables.map(TtsSyllablePronunciationSanitizer::sanitize).none {
            it.contains('.') || it.contains('-') || it.contains('\u00AD')
        })
    }
}
