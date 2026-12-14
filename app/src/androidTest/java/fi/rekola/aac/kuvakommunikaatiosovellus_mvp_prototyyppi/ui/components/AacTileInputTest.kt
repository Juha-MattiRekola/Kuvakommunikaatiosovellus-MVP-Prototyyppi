package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.StarterVocabulary
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.InputPolicy
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.TouchInputGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AacTileInputTest {
    @get:Rule val compose = createComposeRule()
    private var activations = 0
    private var edits = 0
    private var selections = 0
    private var dragStarts = 0
    private var dragEnds = 0
    private var dragPosition = Offset.Zero
    private lateinit var guard: TouchInputGuard

    @Test fun heldCardActivatesBeforeLiftAndOnlyOnce() {
        showTile(1000)
        val tile = tile()
        tile.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(500, ignoreFrameDuration = true)
        val progress = compose.onNode(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true,
        ).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertTrue("Expected approximately half-filled hold progress, was $progress", progress in 0.45f..0.55f)
        compose.mainClock.advanceTimeBy(499, ignoreFrameDuration = true)
        compose.runOnIdle { assertEquals(0, activations) }
        compose.mainClock.advanceTimeBy(1, ignoreFrameDuration = true)
        compose.runOnIdle { assertEquals(1, activations) }
        compose.mainClock.advanceTimeBy(2000)
        tile.performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, activations) }
    }

    @Test fun heldFolderAlsoActivatesBeforeLift() {
        showTile(1000, folder = true)
        tile().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(1, activations) }
        tile().performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, activations) }
    }

    @Test fun activatedHoldKeepsGlobalPointerLockEvenWhenDraggedAfterActivation() {
        showTile(1000)
        tile().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        tile().performTouchInput { moveBy(Offset(60.dp.toPx(), 0f)) }
        compose.runOnIdle {
            assertEquals(1, activations)
            assertFalse(guard.onPress(2, InputPolicy(0, 0)))
        }
        tile().performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(1, activations)
            assertTrue(guard.onPress(2, InputPolicy(0, 0)))
            guard.cancelPress(2)
        }
    }

    @Test fun earlyLiftCancelsPendingTimeout() {
        showTile(1000)
        tile().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(500)
        tile().performTouchInput { up() }
        compose.mainClock.advanceTimeBy(2000)
        compose.runOnIdle { assertEquals(0, activations) }
    }

    @Test fun movementInsideTileDoesNotCancelHold() {
        showTile(1000)
        tile().performTouchInput {
            down(center)
            moveBy(Offset(60.dp.toPx(), 0f))
        }
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(1, activations) }
        tile().performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, activations) }
    }

    @Test fun movingOutsideTileCancelsHold() {
        showTile(1000)
        tile().performTouchInput {
            down(center)
            moveTo(Offset(-1f, center.y))
        }
        compose.mainClock.advanceTimeBy(1500)
        tile().performTouchInput { up() }
        compose.runOnIdle { assertEquals(0, activations) }
    }

    @Test fun scrollingCancelsHeldTile() {
        showTile(1000)
        tile().performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(1500)
        compose.runOnIdle { assertEquals(0, activations) }
    }

    @Test fun zeroDelayTapRemainsImmediateAndDragDoesNotSelect() {
        showTile(0)
        tile().performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, activations) }
        tile().performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(1, activations) }
    }

    @Test fun editModeKeepsTapDoubleTapAndLongPressWithoutHoldDelay() {
        showTile(5000, edit = true)
        compose.mainClock.autoAdvance = true
        tile().performTouchInput { click() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(1, activations) }
        tile().performTouchInput { doubleClick() }
        compose.mainClock.advanceTimeBy(500)
        compose.runOnIdle { assertEquals(1, edits) }
        tile().performTouchInput { longClick() }
        compose.runOnIdle {
            assertEquals(1, selections)
            assertEquals(1, activations)
        }
    }

    @Test fun editLongHoldCanDragOutsideTileWithoutTapOrDoubleTap() {
        showTile(0, edit = true, drag = true)
        tile().performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        compose.runOnIdle { assertEquals(1, dragStarts) }
        tile().performTouchInput { moveTo(Offset(center.x, height + 60f)); up() }
        compose.runOnIdle {
            assertEquals(1, dragEnds)
            assertTrue(dragPosition.y > 240)
            assertEquals(0, activations)
            assertEquals(0, edits)
            assertEquals(0, selections)
        }
    }

    private fun tile() = compose.onNodeWithTag("tile")

    private fun showTile(minMs: Long, folder: Boolean = false, edit: Boolean = false, drag: Boolean = false) {
        guard = TouchInputGuard { compose.mainClock.currentTime }
        val activation = AacActivation(
            begin = { guard.onPress(it, InputPolicy(minMs, 0)) },
            cancel = guard::cancelPress,
            release = {
                if (guard.onRelease(it)) {
                    activations++
                    guard.finishActivation()
                }
            },
            accessible = { activations++ },
            hold = {
                if (guard.onHold(it)) {
                    activations++
                    guard.finishActivation()
                }
            },
        )
        compose.setContent {
            MaterialTheme {
                Column(Modifier.size(280.dp, 400.dp).verticalScroll(rememberScrollState())) {
                    val modifier = Modifier.size(240.dp).testTag("tile")
                    val editActions = if (edit) TileEditActions({ edits++ }, { selections++ },
                        drag = if (drag) TileDragActions({ dragStarts++ }, { dragPosition = it }, { dragEnds++ }, {}) else null) else null
                    if (folder) FolderTile(
                        FolderWithImages(StarterVocabulary.folders.first(), emptyList()),
                        activation, minMs, modifier, editActions,
                    ) else PictureCardTile(
                        CardWithImages(StarterVocabulary.cards.first(), emptyList()),
                        activation, minMs, modifier, editActions = editActions,
                    )
                    Spacer(Modifier.height(800.dp))
                }
            }
        }
        compose.mainClock.autoAdvance = false
    }
}
