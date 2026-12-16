package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.text.Normalizer
import java.util.Locale

data class NamedImage(val label: String, val imagePath: String)

/** Hakee paikallisista nimistä ja avainsanoista. Pelkät kuvatunnisteet riittävät myös ilman kuvan purkua. */
object SymbolSuggestionEngine {
    private data class Symbol(val image: NamedImage, val keywords: List<String>)

    private fun symbol(id: String, label: String, keywords: String) =
        Symbol(NamedImage(label, "icon:$id"), words("$label $keywords"))

    private val symbols = listOf(
        symbol("restaurant", "Ruoka", "syödä syö syön syöminen ruok ruoan nälkä nälkäinen ateria"),
        symbol("water_drop", "Vesi", "veden vettä juoda juo juom jano janoinen"),
        symbol("bakery_dining", "Leipä", "leiv leip"),
        symbol("nutrition", "Omena", "omen hedelmä"),
        symbol("local_drink", "Juoma", "juoda juo juom jano janoinen maito maid mehu"),
        symbol("cake", "Kakku", "kak kakk syntymäpäivä juhla"),
        symbol("icecream", "Jäätelö", "jäätel jätski"),
        symbol("egg", "Kananmuna", "muna mun kananmuna"),
        symbol("home", "Koti", "kot talo asua asuminen"),
        symbol("school", "Koulu", "koul opiskella oppia opettaja"),
        symbol("wc", "Vessa", "wc potta pissa kakka vess"),
        symbol("shower", "Suihku", "suihk peseytyä pesu pestä kylpy"),
        symbol("bed", "Sänky", "säng vuode nukkua nuk lepo levätä tauko"),
        symbol("bedtime", "Nukkuminen", "nukkua nuk uni unen unta väsy väsynyt lepo levätä tauko"),
        symbol("chair", "Tuoli", "tuol istua istu"),
        symbol("phone", "Puhelin", "puhel soittaa soit"),
        symbol("people", "Ihmiset", "ihminen ihmis perhe äiti isä sisko veli mummo pappa kaveri"),
        symbol("handshake", "Ystävä", "ystäv kaveri yhdessä tervehtiä"),
        symbol("favorite", "Rakkaus", "rakas rakastaa tykkää tykätä pitää hali halata"),
        symbol("sos", "Tarvitsen apua", "apu apua auta auttaa autt tarvits tarvita"),
        symbol("check", "Kyllä", "joo juu sopii haluan"),
        symbol("close", "Ei", "en älä lopeta"),
        symbol("undo", "Tein virheen", "virhe väärin erehdys kumoa"),
        symbol("replay", "Uudelleen", "taas uusi toista toist"),
        symbol("sentiment_satisfied", "Iloinen", "ilo ilois onnellinen hyvä hymy"),
        symbol("sentiment_dissatisfied", "Surullinen", "suru surull harmittaa itku"),
        symbol("mood_bad", "Vihainen", "viha vihai kiukku suuttunut"),
        symbol("sentiment_very_dissatisfied", "Pelottaa", "pelko pelk pelot peloissaan"),
        symbol("local_hospital", "Kipeä", "kipe kipu kiv sattuu sattua sairas lääkäri"),
        symbol("toys", "Leikki", "leikkiä leik lelu pelata peli"),
        symbol("sports_soccer", "Pallo", "pall jalkapallo pelata peli"),
        symbol("brush", "Maalaaminen", "maal piirtää piir kynä kyn"),
        symbol("music_note", "Musiikki", "musiik laulaa laul kuunnella kuunt"),
        symbol("menu_book", "Kirja", "kirj lukea lue luk tarina"),
        symbol("directions_run", "Juokseminen", "juosta juok mennä men liikkua kävellä"),
        symbol("directions_car", "Auto", "aut ajaa ajo"),
        symbol("directions_bus", "Bussi", "buss linja-auto matka"),
        symbol("pets", "Eläin", "eläim koira kissa lemmikki"),
        symbol("local_florist", "Kukka", "kukk kuk puutarha"),
        symbol("sunny", "Aurinko", "aurin aurink lämmin"),
        symbol("cloud", "Pilvi", "pilv taivas"),
        symbol("umbrella", "Sade", "satee sataa sateenvarjo"),
    )

    fun suggest(query: String, namedImages: List<NamedImage> = emptyList()): List<NamedImage> {
        val normalized = normalize(query)
        if (normalized.count(Char::isLetterOrDigit) < 2) return emptyList()
        val queryWords = words(normalized)
        if (queryWords.isEmpty()) return emptyList()
        val candidates = namedImages.map { Symbol(it, words(it.label)) } + symbols
        return candidates.asSequence()
            .filter { it.image.label.isNotBlank() && it.image.imagePath.isNotBlank() }
            .map { candidate ->
                val label = normalize(candidate.image.label)
                val score = when {
                    label == normalized -> 4
                    normalized in candidate.keywords -> 3
                    queryWords.any { queryWord ->
                        candidate.keywords.any { keyword -> keyword.startsWith(queryWord) }
                    } -> 2
                    queryWords.any { queryWord ->
                        candidate.keywords.any { keyword -> keyword.length >= 3 && queryWord.startsWith(keyword) }
                    } -> 1
                    else -> 0
                }
                candidate.image to score
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first.copy(label = it.first.label.trim(), imagePath = it.first.imagePath.trim()) }
            .distinctBy { it.imagePath }
            .take(5)
            .toList()
    }

    private fun normalize(value: String) =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)

    private fun words(value: String) =
        Regex("[\\p{L}\\p{N}]+").findAll(normalize(value)).map { it.value }.toList()
}
