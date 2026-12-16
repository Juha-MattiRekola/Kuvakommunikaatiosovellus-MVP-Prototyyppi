package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSentenceComposer.Punctuation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.scanHighlight
import kotlinx.coroutines.launch

@Composable
internal fun AacIconButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    size: Dp = 52.dp,
    iconSize: Dp = 32.dp,
    onClick: () -> Unit,
) {
    val arrow = icon in listOf(Icons.Default.ChevronLeft, Icons.Default.ChevronRight,
        Icons.Default.KeyboardArrowUp, Icons.Default.KeyboardArrowDown)
    if (arrow) FilledIconButton(onClick,
        modifier = Modifier.sizeIn(minWidth = size, minHeight = size)
            .border(2.dp, Color(0xFF0D2B52), RoundedCornerShape(12.dp)),
        enabled = enabled, shape = RoundedCornerShape(12.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color(0xFF0D2B52), contentColor = Color.White,
            disabledContainerColor = Color(0xFFE0E0E0), disabledContentColor = Color(0xFF616161),
        )) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
    } else IconButton(onClick, modifier = Modifier.sizeIn(minWidth = size, minHeight = size), enabled = enabled) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize))
    }
}

private val MessageButtonSize = 56.dp
private val MessageIconSize = 32.dp

@Composable
internal fun MessageBar(state: UsageUiState, viewModel: UsageViewModel, onRequestEdit: (() -> Unit)? = null) {
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val presentation = state.messagePresentation
    val itemWidth = if (presentation) 192.dp else 112.dp
    val imageSize = when {
        presentation -> (configuration.screenHeightDp.dp * .27f).coerceIn(72.dp, 152.dp)
        landscape -> 56.dp
        else -> 76.dp
    }
    val labelStyle = if (presentation) MaterialTheme.typography.titleLarge
        else if (landscape) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    val measurer = rememberTextMeasurer()
    val labelWidth = with(density) { (itemWidth - 8.dp).roundToPx() }
    val labels = state.formattedMessage?.parts?.map { it.text } ?: state.messageItems.map { it.card.card.label }
    val canPunctuate = state.settings.smartSentenceFormatting && state.messageItems.isNotEmpty() && !presentation
    val inlinePunctuation = canPunctuate && state.settings.scanModeEnabled
    val labelHeight = remember(labels, labelStyle, labelWidth, measurer) {
        labels.maxOfOrNull {
            measurer.measure(it, labelStyle, constraints = Constraints(maxWidth = labelWidth)).size.height
        } ?: 0
    }
    val maxContentHeight = (configuration.screenHeightDp.dp * (if (presentation) .58f else .45f))
        .coerceAtLeast(112.dp)
    val contentHeight = maxOf(if (presentation) 172.dp else if (landscape) 92.dp else 120.dp,
        imageSize + with(density) { labelHeight.toDp() } + 18.dp)
        .coerceAtMost(maxContentHeight)
    val scrollByCard: (Int) -> Unit = { direction ->
        scope.launch {
            val step = if (state.isMessageFlipped) -direction else direction
            scroll.animateScrollToItem((scroll.firstVisibleItemIndex + step)
                .coerceIn(0, labels.lastIndex.coerceAtLeast(0)))
        }
    }
    LaunchedEffect(state.messageBarCards.size, presentation) {
        if (presentation && state.messageBarCards.isNotEmpty()) scroll.scrollToItem(0)
        else if (state.messageBarCards.isNotEmpty() && state.messagePlaybackIndex == null)
            scroll.animateScrollToItem(state.messageBarCards.lastIndex)
    }
    LaunchedEffect(state.messagePlaybackIndex, presentation) {
        val index = state.messagePlaybackIndex ?: return@LaunchedEffect
        if (presentation && index == 0) {
            scroll.scrollToItem(0)
            return@LaunchedEffect
        }
        val width = with(density) { itemWidth.toPx() }
        val gap = with(density) { 4.dp.toPx() }
        val target = index * (width + gap) - (scroll.layoutInfo.viewportSize.width - width) / 2f
        val current = scroll.firstVisibleItemIndex * (width + gap) + scroll.firstVisibleItemScrollOffset
        scroll.animateScrollBy(target - current,
            tween(if (state.settings.smartSentenceFormatting) 180 else 650, easing = FastOutSlowInEasing))
    }
    Surface(tonalElevation = 2.dp, modifier = Modifier.animateContentSize(tween(350))) {
      Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (state.settings.showMessageBarArrows && !presentation) AacIconButton(
                "Vieritä viestiä vasemmalle", Icons.Default.ChevronLeft,
                if (state.isMessageFlipped) scroll.canScrollForward else scroll.canScrollBackward,
            ) { scrollByCard(-1) }
            Box(
                Modifier.weight(1f).height(contentHeight)
                    .scanHighlight(state.scanKey == "sentence")
                    .clickable(enabled = state.messageBarCards.isNotEmpty(), onClickLabel = "Toista koko lause") {
                        viewModel.speakSentence()
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (state.messageBarCards.isEmpty()) "Viestipalkki on tyhjä"
                        else "Toista lause: ${state.formattedMessage?.text ?: labels.joinToString(" ")}"
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (state.messageBarCards.isEmpty()) Text("Valitse kuvia viestiin", Modifier.padding(12.dp))
                LazyRow(
                    state = scroll, modifier = Modifier.fillMaxSize().rotate(if (state.isMessageFlipped) 180f else 0f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    itemsIndexed(state.messageItems) { index, item ->
                        val card = item.card
                        val active = state.messagePlaybackIndex == index
                        val background by animateColorAsState(
                            if (active) Color(0xFFFFE082) else Color.White, tween(250), label = "messageHighlight")
                        Surface(color = background, contentColor = Color(0xFF0D2B52),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(if (active) 4.dp else 1.dp,
                                if (active) Color(0xFF0D2B52) else Color(0xFF757575))) {
                            BoxWithConstraints(Modifier.width(itemWidth).fillMaxHeight().padding(4.dp)) {
                                val lineHeight = with(density) { labelStyle.lineHeight.toDp() }
                                val availableImageSize = minOf(imageSize, maxWidth, (maxHeight - lineHeight).coerceAtLeast(0.dp))
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    val imageModifier = Modifier.size(availableImageSize)
                                    if (item.thumbnail != null) VsdMessageThumbnail(item.thumbnail, imageModifier)
                                    else AacImage(card.images, imageModifier, symbolPadding = 1.dp)
                                    Text(labels[index], Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                        textAlign = TextAlign.Center, softWrap = true, style = labelStyle)
                                }
                            }
                        }
                    }
                }
            }
            if (state.settings.showMessageBarArrows && !presentation) AacIconButton(
                "Vieritä viestiä oikealle", Icons.Default.ChevronRight,
                if (state.isMessageFlipped) scroll.canScrollBackward else scroll.canScrollForward,
            ) { scrollByCard(1) }
            val removeLast: @Composable () -> Unit = {
                Box(Modifier.scanHighlight(state.scanKey == "removeLast")) {
                    val removeLabel = if (state.settings.smartSentenceFormatting &&
                        state.messageItems.lastOrNull()?.punctuation?.isNotEmpty() == true
                    ) "Poista viimeinen välimerkki" else "Poista viimeinen kuva"
                    AacIconButton(removeLabel, Icons.AutoMirrored.Filled.Backspace,
                        state.messageBarCards.isNotEmpty(), MessageButtonSize, MessageIconSize,
                        viewModel::removeLastMessageCard)
                }
            }
            val clear: @Composable () -> Unit = {
                Box(Modifier.scanHighlight(state.scanKey == "clearMessage")) {
                    AacIconButton("Tyhjennä viesti", Icons.Default.DeleteSweep,
                        state.messageBarCards.isNotEmpty(), MessageButtonSize, MessageIconSize,
                        viewModel::clearMessageBar)
                }
            }
            val flip: @Composable () -> Unit = {
                if (presentation) Box(Modifier.scanHighlight(state.scanKey == "closeMessage")) {
                    AacIconButton("Sulje viestin toisto", Icons.Default.Close,
                        size = MessageButtonSize, onClick = viewModel::cancelMessagePlayback)
                } else Box(Modifier.scanHighlight(state.scanKey == "flipMessage")) { AacIconButton(
                    if (state.isMessageFlipped) "Käännä viesti itseä kohti" else "Käännä viesti keskustelukumppanille",
                    Icons.Default.ScreenRotation, size = MessageButtonSize, iconSize = MessageIconSize,
                    onClick = viewModel::flipMessageBar,
                ) }
            }
            val lock: @Composable () -> Unit = {
                if (onRequestEdit != null) AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock,
                    size = MessageButtonSize, iconSize = 28.dp, onClick = onRequestEdit)
            }
            Spacer(Modifier.width(6.dp))
            val punctuation: @Composable () -> Unit = {
                if (canPunctuate && !inlinePunctuation) PunctuationMenu(viewModel::addPunctuation)
            }
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    punctuation(); removeLast(); clear(); flip(); lock()
                }
            } else {
                // Pystyasennossa painikkeet 2 × 2 -ruudukkona, jotta viestille jää leveyttä.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { removeLast(); clear() }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        flip()
                        if (onRequestEdit == null) punctuation() else lock()
                    }
                }
            }
        }
        if (inlinePunctuation) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Punctuation.entries.forEach { mark ->
                TextButton(onClick = { viewModel.addPunctuation(mark) },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .scanHighlight(state.scanKey == "punctuation:${mark.name}")
                        .semantics { contentDescription = mark.label }) {
                    Text(mark.symbol.toString(), modifier = Modifier.clearAndSetSemantics {},
                        style = MaterialTheme.typography.titleLarge)
                }
            }
        }
      }
    }
}

@Composable
private fun PunctuationMenu(onSelected: (Punctuation) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true },
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .semantics { contentDescription = "Lisää välimerkki" }) {
            Text(".,?!", modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Punctuation.entries.forEach { mark ->
                DropdownMenuItem(
                    text = { Text("${mark.symbol}  ${mark.label}") },
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        expanded = false
                        onSelected(mark)
                    },
                )
            }
        }
    }
}
