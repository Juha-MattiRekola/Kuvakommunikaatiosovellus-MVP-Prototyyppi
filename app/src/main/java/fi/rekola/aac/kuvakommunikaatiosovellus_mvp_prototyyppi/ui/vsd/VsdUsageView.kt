package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage.*
import kotlinx.coroutines.launch

@Composable
fun VsdUsageView(state: UsageUiState, vm: UsageViewModel, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (state.canGoBack) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(vm::goBack,
                Modifier.heightIn(min = 56.dp).scanHighlight(state.scanKey == "back")
                    .semantics { contentDescription = "Takaisin edelliseen kansioon" },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, null, Modifier.size(28.dp))
                Spacer(Modifier.width(8.dp))
                Text("Takaisin", style = MaterialTheme.typography.titleMedium)
            }
        }
        VsdScene(state.currentFolder?.folder?.vsdBgPath, state.hotspots,
            Modifier.weight(1f).fillMaxWidth(),
            highlightedId = state.scanKey?.removePrefix("hotspot:")?.toLongOrNull(),
            minPressMs = state.settings.minPressDurationMs,
            activation = { row -> AacActivation(vm::beginPress, vm::cancelPress,
                { vm.releaseHotspot(it, row) }, { vm.accessibleHotspot(row) },
                { vm.releaseHotspot(it, row, held = true) }) })
        if (state.folders.isNotEmpty() || state.cards.isNotEmpty()) {
            val scroll = rememberLazyListState()
            val scope = rememberCoroutineScope()
            val keys = state.folders.map { "folder:${it.folder.id}" } + state.cards.map { "card:${it.card.id}" }
            LaunchedEffect(state.scanKey, keys) {
                val index = keys.indexOf(state.scanKey)
                if (index >= 0 && scroll.layoutInfo.visibleItemsInfo.none { it.index == index }) scroll.animateScrollToItem(index)
            }
            Row(Modifier.fillMaxWidth().height(132.dp), verticalAlignment = Alignment.CenterVertically) {
              if (state.settings.showGridScrollArrows) AacIconButton(
                  "Selaa tilannekuvasivun kortteja vasemmalle", Icons.Default.ChevronLeft, scroll.canScrollBackward,
              ) { scope.launch { scroll.animateScrollToItem((scroll.firstVisibleItemIndex - 1).coerceAtLeast(0)) } }
              LazyRow(Modifier.weight(1f).fillMaxHeight(), state = scroll,
                contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.folders, key = { "folder:${it.folder.id}" }) { folder ->
                    FolderTile(folder, folderActivation(vm, folder), state.settings.minPressDurationMs,
                        Modifier.width(112.dp).fillMaxHeight().scanHighlight(state.scanKey == "folder:${folder.folder.id}"))
                }
                items(state.cards, key = { "card:${it.card.id}" }) { card ->
                    PictureCardTile(card, cardActivation(vm, card), state.settings.minPressDurationMs,
                        Modifier.width(112.dp).fillMaxHeight().scanHighlight(state.scanKey == "card:${card.card.id}"), compact = true)
                }
            }
              if (state.settings.showGridScrollArrows) AacIconButton(
                  "Selaa tilannekuvasivun kortteja oikealle", Icons.Default.ChevronRight, scroll.canScrollForward,
              ) { scope.launch { scroll.animateScrollToItem((scroll.firstVisibleItemIndex + 1).coerceAtMost(keys.lastIndex)) } }
            }
        }
    }
}
