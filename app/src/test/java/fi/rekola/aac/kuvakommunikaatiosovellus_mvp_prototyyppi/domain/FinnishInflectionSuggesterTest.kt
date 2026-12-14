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
            "Ajatella" to "ajattelen", "puhua" to "puhun", "kävellä" to "kävelen",
            "juosta" to "juoksen", "istua" to "istun", "seisoa" to "seison", "odottaa" to "odotan",
            "etsiä" to "etsin", "löytää" to "löydän", "avata" to "avaan", "sulkea" to "suljen",
            "pestä" to "pesen", "pukea" to "puen", "riisua" to "riisun", "palata" to "palaan",
            "purra" to "puren", "panna" to "panen", "oppia" to "opin", "kaatua" to "kaadun",
            "pysyä" to "pysyn",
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
        assertEquals(listOf("omenan", "omenaa", "omenassa", "omenasta", "omenaan", "omenalla", "omenalta", "omenalle"),
            FinnishInflectionSuggester.suggest("Omena"))
        assertEquals(listOf("kynän", "kynää", "kynässä", "kynästä", "kynään", "kynällä", "kynältä", "kynälle"),
            FinnishInflectionSuggester.suggest("Kynä"))
        assertEquals(listOf("kameran", "kameraa", "kamerassa", "kamerasta", "kameraan", "kameralla", "kameralta", "kameralle"),
            FinnishInflectionSuggester.suggest("kamera"))
        assertEquals(listOf("hymyn", "hymyä", "hymyssä", "hymystä", "hymyyn", "hymyllä", "hymyltä", "hymylle"),
            FinnishInflectionSuggester.suggest("hymy"))
    }

    @Test
    fun vowelClusterNominalsUseThePartitiveTaEndingWithVowelHarmony() {
        mapOf(
            "kuutio" to listOf("kuution", "kuutiota", "kuutiossa", "kuutiosta", "kuutioon", "kuutiolla", "kuutiolta", "kuutiolle"),
            "keittiö" to listOf("keittiön", "keittiötä", "keittiössä", "keittiöstä", "keittiöön", "keittiöllä", "keittiöltä", "keittiölle"),
            "radio" to listOf("radion", "radiota", "radiossa", "radiosta", "radioon", "radiolla", "radiolta", "radiolle"),
        ).forEach { (word, expected) ->
            assertEquals(word, expected, FinnishInflectionSuggester.suggest(word))
        }
        assertFalse("kuutioa" in FinnishInflectionSuggester.suggest("kuutio"))
        mapOf(
            "korkea" to "korkeata", "pimeä" to "pimeätä", "aavia" to "aaviata",
            "ääviä" to "ääviätä", "mupua" to "mupuata", "möpyä" to "möpyätä",
        ).forEach { (word, partitive) -> assertEquals(word, partitive, FinnishInflectionSuggester.suggest(word)[1]) }
    }

    @Test
    fun commonNounsUseTheCorrectStrongAndWeakStemsInLocalCases() {
        mapOf(
            "koti" to listOf("kodin", "kotia", "kodissa", "kodista", "kotiin", "kodilla", "kodilta", "kodille"),
            "vesi" to listOf("veden", "vettä", "vedessä", "vedestä", "veteen", "vedellä", "vedeltä", "vedelle"),
            "käsi" to listOf("käden", "kättä", "kädessä", "kädestä", "käteen", "kädellä", "kädeltä", "kädelle"),
            "sänky" to listOf("sängyn", "sänkyä", "sängyssä", "sängystä", "sänkyyn", "sängyllä", "sängyltä", "sängylle"),
        ).forEach { (word, expected) ->
            assertEquals(word, expected, FinnishInflectionSuggester.suggest(word).take(8))
        }
    }

    @Test
    fun commonVerbsIncludeAllSixPersonsInAllFourIndicativeTenses() {
        val forms = FinnishInflectionSuggester.suggest("Syödä")
        assertTrue(forms.containsAll(listOf(
            "syön", "syöt", "syö", "syömme", "syötte", "syövät",
            "söin", "söit", "söi", "söimme", "söitte", "söivät",
            "olen syönyt", "olet syönyt", "on syönyt", "olemme syöneet", "olette syöneet", "ovat syöneet",
            "olin syönyt", "olit syönyt", "oli syönyt", "olimme syöneet", "olitte syöneet", "olivat syöneet",
        )))
        assertTrue(FinnishInflectionSuggester.suggest("nukkua").containsAll(listOf("nukuin", "nukkui", "nukkuivat")))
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
        ).forEach { (word, expected) ->
            val forms = FinnishInflectionSuggester.suggest(word)
            assertEquals(word, 8, forms.size)
            assertTrue("$word: $forms", forms.containsAll(expected))
        }
    }

    @Test fun unknownInfinitivesUsePersonalFormsInsteadOfNounSuffixes() {
        mapOf(
            "muaa" to listOf("muan", "muat", "muaa", "muamme", "muatte", "muavat"),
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
