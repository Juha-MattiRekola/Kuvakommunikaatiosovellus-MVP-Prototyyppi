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
    fun rejectsEmptyNonWordsAndPhrases() {
        listOf("", "  ", "a", "xzz", "42", "haluan vettä", "syödä!",
        ).forEach { assertTrue(it, FinnishInflectionSuggester.suggest(it).isEmpty()) }
    }

    @Test fun expandedEverydayVocabularyIncludesGradationVerbsAndAdjectives() {
        mapOf(
            "koti" to listOf("kodin", "kotia", "kotiin"),
            "maito" to listOf("maidon", "maitoa", "maidolle"),
            "vesi" to listOf("veden", "vettä", "veteen"),
            "käsi" to listOf("käden", "kättä", "kädelle"),
            "ruoka" to listOf("ruoan", "ruokaa", "ruoalle"),
            "leipä" to listOf("leivän", "leipää", "leivälle"),
            "sukka" to listOf("sukan", "sukkaa", "sukalle"),
            "kenkä" to listOf("kengän", "kenkää", "kengälle"),
            "paita" to listOf("paidan", "paitaa", "paidalle"),
            "sänky" to listOf("sängyn", "sänkyä", "sängylle"),
            "opettaja" to listOf("opettajan", "opettajaa", "opettajalle"),
            "puhua" to listOf("puhun", "puhuu", "puhutaan"),
            "odottaa" to listOf("odotan", "odottaa", "odotetaan"),
            "pieni" to listOf("pienen", "pientä", "pienelle"),
            "hyvä" to listOf("hyvän", "hyvää", "parempi"),
            "märkä" to listOf("märän", "märkää", "märälle"),
        ).forEach { (word, expected) ->
            assertTrue("$word: ${FinnishInflectionSuggester.suggest(word)}",
                FinnishInflectionSuggester.suggest(word).containsAll(expected))
        }
        listOf("koulu", "jalka", "kukka", "äiti", "isä", "kirja", "pallo", "auto", "bussi",
            "vessa", "mehu", "lelu", "koira", "kissa", "puhelin", "kaveri").forEach {
            assertTrue(it, FinnishInflectionSuggester.suggest(it).size >= 3)
        }
    }

    @Test fun unknownStemsUseNounClassesAndVowelHarmony() {
        mapOf(
            "möpönen" to listOf("möpösen", "möpöstä", "möpöselle"),
            "mupanen" to listOf("mupasen", "mupasta", "mupaselle"),
            "mupus" to listOf("mupuksen", "mupusta", "mupukselle"),
            "möpys" to listOf("möpyksen", "möpystä", "möpykselle"),
            "mupos" to listOf("mupoksen", "muposta", "mupokselle"),
            "möpös" to listOf("möpöksen", "möpöstä", "möpökselle"),
            "mupuus" to listOf("mupuuden", "mupuutta", "mupuudelle"),
            "möpöys" to listOf("möpöyden", "möpöyttä", "möpöydelle"),
            "mupin" to listOf("mupimen", "mupinta", "mupimelle"),
            "mepi" to listOf("mepin", "mepiä", "mepille", "mepiin"),
            "möpö" to listOf("möpön", "möpöä", "möpölle", "möpöön"),
            "moppa" to listOf("mopan", "moppaa", "mopalle", "moppaan"),
        ).forEach { (word, expected) -> assertEquals(word, expected, FinnishInflectionSuggester.suggest(word)) }
    }

    @Test fun unknownInfinitivesUsePersonalFormsInsteadOfNounSuffixes() {
        mapOf(
            "mupua" to listOf("mupun", "muput", "mupuu", "mupumme", "muputte", "mupuvat"),
            "möpyä" to listOf("möpyn", "möpyt", "möpyy", "möpymme", "möpytte", "möpyvät"),
            "mupata" to listOf("mupaan", "mupaat", "mupaa", "mupaamme", "mupaatte", "mupaavat"),
            "möpätä" to listOf("möpään", "möpäät", "möpää", "möpäämme", "möpäätte", "möpäävät"),
        ).forEach { (word, expected) -> assertEquals(word, expected, FinnishInflectionSuggester.suggest(word)) }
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
