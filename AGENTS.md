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
- Asetukset tallentuvat Preferences DataStoreen. PIN vaihdetaan erillisellä tallennuksella, ja siinä on oltava neljä numeroa. Kytkinskannauksen asetuksia ei näytetä ennen vaihetta 6.
- Lepotilan eston aikajakso lasketaan viimeisimmästä käyttäjän toiminnasta. Kellonaikaraja koskee jokaista päivää erikseen: rajan jälkeen esto on pois päältä, ja seuraavan vuorokauden alussa se on jälleen voimassa rajaan asti. Keskiyön raja tarkoittaa, ettei estoa ole.
- Käyttötilan aloitussivulta poistutaan kahdella järjestelmän Takaisin-painalluksella enintään kahden sekunnin välein. Kansioiden sisäinen paluunavigointi säilyy ennallaan.
- SAF-vienti ja -palautus käyttävät ZIP-tiedostoa ilman omaa pilvipalvelinta. Google Drive on käytettävissä, jos laitteessa on sitä tukeva tiedostopalvelu. Käyttäjä voi valita myös laitteen tallennustilan.
- Arkiston versio 1 sisältää `backup_data.json`-tiedoston (skeemaversio ja neljän taulun aktiiviset rivit), `settings.json`-tiedoston (kaikki AppSettings-kentät) sekä viitatut `images/`- ja `audio/`-tiedostot. Sisäiset `icon:`-tunnisteet säilyvät sellaisinaan. Poistettuun kohdekansioon osoittavan aktiivisen alueen `target_id` viedään tyhjänä.
- ZIP-tiedostoa ei salata: se sisältää myös PIN-koodin ja henkilökohtaisen median. Säilytä varmuuskopiot turvallisessa paikassa.
- Palautus tarkistaa arkiston, polut, rakenteen, asetukset, viitteet ja mediat ennen tietojen vaihtoa. Kansiot lisätään iteratiivisesti yläkansio ensin. Roomin tietojen vaihto tehdään yhdessä transaktiossa; epäonnistuneen vaihdon asetukset perutaan. Uusi media saa yksilölliset polut, joten vanhaa mediaa ei ylikirjoiteta. Vanhoja mediatiedostoja ei poisteta palautuksen yhteydessä.
- Palautuksen enimmäiskoko on 512 MiB pakattuna ja purettuna, rakennetiedoston enimmäiskoko 16 MiB ja arkiston enimmäismäärä 20 000 merkintää. Työkansio on sovelluksen välimuistissa. Sovelluksen prosessin tappaminen kesken Roomin ja DataStoren erillisten tallennusten ei kuulu näiden kahden tietovaraston yhteiseen transaktiotakuuseen.
- ZIP-palvelun JVM-testit käyttävät vain testiriippuvuutena `org.json:json`-kirjastoa. Sovelluksessa käytetään Androidin omaa `org.json`-toteutusta. Laitetestit kattavat lisäksi Roomin todelliset vierasavaimet ja palautustransaktion.

## Käyttötilan pito ja tavutettu puhe
- Pitoaika aktivoi kohteen heti kynnyksellä. Pitopalkki täyttyy saman ajan kuluessa. Ennen kynnystä nostaminen, kohteelta poistuminen tai touchSlopin ylittävä liike peruu valinnan; nollaviiveellä valinta tapahtuu tavallisella nostolla ilman ajastettua odotusta.
- `TouchInputGuard.onHold` säilyttää kosketuslukon nostoon/peruutukseen asti. `finishActivation` päättää vain aktivointikomennon lukon. Debounce alkaa aktivoinnista, eikä nosto aktivoi pidolla jo valittua kohdetta uudelleen.
- Tavutus käyttää ensisijaisesti `word_forms`-tavuja, muuten `FinnishSyllabifier`-sääntöjä. Sääntöpohjainen tavutus ei tunnista kaikkia yhdyssanarajoja tai vierasnimiä; ne voi korjata eksplisiittisellä tavutuksella.
- Tavutuspuheessa normaalia korttiääntä (myös rajattua omaa äänitettä) tai kansion TTS-nimeä seuraa 400 ms tauko. Tavut puhutaan erillisinä TTS-jaksoina, välissä 210 ms hiljaisuus ja sanojen välissä 320 ms. Yhteensä alle kaksitavuista ilmausta ei toisteta uudelleen.
- Uusi äänikomento keskeyttää ja siivoaa koko edellisen toiston ennen aloittamista. Viestipalkin lause ja asetusten ääniesikatselu pysyvät normaalina puheena.