package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Punctuation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Word
import org.junit.Assert.assertEquals
import org.junit.Test

class FinnishSentenceComposerTest {
    @Test fun `common requests use a question mark and the correct object case`() {
        assertSentence("Antaisitko omenan?", "Antaisitko", "Omena")
        assertSentence("Saisinko vettä?", "Saisinko", "Vesi")
        assertSentence("Saisinko maitoa?", "Saisinko", "Maito")
        assertSentence("Voitko antaa omenan?", "Voitko antaa", "Omena")
    }

    @Test fun `common verbs govern the following noun or place`() {
        assertSentence("Haluan omenan", "Haluan", "Omena")
        assertSentence("Juon vettä", "Juon", "Vesi")
        assertSentence("Tykkään omenasta", "Tykkään", "Omena")
        assertSentence("Pidän maidosta", "Pidän", "Maito")
        assertSentence("Menen kotiin", "Menen", "Koti")
        assertSentence("Menen kouluun", "Menen", "Koulu")
        assertSentence("Menen vessaan", "Menen", "Vessa")
        assertSentence("Olen kotona", "Olen", "Koti")
        assertSentence("Olen koulussa", "Olen", "Koulu")
        assertSentence("Olen täällä", "Olen", "Täällä")
    }

    @Test fun `pronouns conjugate known infinitives`() {
        assertSentence("Minä haluan omenan", "Minä", "Haluta", "Omena")
        assertSentence("Minä menen kotiin", "Minä", "Mennä", "Koti")
        assertSentence("Me menemme kouluun", "Me", "Mennä", "Koulu")
    }

    @Test fun `punctuation is attached to each card and character ranges match the sentence`() {
        val result = FinnishSentenceComposer.compose(listOf(
            Word("hei", punctuation = listOf(Punctuation.COMMA)),
            Word("Mitä"), Word("Kuuluu", punctuation = listOf(Punctuation.QUESTION)),
            Word("hyvää", punctuation = listOf(Punctuation.PERIOD)),
            Word("kiitos", punctuation = listOf(Punctuation.EXCLAMATION)),
            Word("nähdään"),
        ))
        assertEquals("Hei, mitä kuuluu? Hyvää. Kiitos! Nähdään", result.text)
        assertEquals(listOf("Hei,", "mitä", "kuuluu?", "Hyvää.", "Kiitos!", "Nähdään"),
            result.parts.map { result.text.substring(it.start, it.endExclusive) })
    }

    @Test fun `an explicit inflection or final punctuation wins over automation`() {
        val words = listOf(Word("Antaisitko"),
            Word("Omenan", explicitForm = true, punctuation = listOf(Punctuation.EXCLAMATION)))
        assertEquals("Antaisitko omenan!", FinnishSentenceComposer.compose(words).text)
        assertEquals("Antaisitko omenoita?", FinnishSentenceComposer.compose(
            listOf(Word("Antaisitko"), Word("omenoita", explicitForm = true)),
        ).text)
        assertEquals("Haluan omena", FinnishSentenceComposer.compose(
            listOf(Word("Haluan"), Word("omena", explicitForm = true)),
        ).text)
    }

    private fun assertSentence(expected: String, vararg words: String) {
        assertEquals(expected, FinnishSentenceComposer.compose(words.map { Word(it) }).text)
    }
}
