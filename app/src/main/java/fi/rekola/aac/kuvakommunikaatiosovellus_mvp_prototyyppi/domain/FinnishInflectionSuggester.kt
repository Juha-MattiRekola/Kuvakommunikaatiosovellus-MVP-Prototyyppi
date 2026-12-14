package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.text.Normalizer
import java.util.Locale

/** A small, editable vocabulary aid, not a general Finnish morphology analyser. */
object FinnishInflectionSuggester {
    private val dictionary = mapOf(
        "minä" to "minun minua minulle minulla minusta",
        "sinä" to "sinun sinua sinulle sinulla sinusta",
        "hän" to "hänen häntä hänelle hänellä hänestä",
        "me" to "meidän meitä meille meillä meistä",
        "te" to "teidän teitä teille teillä teistä",
        "he" to "heidän heitä heille heillä heistä",
        "tämä" to "tämän tätä tälle tällä tästä tähän",
        "tuo" to "tuon tuota tuolle tuolla tuosta tuohon",
        "se" to "sen sitä sille sillä siitä siihen",
        "olla" to "olen olet on olemme olette ovat olin ollaan",
        "haluta" to "haluan haluat haluaa haluamme haluatte haluavat halusin halutaan",
        "mennä" to "menen menet menee menemme menette menevät menin mennään",
        "tulla" to "tulen tulet tulee tulemme tulette tulevat tulin tullaan",
        "syödä" to "syön syöt syö syömme syötte syövät söin syödään",
        "juoda" to "juon juot juo juomme juotte juovat join juodaan",
        "nukkua" to "nukun nukut nukkuu nukumme nukutte nukkuvat nukuin nukutaan",
        "leikkiä" to "leikin leikit leikkii leikimme leikitte leikkivät leikitään",
        "pelata" to "pelaan pelaat pelaa pelaamme pelaatte pelaavat pelasin pelataan",
        "katsoa" to "katson katsot katsoo katsomme katsotte katsovat katsoin katsotaan",
        "kuunnella" to "kuuntelen kuuntelet kuuntelee kuuntelemme kuuntelette kuuntelevat kuuntelin kuunnellaan",
        "lukea" to "luen luet lukee luemme luette lukevat luin luetaan",
        "piirtää" to "piirrän piirrät piirtää piirrämme piirrätte piirtävät piirsin piirretään",
        "ottaa" to "otan otat ottaa otamme otatte ottavat otin otetaan",
        "antaa" to "annan annat antaa annamme annatte antavat annoin annetaan",
        "auttaa" to "autan autat auttaa autamme autatte auttavat autoin autetaan",
        "pitää" to "pidän pidät pitää pidämme pidätte pitävät pidin pidetään",
        "tykätä" to "tykkään tykkäät tykkää tykkäämme tykkäätte tykkäävät tykkäsin tykätään",
        "sattua" to "sattuu sattui sattuvat sattuivat",
        "tarvita" to "tarvitsen tarvitset tarvitsee tarvitsemme tarvitsette tarvitsevat tarvitsin tarvitaan",
        "voida" to "voin voit voi voimme voitte voivat voidaan",
        "saada" to "saan saat saa saamme saatte saavat sain saadaan",
        "tehdä" to "teen teet tekee teemme teette tekevät tein tehdään",
        "nähdä" to "näen näet näkee näemme näette näkevät näin nähdään",
        "sanoa" to "sanon sanot sanoo sanomme sanotte sanovat sanoin sanotaan",
        "tietää" to "tiedän tiedät tietää tiedämme tiedätte tietävät tiesin tiedetään",
        "ajatella" to "ajattelen ajattelet ajattelee ajattelemme ajattelette ajattelevat ajattelin ajatellaan",
        "vesi" to "veden vettä vedelle vedessä veteen",
        "leipä" to "leivän leipää leivälle",
        "maito" to "maidon maitoa maidolle",
        "ruoka" to "ruoan ruokaa ruoalle",
        "koti" to "kodin kotia kotiin kotona kotoa",
        "koulu" to "koulun koulua koululle koulussa kouluun",
        "vessa" to "vessan vessaa vessalle vessassa vessaan",
        "kirja" to "kirjan kirjaa kirjalle kirjaan",
        "kaveri" to "kaverin kaveria kaverille",
        "ystävä" to "ystävän ystävää ystävälle",
        "äiti" to "äidin äitiä äidille",
        "isä" to "isän isää isälle",
        "sisko" to "siskon siskoa siskolle",
        "veli" to "veljen veljeä veljelle",
        "lapsi" to "lapsen lasta lapselle",
        "perhe" to "perheen perhettä perheelle",
        "ihminen" to "ihmisen ihmistä ihmiselle",
        "käsi" to "käden kättä kädelle",
        "jalka" to "jalan jalkaa jalalle",
        "pää" to "pään päätä päälle",
        "silmä" to "silmän silmää silmälle",
        "korva" to "korvan korvaa korvalle",
        "suu" to "suun suuta suulle suuhun",
        "nenä" to "nenän nenää nenälle nenään",
        "pallo" to "pallon palloa pallolle palloon",
        "lelu" to "lelun lelua lelulle leluun",
        "peli" to "pelin peliä pelille peliin",
        "auto" to "auton autoa autolle autoon",
        "bussi" to "bussin bussia bussille bussiin",
        "kukka" to "kukan kukkaa kukalle",
        "koira" to "koiran koiraa koiralle",
        "kissa" to "kissan kissaa kissalle",
        "eläin" to "eläimen eläintä eläimelle",
        "puhelin" to "puhelimen puhelinta puhelimelle",
        "tuoli" to "tuolin tuolia tuolille",
        "sänky" to "sängyn sänkyä sängylle sänkyyn",
        "pöytä" to "pöydän pöytää pöydälle",
        "talo" to "talon taloa talolle taloon",
        "vaate" to "vaatteen vaatetta vaatteelle vaatteet",
        "kenkä" to "kengän kenkää kengälle kengät",
        "apu" to "avun apua avulle",
        "tauko" to "tauon taukoa tauolle",
        "kipu" to "kivun kipua kivulle",
        "nälkä" to "nälän nälkää",
        "jano" to "janon janoa",
        "uni" to "unen unta uneen",
        "aika" to "ajan aikaa ajalle",
        "päivä" to "päivän päivää päivälle",
        "aamu" to "aamun aamua aamulla",
        "ilta" to "illan iltaa illalla",
        "yö" to "yön yötä yöllä yöhön",
        "sade" to "sateen sadetta sateessa",
        "lumi" to "lumen lunta lumessa",
        "aurinko" to "auringon aurinkoa auringossa",
        "jäätelö" to "jäätelön jäätelöä jäätelölle",
        "kakku" to "kakun kakkua kakulle",
        "muna" to "munan munaa munalle",
        "mehu" to "mehun mehua mehulle",
        "iloinen" to "iloisen iloista iloiselle",
        "surullinen" to "surullisen surullista surulliselle",
        "vihainen" to "vihaisen vihaista vihaiselle",
        "väsynyt" to "väsyneen väsynyttä väsyneelle",
    )
    private const val vowels = "aeiouyäö"

    fun suggest(word: String): List<String> {
        val base = Normalizer.normalize(word.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
        if (!base.matches(Regex("[a-zåäö]+"))) return emptyList()
        val forms = dictionary[base]?.split(' ') ?: regularNounForms(base)
        return forms.map(String::trim).filter(String::isNotEmpty).distinct()
    }

    private fun regularNounForms(base: String): List<String> {
        // Only simple vowel stems without consonant gradation: omena, kynä, kamera.
        // Unknown infinitives, i/e-stems and consonant clusters need a dictionary.
        if (base.length < 3 || base.last() !in "aäoöuy" ||
            base[base.lastIndex - 1] !in "mnlrvj" ||
            base[base.lastIndex - 2] !in vowels
        ) return emptyList()
        val partitive = if (base.any { it in "aou" }) "a" else "ä"
        return listOf("${base}n", "$base$partitive", "${base}lle", "$base${base.last()}n")
    }
}
