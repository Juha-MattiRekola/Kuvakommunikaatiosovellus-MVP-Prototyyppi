package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.util.Locale

/**
 * Vain erillisten TTS-tavujen ääntämisapu; näkyvä tavutus säilyy alkuperäisenä.
 * Lyhyiden tavujen rakenne ja lyhennesuoja ehkäisevät kirjainluetteloita ja laajennuksia. Moottorikohtaista ääntämistä
 * ei voi taata, eikä tätä muunnosta käytetä tavallisiin sanoihin tai lauseisiin.
 */
object TtsSyllablePronunciationSanitizer {
    private val finnish = Locale("fi", "FI")
    private const val vowels = "aeiouyäö"
    private const val consonants = "bcdfghjklmnpqrstvwxzšž"
    private val safeWords = setOf("ja", "se", "ne", "jo", "on", "en", "et", "ei", "oi", "yö")
    private val abbreviations = (
        "jne esim tms yms kpl nro puh siv min max sek tun eur alv vrt huom alk lop kat kes " +
            "per lau sun maa tii tor tam hel huh tou hei elo syy lok mar jou mil mrd usd gbp " +
            "oyj eaa jaa ekr jkr tmi"
        ).split(" ").toSet()

    fun sanitize(syllable: String): String {
        val letters = syllable.lowercase(finnish).filter(Char::isLetter)
        if (letters in safeWords) return letters
        if (letters.length == 2) {
            val first = letters[0]
            val last = letters[1]
            return when {
                first in consonants && last in vowels -> "${letters}h"
                first in vowels && last in consonants -> letters + last
                first in vowels && last in vowels && first != last -> "${letters}h"
                first in consonants && last in consonants -> "${letters}h"
                else -> letters
            }
        }
        if (letters == "max") return "maks"
        if (letters.length == 3 && letters[0] in consonants &&
            letters[1] in consonants && letters[2] in vowels) return "${letters}h"
        if (letters in abbreviations) {
            return if (letters.last() in vowels || letters.none { it in vowels }) "${letters}h"
                else letters + letters.last()
        }
        return letters
    }
}
