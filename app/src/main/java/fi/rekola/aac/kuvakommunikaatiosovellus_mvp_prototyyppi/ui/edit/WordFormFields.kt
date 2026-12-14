package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishInflectionSuggester
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordFormsParser

@Composable
internal fun WordFormFields(
    raw: String?,
    label: String,
    enabled: Boolean,
    input: EditorInput,
    onSyllables: (String) -> Unit,
    onInflections: (String) -> Unit,
    suggestSyllables: () -> Unit,
    suggestInflections: () -> Unit,
    clear: () -> Unit,
) {
    val forms = remember(raw) {
        try { WordFormsParser.parse(raw) }
        catch (_: IllegalArgumentException) { null }
    }
    if (forms == null) {
        Text("Sanamuotojen rakenne on virheellinen.", color = MaterialTheme.colorScheme.error)
        EditButton("Tyhjennä sanamuodot", Icons.Default.Delete, enabled, onClick = clear)
        return
    }
    var inflections by remember { mutableStateOf(forms.inflections.joinToString(", ")) }
    val canSuggestInflections = remember(label) { FinnishInflectionSuggester.canSuggest(label) }
    LaunchedEffect(forms.inflections) {
        if (WordFormsParser.parseInflectionInput(inflections) != forms.inflections)
            inflections = forms.inflections.joinToString(", ")
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(forms.syllables, onSyllables,
            Modifier.fillMaxWidth().then(input.fieldModifier()), enabled = enabled,
            label = { Text("Tavutus") }, placeholder = { Text("o-me-na") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = input.keyboardActions)
        OutlinedButton({ input.dismiss(); suggestSyllables() }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = enabled && label.isNotBlank()) { Text("Ehdota tavutusta") }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(inflections, { inflections = it; onInflections(it) },
            Modifier.fillMaxWidth().then(input.fieldModifier()), enabled = enabled,
            label = { Text("Taivutusmuodot") }, placeholder = { Text("omenan, omenaa, omenalle") },
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = input.keyboardActions)
        OutlinedButton({ input.dismiss(); suggestInflections() }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = enabled && canSuggestInflections) { Text("Ehdota taivutusmuotoja") }
        Text("Painike lisää puuttuvat ehdotukset omien muotojesi perään. Tarkista etenkin nimet ja yhdyssanat.",
            style = MaterialTheme.typography.bodySmall)
    }
}
