package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WordFormsParserTest {
    @Test fun editingOneSupportFieldPreservesTheOtherAndLegacyShape() {
        val original = WordForms("o-me-na", listOf("omenan", "omenaa", "omenalle"))
        val raw = WordFormsParser.format(original)
        val syllablesChanged = WordFormsParser.parse(raw).copy(syllables = "oma-tavutus")
        assertEquals(original.inflections, WordFormsParser.parse(WordFormsParser.format(syllablesChanged)).inflections)
        val formsChanged = WordFormsParser.parse(raw).copy(inflections = listOf("oma muoto", "äitiä"))
        assertEquals("o-me-na", WordFormsParser.parse(WordFormsParser.format(formsChanged)).syllables)
        assertEquals(formsChanged, WordFormsParser.parse(WordFormsParser.format(formsChanged)))
        assertEquals("""{"syllables":"o-me-na","inflections":["omenan","omenaa","omenalle"]}""", raw)
        assertEquals(WordForms("o-me-na"), WordFormsParser.parse(
            WordFormsParser.format(original.copy(inflections = emptyList()))))
    }

    @Test
    fun readsEveryStarterCardAndRoundTripsWithoutChangingFinnishCharacters() {
        StarterVocabulary.cards.forEach { card ->
            val parsed = WordFormsParser.parse(card.wordForms)
            assertFalse(parsed.syllables.isBlank())
            assertTrue(parsed.inflections.isNotEmpty())
            assertEquals(parsed, WordFormsParser.parse(WordFormsParser.format(parsed)))
        }
        assertEquals(
            WordForms("ve-si", listOf("vesi", "vettä", "veden")),
            WordFormsParser.parse(StarterVocabulary.cards.single { it.label == "Vesi" }.wordForms),
        )
        assertEquals(
            "tar-vit-sen a-pu-a",
            WordFormsParser.parse(StarterVocabulary.cards.single { it.label == "Tarvitsen apua" }.wordForms).syllables,
        )
    }

    @Test
    fun missingAndEmptyDataProduceEmptySupport() {
        listOf(null, "", " \n\t", "{}", """{"syllables":"","inflections":[]}""").forEach {
            assertEquals(WordForms(), WordFormsParser.parse(it))
        }
        assertEquals(WordForms("ei"), WordFormsParser.parse("""{"syllables":"ei"}"""))
        assertEquals(WordForms(inflections = listOf("ei")),
            WordFormsParser.parse("""{"inflections":["ei"]}"""))
    }

    @Test
    fun supportsWhitespaceReorderedKeysAndUnicodeEscapes() {
        assertEquals(
            WordForms("kyl-lä", listOf("kyllä")),
            WordFormsParser.parse(" { \"inflections\" : [ \"kyll\\u00e4\" ], \"syllables\" : \"kyl-lä\" } \n"),
        )
    }

    @Test
    fun formattingEscapesQuotesSlashesControlCharactersAndSurrogatePairs() {
        val forms = WordForms("a\"b\\c/\n\r\t\b\u000C\u0001", listOf("😀", "", "\"vesi\"", "vettä"))
        assertEquals(forms, WordFormsParser.parse(WordFormsParser.format(forms)))
        assertEquals(WordForms("😀"), WordFormsParser.parse("""{"syllables":"\ud83d\ude00"}"""))
        assertEquals(WordForms("a/b"), WordFormsParser.parse("""{"syllables":"a\/b"}"""))
    }

    @Test
    fun displaySelectsSyllablesInflectionsOrNoSupport() {
        val forms = WordForms("ve-si", listOf("vesi", "vettä", "veden"))
        assertEquals("", forms.display(WordSupportMode.OFF))
        assertEquals("ve-si", forms.display(WordSupportMode.SYLLABLES))
        assertEquals("vesi · vettä · veden", forms.display(WordSupportMode.INFLECTIONS))
        assertEquals("", WordForms().display(WordSupportMode.INFLECTIONS))
    }

    @Test
    fun malformedJsonWrongTypesAndUnsupportedFieldsAreExplicitErrors() {
        listOf(
            "null", "[]", "{", """{"syllables":3}""", """{"syllables":null}""",
            """{"inflections":"vesi"}""", """{"inflections":[1]}""",
            """{"syllables":"ve-si",}""", """{"inflections":["vesi",]}""",
            """{"syllables":"ve-si"}extra""", """{"other":[]}""",
            """{"syllables":"a","syllables":"b"}""",
            """{"syllables":"\q"}""", """{"syllables":"\u12"}""", """{"syllables":"\uZZZZ"}""",
            "{\"syllables\":\"a\nb\"}", "{\"syllables\":\"unfinished",
            "{\"syllables\":\"unfinished\\",
        ).forEach { invalid ->
            assertThrows(invalid, IllegalArgumentException::class.java) { WordFormsParser.parse(invalid) }
        }
    }
}
