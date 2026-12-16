package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishInflectionSuggester.NominalCase
import java.util.Locale

/**
 * Muotoilee lyhyen kuvaviestin paikallisesti. Käyttäjän valitsemaa muotoa tai tuntematonta
 * sanaa ei taivuteta. Osien merkkirajat lasketaan lopputekstistä puhekorostusta varten.
 */
object FinnishSentenceComposer {
    enum class Punctuation(val symbol: Char, val endsSentence: Boolean, val label: String) {
        COMMA(',', false, "Pilkku"),
        PERIOD('.', true, "Piste"),
        QUESTION('?', true, "Kysymysmerkki"),
        EXCLAMATION('!', true, "Huutomerkki"),
    }

    data class Word(
        val text: String,
        val explicitForm: Boolean = false,
        val punctuation: List<Punctuation> = emptyList(),
    )

    data class Part(val text: String, val start: Int, val endExclusive: Int)
    data class Sentence(val text: String, val parts: List<Part>)

    private val subjects = listOf("minä", "sinä", "hän", "me", "te", "he")
    private val requestVerbs = setOf("antaisitko", "saisinko", "voitko antaa")
    private val objectVerbs = setOf("haluan", "haluat", "haluaa", "haluamme", "haluatte", "haluavat",
        "haluaisin", "syön", "syöt", "syö", "syömme", "syötte", "syövät",
        "juon", "juot", "juo", "juomme", "juotte", "juovat",
        "otan", "otat", "ottaa", "otamme", "otatte", "ottavat",
        "tarvitsen", "tarvitset", "tarvitsee", "tarvitsemme", "tarvitsette", "tarvitsevat")
    private val likingVerbs = setOf("tykkään", "tykkäät", "tykkää", "tykkäämme", "tykkäätte", "tykkäävät",
        "pidän", "pidät", "pitää", "pidämme", "pidätte", "pitävät")
    private val motionVerbs = setOf("menen", "menet", "menee", "menemme", "menette", "menevät")
    private val locationVerbs = setOf("olen", "olet", "on", "olemme", "olette", "ovat")
    private val places = setOf("koti", "koulu", "vessa", "puisto", "kauppa", "huone", "päiväkoti", "talo", "meri")
    private val massNouns = setOf("vesi", "maito", "mehu", "leipä", "ruoka", "kahvi", "tee", "riisi", "raha", "apu")

    fun compose(words: List<Word>): Sentence {
        val text = StringBuilder()
        var sentenceStart = true
        var question = false
        var previousWord = ""
        val parts = words.mapIndexed { index, word ->
            val original = word.text.trim()
            val base = original.lowercase(Locale.ROOT)
            val person = subjects.indexOf(previousWord)
            val inflected = if (word.explicitForm) original else
                (if (person >= 0) FinnishInflectionSuggester.presentOfKnownVerb(base, person) else null)
                    ?: inflectObject(base, previousWord)
                    ?: original
            if (inflected.lowercase(Locale.ROOT) in requestVerbs) question = true
            val cased = inflected.replaceFirstChar {
                if (sentenceStart) it.uppercase(Locale.ROOT) else it.lowercase(Locale.ROOT)
            }
            val punctuation = word.punctuation.joinToString("") { it.symbol.toString() }
            val endsSentence = word.punctuation.lastOrNull()?.endsSentence
                ?: (cased.lastOrNull()?.let { it in ".?!" } == true)
            val automatic = if (index == words.lastIndex && question && !endsSentence && punctuation.isEmpty() &&
                !cased.endsWith(',')) "?" else ""
            val label = cased + punctuation + automatic
            if (text.isNotEmpty() && label.isNotEmpty()) text.append(' ')
            val start = text.length
            text.append(label)
            if (label.isNotEmpty()) sentenceStart = endsSentence
            if (endsSentence) question = false
            // Edellisen lauseen verbi ei saa määrätä seuraavan sanan sijamuotoa.
            if (label.isNotEmpty()) previousWord = if (label.last() in ".?!,") ""
                else inflected.lowercase(Locale.ROOT)
            Part(label, start, text.length)
        }
        return Sentence(text.toString(), parts)
    }

    private fun inflectObject(base: String, verb: String): String? {
        val case = when {
            verb in requestVerbs || verb in objectVerbs ->
                if (base in massNouns) NominalCase.PARTITIVE else NominalCase.GENITIVE
            verb in likingVerbs -> NominalCase.ELATIVE
            verb in motionVerbs && base in places -> NominalCase.ILLATIVE
            verb in locationVerbs && base in places -> NominalCase.INESSIVE
            else -> return null
        }
        return FinnishInflectionSuggester.inflectKnownNominal(base, case)
    }
}
