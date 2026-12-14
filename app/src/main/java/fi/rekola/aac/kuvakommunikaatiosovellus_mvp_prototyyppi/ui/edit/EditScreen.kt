package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import kotlin.math.roundToInt

@Composable
fun EditScreen(state: EditUiState, vm: EditViewModel, onExit: () -> Unit, onSettings: () -> Unit) {
    var add by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf(false) }
    var libraryImage by remember { mutableStateOf<String?>(null) }
    var dragged by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var dragPosition by remember { mutableStateOf(Offset.Zero) }
    var dragStart by remember { mutableStateOf(Offset.Zero) }
    var trashBounds by remember { mutableStateOf<Rect?>(null) }
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val overTrash = dragged != null && (dragPosition - dragStart).getDistance() > touchSlop &&
        trashBounds?.contains(dragPosition) == true
    fun dragActions(id: Long, folder: Boolean, origin: Offset) = TileDragActions(
        start = { if (!state.busy) {
            dragged = id to folder; dragPosition = origin + it; dragStart = dragPosition
        } },
        move = { dragPosition = origin + it },
        end = {
            if (dragged != null) {
                if ((dragPosition - dragStart).getDistance() > touchSlop &&
                    trashBounds?.contains(dragPosition) == true) vm.dropOnTrash(id, folder)
                else if (folder) vm.selectFolder(id) else vm.selectCard(id)
            }
            dragged = null
        },
        cancel = { dragged = null },
    )
    var x by rememberSaveable { mutableFloatStateOf(0f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    BackHandler {
        if (add) add = false
        else if (library) library = false
        else if (state.arranging) vm.toggleArranging()
        else if (state.selectionMode) vm.clearSelection()
        else if (state.canGoBack) vm.goBack()
        else vm.exit(onExit)
    }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Text("Muokkaustila", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditButton("Poistu muokkaustilasta", Icons.Default.Lock, !state.busy) { vm.exit(onExit) }
            EditButton("Kumoa (${state.undoCount})", Icons.AutoMirrored.Filled.Undo,
                state.undoCount > 0 && !state.busy, onClick = vm::undoDeletion)
            EditButton("Asetukset", Icons.Default.Settings, !state.busy, onClick = onSettings)
            EditButton(if (state.arranging) "Valmis järjestely" else "Järjestä", Icons.Default.SwapVert,
                !state.busy, onClick = vm::toggleArranging)
        }
        Text(state.currentFolder?.folder?.title ?: "Ladataan kansiota", Modifier.padding(12.dp),
            style = MaterialTheme.typography.titleLarge)
        if (state.currentFolder?.folder?.pageType == "VSD") EditButton(
            "Muokkaa tilannekuvaa ja alueita", Icons.Default.Edit, !state.busy,
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) { vm.editFolder(state.currentFolderId) }
        Text(if (state.arranging) "Siirrä painikkeilla. Kansiot ja kortit järjestetään omissa ryhmissään."
            else "Avaa kansio painamalla. Muokkaa tuplapainalluksella. Valitse pitkällä painalluksella tai raahaa roskakoriin.",
            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        state.errorMessage?.let { message ->
            Text(message, Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val maxX = constraints.maxWidth.toFloat()
            val maxY = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val margin = with(density) { 80.dp.toPx() }
            val step = with(density) { 48.dp.toPx() }
            val horizontalLimit = (maxX - margin).coerceAtLeast(0f)
            val verticalLimit = (maxY - margin).coerceAtLeast(0f)
            LaunchedEffect(horizontalLimit, verticalLimit) {
                x = x.coerceIn(0f, horizontalLimit)
                y = y.coerceIn(-verticalLimit, 0f)
            }
            LazyVerticalGrid(GridCells.Adaptive(128.dp), Modifier.fillMaxSize().testTag("edit-grid"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(state.folders, key = { _, row -> "folder:${row.folder.id}" }) { index, folder ->
                    val id = folder.folder.id
                    var origin by remember { mutableStateOf(Offset.Zero) }
                    Column {
                        FolderTile(folder, editActivation(vm) {
                            if (state.selectionMode) vm.selectFolder(id) else vm.openFolder(id)
                        }, 0, Modifier.height(190.dp).onGloballyPositioned { origin = it.positionInRoot() },
                            TileEditActions({ vm.editFolder(id) }, { vm.selectFolder(id) },
                                id in state.selectedFolders || dragged == (id to true),
                                dragActions(id, true, origin)))
                        if (state.arranging) OrderButtons(folder.folder.title, index, state.folders.size, !state.busy) {
                            vm.moveContent(id, true, it)
                        }
                    }
                }
                itemsIndexed(state.cards, key = { _, row -> "card:${row.card.id}" }) { index, card ->
                    val id = card.card.id
                    var origin by remember { mutableStateOf(Offset.Zero) }
                    Column {
                        PictureCardTile(card, editActivation(vm) { if (state.selectionMode) vm.selectCard(id) },
                            0, Modifier.height(190.dp).onGloballyPositioned { origin = it.positionInRoot() },
                            editActions = TileEditActions({ vm.editCards(listOf(id)) }, { vm.selectCard(id) },
                                id in state.selectedCards || dragged == (id to false),
                                dragActions(id, false, origin)))
                        if (state.arranging) OrderButtons(card.card.label, index, state.cards.size, !state.busy) {
                            vm.moveContent(id, false, it)
                        }
                    }
                }
            }
            if (state.loading || state.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
            if (dragged == null) FloatingActionButton(
                onClick = { if (!state.busy && !state.loading) add = true },
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                    .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction("Siirrä lisää-painiketta") { move = true; true })
                    }
                    .pointerInput(maxX, maxY) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var held = true
                            withTimeoutOrNull(1100L) {
                                waitForUpOrCancellation()
                                held = false
                            }
                            if (held && currentEvent.changes.any { it.id == down.id && it.pressed }) {
                                drag(down.id) { change ->
                                    val delta = change.position - change.previousPosition
                                    x = (x + delta.x).coerceIn(0f, (maxX - 80.dp.toPx()).coerceAtLeast(0f))
                                    y = (y + delta.y).coerceIn(-(maxY - 80.dp.toPx()).coerceAtLeast(0f), 0f)
                                    change.consume()
                                }
                            }
                        }
                    },
            ) { Icon(Icons.Default.Add, "Lisää sisältöä") }
            if (dragged == null && state.canGoBack) FloatingActionButton(vm::goBack, Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Takaisin edelliseen kansioon", Modifier.size(32.dp))
            }
            if (dragged != null) Surface(
                color = if (overTrash) Color(0xFF8B0000) else Color(0xFFFFDAD6),
                contentColor = if (overTrash) Color.White else Color(0xFF410002),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(min = 88.dp)
                    .onGloballyPositioned { trashBounds = it.boundsInRoot() }
                    .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "Roskakori" },
            ) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.Delete, null, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(if (overTrash) "Nosta sormi ja poista. Voit kumota poiston." else "Raahaa tähän ja poista.")
                }
            }
            if (move) AlertDialog(onDismissRequest = { move = false }, title = { Text("Siirrä lisää-painiketta") },
                text = {
                    Column {
                        Text("Voit siirtää painiketta myös pitämällä sitä painettuna yli sekunnin ja raahaamalla.")
                        EditButton("Vasen", Icons.Default.ChevronLeft) { x = (x - step).coerceAtLeast(0f) }
                        EditButton("Oikea", Icons.Default.ChevronRight) { x = (x + step).coerceAtMost(horizontalLimit) }
                        EditButton("Ylös", Icons.Default.KeyboardArrowUp) { y = (y - step).coerceAtLeast(-verticalLimit) }
                        EditButton("Alas", Icons.Default.KeyboardArrowDown) { y = (y + step).coerceAtMost(0f) }
                    }
                }, confirmButton = { TextButton({ move = false }, Modifier.heightIn(min = 48.dp)) { Text("OK") } })
        }
        if (state.selectionMode && dragged == null) Surface(tonalElevation = 4.dp) {
            FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditButton("Poista valitut", Icons.Default.Delete,
                    !state.busy && (state.selectedCards.isNotEmpty() || state.selectedFolders.isNotEmpty()), onClick = vm::deleteSelected)
                if (state.selectedCards.size >= 2) EditButton("Muokkaa valittuja", Icons.Default.Edit, !state.busy) {
                    vm.editCards(state.cards.filter { it.card.id in state.selectedCards }.map { it.card.id })
                }
                EditButton("Lopeta valinta", Icons.Default.Close, !state.busy, onClick = vm::clearSelection)
            }
        }
    }
    if (add) AlertDialog(onDismissRequest = { add = false },
        title = { Text("Lisää kansioon: ${state.currentFolder?.folder?.title.orEmpty()}") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditButton("Kirjastosi", Icons.Default.Collections, modifier = Modifier.fillMaxWidth()) {
                    add = false; library = true
                }
                EditButton("Symbolikirjasto", Icons.Default.Category, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newContentFrom(EditorImageSource.SYMBOLS)
                }
                EditButton("Galleria", Icons.Default.PhotoLibrary, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newContentFrom(EditorImageSource.GALLERY)
                }
                EditButton("Kamera", Icons.Default.CameraAlt, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newContentFrom(EditorImageSource.CAMERA)
                }
                EditButton("Uusi kuvakortti", Icons.Default.Image, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newContent(false)
                }
                EditButton("Uusi alikansio", Icons.Default.Folder, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newContent(true)
                }
                EditButton("Uusi tilannekuvasivu (VSD)", Icons.Default.Panorama, modifier = Modifier.fillMaxWidth()) {
                    add = false; vm.newVsdPage()
                }
            }
        },
        confirmButton = { TextButton({ add = false }, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
    if (library) UserImageLibraryDialog(state, vm, { library = false }) { paths ->
        library = false
        if (paths.size == 1) libraryImage = paths.single()
        else { vm.newContent(false); vm.offerImages(paths, newlyCreated = false) }
    }
    libraryImage?.let { path ->
        AlertDialog(onDismissRequest = { libraryImage = null }, title = { Text("Luo valitulla kuvalla") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(false to "Uusi kuvakortti", true to "Uusi kansio").forEach { (folder, label) ->
                        EditButton(label, if (folder) Icons.Default.Folder else Icons.Default.Image) {
                            libraryImage = null
                            vm.newContent(folder)
                            vm.addImages(listOf(path), newlyCreated = false)
                        }
                    }
                }
            }, confirmButton = { TextButton({ libraryImage = null }, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
    }
}

@Composable
private fun OrderButtons(label: String, index: Int, count: Int, enabled: Boolean, move: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        FilledTonalIconButton({ move(-1) }, Modifier.size(52.dp), enabled = enabled && index > 0) {
            Icon(Icons.Default.ChevronLeft, "Siirrä taaksepäin: $label")
        }
        FilledTonalIconButton({ move(1) }, Modifier.size(52.dp), enabled = enabled && index < count - 1) {
            Icon(Icons.Default.ChevronRight, "Siirrä eteenpäin: $label")
        }
    }
}

private fun editActivation(vm: EditViewModel, action: () -> Unit) =
    AacActivation({ true }, {}, {}, { vm.activate(action) })

@Composable
internal fun EditButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val input = rememberEditorInput()
    FilledTonalButton({ input.dismiss(); onClick() }, modifier.heightIn(min = 56.dp), enabled = enabled,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Icon(icon, null, Modifier.size(24.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RecordingButton(recording: Boolean, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val input = rememberEditorInput()
    Button({ input.dismiss(); onClick() }, modifier.heightIn(min = 56.dp), enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (recording) Color(0xFFC62828) else Color(0xFF1B7A3D),
            contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, null, Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(if (recording) "Pysäytä nauhoitus" else "Nauhoita oma ääni", textAlign = TextAlign.Center)
    }
}
