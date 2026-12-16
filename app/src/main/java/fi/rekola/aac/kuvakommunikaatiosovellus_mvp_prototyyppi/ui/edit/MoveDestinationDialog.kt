package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import kotlinx.coroutines.launch

@Composable
internal fun MoveDestinationDialog(
    state: EditUiState,
    destinationId: Long,
    onBrowse: (Long) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val root = StarterVocabulary.ROOT_ID
    val path = state.moveDestinationPath(destinationId)
    val destination = path.lastOrNull()
    val parentId = path.getOrNull(path.lastIndex - 1)?.id
    val issue = state.moveDestinationIssue(destinationId)
    val children = remember(state.allFolders, destinationId) {
        state.allFolders.map { it.folder }.filter { !it.isDeleted && it.parentId == destinationId }
            .sortedWith(compareBy({ it.sortOrder }, { it.id }))
    }

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 680.dp).fillMaxWidth(.94f).fillMaxHeight(.92f),
            shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Valitse siirtokansio", Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineSmall)
                    Text(path.joinToString(" > ") { if (it.id == root) "Aloitussivu" else it.title }
                        .ifEmpty { "Kansiota ei löydy." }, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditButton("Aloitussivu", Icons.Default.Home, destinationId != root && !state.busy) { onBrowse(root) }
                        EditButton("Ylöspäin", Icons.Default.KeyboardArrowUp, parentId != null && !state.busy) {
                            parentId?.let(onBrowse)
                        }
                    }
                    if (children.isEmpty()) Text("Ei alikansioita.")
                    else key(destinationId) {
                        val scroll = rememberLazyListState()
                        val scope = rememberCoroutineScope()
                        Text("Alikansiot", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(children, key = { it.id }) { child ->
                                val canBrowse = state.moveDestinationPath(child.id).isNotEmpty()
                                val reason = when {
                                    !canBrowse -> "Ei voi siirtää tähän kansioon"
                                    child.pageType == "VSD" && state.selectedFolders.isNotEmpty() -> "Vain kuvakorteille"
                                    child.pageType == "VSD" -> "Tilannekuvasivu"
                                    else -> null
                                }
                                OutlinedButton(onClick = { onBrowse(child.id) },
                                    enabled = canBrowse && !state.busy,
                                    modifier = Modifier.width(160.dp).heightIn(min = 80.dp),
                                    shape = MaterialTheme.shapes.medium) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(if (child.pageType == "VSD") Icons.Default.Panorama else Icons.Default.Folder, null)
                                        Text(child.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        reason?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                                    }
                                }
                            }
                        }
                        if (scroll.canScrollBackward || scroll.canScrollForward) Row {
                            IconButton({ scope.launch { scroll.animateScrollToItem((scroll.firstVisibleItemIndex - 1).coerceAtLeast(0)) } },
                                Modifier.size(48.dp), enabled = !state.busy && scroll.canScrollBackward) {
                                Icon(Icons.Default.ChevronLeft, "Edellinen alikansio")
                            }
                            IconButton({ scope.launch { scroll.animateScrollToItem((scroll.firstVisibleItemIndex + 1).coerceAtMost(children.lastIndex)) } },
                                Modifier.size(48.dp), enabled = !state.busy && scroll.canScrollForward) {
                                Icon(Icons.Default.ChevronRight, "Seuraava alikansio")
                            }
                        }
                    }
                    (state.errorMessage ?: issue)?.let {
                        Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = if (state.errorMessage != null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onCancel, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Peruuta")
                    }
                    Button(onClick = onConfirm, enabled = issue == null && state.canChooseMoveDestination,
                        modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(when {
                            destinationId == root -> "Siirrä aloitussivulle"
                            destination != null -> "Siirrä kansioon ”${destination.title}”"
                            else -> "Siirrä tänne"
                        }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
