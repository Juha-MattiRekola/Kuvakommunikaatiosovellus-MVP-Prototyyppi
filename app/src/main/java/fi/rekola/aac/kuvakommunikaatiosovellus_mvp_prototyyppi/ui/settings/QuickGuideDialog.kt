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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.symbol

private val guideBlue = Color(0xFF0D2B52)
private val guideOrange = Color(0xFFFF9500)
private val guideScanYellow = Color(0xFFFFD600)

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
                    GuideSection("Käyttötila: valitse ja kerro", { UsageIllustration() }, listOf(
                        "Paina kuvakorttia. Sana kuuluu ja kortti suurenee asetusten mukaan.",
                        "Avaa sivu painamalla kansiota. Talon kuva vie aloitussivulle. Kansion kuva avaa kansiovalinnan. Takaisin palaa edelliseen kansioon.",
                        "Paina tilannekuvan merkittyä aluetta. Se puhuu tai avaa kansion. Myös kuvan alla voi olla kortteja.",
                        "Viestipalkki kokoaa sanat. Paina palkkia ja kuuntele lause. Voit poistaa viimeisen sanan, tyhjentää viestin tai kääntää sen 180°. Sulje lopettaa lukunäkymän.",
                        "Kyllä ja Ei ovat ydinsanapalkissa. Puhekuplien kuva avaa muut ydinsanat. Ydinsanoja voi olla enintään kuusi.",
                        "Pitkien nimien lyhennys koskee vain ruudukkoa. Viestissä ja suurennuksessa koko nimi säilyy.",
                    ))
                    GuideSection("Muokkaustila: rakenna oma sanasto", { EditIllustration() }, listOf(
                        "Lukkopainike kysyy asetetun kertolaskun, PIN-koodin tai vahvistuksen. Oikea kertolaskuvastaus avaa muokkaustilan heti.",
                        "Pyyhkäise kolmella sormella alas ja avaa muokkaus. PIN-suojauksessa tarvitaan aina PIN-koodi.",
                        "Lisää (+) avaa kuvalähteet ja uudet kohteet omissa ryhmissään. Kirjastosi, symbolit, galleria ja kamera toimivat ilman omaa verkkopalvelua.",
                        "Tuplapainallus avaa muokkauksen. Takaisin tallentaa. Punainen Peruuta hylkää muutokset. Käännä-painike on esikatselukuvan alla.",
                        "Järjestä-tilassa raahaa kahvasta heti tai pidä kohdetta hetki paikallaan. Nopea pyyhkäisy vierittää. Voit myös valita kohteen ja painaa alareunan siirtonuolia. Kansiot ja kortit pysyvät omissa ryhmissään.",
                        "Tavallisessa muokkaustilassa pitkä painallus valitsee kohteen yhteistä muokkausta varten.",
                        "Paina yläpalkista Poista. Valitse yksi tai useampi kohde napauttamalla. Valintamerkki näkyy kortin oikeassa ylänurkassa. Paina alareunasta Poista valitut tai Peruuta. Kumoa palauttaa poiston.",
                        "Kumoa ennen muokkaustilasta poistumista. Poistu muokkaustilasta siivoaa poistot pysyvästi. Asetuksissa käyminen ei päätä istuntoa.",
                        "Kirjastosi säilyttää tuodut kuvat uudelleenkäyttöön. Kirjastosta poistaminen on pysyvää eikä sitä voi kumota. Käytössä olevaa kuvaa ei voi poistaa.",
                    ))
                    GuideSection("Kielellinen tuki ja saavutettavuus", { AccessibilityIllustrations() }, listOf(
                        "Sanojen tuki -asetuksesta valitaan tavutus tai taivutusmuodot. Tavutus puhuu ensin sanan ja sitten tavut.",
                        "Taivutusmuodot-tilassa valitse perusmuoto tai taivutusmuoto ennen viestiin lisäämistä.",
                        "Paina Ehdota taivutusmuotoja. Omat muodot säilyvät, ja uudet ehdotukset lisätään niiden perään. Tarkista ehdotukset, etenkin nimet ja yhdyssanat.",
                        "Tavuta vain kolme ensimmäistä kertaa on aluksi pois. Kun se on päällä, neljäs valinta on tavallinen. Kerrat säilyvät käynnistysten välillä. Nollaa tavutuksen harjoittelukerrat aloittaa alusta. Lauseen toisto ei kuluta kertoja.",
                        "Painalluksen vähimmäiskesto auttaa tahattomiin kosketuksiin. Pidä painettuna, kunnes palkki täyttyy. Peräkkäisten painallusten estoaika ehkäisee toistuvia valintoja. Nämä viiveet eivät koske muokkausta.",
                        "Skannaus korostaa yhden kohteen kerrallaan. Automaattinen valinta: kosketus, Enter tai äänenvoimakkuus ylös.",
                        "Manuaalinen skannaus: Seuraava on välilyönti tai äänenvoimakkuus alas. Valitse on Enter tai äänenvoimakkuus ylös. Näkyvät ohjauspainikkeet saa asetuksista.",
                    ))
                    GuideSection("Pidä Symbo näytöllä", {
                        StepFlowIllustration(
                            "Avaa Androidin asetukset. Ota näytön kiinnitys käyttöön. Kiinnitä Symbo ja suojaa poistuminen lukituksella.",
                            "Asetukset" to Icons.Default.Settings,
                            "Kiinnitys" to Icons.Default.PushPin,
                            "Symbo" to Icons.Default.Lock,
                        )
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
                        StepFlowIllustration(
                            "Vie Symbon varmuuskopio ZIP-tiedostoon. Tallenna ZIP laitteen muistiin tai Google Driveen.",
                            "Symbo" to Icons.Default.Forum,
                            "ZIP" to Icons.Default.FolderZip,
                            "Laite tai\nDrive" to Icons.Default.Save,
                        )
                    }, listOf(
                        "Tallenna asetuksista ZIP-varmuuskopio laitteen muistiin tai Google Driveen, jos Drive näkyy tiedostovalitsimessa.",
                        "Palautus korvaa nykyisen sanaston ja asetukset. Tee ensin kopio nykyisistä tiedoista.",
                        "Kopio sisältää sanaston kuvat ja äänet sekä Kirjastosi omat kuvat.",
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
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            illustration()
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
private fun UsageIllustration() {
    GuideDiagram("Symbon ruudukossa on kansio, kuvakortti ja tilannekuva. Viestipalkin voi kääntää 180 astetta.") {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MiniTile("Kansio", Icons.Default.Folder, Modifier.weight(1f).fillMaxHeight(), Color(0xFFFFDEB1))
            MiniTile("Kuvakortti", symbol("nutrition"), Modifier.weight(1f).fillMaxHeight())
            MiniTile("Tilannekuva", Icons.Default.Panorama, Modifier.weight(1f).fillMaxHeight(), guideBlue)
        }
        Surface(color = guideBlue, contentColor = Color.White, shape = MaterialTheme.shapes.small) {
            Row(
                Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Viestipalkki", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MiniTile("Haluan", symbol("favorite"), Modifier.weight(1f, fill = false))
                        MiniTile("Omenan", symbol("nutrition"), Modifier.weight(1f, fill = false))
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.ScreenRotation, null, tint = guideOrange)
                    Text("180°")
                }
            }
        }
    }
}

@Composable
private fun EditIllustration() {
    GuideDiagram("Avaa lukosta tai pyyhkäise alas kolmella sormella. Muokkauksen työkalut ovat Järjestä, Poista, Kumoa ja Lisää.") {
        Row(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniTile("Avaa", Icons.Default.Lock)
            Text("tai", color = guideBlue)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row { repeat(3) { Icon(Icons.Default.South, null, Modifier.size(20.dp), tint = guideBlue) } }
                Text("3 sormea", color = guideBlue, style = MaterialTheme.typography.labelMedium)
            }
        }
        Surface(color = guideBlue, shape = MaterialTheme.shapes.small) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MiniTile("Järjestä", Icons.Default.SwapVert, Modifier.weight(1f).fillMaxHeight())
                MiniTile("Poista", Icons.Default.Delete, Modifier.weight(1f).fillMaxHeight())
                MiniTile("Kumoa", Icons.AutoMirrored.Filled.Undo, Modifier.weight(1f).fillMaxHeight())
                MiniTile("Lisää", Icons.Default.Add, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun AccessibilityIllustrations() {
    CaptionedIllustration("Tavutus pilkkoo sanan ääneen ja ruudulle", "Omenan kuva ja tavut o, me, na.") {
        MiniTile("o - me - na", symbol("nutrition"), Modifier.fillMaxWidth(),
            iconSize = 56.dp, largeLabel = true)
    }
    CaptionedIllustration("Pitopalkki näyttää painalluksen keston", "Omenakorttia painetaan. Kortin alareunan palkki on osittain täyttynyt.") {
        Surface(color = Color.White, contentColor = guideBlue, shape = MaterialTheme.shapes.small,
            border = BorderStroke(2.dp, guideBlue)) {
            Column(
                Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Icon(symbol("nutrition"), null, Modifier.padding(end = 16.dp).size(40.dp))
                    Icon(Icons.Default.TouchApp, null, Modifier.size(24.dp))
                }
                Text("Omena", style = MaterialTheme.typography.labelMedium)
                LinearProgressIndicator(progress = { .65f }, modifier = Modifier.fillMaxWidth(),
                    color = guideBlue, trackColor = Color(0xFFFFDEB1))
            }
        }
    }
    CaptionedIllustration("Kehys näyttää skannattavan kohteen", "Neljä korttia. Vain Omena-kortin ympärillä on keltainen skannauskehys.") {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniTile("Omena", symbol("nutrition"), Modifier.weight(1f).heightIn(min = 60.dp).fillMaxHeight(), scanned = true)
            MiniTile("Vesi", Icons.Default.WaterDrop, Modifier.weight(1f).heightIn(min = 60.dp).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniTile("Kissa", Icons.Default.Pets, Modifier.weight(1f).heightIn(min = 60.dp).fillMaxHeight())
            MiniTile("Koti", Icons.Default.Home, Modifier.weight(1f).heightIn(min = 60.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun CaptionedIllustration(caption: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GuideDiagram(description, content)
        Text(caption, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun MiniTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    background: Color = Color.White,
    iconSize: Dp = 28.dp,
    largeLabel: Boolean = false,
    scanned: Boolean = false,
) {
    val shape = MaterialTheme.shapes.small
    Surface(modifier, color = background, contentColor = if (background == guideBlue) Color.White else guideBlue,
        shape = shape, border = BorderStroke(if (scanned) 6.dp else 1.dp, guideBlue)) {
        Column(
            Modifier.padding(1.dp).then(if (scanned) Modifier.border(4.dp, guideScanYellow, shape) else Modifier)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon, null, Modifier.size(iconSize), tint = if (background == guideBlue) guideOrange else LocalContentColor.current)
            Text(label, style = if (largeLabel) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StepFlowIllustration(description: String, vararg steps: Pair<String, ImageVector>) {
    GuideDiagram(description) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            steps.forEachIndexed { index, (label, icon) ->
                if (index > 0) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(22.dp), tint = guideBlue)
                }
                MiniTile(label, icon, Modifier.weight(1f).heightIn(min = 72.dp).fillMaxHeight())
            }
        }
    }
}
