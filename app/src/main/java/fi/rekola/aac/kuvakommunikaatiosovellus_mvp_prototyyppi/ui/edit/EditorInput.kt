package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController

@Composable
internal fun rememberEditorInput(): EditorInput {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return remember(focusManager, keyboard) { EditorInput(focusManager, keyboard) }
}

internal class EditorInput(
    private val focusManager: FocusManager,
    private val keyboard: SoftwareKeyboardController?,
) {
    private class Field {
        var coordinates: LayoutCoordinates? = null
    }

    private var focusedField: Field? = null

    fun dismiss() {
        focusManager.clearFocus(force = true)
        keyboard?.hide()
    }

    val keyboardActions = KeyboardActions(onDone = { dismiss() })

    @Composable
    fun fieldModifier(): Modifier {
        val field = remember { Field() }
        DisposableEffect(field) {
            onDispose { if (focusedField === field) focusedField = null }
        }
        return Modifier
            .onGloballyPositioned { field.coordinates = it }
            .onFocusChanged {
                if (it.hasFocus) focusedField = field
                else if (focusedField === field) focusedField = null
            }
    }

    @Composable
    fun outsideTouchModifier(): Modifier {
        var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
        return Modifier.onGloballyPositioned { coordinates = it }.pointerInput(this) {
            awaitEachGesture {
                // Observe before children without consuming sliders, scrolling or image gestures.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val position = coordinates?.takeIf { it.isAttached }?.localToWindow(down.position)
                val bounds = focusedField?.coordinates?.takeIf { it.isAttached }?.boundsInWindow()
                if (position != null && (bounds == null || !bounds.contains(position))) dismiss()
            }
        }
    }
}
