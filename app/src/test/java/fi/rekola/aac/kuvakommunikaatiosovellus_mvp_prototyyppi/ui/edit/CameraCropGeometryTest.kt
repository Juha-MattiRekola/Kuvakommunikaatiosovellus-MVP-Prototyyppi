package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraCropGeometryTest {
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
