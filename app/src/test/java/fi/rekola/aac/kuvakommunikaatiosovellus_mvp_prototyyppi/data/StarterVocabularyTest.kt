package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class StarterVocabularyTest {
    private val vocabulary = StarterVocabulary

    @Test
    fun hasRootFourCategoriesAndTwentyFiveCards() {
        val root = vocabulary.folders.single { it.id == 1L }
        assertEquals("Aloitussivu", root.title)
        assertNull(root.parentId)
        assertEquals("GRID", root.pageType)
        assertEquals(5, vocabulary.folders.size)
        assertEquals(
            listOf("Ruoka ja juoma", "Toiminta", "Tunteet", "Koti ja koulu"),
            vocabulary.folders.filter { it.parentId == root.id }.sortedBy { it.sortOrder }.map { it.title },
        )
        val core = vocabulary.cards.filter { it.isCoreWord }
        assertEquals(
            listOf("Kyllä", "Ei", "Tein virheen", "Toistaisitko uudelleen", "Tarvitsen apua"),
            core.sortedBy { it.sortOrder }.map { it.label },
        )
        assertTrue(core.all { it.folderId == root.id })
        assertFalse(vocabulary.cards.any { it.folderId == root.id && !it.isCoreWord })
        assertEquals(25, vocabulary.cards.size)
        vocabulary.folders.filter { it.id != root.id }.forEach { folder ->
            assertEquals(5, vocabulary.cards.count { it.folderId == folder.id && !it.isCoreWord })
        }
        assertEquals(vocabulary.folders.size, vocabulary.folders.map { it.id }.toSet().size)
        assertEquals(vocabulary.cards.size, vocabulary.cards.map { it.id }.toSet().size)
        assertTrue(vocabulary.folders.none { it.isDeleted })
        assertTrue(vocabulary.cards.none { it.isDeleted })
    }

    @Test
    fun everyItemHasExactlyOneSymbolAndEveryCardHasWordForms() {
        assertEquals(30, vocabulary.images.size)
        assertEquals(vocabulary.images.size, vocabulary.images.map { it.id }.toSet().size)
        vocabulary.folders.forEach { folder ->
            assertEquals(1, vocabulary.images.count { it.folderId == folder.id })
        }
        vocabulary.cards.forEach { card ->
            assertEquals(1, vocabulary.images.count { it.cardId == card.id })
            assertTrue(vocabulary.folders.any { it.id == card.folderId })
            assertEquals(card.label, card.speechText)
            assertTrue(card.wordForms!!.contains("\"syllables\":"))
            assertTrue(card.wordForms.contains("\"inflections\":["))
        }
        vocabulary.images.forEach {
            assertTrue(it.imagePath.matches(Regex("icon:[a-z_]+")))
            assertTrue((it.folderId == null) != (it.cardId == null))
        }
    }

    @Test
    fun textContrastIsAtLeastThreeToOne() {
        vocabulary.folders.forEach { assertContrast(it.title, it.bgColor, it.textColor) }
        vocabulary.cards.forEach { assertContrast(it.label, it.bgColor, it.textColor) }
    }

    @Test
    fun imageMustHaveExactlyOneOwner() {
        assertThrows(IllegalArgumentException::class.java) { KuvaresurssiEntity(imagePath = "icon:home") }
        assertThrows(IllegalArgumentException::class.java) {
            KuvaresurssiEntity(folderId = 1, cardId = 1, imagePath = "icon:home")
        }
    }

    private fun assertContrast(label: String, background: Int, text: Int) {
        assertEquals(255, background ushr 24)
        assertEquals(255, text ushr 24)
        val first = luminance(background)
        val second = luminance(text)
        val ratio = (max(first, second) + 0.05) / (min(first, second) + 0.05)
        assertTrue("$label: $ratio", ratio >= 3.0)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 255) / 255.0
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
}
