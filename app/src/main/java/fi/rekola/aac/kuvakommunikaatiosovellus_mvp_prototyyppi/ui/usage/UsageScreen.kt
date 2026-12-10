package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import android.content.res.Configuration
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    state: UsageUiState,
    viewModel: UsageViewModel,
    onRequestEdit: () -> Unit,
    onEditSwipe: () -> Unit = onRequestEdit,
) {
    var categories by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var lastExitPress by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.currentFolderId, categories) { lastExitPress = null }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    BackHandler(!categories) {
        if (state.canGoBack) {
            lastExitPress = null
            viewModel.goBack()
        } else {
            val now = SystemClock.elapsedRealtime()
            if (lastExitPress?.let { now - it in 0..2000 } == true) {
                context.findActivity()?.finish()
            } else {
                lastExitPress = now
                Toast.makeText(context, "Paina uudelleen poistuaksesi", Toast.LENGTH_SHORT).show()
            }
        }
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.resetInput() }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().threeFingerSwipe(onEditSwipe)) {
            if (!landscape || !state.settings.showMessageBar) Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.currentFolder?.folder?.title ?: "Kuvaviestit",
                    Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
                AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock, onClick = onRequestEdit)
            }
            if (state.settings.showMessageBar) MessageBar(state, viewModel, onRequestEdit.takeIf { landscape })
            val notice = state.errorMessage ?: state.audioState.errorMessage
                ?: if (state.audioState.isTtsReady && !state.audioState.finnishVoiceAvailable)
                    "Suomenkielinen puheääni puuttuu. Asenna se laitteen asetuksista." else null
            if (notice != null) Text(
                notice, Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
            if (state.settings.navBarPosition == NavBarPosition.TOP)
                NavigationBar(state, viewModel, false) { categories = true }
            Row(Modifier.weight(1f)) {
                if (state.settings.navBarPosition == NavBarPosition.LEFT)
                    NavigationBar(state, viewModel, true) { categories = true }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize()) {
                        CommunicationGrid(state, viewModel, landscape, Modifier.weight(1f))
                        if (state.settings.wordSupportMode == WordSupportMode.INFLECTIONS &&
                            state.supportedCard != null && state.wordForms.inflections.isNotEmpty()
                        ) {
                            WordFormsRow(state, viewModel)
                        } else if (state.settings.wordSupportMode == WordSupportMode.SYLLABLES &&
                            state.settings.enlargeSpeed == EnlargeSpeed.OFF && state.wordForms.syllables.isNotBlank()
                        ) {
                            Text("Tavutus: ${state.wordForms.syllables}", Modifier.padding(8.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (state.isLoading) CircularProgressIndicator(Modifier.align(Alignment.Center)
                        .semantics { contentDescription = "Ladataan kuvia" })
                    state.enlargedCard?.let { card ->
                        // Visuaalinen palaute ei peitä ruudukon kosketuksia eikä siirrä apuvälineen kohdistusta.
                        Box(
                            Modifier.align(Alignment.Center).widthIn(max = 280.dp).fillMaxWidth(.65f)
                                .shadow(12.dp, MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
                                .clearAndSetSemantics { },
                        ) {
                            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                AacImage(card.images, Modifier.heightIn(max = 160.dp))
                                Text(
                                    if (state.settings.wordSupportMode == WordSupportMode.SYLLABLES)
                                        state.wordForms.syllables.ifBlank { card.card.label } else card.card.label,
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                            }
                        }
                    }
                }
                if (state.settings.navBarPosition == NavBarPosition.RIGHT)
                    NavigationBar(state, viewModel, true) { categories = true }
            }
            if (state.settings.navBarPosition == NavBarPosition.BOTTOM)
                NavigationBar(state, viewModel, false) { categories = true }
        }
    }
    if (categories) ModalBottomSheet(onDismissRequest = { categories = false }) {
        Text("Valitse kansio", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(128.dp), modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.allFolders, key = { it.folder.id }) { folder ->
                FolderTile(folder, folderActivation(viewModel, folder) { categories = false },
                    state.settings.minPressDurationMs, Modifier.height(190.dp))
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun WordFormsRow(state: UsageUiState, vm: UsageViewModel) {
    val source = state.supportedCard ?: return
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (state.settings.showGridScrollArrows) AacIconButton(
            "Selaa sanamuotoja vasemmalle", Icons.Default.ChevronLeft, scroll.canScrollBackward,
        ) { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } }
        Row(Modifier.weight(1f).horizontalScroll(scroll).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.wordForms.inflections.forEach { form ->
                PictureCardTile(
                    source.copy(card = source.card.copy(label = form)),
                    AacActivation(vm::beginPress, vm::cancelPress,
                        { vm.releaseWordForm(it, form) }, { vm.accessibleWordForm(form) },
                        { vm.releaseWordForm(it, form, held = true) }),
                    state.settings.minPressDurationMs,
                    Modifier.widthIn(min = 96.dp, max = 180.dp).heightIn(min = 48.dp),
                    showImage = false, compact = true,
                )
            }
        }
        if (state.settings.showGridScrollArrows) AacIconButton(
            "Selaa sanamuotoja oikealle", Icons.Default.ChevronRight, scroll.canScrollForward,
        ) { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } }
    }
}

private fun cardActivation(vm: UsageViewModel, card: CardWithImages) =
    AacActivation(vm::beginPress, vm::cancelPress, { vm.releaseCard(it, card) }, { vm.accessibleCard(card) },
        { vm.releaseCard(it, card, held = true) })

private fun folderActivation(vm: UsageViewModel, folder: FolderWithImages, after: () -> Unit = {}) =
    AacActivation(vm::beginPress, vm::cancelPress, {
        if (vm.releaseFolder(it, folder)) after()
    }, {
        if (vm.accessibleFolder(folder)) after()
    }, {
        if (vm.releaseFolder(it, folder, held = true)) after()
    })

@Composable
private fun CommunicationGrid(
    state: UsageUiState, vm: UsageViewModel, landscape: Boolean, modifier: Modifier,
) {
    key(state.currentFolderId, landscape) {
        val scroll = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val requestedColumns = if (landscape) state.settings.landscapeColumns else state.settings.portraitColumns
            val count = requestedColumns.coerceAtMost(((maxWidth.value - 16) / 80).toInt().coerceAtLeast(1))
            val width = ((maxWidth - 16.dp) / count - 8.dp).coerceAtLeast(72.dp)
            val arrows: @Composable () -> Unit = {
                AacIconButton(
                    if (landscape) "Selaa kuvia vasemmalle" else "Selaa kuvia ylöspäin",
                    if (landscape) Icons.Default.ChevronLeft else Icons.Default.KeyboardArrowUp,
                    scroll.canScrollBackward,
                ) { scope.launch { scroll.animateScrollToItem(
                    (scroll.firstVisibleItemIndex - if (landscape) count else count * 2).coerceAtLeast(0),
                ) } }
                AacIconButton(
                    if (landscape) "Selaa kuvia oikealle" else "Selaa kuvia alaspäin",
                    if (landscape) Icons.Default.ChevronRight else Icons.Default.KeyboardArrowDown,
                    scroll.canScrollForward,
                ) { scope.launch { scroll.animateScrollToItem(
                    (scroll.firstVisibleItemIndex + if (landscape) count else count * 2)
                        .coerceAtMost((state.folders.size + state.cards.size - 1).coerceAtLeast(0)),
                ) } }
            }
            Column(Modifier.fillMaxSize()) {
                val content: LazyGridScope.() -> Unit = {
                    items(state.folders, key = { "folder:${it.folder.id}" }) { folder ->
                        FolderTile(folder, folderActivation(vm, folder), state.settings.minPressDurationMs,
                            if (landscape) Modifier.width(width).fillMaxHeight()
                            else Modifier.fillMaxWidth().heightIn(min = 144.dp).aspectRatio(.72f))
                    }
                    items(state.cards, key = { "card:${it.card.id}" }) { card ->
                        PictureCardTile(card, cardActivation(vm, card), state.settings.minPressDurationMs,
                            if (landscape) Modifier.width(width).fillMaxHeight()
                            else Modifier.fillMaxWidth().heightIn(min = 144.dp).aspectRatio(.72f))
                    }
                }
                if (landscape) Row(Modifier.weight(1f).fillMaxWidth()) {
                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(1), state = scroll, modifier = Modifier.weight(1f).fillMaxHeight(),
                        contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                    if (state.settings.showGridScrollArrows) Column(
                        Modifier.fillMaxHeight(), verticalArrangement = Arrangement.Center,
                    ) { arrows() }
                } else LazyVerticalGrid(
                    columns = GridCells.Fixed(count), state = scroll, modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = content,
                )
                if (!state.isLoading && state.folders.isEmpty() && state.cards.isEmpty()) {
                    Text("Tässä kansiossa ei ole vielä kuvia.", Modifier.padding(12.dp))
                }
                if (state.settings.showGridScrollArrows && !landscape) Row(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center,
                ) { arrows() }
            }
            if (state.canGoBack) FloatingActionButton(
                onClick = vm::goBack,
                modifier = Modifier.align(Alignment.BottomEnd).padding(
                    end = if (landscape && state.settings.showGridScrollArrows) 60.dp else 12.dp,
                    bottom = if (!landscape && state.settings.showGridScrollArrows) 68.dp else 12.dp,
                ),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Takaisin edelliseen kansioon") }
        }
    }
}

@Composable
private fun NavigationBar(state: UsageUiState, vm: UsageViewModel, vertical: Boolean, categories: () -> Unit) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Surface(tonalElevation = 2.dp) {
        BoxWithConstraints(if (vertical) Modifier.width(120.dp).fillMaxHeight() else Modifier.fillMaxWidth()) {
            val columns = ((maxWidth.value - 8) / 88).toInt().coerceIn(1, 7)
            val entryWidth = if (vertical) 104.dp else (maxWidth - 17.dp - 8.dp * (columns - 1)) / columns
            val entries: @Composable () -> Unit = {
                FilledTonalButton(onClick = vm::goHome,
                    modifier = Modifier.width(entryWidth).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(4.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Home, null)
                        Text("Koti")
                    }
                }
                FilledTonalButton(onClick = categories,
                    modifier = Modifier.width(entryWidth).heightIn(min = 48.dp),
                    contentPadding = PaddingValues(4.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Category, null)
                        Text("Kansiot")
                    }
                }
                state.coreWords.take(5).forEach { card ->
                    PictureCardTile(card, cardActivation(vm, card), state.settings.minPressDurationMs,
                        Modifier.width(entryWidth).height(if (landscape) 92.dp else 112.dp), compact = true)
                }
            }
            if (vertical) {
                val scroll = rememberScrollState()
                val scope = rememberCoroutineScope()
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (state.settings.showGridScrollArrows) AacIconButton(
                        "Selaa ydinsanoja ylöspäin", Icons.Default.KeyboardArrowUp, scroll.canScrollBackward,
                    ) { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } }
                    Column(Modifier.weight(1f).verticalScroll(scroll).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) { entries() }
                    if (state.settings.showGridScrollArrows) AacIconButton(
                        "Selaa ydinsanoja alaspäin", Icons.Default.KeyboardArrowDown, scroll.canScrollForward,
                    ) { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } }
                }
            } else FlowRow(
                Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                maxItemsInEachRow = columns,
            ) { entries() }
        }
    }
}

private fun Modifier.threeFingerSwipe(onSwipe: () -> Unit): Modifier = this.pointerInput(onSwipe) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var start: Float? = null
        var recognized = false
        do {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 3 && !recognized) {
                val y = pressed.map { it.position.y }.average().toFloat()
                if (start == null) start = y
                if (y - start > 80.dp.toPx()) {
                    recognized = true
                    onSwipe()
                }
            }
        } while (event.changes.any { it.pressed })
    }
}
