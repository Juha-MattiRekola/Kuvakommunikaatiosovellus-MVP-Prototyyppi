package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacActivation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.FolderTile
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.SectionCard
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.SectionTabs
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdObjectDetector
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdSuggestion
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

/**
 * Molemmat välilehdet käyttävät samaa muokkauserää. Vain hyväksytyt alueet siirtyvät
 * luonnokseen; kuvan vaihto tai kääntö mitätöi edellisen kuvan tunnistustulokset.
 */
@Composable
fun VsdEditorScreen(
    state: EditUiState, vm: EditViewModel, storage: MediaStorageManager,
    audio: AudioFeedback, recorder: VoiceRecorderService, detector: VsdObjectDetector,
) {
    val draft = state.draft ?: return
    val folder = draft.folder ?: return
    val input = rememberEditorInput()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val recording by recorder.state.collectAsStateWithLifecycle()
    val playback by audio.state.collectAsStateWithLifecycle()
    var camera by remember { mutableStateOf(false) }
    var symbols by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf<String?>(null) }
    var points by remember { mutableStateOf(emptyList<VsdPoint>()) }
    var zoom by remember(folder.id, folder.vsdBgPath) { mutableStateOf(VsdZoomTransform()) }
    val panStep = with(LocalDensity.current) { 48.dp.toPx() }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var adjustingId by remember { mutableStateOf<Long?>(null) }
    var recordingId by remember { mutableStateOf<Long?>(null) }
    var requestedRecording by remember { mutableStateOf(false) }
    var chooseTarget by remember { mutableStateOf(false) }
    val selected = draft.hotspots.firstOrNull { it.id == selectedId && !it.isDeleted }
    val adjusting = draft.hotspots.firstOrNull { it.id == adjustingId && !it.isDeleted }
    val active = draft.hotspots.filterNot { it.isDeleted }.sortedWith(compareBy({ it.scanIndex }, { it.id }))
    val blocked = state.busy || recording.isRecording
    var tab by rememberSaveable(folder.id) { mutableIntStateOf(0) }
    val sceneScroll = rememberScrollState()
    val settingsScroll = rememberScrollState()
    val path = folder.vsdBgPath
    var detecting by remember(path) { mutableStateOf(false) }
    var suggestions by remember(path) { mutableStateOf(emptyList<VsdSuggestion>()) }
    var notice by remember(path) { mutableStateOf<String?>(null) }
    val canSuggest = tool == null && adjusting == null && !blocked
    fun accept(candidate: VsdSuggestion) {
        if (!canSuggest || candidate !in suggestions || adjustingId != null) return
        adjustingId = vm.addHotspot(candidate.coords, candidate.label)
        suggestions = suggestions - candidate
    }
    LaunchedEffect(path, detecting) {
        if (!detecting || path == null) return@LaunchedEffect
        try {
            suggestions = detector.detect(path)
            if (suggestions.isEmpty()) notice = "Kuvasta ei löytynyt selkeitä kohteita. Voit piirtää alueen itse."
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            notice = "Kohteiden tunnistus epäonnistui. Yritä uudelleen tai piirrä alue itse."
        } finally {
            detecting = false
        }
    }

    suspend fun finishRecording() {
        if (recorder.state.value.isRecording) {
            val id = checkNotNull(recordingId) { "Valitse nauhoituksen aktiivisuuskenttä." }
            val result = recorder.stop()
            vm.recordHotspot(id, result.relativePath)
        }
        requestedRecording = false
        recordingId = null
        audio.stop()
    }
    fun save(hybrid: Boolean = false) {
        input.dismiss()
        if (points.isNotEmpty()) { vm.showError("Viimeistele vapaa alue tai lopeta piirtäminen."); return }
        if (hybrid) vm.saveAndOpenHybrid { finishRecording() } else vm.saveEditor { finishRecording() }
    }
    fun closePanel() {
        input.dismiss()
        vm.mediaAction("Äänitteen tallentaminen epäonnistui.") {
            finishRecording()
            selectedId = null
        }
    }
    fun startRecording() {
        val id = selectedId ?: return
        input.dismiss()
        requestedRecording = true
        recordingId = id
        vm.mediaAction("Nauhoitusta ei voitu aloittaa.") {
            audio.stop()
            if (requestedRecording && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) recorder.start()
            else vm.showError("Nauhoitus keskeytyi. Nauhoita uudelleen.")
        }
    }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else vm.showError("Mikrofonin käyttöä ei sallittu. Voit käyttää puhesynteesiä.")
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.mediaAction("Taustakuvan tuominen epäonnistui.") {
            withContext(NonCancellable) {
                vm.setVsdBackground(storage.copyImage(uri, context.contentResolver))
            }
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                requestedRecording = false
                vm.interruptMedia("Keskeytyneen nauhoituksen poistaminen epäonnistui.") {
                    if (recorder.state.value.isRecording) {
                        recorder.cancel()
                        vm.showError("Nauhoitus keskeytyi. Nauhoita uudelleen.")
                    }
                }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            requestedRecording = false
            vm.interruptMedia("Nauhoituksen lopettaminen epäonnistui.") {
                if (recorder.state.value.isRecording) recorder.cancel()
                audio.stop()
            }
        }
    }
    BackHandler {
        when {
            camera -> camera = false
            symbols -> symbols = false
            library -> library = false
            chooseTarget -> chooseTarget = false
            selected != null -> closePanel()
            adjusting != null -> { selectedId = adjusting.id; adjustingId = null }
            else -> save()
        }
    }
    if (camera) {
        CameraCaptureScreen(storage, { vm.setVsdBackground(it); camera = false }, { camera = false },
            mode = CameraCaptureMode.VSD_SCENE)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().imePadding().then(input.outsideTouchModifier())) {
        val sceneHeight = (maxHeight * .5f).coerceIn(200.dp, 440.dp)
        Column(Modifier.fillMaxSize()) {
            SectionTabs(listOf("Kuva ja alueet", "Sivun asetukset"), tab) {
                input.dismiss()
                tab = it
            }
            Column(Modifier.fillMaxWidth().weight(1f)
                .verticalScroll(if (tab == 0) sceneScroll else settingsScroll).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                if (tab == 1) {
                SectionCard {
                Text("Tilannekuvasivu (VSD)", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(folder.title, { value -> vm.updateDraft { it.withLabel(value) } },
                    Modifier.fillMaxWidth().then(input.fieldModifier()), enabled = !blocked, singleLine = true,
                    label = { Text("Sivun otsikko") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = input.keyboardActions)
                HorizontalDivider()
                Text("Taustakuva", style = MaterialTheme.typography.titleMedium)
                EditButton("Taustakuva galleriasta", Icons.Default.PhotoLibrary, !blocked, Modifier.fillMaxWidth()) {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                EditButton("Ota taustakuva kameralla", Icons.Default.CameraAlt, !blocked, Modifier.fillMaxWidth()) { camera = true }
                EditButton("Taustakuva Kirjastostasi", Icons.Default.Collections, !blocked, Modifier.fillMaxWidth()) { library = true }
                EditButton("Taustakuva symbolikirjastosta", Icons.Default.Category, !blocked, Modifier.fillMaxWidth()) {
                    cover = false; symbols = true
                }
                }
                SectionCard {
                EditButton("Valitse kansikuvake kansiolistaan", Icons.Default.Folder, !blocked, Modifier.fillMaxWidth()) {
                    cover = true; symbols = true
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    FolderTile(FolderWithImages(folder, draft.images), AacActivation({ false }, {}, {}, {}),
                        0, Modifier.width(176.dp).height(160.dp))
                }
                HorizontalDivider()
                ColorPalette("Taustaväri kansiolistassa", folder.bgColor, !blocked, choose = vm::setBackground)
                HorizontalDivider()
                ColorPalette("Reunaväri kansiolistassa", folder.textColor, !blocked, border = true, choose = vm::setBorder)
                HorizontalDivider()
                EditButton("Lisää sivulle kuvakortteja tai alikansioita", Icons.Default.ViewModule, !blocked,
                    Modifier.fillMaxWidth()) { save(hybrid = true) }
                }
                } else {
                SectionCard {
                if (folder.vsdBgPath != null) {
                    VsdScene(folder.vsdBgPath, active, Modifier.fillMaxWidth().height(sceneHeight),
                        editing = true, highlightedId = selectedId, drawTool = tool.takeUnless { blocked },
                        zoom = zoom, onZoom = { zoom = it }, editorEnabled = !blocked,
                        suggestions = if (canSuggest) suggestions else emptyList(), onSuggestion = ::accept,
                        freePoints = points, onFreePoint = {
                            if (points.size < 4096) points = points + it else vm.showError("Alueessa on jo enimmäismäärä pisteitä.")
                        }, onDraw = { coords -> adjustingId = vm.addHotspot(coords); tool = null },
                        adjustId = adjusting?.id?.takeUnless { blocked }, onAdjust = { id, coords ->
                            vm.updateHotspot(id) { it.copy(coordsJson = VsdGeometry.encode(coords), shapeType = coords.shapeType) }
                        },
                        activation = { row -> AacActivation({ !blocked }, {}, {
                            selectedId = row.id; input.dismiss()
                        }, { if (!blocked) { selectedId = row.id; input.dismiss() } }) })
                    AnimatedVisibility(tool == "FREEFORM") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ points = emptyList() }, Modifier.weight(1f).heightIn(min = 52.dp),
                                enabled = !blocked) { Text("Aloita uudelleen") }
                            Button({
                                input.dismiss()
                                vm.mediaAction("Vapaata aluetta ei voitu luoda.") {
                                    adjustingId = vm.addHotspot(VsdHotspotCoords.Freeform(points))
                                    points = emptyList(); tool = null
                                }
                            }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = points.size >= 3 && !blocked) {
                                Text("Valmis – sulje alue")
                            }
                        }
                    }
                    if (canSuggest) {
                        HorizontalDivider()
                        if (folder.vsdBgPath.startsWith("icon:")) {
                            Text("Kohteita voi tunnistaa valokuvasta. Voit piirtää alueita myös symboliin.")
                        } else if (detecting) {
                            Text("Etsitään kohteita…", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else if (suggestions.isEmpty()) {
                            EditButton("Tunnista kohteet", Icons.Default.AutoAwesome, true, Modifier.fillMaxWidth()) {
                                notice = null
                                detecting = true
                            }
                            notice?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                        } else {
                            Text("Napauta kehystä tai valitse kohde luettelosta.")
                            suggestions.forEach { candidate ->
                                EditButton("Lisää ${candidate.number}: ${candidate.label}", Icons.Default.Add,
                                    true, Modifier.fillMaxWidth()) { accept(candidate) }
                            }
                            EditButton("Piilota ehdotukset", Icons.Default.VisibilityOff, true,
                                Modifier.fillMaxWidth()) { suggestions = emptyList() }
                        }
                        HorizontalDivider()
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ zoom = zoom.copy(scale = (zoom.scale - .25f).coerceAtLeast(1f)) },
                            Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = "Zoomaa ulos" },
                            enabled = !blocked && zoom.scale > 1f) { Text("−") }
                        OutlinedButton({ zoom = VsdZoomTransform() },
                            Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = "Nollaa zoomaus ja siirto" },
                            enabled = !blocked) { Text("${(zoom.scale * 100).toInt()} %") }
                        OutlinedButton({ zoom = zoom.copy(scale = (zoom.scale + .25f).coerceAtMost(4f)) },
                            Modifier.weight(1f).heightIn(min = 52.dp).semantics { contentDescription = "Zoomaa sisään" },
                            enabled = !blocked && zoom.scale < 4f) { Text("+") }
                    }
                    AnimatedVisibility(zoom.scale > 1f) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple("Siirrä kuvaa vasemmalle", Icons.Default.ChevronLeft, -panStep to 0f),
                                Triple("Siirrä kuvaa oikealle", Icons.Default.ChevronRight, panStep to 0f),
                                Triple("Siirrä kuvaa ylös", Icons.Default.KeyboardArrowUp, 0f to -panStep),
                                Triple("Siirrä kuvaa alas", Icons.Default.KeyboardArrowDown, 0f to panStep),
                            ).forEach { (label, icon, delta) ->
                                FilledTonalIconButton({
                                    zoom = zoom.copy(panX = zoom.panX + delta.first, panY = zoom.panY + delta.second)
                                }, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !blocked) { Icon(icon, label) }
                            }
                        }
                    }
                    Text("Zoomaa ja siirrä kuvaa kahdella sormella tai painikkeilla. Piirrä ja säädä aluetta yhdellä sormella.")
                    val background = folder.vsdBgPath
                    RotateImageButton(background, !blocked, vm, storage) {
                        vm.rotateVsdBackground(it)
                        points = points.map { point -> VsdPoint(1f - point.y, point.x) }
                    }
                    if (adjusting != null) {
                        Text("Hienosäädä aluetta #${active.indexOfFirst { it.id == adjusting.id } + 1}: ${adjusting.label}. " +
                            "Raahaa kahvoista kokoa tai muotoa, tai raahaa aluetta sen sisältä. " +
                            "Voit käyttää myös alla olevia painikkeita.", style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        HotspotPositionControls(adjusting, !blocked) { coords ->
                            vm.updateHotspot(adjusting.id) { it.copy(coordsJson = VsdGeometry.encode(coords)) }
                        }
                        Button({ selectedId = adjusting.id; adjustingId = null }, Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            enabled = !blocked) {
                            Icon(Icons.Default.Check, null); Text("Valmis – vahvista alue")
                        }
                    }
                    HorizontalDivider()
                    Text("Piirrä alue tai lisää valmis muoto ilman raahaamista.")
                    listOf("RECTANGLE" to "Suorakulmio", "CIRCLE" to "Ympyrä", "FREEFORM" to "Vapaa alue").forEach { (shape, label) ->
                        EditButton(if (tool == shape) "Valittu: $label" else label,
                            Icons.Default.Gesture, !blocked && adjusting == null, Modifier.fillMaxWidth().semantics { this.selected = tool == shape }) {
                            points = emptyList(); tool = shape
                        }
                    }
                    if (tool == "FREEFORM") {
                        Text("Napauta vähintään kolme kulmapistettä. Sulje alue Valmis-painikkeella.")
                    } else if (tool != null) Text(if (tool == "CIRCLE") "Raahaa ympyrän keskeltä reunaan." else "Raahaa suorakulmion kulmasta vastakkaiseen kulmaan.")
                    if (tool != null) {
                        EditButton("Lisää valittu muoto kuvan keskelle", Icons.Default.Add, !blocked, Modifier.fillMaxWidth()) {
                            val coords = when (tool) {
                                "CIRCLE" -> VsdHotspotCoords.Circle(.5f, .5f, .18f)
                                "FREEFORM" -> VsdHotspotCoords.Freeform(listOf(VsdPoint(.3f, .3f), VsdPoint(.7f, .3f), VsdPoint(.5f, .7f)))
                                else -> VsdHotspotCoords.Rectangle(.3f, .3f, .4f, .4f)
                            }
                            adjustingId = vm.addHotspot(coords); points = emptyList(); tool = null
                        }
                        EditButton("Lopeta piirtäminen", Icons.Default.Close, !blocked, Modifier.fillMaxWidth()) {
                            tool = null; points = emptyList()
                        }
                    }
                } else {
                    Text("Valitse ensin tilannekuvan tausta sivun asetuksista.")
                    EditButton("Valitse taustakuva", Icons.Default.PhotoLibrary, !blocked,
                        Modifier.fillMaxWidth()) { tab = 1 }
                }
                }
                SectionCard {
                Text("Aktiivisuuskentät", style = MaterialTheme.typography.titleMedium)
                EditButton("Kumoa alueen poisto (${draft.hotspotUndo.size})", Icons.AutoMirrored.Filled.Undo,
                    draft.hotspotUndo.isNotEmpty() && !blocked, Modifier.fillMaxWidth(), vm::undoHotspotDeletion)
                active.forEachIndexed { index, row ->
                    EditButton("#${index + 1} ${row.label}", Icons.Default.Edit, !blocked, Modifier.fillMaxWidth()) {
                        selectedId = row.id; adjustingId = null; tool = null; points = emptyList()
                    }
                }
                }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button({
                    input.dismiss()
                    vm.cancelEditor { requestedRecording = false; recorder.cancel(); audio.stop() }
                }, Modifier.weight(1f).heightIn(min = 56.dp), enabled = !state.busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Icon(Icons.Default.Close, null); Text("Peruuta")
                }
                Button({ save() }, Modifier.weight(1f).heightIn(min = 56.dp), enabled = !state.busy) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("Takaisin")
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    if (library) UserImageLibraryDialog(state, vm, { library = false }, singleSelection = true) { paths ->
        vm.setVsdBackground(paths.single(), newlyCreated = false)
        library = false
    }
    if (symbols) InternalSymbolPicker({ symbols = false }) {
        if (cover) {
            vm.updateDraft { draft -> draft.copy(images = emptyList()) }
            vm.addImages(listOf("icon:${it.id}"))
        } else vm.setVsdBackground("icon:${it.id}")
        symbols = false
    }
    if (selected != null) Dialog(onDismissRequest = { closePanel() }) {
        val panelInput = rememberEditorInput()
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().heightIn(max = 720.dp).imePadding()
                .then(panelInput.outsideTouchModifier()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Muokkaa aktiivisuuskenttää", style = MaterialTheme.typography.titleLarge)
                state.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedTextField(selected.label, { value -> vm.updateHotspot(selected.id) { it.copy(label = value) } },
                    Modifier.fillMaxWidth().then(panelInput.fieldModifier()), enabled = !blocked, singleLine = true,
                    label = { Text("Tekstivastine") }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = panelInput.keyboardActions)
                key(selected.id) {
                    key(selected.id) {
                        WordFormFields(selected.wordForms, selected.label, !blocked, panelInput,
                            { vm.setSyllables(it, selected.id) }, { vm.setInflections(it, selected.id) },
                            { vm.suggestSyllables(selected.id) }, { vm.suggestInflections(selected.id) },
                            { vm.clearWordForms(selected.id) })
                    }
                }
                Text(if (selected.audioPath == null) "Äänivastine: suomenkielinen puhesynteesi" else "Äänivastine: oma äänite")
                (recording.errorMessage ?: playback.errorMessage)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                EditButton("Esikuuntele", Icons.Default.PlayArrow, !blocked, Modifier.fillMaxWidth()) {
                    vm.mediaAction("Esikuuntelu epäonnistui.") {
                        audio.speakCard(selected.asFeedbackCard())
                    }
                }
                if (recording.isRecording) {
                    Text("Nauhoitetaan: ${recording.durationMs / 1000} s")
                } else RecordingButton(false, !blocked, Modifier.fillMaxWidth()) {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        startRecording() else microphone.launch(Manifest.permission.RECORD_AUDIO)
                }
                if (selected.audioPath != null) EditButton("Poista äänite", Icons.Default.Delete, !blocked, Modifier.fillMaxWidth()) {
                    vm.mediaAction("Äänitteen poistaminen epäonnistui.") {
                        audio.stop(); vm.updateHotspot(selected.id) { it.copy(audioPath = null) }
                    }
                }
                EditButton("Kohdekansio: ${state.allFolders.firstOrNull { it.folder.id == selected.targetId }?.folder?.title ?: "Ei siirtymää"}",
                    Icons.Default.Folder, !blocked, Modifier.fillMaxWidth()) { chooseTarget = true }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(selected.showOutline, { value -> vm.updateHotspot(selected.id) { it.copy(showOutline = value) } },
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = "Näytä reunaviiva käyttötilassa" }, enabled = !blocked)
                    Text("Näytä reunaviiva käyttötilassa")
                }
                Text("Skannausjärjestys: #${active.indexOfFirst { it.id == selected.id } + 1}")
                EditButton("Siirrä aiemmaksi", Icons.Default.KeyboardArrowUp,
                    !blocked && active.firstOrNull()?.id != selected.id, Modifier.fillMaxWidth()) { vm.moveHotspot(selected.id, -1) }
                EditButton("Siirrä myöhemmäksi", Icons.Default.KeyboardArrowDown,
                    !blocked && active.lastOrNull()?.id != selected.id, Modifier.fillMaxWidth()) { vm.moveHotspot(selected.id, 1) }
                HotspotPositionControls(selected, !blocked) { coords ->
                    vm.updateHotspot(selected.id) { it.copy(coordsJson = VsdGeometry.encode(coords)) }
                }
                EditButton("Säädä aluetta kuvassa", Icons.Default.OpenWith, !blocked, Modifier.fillMaxWidth()) {
                    val id = selected.id
                    closePanel()
                    adjustingId = id; tool = null; points = emptyList()
                }
                EditButton("Poista aktiivisuuskenttä", Icons.Default.Delete, !blocked, Modifier.fillMaxWidth()) {
                    vm.deleteHotspot(selected.id); selectedId = null
                }
                EditButton("Valmis", Icons.Default.Check, !state.busy, Modifier.fillMaxWidth(), ::closePanel)
            }
            if (recording.isRecording) RecordingButton(true, !state.busy, Modifier.fillMaxWidth()) {
                vm.mediaAction("Äänitteen tallentaminen epäonnistui.") { finishRecording() }
            }
            }
        }
    }
    if (chooseTarget && selected != null) AlertDialog(
        onDismissRequest = { chooseTarget = false }, title = { Text("Valitse kohdekansio") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    EditButton("Ei siirtymää", Icons.Default.Close, modifier = Modifier.fillMaxWidth()) {
                        vm.updateHotspot(selected.id) { it.copy(targetId = null) }; chooseTarget = false
                    }
                }
                items(state.allFolders, key = { it.folder.id }) { row ->
                    val choose = {
                        vm.updateHotspot(selected.id) { it.copy(targetId = row.folder.id) }; chooseTarget = false
                    }
                    FolderTile(row, AacActivation({ true }, {}, { choose() }, choose), 0,
                        Modifier.fillMaxWidth().height(180.dp))
                }
            }
        }, confirmButton = { TextButton({ chooseTarget = false }, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
}

@Composable
private fun HotspotPositionControls(row: VsdHotspotEntity, enabled: Boolean, change: (VsdHotspotCoords) -> Unit) {
    val parsed = remember(row.coordsJson, row.shapeType) {
        try { Result.success(VsdGeometry.decode(row.shapeType, row.coordsJson)) }
        catch (error: IllegalArgumentException) { Result.failure(error) }
    }
    val coords = parsed.getOrNull()
    if (coords == null) {
        Text("Alueen sijainti on virheellinen. Palauta alue keskelle kuvaa tai poista se.", color = MaterialTheme.colorScheme.error)
        EditButton("Palauta alue kuvan keskelle", Icons.Default.Replay, enabled, Modifier.fillMaxWidth()) {
            change(when (row.shapeType) {
                "CIRCLE" -> VsdHotspotCoords.Circle(.5f, .5f, .2f)
                "FREEFORM", "POLYGON" -> VsdHotspotCoords.Freeform(listOf(VsdPoint(.2f, .2f), VsdPoint(.8f, .2f), VsdPoint(.5f, .8f)))
                else -> VsdHotspotCoords.Rectangle(.2f, .2f, .6f, .6f)
            })
        }
        return
    }
    Text("Alueen sijainti ja koko", style = MaterialTheme.typography.titleMedium)
    fun shifted(dx: Float, dy: Float): VsdHotspotCoords = when (coords) {
        is VsdHotspotCoords.Rectangle -> coords.copy(x = (coords.x + dx).coerceIn(0f, (1 - coords.width).coerceAtLeast(0f)),
            y = (coords.y + dy).coerceIn(0f, (1 - coords.height).coerceAtLeast(0f)))
        is VsdHotspotCoords.Circle -> coords.copy(cx = (coords.cx + dx).coerceIn(coords.radius, 1 - coords.radius),
            cy = (coords.cy + dy).coerceIn(coords.radius, 1 - coords.radius))
        is VsdHotspotCoords.Freeform -> {
            val x = dx.coerceIn(-coords.points.minOf { it.x }, 1 - coords.points.maxOf { it.x })
            val y = dy.coerceIn(-coords.points.minOf { it.y }, 1 - coords.points.maxOf { it.y })
            coords.copy(points = coords.points.map { VsdPoint((it.x + x).coerceIn(0f, 1f), (it.y + y).coerceIn(0f, 1f)) })
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditButton("Vasen", Icons.Default.ChevronLeft, enabled, Modifier.weight(1f)) { change(shifted(-.02f, 0f)) }
        EditButton("Oikea", Icons.Default.ChevronRight, enabled, Modifier.weight(1f)) { change(shifted(.02f, 0f)) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditButton("Ylös", Icons.Default.KeyboardArrowUp, enabled, Modifier.weight(1f)) { change(shifted(0f, -.02f)) }
        EditButton("Alas", Icons.Default.KeyboardArrowDown, enabled, Modifier.weight(1f)) { change(shifted(0f, .02f)) }
    }
    if (coords is VsdHotspotCoords.Rectangle) {
        Text("Leveys", Modifier.padding(horizontal = 24.dp))
        Slider(coords.width, { change(coords.copy(width = it)) },
            Modifier.padding(horizontal = 24.dp).systemGestureExclusion().heightIn(min = 48.dp)
                .semantics { contentDescription = "Alueen leveys" },
            enabled = enabled, valueRange = minOf(.001f, 1 - coords.x)..(1 - coords.x))
        Text("Korkeus", Modifier.padding(horizontal = 24.dp))
        Slider(coords.height, { change(coords.copy(height = it)) },
            Modifier.padding(horizontal = 24.dp).systemGestureExclusion().heightIn(min = 48.dp)
                .semantics { contentDescription = "Alueen korkeus" },
            enabled = enabled, valueRange = minOf(.001f, 1 - coords.y)..(1 - coords.y))
    } else if (coords is VsdHotspotCoords.Circle) {
        Text("Ympyrän säde", Modifier.padding(horizontal = 24.dp))
        Slider(coords.radius, { change(coords.copy(radius = it)) },
            Modifier.padding(horizontal = 24.dp).systemGestureExclusion().heightIn(min = 48.dp)
                .semantics { contentDescription = "Ympyrän säde" },
            enabled = enabled, valueRange = .001f..minOf(coords.cx, 1 - coords.cx, coords.cy, 1 - coords.cy).coerceAtLeast(.001f))
    }
}
