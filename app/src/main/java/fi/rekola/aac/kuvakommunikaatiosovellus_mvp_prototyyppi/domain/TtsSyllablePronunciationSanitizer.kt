package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.util.Locale

/**
 * Vain erillisten TTS-tavujen ääntämisapu; näkyvä tavutus säilyy alkuperäisenä.
 * Lyhennesuoja ja englannin homografien ääntämistuki koskevat vain puhetavuja.
 * Moottorikohtaista ääntämistä ei voi taata.
 */
object TtsSyllablePronunciationSanitizer {
    private val finnish = Locale.forLanguageTag("fi-FI")
    private const val vowels = "aeiouyäö"
    private const val consonants = "bcdfghjklmnpqrstvwxzšž"
    private val safeWords = setOf("ja", "se", "ne", "jo", "on", "en", "et", "ei", "oi", "yö")
    private val protectedShortSyllables =
        "ko ka to hy my ky ry py ma ti ke pe la su he me be we do go so by no ok ai au eu ie ui oy ay ao"
            .split(" ").toSet()
    private val englishHomographs = (
        "jump just jet job jam jog jug jazz ball play stop shop chat club bus cat dog car bar " +
            "run fun cup hat map top pop hot pot box bed red pen ten boy toy key ice web app"
        ).split(" ").toSet()
    private val abbreviations = (
        "jne esim tms yms kpl nro puh siv min max sek tun eur alv vrt huom alk lop kat kes " +
            "per lau sun maa tii tor tam hel huh tou hei elo syy lok mar jou mil mrd usd gbp " +
            "oyj eaa jaa ekr jkr tmi"
        ).split(" ").toSet()

    /** Muunna vasta ennen puhekutsua: muunnetun tavun pituus ei kelpaa näytön merkkirajaksi. */
    fun sanitize(syllable: String): String {
        val letters = syllable.lowercase(finnish).filter(Char::isLetter)
        if (letters in safeWords) return letters
        if (letters in protectedShortSyllables) return "${letters}h"
        if (letters in englishHomographs) {
            return when (letters) {
                "box" -> "boks"
                "ice" -> "isse"
                "play", "boy", "toy", "key", "ball", "jazz", "app" -> "${letters}h"
                else -> letters + letters.last()
            }
        }
        if (letters.length == 2) {
            val first = letters[0]
            val last = letters[1]
            return when {
                first in vowels && last in consonants -> letters + last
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

    internal fun isSingleVowel(text: String): Boolean = text.length == 1 && text[0] in vowels
}
