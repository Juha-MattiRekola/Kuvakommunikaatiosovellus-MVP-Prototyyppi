package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.*
import kotlin.random.Random

data class MathChallenge(val first: Int, val second: Int) {
    fun accepts(answer: String): Boolean = answer.toIntOrNull() == first * second
    companion object { fun random() = MathChallenge(Random.nextInt(2, 10), Random.nextInt(2, 10)) }
}

object EditProtection {
    fun accepts(settings: AppSettings, answer: String, challenge: MathChallenge): Boolean =
        when (settings.editProtectionType) {
            EditProtectionType.PIN -> answer == settings.editPinCode
            EditProtectionType.MATH -> challenge.accepts(answer)
            EditProtectionType.SWIPE, EditProtectionType.NONE -> true
        }
}

@Composable
fun EditProtectionDialog(settings: AppSettings, onDismiss: () -> Unit, onUnlock: () -> Unit) {
    var dialogInput by remember { mutableStateOf<EditorInput?>(null) }
    val challenge = remember { MathChallenge.random() }
    var answer by remember { mutableStateOf("") }
    var incorrect by remember { mutableStateOf(false) }
    val pin = settings.editProtectionType == EditProtectionType.PIN
    val input = pin || settings.editProtectionType == EditProtectionType.MATH
    val submit = {
        dialogInput?.dismiss()
        if (EditProtection.accepts(settings, answer, challenge)) onUnlock() else incorrect = true
    }
    AlertDialog(
        onDismissRequest = { dialogInput?.dismiss(); onDismiss() },
        modifier = dialogInput?.outsideTouchModifier() ?: Modifier,
        title = { Text("Vain aikuiselle") },
        text = {
            val editorInput = rememberEditorInput()
            DisposableEffect(editorInput) {
                dialogInput = editorInput
                onDispose { dialogInput = null }
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (pin) "Kirjoita PIN-koodi." else if (input)
                    "Laske ${challenge.first} × ${challenge.second}." else "Siirrytäänkö muokkaustilaan?")
                if (input) OutlinedTextField(
                    answer, { answer = it.filter { char -> char in '0'..'9' }; incorrect = false },
                    label = { Text(if (pin) "PIN-koodi" else "Vastaus") },
                    singleLine = true, isError = incorrect,
                    modifier = Modifier.fillMaxWidth().then(editorInput.fieldModifier()),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Number,
                        imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    visualTransformation = if (pin) PasswordVisualTransformation() else VisualTransformation.None,
                )
                if (incorrect) Text("Vastaus ei ole oikein. Yritä uudelleen.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(submit, Modifier.heightIn(min = 48.dp)) { Text("Avaa") }
        },
        dismissButton = { TextButton({ dialogInput?.dismiss(); onDismiss() }, Modifier.heightIn(min = 48.dp)) { Text("Peruuta") } },
    )
}
