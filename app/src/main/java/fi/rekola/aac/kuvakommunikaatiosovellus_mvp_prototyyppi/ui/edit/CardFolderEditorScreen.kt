package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardFolderEditorScreen(
    state: EditUiState,
    vm: EditViewModel,
    storage: MediaStorageManager,
    audio: AudioFeedback,
    recorder: VoiceRecorderService,
) {
    val draft = state.draft ?: return
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val recording by recorder.state.collectAsStateWithLifecycle()
    val playback by audio.state.collectAsStateWithLifecycle()
    var symbols by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(false) }
    val multiple = state.pendingImages
    var recordingRequested by remember { mutableStateOf(false) }
    var imageIndex by remember(state.draftIndex) { mutableIntStateOf(0) }
    val blocked = state.busy || recording.isRecording
    fun preview() = vm.mediaAction("Esikuuntelu epäonnistui.") {
        val current = vm.uiState.value.draft ?: return@mediaAction
        current.card?.let { audio.speakCard(it) } ?: current.folder?.let { audio.speakFolder(it) }
    }
    fun startRecording() {
        recordingRequested = true
        vm.mediaAction("Nauhoitusta ei voitu aloittaa.") {
            audio.stop()
            if (recordingRequested && lifecycle.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) recorder.start()
            else vm.showError("Nauhoitus keskeytyi. Nauhoita uudelleen.")
        }
    }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else vm.showError("Mikrofonin käyttöä ei sallittu. Voit käyttää puhesynteesiä.")
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) vm.mediaAction("Kuvien tuominen epäonnistui. Yritä uudelleen.") {
            withContext(NonCancellable) {
                val paths = uris.map { uri ->
                    storage.copyImage(uri, context.contentResolver).also { vm.trackMedia(listOf(it)) }
                }
                val current = vm.uiState.value.draft
                if (paths.size > 1 && current?.card?.id == 0L) vm.offerImages(paths)
                else vm.addImages(paths)
            }
        }
    }
    fun save() = vm.saveEditor {
        if (recorder.state.value.isRecording) {
            val result = recorder.stop()
            vm.addRecording(result.relativePath, result.durationMs)
        }
        audio.stop()
    }
    fun cancel() = vm.cancelEditor { recordingRequested = false; recorder.cancel(); audio.stop() }
    BackHandler {
        when {
            camera -> camera = false
            symbols -> symbols = false
            crop -> crop = false
            multiple.isNotEmpty() -> vm.dismissPendingImages()
            else -> save()
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                recordingRequested = false
                vm.interruptMedia("Keskeytyneen nauhoituksen poistaminen epäonnistui.") {
                    if (recorder.state.value.isRecording) {
                        recorder.cancel()
                        vm.showError("Nauhoitus keskeytyi. Nauhoita uudelleen.")
                    }
                }
            }
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose {
            lifecycle.lifecycle.removeObserver(observer)
            recordingRequested = false
            vm.interruptMedia("Nauhoituksen lopettaminen epäonnistui.") {
                if (recorder.state.value.isRecording) recorder.cancel()
            }
        }
    }
    LaunchedEffect(draft.audioPath) {
        draft.audioPath?.let { path ->
            if (draft.audioDurationMs == 0L) vm.mediaAction("Äänitteen kestoa ei voitu lukea.") {
                vm.setDuration(path, recorder.readDurationMs(path))
            }
        }
    }
    if (camera) {
        CameraCaptureScreen(storage, { path -> vm.addImages(listOf(path)); camera = false }, { camera = false })
        return
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (draft.folder != null) "Muokkaa kansiota" else "Muokkaa kuvakorttia",
                style = MaterialTheme.typography.titleLarge)
            if (state.drafts.size > 1) Text("Kuvakortti ${state.draftIndex + 1} / ${state.drafts.size}")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (state.drafts.size > 1) IconButton({ vm.moveDraft(-1) }, Modifier.size(56.dp),
                    enabled = state.draftIndex > 0 && !blocked) { Icon(Icons.Default.ChevronLeft, "Edellinen kuvakortti") }
                DraftPreview(draft, vm, imageIndex, Modifier.weight(1f).height(240.dp), !blocked)
                if (state.drafts.size > 1) IconButton({ vm.moveDraft(1) }, Modifier.size(56.dp),
                    enabled = state.draftIndex < state.drafts.lastIndex && !blocked) { Icon(Icons.Default.ChevronRight, "Seuraava kuvakortti") }
            }
            state.errorMessage?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            }
            OutlinedTextField(draft.label, { vm.updateDraft { d -> d.withLabel(it) } }, Modifier.fillMaxWidth(),
                enabled = !blocked, label = { Text("Tekstivastine") }, supportingText = { Text("Kirjoita kortin tai kansion nimi.") })
            draft.card?.let { card ->
                OutlinedTextField(card.speechText.orEmpty(),
                    { vm.updateDraft { d -> d.copy(card = card.copy(speechText = it.ifBlank { null })) } },
                    Modifier.fillMaxWidth(), enabled = !blocked, label = { Text("Erillinen puheteksti (valinnainen)") })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditButton("Symbolikirjasto", Icons.Default.Category, !blocked) { symbols = true }
                EditButton("Galleria", Icons.Default.PhotoLibrary, !blocked) {
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                EditButton("Kamera", Icons.Default.CameraAlt, !blocked) { camera = true }
                EditButton("Kohdista kuva", Icons.Default.Crop, draft.images.isNotEmpty() && !blocked) { crop = true }
            }
            if (draft.images.isNotEmpty()) {
                Text("Kuva ${imageIndex.coerceAtMost(draft.images.lastIndex) + 1} / ${draft.images.size}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditButton("Edellinen kuva", Icons.Default.ChevronLeft, imageIndex > 0 && !blocked) { imageIndex-- }
                    EditButton("Seuraava kuva", Icons.Default.ChevronRight, imageIndex < draft.images.lastIndex && !blocked) { imageIndex++ }
                    EditButton("Poista kuva", Icons.Default.Delete, !blocked) {
                        vm.updateDraft { d -> d.copy(images = d.images.filterIndexed { i, _ -> i != imageIndex }) }
                        imageIndex = (imageIndex - 1).coerceAtLeast(0)
                    }
                }
                ImageControls(draft, vm, imageIndex, !blocked)
            }
            ColorPalette("Taustaväri", draft.bgColor, !blocked, vm::setBackground)
            draft.card?.let { card ->
                ColorPalette("Reunaväri", card.borderColor, !blocked) { color ->
                    vm.updateDraft { d -> d.copy(card = card.copy(borderColor = color)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(card.isCoreWord, { value -> vm.updateDraft { d -> d.copy(card = card.copy(isCoreWord = value)) } },
                        Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), enabled = !blocked)
                    Text("Kiinnitä ydinsanoihin")
                }
                ValueSlider("Äänenvoimakkuus", card.audioVolume, 0f..1f, !blocked) { value ->
                    vm.updateDraft { d -> d.copy(card = card.copy(audioVolume = value)) }
                }
                ValueSlider("Puhenopeus", card.speechRate, .5f..2f, !blocked) { value ->
                    vm.updateDraft { d -> d.copy(card = card.copy(speechRate = value)) }
                }
                ValueSlider("Sävelkorkeus", card.speechPitch, .5f..2f, !blocked) { value ->
                    vm.updateDraft { d -> d.copy(card = card.copy(speechPitch = value)) }
                }
                key(state.draftIndex) { WordFormFields(draft, vm, !blocked) }
            }
            HorizontalDivider()
            Text("Äänivastine", style = MaterialTheme.typography.titleLarge)
            Text(if (draft.audioPath == null) "Suomenkielinen puhesynteesi" else "Oma äänite")
            (recording.errorMessage ?: playback.errorMessage)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            if (recording.isRecording) Text("Nauhoitetaan: ${timestamp(recording.durationMs)}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EditButton("Esikuuntele", Icons.Default.PlayArrow, !blocked, ::preview)
                if (recording.isRecording) EditButton("Pysäytä nauhoitus", Icons.Default.Stop, !state.busy) {
                    vm.mediaAction("Nauhoituksen tallentaminen epäonnistui.") {
                        val result = recorder.stop()
                        vm.addRecording(result.relativePath, result.durationMs)
                    }
                } else EditButton(if (draft.audioPath == null) "Nauhoita" else "Nauhoita uudelleen", Icons.Default.Mic, !blocked) {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                        startRecording() else microphone.launch(Manifest.permission.RECORD_AUDIO)
                }
                if (draft.audioPath != null) EditButton("Poista äänite", Icons.Default.Delete, !blocked) {
                    vm.mediaAction("Äänitteen poistaminen epäonnistui.") {
                        audio.stop()
                        vm.updateDraft { it.withAudio(null, duration = 0) }
                    }
                }
            }
            if (draft.audioPath != null && draft.audioDurationMs > 0) {
                val duration = draft.audioDurationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toFloat()
                val start = draft.audioStartMs.toFloat().coerceIn(0f, (duration - 1f).coerceAtLeast(0f))
                val end = (if (draft.audioEndMs == 0) duration else draft.audioEndMs.toFloat()).coerceIn(start + 1f, duration)
                Text("Äänitteen rajaus: ${timestamp(start.toLong())} – ${timestamp(end.toLong())}")
                RangeSlider(start..end, { range ->
                    val first = range.start.roundToInt().coerceAtMost(duration.toInt() - 1)
                    val last = range.endInclusive.roundToInt().coerceAtLeast(first + 1)
                    vm.updateDraft { it.withAudio(it.audioPath, first, last) }
                }, Modifier.fillMaxWidth().heightIn(min = 64.dp).semantics { contentDescription = "Äänitteen alku- ja loppukohta" },
                    enabled = !blocked, valueRange = 0f..duration)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditButton("Alku aiemmaksi", Icons.Default.ChevronLeft, !blocked) {
                        vm.updateDraft { it.withAudio(it.audioPath, (it.audioStartMs - 100).coerceAtLeast(0), it.audioEndMs) }
                    }
                    EditButton("Alku myöhemmäksi", Icons.Default.ChevronRight, !blocked) {
                        vm.updateDraft { it.withAudio(it.audioPath, (start.toInt() + 100).coerceAtMost(end.toInt() - 1), end.toInt()) }
                    }
                    EditButton("Loppu aiemmaksi", Icons.Default.ChevronLeft, !blocked) {
                        vm.updateDraft { it.withAudio(it.audioPath, start.toInt(), (end.toInt() - 100).coerceAtLeast(start.toInt() + 1)) }
                    }
                    EditButton("Loppu myöhemmäksi", Icons.Default.ChevronRight, !blocked) {
                        vm.updateDraft { it.withAudio(it.audioPath, start.toInt(), (end.toInt() + 100).coerceAtMost(duration.toInt())) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Button(::cancel, Modifier.heightIn(min = 56.dp), enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.Close, null); Text("Peruuta")
            }
            Button(::save, Modifier.heightIn(min = 56.dp), enabled = !state.busy && multiple.isEmpty()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text("Takaisin")
            }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    if (symbols) InternalSymbolPicker({ symbols = false }) { symbol ->
        vm.addImages(listOf("icon:${symbol.id}"))
        if (draft.label.isBlank()) vm.updateDraft { it.withLabel(symbol.label) }
        symbols = false
    }
    if (multiple.isNotEmpty()) AlertDialog(onDismissRequest = vm::dismissPendingImages,
        title = { Text("Valitsit useita kuvia") },
        text = {
            Column {
                EditButton("Luo erilliset kuvakortit", Icons.Default.ViewModule) {
                    vm.attachPendingImages(separate = true)
                }
                EditButton("Liitä samaan kuvakorttiin", Icons.Default.Image) {
                    vm.attachPendingImages(separate = false)
                }
            }
        },
        confirmButton = { TextButton(vm::dismissPendingImages, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
    if (crop) Dialog({ crop = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Text("Kuvan kohdistus", style = MaterialTheme.typography.titleLarge)
                DraftPreview(draft, vm, imageIndex, Modifier.weight(1f).fillMaxWidth(), !blocked)
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    ImageControls(draft, vm, imageIndex, !blocked)
                }
                Button({ crop = false }, Modifier.heightIn(min = 56.dp)) { Text("OK") }
            }
        }
    }
}

@Composable
private fun DraftPreview(draft: ContentDraft, vm: EditViewModel, index: Int, modifier: Modifier, enabled: Boolean) {
    val activation = AacActivation({ false }, {}, {}, {})
    val current by rememberUpdatedState(draft)
    val imageTouch = Modifier.pointerInput(index, enabled) {
        if (enabled) detectTransformGestures { _, pan, zoom, _ ->
            vm.updateDraft { d -> d.copy(images = d.images.mapIndexed { i, image ->
                if (i == index) image.copy(scale = (image.scale * zoom).coerceIn(.25f, 5f),
                    offsetX = (image.offsetX + pan.x / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f),
                    offsetY = (image.offsetY + pan.y / size.height.coerceAtLeast(1)).coerceIn(-1f, 1f)) else image
            }) }
        }
    }
    val preview = modifier.clearAndSetSemantics {
        contentDescription = "Esikatselu: ${current.label}. Kuvan kohdistus alla olevilla säätimillä."
    }
    if (draft.card != null) PictureCardTile(CardWithImages(draft.card, draft.images), activation, 0, preview,
        imageModifier = imageTouch)
    else FolderTile(FolderWithImages(checkNotNull(draft.folder), draft.images), activation, 0, preview,
        imageModifier = imageTouch)
}

@Composable
private fun ImageControls(draft: ContentDraft, vm: EditViewModel, index: Int, enabled: Boolean) {
    val image = draft.images.getOrNull(index) ?: return
    fun change(scale: Float = image.scale, x: Float = image.offsetX, y: Float = image.offsetY) =
        vm.updateDraft { d -> d.copy(images = d.images.mapIndexed { i, value ->
            if (i == index) value.copy(scale = scale, offsetX = x, offsetY = y) else value
        }) }
    ValueSlider("Kuvan suurennus", image.scale, .25f..5f, enabled) { change(scale = it) }
    ValueSlider("Vaakakohdistus", image.offsetX, -1f..1f, enabled) { change(x = it) }
    ValueSlider("Pystykohdistus", image.offsetY, -1f..1f, enabled) { change(y = it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        EditButton("Pienennä", Icons.Default.Remove, enabled) { change(scale = (image.scale - .1f).coerceAtLeast(.25f)) }
        EditButton("Suurenna", Icons.Default.Add, enabled) { change(scale = (image.scale + .1f).coerceAtMost(5f)) }
        EditButton("Vasen", Icons.Default.ChevronLeft, enabled) { change(x = (image.offsetX - .1f).coerceAtLeast(-1f)) }
        EditButton("Oikea", Icons.Default.ChevronRight, enabled) { change(x = (image.offsetX + .1f).coerceAtMost(1f)) }
        EditButton("Ylös", Icons.Default.KeyboardArrowUp, enabled) { change(y = (image.offsetY - .1f).coerceAtLeast(-1f)) }
        EditButton("Alas", Icons.Default.KeyboardArrowDown, enabled) { change(y = (image.offsetY + .1f).coerceAtMost(1f)) }
        EditButton("Palauta kohdistus", Icons.Default.Replay, enabled) { change(1f, 0f, 0f) }
    }
}

@Composable
private fun ValueSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, change: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.2f".format(value)}")
        Slider(value.coerceIn(range.start, range.endInclusive), change,
            Modifier.heightIn(min = 48.dp).semantics { contentDescription = label },
            enabled = enabled, valueRange = range)
    }
}

private val palette = listOf(
    "Valkoinen" to 0xFFFFFFFF.toInt(), "Musta" to 0xFF000000.toInt(),
    "Keltainen" to 0xFFFFF3CD.toInt(), "Sininen" to 0xFFB3D9FF.toInt(),
    "Vihreä" to 0xFFC8E6C9.toInt(), "Punainen" to 0xFFFFCDD2.toInt(),
    "Violetti" to 0xFFE1BEE7.toInt(), "Oranssi" to 0xFFFFCC80.toInt(),
)

@Composable
private fun ColorPalette(label: String, value: Int, enabled: Boolean, choose: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        palette.forEach { (name, color) ->
            Button({ choose(color) }, Modifier.heightIn(min = 48.dp).semantics { selected = value == color },
                enabled = enabled, colors = ButtonDefaults.buttonColors(containerColor = Color(color),
                    contentColor = contrastingColor(Color(color), Color.Black))) {
                Text(if (value == color) "✓ $name" else name)
            }
        }
    }
}

@Composable
private fun WordFormFields(draft: ContentDraft, vm: EditViewModel, enabled: Boolean) {
    val forms = remember(draft.card?.wordForms) {
        try { WordFormsParser.parse(draft.card?.wordForms) }
        catch (error: IllegalArgumentException) { null }
    }
    if (forms == null) {
        Text("Sanamuotojen rakenne on virheellinen.", color = MaterialTheme.colorScheme.error)
        EditButton("Tyhjennä sanamuodot", Icons.Default.Delete, enabled) {
            vm.updateDraft { it.copy(card = it.card?.copy(wordForms = null)) }
        }
        return
    }
    fun change(value: WordForms) = vm.updateDraft {
        it.copy(card = it.card?.copy(wordForms = WordFormsParser.format(value)))
    }
    OutlinedTextField(forms.syllables, { change(forms.copy(syllables = it)) }, Modifier.fillMaxWidth(),
        enabled = enabled, label = { Text("Tavutus (esimerkiksi ve-si)") })
    var inflections by remember { mutableStateOf(forms.inflections.joinToString(", ")) }
    OutlinedTextField(inflections, {
        inflections = it
        change(forms.copy(inflections = it.split(',').map(String::trim).filter(String::isNotEmpty)))
    }, Modifier.fillMaxWidth(), enabled = enabled, label = { Text("Taivutusmuodot pilkulla erotettuina") })
}

private fun timestamp(ms: Long): String = "%d:%02d.%01d".format(ms / 60_000, ms / 1000 % 60, ms / 100 % 10)
