package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacImage

data class InternalSymbol(val id: String, val label: String, val category: String)

val internalSymbols = listOf(
    InternalSymbol("restaurant", "Ruoka", "Ruoka ja juoma"),
    InternalSymbol("water_drop", "Vesi", "Ruoka ja juoma"),
    InternalSymbol("bakery_dining", "Leipä", "Ruoka ja juoma"),
    InternalSymbol("nutrition", "Omena", "Ruoka ja juoma"),
    InternalSymbol("local_drink", "Juoma", "Ruoka ja juoma"),
    InternalSymbol("cake", "Kakku", "Ruoka ja juoma"),
    InternalSymbol("icecream", "Jäätelö", "Ruoka ja juoma"),
    InternalSymbol("egg", "Kananmuna", "Ruoka ja juoma"),
    InternalSymbol("home", "Koti", "Arki"),
    InternalSymbol("school", "Koulu", "Arki"),
    InternalSymbol("wc", "Vessa", "Arki"),
    InternalSymbol("shower", "Suihku", "Arki"),
    InternalSymbol("bed", "Sänky", "Arki"),
    InternalSymbol("bedtime", "Nukkuminen", "Arki"),
    InternalSymbol("chair", "Tuoli", "Arki"),
    InternalSymbol("phone", "Puhelin", "Arki"),
    InternalSymbol("people", "Ihmiset", "Yhdessä"),
    InternalSymbol("handshake", "Ystävä", "Yhdessä"),
    InternalSymbol("favorite", "Rakkaus", "Yhdessä"),
    InternalSymbol("sos", "Tarvitsen apua", "Yhdessä"),
    InternalSymbol("check", "Kyllä", "Yhdessä"),
    InternalSymbol("close", "Ei", "Yhdessä"),
    InternalSymbol("undo", "Tein virheen", "Yhdessä"),
    InternalSymbol("replay", "Uudelleen", "Yhdessä"),
    InternalSymbol("sentiment_satisfied", "Iloinen", "Tunteet"),
    InternalSymbol("sentiment_dissatisfied", "Surullinen", "Tunteet"),
    InternalSymbol("mood_bad", "Vihainen", "Tunteet"),
    InternalSymbol("sentiment_very_dissatisfied", "Pelottaa", "Tunteet"),
    InternalSymbol("local_hospital", "Kipeä", "Tunteet"),
    InternalSymbol("toys", "Leikki", "Tekeminen"),
    InternalSymbol("sports_soccer", "Pallo", "Tekeminen"),
    InternalSymbol("brush", "Maalaaminen", "Tekeminen"),
    InternalSymbol("music_note", "Musiikki", "Tekeminen"),
    InternalSymbol("menu_book", "Kirja", "Tekeminen"),
    InternalSymbol("directions_run", "Juokseminen", "Tekeminen"),
    InternalSymbol("directions_car", "Auto", "Ulkona"),
    InternalSymbol("directions_bus", "Bussi", "Ulkona"),
    InternalSymbol("pets", "Eläin", "Ulkona"),
    InternalSymbol("local_florist", "Kukka", "Ulkona"),
    InternalSymbol("sunny", "Aurinko", "Ulkona"),
    InternalSymbol("cloud", "Pilvi", "Ulkona"),
    InternalSymbol("umbrella", "Sade", "Ulkona"),
)

@Composable
fun InternalSymbolPicker(onDismiss: () -> Unit, onChoose: (InternalSymbol) -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        val input = rememberEditorInput()
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.9f).imePadding()
                .then(input.outsideTouchModifier()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Valitse symboli", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, label = { Text("Hae symbolia") },
                    modifier = Modifier.fillMaxWidth().then(input.fieldModifier()), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = input.keyboardActions)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (listOf<String?>(null) + internalSymbols.map { it.category }.distinct()).forEach { item ->
                        FilterChip(category == item, { input.dismiss(); category = item }, { Text(item ?: "Kaikki") },
                            modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
                LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(internalSymbols.filter { (category == null || it.category == category) &&
                        it.label.contains(query, ignoreCase = true) }, key = { it.id }) { symbol ->
                        OutlinedButton({ input.dismiss(); onChoose(symbol) }, Modifier.height(120.dp), contentPadding = PaddingValues(4.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AacImage(listOf(KuvaresurssiEntity(cardId = 0, imagePath = "icon:${symbol.id}")),
                                    Modifier.size(64.dp))
                                Text(symbol.label, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                TextButton({ input.dismiss(); onDismiss() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Peruuta") }
            }
        }
    }
}
