package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords.Rectangle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class VsdSuggestedHotspotMapperTest {
    @Test fun `clips edges and converts each axis in upright image space`() {
        val boxes = listOf(DetectionBox(-30, 25, 100, 110, "Plant"), DetectionBox(150, 0, 240, 50))
        val result = VsdSuggestedHotspotMapper.map(200, 100, boxes)
        assertEquals(VsdSuggestion(1, "Kasvi", Rectangle(0f, .25f, .5f, .75f)), result.first())
        assertEquals(VsdSuggestion(2, "Kohde 2", Rectangle(.75f, 0f, .25f, .5f)), result.last())
    }

    @Test fun `removes slivers tiny boxes duplicates and whole scene before numbering`() {
        val result = VsdSuggestedHotspotMapper.map(1000, 1000, listOf(
            DetectionBox(10, 10, 50, 50), DetectionBox(10, 10, 20, 990),
            DetectionBox(100, 100, 50, 50), DetectionBox(-100, -100, -1, 100),
            DetectionBox(0, 0, 990, 990), DetectionBox(100, 100, 500, 500, "Food"),
            DetectionBox(110, 110, 490, 490), DetectionBox(500, 100, 900, 500, "Unknown"),
        ))
        assertEquals(listOf("Ruoka", "Kohde 2"), result.map { it.label })
    }

    @Test fun `maps default categories without native detector and coordinates survive JSON`() = runTest {
        val detector = VsdObjectDetector { path ->
            assertEquals("images/test.jpg", path)
            VsdSuggestedHotspotMapper.map(600, 200,
                listOf("Fashion good", "Home good", "Place", "Plant", "Food", null).mapIndexed { i, category ->
                    DetectionBox(i * 100, 30, (i + 1) * 100, 200, category)
                })
        }
        val result = detector.detect("images/test.jpg")
        assertEquals(listOf("Vaate", "Esine", "Paikka", "Kasvi", "Ruoka", "Kohde 6"), result.map { it.label })
        result.forEach { (_, _, coords) ->
            assertEquals(coords, VsdGeometry.decode(coords.shapeType, VsdGeometry.encode(coords)))
        }
    }
}
