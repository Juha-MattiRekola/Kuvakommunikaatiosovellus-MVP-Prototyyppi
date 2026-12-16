package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdSuggestion
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacActivation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VsdSceneGestureTest {
    @get:Rule val compose = createComposeRule()
    private var tool by mutableStateOf<String?>(null)
    private var adjusting by mutableStateOf<Long?>(null)
    private var zoom by mutableStateOf(VsdZoomTransform())
    private val drawn = mutableListOf<VsdHotspotCoords>()
    private val adjusted = mutableListOf<VsdHotspotCoords>()
    private val points = mutableListOf<VsdPoint>()
    private var selections = 0
    private var suggestions by mutableStateOf(emptyList<VsdSuggestion>())
    private val accepted = mutableListOf<VsdSuggestion>()

    @Test fun zoomedSuggestionTakesPriorityButDrawingDoesNotAcceptIt() {
        val candidate = VsdSuggestion(1, "Kasvi", VsdHotspotCoords.Rectangle(.55f, .4f, .1f, .2f))
        suggestions = listOf(candidate)
        zoom = VsdZoomTransform(2f)
        showScene()
        scene().performTouchInput { click(Offset(width * .7f, height * .5f)) }
        compose.runOnIdle {
            assertEquals(listOf(candidate), accepted)
            assertEquals(0, selections)
            tool = "FREEFORM"
        }
        compose.mainClock.advanceTimeByFrame()
        scene().performTouchInput { click(Offset(width * .7f, height * .5f)) }
        compose.runOnIdle {
            assertEquals(1, accepted.size)
            assertEquals(1, points.size)
        }
    }

    @Test(timeout = 60_000) fun pinchCancelsEverySingleFingerEditingPhaseUntilAllFingersLift() {
        showScene()
        for (phase in listOf("RECTANGLE", "CIRCLE", "FREEFORM", "ADJUST", "SELECT")) {
            compose.runOnIdle {
                tool = phase.takeIf { it in listOf("RECTANGLE", "CIRCLE", "FREEFORM") }
                adjusting = 1L.takeIf { phase == "ADJUST" }
                zoom = VsdZoomTransform()
            }
            compose.mainClock.advanceTimeByFrame()
            scene().performTouchInput {
                down(0, Offset(width * .4f, height * .4f))
                moveTo(0, Offset(width * .45f, height * .45f))
                down(1, Offset(width * .65f, height * .65f))
                updatePointerTo(0, Offset(width * .25f, height * .25f))
                updatePointerTo(1, Offset(width * .85f, height * .85f))
                move()
                up(1)
                moveTo(0, Offset(width * .35f, height * .35f))
                up(0)
            }
            compose.runOnIdle {
                assertTrue("$phase must allow zooming", zoom.scale > 1f)
                assertTrue("$phase must not draw", drawn.isEmpty())
                assertTrue("$phase must not change a shape", adjusted.isEmpty())
                assertTrue("$phase must not add a point", points.isEmpty())
                assertEquals(0, selections)
            }
        }
        compose.runOnIdle { tool = "FREEFORM"; adjusting = null }
        compose.mainClock.advanceTimeByFrame()
        scene().performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(1, points.size) }
    }

    @Test fun twoFingerPanMovesOnlyViewportDuringFreeformAndAdjustment() {
        showScene()
        for (adjust in listOf(false, true)) {
            compose.runOnIdle {
                zoom = VsdZoomTransform(2f)
                tool = if (adjust) null else "FREEFORM"
                adjusting = if (adjust) 1L else null
            }
            compose.mainClock.advanceTimeByFrame()
            scene().performTouchInput {
                down(0, Offset(width * .4f, height * .4f))
                down(1, Offset(width * .6f, height * .6f))
                updatePointerTo(0, Offset(width * .5f, height * .45f))
                updatePointerTo(1, Offset(width * .7f, height * .65f))
                move()
                up(0); up(1)
            }
            compose.runOnIdle {
                assertEquals(2f, zoom.scale, .001f)
                assertTrue(zoom.panX > 0f && zoom.panY > 0f)
                assertTrue(points.isEmpty())
                assertTrue(adjusted.isEmpty())
            }
        }
    }

    @Test fun zoomedTapAndRectangleUseRenderedCoordinates() {
        showScene()
        compose.runOnIdle { zoom = VsdZoomTransform(2f, 20f, -10f); tool = "FREEFORM" }
        compose.mainClock.advanceTimeByFrame()
        var expectedX = 0f
        var expectedY = 0f
        scene().performTouchInput {
            expectedX = (width * .3f + width * .5f - 20f) / (width * 2f)
            expectedY = (height * .4f + height * .5f + 10f) / (height * 2f)
            click(Offset(width * .3f, height * .4f))
        }
        compose.runOnIdle {
            assertEquals(expectedX, points.single().x, .001f)
            assertEquals(expectedY, points.single().y, .001f)
            tool = "RECTANGLE"
        }
        compose.mainClock.advanceTimeByFrame()
        scene().performTouchInput { click(Offset(width * .3f, height * .4f)) }
        compose.runOnIdle {
            val rect = drawn.single() as VsdHotspotCoords.Rectangle
            assertEquals(expectedX, rect.x, .001f)
            assertEquals(expectedY, rect.y, .001f)
        }
    }

    @Test fun singleFingerAdjustmentCommitsOnlyOnLift() {
        showScene()
        compose.runOnIdle { adjusting = 1L; zoom = VsdZoomTransform(2f) }
        compose.mainClock.advanceTimeByFrame()
        scene().performTouchInput { down(center); moveBy(Offset(20f, 10f)) }
        compose.runOnIdle { assertTrue(adjusted.isEmpty()) }
        scene().performTouchInput { up() }
        compose.runOnIdle { assertEquals(1, adjusted.size) }
    }

    private fun scene() = compose.onNodeWithTag("scene")

    private fun showScene() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.size(320.dp, 480.dp).verticalScroll(rememberScrollState())) {
                    VsdScene("icon:home", listOf(VsdHotspotEntity(
                        id = 1, folderId = 1, label = "Alue", coordsJson = "[0.3,0.3,0.4,0.4]",
                    )), Modifier.size(300.dp).testTag("scene"),
                        editing = true, drawTool = tool, adjustId = adjusting,
                        suggestions = suggestions, onSuggestion = { accepted += it },
                        zoom = zoom, onZoom = { zoom = it },
                        onDraw = { drawn += it }, onFreePoint = { points += it },
                        onAdjust = { _, coords -> adjusted += coords },
                        activation = { AacActivation({ true }, {}, {}, { selections++ }) })
                    Spacer(Modifier.height(800.dp))
                }
                compose.mainClock.autoAdvance = false
            }
        }
    }
}
