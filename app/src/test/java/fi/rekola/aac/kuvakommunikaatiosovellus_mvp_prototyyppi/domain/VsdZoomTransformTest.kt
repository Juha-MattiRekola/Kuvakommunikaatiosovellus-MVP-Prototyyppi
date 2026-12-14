package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.junit.Assert.*
import org.junit.Test

class VsdZoomTransformTest {
    @Test fun screenAndRelativeCoordinatesRoundTripAtEveryZoomAndOrientation() {
        for ((imageWidth, imageHeight) in listOf(1600f to 900f, 900f to 1600f)) {
            val fit = VsdGeometry.fit(imageWidth, imageHeight, 600f, 500f)
            for (scale in listOf(1f, 2f, 3.5f)) {
                val zoom = VsdZoomTransform(scale, 83f, -41f).constrained(fit, 600f, 500f)
                for (point in listOf(VsdPoint(0f, 0f), VsdPoint(.13f, .72f), VsdPoint(.5f, .5f), VsdPoint(1f, 1f))) {
                    val screen = zoom.screen(fit, point)
                    val relative = requireNotNull(zoom.relative(fit, screen.first, screen.second))
                    assertEquals(point.x, relative.x, .000001f)
                    assertEquals(point.y, relative.y, .000001f)
                    val back = zoom.screen(fit, relative)
                    assertEquals(screen.first, back.first, .001f)
                    assertEquals(screen.second, back.second, .001f)
                }
                for ((x, y) in listOf(100f to 200f, 300f to 250f, 450f to 300f)) {
                    zoom.relative(fit, x, y)?.let {
                        val back = zoom.screen(fit, it)
                        assertEquals(x, back.first, .001f)
                        assertEquals(y, back.second, .001f)
                    }
                }
                val rect = zoom.imageRect(fit)
                assertNull(zoom.relative(fit, rect.x - 1f, rect.y))
            }
        }
    }

    @Test fun knownCoordinatesMatchRenderedImageRatherThanOnlyInvertingTheSameFormula() {
        val fit = VsdGeometry.fit(800f, 400f, 400f, 400f)
        val zoom = VsdZoomTransform(2f, 50f, 0f).constrained(fit, 400f, 400f)
        assertEquals(VsdImageRect(-150f, 0f, 800f, 400f), zoom.imageRect(fit))
        assertEquals(50f to 100f, zoom.screen(fit, VsdPoint(.25f, .25f)))
        assertEquals(VsdPoint(.25f, .25f), zoom.relative(fit, 50f, 100f))
    }

    @Test fun panIsLimitedToImageAndLetterboxedAxesRemainCentered() {
        val fit = VsdGeometry.fit(800f, 400f, 400f, 400f)
        assertEquals(VsdZoomTransform(), VsdZoomTransform(1f, 999f, -999f).constrained(fit, 400f, 400f))
        assertEquals(VsdZoomTransform(2f, 200f, 0f),
            VsdZoomTransform(2f, 999f, -999f).constrained(fit, 400f, 400f))
        val zoom = VsdZoomTransform(3.5f, -999f, 999f).constrained(fit, 400f, 400f)
        assertEquals(VsdZoomTransform(3.5f, -500f, 150f), zoom)
        val rect = zoom.imageRect(fit)
        assertEquals(400f, rect.x + rect.width, .001f)
        assertEquals(0f, rect.y, .001f)
        assertEquals(VsdZoomTransform(), zoom.gesture(fit, 400f, 400f, .01f, 100f, 200f))
        assertEquals(4f, zoom.gesture(fit, 400f, 400f, 99f, 100f, 200f).scale, 0f)
    }

    @Test fun pinchKeepsTheImagePointUnderTheMovingCentroid() {
        val fit = VsdGeometry.fit(800f, 800f, 400f, 400f)
        val zoom = VsdZoomTransform(2f, 30f, -20f)
        val focus = requireNotNull(zoom.relative(fit, 160f, 170f))
        val moved = zoom.gesture(fit, 400f, 400f, 1.5f, 160f, 170f, 25f, -15f)
        val screen = moved.screen(fit, focus)
        assertEquals(185f, screen.first, .001f)
        assertEquals(155f, screen.second, .001f)
    }

    @Test fun zoomedBoundingBoxesMatchScreenAndThumbnailsRemainImageRelative() {
        val fit = VsdGeometry.fit(1600f, 900f, 600f, 500f)
        val shapes = listOf(
            VsdHotspotCoords.Rectangle(.1f, .2f, .3f, .4f),
            VsdHotspotCoords.Circle(.5f, .5f, .18f),
            VsdHotspotCoords.Freeform(listOf(VsdPoint(.1f, .2f), VsdPoint(.9f, .3f), VsdPoint(.5f, .8f))),
        )
        for (shape in shapes) for (scale in listOf(1f, 2f, 3.5f)) {
            val zoom = VsdZoomTransform(scale, 50f, -20f).constrained(fit, 600f, 500f)
            val base = VsdGeometry.bounds(shape, fit)
            val rect = zoom.imageRect(fit)
            val bounds = VsdGeometry.bounds(shape, rect)
            assertEquals(base.width * scale, bounds.width, .001f)
            assertEquals(base.height * scale, bounds.height, .001f)
            assertEquals(rect.x + (base.x - fit.x) * scale, bounds.x, .001f)
            assertEquals(rect.y + (base.y - fit.y) * scale, bounds.y, .001f)
            val crop = VsdGeometry.thumbnailBounds(shape, fit.width, fit.height)
            val zoomCrop = VsdGeometry.thumbnailBounds(shape, rect.width, rect.height)
            assertEquals(crop.x, zoomCrop.x, .000001f)
            assertEquals(crop.y, zoomCrop.y, .000001f)
            assertEquals(crop.width, zoomCrop.width, .000001f)
            assertEquals(crop.height, zoomCrop.height, .000001f)
        }
    }

    @Test fun invalidZoomAndPanAreRejected() {
        for (scale in listOf(0f, .9f, 4.1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { VsdZoomTransform(scale) }
        }
        assertThrows(IllegalArgumentException::class.java) { VsdZoomTransform(panX = Float.NaN) }
    }
}
