package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class FinnishInflectionSuggesterTest {
    @Test
    fun pronounsUseTheirIrregularStems() {
        mapOf(
            "Minä" to listOf("minun", "minua", "minulle", "minulla", "minusta"),
            "sinä" to listOf("sinun", "sinua", "sinulle", "sinulla", "sinusta"),
            "hän" to listOf("hänen", "häntä", "hänelle", "hänellä", "hänestä"),
            "me" to listOf("meidän", "meitä", "meille", "meillä", "meistä"),
            "te" to listOf("teidän", "teitä", "teille", "teillä", "teistä"),
            "he" to listOf("heidän", "heitä", "heille", "heillä", "heistä"),
            "tämä" to listOf("tämän", "tätä", "tälle", "tällä", "tästä", "tähän"),
            "tuo" to listOf("tuon", "tuota", "tuolle", "tuolla", "tuosta", "tuohon"),
            "se" to listOf("sen", "sitä", "sille", "sillä", "siitä", "siihen"),
        ).forEach { (word, expected) ->
            assertEquals(word, expected, FinnishInflectionSuggester.suggest(word))
        }
    }

    @Test
    fun allSupportedVerbsHaveDictionaryFormsRatherThanInfinitiveSuffixes() {
        mapOf(
            "olla" to "olen", "haluta" to "haluan", "mennä" to "menen", "tulla" to "tulen",
            "Syödä" to "syön", "juoda" to "juon", "nukkua" to "nukun", "leikkiä" to "leikin",
            "pelata" to "pelaan", "katsoa" to "katson", "kuunnella" to "kuuntelen",
            "lukea" to "luen", "piirtää" to "piirrän", "ottaa" to "otan", "antaa" to "annan",
            "auttaa" to "autan", "pitää" to "pidän", "tykätä" to "tykkään",
            "sattua" to "sattuu", "tarvita" to "tarvitsen", "voida" to "voin", "saada" to "saan",
            "tehdä" to "teen", "nähdä" to "näen", "sanoa" to "sanon", "tietää" to "tiedän",
            "Ajatella" to "ajattelen",
        ).forEach { (word, expected) ->
            val forms = FinnishInflectionSuggester.suggest(word)
            assertTrue("$word: $forms", expected in forms)
            assertEquals(forms.distinct(), forms)
            assertTrue(forms.all { it.isNotBlank() && it == it.trim().lowercase(Locale.ROOT) })
        }
        assertTrue(FinnishInflectionSuggester.suggest("Syödä").containsAll(listOf("syöt", "söin", "syödään")))
        assertTrue(FinnishInflectionSuggester.suggest("Ajatella").containsAll(listOf("ajattelee", "ajattelin", "ajatellaan")))
        assertFalse("syödän" in FinnishInflectionSuggester.suggest("Syödä"))
        assertFalse("ajatellan" in FinnishInflectionSuggester.suggest("Ajatella"))
    }

    @Test
    fun regularNounFallbackRespectsVowelHarmony() {
        assertEquals(listOf("omenan", "omenaa", "omenalle", "omenaan"), FinnishInflectionSuggester.suggest("Omena"))
        assertEquals(listOf("kynän", "kynää", "kynälle", "kynään"), FinnishInflectionSuggester.suggest("Kynä"))
        assertEquals(listOf("kameran", "kameraa", "kameralle", "kameraan"), FinnishInflectionSuggester.suggest("kamera"))
        assertEquals(listOf("hymyn", "hymyä", "hymylle", "hymyyn"), FinnishInflectionSuggester.suggest("hymy"))
    }

    @Test
    fun everydayNounsUseCorrectGradationAndIrregularStems() {
        mapOf("vesi" to "vettä", "leipä" to "leivän", "maito" to "maidon",
            "ruoka" to "ruoan", "koti" to "kotona", "käsi" to "kättä",
            "lapsi" to "lasta", "perhe" to "perhettä", "veli" to "veljen",
            "apu" to "apua", "tauko" to "tauolle", "kipu" to "kipua",
        ).forEach { (word, expected) ->
            assertTrue(word, expected in FinnishInflectionSuggester.suggest(word))
        }
    }

    @Test
    fun doesNotBlindlyGuessUnknownVerbsOrComplicatedNounsOrPhrases() {
        listOf("", "  ", "a", "xyz", "42", "haluan vettä", "syödä!", "puhua", "palata",
            "kävellä", "purra", "panna", "juosta", "vene", "meri", "pankki", "osoite",
        ).forEach { assertTrue(it, FinnishInflectionSuggester.suggest(it).isEmpty()) }
    }

    @Test
    fun normalizesTrimCaseAndUnicodeWithoutDependingOnDeviceLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals(FinnishInflectionSuggester.suggest("minä"), FinnishInflectionSuggester.suggest("  MINA\u0308  "))
        } finally {
            Locale.setDefault(original)
        }
    }
}
