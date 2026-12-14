package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.internalSymbols
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class SymbolSuggestionEngineTest {
    @Test
    fun requiresTwoCharactersAndIgnoresSurroundingWhitespaceAndCase() {
        listOf("", " ", "v", " v ", ".!").forEach {
            assertTrue(SymbolSuggestionEngine.suggest(it).isEmpty())
        }
        assertEquals(
            SymbolSuggestionEngine.suggest("vesi"),
            SymbolSuggestionEngine.suggest("  VESI  "),
        )
    }

    @Test
    fun synonymsAndFinnishStemsFindRealSymbols() {
        mapOf(
            "vesi" to "water_drop", "juoda" to "local_drink", "jano" to "water_drop",
            "ruokaa" to "restaurant", "syödä" to "restaurant", "nälkä" to "restaurant",
            "wc" to "wc", "potta" to "wc", "kotona" to "home", "talo" to "home",
            "koulussa" to "school", "kirjan" to "menu_book", "lukea" to "menu_book",
            "leikkiä" to "toys", "palloa" to "sports_soccer", "perhe" to "people",
            "äiti" to "people", "iloinen" to "sentiment_satisfied",
            "surullinen" to "sentiment_dissatisfied", "vihainen" to "mood_bad",
            "pelko" to "sentiment_very_dissatisfied", "kyllä" to "check",
            "ei" to "close", "auttaa" to "sos", "tauko" to "bedtime",
            "kipu" to "local_hospital", "sattuu" to "local_hospital",
        ).forEach { (query, id) ->
            assertTrue("$query should suggest $id",
                SymbolSuggestionEngine.suggest(query).any { it.imagePath == "icon:$id" })
        }
        assertEquals(listOf("icon:close"), SymbolSuggestionEngine.suggest("ei").map { it.imagePath })
        assertTrue(SymbolSuggestionEngine.suggest("tuntematonsana").isEmpty())
    }

    @Test
    fun catalogLabelsResolveToTheActualBuiltInIdentifiersWithoutLoadingVectors() {
        internalSymbols.forEach { symbol ->
            assertEquals("icon:${symbol.id}", SymbolSuggestionEngine.suggest(symbol.label).first().imagePath)
        }
        val validPaths = internalSymbols.map { "icon:${it.id}" }.toSet()
        listOf("syö", "juo", "ko", "le", "pe", "ki", "ta").forEach { query ->
            val paths = SymbolSuggestionEngine.suggest(query).map { it.imagePath }
            assertTrue(paths.size <= 5)
            assertEquals(paths.distinct(), paths)
            assertTrue(paths.all { it in validPaths })
        }
    }

    @Test
    fun namedImagesAreRankedDeduplicatedAndLimitedWithoutMutatingTheInput() {
        val images = listOf(
            NamedImage("Vesi", "images/my-water.jpg"),
            NamedImage("Vesi", "images/my-water.jpg"),
            NamedImage("Vesipullo", "images/bottle.jpg"),
            NamedImage("Vesi", ""),
            NamedImage("", "images/unnamed.jpg"),
        ) + (1..10).map { NamedImage("Vesihana $it", "images/tap-$it.jpg") }
        val original = images.toList()
        val result = SymbolSuggestionEngine.suggest("vesi", images)
        assertEquals(NamedImage("Vesi", "images/my-water.jpg"), result.first())
        assertEquals(5, result.size)
        assertEquals(result.size, result.map { it.imagePath }.distinct().size)
        assertEquals(original, images)
        assertEquals("images/tap-10.jpg", SymbolSuggestionEngine.suggest("Vesihana 10", images).first().imagePath)
    }

    @Test
    fun normalizationDoesNotDependOnDeviceLocaleAndSupportsComposedLetters() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("icon:home", SymbolSuggestionEngine.suggest("KOTI").first().imagePath)
            assertEquals("icon:check", SymbolSuggestionEngine.suggest("KYLLA\u0308").first().imagePath)
        } finally {
            Locale.setDefault(original)
        }
    }
}
