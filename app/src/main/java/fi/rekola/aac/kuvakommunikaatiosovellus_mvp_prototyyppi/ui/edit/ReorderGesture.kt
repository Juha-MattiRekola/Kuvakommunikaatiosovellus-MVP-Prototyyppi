package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.*

internal data class ReorderHit(val id: Long, val folder: Boolean, val bounds: Rect, val handle: Boolean)

/**
 * Kahvasta raahaus alkaa heti. Muulla korttipinnalla liike ennen 180 ms:n
 * pitoa jätetään ruudukon vieritykselle. Toinen sormi tai keskeytys peruu
 * raahauksen, jotta tahaton kosketus ei muuta tallennettua järjestystä.
 */
internal suspend fun PointerInputScope.detectReordering(
    hitTest: (Offset) -> ReorderHit?,
    start: (ReorderHit, Offset) -> Unit,
    move: (Offset) -> Unit,
    end: () -> Unit,
    cancel: () -> Unit,
) {
    try {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val hit = hitTest(down.position) ?: return@awaitEachGesture
            var ready = hit.handle
            if (!ready) {
                try {
                    withTimeout(180L) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pointer = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeout
                            if (!pointer.pressed || event.changes.count { it.pressed } > 1 ||
                                (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop
                            ) return@withTimeout
                            if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return@withTimeout
                        }
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    ready = true
                }
            }
            if (!ready) return@awaitEachGesture
            down.consume()
            start(hit, down.position)
            var completed = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.count { it.pressed } > 1) break
                    move(pointer.position)
                    event.changes.forEach { it.consume() }
                    if (!pointer.pressed) {
                        completed = true
                        end()
                        break
                    }
                }
            } finally {
                if (!completed) cancel()
            }
        }
    } finally {
        cancel()
    }
}
