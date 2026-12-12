package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.*
import org.junit.Assert.*
import org.junit.Test

class HoldGesturePolicyTest {
    @Test fun movementInsideCardKeepsOriginalHoldDeadline() {
        var now = 0L
        val guard = TouchInputGuard { now }
        assertTrue(guard.onPress(1, InputPolicy(minPressDurationMs = 600)))
        listOf(10f to 20f, 50f to 60f, 99f to 99f).forEach { (x, y) ->
            assertFalse(HoldGesturePolicy.shouldCancel(x in 0f..100f && y in 0f..100f, false))
            now += 200
        }
        assertTrue(guard.onHold(1))
        assertFalse(guard.onRelease(1))
    }

    @Test fun leavingCardOrScrollOwnershipCancelsBeforeThreshold() {
        assertTrue(HoldGesturePolicy.shouldCancel(false, false))
        assertTrue(HoldGesturePolicy.shouldCancel(true, true))
        var now = 0L
        val guard = TouchInputGuard { now }
        guard.onPress(1, InputPolicy(minPressDurationMs = 600))
        if (HoldGesturePolicy.shouldCancel(false, false)) guard.cancelPress(1)
        now = 600
        assertFalse(guard.onHold(1))
    }

    @Test fun hotspotShapeRatherThanBoundingRectangleDeterminesCancellation() {
        val circle = VsdHotspotCoords.Circle(.5f, .5f, .2f)
        val polygon = VsdHotspotCoords.Freeform(listOf(VsdPoint(.1f, .1f),
            VsdPoint(.9f, .1f), VsdPoint(.5f, .9f)))
        listOf(circle, polygon).forEach { shape ->
            assertFalse(HoldGesturePolicy.shouldCancel(
                VsdGeometry.contains(shape, VsdPoint(.5f, .5f), 100f, 100f), false))
            assertTrue(HoldGesturePolicy.shouldCancel(
                VsdGeometry.contains(shape, VsdPoint(.9f, .9f), 100f, 100f), false))
        }
    }
}
