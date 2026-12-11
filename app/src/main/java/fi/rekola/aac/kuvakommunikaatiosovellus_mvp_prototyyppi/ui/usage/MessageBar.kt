package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import android.content.res.Configuration
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.scanHighlight
import kotlinx.coroutines.launch

@Composable
internal fun AacIconButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    IconButton(onClick, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), enabled = enabled) {
        Icon(icon, contentDescription = label)
    }
}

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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (state.settings.showMessageBarArrows) AacIconButton(
                "Vieritä viestiä vasemmalle", Icons.Default.ChevronLeft,
                if (state.isMessageFlipped) scroll.canScrollForward else scroll.canScrollBackward,
            ) { scrollByCard(-1) }
            Box(
                Modifier.weight(1f).height(if (landscape) 80.dp else 104.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(8.dp),
                ) {
                    itemsIndexed(state.messageBarCards) { _, card ->
                        Column(Modifier.width(128.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AacImage(card.images, Modifier.size(if (landscape) 32.dp else 48.dp))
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
            val deleteActions: @Composable () -> Unit = {
              Box(Modifier.scanHighlight(state.scanKey == "removeLast")) {
                AacIconButton("Poista viimeinen kuva", Icons.AutoMirrored.Filled.Backspace,
                    state.messageBarCards.isNotEmpty(), viewModel::removeLastMessageCard)
              }
              Box(Modifier.scanHighlight(state.scanKey == "clearMessage")) {
                AacIconButton("Tyhjennä viesti", Icons.Default.DeleteSweep,
                    state.messageBarCards.isNotEmpty(), viewModel::clearMessageBar)
              }
            }
            if (landscape) Row { deleteActions() } else Column { deleteActions() }
            Box(Modifier.scanHighlight(state.scanKey == "flipMessage")) { AacIconButton(
                if (state.isMessageFlipped) "Käännä viesti itseä kohti" else "Käännä viesti keskustelukumppanille",
                Icons.Default.ScreenRotation, onClick = viewModel::flipMessageBar,
            ) }
            if (onRequestEdit != null)
                AacIconButton("Avaa aikuisen lukitus", Icons.Default.Lock, onClick = onRequestEdit)
        }
    }
}
