package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun EditScreen(state: EditUiState, vm: EditViewModel, onExit: () -> Unit, onSettings: () -> Unit) {
    var add by remember { mutableStateOf(false) }
    var move by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf(false) }
    var libraryImage by remember { mutableStateOf<String?>(null) }
    var corePicker by remember { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scroll = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var reorder by remember { mutableStateOf<ReorderHit?>(null) }
    var reorderPosition by remember { mutableStateOf(Offset.Zero) }
    var reorderOffset by remember { mutableStateOf(Offset.Zero) }
    var reorderTarget by remember { mutableStateOf<ReorderHit?>(null) }
    var orderedSelection by remember(state.currentFolderId, state.arranging) { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var x by rememberSaveable { mutableFloatStateOf(0f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    BackHandler {
        if (state.moveDestinationId != null) vm.cancelMoveSelection()
        else if (add) add = false
        else if (library) library = false
        else if (state.arranging) vm.toggleArranging()
        else if (state.selectionMode || state.deleting) vm.clearSelection()
        else if (state.canGoBack) vm.goBack()
        else vm.exit(onExit)
    }
    val viewConfiguration = LocalViewConfiguration.current
    val editConfiguration = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            override val longPressTimeoutMillis = maxOf(550L, viewConfiguration.longPressTimeoutMillis)
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides editConfiguration) {
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Text("Muokkaustila", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            EditButton("Poistu muokkaustilasta", Icons.Default.Lock, !state.busy) { vm.exit(onExit) }
            EditButton("Kumoa (${state.undoCount})", Icons.AutoMirrored.Filled.Undo,
                state.undoCount > 0 && !state.busy, onClick = vm::undoLastChange)
            EditButton("Asetukset", Icons.Default.Settings, !state.busy, onClick = onSettings)
            EditButton(if (state.arranging) "Valmis järjestely" else "Järjestä", Icons.Default.SwapVert,
                !state.busy, onClick = vm::toggleArranging)
            EditButton(if (state.deleting) "Lopeta poistotila" else "Poista", Icons.Default.Delete,
                !state.busy, onClick = vm::toggleDeleting)
            if (state.coreWords.isNotEmpty() && !state.deleting && !state.arranging) FilledTonalIconButton({ corePicker = true },
                Modifier.size(56.dp), enabled = !state.busy) { Icon(Icons.Default.Star, "Muokkaa ydinsanoja") }
        }
        Text(state.currentFolder?.folder?.title ?: "Ladataan kansiota", Modifier.padding(12.dp),
            style = MaterialTheme.typography.titleLarge)
        if (!state.deleting && !state.arranging && state.currentFolder?.folder?.pageType == "VSD") EditButton(
            "Muokkaa tilannekuvaa ja alueita", Icons.Default.Edit, !state.busy,
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        ) { vm.editFolder(state.currentFolderId) }
        Text(if (state.arranging) "Raahaa kahvasta tai pidä kohdetta hetki paikallaan. Voit myös valita kohteen ja käyttää alareunan nuolia. Kansiot ja kortit pysyvät omissa ryhmissään."
            else if (state.deleting) "Valitse poistettavat kohteet napauttamalla."
            else "Avaa kansio painamalla. Muokkaa tuplapainalluksella. Valitse muokattavat kortit pitkällä painalluksella.",
            Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        state.errorMessage?.takeIf { state.moveDestinationId == null }?.let { message ->
            Text(message, Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error)
        }
        Row(Modifier.weight(1f).fillMaxWidth()) {
        if (state.settings.navBarPosition == NavBarPosition.LEFT) EditNavigationRail(state, vm)
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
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
            val layout = AacGridLayout(state.settings, landscape, maxWidth)
            val cards = state.cards.filterNot { it.card.isCoreWord }
            var gridOrigin by remember { mutableStateOf(Offset.Zero) }
            val gridSize = remember { mutableStateOf(IntSize.Zero) }
            fun hitAt(position: Offset): ReorderHit? = scroll.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                Rect(item.offset.x.toFloat(), item.offset.y.toFloat(),
                    (item.offset.x + item.size.width).toFloat(), (item.offset.y + item.size.height).toFloat()).contains(position)
            }?.let { item ->
                val key = item.key as? String ?: return@let null
                val bounds = Rect(item.offset.x.toFloat(), item.offset.y.toFloat(),
                    (item.offset.x + item.size.width).toFloat(), (item.offset.y + item.size.height).toFloat())
                ReorderHit(key.substringAfter(':').toLong(), key.startsWith("folder:"), bounds,
                    position.x >= bounds.right - with(density) { 48.dp.toPx() } &&
                        position.y < bounds.top + with(density) { 48.dp.toPx() })
            }
            fun updateReorderTarget() {
                reorderTarget = hitAt(reorderPosition)?.takeIf { it.folder == reorder?.folder }
            }
            LaunchedEffect(reorder, landscape) {
                if (reorder == null) return@LaunchedEffect
                val edge = with(density) { 56.dp.toPx() }
                var previous = withFrameNanos { it }
                while (true) {
                    val now = withFrameNanos { it }
                    val elapsed = ((now - previous) / 1_000_000_000f).coerceAtMost(.05f)
                    previous = now
                    val position = if (landscape) reorderPosition.x else reorderPosition.y
                    val extent = if (landscape) gridSize.value.width else gridSize.value.height
                    val speed = when {
                        position < edge -> -((edge - position) / edge).coerceIn(0f, 1f)
                        position > extent - edge -> ((position - extent + edge) / edge).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    if (speed != 0f) {
                        scroll.scrollBy(speed * with(density) { 650.dp.toPx() } * elapsed)
                        updateReorderTarget()
                    }
                }
            }
            val content: LazyGridScope.() -> Unit = {
                items(state.folders, key = { row -> "folder:${row.folder.id}" }) { folder ->
                    val id = folder.folder.id
                    ReorderTile(state.arranging, orderedSelection == (id to true),
                        reorder?.let { it.id == id && it.folder } == true,
                        reorderTarget?.let { it.id == id && it.folder } == true, folder.folder.title,
                        { orderedSelection = id to true },
                        layout.tileModifier()) {
                        FolderTile(folder, editActivation(vm) {
                            if (state.arranging) orderedSelection = id to true
                            else if (state.selectionMode || state.deleting) vm.selectFolder(id) else vm.openFolder(id)
                        }, 0, Modifier.fillMaxSize(),
                            if (state.arranging) null else TileEditActions({ vm.editFolder(id) }, { vm.selectFolder(id) },
                                id in state.selectedFolders, deleting = state.deleting),
                            shortenLabel = state.settings.shortenLongTileLabels)
                    }
                }
                items(cards, key = { row -> "card:${row.card.id}" }) { card ->
                    val id = card.card.id
                    ReorderTile(state.arranging, orderedSelection == (id to false),
                        reorder?.let { it.id == id && !it.folder } == true,
                        reorderTarget?.let { it.id == id && !it.folder } == true, card.card.label,
                        { orderedSelection = id to false },
                        layout.tileModifier()) {
                        PictureCardTile(card, editActivation(vm) {
                            if (state.arranging) orderedSelection = id to false
                            else if (state.selectionMode || state.deleting) vm.selectCard(id)
                        }, 0, Modifier.fillMaxSize(),
                            editActions = if (state.arranging) null else TileEditActions({ vm.editCards(listOf(id)) }, { vm.selectCard(id) },
                                id in state.selectedCards, deleting = state.deleting),
                            shortenLabel = state.settings.shortenLongTileLabels)
                    }
                }
            }
            val gridModifier = Modifier.testTag("edit-grid").onGloballyPositioned {
                gridOrigin = it.positionInRoot(); gridSize.value = it.size
            }.pointerInput(state.arranging, state.currentFolderId, landscape, state.busy) {
                if (!state.arranging || state.busy) return@pointerInput
                detectReordering(::hitAt, { hit, position ->
                    reorder = hit; reorderPosition = position; reorderOffset = position - hit.bounds.topLeft
                    orderedSelection = hit.id to hit.folder
                    reorderTarget = hit
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }, { position -> reorderPosition = position; updateReorderTarget() }, {
                    val from = reorder
                    val target = reorderTarget
                    if (from != null && target != null) vm.reorderContent(from.id, target.id, from.folder)
                    reorder = null; reorderTarget = null
                }, { reorder = null; reorderTarget = null })
            }
            val arrows: @Composable () -> Unit = {
                IconButton({ scope.launch { scroll.animateScrollToItem(
                    (scroll.firstVisibleItemIndex - layout.columns).coerceAtLeast(0)) } },
                    Modifier.size(52.dp), enabled = scroll.canScrollBackward) {
                    Icon(if (landscape) Icons.Default.ChevronLeft else Icons.Default.KeyboardArrowUp, "Selaa taaksepäin")
                }
                IconButton({ scope.launch { scroll.animateScrollToItem(
                    (scroll.firstVisibleItemIndex + layout.columns).coerceAtMost((state.folders.size + cards.size - 1).coerceAtLeast(0))) } },
                    Modifier.size(52.dp), enabled = scroll.canScrollForward) {
                    Icon(if (landscape) Icons.Default.ChevronRight else Icons.Default.KeyboardArrowDown, "Selaa eteenpäin")
                }
            }
            Column(Modifier.fillMaxSize()) {
                if (landscape) Row(Modifier.weight(1f).fillMaxWidth()) {
                    LazyHorizontalGrid(GridCells.Fixed(1), gridModifier.weight(1f).fillMaxHeight(), state = scroll,
                        contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        content = content)
                    if (state.settings.showGridScrollArrows) Column { arrows() }
                } else LazyVerticalGrid(GridCells.Fixed(layout.columns), gridModifier.weight(1f).fillMaxWidth(), state = scroll,
                    contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
                if (!landscape && state.settings.showGridScrollArrows) Row { arrows() }
            }
            reorder?.let { item ->
                val offset = reorderPosition - reorderOffset + gridOrigin
                var boxOrigin by remember { mutableStateOf(Offset.Zero) }
                Box(Modifier.fillMaxSize().onGloballyPositioned { boxOrigin = it.positionInRoot() }) {
                    Box(Modifier.offset { IntOffset((offset.x - boxOrigin.x).roundToInt(), (offset.y - boxOrigin.y).roundToInt()) }
                        .size(with(density) { item.bounds.width.toDp() }, with(density) { item.bounds.height.toDp() })
                        .graphicsLayer { scaleX = 1.04f; scaleY = 1.04f }
                        .shadow(8.dp, MaterialTheme.shapes.medium)
                        .border(4.dp, Color(0xFF0D2B52), MaterialTheme.shapes.medium).clearAndSetSemantics { }) {
                        val activation = AacActivation({ false }, {}, {}, {})
                        if (item.folder) state.folders.firstOrNull { it.folder.id == item.id }?.let {
                            FolderTile(it, activation, 0, Modifier.fillMaxSize(),
                                shortenLabel = state.settings.shortenLongTileLabels)
                        } else cards.firstOrNull { it.card.id == item.id }?.let {
                            PictureCardTile(it, activation, 0, Modifier.fillMaxSize(),
                                shortenLabel = state.settings.shortenLongTileLabels)
                        }
                    }
                }
            }
            if (state.loading || state.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
            if (!state.deleting && !state.arranging) FloatingActionButton(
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
            ) { Icon(Icons.Default.Add, "Lisää sisältöä", Modifier.size(EditCornerIconSize)) }
            if (!state.deleting && !state.arranging && state.canGoBack) FloatingActionButton(vm::goBack, Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Takaisin edelliseen kansioon", Modifier.size(EditCornerIconSize))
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
        if (state.settings.navBarPosition == NavBarPosition.RIGHT) EditNavigationRail(state, vm)
        }
        if (state.arranging) Surface(tonalElevation = 4.dp) {
            val selected = orderedSelection
            val ids = if (selected?.second == true) state.folders.map { it.folder.id }
                else state.cards.filterNot { it.card.isCoreWord }.map { it.card.id }
            val index = ids.indexOf(selected?.first)
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (index < 0) "Valitse siirrettävä kohde" else "Valittu kohde: ${index + 1} / ${ids.size}",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OrderButtons(index, ids.size, !state.busy && selected != null) { delta ->
                    if (selected != null && index >= 0) vm.reorderContent(selected.first, ids[index + delta], selected.second)
                }
            }
        }
        if (state.deleting) Surface(tonalElevation = 4.dp) {
            val count = state.selectedCards.size + state.selectedFolders.size
            FlowRow(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = vm::deleteSelected, enabled = !state.busy && count > 0,
                    modifier = Modifier.heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8B0000), contentColor = Color.White)) {
                    Icon(Icons.Default.Delete, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Poista valitut ($count)", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                EditButton("Peruuta", Icons.Default.Close, !state.busy, onClick = vm::clearSelection)
            }
        }
        if (state.selectionMode) Surface(tonalElevation = 4.dp) {
            FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.selectedCards.size >= 2) EditButton("Muokkaa valittuja", Icons.Default.Edit, !state.busy) {
                    vm.editCards(state.cards.filter { it.card.id in state.selectedCards }.map { it.card.id })
                }
                EditButton("Siirrä...", Icons.AutoMirrored.Filled.DriveFileMove, state.canChooseMoveDestination,
                    onClick = vm::beginMoveSelection)
                EditButton("Lopeta valinta", Icons.Default.Close, !state.busy, onClick = vm::clearSelection)
            }
        }
    }
        state.moveDestinationId?.let { destinationId ->
            MoveDestinationDialog(state, destinationId, vm::browseMoveDestination, vm::confirmMoveSelection,
                vm::cancelMoveSelection)
        }
    }
    if (add) AlertDialog(onDismissRequest = { add = false },
        title = { Text("Lisää kansioon: ${state.currentFolder?.folder?.title.orEmpty()}") },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Lisää kuvasta", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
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
                Spacer(Modifier.height(4.dp))
                HorizontalDivider()
                Text("Luo uusi kohde", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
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
    if (corePicker) AlertDialog(onDismissRequest = { corePicker = false }, title = { Text("Muokkaa ydinsanaa") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.coreWords.forEach { card ->
                    EditButton(card.card.label, Icons.Default.Edit, !state.busy, Modifier.fillMaxWidth()) {
                        corePicker = false; vm.editCards(listOf(card.card.id))
                    }
                }
            }
        }, confirmButton = { TextButton({ corePicker = false }, Modifier.heightIn(min = 48.dp)) { Text("Sulje") } })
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

private val EditCornerIconSize = 32.dp

@Composable
private fun OrderButtons(index: Int, count: Int, enabled: Boolean, move: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton({ move(-1) }, Modifier.size(52.dp), enabled = enabled && index > 0) {
            Icon(Icons.Default.ChevronLeft, "Siirrä valittua taaksepäin")
        }
        FilledTonalIconButton({ move(1) }, Modifier.size(52.dp), enabled = enabled && index >= 0 && index < count - 1) {
            Icon(Icons.Default.ChevronRight, "Siirrä valittua eteenpäin")
        }
    }
}

@Composable
private fun EditNavigationRail(state: EditUiState, vm: EditViewModel) {
    Surface(tonalElevation = 2.dp) {
        Column(Modifier.width(AacNavigationRailWidth).fillMaxHeight().verticalScroll(rememberScrollState()).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EditButton("Koti", Icons.Default.Home, !state.busy && !state.deleting, Modifier.fillMaxWidth(), vm::goHome)
            Text("Ydinsanat", style = MaterialTheme.typography.labelLarge)
            state.coreWords.take(6).forEach { card ->
                val id = card.card.id
                PictureCardTile(card, editActivation(vm) {
                    if (state.deleting) vm.selectCard(id) else if (!state.arranging) vm.editCards(listOf(id))
                }, 0, Modifier.fillMaxWidth().height(96.dp), compact = true,
                    editActions = if (state.deleting) TileEditActions({}, { vm.selectCard(id) },
                        id in state.selectedCards, deleting = true) else null)
            }
        }
    }
}

@Composable
private fun ReorderTile(arranging: Boolean, selected: Boolean, dragging: Boolean, target: Boolean,
    label: String, select: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    Box(modifier.graphicsLayer { alpha = if (dragging) .35f else 1f }
        .then(if (target || arranging && selected) Modifier.border(
            if (target) 4.dp else 2.dp, Color(0xFF0D2B52), MaterialTheme.shapes.medium) else Modifier)) {
        Box(Modifier.fillMaxSize()) { content() }
        // Compact visual handle; the grid's 48 dp top-end hit zone starts the drag immediately.
        if (arranging) Surface(color = Color(0xFF0D2B52), contentColor = Color.White,
            shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, Color(0xFFFF9500)),
            modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(28.dp)
                .semantics { contentDescription = "Raahauskahva: $label"; onClick("Valitse siirrettäväksi") { select(); true } }) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.DragIndicator, null, Modifier.size(22.dp)) }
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
