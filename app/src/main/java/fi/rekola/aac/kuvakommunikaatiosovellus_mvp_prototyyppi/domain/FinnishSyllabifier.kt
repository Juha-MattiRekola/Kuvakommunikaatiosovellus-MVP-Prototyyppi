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

    fun syllabify(text: String, forms: WordForms = WordForms()): List<List<String>> {
        if (forms.syllables.isNotBlank()) {
            return forms.syllables.trim().split(Regex("\\s+")).mapNotNull { explicit ->
                word.findAll(explicit).map { it.value }.toList().takeIf { it.isNotEmpty() }
            }
        }
        return word.findAll(text).map { splitWord(it.value) }.toList()
    }

    fun display(words: List<List<String>>): String = words.joinToString(" ") { it.joinToString("-") }

    /**
     * Puhesynteesille välitettävä tavu: pienet kirjaimet ilman viivoja ja pisteitä. Lyhenteenä
     * tulkittaviin tavuihin (esim. "ko" → "kyseessä oleva", "to" → "torstai") lisätään pehmeä
     * tavutusmerkki, jotta moottori ääntää tavun eikä laajenna sitä lyhenteeksi.
     */
    fun speechText(syllable: String): String {
        val clean = syllable.filter { it.isLetter() }.lowercase()
        return if (clean in abbreviationLike) "$clean$SOFT_HYPHEN" else clean
    }

    const val SOFT_HYPHEN = "\u00AD"

    private val abbreviationLike = setOf(
        "ko", "ks", "ns", "nk", "mm", "ym", "ts", "vs", "os", "em", "ed", "ao", "ap", "ip", "ry", "oy", "ab",
        "ma", "ti", "ke", "to", "pe", "la", "su", "kk", "vk", "pv", "kr", "eu", "yk", "nro", "klo", "vrt",
        "jne", "tms", "yms", "esim", "km", "kg", "mg", "ml", "cm", "dl", "ps",
    )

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
            if (index < lower.size && lower[index] in vowels &&
                (lower[index] == first ||
                    pair in diphthongs &&
                    (pair !in openingDiphthongs || previousVowelEnd < 0) &&
                    (pair != "iy" || previousVowelEnd >= 0))
            ) index++
            previousVowelEnd = index
        }
        return starts.mapIndexed { i, start -> value.substring(start, starts.getOrNull(i + 1) ?: value.length) }
    }
}
