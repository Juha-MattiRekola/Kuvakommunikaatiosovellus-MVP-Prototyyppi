# AGENTS.md

## Projektin määrittely
Lue aina arkkitehtuuri-, tietomalli- ja saavutettavuusvaatimukset tiedostosta `.github/copilot-instructions.md` ennen muutosten tekemistä. Noudata niitä tarkasti.

## Käännös- ja tarkistuskomennot
- Käännä debug-versio jokaisen isomman muutoksen jälkeen: `./gradlew assembleDebug`
- Aja yksikkötestit: `./gradlew testDebugUnitTest`
- Varmista, ettei koodiin jää kääntäjävirheitä tai rikkinäisiä importteja ennen kuin kuittaat tehtävän valmiiksi.

## Agentin työskentelysäännöt
- Tee muutokset vaiheittain ja pidä koodi yksinkertaisena ja luettavana (opinnäytetyön MVP-prototyyppi).
- Älä lisää uusia kolmannen osapuolen kirjastoja tai muuta Gradle-/AGP-versioita kysymättä tai rikkomatta `gradle/libs.versions.toml`-rakennetta.
- Älä luo XML-layout-tiedostoja tai Fragmentteja; kaikki käyttöliittymät toteutetaan Jetpack Composella (Material 3).
- Kirjoita kaikki loppukäyttäjälle näkyvät tekstit, sisällönkuvaukset (`contentDescription`) ja virheilmoitukset selkeällä suomen kielellä.
- Kun muutat Room-tietokannan tauluja tai DAO-rajapintoja, varmista että muutos vastaa 4 taulun tietomallia (`kansio`, `kuvakortti`, `kuvaresurssi`, `vsd_hotspot`) ja huomioi pehmeän poiston (`is_deleted`).
- Älä committaa tai pushaa muutoksia automaattisesti; käyttäjä hoitaa Git-commitit itse.

## Vaihe 4: muokkaustila
- Lukko avaa asetusten mukaisen PIN-/kertolaskutarkistuksen tai vahvistuksen. Kolmen sormen alaspyyhkäisy avaa SWIPE-/NONE-tilassa muokkauksen suoraan.
- Kansio avataan yhdellä painalluksella. Tuplapainallus avaa muokkauksen; pitkä painallus aloittaa monivalinnan. TalkBackin toimintovalikossa ovat myös Muokkaa- ja Valitse-toiminnot.
- Editorin Takaisin ja järjestelmän Back tallentavat koko muokkauserän atomisesti. Punainen Peruuta hylkää erän ja poistaa vain sen uudet mediatiedostot.
- Lisää-painiketta siirretään yli sekunnin painalluksen jälkeen raahaamalla tai saavutettavuustoiminnon nuolipainikkeilla. Kuvan kohdistus ja äänitteen rajaus onnistuvat myös ilman raahaamista.
- Editorin ja Kuvan kohdistus -ikkunan kuvavalinta on yhteinen. Jokaisen kuvan kohdistus säilyy erikseen; Nollaa kohdistus koskee vain valittua kuvaa. Esikatselu näyttää samat kuvakerrokset kuin lopullinen kortti tai kansio.
- Tekstikenttien ulkopuolinen kosketus ja Valmis-näppäin sulkevat syötön myös symbolihaussa ja lukitusdialogissa. Kosketuksen tarkkailu ei saa kuluttaa muiden säätimien eleitä.
- Poistot ovat pehmeitä ja kumottavissa erä kerrallaan. Poistu muokkaustilasta tekee pysyvän siivouksen; asetuksissa käyminen ei päätä istuntoa. Asetusten varsinainen editori kuuluu vaiheeseen 5.
- CameraX ja galleria tallentavat kuvat sisäiseen tallennustilaan. Kamera- ja mikrofoniluvat pyydetään vasta toimintoa käytettäessä.

## Vaihe 5: asetukset, vakaus ja varmuuskopiot
- Asetukset avataan muokkaustilan yläpalkista. Paluu asetuksista ei lukitse istuntoa eikä tyhjennä poistojen kumoamispinoa. Onnistunut varmuuskopion palautus tyhjentää vanhan sisällön valinnat ja kumoamispinon sekä palaa aloituskansioon.
- Asetukset tallentuvat Preferences DataStoreen. PIN vaihdetaan erillisellä tallennuksella, ja siinä on oltava neljä numeroa.
- Lepotilan eston aikajakso lasketaan viimeisimmästä käyttäjän toiminnasta. Kellonaikaraja koskee jokaista päivää erikseen: rajan jälkeen esto on pois päältä, ja seuraavan vuorokauden alussa se on jälleen voimassa rajaan asti. Keskiyön raja tarkoittaa, ettei estoa ole.
- Käyttötilan aloitussivulta poistutaan kahdella järjestelmän Takaisin-painalluksella enintään kahden sekunnin välein. Kansioiden sisäinen paluunavigointi säilyy ennallaan.
- SAF-vienti ja -palautus käyttävät ZIP-tiedostoa ilman omaa pilvipalvelinta. Google Drive on käytettävissä, jos laitteessa on sitä tukeva tiedostopalvelu. Käyttäjä voi valita myös laitteen tallennustilan.
- Arkiston versio 1 sisältää `backup_data.json`-tiedoston (skeemaversio, neljän taulun aktiiviset rivit ja Kirjastosi-kuvien polkulista), `settings.json`-tiedoston (kaikki AppSettings-kentät ja tavutusharjoittelun laskurit) sekä viitatut `images/`- ja `audio/`-tiedostot ja käyttämättömät kirjastokuvat. Sisäiset `icon:`-tunnisteet säilyvät sellaisinaan. Poistettuun kohdekansioon osoittavan aktiivisen alueen `target_id` viedään tyhjänä.
- ZIP-tiedostoa ei salata: se sisältää myös PIN-koodin ja henkilökohtaisen median. Säilytä varmuuskopiot turvallisessa paikassa.
- Palautus tarkistaa arkiston, polut, rakenteen, asetukset, viitteet ja mediat ennen tietojen vaihtoa. Kansiot lisätään iteratiivisesti yläkansio ensin. Roomin tietojen vaihto tehdään yhdessä transaktiossa; epäonnistuneen vaihdon asetukset perutaan. Mediaa ei ylikirjoiteta eikä poisteta; palautetun Kirjastosi-näkymän ulkopuoliset vanhat kuvat jäävät levylle piiloon.
- Palautuksen enimmäiskoko on 512 MiB pakattuna ja purettuna, rakennetiedoston enimmäiskoko 16 MiB ja arkiston enimmäismäärä 20 000 merkintää. Työkansio on sovelluksen välimuistissa. Sovelluksen prosessin tappaminen kesken Roomin ja DataStoren erillisten tallennusten ei kuulu näiden kahden tietovaraston yhteiseen transaktiotakuuseen.
- ZIP-palvelun JVM-testit käyttävät vain testiriippuvuutena `org.json:json`-kirjastoa. Sovelluksessa käytetään Androidin omaa `org.json`-toteutusta. Laitetestit kattavat lisäksi Roomin todelliset vierasavaimet ja palautustransaktion.

## Käyttötilan pito ja tavutettu puhe
- Pitoaika aktivoi kohteen heti kynnyksellä. Pitopalkki täyttyy saman ajan kuluessa. Ennen kynnystä nostaminen, kohteelta poistuminen tai vierityksen kuluttama ele peruu valinnan. Kohteen sisäinen liike ei yksin peru pitoa; nollaviiveellä valinta tapahtuu tavallisella nostolla ilman ajastettua odotusta.
- `TouchInputGuard.onHold` säilyttää kosketuslukon nostoon/peruutukseen asti. `finishActivation` päättää vain aktivointikomennon lukon. Debounce alkaa aktivoinnista, eikä nosto aktivoi pidolla jo valittua kohdetta uudelleen.
- Tavutus käyttää ensisijaisesti `word_forms`-tavuja, muuten `FinnishSyllabifier`-sääntöjä. Sääntöpohjainen tavutus ei tunnista kaikkia yhdyssanarajoja tai vierasnimiä; ne voi korjata eksplisiittisellä tavutuksella.
- Tavutuspuheessa normaalia korttiääntä (myös rajattua omaa äänitettä) tai kansion TTS-nimeä seuraa 400 ms tauko. Tavut puhutaan erillisinä TTS-jaksoina, välissä 210 ms hiljaisuus ja sanojen välissä 320 ms. Yksittäinen vokaalitavu puhutaan nopeammin ja sen jälkeinen tauko on 90 ms lyhyempi. Yhteensä alle kaksitavuista ilmausta ei toisteta uudelleen.
- Uusi äänikomento keskeyttää ja siivoaa koko edellisen toiston ennen aloittamista. Viestipalkin lause ja asetusten ääniesikatselu pysyvät normaalina puheena.

## Vaihe 6: tilannekuvasivut ja skannaus
- VSD käyttää Room-skeemaversiota 2 (tietoja säilyttävä migraatio 1 → 2). ZIP-arkiston versio on 1. Uudet muotonimet ovat `RECTANGLE`, `CIRCLE` ja `FREEFORM`; vanhat `RECT` ja `POLYGON` sekä koordinaattitaulukot luetaan edelleen.
- `VsdGeometry` käyttää taustakuvan ContentScale.Fit-piirtoaluetta. Suorakulmion JSON on `{"x":0.1,"y":0.2,"width":0.3,"height":0.4}`, ympyrän `{"cx":0.5,"cy":0.5,"radius":0.2}` ja vapaan alueen `{"points":[[0.1,0.1],[0.9,0.1],[0.5,0.8]]}`. Koordinaatit ovat suhteellisia; ympyrän säde suhteutetaan kuvan lyhyempään sivuun.
- VSD-editorin tausta, kansikuvat ja kaikki alueet ovat yksi luonnos. Takaisin tallentaa erän yhdessä Room-transaktiossa. Peruuta hylkää erän ja poistaa vain sen uudet, viittaamattomat mediat. Alueiden poistot voi kumota sekä luonnoksessa että tallentamisen jälkeen muokkausistunnossa.
- VSD-editorin hybridipainike tallentaa ensin ja avaa sivun tavallisen sisältöeditorin korttien ja alikansioiden lisäämistä varten. Taustakuvan vaihto säilyttää alueiden suhteelliset sijainnit.
- Skannauksen kohteilla on vakaat tunnisteet. Näkymän vaihto nollaa indeksin; tavallinen tilapäivitys ei käynnistä ajastinta uudelleen. Skannaus pysähtyy käyttötilan piiloutuessa, sovelluksen siirtyessä taustalle ja lukitusdialogin ajaksi.
- Automaattinen valinta: näyttökosketus, Enter, välilyönti, DPAD-keskipainike tai äänenvoimakkuus ylös. Manuaalinen Seuraava: välilyönti, Tab, nuoli oikealle/alas tai äänenvoimakkuus alas; Valitse: Enter, DPAD-keskipainike tai äänenvoimakkuus ylös. Pitkän näppäinpainalluksen toistoa ei käsitellä uutena valintana.
- Skannaustilan kansiovalinta pysyy aktiviteetin ikkunassa, jotta laitteistokytkimet toimivat myös siinä. Lukko ja kolmen sormen ele ovat käytettävissä kosketuskerroksesta huolimatta.
- ZIP-arkiston versio säilyy 1:nä. Uudet skannausasetukset puuttuvasta vanhasta arkistosta saavat oletusarvot; VSD-taustojen `icon:`-tunnisteet säilyvät ilman mediatiedostoa. Taustakuvat ja alueiden äänitteet viedään ja palautetaan muiden medioiden tavoin.

## Käyttäjätestauksen parannukset
- Kolmen sormen alaspyyhkäisy avaa muokkaustilan suoraan kertolasku-, vahvistus-, pyyhkäisy- ja ei suojausta -tiloissa. PIN-suojaus kysytään myös eleellä. Lukkopainike kysyy aina asetetun tarkistuksen. Oikea kertolaskuvastaus avaa muokkauksen heti; virhe näkyy vasta Avaa- tai Valmis-painalluksesta. PIN vaatii erillisen hyväksynnän.
- Navigaatiopalkin Koti, Kansiot ja Muut ydinsanat ovat nimettyjä symbolipainikkeita ilman näkyvää tekstiä. Ydinsanoissa, kuten Kyllä ja Ei, säilyvät symbolit ja tekstit. Skannauksessa kaikki enintään kuusi ydinsanaa näkyvät suoraan. Kansiovalinnan kuvat sovitetaan väljemmälle kuva-alueelle. VSD-sivun ja ruudukon Takaisin on sama kelluva painike oikeassa alakulmassa.
- Viestipalkin vähimmäiskorkeus on 84 dp ja sen painikkeet 56 dp. VSD-kansiot erottuvat katkoviivakehyksellä ja Tilannekuva-merkillä.
- Tavutuspuheessa kortin, kansion ja aktiivisuuskentän suurennus näkyy vähintään `max(perusaika, 3,2 s, 1,4 s + 450 ms × tavut)` ja lisäksi puheen loppuun asti, yhteensä enintään 20 s. `TtsSyllablePronunciationSanitizer` normalisoi vain TTS-tavut ja ehkäisee lyhennelaajennuksia ääntämistuella; näkyvä tavutus ei muutu. Moottorikohtainen ääntäminen tarkistetaan laitteella.
- Äänitys käyttää VOICE_RECOGNITION-lähdettä, MPEG-4/AAC-muotoa, monoa, 44,1 kHz:n näytteenottotaajuutta ja 128 kbit/s:n bittinopeutta. Värinä on 45 ms:n kertaisku Vibrator-rajapinnalla.
- VSD-taustakuvan kääntö tallentaa uuden kuvatiedoston ja kiertää alueet samalla `VsdGeometry.rotateClockwise`-funktiolla. Uusi alue jää ensin hienosäätötilaan, jossa on kahvat ja siirtopainikkeet. Valmis avaa alueen tiedot.
- Sovelluksen nimi on Symbo. Ikoni on adaptiivinen vektori: tumma sininen #0D2B52 tausta ja oranssi #FF9500 puhekupla. Rasteri-mipmapeja ei käytetä, koska minSdk on 26.

## Käyttäjätestauksen parannuskierros 2
- Värinä käyttää esteettömyysattribuutteja. Asetukset ilmoittavat laitteen mahdollisista rajoituksista ja tarjoavat turvalliset siirtymät ääni- ja näyttöasetuksiin ilman WRITE_SETTINGS-lupaa.
- VSD-viestielementin pikkukuva rajataan alueen suhteellisesta bounding boxista 7 prosentin marginaalilla. Coil näytteistää ja välimuistittaa kuvan; viestipalkin piilotus ei estä alueiden toimintaa.
- Kuudes ydinsana on sallittu. Kun kuusi muuta korttia on kiinnitetty, uuden kortin kiinnitys on passiivinen ja syy näkyy editorissa. Nykyisen ydinsanan voi aina irrottaa.
- Kameran esikatselu ja kuvaus jakavat ViewPortin. Neliökehikon rajaus tehdään ennen vahvistusta, ja vahvistettu kuva tallennetaan sellaisenaan.
- Asetuksissa on yksi kiinteä Takaisin-painike. Lepotilan eston Tallennettu-vahvistus ja 900 ms vihreä palaute näytetään vasta onnistuneen tallennuksen jälkeen.

## Käyttäjätestauksen parannuskierros 3
- Kaikki liukusäätimet ja niiden arvotekstit on sisennetty 24 dp. Liukusäätimet sulkevat reunaeleet pois niitä tukevilla laitteilla.
- Näyttö- ja värinäasetuksiin siirrytään korostusparametreilla tai turvallisella varasiirtymällä. Näkyvä vihje neuvoo oikeaan kohtaan myös valmistajakohtaisissa valikoissa.
- Kortin, kansion ja kohdistusikkunan valittua kuvaa voi kiertää 90° myötäpäivään. Kierto huomioi EXIF-suunnan, tallentaa uuden tiedoston ja säilyttää alkuperäisen. Myös sisäinen symboli voidaan kiertää kuvakopioksi.
- Kamera käyttää korteille ja kansioille entistä neliörajausta. VSD-taustalle tallennetaan laajempi, esikatselun luonnollisen kuvasuhteen mukainen kehys.
- Uuden VSD-suorakulmion vähimmäisalkukoko on 0,32 × 0,28 ja ympyrän säde 0,18 kuvan lyhyemmästä sivusta. Kahvan osumasäde on 32 dp, ja lähin kahva valitaan ennen alueen siirtämistä.
- Roomin versio on 2. Migraatio 1 → 2 lisää nullable-kentän `vsd_hotspot.word_forms` säilyttäen käyttäjän tiedot. ZIP-arkiston versio on edelleen 1; vanhan arkiston puuttuvat VSD-sanamuodot ovat tyhjät.
- Taivutusmuodot-tilassa ja viestipalkin ollessa näkyvissä muotoja sisältävä kortti tai VSD-alue odottaa perusmuodon tai taivutusmuodon valintaa ennen viestiin lisäämistä. Valinta säilyttää kuvan tai VSD-pikkukuvan ja sulkee valitsimen. Valitsin kuuluu myös skannauskohteisiin.
- Käännetyn viestipalkin sekvenssi odottaa 550 ms, näyttää suuremman lukunäkymän ja seuraa TTS:n aloituspalautetta tai oman äänitteen käynnistymistä. Lopussa on 500 ms lukuviive. Uusi napautus, muokkaus tai näkymän poistuminen peruu toiston.

## Käyttäjätestauksen parannuskierros 4
- VSD-editorin zoomaus on 1–4-kertainen. Kahden sormen ele siirtää ja zoomaa kuvaa kaikissa piirto- ja hienosäätövaiheissa. Toinen sormi peruu yksisormisen luonnoseleen; jäljelle jäänyt sormi ei aloita uutta piirtoa ennen kaikkien sormien nostamista. Kahvan tai alueen raahaus vahvistetaan vasta nostossa.
- `VsdZoomTransform` muuntaa Fit-kuva-alueen näytön koordinaateiksi ja takaisin sekä rajaa panoroinnin. Viivat ja kahvat piirretään näytön koordinaateissa: kahvan osumasäde pysyy 32 dp:nä zoomauksesta riippumatta. Zoomaus-, nollaus- ja siirtopainikkeet ovat kuvan vieressä.
- Vapaan alueen Aloita uudelleen- ja Valmis – sulje alue -painikkeet näkyvät heti kuvan alapuolella. Sulkeminen vaatii vähintään kolme pistettä; virheellistä monikulmiota ei tallenneta.
- TTS-tavujen suodatin suojaa tunnettuja lyhenteitä ja englannin kanssa samoin kirjoitettavia puhetavuja. Turvallisiin lyhyisiin tavuihin ei lisätä ääntämistukea, ja pitkät vokaalit säilyvät. Vain erilliset puhetavut muunnetaan; näkyvä tavutus ja tavallinen puhe eivät muutu. TTS-moottorien lopullinen ääntäminen on edelleen kuunneltava laitteella.
- Viestipalkin suurennettu lukunäkymä toimii molemmissa asennoissa: 0° avautuu heti ja 180° säilyttää 550 ms aloitusviiveen. Korostus seuraa äänen todellista aloitusta; lopussa on 500 ms lukuviive. Sulje, uusi valinta, tyhjennys ja navigointi peruuttavat toiston.
- `FolderWithImages.coverImages` käyttää VSD-taustaa vain, kun erillisiä kuvaresursseja ei ole. Varakuva rajataan korteissa Crop-asetuksella. Se ei kuulu `images`-riveihin eikä tallennu Roomiin editorista. Sama FolderTile palvelee ruudukkoja ja kansiovalintoja.
- Hotspotin `VsdThumbnail` välitetään sekä viestiin että keskitettyyn suurennukseen, myös piilotetulla viestipalkilla ja kohdekansioon siirryttäessä. Molemmat käyttävät samaa 7 prosentin marginaalilla rajattua kuvaa, myös symbolitaustoilla. Room-versio pysyy 2:ssa ja ZIP-versio 1:ssä.

## Vaihe 7: kirjasto, järjestely ja kielellinen harjoittelu
- Kirjastosi näyttää sisäisen tallennustilan luettavat omat kuvat polun mukaan ilman kaksoiskappaleita. Avoimen luonnoksen uudet kuvat ja hylätyt tuonnit eivät kuulu kirjastoon. Tallennetut kuvat säilyvät kirjastossa myös viimeisen korttiliitoksen poistamisen jälkeen.
- Kirjastosta tai kuvaehdotuksesta uudelleenkäytetty kuva ei ole luonnoksen uusi media: Peruuta ei poista sitä. Käytössä olevan kuvan pysyvä poisto estetään, myös VSD-taustoilla, avoimissa luonnoksissa ja kumottavissa poistoissa. Poisto tarkistaa Room-viitteet uudelleen transaktiossa ja poistaa vain valitut kuvat MediaStorageManagerin kautta.
- Järjestä-tilan vähintään 52 dp:n painikkeet tallentavat järjestyksen heti. Kansiot ja kortit säilyvät nykyisen käyttöliittymän mukaisissa omissa ryhmissään. Repository järjestää nykyiset saman kansion rivit yhdessä transaktiossa `sort_order`-kentillä; Room-versio on edelleen 2.
- Yläpalkin Poista-tila valitsee kohteet yhdellä napautuksella; Poista valitut poistaa ne pehmeästi. Pitkä painallus normaalitilassa valitsee vain muokkausta varten. Moniportainen Kumoa palauttaa poistot.
- `syllableLimitFirstThree` on oletuksena pois. Tavutus-tilassa hyväksytyt aktivoinnit käyttävät DataStoren atomista laskuria avaimilla `card_<id>`, `folder_<id>` ja `hotspot_<id>`. Kolmen kerran jälkeen sekä näkyvä että puhuttu tavutus jäävät pois. Nollausvahvistus näytetään vasta onnistuneen tallennuksen jälkeen.
- ZIP-versio on edelleen 1. Vanhan ZIPin puuttuva tavutusraja on false; puuttuva laskurikenttä tarkoittaa tyhjiä laskureita, eikä puuttuva kirjastolista korvaa kohdelaitteen kirjastoa.
- Kuvaehdotukset ja muokattavat tavutus-/taivutusehdotukset toimivat kokonaan ilman verkkoa. Sääntöpohjaiset ehdotukset eivät ole täydellinen suomen kielen analyysi. Tarkista erityisesti nimet ja yhdyssanat ennen tallennusta.
- Asetusten Ohje ja lukitus -osion pikaopas neuvoo myös Androidin näytön kiinnityksen. Turvallisuusasetusten avaus käyttää tarkistettua varasiirtymää yleisasetuksiin. Sovellus ei ota laitehallintaoikeuksia.

## Käyttäjätestauksen parannuskierros 5
- Käyttö- ja muokkausruudukon `AacGridLayout` jakaa sarakemäärän, suunnan, välit ja korttien mittasuhteet. Pystyasennossa vieritys on pystysuuntainen ja vaaka-asennossa vaakasuuntainen. Ydinsanat eivät muuta sisältöruudukon järjestystä; niitä voi muokata muokkaustilan tähtipainikkeesta.
- Järjestä-tilassa kahva aloittaa raahauksen heti. Muu korttipinta vaatii 180 ms paikallaan pidon; aiempi liike jää ruudukon vieritykselle. Reunavieritys ja kohdepaikan korostus toimivat raahauksen aikana. Nosto tallentaa kohdetunnisteisiin perustuvan siirron yhdessä Room-transaktiossa. Valitun kohteen vähintään 52 dp:n siirtonuolet ovat alareunassa.
- Tavallisen muokkaustilan pitkä painallus kestää vähintään 550 ms ja aloittaa muokkausvalinnan. Järjestä ja Poista ovat toisensa poissulkevia tiloja. Valittu kohde merkitään ylänurkan merkillä ja korostusreunuksella.
- Taivutusehdotukset lisätään vain painikkeella: aiempi järjestys ja käsin syötetyt muodot säilyvät, ja vain uudet muodot lisätään loppuun kirjainkoosta riippumatta. Tavutus ja taivutusmuodot säilyvät samassa `word_forms`-JSONissa.
- `shortenLongTileLabels` on oletuksena false. DataStore ja ZIP säilyttävät asetuksen; puuttuva vanhan arkiston kenttä tarkoittaa false-arvoa. Lyhennys koskee vain ruutukortteja. Viestipalkki ja suurennus säilyttävät koko nimen ja erillisen kuva-alueen. Pitkää viestitekstiä voi vierittää. Keskitetyn palautteen ylipitkä teksti liikkuu tarvittaessa itsestään ilman ruudukon kosketuksia kuluttavaa kerrosta.
- Pikaohjeen viisi pääosiota käyttävät paikallisia Compose-kuvituksia ja lyhyitä luettelokohtia. Sulje ohje pysyy alareunassa. Lisää-valikossa kuvalähteet ja uudet kohteet ovat erillisissä ryhmissä. Kuvan kääntö on heti editorin esikatselun alla sekä edelleen kohdistusikkunassa.
- Room-versio pysyy 2:ssa ja ZIP-versio 1:ssä. Sääntöpohjaiset taivutukset ovat muokattavia ehdotuksia, eivät täydellinen suomen kielen analyysi.

## Vaihe 7A: tavutus, siirto ja viestipalkki
- Erillisten puhetavujen TTS-syöte käyttää rajattua ääntämistukea lyhenteille ja englannin homografeille. Yksittäisellä vokaalilla on nopeampi puhenopeus ja lyhyempi jälkitauko; kirjoitusasu ja tavallisen puheen nopeus säilyvät. Tarkista ääntäminen myös laitteella.
- Muokkausvalinnan Siirrä-valinta selaa kansioita. Room tarkistaa kohteen ja estää syklit ennen siirtoa. Tilannekuvan hybridikerrokseen voi siirtää vain kuvakortteja. Siirron voi kumota muokkausistunnossa.
- Älykäs lausemuotoilu on oletuksena pois. Välimerkin voi lisätä viimeisen kuvan perään ja poistaa yksitellen. Rajattu paikallinen taivutus kunnioittaa käsin valittuja muotoja. Ilman omia äänitteitä viesti puhutaan yhtenä lausumana, ja korostus käyttää TTS:n merkkialueita, jos moottori toimittaa ne.
- Androidin navigaatiopalkki piilotetaan oletuksena. Pyyhkäisy alareunasta näyttää sen tilapäisesti; asetus palauttaa palkin pysyvästi näkyviin. Kertolaskun oikea vastaus avaa muokkauksen heti; PIN-koodi vahvistetaan erikseen.
