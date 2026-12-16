package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EditProtectionType
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.KeepScreenOnMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.EditorInput
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.rememberEditorInput
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.SectionCard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.SectionTabs

private val settingsTabs = listOf(
    "Ulkoasu", "Ääni ja kieli", "Kosketus ja skannaus", "Lukitus ja näyttö", "Varmuuskopio ja ohje",
)

/** Asetukset tallentuvat näkymämallin kautta. PIN-koodi ja ajat vaativat erillisen vahvistuksen. */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hapticWarning by remember { mutableStateOf<String?>(null) }
    DisposableEffect(context, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hapticWarning = readHapticWarning(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        hapticWarning = readHapticWarning(context)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val input = rememberEditorInput()
    var section by rememberSaveable { mutableStateOf(0) }
    // Säilytä myös keskeneräiset kellonajat ja kunkin välilehden oma vierityskohta.
    val sections = rememberSaveableStateHolder()
    val leaveSettings = {
        input.dismiss()
        viewModel.leaveSettings(onBack)
    }
    var pendingRestore by rememberSaveable { mutableStateOf<String?>(null) }
    var showQuickGuide by rememberSaveable { mutableStateOf(false) }
    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) viewModel.exportBackup {
            context.contentResolver.openOutputStream(uri, "wt")
                ?: throw IOException("Tiedostoa ei voitu avata.")
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingRestore = uri?.toString()
    }
    BackHandler {
        if (state.canGoBack) leaveSettings()
    }
    if (showQuickGuide) QuickGuideDialog(onDismiss = { showQuickGuide = false })
    if (pendingRestore != null) {
        AlertDialog(
            onDismissRequest = { if (!state.isBusy) pendingRestore = null },
            title = { Text("Palautetaanko varmuuskopio?") },
            text = {
                Text("Palautus korvaa nykyiset kansiot, kuvakortit, mediat ja asetukset. " +
                    "Tallenna ensin varmuuskopio, jos haluat säilyttää nykyiset tiedot.")
            },
            confirmButton = {
                SettingsButton("Palauta varmuuskopio", state.canEdit) {
                    val uri = android.net.Uri.parse(pendingRestore)
                    pendingRestore = null
                    viewModel.restoreBackup {
                        context.contentResolver.openInputStream(uri)
                            ?: throw IOException("Tiedostoa ei voitu avata.")
                    }
                }
            },
            dismissButton = {
                SettingsButton("Peruuta", !state.isBusy) { pendingRestore = null }
            },
        )
    }
    Scaffold(
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                SettingsButton("Takaisin", state.canGoBack, leaveSettings)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).then(input.outsideTouchModifier())) {
            SectionTabs(settingsTabs, section) {
                input.dismiss()
                section = it
            }
            sections.SaveableStateProvider(section) {
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Asetukset", style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() })
                    Text("Muutokset tallentuvat automaattisesti. PIN-koodi ja ajat tallennetaan omilla painikkeilla.")
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.semantics { contentDescription = "Asetuksia ladataan" })
                    }
                    if (state.pendingWrites > 0) StatusText("Asetuksia tallennetaan…")
                    state.operation?.let {
                        val message = when (it) {
                            SettingsOperation.PREVIEW -> "Puheen kokeilua käynnistetään…"
                            SettingsOperation.EXPORT -> "Varmuuskopiota tallennetaan. Odota…"
                            SettingsOperation.RESTORE -> "Varmuuskopiota palautetaan. Odota…"
                            SettingsOperation.STOP_AUDIO -> "Puhetta pysäytetään…"
                            SettingsOperation.RESET_PRACTICE -> "Harjoittelukertoja nollataan…"
                        }
                        CircularProgressIndicator(Modifier.semantics { contentDescription = message })
                        StatusText(message)
                        Text("Älä sulje sovellusta kesken toiminnon.")
                    }
                    state.error?.let { StatusText(it, error = true) }
                    state.message?.let { StatusText(it) }

                    when (section) {
                        0 -> {
                            SectionCard {
                                SectionHeading("Näkymä ja asettelu")
                                SettingSlider("Sarakkeita pystyasennossa", settings.portraitColumns.toFloat(), 1f..5f, 3,
                                    state.canEdit, { "${it.roundToInt()}" }) { value ->
                                    viewModel.changeSettings { it.copy(portraitColumns = value.roundToInt()) }
                                }
                                SettingSlider("Sarakkeita rivillä (vaakataso)", settings.landscapeGridColumns.toFloat(), 3f..7f, 3,
                                    state.canEdit, { "${it.roundToInt()}" }) { value ->
                                    viewModel.changeSettings { it.copy(landscapeColumns = value.roundToInt()) }
                                }
                                SettingSwitch("Lyhennä pitkät nimet ruudukossa", settings.shortenLongTileLabels, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(shortenLongTileLabels = value) }
                                }
                                Text("Pitkät tekstit katkaistaan yhdellä rivillä (...), jotta kuvakorttien, kansioiden ja tilannekuvien " +
                                    "kuvat pysyvät suurina. Viestipalkissa ja suurennetussa näkymässä teksti näkyy aina kokonaan.")
                                HorizontalDivider()
                                SettingSwitch("Näytä kuvakorttien selausnuolet", settings.showGridScrollArrows, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(showGridScrollArrows = value) }
                                }
                                Text("Selaa kuvakortteja pyyhkäisemällä ylös tai alas tai käytä nuolipainikkeita.")
                            }
                            SectionCard {
                                SectionHeading("Viestipalkki ja navigointi")
                                SettingSwitch("Näytä viestipalkki", settings.showMessageBar, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(showMessageBar = value) }
                                }
                                HorizontalDivider()
                                SettingSwitch("Näytä viestipalkin nuolipainikkeet", settings.showMessageBarArrows, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(showMessageBarArrows = value) }
                                }
                                HorizontalDivider()
                                SettingChoices("Navigointi- ja ydinsanapalkin sijainti", settings.navBarPosition,
                                    listOf(NavBarPosition.BOTTOM to "Alareuna", NavBarPosition.TOP to "Yläreuna",
                                        NavBarPosition.LEFT to "Vasen laita", NavBarPosition.RIGHT to "Oikea laita"), state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(navBarPosition = value) }
                                }
                            }
                        }
                        1 -> {
                            SectionCard {
                                SectionHeading("Ääni ja puhe")
                                SettingSlider("Äänenvoimakkuus", settings.globalAudioVolume, 0f..1f, 9,
                                    state.canEdit, { "${(it * 100).roundToInt()} %" }) { value ->
                                    viewModel.changeSettings { it.copy(globalAudioVolume = value) }
                                }
                                SettingSlider("Puheen nopeus", settings.globalSpeechRate, 0.5f..2f, 14,
                                    state.canEdit, ::multiplierText) { value ->
                                    viewModel.changeSettings { it.copy(globalSpeechRate = value) }
                                }
                                SettingSlider("Puheen korkeus", settings.globalSpeechPitch, 0.5f..2f, 14,
                                    state.canEdit, ::multiplierText) { value ->
                                    viewModel.changeSettings { it.copy(globalSpeechPitch = value) }
                                }
                                SettingSwitch("Puhu korttia painettaessa", settings.speakOnCardTap, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(speakOnCardTap = value) }
                                }
                                val audioStatus = when {
                                    !state.audioState.isTtsReady -> "Suomenkielinen puhepalvelu ei ole vielä valmis."
                                    !state.audioState.finnishVoiceAvailable -> "Suomenkielinen puheääni puuttuu. Asenna ääni laitteen puheasetuksista."
                                    else -> "Suomenkielinen puheääni on käytettävissä."
                                }
                                StatusText(audioStatus)
                                state.audioState.errorMessage?.let { StatusText(it, error = true) }
                                if (state.audioState.isSpeaking) StatusText("Puhetta toistetaan.")
                                SettingsButton("Kokeile puhetta", state.canEdit && state.audioState.isTtsReady &&
                                    state.audioState.finnishVoiceAvailable, viewModel::previewAudio)
                                SettingsButton("Avaa laitteen puheasetukset", state.canEdit) {
                                    input.dismiss()
                                    openSpeechSettings(context, viewModel::reportExternalError)
                                }
                            }
                            SectionCard {
                                SettingChoices("Sanojen tuki", settings.wordSupportMode,
                                    listOf(WordSupportMode.OFF to "Pois", WordSupportMode.SYLLABLES to "Tavutus",
                                        WordSupportMode.INFLECTIONS to "Taivutusmuodot"), state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(wordSupportMode = value) }
                                }
                                HorizontalDivider()
                                SettingSwitch("Tavuta vain kolme ensimmäistä kertaa", settings.syllableLimitFirstThree,
                                    state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(syllableLimitFirstThree = value) }
                                }
                                Text("Tavutus-tilassa jokaisella kortilla, kansiolla ja tilannekuvan alueella on omat kolme " +
                                    "harjoittelukertaa. Sen jälkeen näytetään ja puhutaan tavallinen sana. " +
                                    "Kerrat säilyvät myös sovelluksen sulkemisen jälkeen. Pois päältä tavutetaan aina.")
                                Button(
                                    onClick = viewModel::resetPracticeCounts,
                                    enabled = state.canEdit,
                                    colors = if (state.practiceResetSaved) ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF176B32), contentColor = Color.White,
                                    ) else ButtonDefaults.buttonColors(),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).semantics {
                                        if (state.practiceResetSaved) stateDescription = "Nollattu"
                                    },
                                ) { Text(if (state.practiceResetSaved) "Harjoittelukerrat nollattu" else "Nollaa tavutuksen harjoittelukerrat") }
                                HorizontalDivider()
                                SettingSwitch("Älykäs lausemuotoilu ja välimerkit",
                                    settings.smartSentenceFormatting, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(smartSentenceFormatting = value) }
                                }
                                Text("Lisää viestipalkkiin välimerkkipainikkeet, automaattiset alkukirjaimet ja " +
                                    "yksinkertaisen suomenkielisen lausetaivutuksen.")
                            }
                        }
                        2 -> {
                            SectionCard {
                                SectionHeading("Painallukset ja palaute")
                                Text("Nämä painallusviiveet koskevat vain käyttötilaa. Muokkaustilassa ei ole viiveitä.")
                                SettingSlider("Painalluksen vähimmäiskesto", settings.minPressDurationMs.toFloat(), 0f..1500f, 14,
                                    state.canEdit, { "${it.roundToInt()} ms" }) { value ->
                                    viewModel.changeSettings { it.copy(minPressDurationMs = (value / 100).roundToLong() * 100) }
                                }
                                SettingSlider("Peräkkäisten painallusten estoaika", settings.doubleTapBlockMs.toFloat(),
                                    0f..4000f, 15, state.canEdit, { "${it.roundToInt()} ms" }) { value ->
                                    viewModel.changeSettings { it.copy(doubleTapBlockMs = (value / 250).roundToLong() * 250) }
                                }
                                Text("Estoaika muuttuu 250 millisekunnin välein. Nykyinen arvo säilyy, kunnes muutat sitä.")
                                HorizontalDivider()
                                SettingChoices("Kortin suurennus", settings.enlargeSpeed,
                                    listOf(EnlargeSpeed.OFF to "Pois", EnlargeSpeed.SLOW to "Hidas",
                                        EnlargeSpeed.MEDIUM to "Keskinopea", EnlargeSpeed.FAST to "Nopea"), state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(enlargeSpeed = value) }
                                }
                                HorizontalDivider()
                                SettingSwitch("Haptinen värinäpalaute", settings.hapticFeedbackEnabled, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(hapticFeedbackEnabled = value) }
                                }
                                if (settings.hapticFeedbackEnabled) {
                                    hapticWarning?.let { StatusText(it, error = true) }
                                }
                                SettingsButton("Avaa laitteen värinäasetukset", state.canEdit) {
                                    input.dismiss()
                                    openDeviceSettings(context, Settings.ACTION_SOUND_SETTINGS,
                                        "Laitteen värinäasetuksia tai asetuksia ei voitu avata.", viewModel::reportExternalError)
                                }
                                Text("Tarkista avautuvasta valikosta Värinä ja kosketuspalaute.",
                                    Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall)
                            }
                            SectionCard {
                                SectionHeading("Skannaus ja kytkinohjaus")
                                SettingSwitch("Skannaustoiminto käytössä", settings.scanModeEnabled, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(scanModeEnabled = value) }
                                }
                                Text("Skannaus korostaa yhden kohteen kerrallaan. Valitse korostettu kohde kytkimellä.")
                                SettingChoices("Skannaustapa", settings.scanMethod,
                                    listOf(ScanMethod.AUTOMATIC to "Automaattinen (1 kytkin tai näyttökosketus)",
                                        ScanMethod.MANUAL to "Manuaalinen (2 kytkintä)"), state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(scanMethod = value) }
                                }
                                if (settings.scanMethod == ScanMethod.AUTOMATIC) {
                                    SettingSlider("Skannausviive", settings.scanIntervalMs / 1000f, 1f..5f, 7,
                                        state.canEdit, { String.format(Locale.forLanguageTag("fi-FI"), "%.1f s", it) }) { value ->
                                        viewModel.changeSettings { it.copy(scanIntervalMs = (value * 2).roundToLong() * 500L) }
                                    }
                                }
                                HorizontalDivider()
                                SettingSwitch("Sisällytä navigaatio- ja ydinsanapalkki skannaukseen",
                                    settings.scanIncludeNavigation, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(scanIncludeNavigation = value) }
                                }
                                HorizontalDivider()
                                SettingSwitch("Näytä Seuraava- ja Valitse-painikkeet", settings.scanShowManualControls,
                                    state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(scanShowManualControls = value) }
                                }
                                Text("Bluetooth-kytkin voi toimia näppäimistönä. Valitse: Enter, keskimmäinen nuolipainike " +
                                    "tai äänenvoimakkuus ylös. Automaattisessa skannauksessa myös välilyönti tai näytön kosketus valitsee. " +
                                    "Manuaalisessa skannauksessa Seuraava: välilyönti, sarkain, nuoli oikealle tai alas tai äänenvoimakkuus alas. " +
                                    "Lukosta pääset aikuisen muokkaustilaan.")
                            }
                        }
                        3 -> {
                            SectionCard {
                                SectionHeading("Muokkaustilan suojaus")
                                SettingChoices("Muokkauksen avaaminen", state.selectedProtection,
                                    listOf(EditProtectionType.MATH to "Kertolasku", EditProtectionType.PIN to "PIN-koodi",
                                        EditProtectionType.SWIPE to "Kolmen sormen pyyhkäisy", EditProtectionType.NONE to "Ei suojausta"),
                                    state.canEdit, viewModel::selectProtection)
                                if (state.selectedProtection == EditProtectionType.PIN) {
                                    Text("Kirjoita uusi nelinumeroinen PIN-koodi ja tallenna se. Nykyistä koodia ei näytetä. " +
                                        "PIN-suojaus otetaan käyttöön vasta tallennuksen jälkeen.")
                                    NumberField("Uusi PIN-koodi", state.pinInput, viewModel::editPin, input, state.canEdit,
                                        password = true, isError = state.pinError != null)
                                    state.pinError?.let { StatusText(it, error = true) }
                                    SettingsButton("Tallenna PIN-koodi", state.canEdit && state.pendingWrites == 0) {
                                        input.dismiss()
                                        viewModel.savePin()
                                    }
                                }
                                if (state.selectedProtection == EditProtectionType.NONE) {
                                    Text("Ilman suojausta lapsi voi avata muokkaustilan.")
                                }
                            }
                            SectionCard {
                                SectionHeading("Puhelimen navigointipainikkeet")
                                SettingSwitch("Piilota puhelimen alareunan navigaatiopainikkeet",
                                    settings.hideSystemNavigationBar, state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(hideSystemNavigationBar = value) }
                                }
                                Text("Piilottaa Androidin paluu-, koti- ja yleiskatsauspainikkeet vahinkopainallusten estämiseksi. " +
                                    "Painikkeet saa näkyviin pyyhkäisemällä alareunasta ylöspäin.")
                            }
                            SectionCard {
                                SectionHeading("Näytön pitäminen päällä")
                                Text("Lepotilan esto pitää näytön päällä vähintään valitun ajan. Jos puhelimen oma näytön aikakatkaisu on pidempi, puhelimen asetus on voimassa pidempään.")
                                SettingsButton("Avaa puhelimen näyttöasetukset", state.canEdit) {
                                    input.dismiss()
                                    openDeviceSettings(context, Settings.ACTION_DISPLAY_SETTINGS,
                                        "Laitteen näyttöasetuksia tai asetuksia ei voitu avata.", viewModel::reportExternalError)
                                }
                                Text("Valitse avautuvasta valikosta Näytön aikakatkaisu.",
                                    Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall)
                                SettingChoices("Pidä näyttö päällä", settings.keepScreenOnMode,
                                    listOf(KeepScreenOnMode.OFF to "Pois",
                                        KeepScreenOnMode.ALWAYS to "Aina päällä",
                                        KeepScreenOnMode.DURATION to "Aikajakso",
                                        KeepScreenOnMode.UNTIL_TIME to "Kellonaikaan asti"), state.canEdit) { value ->
                                    viewModel.changeSettings { it.copy(keepScreenOnMode = value) }
                                }
                                if (settings.keepScreenOnMode == KeepScreenOnMode.DURATION) {
                                    Text("Näyttö pysyy päällä valitun ajan viimeisestä kosketuksesta.")
                                    var minutes by rememberSaveable(settings.keepScreenOnMinutes) {
                                        mutableStateOf(settings.keepScreenOnMinutes.toString())
                                    }
                                    NumberField("Aika minuutteina (1–1440)", minutes, { minutes = it }, input, state.canEdit,
                                        isError = state.timeError != null, saved = state.savedTimeField == SavedTimeField.DURATION)
                                    if (state.savedTimeField == SavedTimeField.DURATION) StatusText("Tallennettu")
                                    SettingsButton("Tallenna aika", state.canEdit && state.pendingWrites == 0) {
                                        input.dismiss()
                                        viewModel.saveDuration(minutes)
                                    }
                                }
                                if (settings.keepScreenOnMode == KeepScreenOnMode.UNTIL_TIME) {
                                    var hour by rememberSaveable(settings.keepScreenOnUntilHour) {
                                        mutableStateOf(settings.keepScreenOnUntilHour.toString())
                                    }
                                    var minute by rememberSaveable(settings.keepScreenOnUntilMinute) {
                                        mutableStateOf(settings.keepScreenOnUntilMinute.toString())
                                    }
                                    NumberField("Tunnit (0–23)", hour, { hour = it }, input, state.canEdit,
                                        isError = state.timeError != null, saved = state.savedTimeField == SavedTimeField.UNTIL_TIME)
                                    NumberField("Minuutit (0–59)", minute, { minute = it }, input, state.canEdit,
                                        isError = state.timeError != null, saved = state.savedTimeField == SavedTimeField.UNTIL_TIME)
                                    if (state.savedTimeField == SavedTimeField.UNTIL_TIME) StatusText("Tallennettu")
                                    SettingsButton("Tallenna kellonaika", state.canEdit && state.pendingWrites == 0) {
                                        input.dismiss()
                                        viewModel.saveUntilTime(hour, minute)
                                    }
                                }
                                state.timeError?.let { StatusText(it, error = true) }
                            }
                        }
                        4 -> {
                            SectionCard {
                                SectionHeading("Varmuuskopiointi")
                                Text("Varmuuskopio sisältää kansiot, kuvakortit, kuvat, äänitteet ja asetukset. " +
                                    "Valitse tallennuspaikaksi esimerkiksi laitteen muisti tai Google Drive.")
                                Text("Varmuuskopio sisältää kuvat, äänitteet ja asetukset, myös PIN-koodin. " +
                                    "Tiedostoa ei salata. Säilytä se turvallisessa paikassa.")
                                SettingsButton("Tallenna varmuuskopio (ZIP)", state.canEdit) {
                                    input.dismiss()
                                    try {
                                        createBackup.launch("kuvakommunikaatio-${LocalDate.now()}.zip")
                                    } catch (_: ActivityNotFoundException) {
                                        viewModel.reportExternalError("Tiedoston tallennusvalitsinta ei löydy tältä laitteelta.")
                                    } catch (_: SecurityException) {
                                        viewModel.reportExternalError("Tiedoston tallennusvalitsinta ei voi avata.")
                                    }
                                }
                                SettingsButton("Palauta varmuuskopio (ZIP)", state.canEdit) {
                                    input.dismiss()
                                    try {
                                        openBackup.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                                    } catch (_: ActivityNotFoundException) {
                                        viewModel.reportExternalError("Tiedoston valitsinta ei löydy tältä laitteelta.")
                                    } catch (_: SecurityException) {
                                        viewModel.reportExternalError("Tiedoston valitsinta ei voi avata.")
                                    }
                                }
                            }
                            SectionCard {
                                SettingsButton("Pikaohje", !state.isBusy) {
                                    input.dismiss()
                                    showQuickGuide = true
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.fillMaxWidth().semantics { heading() })
}

@Composable
private fun StatusText(text: String, error: Boolean = false) {
    Text(text, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun SettingsButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(text, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { stateDescription = if (checked) "Käytössä" else "Ei käytössä" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
    }
}

@Composable
private fun <T> SettingChoices(
    label: String,
    selected: T,
    options: List<Pair<T, String>>,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        options.forEach { (value, text) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .selectable(selected == value, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(value) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = selected == value, onClick = null, enabled = enabled,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
                Text(text)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    valueText: (Float) -> String,
    onChange: (Float) -> Unit,
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    val interaction = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("$label: ${valueText(draft)}", Modifier.padding(horizontal = 24.dp))
        Slider(
            value = draft.coerceIn(range.start, range.endInclusive),
            onValueChange = { draft = it },
            onValueChangeFinished = { if (draft != value) onChange(draft) },
            enabled = enabled, valueRange = range, steps = steps,
            interactionSource = interaction,
            thumb = {
                // Material3's internal required size can bypass the slider's outer minimum.
                SliderDefaults.Thumb(interactionSource = interaction, enabled = enabled,
                    modifier = Modifier.heightIn(min = 48.dp))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                .systemGestureExclusion().heightIn(min = 48.dp).semantics {
                contentDescription = label
                stateDescription = valueText(draft)
            },
        )
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    input: EditorInput,
    enabled: Boolean,
    password: Boolean = false,
    isError: Boolean = false,
    saved: Boolean = false,
) {
    val defaults = OutlinedTextFieldDefaults.colors()
    val flashContainer by animateColorAsState(
        if (saved) Color(0xFFC8F0D0) else defaults.unfocusedContainerColor, tween(250), label = "savedContainer")
    val flashBorder by animateColorAsState(
        if (saved) Color(0xFF176B32) else MaterialTheme.colorScheme.outline, tween(250), label = "savedBorder")
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, enabled = enabled,
        singleLine = true, isError = isError,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.NumberPassword else KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = input.keyboardActions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = flashContainer,
            unfocusedContainerColor = flashContainer,
            focusedBorderColor = flashBorder,
            unfocusedBorderColor = flashBorder,
        ),
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).then(input.fieldModifier())
            .semantics { if (saved) stateDescription = "Tallennettu" },
    )
}

private fun multiplierText(value: Float): String = String.format(Locale.forLanguageTag("fi-FI"), "%.1f ×", value)

private fun openSpeechSettings(context: Context, onFailure: (String) -> Unit) {
    try {
        context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    } catch (_: ActivityNotFoundException) {
        // Some devices provide speech configuration only through their main settings.
    } catch (_: SecurityException) {
        // A vendor can restrict the direct speech settings activity.
    }
    try {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        onFailure("Puheasetuksia ei voitu avata suoraan. Etsi puheääni laitteen asetuksista.")
    } catch (_: ActivityNotFoundException) {
        onFailure("Laitteen asetuksia ei voitu avata.")
    } catch (_: SecurityException) {
        onFailure("Laitteen asetusten avaamiseen ei ole lupaa.")
    }
}
