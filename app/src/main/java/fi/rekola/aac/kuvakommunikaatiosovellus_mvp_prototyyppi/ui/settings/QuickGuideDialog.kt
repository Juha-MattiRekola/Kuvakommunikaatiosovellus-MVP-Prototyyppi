package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun QuickGuideDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var settingsError by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(0.92f),
            shape = MaterialTheme.shapes.large,
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Symbon pikaohje", style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text("Sulje ohje")
                }
                HorizontalDivider()
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GuideHeading(Icons.Default.Home, "Käyttötila: valitse ja kerro")
                    Text("Paina kuvakorttia: sana kuuluu ja kortti suurenee asetusten mukaan. " +
                        "Kansio avautuu yhdellä painalluksella. Koti vie aloitussivulle ja Takaisin edelliseen kansioon.")
                    Text("Tilannekuvasivulla paina kuvan merkittyä aluetta. Alue voi puhua tai avata kansion. " +
                        "Tavallisia kortteja voi olla myös tilannekuvan alla.")
                    Text("Viestipalkki kokoaa valitut sanat. Paina palkkia kuullaksesi lauseen. " +
                        "Voit poistaa viimeisen sanan, tyhjentää palkin tai kääntää sen 180° keskustelukumppanille. " +
                        "Suuresta lukunäkymästä poistutaan Sulje-painikkeella.")
                    Text("Kyllä ja Ei ovat ydinsanapalkissa. Muut-painikkeesta löydät muut kiinnitetyt ydinsanat. " +
                        "Ydinsanoja voi olla enintään kuusi.")

                    GuideHeading(Icons.Default.Edit, "Muokkaustila: rakenna oma sanasto")
                    Text("Lukkopainike avaa asetetun tarkistuksen: kertolaskun, PIN-koodin tai vahvistuksen. " +
                        "Kolmen sormen alaspyyhkäisy avaa muokkauksen suoraan muissa suojauksissa, " +
                        "mutta PIN-suojauksessa tarvitaan aina PIN-koodi.")
                    Text("Lisää-painikkeesta luot kortin tai kansion. Valitse kuva symbolikirjastosta, " +
                        "galleriasta tai kamerasta. Voit muuttaa kuvan kohdistusta, värejä, puhetta ja äänitettä. " +
                        "Tilannekuvasivulle valitaan taustakuva ja piirretään puhuvat alueet.")
                    Text("Kirjastosi sisältää sovellukseen tuodut omat kuvat. Voit käyttää samaa kuvaa uudelleen. " +
                        "Kirjastosta poistaminen on pysyvää: lue vahvistus huolellisesti. Sitä ei voi kumota.")
                    Text("Tuplapainallus avaa kortin tai kansion muokkauksen. Takaisin tallentaa ja punainen " +
                        "Peruuta hylkää muutokset. Paina Järjestä ja siirrä kohteita painikkeilla. " +
                        "Kansiot ja kortit järjestetään omissa ryhmissään. Lopuksi paina Valmis järjestely. " +
                        "Pitkä painallus aloittaa valinnan. Roskakori poistaa valitut kohteet ja Kumoa palauttaa " +
                        "poistoja. Kumoa ennen muokkaustilasta poistumista: silloin poistot siivotaan pysyvästi.")

                    GuideHeading(Icons.Default.Settings, "Sanojen tuki ja ohjaustavat")
                    Text("Sanojen tuki -asetuksesta valitaan tavutus tai taivutusmuodot. Tavutus puhuu ensin " +
                        "sanan ja sitten tavut. Taivutusmuodot-tilassa valitse haluamasi muoto ennen viestiin lisäämistä.")
                    Text("Tavuta vain kolme ensimmäistä kertaa on aluksi pois päältä. Kun se on päällä, " +
                        "jokaisen kortin, kansion ja tilannekuvan alueen kolme ensimmäistä valintaa tavutetaan. " +
                        "Neljäs valinta on tavallinen. Kerrat muistetaan myös uudelleenkäynnistyksen jälkeen. " +
                        "Nollaa tavutuksen harjoittelukerrat aloittaa harjoittelun alusta. Lauseen toisto ei kuluta kertoja.")
                    Text("Painalluksen vähimmäiskesto auttaa tahattomiin kosketuksiin. Pidä painettuna, kunnes " +
                        "pitopalkki täyttyy. Tuplapainalluksen estoaika ehkäisee toistuvia valintoja. " +
                        "Muokkaustilassa näitä viiveitä ei käytetä.")
                    Text("Skannaus korostaa yhden kohteen kerrallaan. Automaattisessa skannauksessa valitse " +
                        "näyttökosketuksella, Enterillä tai äänenvoimakkuus ylös -painikkeella. Manuaalisessa " +
                        "skannauksessa Seuraava on välilyönti tai äänenvoimakkuus alas; Valitse on Enter tai " +
                        "äänenvoimakkuus ylös. Näkyvät ohjauspainikkeet voi ottaa käyttöön asetuksista.")

                    GuideHeading(Icons.Default.Lock, "Pidä Symbo näytöllä")
                    Text("Näytön kiinnitys on Androidin toiminto. Se ei ole sama kuin Symbon muokkauslukko. " +
                        "Valikkojen nimet ja poistumiseleet vaihtelevat laitteittain.")
                    Text("1. Avaa laitteen turvallisuusasetukset. Etsi Näytön kiinnitys tai Sovelluksen kiinnitys.\n" +
                        "2. Ota kiinnitys käyttöön. Valitse myös PIN-koodin tai näytön lukituksen kysyminen poistuttaessa.\n" +
                        "3. Palaa Symboon. Avaa viimeksi käytetyt sovellukset, paina Symbon kuvaketta ja valitse Kiinnitä.\n" +
                        "4. Harjoittele irrottaminen aikuisen kanssa laitteen näyttämillä ohjeilla. " +
                        "Eleohjauksessa se on usein pyyhkäisy ylös ja pito; painikeohjauksessa kahden painikkeen pito.")
                    Button(
                        onClick = {
                            settingsError = null
                            openDeviceSettings(context, Settings.ACTION_SECURITY_SETTINGS,
                                "Laitteen asetuksia ei voitu avata. Avaa ne laitteen omasta Asetukset-sovelluksesta.",
                                { settingsError = it })
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text("Avaa laitteen turvallisuusasetukset") }
                    settingsError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }

                    GuideHeading(Icons.Default.Info, "Varmuuskopioi turvallisesti")
                    Text("Tallenna varmuuskopio asetuksista ZIP-tiedostona laitteen muistiin tai esimerkiksi " +
                        "Google Driveen, jos se näkyy tiedostovalitsimessa. Palautus korvaa nykyisen sanaston ja " +
                        "asetukset sekä nollaa tavutuksen harjoittelukerrat. Tee ensin kopio nykyisistä tiedoista.")
                    Text("ZIP-tiedostoa ei salata. Se sisältää henkilökohtaiset kuvat, äänitteet ja PIN-koodin. " +
                        "Säilytä tiedosto turvallisessa paikassa äläkä jaa sitä ulkopuolisille.")
                }
            }
        }
    }
}

@Composable
private fun GuideHeading(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null)
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    }
}
