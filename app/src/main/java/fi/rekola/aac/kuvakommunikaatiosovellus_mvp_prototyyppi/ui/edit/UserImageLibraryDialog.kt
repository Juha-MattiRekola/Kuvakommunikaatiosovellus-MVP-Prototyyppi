package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacImage

@Composable
fun UserImageLibraryDialog(
    state: EditUiState,
    vm: EditViewModel,
    onDismiss: () -> Unit,
    singleSelection: Boolean = false,
    onChoose: (List<String>) -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadLibrary() }
    LaunchedEffect(state.libraryImages) { selected = selected.intersect(state.libraryImages.toSet()) }
    Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Kirjastosi", style = MaterialTheme.typography.headlineSmall)
                Text(if (singleSelection) "Valitse yksi kuva." else "Valitse yksi tai useita kuvia.")
                state.errorMessage?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.libraryImages.isEmpty() && !state.busy) {
                    Text("Kirjastossasi ei ole vielä omia kuvia. Kameralla ottamasi ja galleriasta lisäämäsi " +
                        "kuvat tallentuvat tänne, kun tallennat kortin tai kansion.", Modifier.weight(1f))
                } else LazyVerticalGrid(GridCells.Adaptive(112.dp), Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(state.libraryImages, key = { _, path -> path }) { index, path ->
                        val chosen = path in selected
                        val label = state.imageReferences.firstOrNull { it.imagePath == path }?.label
                            ?: "Oma kuva ${index + 1}"
                        Surface(
                            onClick = {
                                selected = if (chosen) selected - path
                                    else if (singleSelection) setOf(path) else selected + path
                            },
                            enabled = !state.busy,
                            color = Color.White, contentColor = Color.Black,
                            border = BorderStroke(if (chosen) 4.dp else 1.dp, Color.Black),
                            modifier = Modifier.fillMaxWidth().semantics {
                                this.selected = chosen
                                role = Role.Checkbox
                                contentDescription = label
                            },
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Box {
                                    AacImage(listOf(KuvaresurssiEntity(cardId = 0, imagePath = path)),
                                        Modifier.fillMaxWidth())
                                    if (chosen) Surface(color = Color.Black, contentColor = Color.White,
                                        modifier = Modifier.align(Alignment.TopEnd)) {
                                        Icon(Icons.Default.Check, "Valittu", Modifier.size(32.dp))
                                    }
                                }
                                Text(label, maxLines = 2)
                                if (state.imageInUse(path)) Text("Käytössä", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text("Valittu: ${selected.size}", Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ onChoose(state.libraryImages.filter { it in selected }) },
                        Modifier.heightIn(min = 52.dp), enabled = selected.isNotEmpty() && !state.busy) { Text("Käytä valitut") }
                    OutlinedButton({ confirmDelete = true }, Modifier.heightIn(min = 52.dp),
                        enabled = selected.isNotEmpty() && !state.busy) { Text("Poista pysyvästi") }
                }
                Button(onDismiss, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = !state.busy) { Text("Sulje") }
            }
        }
    }
    if (confirmDelete) {
        val inUse = selected.any(state::imageInUse)
        AlertDialog(onDismissRequest = { confirmDelete = false },
            title = { Text("Poistetaanko kuvat?") },
            text = { Text(if (inUse)
                "Osa valituista kuvista on käytössä korteissa, kansioissa, tilannekuvissa tai keskeneräisessä muokkauksessa. " +
                    "Niitä ei voi poistaa. Poista kuva ensin käyttökohteista ja päätä muokkausistunto. Valitse sitten poistettavat kuvat uudelleen."
                else "Haluatko varmasti poistaa valitut kuvat pysyvästi kirjastosta? Tätä poistoa ei voi kumota.") },
            confirmButton = {
                TextButton({ confirmDelete = false; vm.deleteLibraryImages(selected) },
                    Modifier.heightIn(min = 48.dp), enabled = !inUse && !state.busy) { Text("Poista pysyvästi") }
            },
            dismissButton = { TextButton({ confirmDelete = false }, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } })
    }
}
