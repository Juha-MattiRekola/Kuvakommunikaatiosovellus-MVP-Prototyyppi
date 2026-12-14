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
        "sukka" to "sukan sukkaa sukalle sukat",
        "paita" to "paidan paitaa paidalle paidat",
        "opettaja" to "opettajan opettajaa opettajalle",
        "hyvä" to "hyvän hyvää hyvälle parempi paras",
        "huono" to "huonon huonoa huonolle huonompi huonoin",
        "iso" to "ison isoa isolle isompi isoin",
        "pieni" to "pienen pientä pienelle pienempi pienin",
        "uusi" to "uuden uutta uudelle uudempi uusin",
        "vanha" to "vanhan vanhaa vanhalle vanhempi vanhin",
        "kuuma" to "kuuman kuumaa kuumalle kuumempi kuumin",
        "kylmä" to "kylmän kylmää kylmälle kylmempi kylmin",
        "märkä" to "märän märkää märälle",
        "kuiva" to "kuivan kuivaa kuivalle",
        "nopea" to "nopean nopeaa nopealle nopeampi nopein",
        "hidas" to "hitaan hidasta hitaalle hitaampi hitain",
        "onnellinen" to "onnellisen onnellista onnelliselle",
        "puhua" to "puhun puhut puhuu puhumme puhutte puhuvat puhuin puhutaan",
        "kävellä" to "kävelen kävelet kävelee kävelemme kävelette kävelevät kävelin kävellään",
        "juosta" to "juoksen juokset juoksee juoksemme juoksette juoksevat juoksin juostaan",
        "istua" to "istun istut istuu istumme istutte istuvat istuin istutaan",
        "seisoa" to "seison seisot seisoo seisomme seisotte seisovat seisoin seistään",
        "odottaa" to "odotan odotat odottaa odotamme odotatte odottavat odotin odotetaan",
        "etsiä" to "etsin etsit etsii etsimme etsitte etsivät etsin etsitään",
        "löytää" to "löydän löydät löytää löydämme löydätte löytävät löysin löydetään",
        "avata" to "avaan avaat avaa avaamme avaatte avaavat avasin avataan",
        "sulkea" to "suljen suljet sulkee suljemme suljette sulkevat suljin suljetaan",
        "pestä" to "pesen peset pesee pesemme pesette pesevät pesin pestään",
        "pukea" to "puen puet pukee puemme puette pukevat puin puetaan",
        "riisua" to "riisun riisut riisuu riisumme riisutte riisuvat riisuin riisutaan",
        "palata" to "palaan palaat palaa palaamme palaatte palaavat palasin palataan",
        "purra" to "puren puret puree puremme purette purevat purin purraan",
        "panna" to "panen panet panee panemme panette panevat panin pannaan",
        "meri" to "meren merta merelle mereen",
        "vene" to "veneen venettä veneelle veneeseen",
        "osoite" to "osoitteen osoitetta osoitteelle osoitteeseen",
        "pankki" to "pankin pankkia pankille pankkiin",
    )
    private const val vowels = "aeiouyäö"

    fun suggest(word: String): List<String> {
        val base = Normalizer.normalize(word.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
        if (!base.matches(Regex("[a-zåäö]+"))) return emptyList()
        if (base.length < 2 || base.none { it in vowels }) return emptyList()
        val forms = dictionary[base]?.split(' ') ?: regularForms(base)
        return forms.map(String::trim).filter(String::isNotEmpty).distinct()
    }

    private fun regularForms(base: String): List<String> {
        val a = if (base.any { it in "aou" }) "a" else "ä"
        val root = base.dropLast(1)
        return when {
            base.endsWith("nen") -> base.dropLast(3).let {
                listOf("${it}sen", "${it}st$a", "${it}selle")
            }
            listOf("uus", "yys", "aus", "äys", "ous", "öys").any(base::endsWith) ->
                listOf("${root}den", "${root}tt$a", "${root}delle")
            listOf("us", "ys", "os", "ös").any(base::endsWith) -> base.dropLast(2).let {
                val u = if (base.endsWith("ys") || base.endsWith("ös")) "y" else "u"
                val stem = if (base.endsWith("os") || base.endsWith("ös")) "${it}${base[base.lastIndex - 1]}kse"
                    else "${it}${u}kse"
                listOf("${stem}n", "${base}t$a", "${stem}lle")
            }
            base.endsWith("in") -> base.dropLast(2).let {
                listOf("${it}imen", "${base}t$a", "${it}imelle")
            }
            base.length > 3 && listOf("lla", "llä", "nna", "nnä", "rra", "rrä", "sta", "stä").any(base::endsWith) ->
                (base.dropLast(2) + "e").let { verbForms(it, it) }
            base.length > 3 && (base.endsWith("ta") || base.endsWith("tä")) ->
                (weaken(base.dropLast(2)) + a).let { verbForms(it, it) }
            base.length > 3 && base.takeLast(2) in
                setOf("aa", "ää", "oa", "öä", "ua", "yä", "ea", "eä", "ia", "iä") ->
                verbForms(weaken(root), root)
            base.last() == 'i' -> listOf("${weaken(base)}n", "$base$a", "${weaken(base)}lle", "${base}in")
            base.last() == 'e' -> listOf("${base}en", "${base}tt$a", "${base}elle", "${base}eseen")
            base.last() in vowels -> {
                val weak = weaken(base)
                val longVowel = base.length > 1 && base.last() == base[base.lastIndex - 1]
                listOf("${weak}n", "$base${if (longVowel) "t$a" else a}",
                    "${weak}lle", if (longVowel) "${base}h${base.last()}n" else "$base${base.last()}n")
            }
            else -> emptyList()
        }
    }

    private fun verbForms(weak: String, strong: String): List<String> {
        val third = if (strong.takeLast(2).let { it.length == 2 && it[0] == it[1] }) strong else strong + strong.last()
        val vat = if (strong.any { it in "aou" }) "vat" else "vät"
        return listOf("${weak}n", "${weak}t", third, "${weak}mme", "${weak}tte", "$strong$vat")
    }

    private fun weaken(stem: String): String {
        val lastVowel = stem.indexOfLast { it in vowels }
        if (lastVowel != stem.lastIndex || lastVowel < 2) return stem
        val before = stem.substring(0, lastVowel)
        val replacements = listOf("kk" to "k", "pp" to "p", "tt" to "t", "nk" to "ng",
            "mp" to "mm", "nt" to "nn", "lt" to "ll", "rt" to "rr")
        val pair = replacements.firstOrNull { before.endsWith(it.first) }
        if (pair != null) return before.dropLast(pair.first.length) + pair.second + stem.last()
        return if (before.endsWith("t") && before.lastIndex > 0 && before[before.lastIndex - 1] in vowels)
            before.dropLast(1) + "d" + stem.last() else stem
    }
}
