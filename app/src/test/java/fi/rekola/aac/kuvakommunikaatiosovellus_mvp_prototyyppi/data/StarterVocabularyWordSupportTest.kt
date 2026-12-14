package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class StarterVocabularyWordSupportTest {
    @Test
    fun everyStarterCardHasCorrectExplicitSyllablesAndUsefulInflections() {
        val expected = mapOf(
            "Kyllä" to WordForms("kyl-lä", listOf("kyllä")),
            "Ei" to WordForms("ei", listOf("ei")),
            "Tein virheen" to WordForms("tein vir-heen", listOf("teen virheen", "tein virheen")),
            "Toistaisitko uudelleen" to WordForms("tois-tai-sit-ko uu-del-leen", listOf("toista", "toistaisitko")),
            "Tarvitsen apua" to WordForms("tar-vit-sen a-pu-a", listOf("tarvitsen apua", "tarvitsin apua")),
            "Vesi" to WordForms("ve-si", listOf("vesi", "vettä", "veden")),
            "Leipä" to WordForms("lei-pä", listOf("leipä", "leipää", "leivän")),
            "Omena" to WordForms("o-me-na", listOf("omena", "omenaa", "omenan")),
            "Maito" to WordForms("mai-to", listOf("maito", "maitoa", "maidon")),
            "Ruoka" to WordForms("ruo-ka", listOf("ruoka", "ruokaa", "ruoan")),
            "Leikkiä" to WordForms("leik-ki-ä", listOf("leikkiä", "leikin", "leikitään")),
            "Mennä" to WordForms("men-nä", listOf("mennä", "menen", "mennään")),
            "Nukkua" to WordForms("nuk-ku-a", listOf("nukkua", "nukun", "nukutaan")),
            "Syödä" to WordForms("syö-dä", listOf("syödä", "syön", "syödään")),
            "Juoda" to WordForms("juo-da", listOf("juoda", "juon", "juodaan")),
            "Iloinen" to WordForms("i-loi-nen", listOf("iloinen", "iloista", "iloisen")),
            "Surullinen" to WordForms("su-rul-li-nen", listOf("surullinen", "surullista", "surullisen")),
            "Vihainen" to WordForms("vi-hai-nen", listOf("vihainen", "vihaista", "vihaisen")),
            "Väsynyt" to WordForms("vä-sy-nyt", listOf("väsynyt", "väsynyttä", "väsyneen")),
            "Pelottaa" to WordForms("pe-lot-taa", listOf("pelottaa", "pelotti", "pelottava")),
            "Koti" to WordForms("ko-ti", listOf("koti", "kotona", "kotiin")),
            "Koulu" to WordForms("kou-lu", listOf("koulu", "koulussa", "kouluun")),
            "Vessa" to WordForms("ves-sa", listOf("vessa", "vessassa", "vessaan")),
            "Kirja" to WordForms("kir-ja", listOf("kirja", "kirjaa", "kirjan")),
            "Kaveri" to WordForms("ka-ve-ri", listOf("kaveri", "kaverin", "kaverille")),
        )
        val actual = StarterVocabulary.cards.associate { it.label to WordFormsParser.parse(it.wordForms) }
        assertEquals(expected, actual)
        actual.forEach { (label, forms) ->
            assertEquals(label.lowercase(Locale.ROOT), forms.syllables.replace("-", ""))
            assertTrue(forms.inflections.isNotEmpty())
            assertEquals(forms.inflections.distinct(), forms.inflections)
            assertEquals(forms, WordFormsParser.parse(WordFormsParser.format(forms)))
        }
    }
}
