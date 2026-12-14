package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ReorderGestureTest {
    @get:Rule val compose = createComposeRule()
    private var starts = 0
    private var ends = 0
    private var cancelled = 0
    private var position = Offset.Zero
    private lateinit var scrollState: ScrollState

    @Test fun handleStartsImmediatelyAndTracksOutsideOriginalTile() {
        show()
        grid().performTouchInput { down(Offset(width - 12.dp.toPx(), 12.dp.toPx())) }
        compose.runOnIdle { assertEquals(1, starts) }
        grid().performTouchInput { moveTo(Offset(center.x, height + 40f)); up() }
        compose.runOnIdle { assertEquals(1, ends); assertTrue(position.y > 360) }
    }

    @Test fun bodyRequiresExactly180MsAndLiftCommitsOnce() {
        show()
        grid().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(179, ignoreFrameDuration = true)
        compose.runOnIdle { assertEquals(0, starts) }
        compose.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
        compose.runOnIdle { assertEquals(1, starts) }
        grid().performTouchInput { moveBy(Offset(20f, 20f)); up() }
        compose.runOnIdle { assertEquals(1, ends) }
    }

    @Test fun immediateMovementScrollsWithoutReordering() {
        show()
        grid().performTouchInput { swipeUp(durationMillis = 120) }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle {
            assertEquals(0, starts)
            assertEquals(0, ends)
            assertTrue(scrollState.value > 0)
        }
    }

    @Test fun earlyLiftCancelsPendingStartAndSecondPointerCancelsActiveDrag() {
        show()
        grid().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(100)
        grid().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle { assertEquals(0, starts) }
        grid().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(180, ignoreFrameDuration = true)
        grid().performTouchInput {
            down(1, center + Offset(40f, 0f))
            up(1); up(0)
        }
        compose.runOnIdle { assertEquals(1, starts); assertEquals(0, ends); assertTrue(cancelled > 0) }
    }

    private fun grid() = compose.onNodeWithTag("reorder-grid")

    private fun show() {
        compose.setContent {
            MaterialTheme {
                val scroll = rememberScrollState()
                scrollState = scroll
                Box(Modifier.size(300.dp, 360.dp).testTag("reorder-grid").pointerInput(Unit) {
                    detectReordering({ point ->
                        ReorderHit(1, false, Rect(0f, 0f, size.width.toFloat(), size.height.toFloat()),
                            point.x > size.width - 48.dp.toPx() && point.y < 48.dp.toPx())
                    }, { _, _ -> starts++ }, { position = it }, { ends++ }, { cancelled++ })
                }) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll)) { Spacer(Modifier.height(1600.dp)) }
                }
            }
        }
        compose.mainClock.autoAdvance = false
    }
}
