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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.NavBarPosition
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.EnlargeSpeed
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.WordSupportMode
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.ScanMethod
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.ScanCommand
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd.VsdUsageView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    state: UsageUiState,
    viewModel: UsageViewModel,
    onRequestEdit: () -> Unit,
    onEditSwipe: () -> Unit = onRequestEdit,
) {
    val categories = state.categoriesVisible
    val scanning = state.settings.scanModeEnabled && state.isReady
    val context = LocalContext.current
    var lastExitPress by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.currentFolderId, categories) { lastExitPress = null }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    BackHandler(!categories) {
        if (state.messagePresentation) {
            viewModel.cancelMessagePlayback()
        } else if (state.pendingMessage != null) {
            viewModel.dismissWordForms()
        } else if (state.canGoBack) {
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
      Box(Modifier.fillMaxSize().threeFingerSwipe(onEditSwipe)) {
        Column(Modifier.fillMaxSize()) {
            if (!landscape || !state.settings.showMessageBar) Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.currentFolder?.folder?.title ?: "Aloitussivu",
                    Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 2.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.small)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                if (!scanning) AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock, onClick = onRequestEdit)
            }
            if (state.settings.showMessageBar) MessageBar(state, viewModel, onRequestEdit.takeIf { landscape && !scanning })
            val notice = state.errorMessage ?: state.audioState.errorMessage
                ?: if (state.audioState.isTtsReady && !state.audioState.finnishVoiceAvailable)
                    "Suomenkielinen puheääni puuttuu. Asenna se laitteen asetuksista." else null
            if (notice != null) Text(
                notice, Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodySmall,
            )
            if (state.settings.navBarPosition == NavBarPosition.TOP)
                NavigationBar(state, viewModel, false) { viewModel.showCategories(true) }
            Row(Modifier.weight(1f)) {
                if (state.settings.navBarPosition == NavBarPosition.LEFT)
                    NavigationBar(state, viewModel, true) { viewModel.showCategories(true) }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize()) {
                        if (state.currentFolder?.folder?.pageType == "VSD")
                            VsdUsageView(state, viewModel, Modifier.weight(1f).fillMaxWidth())
                        else CommunicationGrid(state, viewModel, landscape, Modifier.weight(1f))
                        if (state.settings.wordSupportMode == WordSupportMode.INFLECTIONS &&
                            state.pendingMessage != null
                        ) {
                            WordFormsRow(state, viewModel)
                        } else if (state.showSyllables &&
                            state.settings.enlargeSpeed == EnlargeSpeed.OFF && state.wordForms.syllables.isNotBlank()
                        ) {
                            Text("Tavutus: ${state.wordForms.syllables}", Modifier.padding(8.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (state.isLoading) CircularProgressIndicator(Modifier.align(Alignment.Center)
                        .semantics { contentDescription = "Ladataan kuvia" })
                    if (state.canGoBack) FloatingActionButton(
                        onClick = viewModel::goBack,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(
                            end = if (landscape && state.settings.showGridScrollArrows &&
                                state.currentFolder?.folder?.pageType != "VSD") 68.dp else 12.dp,
                            bottom = if (!landscape && state.settings.showGridScrollArrows &&
                                state.currentFolder?.folder?.pageType != "VSD") 68.dp else 12.dp,
                        ).scanHighlight(state.scanKey == "back"),
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Takaisin edelliseen kansioon", Modifier.size(32.dp)) }
                    state.enlargedCard?.let { card ->
                        // Visuaalinen palaute ei peitä ruudukon kosketuksia eikä siirrä apuvälineen kohdistusta.
                        val background = Color(card.card.bgColor).copy(alpha = 1f)
                        val foreground = contrastingColor(background, Color(card.card.textColor))
                        val edge = aacBorderColors(background, Color(card.card.borderColor))
                        val shape = MaterialTheme.shapes.large
                        BoxWithConstraints(
                            Modifier.align(Alignment.Center).widthIn(max = 420.dp).fillMaxWidth(.94f)
                                .fillMaxHeight(.96f)
                                .shadow(12.dp, shape)
                                .background(background, shape)
                                .border(4.dp, edge.color, shape)
                                .clearAndSetSemantics { },
                        ) {
                            val labelMaxHeight = maxHeight * (if (state.showSyllables) .42f else .31f)
                            edge.contrastEdge?.let {
                                Box(Modifier.matchParentSize().padding(4.dp).border(1.dp, it, shape))
                            }
                            Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    val image = Modifier.size(minOf(maxWidth, maxHeight))
                                    if (state.enlargedThumbnail != null) VsdMessageThumbnail(state.enlargedThumbnail, image)
                                    else AacImage(card.images, image, tint = foreground, symbolPadding = 1.dp)
                                }
                                PassiveFeedbackText(card.card.label, state.wordForms.syllables.takeIf { state.showSyllables },
                                    Modifier.heightIn(max = labelMaxHeight).fillMaxWidth(), foreground)
                            }
                        }
                    }
                }
                if (state.settings.navBarPosition == NavBarPosition.RIGHT)
                    NavigationBar(state, viewModel, true) { viewModel.showCategories(true) }
            }
            if (state.settings.navBarPosition == NavBarPosition.BOTTOM)
                NavigationBar(state, viewModel, false) { viewModel.showCategories(true) }
            if (scanning && state.settings.scanMethod == ScanMethod.MANUAL && state.settings.scanShowManualControls)
                Spacer(Modifier.height(72.dp))
        }
        if (scanning && !categories) {
            ScanTouchLayer(viewModel, state.settings.scanMethod == ScanMethod.AUTOMATIC, Modifier.matchParentSize())
            Row(Modifier.align(Alignment.TopEnd).zIndex(2f)) {
                Surface { AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock, onClick = onRequestEdit) }
            }
            if (state.settings.scanMethod == ScanMethod.MANUAL && state.settings.scanShowManualControls)
                ScanManualControls(viewModel, Modifier.align(Alignment.BottomCenter).zIndex(2f))
        }
        if (scanning && categories) Surface(Modifier.matchParentSize().zIndex(3f)) {
            CategoryPicker(state, viewModel, onRequestEdit, Modifier.fillMaxSize())
        }
      }
    }
    if (categories && !scanning) ModalBottomSheet(onDismissRequest = { viewModel.showCategories(false) }) {
        CategoryPicker(state, viewModel, onRequestEdit, Modifier.fillMaxWidth().weight(1f, fill = false))
    }
}

@Composable
private fun PassiveFeedbackText(label: String, syllables: String?, modifier: Modifier, color: Color) {
    var overflow by remember(label, syllables) { mutableIntStateOf(0) }
    val offset = remember(label, syllables) { Animatable(0f) }
    LaunchedEffect(overflow, label, syllables) {
        offset.snapTo(0f)
        if (overflow > 0) {
            delay(300)
            offset.animateTo(overflow.toFloat(), tween(1000, easing = LinearEasing))
        }
    }
    // Measure the full text without a touch-scrolling layer: new grid selections still pass through.
    Layout(modifier = modifier.clipToBounds(), content = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, color = color)
            if (!syllables.isNullOrBlank()) Text(syllables,
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, color = color)
        }
    }) { measurables, constraints ->
        val text = measurables.single().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val height = constraints.constrainHeight(text.height)
        overflow = (text.height - height).coerceAtLeast(0)
        layout(constraints.maxWidth, height) { text.placeRelative(0, -offset.value.roundToInt()) }
    }
}

@Composable
private fun CategoryPicker(state: UsageUiState, viewModel: UsageViewModel, onRequestEdit: () -> Unit, modifier: Modifier) {
    val scanning = state.settings.scanModeEnabled
    Box(modifier.heightIn(min = 200.dp)) {
       Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Valitse kansio", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Box(Modifier.scanHighlight(state.scanKey == "closeCategories")) {
                AacIconButton("Sulje kansiovalinta", Icons.Default.Close, size = 52.dp, iconSize = 32.dp) {
                    viewModel.showCategories(false)
                }
            }
        }
        val categoryScroll = rememberLazyGridState()
        LaunchedEffect(state.scanKey, state.allFolders) {
            val index = state.allFolders.indexOfFirst { "category:${it.folder.id}" == state.scanKey }
            if (index >= 0 && categoryScroll.layoutInfo.visibleItemsInfo.none { it.index == index })
                categoryScroll.animateScrollToItem(index)
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(128.dp), modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            state = categoryScroll,
            contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.allFolders, key = { it.folder.id }) { folder ->
                FolderTile(folder, folderActivation(viewModel, folder) { viewModel.showCategories(false) },
                    state.settings.minPressDurationMs,
                    Modifier.height(190.dp).scanHighlight(state.scanKey == "category:${folder.folder.id}"),
                    imageModifier = Modifier.padding(9.dp),
                    imageContentScale = ContentScale.Fit,
                    shortenLabel = state.settings.shortenLongTileLabels)
            }
        }
        if (scanning && state.settings.scanMethod == ScanMethod.MANUAL && state.settings.scanShowManualControls)
            Spacer(Modifier.height(72.dp))
       }
       if (scanning) {
           ScanTouchLayer(viewModel, state.settings.scanMethod == ScanMethod.AUTOMATIC, Modifier.matchParentSize())
           Row(Modifier.align(Alignment.TopEnd).zIndex(2f)) {
               Surface { AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock, onClick = onRequestEdit) }
           }
           if (state.settings.scanMethod == ScanMethod.MANUAL && state.settings.scanShowManualControls)
               ScanManualControls(viewModel, Modifier.align(Alignment.BottomCenter))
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
    val source = state.pendingMessage?.card ?: return
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Text("Valitse sanamuoto", Modifier.padding(horizontal = 8.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (state.settings.showGridScrollArrows) AacIconButton(
            "Selaa sanamuotoja vasemmalle", Icons.Default.ChevronLeft, scroll.canScrollBackward,
        ) { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } }
        Row(Modifier.weight(1f).horizontalScroll(scroll).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.wordFormOptions().forEachIndexed { index, form ->
                PictureCardTile(
                    source.copy(card = source.card.copy(label = form)),
                    AacActivation(vm::beginPress, vm::cancelPress,
                        { vm.releaseWordForm(it, form) }, { vm.accessibleWordForm(form) },
                        { vm.releaseWordForm(it, form, held = true) }),
                    state.settings.minPressDurationMs,
                    Modifier.widthIn(min = 96.dp, max = 180.dp).heightIn(min = 56.dp)
                        .scanHighlight(state.scanKey == "form:$index"),
                    showImage = false, compact = true,
                )
            }
            Box(Modifier.scanHighlight(state.scanKey == "closeForms")) {
                AacIconButton("Sulje sanamuodot", Icons.Default.Close, onClick = vm::dismissWordForms)
            }
        }
        if (state.settings.showGridScrollArrows) AacIconButton(
            "Selaa sanamuotoja oikealle", Icons.Default.ChevronRight, scroll.canScrollForward,
        ) { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } }
    }
}

internal fun cardActivation(vm: UsageViewModel, card: CardWithImages) =
    AacActivation(vm::beginPress, vm::cancelPress, { vm.releaseCard(it, card) }, { vm.accessibleCard(card) },
        { vm.releaseCard(it, card, held = true) })

internal fun folderActivation(vm: UsageViewModel, folder: FolderWithImages, after: () -> Unit = {}) =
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
        val keys = state.folders.map { "folder:${it.folder.id}" } + state.cards.map { "card:${it.card.id}" }
        LaunchedEffect(state.scanKey, keys) {
            val index = keys.indexOf(state.scanKey)
            if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == index }) scroll.animateScrollToItem(index)
        }
        val scope = rememberCoroutineScope()
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val layout = AacGridLayout(state.settings, landscape, maxWidth)
            val count = layout.columns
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
                            layout.tileModifier().scanHighlight(state.scanKey == "folder:${folder.folder.id}"),
                            shortenLabel = state.settings.shortenLongTileLabels)
                    }
                    items(state.cards, key = { "card:${it.card.id}" }) { card ->
                        PictureCardTile(card, cardActivation(vm, card), state.settings.minPressDurationMs,
                            layout.tileModifier().scanHighlight(state.scanKey == "card:${card.card.id}"),
                            shortenLabel = state.settings.shortenLongTileLabels)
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
        }
    }
}

@Composable
private fun NavigationBar(state: UsageUiState, vm: UsageViewModel, vertical: Boolean, categories: () -> Unit) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val primaryLabels = setOf("kyllä", "ei")
    val coreWords = state.coreWords.take(6)
    val primary = coreWords.filter { it.card.label.trim().lowercase() in primaryLabels }
        .ifEmpty { coreWords.take(2) }
    val extra = coreWords - primary.toSet()
    // Skannauksessa ponnahdusvalikko ei toimi laitteistokytkimillä, joten kaikki sanat näytetään suoraan.
    val inlineExtra = state.settings.scanModeEnabled
    val entryHeight = if (inlineExtra) 96.dp else if (landscape) 64.dp else 76.dp
    Surface(tonalElevation = 2.dp) {
        val navButton: @Composable (String, ImageVector, String, Modifier, () -> Unit) -> Unit =
            { label, icon, key, modifier, onClick ->
                Button(onClick = onClick,
                    modifier = modifier.sizeIn(minWidth = 52.dp, minHeight = 56.dp)
                        .scanHighlight(state.scanKey == key)
                        .semantics { contentDescription = label },
                    contentPadding = PaddingValues(4.dp)) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(36.dp))
                }
            }
        val coreTile: @Composable (CardWithImages, Modifier) -> Unit = { card, modifier ->
            PictureCardTile(card, cardActivation(vm, card), state.settings.minPressDurationMs,
                modifier.scanHighlight(state.scanKey == "core:${card.card.id}"), compact = true,
                scanningSymbol = inlineExtra)
        }
        val moreWords: @Composable (Modifier) -> Unit = { modifier ->
            var open by remember { mutableStateOf(false) }
            Box(modifier) {
                navButton("Muut ydinsanat", Icons.Default.Forum, "more",
                    Modifier.fillMaxSize().semantics {
                        stateDescription = if (open) "Valikko auki" else "Valikko kiinni"
                    }) { open = true }
                DropdownMenu(open, onDismissRequest = { open = false }) {
                    extra.forEach { card ->
                        DropdownMenuItem(
                            text = { Text(card.card.label, style = MaterialTheme.typography.titleMedium) },
                            leadingIcon = { AacImage(card.images, Modifier.requiredSize(40.dp)) },
                            onClick = { open = false; vm.accessibleCard(card) },
                            modifier = Modifier.heightIn(min = 56.dp)
                                .semantics { contentDescription = "Kuvakortti: ${card.card.label}" },
                        )
                    }
                }
            }
        }
        if (vertical) {
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            Column(Modifier.width(AacNavigationRailWidth).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.settings.showGridScrollArrows) AacIconButton(
                    "Selaa ydinsanoja ylöspäin", Icons.Default.KeyboardArrowUp, scroll.canScrollBackward,
                ) { scope.launch { scroll.animateScrollBy(-scroll.viewportSize.toFloat()) } }
                Column(Modifier.weight(1f).verticalScroll(scroll).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    val entry = Modifier.width(104.dp)
                    navButton("Koti", Icons.Default.Home, "home", entry, vm::goHome)
                    navButton("Kansiot", Icons.Default.Folder, "categories", entry, categories)
                    primary.forEach { coreTile(it, entry.height(96.dp)) }
                    if (inlineExtra) extra.forEach { coreTile(it, entry.height(96.dp)) }
                    else if (extra.isNotEmpty()) moreWords(entry.height(64.dp))
                }
                if (state.settings.showGridScrollArrows) AacIconButton(
                    "Selaa ydinsanoja alaspäin", Icons.Default.KeyboardArrowDown, scroll.canScrollForward,
                ) { scope.launch { scroll.animateScrollBy(scroll.viewportSize.toFloat()) } }
            }
        } else BoxWithConstraints(Modifier.fillMaxWidth()) {
          val scroll = rememberScrollState()
          val density = LocalDensity.current
          val entryCount = 2 + primary.size + if (inlineExtra) extra.size else if (extra.isNotEmpty()) 1 else 0
          val needsScroll = maxWidth < 16.dp + 52.dp * entryCount + 6.dp * (entryCount - 1)
          LaunchedEffect(state.scanKey, coreWords, inlineExtra) {
              if (inlineExtra) {
                  val keys = listOf("home", "categories") + (primary + extra).map { "core:${it.card.id}" }
                  val index = keys.indexOf(state.scanKey)
                  if (index >= 0) scroll.animateScrollTo(with(density) { (index * 102).dp.roundToPx() })
              }
          }
          Row(
            Modifier.fillMaxWidth().height(entryHeight)
                .then(if (inlineExtra || needsScroll) Modifier.horizontalScroll(scroll) else Modifier)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val entry = when {
                inlineExtra -> Modifier.width(96.dp)
                needsScroll -> Modifier.width(52.dp)
                else -> Modifier.weight(1f)
            }.fillMaxHeight()
            navButton("Koti", Icons.Default.Home, "home", entry, vm::goHome)
            navButton("Kansiot", Icons.Default.Folder, "categories", entry, categories)
            primary.forEach { coreTile(it, entry) }
            if (inlineExtra) extra.forEach { coreTile(it, entry) }
            else if (extra.isNotEmpty()) moreWords(entry)
          }
        }
    }
}

@Composable
private fun ScanTouchLayer(vm: UsageViewModel, automatic: Boolean, modifier: Modifier) {
    Box(modifier.pointerInput(automatic) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down.consume()
            if (automatic) vm.scanController.command(ScanCommand.SELECT)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    })
}

@Composable
private fun ScanManualControls(vm: UsageViewModel, modifier: Modifier) {
    Surface(modifier.fillMaxWidth(), tonalElevation = 4.dp) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ vm.scanController.command(ScanCommand.NEXT) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Seuraava") }
            Button({ vm.scanController.command(ScanCommand.SELECT) }, Modifier.weight(1f).heightIn(min = 56.dp)) { Text("Valitse") }
        }
    }
}

private fun Modifier.threeFingerSwipe(onSwipe: () -> Unit): Modifier = composed {
    val currentSwipe by rememberUpdatedState(onSwipe)
    this.pointerInput(Unit) {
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
                        currentSwipe()
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}
