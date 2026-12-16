package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

/**
 * Sääntöpohjainen varatavutus: vokaaliytimet jaetaan pitkien vokaalien ja diftongien
 * mukaan, ja ytimien välisistä konsonanteista viimeinen aloittaa seuraavan tavun.
 * Yhdyssanojen ja vierasnimien poikkeukset voi määritellä sanamuotojen tavutuksella.
 */
object FinnishSyllabifier {
    private const val vowels = "aeiouyäö"
    private val diphthongs = setOf(
        "ai", "ei", "oi", "ui", "yi", "äi", "öi",
        "au", "eu", "iu", "ou", "ey", "iy", "äy", "öy", "ie", "uo", "yö",
    )
    private val word = Regex("\\p{L}+")
    private val openingDiphthongs = setOf("ie", "uo", "yö")

    /** Säilyttää sanarajat, jotta puhe voi pitää sanojen välissä pidemmän tauon kuin tavujen välissä. */
    fun syllabify(text: String, forms: WordForms = WordForms()): List<List<String>> {
        if (forms.syllables.isNotBlank()) {
            return forms.syllables.trim().split(Regex("\\s+")).mapNotNull { explicit ->
                word.findAll(explicit).map { it.value }.toList().takeIf { it.isNotEmpty() }
            }
        }
        return word.findAll(text).map { splitWord(it.value) }.toList()
    }

    fun display(words: List<List<String>>): String = words.joinToString(" ") { it.joinToString("-") }

    private fun splitWord(value: String): List<String> {
        val lower = value.map { it.lowercaseChar() }
        val starts = mutableListOf(0)
        var index = 0
        var previousVowelEnd = -1
        while (index < lower.size) {
            if (lower[index] !in vowels) {
                index++
                continue
            }
            if (previousVowelEnd >= 0) {
                starts += if (index > previousVowelEnd) index - 1 else index
            }
            val first = lower[index++]
            val pair = "$first${lower.getOrNull(index)}"
            // Monikon genetiivin lopun -i-en jakautuu (pa-pe-ri-en), mutta tien ei.
            val pluralGenitive = pair == "ie" && previousVowelEnd >= 0 &&
                index + 2 == lower.size && lower.last() == 'n'
            // Avautuva diftongi voi alkaa sanan keskeltä (huo-ne), mutta ei yleensä
            // toisen ytimen vieressä (ri-en) tai i-loppuisen diftongin edellä (pu-oi).
            val splitOpeningDiphthong = pair in openingDiphthongs &&
                (index - 1 == previousVowelEnd || lower.getOrNull(index + 1) == 'i')
            if (index < lower.size && lower[index] in vowels &&
                (lower[index] == first ||
                    pair in diphthongs && !pluralGenitive && !splitOpeningDiphthong)
            ) index++
            previousVowelEnd = index
        }
        return starts.mapIndexed { i, start -> value.substring(start, starts.getOrNull(i + 1) ?: value.length) }
    }
}
