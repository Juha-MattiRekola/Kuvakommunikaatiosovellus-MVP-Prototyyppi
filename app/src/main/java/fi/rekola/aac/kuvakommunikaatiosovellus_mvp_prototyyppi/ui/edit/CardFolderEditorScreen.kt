package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.NamedImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.SymbolSuggestionEngine
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.audio.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val editorTabs = listOf("Kuva ja nimi", "Ääni ja kieli", "Ulkoasu")

/**
 * Kortin ja kansion kaikki välilehdet muokkaavat samaa [ContentDraft]-luonnosta.
 * Vain Takaisin tallentaa koko erän. Peruuta hylkää myös muiden välilehtien muutokset.
 */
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
    val input = rememberEditorInput()
    var section by rememberSaveable { mutableIntStateOf(0) }
    // Nauhoituksen ja kuvavalitsinten elinkaari kuuluu editorille, ei yksittäiselle välilehdelle.
    val lifecycle = LocalLifecycleOwner.current
    val recording by recorder.state.collectAsStateWithLifecycle()
    val playback by audio.state.collectAsStateWithLifecycle()
    var symbols by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf(false) }
    val multiple = state.pendingImages
    var recordingRequested by remember { mutableStateOf(false) }
    val blocked = state.busy || recording.isRecording
    var availableImages by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(state.imageReferences) {
        vm.interruptMedia("Omien kuvaehdotusten lukeminen epäonnistui.") {
            availableImages = withContext(kotlinx.coroutines.Dispatchers.IO) { storage.listImages().toSet() }
        }
    }
    val suggestions = remember(draft.label, state.imageReferences, availableImages) {
        SymbolSuggestionEngine.suggest(draft.label, state.imageReferences
            .filter { !it.isDeleted && (it.imagePath.startsWith("icon:") || it.imagePath in availableImages) }
            .map { NamedImage(it.label, it.imagePath) })
    }
    fun preview() {
        input.dismiss()
        vm.mediaAction("Esikuuntelu epäonnistui.") {
            val current = vm.uiState.value.draft ?: return@mediaAction
            current.card?.let { audio.speakCard(it) } ?: current.folder?.let { audio.speakFolder(it) }
        }
    }
    fun startRecording() {
        input.dismiss()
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
    LaunchedEffect(state.requestedImageSource) {
        when (state.requestedImageSource) {
            EditorImageSource.SYMBOLS -> symbols = true
            EditorImageSource.CAMERA -> camera = true
            EditorImageSource.GALLERY -> gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            null -> Unit
        }
        vm.consumeImageSource()
    }
    fun save() {
        input.dismiss()
        vm.saveEditor {
            if (recorder.state.value.isRecording) {
                val result = recorder.stop()
                vm.addRecording(result.relativePath, result.durationMs)
            }
            audio.stop()
        }
    }
    fun cancel() {
        input.dismiss()
        vm.cancelEditor { recordingRequested = false; recorder.cancel(); audio.stop() }
    }
    BackHandler {
        when {
            camera -> camera = false
            symbols -> symbols = false
            library -> library = false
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
    Column(Modifier.fillMaxSize().imePadding().then(input.outsideTouchModifier())) {
        SectionTabs(editorTabs, section) {
            input.dismiss()
            section = it
        }
        val scroll = key(section) { rememberScrollState() }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (draft.folder != null) "Muokkaa kansiota" else "Muokkaa kuvakorttia",
                style = MaterialTheme.typography.titleLarge)
            if (state.drafts.size > 1) Text("Kuvakortti ${state.draftIndex + 1} / ${state.drafts.size}")
            state.errorMessage?.let {
                Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            }
            when (section) {
                0 -> {
                    SectionCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (state.drafts.size > 1) IconButton({ input.dismiss(); vm.moveDraft(-1) }, Modifier.size(56.dp),
                                enabled = state.draftIndex > 0 && !blocked) { Icon(Icons.Default.ChevronLeft, "Edellinen kuvakortti") }
                            DraftPreview(draft, vm, Modifier.weight(1f).height(152.dp), !blocked)
                            if (state.drafts.size > 1) IconButton({ input.dismiss(); vm.moveDraft(1) }, Modifier.size(56.dp),
                                enabled = state.draftIndex < state.drafts.lastIndex && !blocked) { Icon(Icons.Default.ChevronRight, "Seuraava kuvakortti") }
                        }
                        draft.selectedImage?.let {
                            RotateImageButton(it.imagePath, !blocked, vm, storage, vm::rotateSelectedImage)
                        }
                        OutlinedTextField(draft.label, { vm.updateDraft { d -> d.withLabel(it) } },
                            Modifier.fillMaxWidth().then(input.fieldModifier()), singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = input.keyboardActions,
                            enabled = !blocked, label = { Text("Tekstivastine") }, supportingText = { Text("Kirjoita kortin tai kansion nimi.") })
                        if (suggestions.isNotEmpty()) {
                            Text("Ehdotetut kuvat", style = MaterialTheme.typography.titleSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(suggestions, key = { _, image -> image.imagePath }) { _, image ->
                                    Surface(
                                        onClick = {
                                            input.dismiss()
                                            vm.updateDraft { it.copy(images = emptyList(), selectedImageIndex = 0) }
                                            vm.addImages(listOf(image.imagePath), newlyCreated = false)
                                        },
                                        enabled = !blocked, modifier = Modifier.size(64.dp)
                                            .semantics { contentDescription = "Valitse kuva: ${image.label}" },
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface),
                                    ) {
                                        AacImage(listOf(fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity(
                                            cardId = 0, imagePath = image.imagePath)), Modifier.padding(4.dp))
                                    }
                                }
                            }
                        }
                    }
                    SectionCard {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EditButton("Symbolikirjasto", Icons.Default.Category, !blocked, Modifier.fillMaxWidth()) { symbols = true }
                            EditButton("Kirjastosi", Icons.Default.Collections, !blocked, Modifier.fillMaxWidth()) { library = true }
                            EditButton("Galleria", Icons.Default.PhotoLibrary, !blocked, Modifier.fillMaxWidth()) {
                                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            EditButton("Kamera", Icons.Default.CameraAlt, !blocked, Modifier.fillMaxWidth()) { camera = true }
                            EditButton("Kohdista kuva", Icons.Default.Crop, draft.images.isNotEmpty() && !blocked, Modifier.fillMaxWidth()) {
                                crop = true
                            }
                        }
                        if (draft.images.isNotEmpty()) {
                            ImageSelector(draft, !blocked, vm::selectImage)
                            EditButton("Poista kuva", Icons.Default.Delete, !blocked, Modifier.fillMaxWidth()) {
                                vm.removeSelectedImage()
                            }
                            ImageControls(draft, vm, !blocked)
                        }
                    }
                }
                1 -> {
                    SectionCard {
                        Text("Äänivastine", style = MaterialTheme.typography.titleLarge)
                        Text(if (draft.audioPath == null) "Suomenkielinen puhesynteesi" else "Oma äänite")
                        draft.card?.let { card ->
                            OutlinedTextField(card.speechText.orEmpty(),
                                { vm.updateDraft { d -> d.copy(card = card.copy(speechText = it.ifBlank { null })) } },
                                Modifier.fillMaxWidth().then(input.fieldModifier()), enabled = !blocked,
                                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = input.keyboardActions, label = { Text("Erillinen puheteksti (valinnainen)") })
                        }
                        (recording.errorMessage ?: playback.errorMessage)?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        if (recording.isRecording) Text("Nauhoitetaan: ${timestamp(recording.durationMs)}")
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            EditButton("Esikuuntele", Icons.Default.PlayArrow, !blocked, Modifier.fillMaxWidth(), ::preview)
                            if (!recording.isRecording) RecordingButton(false, !blocked, Modifier.fillMaxWidth()) {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                                    startRecording() else microphone.launch(Manifest.permission.RECORD_AUDIO)
                            }
                            if (draft.audioPath != null) EditButton("Poista äänite", Icons.Default.Delete, !blocked, Modifier.fillMaxWidth()) {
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
                            Text("Äänitteen rajaus: ${timestamp(start.toLong())} – ${timestamp(end.toLong())}",
                                Modifier.padding(horizontal = 24.dp))
                            RangeSlider(start..end, { range ->
                                val first = range.start.roundToInt().coerceAtMost(duration.toInt() - 1)
                                val last = range.endInclusive.roundToInt().coerceAtLeast(first + 1)
                                vm.updateDraft { it.withAudio(it.audioPath, first, last) }
                            }, Modifier.fillMaxWidth().padding(horizontal = 24.dp).systemGestureExclusion()
                                .heightIn(min = 64.dp).semantics { contentDescription = "Äänitteen alku- ja loppukohta" },
                                enabled = !blocked, valueRange = 0f..duration)
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                EditButton("Alku aiemmaksi", Icons.Default.ChevronLeft, !blocked, Modifier.fillMaxWidth()) {
                                    vm.updateDraft { it.withAudio(it.audioPath, (it.audioStartMs - 100).coerceAtLeast(0), it.audioEndMs) }
                                }
                                EditButton("Alku myöhemmäksi", Icons.Default.ChevronRight, !blocked, Modifier.fillMaxWidth()) {
                                    vm.updateDraft { it.withAudio(it.audioPath, (start.toInt() + 100).coerceAtMost(end.toInt() - 1), end.toInt()) }
                                }
                                EditButton("Loppu aiemmaksi", Icons.Default.ChevronLeft, !blocked, Modifier.fillMaxWidth()) {
                                    vm.updateDraft { it.withAudio(it.audioPath, start.toInt(), (end.toInt() - 100).coerceAtLeast(start.toInt() + 1)) }
                                }
                                EditButton("Loppu myöhemmäksi", Icons.Default.ChevronRight, !blocked, Modifier.fillMaxWidth()) {
                                    vm.updateDraft { it.withAudio(it.audioPath, start.toInt(), (end.toInt() + 100).coerceAtMost(duration.toInt())) }
                                }
                            }
                        }
                    }
                    draft.card?.let { card ->
                        SectionCard {
                            key(state.draftIndex) {
                                WordFormFields(
                                    raw = card.wordForms, label = card.label, enabled = !blocked, input = input,
                                    onSyllables = { vm.setSyllables(it) }, onInflections = { vm.setInflections(it) },
                                    suggestSyllables = { vm.suggestSyllables() },
                                    suggestInflections = { vm.suggestInflections() },
                                    clear = { vm.clearWordForms() },
                                )
                            }
                        }
                    }
                }
                2 -> {
                    SectionCard {
                        ColorPalette("Taustaväri", draft.bgColor, !blocked, choose = vm::setBackground)
                        val borderColor = draft.card?.borderColor ?: draft.folder?.textColor
                        if (borderColor != null) ColorPalette("Reunaväri", borderColor, !blocked, border = true, choose = vm::setBorder)
                        HorizontalDivider()
                        draft.card?.let { card ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Kiinnitä ydinsanoihin")
                                    if (!state.canToggleCore) Text(
                                        fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.repository.CoreWordPolicy.LIMIT_MESSAGE)
                                }
                                Switch(card.isCoreWord, { value -> vm.updateDraft { d -> d.copy(card = card.copy(isCoreWord = value)) } },
                                    Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .semantics { contentDescription = "Kiinnitä ydinsanoihin" },
                                    enabled = !blocked && state.canToggleCore)
                            }
                        }
                    }
                    draft.card?.let { card ->
                        SectionCard {
                            ValueSlider("Äänenvoimakkuus", card.audioVolume, 0f..1f, !blocked) { value ->
                                vm.updateDraft { d -> d.copy(card = card.copy(audioVolume = value)) }
                            }
                            ValueSlider("Puhenopeus", card.speechRate, .5f..2f, !blocked) { value ->
                                vm.updateDraft { d -> d.copy(card = card.copy(speechRate = value)) }
                            }
                            ValueSlider("Sävelkorkeus", card.speechPitch, .5f..2f, !blocked) { value ->
                                vm.updateDraft { d -> d.copy(card = card.copy(speechPitch = value)) }
                            }
                        }
                    }
                }
            }
        }
        if (recording.isRecording) RecordingButton(true, !state.busy,
            Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            vm.mediaAction("Nauhoituksen tallentaminen epäonnistui.") {
                val result = recorder.stop()
                vm.addRecording(result.relativePath, result.durationMs)
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(::cancel, Modifier.weight(1f).heightIn(min = 56.dp), enabled = !state.busy,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.Close, null, Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
                Text("Peruuta", textAlign = TextAlign.Center)
            }
            Button(::save, Modifier.weight(1f).heightIn(min = 56.dp), enabled = !state.busy && multiple.isEmpty()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(24.dp))
                Spacer(Modifier.width(6.dp))
                Text("Takaisin", textAlign = TextAlign.Center)
            }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    if (symbols) InternalSymbolPicker({ symbols = false }) { symbol ->
        vm.addImages(listOf("icon:${symbol.id}"))
        if (draft.label.isBlank()) vm.updateDraft { it.withLabel(symbol.label) }
        symbols = false
    }
    if (library) UserImageLibraryDialog(state, vm, { library = false }) { paths ->
        if (paths.size > 1 && draft.card?.id == 0L) vm.offerImages(paths, newlyCreated = false)
        else vm.addImages(paths, newlyCreated = false)
        library = false
    }
    if (multiple.isNotEmpty()) AlertDialog(onDismissRequest = vm::dismissPendingImages,
        title = { Text("Valitsit useita kuvia") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditButton("Luo erilliset kuvakortit", Icons.Default.ViewModule, modifier = Modifier.fillMaxWidth()) {
                    vm.attachPendingImages(separate = true)
                }
                EditButton("Liitä samaan kuvakorttiin", Icons.Default.Image, modifier = Modifier.fillMaxWidth()) {
                    vm.attachPendingImages(separate = false)
                }
            }
        },
        confirmButton = { TextButton(vm::dismissPendingImages, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
    if (crop) Dialog({ crop = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp)) {
                val previewHeight = (maxHeight * .45f).coerceIn(160.dp, 360.dp)
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Kuvan kohdistus", style = MaterialTheme.typography.titleLarge)
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ImageSelector(draft, !blocked, vm::selectImage)
                        Text("Säädät valittua kuvaa. Esikatselussa näkyvät kaikki kuvat.")
                        DraftPreview(draft, vm, Modifier.fillMaxWidth().height(previewHeight), !blocked)
                        draft.selectedImage?.let {
                            RotateImageButton(it.imagePath, !blocked, vm, storage, vm::rotateSelectedImage)
                        }
                        ImageControls(draft, vm, !blocked)
                    }
                    Button({ crop = false }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("OK") }
                }
            }
        }
    }
}

@Composable
private fun DraftPreview(draft: ContentDraft, vm: EditViewModel, modifier: Modifier, enabled: Boolean) {
    val activation = AacActivation({ false }, {}, {}, {})
    val current by rememberUpdatedState(draft)
    val imageTouch = Modifier.pointerInput(draft.selectedImageIndex, enabled) {
        if (enabled) detectTransformGestures { _, pan, zoom, _ ->
            vm.updateSelectedImage { image ->
                image.copy(scale = (image.scale * zoom).coerceIn(.25f, 5f),
                    offsetX = (image.offsetX + pan.x / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f),
                    offsetY = (image.offsetY + pan.y / size.height.coerceAtLeast(1)).coerceIn(-1f, 1f))
            }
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
private fun ImageSelector(draft: ContentDraft, enabled: Boolean, select: (Int) -> Unit) {
    val listState = rememberLazyListState()
    LaunchedEffect(draft.selectedImageIndex) {
        if (draft.images.size > 1) listState.animateScrollToItem(draft.selectedImageIndex)
    }
    Column(Modifier.fillMaxWidth().testTag("editor-image-selector"), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kuva ${draft.selectedImageIndex + 1} / ${draft.images.size}",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center)
        if (draft.images.size > 1) LazyRow(
            Modifier.fillMaxWidth(), state = listState,
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            contentPadding = PaddingValues(4.dp),
        ) {
            itemsIndexed(draft.images) { index, image ->
                val selected = index == draft.selectedImageIndex
                Surface(
                    onClick = { select(index) }, enabled = enabled,
                    modifier = Modifier.size(72.dp).semantics {
                        this.selected = selected
                        contentDescription = "Kuva ${index + 1} / ${draft.images.size}"
                        role = Role.RadioButton
                    },
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(if (selected) 3.dp else 1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        AacImage(listOf(image.copy(scale = 1f, offsetX = 0f, offsetY = 0f)), Modifier.size(48.dp))
                        Text("${index + 1}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageControls(draft: ContentDraft, vm: EditViewModel, enabled: Boolean) {
    val image = draft.selectedImage ?: return
    fun change(scale: Float = image.scale, x: Float = image.offsetX, y: Float = image.offsetY) =
        vm.updateSelectedImage { it.copy(scale = scale, offsetX = x, offsetY = y) }
    ValueSlider("Kuvan suurennus", image.scale, .25f..5f, enabled) { change(scale = it) }
    ValueSlider("Vaakakohdistus", image.offsetX, -1f..1f, enabled) { change(x = it) }
    ValueSlider("Pystykohdistus", image.offsetY, -1f..1f, enabled) { change(y = it) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EditButton("Pienennä", Icons.Default.Remove, enabled, Modifier.weight(1f)) { change(scale = (image.scale - .1f).coerceAtLeast(.25f)) }
            EditButton("Suurenna", Icons.Default.Add, enabled, Modifier.weight(1f)) { change(scale = (image.scale + .1f).coerceAtMost(5f)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EditButton("Vasen", Icons.Default.ChevronLeft, enabled, Modifier.weight(1f)) { change(x = (image.offsetX - .1f).coerceAtLeast(-1f)) }
            EditButton("Oikea", Icons.Default.ChevronRight, enabled, Modifier.weight(1f)) { change(x = (image.offsetX + .1f).coerceAtMost(1f)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EditButton("Ylös", Icons.Default.KeyboardArrowUp, enabled, Modifier.weight(1f)) { change(y = (image.offsetY - .1f).coerceAtLeast(-1f)) }
            EditButton("Alas", Icons.Default.KeyboardArrowDown, enabled, Modifier.weight(1f)) { change(y = (image.offsetY + .1f).coerceAtMost(1f)) }
        }
        EditButton("Nollaa kohdistus", Icons.Default.Replay, enabled, Modifier.fillMaxWidth(), vm::resetImageTransform)
    }
}

@Composable
private fun ValueSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, change: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.2f".format(value)}", Modifier.padding(horizontal = 24.dp))
        Slider(value.coerceIn(range.start, range.endInclusive), change,
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).systemGestureExclusion()
                .heightIn(min = 48.dp).semantics { contentDescription = label },
            enabled = enabled, valueRange = range)
    }
}

private val palette = listOf(
    "Valkoinen" to "#FFFFFF", "Musta" to "#000000",
    "Keltainen" to "#FFF3CD", "Sininen" to "#B3D9FF",
    "Vihreä" to "#C8E6C9", "Punainen" to "#FFCDD2",
    "Violetti" to "#E1BEE7", "Oranssi" to "#FFCC80",
)

private val strongBorderColors = listOf(
    "Kullankeltainen" to "#9A6700", "Tumma sininen" to "#1565C0",
    "Tumma vihreä" to "#2E7D32", "Tumma punainen" to "#C62828",
    "Tumma violetti" to "#6A1B9A", "Tumma oranssi" to "#A84400",
)

@Composable
internal fun ColorPalette(label: String, value: Int, enabled: Boolean, border: Boolean = false, choose: (Int) -> Unit) {
    Text(label, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
    FlowRow(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val options = if (border) strongBorderColors + palette else palette
        val swatches = options.map { (name, hex) -> name to checkNotNull(parseColorOrNull(hex)) }
        val currentSwatch = if (swatches.none { (_, color) -> color == value }) listOf("Nykyinen väri" to value) else emptyList()
        (currentSwatch + swatches).forEach { (name, color) ->
            Button({ choose(color) }, Modifier.heightIn(min = 48.dp).semantics { selected = value == color },
                enabled = enabled, colors = ButtonDefaults.buttonColors(containerColor = Color(color),
                    contentColor = contrastingColor(Color(color), Color.Black))) {
                Text(if (value == color) "✓ $name" else name)
            }
        }
    }
}

private fun timestamp(ms: Long): String = "%d:%02d.%01d".format(ms / 60_000, ms / 1000 % 60, ms / 100 % 10)
