package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishInflectionSuggester
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.FinnishSyllabifier
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.WordForms
import java.util.Locale

@Composable
fun WordSuggestionButtons(
    name: String,
    forms: WordForms,
    enabled: Boolean,
    onChange: (WordForms) -> Unit,
) {
    val syllables = FinnishSyllabifier.display(FinnishSyllabifier.syllabify(name.trim()))
    val inflections = FinnishInflectionSuggester.suggest(name)
    val suggestSyllables = { onChange(forms.copy(syllables = syllables)) }
    val suggestInflections = {
        onChange(forms.copy(inflections = (forms.inflections + inflections)
            .map(String::trim).filter(String::isNotEmpty).distinctBy { it.lowercase(Locale.ROOT) }))
    }
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp * fontScale) {
            Column(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionButton("Ehdota tavutusta", enabled && syllables.isNotBlank(),
                    Modifier.weight(1f).fillMaxWidth(), suggestSyllables)
                SuggestionButton("Ehdota taivutusmuotoja", enabled && inflections.isNotEmpty(),
                    Modifier.weight(1f).fillMaxWidth(), suggestInflections)
            }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SuggestionButton("Ehdota tavutusta", enabled && syllables.isNotBlank(),
                    Modifier.weight(1f).fillMaxHeight(), suggestSyllables)
                SuggestionButton("Ehdota taivutusmuotoja", enabled && inflections.isNotEmpty(),
                    Modifier.weight(1f).fillMaxHeight(), suggestInflections)
            }
        }
    }
}

@Composable
private fun SuggestionButton(text: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick, modifier.heightIn(min = 48.dp), enabled = enabled) {
        Text(text, textAlign = TextAlign.Center)
    }
}
