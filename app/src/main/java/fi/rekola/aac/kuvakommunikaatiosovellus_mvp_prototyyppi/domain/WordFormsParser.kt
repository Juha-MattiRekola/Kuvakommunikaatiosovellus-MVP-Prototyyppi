package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import java.text.Normalizer
import java.util.Locale

private val finnishLocale = Locale.forLanguageTag("fi-FI")

data class WordForms(val syllables: String = "", val inflections: List<String> = emptyList()) {
    fun display(mode: WordSupportMode): String = when (mode) {
        WordSupportMode.OFF -> ""
        WordSupportMode.SYLLABLES -> syllables
        WordSupportMode.INFLECTIONS -> inflections.joinToString(" · ")
    }

    /** Säilyttää tutun valintajärjestyksen: uudet muodot lisätään käsin kirjoitettujen perään. */
    fun withInflectionSuggestions(suggestions: List<String>): WordForms {
        fun key(form: String) = Normalizer.normalize(form.trim(), Normalizer.Form.NFC).lowercase(finnishLocale)
        val seen = inflections.mapTo(mutableSetOf(), ::key)
        return copy(inflections = inflections + suggestions.filter { seen.add(key(it)) })
    }
}

/**
 * Aloitussanaston JSON: {"syllables":"ve-si","inflections":["vesi","vettä","veden"]}.
 * Puuttuva arvo tarkoittaa tyhjää tukea. Virheellinen JSON, väärät tyypit ja tuntemattomat
 * kentät ilmoitetaan IllegalArgumentException-virheenä. Ei Android- tai JSON-kirjastoriippuvuutta.
 */
object WordFormsParser {
    fun parseInflectionInput(value: String): List<String> =
        value.split(',').map(String::trim).filter(String::isNotEmpty)

    fun parse(value: String?): WordForms {
        if (value.isNullOrBlank()) return WordForms()
        return Reader(value).read()
    }

    fun format(forms: WordForms): String =
        """{"syllables":${quote(forms.syllables)},"inflections":[${forms.inflections.joinToString(",") { quote(it) }}]}"""

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach {
            when (it) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (it < ' ') append("\\u%04x".format(it.code)) else append(it)
            }
        }
        append('"')
    }

    private class Reader(private val source: String) {
        private var position = 0

        fun read(): WordForms {
            expect('{')
            var syllables = ""
            var inflections = emptyList<String>()
            val keys = mutableSetOf<String>()
            if (!take('}')) {
                do {
                    val key = string()
                    require(keys.add(key)) { "Sanamuotojen kenttä on annettu kahdesti." }
                    expect(':')
                    when (key) {
                        "syllables" -> syllables = string()
                        "inflections" -> inflections = strings()
                        else -> throw IllegalArgumentException("Tuntematon sanamuotojen kenttä: $key")
                    }
                } while (take(','))
                expect('}')
            }
            whitespace()
            require(position == source.length) { "Sanamuotojen lopussa on ylimääräistä tietoa." }
            return WordForms(syllables, inflections)
        }

        private fun strings(): List<String> {
            expect('[')
            if (take(']')) return emptyList()
            val values = mutableListOf<String>()
            do { values += string() } while (take(','))
            expect(']')
            return values
        }

        private fun string(): String {
            expect('"')
            return buildString {
                while (position < source.length) {
                    val char = source[position++]
                    when {
                        char == '"' -> return@buildString
                        char == '\\' -> {
                            require(position < source.length) { "Sanamuotojen merkkijono on kesken." }
                            append(when (val escaped = source[position++]) {
                                '"', '\\', '/' -> escaped
                                'b' -> '\b'
                                'f' -> '\u000C'
                                'n' -> '\n'
                                'r' -> '\r'
                                't' -> '\t'
                                'u' -> {
                                    require(position + 4 <= source.length) { "Virheellinen Unicode-merkki." }
                                    val hex = source.substring(position, position + 4)
                                    require(hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                                        "Virheellinen Unicode-merkki."
                                    }
                                    position += 4
                                    hex.toInt(16).toChar()
                                }
                                else -> throw IllegalArgumentException("Virheellinen merkin suojaus.")
                            })
                        }
                        char < ' ' -> throw IllegalArgumentException("Sanamuodoissa on ohjausmerkki.")
                        else -> append(char)
                    }
                }
                throw IllegalArgumentException("Sanamuotojen merkkijono on kesken.")
            }
        }

        private fun whitespace() {
            while (position < source.length && source[position] in " \t\r\n") position++
        }

        private fun take(char: Char): Boolean {
            whitespace()
            if (source.getOrNull(position) != char) return false
            position++
            return true
        }

        private fun expect(char: Char) {
            require(take(char)) { "Sanamuotojen rakenne on virheellinen kohdassa $position." }
        }
    }
}
