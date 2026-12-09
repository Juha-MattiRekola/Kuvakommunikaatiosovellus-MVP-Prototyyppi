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