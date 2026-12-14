package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val guideBlue = Color(0xFF0D2B52)
private val guideOrange = Color(0xFFFF9500)

@Composable
fun QuickGuideDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var settingsError by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 640.dp)
            .fillMaxWidth().fillMaxHeight(.95f), shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Symbon pikaohje", style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    GuideSection("Käyttötila: valitse ja kerro", {
                        GuideDiagram("Kansio avaa sivun, kuvakortti puhuu ja tilannekuvan alue puhuu. Viestin voi kääntää 180 astetta.") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniTile("Kansio", Icons.Default.Folder, Modifier.weight(1f))
                                MiniTile("Kuvakortti", Icons.Default.Image, Modifier.weight(1f))
                                MiniTile("Tilannekuva", Icons.Default.Panorama, Modifier.weight(1f), scene = true)
                            }
                            Surface(color = guideBlue, contentColor = Color.White, shape = MaterialTheme.shapes.small) {
                                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text("Viestipalkki")
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ScreenRotation, null); Text("180°")
                                    }
                                }
                            }
                        }
                    }, listOf(
                        "Paina kuvakorttia. Sana kuuluu ja kortti suurenee asetusten mukaan.",
                        "Paina kansiota ja avaa sivu. Koti vie aloitussivulle. Takaisin palaa edelliseen kansioon.",
                        "Paina tilannekuvan merkittyä aluetta. Se puhuu tai avaa kansion. Myös kuvan alla voi olla kortteja.",
                        "Viestipalkki kokoaa sanat. Paina palkkia ja kuuntele lause. Voit poistaa viimeisen sanan, tyhjentää viestin tai kääntää sen 180°. Sulje lopettaa lukunäkymän.",
                        "Kyllä ja Ei ovat ydinsanapalkissa. Muut avaa muut ydinsanat. Ydinsanoja voi olla enintään kuusi.",
                        "Pitkien nimien lyhennys koskee vain ruudukkoa. Viestissä ja suurennuksessa koko nimi säilyy.",
                    ))
                    GuideSection("Muokkaustila: rakenna oma sanasto", {
                        GuideDiagram("Avaa lukosta tai kolmella sormella alaspäin. Lisää, järjestä kahvasta, poista roskakoriin ja kumoa nuolesta.") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniTile("Avaa", Icons.Default.Lock)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Row { repeat(3) { Icon(Icons.Default.South, null, Modifier.size(24.dp), tint = guideBlue) } }
                                    Text("3 sormea", color = guideBlue, style = MaterialTheme.typography.labelMedium)
                                }
                                MiniTile("Lisää", Icons.Default.Add)
                                MiniTile("Järjestä", Icons.Default.DragIndicator)
                                MiniTile("Poista", Icons.Default.Delete)
                                MiniTile("Kumoa", Icons.AutoMirrored.Filled.Undo)
                            }
                        }
                    }, listOf(
                        "Lukkopainike kysyy asetetun kertolaskun, PIN-koodin tai vahvistuksen.",
                        "Pyyhkäise kolmella sormella alas ja avaa muokkaus. PIN-suojauksessa tarvitaan aina PIN-koodi.",
                        "Lisää (+) avaa kuvalähteet ja uudet kohteet omissa ryhmissään. Kirjastosi, symbolit, galleria ja kamera toimivat ilman omaa verkkopalvelua.",
                        "Tuplapainallus avaa muokkauksen. Takaisin tallentaa. Punainen Peruuta hylkää muutokset. Käännä-painike on esikatselukuvan alla.",
                        "Järjestä-tilassa raahaa kahvasta heti tai pidä kohdetta hetki paikallaan. Nopea pyyhkäisy vierittää. Voit myös valita kohteen ja painaa alareunan siirtonuolia. Kansiot ja kortit pysyvät omissa ryhmissään.",
                        "Tavallisessa muokkaustilassa pitkä painallus valitsee. Raahaa sen jälkeen roskakoriin tai poista valitut painikkeella. Kumoa palauttaa poiston.",
                        "Kumoa ennen muokkaustilasta poistumista. Poistu muokkaustilasta siivoaa poistot pysyvästi. Asetuksissa käyminen ei päätä istuntoa.",
                        "Kirjastosi säilyttää tuodut kuvat uudelleenkäyttöön. Kirjastosta poistaminen on pysyvää eikä sitä voi kumota. Käytössä olevaa kuvaa ei voi poistaa.",
                    ))
                    GuideSection("Sanojen tuki ja ohjaustavat", {
                        GuideDiagram("Tavutuskortti o - me - na, täyttyvä pitopalkki ja kohteen ympärillä oleva skannauskehys.") {
                            Surface(color = Color.White, border = BorderStroke(3.dp, guideBlue),
                                shape = MaterialTheme.shapes.medium) {
                                Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.LocalFlorist, null, Modifier.size(44.dp), tint = guideBlue)
                                    Text("o - me - na", color = guideBlue, style = MaterialTheme.typography.titleLarge)
                                    LinearProgressIndicator(progress = { .65f }, Modifier.fillMaxWidth().padding(top = 12.dp),
                                        color = guideBlue, trackColor = guideOrange)
                                    Text("Pidä → valitse", color = guideBlue)
                                }
                            }
                            Text("Kehys näyttää skannattavan kohteen.", color = guideBlue)
                        }
                    }, listOf(
                        "Sanojen tuki -asetuksesta valitaan tavutus tai taivutusmuodot. Tavutus puhuu ensin sanan ja sitten tavut.",
                        "Taivutusmuodot-tilassa valitse perusmuoto tai taivutusmuoto ennen viestiin lisäämistä.",
                        "Uusi sana saa taivutusehdotukset automaattisesti. Oma muokkaus tai tyhjennys pysäyttää automatiikan. Ehdota-painike on heti oman kentän alla. Tarkista ehdotukset, etenkin nimet ja yhdyssanat.",
                        "Tavuta vain kolme ensimmäistä kertaa on aluksi pois. Kun se on päällä, neljäs valinta on tavallinen. Kerrat säilyvät käynnistysten välillä. Nollaa tavutuksen harjoittelukerrat aloittaa alusta. Lauseen toisto ei kuluta kertoja.",
                        "Painalluksen vähimmäiskesto auttaa tahattomiin kosketuksiin. Pidä painettuna, kunnes palkki täyttyy. Peräkkäisten painallusten estoaika ehkäisee toistuvia valintoja. Nämä viiveet eivät koske muokkausta.",
                        "Skannaus korostaa yhden kohteen kerrallaan. Automaattinen valinta: kosketus, Enter tai äänenvoimakkuus ylös.",
                        "Manuaalinen skannaus: Seuraava on välilyönti tai äänenvoimakkuus alas. Valitse on Enter tai äänenvoimakkuus ylös. Näkyvät ohjauspainikkeet saa asetuksista.",
                    ))
                    GuideSection("Pidä Symbo näytöllä", {
                        GuideDiagram("1. Avaa Androidin asetukset. 2. Ota näytön kiinnitys käyttöön. 3. Kiinnitä Symbo ja suojaa poistuminen lukituksella.") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniTile("1. Asetukset", Icons.Default.Settings)
                                DiagramArrow()
                                MiniTile("2. Kiinnitys", Icons.Default.PushPin)
                                DiagramArrow()
                                MiniTile("3. Symbo", Icons.Default.Lock)
                            }
                        }
                    }, listOf(
                        "Näytön kiinnitys on Androidin toiminto, ei Symbon muokkauslukko. Valikot ja poistumiseleet vaihtelevat laitteittain.",
                        "Avaa laitteen turvallisuusasetukset. Etsi Näytön kiinnitys tai Sovelluksen kiinnitys ja ota se käyttöön.",
                        "Ota myös PIN-koodin tai näytön lukituksen kysyminen käyttöön kiinnityksestä poistuttaessa.",
                        "Palaa Symboon. Avaa viimeksi käytetyt sovellukset, paina Symbon kuvaketta ja valitse Kiinnitä.",
                        "Harjoittele irrottaminen aikuisen kanssa laitteen ohjeilla. Yleensä pyyhkäistään ylös ja pidetään tai pidetään kahta navigointipainiketta.",
                    )) {
                        Button({
                            settingsError = null
                            openDeviceSettings(context, Settings.ACTION_SECURITY_SETTINGS,
                                "Laitteen asetuksia ei voitu avata. Avaa ne laitteen omasta Asetukset-sovelluksesta.",
                                { settingsError = it })
                        }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Avaa laitteen turvallisuusasetukset") }
                        settingsError?.let { Text(it, color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                    }
                    GuideSection("Varmuuskopioi turvallisesti", {
                        GuideDiagram("Symbo viedään ZIP-tiedostoon. Tallenna ZIP laitteen muistiin tai tiedostovalitsimen Google Driveen.") {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                                MiniTile("Symbo", Icons.Default.Forum)
                                DiagramArrow()
                                MiniTile("ZIP", Icons.Default.FolderZip)
                                DiagramArrow()
                                Column {
                                    MiniTile("Google Drive", Icons.Default.Cloud)
                                    MiniTile("Laite", Icons.Default.PhoneAndroid)
                                }
                            }
                        }
                    }, listOf(
                        "Tallenna asetuksista ZIP-varmuuskopio laitteen muistiin tai Google Driveen, jos Drive näkyy tiedostovalitsimessa.",
                        "Palautus korvaa nykyisen sanaston ja asetukset sekä nollaa tavutuksen harjoittelukerrat. Tee ensin kopio nykyisistä tiedoista.",
                        "Kopio sisältää sanaston käyttämät kuvat ja äänet, mutta ei kirjaston irrallisia kuvia.",
                        "ZIP-tiedostoa ei salata. Se sisältää henkilökohtaisen median ja PIN-koodin. Säilytä kopio turvallisesti äläkä jaa sitä ulkopuolisille.",
                    ))
                }
                HorizontalDivider()
                Button(onDismiss, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Sulje ohje") }
            }
        }
    }
}

@Composable
private fun GuideSection(title: String, illustration: @Composable () -> Unit, points: List<String>,
    extra: @Composable ColumnScope.() -> Unit = {}) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            illustration()
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            points.forEach { point ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = MaterialTheme.colorScheme.onSurface)
                    Text(point, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                }
            }
            extra()
        }
    }
}

@Composable
private fun GuideDiagram(description: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = Color(0xFFFFF3DF), shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description }) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun MiniTile(label: String, icon: ImageVector, modifier: Modifier = Modifier, scene: Boolean = false) {
    Surface(modifier.widthIn(min = 64.dp), color = if (scene) guideBlue else Color.White,
        contentColor = if (scene) Color.White else guideBlue, shape = MaterialTheme.shapes.small,
        border = BorderStroke(2.dp, guideBlue)) {
        Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, Modifier.size(32.dp), tint = if (scene) guideOrange else guideBlue)
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun DiagramArrow() {
    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(24.dp), tint = guideBlue)
}
