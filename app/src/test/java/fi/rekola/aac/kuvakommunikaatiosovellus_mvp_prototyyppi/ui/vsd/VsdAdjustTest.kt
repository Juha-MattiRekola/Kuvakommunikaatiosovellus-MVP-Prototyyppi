package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdImageRect
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdPoint
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdZoomTransform
import org.junit.Assert.*
import org.junit.Test

class VsdAdjustTest {
    @Test fun zoomedHandlesKeep32PixelHitRadiusAndUseImageRelativeDragDistance() {
        for (scale in listOf(1f, 2f, 3.5f)) {
            val rect = VsdZoomTransform(scale, 17f, -9f).imageRect(image)
            val handles = adjustHandles(rectangle, rect)
            val corner = handles[4]
            assertEquals(4, VsdGeometry.nearestHandle(handles.map { it.x to it.y }, corner.x + 32f, corner.y, 32f))
            assertNull(VsdGeometry.nearestHandle(handles.map { it.x to it.y }, corner.x + 32.1f, corner.y, 32f))
            val moved = adjustedCoords(rectangle, null, 20f / rect.width, 10f / rect.height, rect)!!
            val before = VsdGeometry.bounds(rectangle, rect)
            val after = VsdGeometry.bounds(moved, rect)
            assertEquals(20f, after.x - before.x, .001f)
            assertEquals(10f, after.y - before.y, .001f)
        }
    }

    private val image = VsdImageRect(0f, 0f, 200f, 100f)
    private val rectangle = VsdHotspotCoords.Rectangle(.2f, .2f, .4f, .4f)

    @Test fun rectangleHasEightHandlesAndCornerResizes() {
        assertEquals(8, adjustHandles(rectangle, image).size)
        val resized = adjustedCoords(rectangle, 4, .1f, .1f, image) as VsdHotspotCoords.Rectangle
        assertEquals(.2f, resized.x, 1e-5f)
        assertEquals(.5f, resized.width, 1e-5f)
        assertEquals(.5f, resized.height, 1e-5f)
    }

    @Test fun movingKeepsShapeInsideImage() {
        val moved = adjustedCoords(rectangle, null, .9f, -.9f, image) as VsdHotspotCoords.Rectangle
        assertEquals(.6f, moved.x, 1e-5f)
        assertEquals(0f, moved.y, 1e-5f)
        assertEquals(.4f, moved.width, 1e-5f)
    }

    @Test fun circleRadiusAndFreeformPointCanBeAdjusted() {
        val circle = VsdHotspotCoords.Circle(.5f, .5f, .2f)
        val bigger = adjustedCoords(circle, 1, 0f, .1f, image) as VsdHotspotCoords.Circle
        assertEquals(.3f, bigger.radius, 1e-4f)
        val free = VsdHotspotCoords.Freeform(listOf(VsdPoint(.1f, .1f), VsdPoint(.9f, .1f), VsdPoint(.5f, .8f)))
        val adjusted = adjustedCoords(free, 2, 0f, .1f, image) as VsdHotspotCoords.Freeform
        assertEquals(.9f, adjusted.points[2].y, 1e-5f)
        assertNull(adjustedCoords(free, 2, -.4f, -.7f, image))
    }
}