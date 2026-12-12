package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraCropGeometryTest {
    @Test fun sceneGuideUsesFullPortraitViewportAspectRatio() {
        val scene = CameraCropGeometry.crop(3000, 4000, 1080, 1920, CameraCaptureMode.VSD_SCENE)
        assertEquals(CameraCrop(487, 200, 2025, 3600), scene)
        assertEquals(1080.0 / 1920, scene.width.toDouble() / scene.height, .0001)
        val square = CameraCropGeometry.crop(3000, 4000, 1080, 1920, CameraCaptureMode.SQUARE_CARD)
        assertEquals(square.width, square.height)
        org.junit.Assert.assertTrue(scene.height > square.height)
    }

    @Test fun sceneGuideUsesFullLandscapeAndSharedViewportWithoutSecondCrop() {
        assertEquals(CameraCrop(200, 487, 3600, 2025),
            CameraCropGeometry.crop(4000, 3000, 1920, 1080, CameraCaptureMode.VSD_SCENE))
        assertEquals(CameraCrop(100, 175, 1800, 3150),
            CameraCropGeometry.crop(2000, 3500, 400, 700, CameraCaptureMode.VSD_SCENE))
        assertEquals(CameraCrop(50, 50, 900),
            CameraCropGeometry.crop(1000, 1000, 500, 500, CameraCaptureMode.VSD_SCENE))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidViewportIsRejected() {
        CameraCropGeometry.crop(3000, 4000, 0, 1920, CameraCaptureMode.VSD_SCENE)
    }

    @Test fun portraitGuideMatchesFillCenterViewport() {
        assertEquals(CameraCrop(487, 987, 2025), CameraCropGeometry.crop(3000, 4000, 1080, 1920))
    }

    @Test fun landscapeGuideMatchesFillCenterViewport() {
        assertEquals(CameraCrop(987, 487, 2025), CameraCropGeometry.crop(4000, 3000, 1920, 1080))
    }

    @Test fun sharedViewportCropRetainsExactlyNinetyPercentOfShortSide() {
        assertEquals(CameraCrop(100, 850, 1800), CameraCropGeometry.crop(2000, 3500, 400, 700))
        assertEquals(CameraCrop(850, 100, 1800), CameraCropGeometry.crop(3500, 2000, 700, 400))
    }

    @Test fun squareGuideIsCentered() {
        assertEquals(CameraCrop(50, 50, 900), CameraCropGeometry.crop(1000, 1000, 500, 500))
    }
}
