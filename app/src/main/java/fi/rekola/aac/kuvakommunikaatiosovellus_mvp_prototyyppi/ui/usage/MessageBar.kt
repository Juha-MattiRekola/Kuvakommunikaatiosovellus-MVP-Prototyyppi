package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import android.content.res.Configuration
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val scrollByCard: (Int) -> Unit = { direction ->
        scope.launch {
            val step = if (state.isMessageFlipped) -direction else direction
            scroll.animateScrollToItem((scroll.firstVisibleItemIndex + step)
                .coerceIn(0, state.messageBarCards.lastIndex.coerceAtLeast(0)))
        }
    }
    LaunchedEffect(state.messageBarCards.size) {
        if (state.messageBarCards.isNotEmpty()) scroll.animateScrollToItem(state.messageBarCards.lastIndex)
    }
    Surface(tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (state.settings.showMessageBarArrows) AacIconButton(
                "Vieritä viestiä vasemmalle", Icons.Default.ChevronLeft,
                if (state.isMessageFlipped) scroll.canScrollForward else scroll.canScrollBackward,
            ) { scrollByCard(-1) }
            Box(
                Modifier.weight(1f).height(if (landscape) 84.dp else 112.dp)
                    .scanHighlight(state.scanKey == "sentence")
                    .clickable(enabled = state.messageBarCards.isNotEmpty(), onClickLabel = "Toista koko lause") {
                        viewModel.speakSentence()
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription = if (state.messageBarCards.isEmpty()) "Viestipalkki on tyhjä"
                        else "Toista lause: ${state.messageBarCards.joinToString(" ") { it.card.label }}"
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
                    itemsIndexed(state.messageItems) { _, item ->
                        val card = item.card
                        Column(Modifier.widthIn(min = 64.dp, max = 104.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            val imageModifier = Modifier.size(if (landscape) 40.dp else 56.dp)
                            if (item.thumbnail != null) VsdMessageThumbnail(item.thumbnail, imageModifier)
                            else AacImage(card.images, imageModifier)
                            Text(card.card.label, maxLines = 2, textAlign = TextAlign.Center,
                                style = if (landscape) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            if (state.settings.showMessageBarArrows) AacIconButton(
                "Vieritä viestiä oikealle", Icons.Default.ChevronRight,
                if (state.isMessageFlipped) scroll.canScrollBackward else scroll.canScrollForward,
            ) { scrollByCard(1) }
            val removeLast: @Composable () -> Unit = {
                Box(Modifier.scanHighlight(state.scanKey == "removeLast")) {
                    AacIconButton("Poista viimeinen kuva", Icons.AutoMirrored.Filled.Backspace,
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
                Box(Modifier.scanHighlight(state.scanKey == "flipMessage")) { AacIconButton(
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
            if (landscape) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    removeLast(); clear(); flip(); lock()
                }
            } else {
                // Pystyasennossa painikkeet 2 × 2 -ruudukkona, jotta viestille jää leveyttä.
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { removeLast(); clear() }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { flip(); lock() }
                }
            }
        }
    }
}
