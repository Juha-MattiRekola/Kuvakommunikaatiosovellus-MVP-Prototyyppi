package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import java.text.Normalizer
import java.util.Locale

/** Rajatun perussanaston paikallinen taivutusapu. Ehdotukset eivät korvaa käsin annettuja muotoja. */
object FinnishInflectionSuggester {
    private val pronouns = mapOf(
        "minä" to "minun minua minulle minulla minusta",
        "sinä" to "sinun sinua sinulle sinulla sinusta",
        "hän" to "hänen häntä hänelle hänellä hänestä",
        "me" to "meidän meitä meille meillä meistä",
        "te" to "teidän teitä teille teillä teistä",
        "he" to "heidän heitä heille heillä heistä",
        "tämä" to "tämän tätä tälle tällä tästä tähän",
        "tuo" to "tuon tuota tuolle tuolla tuosta tuohon",
        "se" to "sen sitä sille sillä siitä siihen",
    )

    // Kuusi preesensin persoonamuotoa, yksikön ensimmäisen persoonan imperfekti ja preesensin passiivi.
    private val verbs = mapOf(
        "olla" to "olen olet on olemme olette ovat olin ollaan",
        "haluta" to "haluan haluat haluaa haluamme haluatte haluavat halusin halutaan",
        "mennä" to "menen menet menee menemme menette menevät menin mennään",
        "tulla" to "tulen tulet tulee tulemme tulette tulevat tulin tullaan",
        "syödä" to "syön syöt syö syömme syötte syövät söin syödään",
        "juoda" to "juon juot juo juomme juotte juovat join juodaan",
        "nukkua" to "nukun nukut nukkuu nukumme nukutte nukkuvat nukuin nukutaan",
        "leikkiä" to "leikin leikit leikkii leikimme leikitte leikkivät leikin leikitään",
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
        "sattua" to "satun satut sattuu satumme satutte sattuvat satuin satutaan",
        "tarvita" to "tarvitsen tarvitset tarvitsee tarvitsemme tarvitsette tarvitsevat tarvitsin tarvitaan",
        "voida" to "voin voit voi voimme voitte voivat voin voidaan",
        "saada" to "saan saat saa saamme saatte saavat sain saadaan",
        "tehdä" to "teen teet tekee teemme teette tekevät tein tehdään",
        "nähdä" to "näen näet näkee näemme näette näkevät näin nähdään",
        "sanoa" to "sanon sanot sanoo sanomme sanotte sanovat sanoin sanotaan",
        "tietää" to "tiedän tiedät tietää tiedämme tiedätte tietävät tiesin tiedetään",
        "ajatella" to "ajattelen ajattelet ajattelee ajattelemme ajattelette ajattelevat ajattelin ajatellaan",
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
        "oppia" to "opin opit oppii opimme opitte oppivat opin opitaan",
        "kaatua" to "kaadun kaadut kaatuu kaadumme kaadutte kaatuvat kaaduin kaadutaan",
        "pysyä" to "pysyn pysyt pysyy pysymme pysytte pysyvät pysyin pysytään",
    )

    private val pastParticiples = mapOf(
        "olla" to "ollut", "haluta" to "halunnut", "mennä" to "mennyt", "tulla" to "tullut",
        "syödä" to "syönyt", "juoda" to "juonut", "nukkua" to "nukkunut", "leikkiä" to "leikkinyt",
        "pelata" to "pelannut", "katsoa" to "katsonut", "kuunnella" to "kuunnellut", "lukea" to "lukenut",
        "piirtää" to "piirtänyt", "ottaa" to "ottanut", "antaa" to "antanut", "auttaa" to "auttanut",
        "pitää" to "pitänyt", "tykätä" to "tykännyt", "sattua" to "sattunut", "tarvita" to "tarvinnut",
        "voida" to "voinut", "saada" to "saanut", "tehdä" to "tehnyt", "nähdä" to "nähnyt",
        "sanoa" to "sanonut", "tietää" to "tiennyt", "ajatella" to "ajatellut", "puhua" to "puhunut",
        "kävellä" to "kävellyt", "juosta" to "juossut", "istua" to "istunut", "seisoa" to "seissyt",
        "odottaa" to "odottanut", "etsiä" to "etsinyt", "löytää" to "löytänyt", "avata" to "avannut",
        "sulkea" to "sulkenut", "pestä" to "pessyt", "pukea" to "pukenut", "riisua" to "riisunut",
        "palata" to "palannut", "purra" to "purrut", "panna" to "pannut", "oppia" to "oppinut",
        "kaatua" to "kaatunut", "pysyä" to "pysynyt",
    )
    private val perfectAuxiliaries = listOf("olen", "olet", "on", "olemme", "olette", "ovat")
    private val pluperfectAuxiliaries = listOf("olin", "olit", "oli", "olimme", "olitte", "olivat")

    // Genetiivi, partitiivi ja illatiivi antavat vartalot, joita perusmuodosta ei voi päätellä varmasti.
    private val nominals = mapOf(
        "vesi" to "veden vettä veteen",
        "leipä" to "leivän leipää leipään",
        "maito" to "maidon maitoa maitoon",
        "ruoka" to "ruoan ruokaa ruokaan",
        "koti" to "kodin kotia kotiin kotona kotoa",
        "koulu" to "koulun koulua kouluun",
        "vessa" to "vessan vessaa vessaan",
        "omena" to "omenan omenaa omenaan",
        "banaani" to "banaanin banaania banaaniin",
        "appelsiini" to "appelsiinin appelsiinia appelsiiniin",
        "riisi" to "riisin riisiä riisiin",
        "kahvi" to "kahvin kahvia kahviin",
        "tee" to "teen teetä teehen",
        "puisto" to "puiston puistoa puistoon",
        "kauppa" to "kaupan kauppaa kauppaan",
        "huone" to "huoneen huonetta huoneeseen",
        "päiväkoti" to "päiväkodin päiväkotia päiväkotiin",
        "kirja" to "kirjan kirjaa kirjaan",
        "kaveri" to "kaverin kaveria kaveriin",
        "ystävä" to "ystävän ystävää ystävään",
        "äiti" to "äidin äitiä äitiin",
        "isä" to "isän isää isään",
        "sisko" to "siskon siskoa siskoon",
        "veli" to "veljen veljeä veljeen",
        "lapsi" to "lapsen lasta lapseen",
        "perhe" to "perheen perhettä perheeseen",
        "ihminen" to "ihmisen ihmistä ihmiseen",
        "käsi" to "käden kättä käteen",
        "jalka" to "jalan jalkaa jalkaan",
        "pää" to "pään päätä päähän",
        "silmä" to "silmän silmää silmään",
        "korva" to "korvan korvaa korvaan",
        "suu" to "suun suuta suuhun",
        "nenä" to "nenän nenää nenään",
        "pallo" to "pallon palloa palloon",
        "lelu" to "lelun lelua leluun",
        "peli" to "pelin peliä peliin",
        "auto" to "auton autoa autoon",
        "bussi" to "bussin bussia bussiin",
        "kukka" to "kukan kukkaa kukkaan",
        "koira" to "koiran koiraa koiraan",
        "kissa" to "kissan kissaa kissaan",
        "eläin" to "eläimen eläintä eläimeen",
        "puhelin" to "puhelimen puhelinta puhelimeen",
        "tuoli" to "tuolin tuolia tuoliin",
        "sänky" to "sängyn sänkyä sänkyyn",
        "pöytä" to "pöydän pöytää pöytään",
        "talo" to "talon taloa taloon",
        "vaate" to "vaatteen vaatetta vaatteeseen vaatteet",
        "kenkä" to "kengän kenkää kenkään kengät",
        "apu" to "avun apua apuun",
        "tauko" to "tauon taukoa taukoon",
        "kipu" to "kivun kipua kipuun",
        "nälkä" to "nälän nälkää nälkään",
        "jano" to "janon janoa janoon",
        "uni" to "unen unta uneen",
        "aika" to "ajan aikaa aikaan",
        "päivä" to "päivän päivää päivään",
        "aamu" to "aamun aamua aamuun",
        "ilta" to "illan iltaa iltaan",
        "yö" to "yön yötä yöhön",
        "sade" to "sateen sadetta sateeseen",
        "lumi" to "lumen lunta lumeen",
        "aurinko" to "auringon aurinkoa aurinkoon",
        "jäätelö" to "jäätelön jäätelöä jäätelöön",
        "kakku" to "kakun kakkua kakkuun",
        "muna" to "munan munaa munaan",
        "mehu" to "mehun mehua mehuun",
        "iloinen" to "iloisen iloista iloiseen",
        "surullinen" to "surullisen surullista surulliseen",
        "vihainen" to "vihaisen vihaista vihaiseen",
        "väsynyt" to "väsyneen väsynyttä väsyneeseen",
        "sukka" to "sukan sukkaa sukkaan sukat",
        "paita" to "paidan paitaa paitaan paidat",
        "opettaja" to "opettajan opettajaa opettajaan",
        "hyvä" to "hyvän hyvää hyvään parempi paras",
        "huono" to "huonon huonoa huonoon huonompi huonoin",
        "iso" to "ison isoa isoon isompi isoin",
        "pieni" to "pienen pientä pieneen pienempi pienin",
        "uusi" to "uuden uutta uuteen uudempi uusin",
        "vanha" to "vanhan vanhaa vanhaan vanhempi vanhin",
        "kuuma" to "kuuman kuumaa kuumaan kuumempi kuumin",
        "kylmä" to "kylmän kylmää kylmään kylmempi kylmin",
        "märkä" to "märän märkää märkään",
        "kuiva" to "kuivan kuivaa kuivaan",
        "nopea" to "nopean nopeata nopeaan nopeampi nopein",
        "hidas" to "hitaan hidasta hitaaseen hitaampi hitain",
        "onnellinen" to "onnellisen onnellista onnelliseen",
        "meri" to "meren merta mereen",
        "vene" to "veneen venettä veneeseen",
        "osoite" to "osoitteen osoitetta osoitteeseen",
        "pankki" to "pankin pankkia pankkiin",
        "nalle" to "nallen nallea nalleen",
        "raha" to "rahan rahaa rahaan",
        "voima" to "voiman voimaa voimaan",
    )

    // Näillä verbeillä imperfektin kolmannen persoonan vartalo poikkeaa ensimmäisestä.
    private val strongPast = mapOf(
        "nukkua" to "nukkui", "leikkiä" to "leikki", "lukea" to "luki",
        "ottaa" to "otti", "antaa" to "antoi", "auttaa" to "auttoi",
        "pitää" to "piti", "tehdä" to "teki", "nähdä" to "näki",
        "odottaa" to "odotti", "sulkea" to "sulki", "pukea" to "puki",
        "oppia" to "oppi", "kaatua" to "kaatui", "sattua" to "sattui",
    )
    private const val vowels = "aeiouyäö"
    private val singleWord = Regex("[a-zåäö]+")
    private val vowelClusterNominals = setOf("io", "iö", "ea", "eä", "ia", "iä", "ua", "yä")
    private val consonantNominalEndings = setOf("nen", "us", "ys", "os", "ös", "in")

    private fun normalizedBase(word: String): String? =
        Normalizer.normalize(word.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
            .takeIf { it.length >= 2 && singleWord.matches(it) && it.any { char -> char in vowels } }

    fun canSuggest(word: String): Boolean {
        val base = normalizedBase(word) ?: return false
        return base in pronouns || base in verbs || base in nominals || base.last() in vowels ||
            consonantNominalEndings.any(base::endsWith)
    }

    fun suggest(word: String): List<String> {
        val base = normalizedBase(word) ?: return emptyList()
        val a = harmony(base)
        val forms = verbs[base]?.split(' ')?.let { dictionaryVerbForms(base, it) }
            ?: pronouns[base]?.split(' ')
            ?: nominals[base]?.split(' ')?.let { nominal ->
                val (genitive, partitive, illative) = nominal
                nounForms(genitive.dropLast(1), partitive, illative, a) + nominal.drop(3)
            }
            ?: regularForms(base, a)
        return forms.distinct()
    }

    internal enum class NominalCase { GENITIVE, PARTITIVE, INESSIVE, ELATIVE, ILLATIVE }

    internal fun inflectKnownNominal(word: String, case: NominalCase): String? {
        val base = normalizedBase(word) ?: return null
        val (genitive, partitive, illative) = nominals[base]?.split(' ') ?: return null
        val stem = genitive.dropLast(1)
        return when (case) {
            NominalCase.GENITIVE -> genitive
            NominalCase.PARTITIVE -> partitive
            NominalCase.ILLATIVE -> illative
            NominalCase.INESSIVE -> if (base == "koti") "kotona" else "${stem}ss${harmony(base)}"
            NominalCase.ELATIVE -> "${stem}st${harmony(base)}"
        }
    }

    internal fun presentOfKnownVerb(word: String, personIndex: Int): String? =
        verbs[normalizedBase(word)]?.split(' ')?.getOrNull(personIndex)

    private fun harmony(stem: String) = if (stem.any { it in "aou" }) "a" else "ä"

    private fun dictionaryVerbForms(base: String, forms: List<String>): List<String> {
        val past = forms[6].dropLast(1)
        val strong = strongPast[base] ?: past
        return forms.take(6) + listOf(
            "${past}n", "${past}t", strong, "${past}mme", "${past}tte", "$strong${if (harmony(base) == "a") "vat" else "vät"}",
            forms[7],
        ) + compoundTenses(pastParticiples.getValue(base))
    }

    private fun compoundTenses(participle: String): List<String> {
        val plural = participle.dropLast(2) + "eet"
        fun withAuxiliaries(auxiliaries: List<String>) = auxiliaries.mapIndexed { person, auxiliary ->
            "$auxiliary ${if (person < 3) participle else plural}"
        }
        return withAuxiliaries(perfectAuxiliaries) + withAuxiliaries(pluperfectAuxiliaries)
    }

    private fun nounForms(stem: String, partitive: String, illative: String, a: String): List<String> =
        listOf("${stem}n", partitive, "${stem}ss$a", "${stem}st$a", illative, "${stem}ll$a", "${stem}lt$a", "${stem}lle")

    private fun regularForms(base: String, a: String): List<String> {
        val root = base.dropLast(1)
        return when {
            base.endsWith("nen") -> base.dropLast(3).let {
                nounForms("${it}se", "${it}st$a", "${it}seen", a)
            }
            listOf("uus", "yys", "aus", "äys", "ous", "öys").any(base::endsWith) ->
                nounForms("${root}de", "${root}tt$a", "${root}teen", a)
            listOf("us", "ys", "os", "ös").any(base::endsWith) -> {
                val stem = "${root}kse"
                nounForms(stem, "${base}t$a", "${stem}en", a)
            }
            base.endsWith("in") -> base.dropLast(2).let {
                nounForms("${it}ime", "${base}t$a", "${it}imeen", a)
            }
            base.takeLast(2) in vowelClusterNominals &&
                FinnishSyllabifier.syllabify(base).single().size >= 3 ->
                nounForms(weaken(base), "${base}t$a", "$base${base.last()}n", a)
            base.length > 3 && listOf("lla", "llä", "nna", "nnä", "rra", "rrä", "sta", "stä").any(base::endsWith) ->
                (base.dropLast(2) + "e").let { verbForms(it, it) }
            base.length > 3 && (base.endsWith("ta") || base.endsWith("tä")) ->
                (weaken(base.dropLast(2)) + a).let { verbForms(it, it) }
            base.length > 3 && base.takeLast(2) in
                setOf("aa", "ää", "oa", "öä", "ua", "yä", "ea", "eä", "ia", "iä") ->
                verbForms(weaken(root), root)
            base.last() == 'e' -> listOf("${base}en", "${base}tt$a", "${base}elle", "${base}eseen")
            base.last() in vowels -> {
                val longVowel = base.last() == base[base.lastIndex - 1] ||
                    base.length <= 3 && base.takeLast(2) in setOf("ie", "uo", "yö")
                nounForms(weaken(base), base + (if (longVowel) "t$a" else a),
                    if (longVowel) "${base}h${base.last()}n" else "$base${base.last()}n", a)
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
