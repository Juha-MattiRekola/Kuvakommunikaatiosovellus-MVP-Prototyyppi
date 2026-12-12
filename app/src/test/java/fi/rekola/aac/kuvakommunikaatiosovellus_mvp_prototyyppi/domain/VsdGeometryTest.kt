package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.junit.Assert.*
import org.junit.Test

class VsdGeometryTest {
    @Test fun newRectanglesHaveLargeMinimumSizeEvenAtImageEdges() {
        for (point in listOf(VsdPoint(0f, 0f), VsdPoint(.5f, .5f), VsdPoint(1f, 1f))) {
            val shape = VsdGeometry.initialRectangle(point, point)
            assertEquals(.32f, shape.width, .00001f)
            assertEquals(.28f, shape.height, .00001f)
            assertTrue(shape.x >= 0 && shape.x + shape.width <= 1f)
            assertTrue(shape.y >= 0 && shape.y + shape.height <= 1f)
        }
        val large = VsdGeometry.initialRectangle(VsdPoint(.1f, .1f), VsdPoint(.9f, .8f))
        assertEquals(.8f, large.width, .00001f)
        assertEquals(.7f, large.height, .00001f)
    }

    @Test fun newCirclesClampLargeRadiusInsideBothImageOrientations() {
        for ((w, h) in listOf(400f to 200f, 200f to 400f)) {
            val image = VsdImageRect(20f, 30f, w, h)
            for (point in listOf(VsdPoint(0f, 0f), VsdPoint(.5f, .5f), VsdPoint(1f, 1f))) {
                val shape = VsdGeometry.initialCircle(point, point, image)
                assertEquals(.18f, shape.radius, .00001f)
                val b = VsdGeometry.bounds(shape, image)
                assertTrue(b.x >= image.x - .001f && b.y >= image.y - .001f)
                assertTrue(b.x + b.width <= image.x + w + .001f)
                assertTrue(b.y + b.height <= image.y + h + .001f)
            }
        }
    }

    @Test fun nearestHandleWinsWithinFull32PixelRadiusInsteadOfMovingRegion() {
        val handles = listOf(0f to 0f, 50f to 0f, 100f to 0f)
        assertEquals(1, VsdGeometry.nearestHandle(handles, 30f, 0f, 32f))
        assertEquals(0, VsdGeometry.nearestHandle(handles, 0f, 32f, 32f))
        assertNull(VsdGeometry.nearestHandle(handles, 0f, 32.1f, 32f))
        assertNull(VsdGeometry.nearestHandle(emptyList(), 0f, 0f, 32f))
    }

    @Test fun thumbnailBoundsIncludeMarginAndClampAllShapes() {
        val box = VsdGeometry.thumbnailBounds(VsdHotspotCoords.Rectangle(.1f, .2f, .3f, .4f), 400f, 200f)
        assertEquals(.03f, box.x, .00001f)
        assertEquals(.13f, box.y, .00001f)
        assertEquals(.44f, box.width, .00001f)
        assertEquals(.54f, box.height, .00001f)
        val circle = VsdGeometry.thumbnailBounds(VsdHotspotCoords.Circle(.5f, .5f, .2f), 400f, 200f, 0f)
        assertEquals(.4f, circle.x, .00001f)
        assertEquals(.3f, circle.y, .00001f)
        assertEquals(.2f, circle.width, .00001f)
        assertEquals(.4f, circle.height, .00001f)
        val polygon = VsdHotspotCoords.Freeform(listOf(VsdPoint(0f, 0f), VsdPoint(1f, 0f), VsdPoint(1f, 1f)))
        listOf(polygon, VsdHotspotCoords.Rectangle(0f, 0f, 1f, 1f)).forEach {
            assertEquals(VsdImageRect(0f, 0f, 1f, 1f), VsdGeometry.thumbnailBounds(it, 200f, 400f))
        }
    }

    private val rectangle = VsdHotspotCoords.Rectangle(.1f, .2f, .3f, .4f)
    private val circle = VsdHotspotCoords.Circle(.5f, .5f, .2f)
    private val polygon = VsdHotspotCoords.Freeform(listOf(
        VsdPoint(.1f, .1f), VsdPoint(.9f, .1f), VsdPoint(.5f, .5f), VsdPoint(.9f, .9f), VsdPoint(.1f, .9f),
    ))

    @Test fun allShapesRoundTripWithLegacyAliases() {
        listOf(rectangle, circle, polygon).forEach {
            assertEquals(it, VsdGeometry.decode(it.shapeType, VsdGeometry.encode(it)))
        }
        assertEquals(rectangle, VsdGeometry.decode("RECT", "[0.1,0.2,0.3,0.4]"))
        assertEquals(polygon, VsdGeometry.decode("POLYGON", VsdGeometry.encode(polygon)))
        assertEquals(circle, VsdGeometry.decode("CIRCLE", "[0.5,0.5,0.2]"))
        assertEquals(VsdHotspotCoords.Freeform(listOf(VsdPoint(0f, 0f), VsdPoint(1f, 0f), VsdPoint(0f, 1f))),
            VsdGeometry.decode("FREEFORM", """[[0,0],[1,0],[0,1]]"""))
    }

    @Test fun rectangleIncludesEdgesAndRejectsOutside() {
        assertTrue(hit(rectangle, .2f, .4f))
        assertTrue(hit(rectangle, .1f, .2f))
        assertTrue(hit(rectangle, .4f, .6f))
        assertFalse(hit(rectangle, .09f, .4f))
        assertFalse(hit(rectangle, .2f, .61f))
    }

    @Test fun circleHitAndDrawUseShorterImageSideInBothOrientations() {
        assertTrue(hit(circle, .5f, .5f))
        assertTrue(hit(circle, .6f, .5f))
        assertFalse(hit(circle, .61f, .5f))
        assertTrue(VsdGeometry.contains(circle, VsdPoint(.5f, .7f), 400f, 200f))
        assertFalse(VsdGeometry.contains(circle, VsdPoint(.5f, .71f), 400f, 200f))
        val wide = VsdGeometry.bounds(circle, VsdImageRect(20f, 30f, 400f, 200f))
        assertEquals(80f, wide.width, .001f)
        assertEquals(wide.width, wide.height, .001f)
        val tall = VsdGeometry.bounds(circle, VsdImageRect(0f, 0f, 200f, 400f))
        assertEquals(80f, tall.width, .001f)
        assertTrue(VsdGeometry.contains(circle, VsdPoint(.7f, .5f), 200f, 400f))
        assertFalse(VsdGeometry.contains(circle, VsdPoint(.5f, .61f), 200f, 400f))
    }

    @Test fun concavePolygonRayCastingIncludesBoundaryAndExcludesNotch() {
        assertTrue(hit(polygon, .2f, .5f))
        assertTrue(hit(polygon, .5f, .5f))
        assertTrue(hit(polygon, .1f, .4f))
        assertFalse(hit(polygon, .8f, .5f))
        assertFalse(hit(polygon, .95f, .5f))
        assertEquals(hit(polygon, .2f, .5f),
            hit(VsdHotspotCoords.Freeform(polygon.points.reversed()), .2f, .5f))
    }

    @Test fun fitPreservesAspectAndCentersLetterboxingOnEveryScreen() {
        val portrait = VsdGeometry.fit(1600f, 900f, 600f, 1000f)
        assertEquals(600f, portrait.width, .001f)
        assertEquals(337.5f, portrait.height, .001f)
        assertEquals(331.25f, portrait.y, .001f)
        assertNull(portrait.relative(300f, 100f))
        assertEquals(VsdPoint(.5f, .5f), portrait.relative(300f, 500f))
        val landscape = VsdGeometry.fit(900f, 1600f, 1000f, 600f)
        assertEquals(337.5f, landscape.width, .001f)
        assertEquals(331.25f, landscape.x, .001f)
        assertEquals(600f, landscape.height, .001f)
        listOf(600f to 1000f, 1000f to 600f, 2560f to 1600f, 320f to 480f).forEach { (w, h) ->
            val fit = VsdGeometry.fit(1600f, 900f, w, h)
            val bounds = VsdGeometry.bounds(rectangle, fit)
            val center = fit.relative(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2)!!
            assertTrue(VsdGeometry.contains(rectangle, center, fit.width, fit.height))
            assertEquals(1600f / 900f, fit.width / fit.height, .00001f)
        }
    }

    @Test fun invalidShapesNonFiniteOutOfBoundsAndDegenerateDataAreRejected() {
        val invalid = listOf(
            "RECTANGLE" to """{"x":0,"y":0,"width":0,"height":1}""",
            "RECTANGLE" to """{"x":0.8,"y":0,"width":0.3,"height":1}""",
            "CIRCLE" to """{"cx":0.5,"cy":0.5,"radius":-0.1}""",
            "CIRCLE" to "[0.5,0.5,0.2] {}",
            "FREEFORM" to "[[0,0],[1,1],[0.5,0.5]]",
            "FREEFORM" to "[[0,0],[1,0]]",
            "FREEFORM" to "[[0,0],[2,0],[0,1]]",
            "UNKNOWN" to "{}",
        )
        invalid.forEach { (shape, json) ->
            try { VsdGeometry.decode(shape, json); fail("Virheellinen alue hyväksyttiin: $json") }
            catch (_: IllegalArgumentException) { }
        }
        try { VsdPoint(Float.NaN, 0f); fail() } catch (_: IllegalArgumentException) { }
        try { VsdGeometry.fit(0f, 1f, 10f, 10f); fail() } catch (_: IllegalArgumentException) { }
    }

    private fun hit(coords: VsdHotspotCoords, x: Float, y: Float) =
        VsdGeometry.contains(coords, VsdPoint(x, y), 400f, 200f)

    @Test fun rotateClockwiseKeepsShapesOnTheSameImageContent() {
        val rotated = VsdGeometry.rotateClockwise(rectangle) as VsdHotspotCoords.Rectangle
        assertEquals(.4f, rotated.x, 1e-5f)
        assertEquals(.1f, rotated.y, 1e-5f)
        assertEquals(.4f, rotated.width, 1e-5f)
        assertEquals(.3f, rotated.height, 1e-5f)
        val circleRotated = VsdGeometry.rotateClockwise(VsdHotspotCoords.Circle(.2f, .3f, .1f)) as VsdHotspotCoords.Circle
        assertEquals(.7f, circleRotated.cx, 1e-5f)
        assertEquals(.2f, circleRotated.cy, 1e-5f)
        assertEquals(.1f, circleRotated.radius, 1e-5f)
        val free = VsdGeometry.rotateClockwise(polygon) as VsdHotspotCoords.Freeform
        assertEquals(VsdPoint(.9f, .1f), free.points.first())
        var shape: VsdHotspotCoords = rectangle
        repeat(4) { shape = VsdGeometry.rotateClockwise(shape) }
        val back = shape as VsdHotspotCoords.Rectangle
        assertEquals(rectangle.x, back.x, 1e-5f); assertEquals(rectangle.y, back.y, 1e-5f)
    }
}
