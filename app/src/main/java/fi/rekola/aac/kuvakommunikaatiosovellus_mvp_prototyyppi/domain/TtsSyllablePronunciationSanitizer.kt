package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.util.Locale

/**
 * Vain erillisten TTS-tavujen ääntämisapu; näkyvä tavutus säilyy alkuperäisenä.
 * H-loppu ehkäisee tunnettujen lyhenteiden laajentamista. Moottorikohtaista ääntämistä
 * ei voi taata, eikä tätä muunnosta käytetä tavallisiin sanoihin tai lauseisiin.
 */
object TtsSyllablePronunciationSanitizer {
    private val finnish = Locale("fi", "FI")
    private val pronunciations = mapOf(
        "ko" to "koh", "ka" to "kah", "to" to "toh", "ma" to "mah",
        "ti" to "tih", "ke" to "keh", "pe" to "peh", "la" to "lah",
        "su" to "suh", "no" to "noh", "do" to "doh", "go" to "goh",
        "so" to "soh", "me" to "meh", "he" to "heh", "be" to "beh", "we" to "weh",
        "ok" to "okk", "in" to "inn", "on" to "onn", "is" to "iss",
        "it" to "itt", "my" to "myh", "by" to "byh", "up" to "upp",
        "us" to "uss", "of" to "off", "or" to "orr", "at" to "att",
        "as" to "ass", "an" to "ann", "if" to "iff",
        "mm" to "mmh", "cm" to "cmh", "km" to "kmh", "kg" to "kgh",
        "dl" to "dlh", "ml" to "mlh", "cl" to "clh", "kr" to "krh",
        "ym" to "ymh", "em" to "emh", "es" to "esh", "ns" to "nsh",
        "ts" to "tsh", "vs" to "vsh", "klo" to "kloh",
        "jne" to "jneh", "esim" to "esimh",
        "ks" to "ksh", "nk" to "nkh", "os" to "osh", "ed" to "edh",
        "ao" to "aoh", "ap" to "aph", "ip" to "iph", "ry" to "ryh",
        "oy" to "oyh", "ab" to "abh", "kk" to "kkh", "vk" to "vkh",
        "pv" to "pvh", "eu" to "euh", "yk" to "ykh", "nro" to "nroh",
        "vrt" to "vrth", "tms" to "tmsh", "yms" to "ymsh",
        "mg" to "mgh", "ps" to "psh",
    )

    fun sanitize(syllable: String): String {
        val letters = syllable.lowercase(finnish).filter(Char::isLetter)
        return pronunciations[letters] ?: letters
    }
}
