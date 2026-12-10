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