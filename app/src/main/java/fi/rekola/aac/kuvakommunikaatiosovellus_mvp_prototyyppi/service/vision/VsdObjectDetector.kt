package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision

import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdHotspotCoords.Rectangle

/** Tunnistaa kohteita paikallisesta kuvasta. Rajapinta ei edellytä Androidia eikä verkkoyhteyttä. */
fun interface VsdObjectDetector {
    suspend fun detect(relativePath: String): List<VsdSuggestion>
}

/** Väliaikainen kehys, jota ei tallenneta ennen käyttäjän valintaa. */
data class VsdSuggestion(val number: Int, val label: String, val coords: Rectangle)

internal data class DetectionBox(
    val left: Int, val top: Int, val right: Int, val bottom: Int, val category: String? = null,
)

/** Muuntaa oikein päin olevan kuvan pikselit suhteellisiksi ilman näytön zoomausta tai reunuksia. */
internal object VsdSuggestedHotspotMapper {
    fun map(width: Int, height: Int, boxes: List<DetectionBox>): List<VsdSuggestion> {
        require(width > 0 && height > 0)
        val result = mutableListOf<VsdSuggestion>()
        for (box in boxes) {
            val x = box.left.coerceIn(0, width).toFloat() / width
            val y = box.top.coerceIn(0, height).toFloat() / height
            val w = box.right.coerceIn(0, width).toFloat() / width - x
            val h = box.bottom.coerceIn(0, height).toFloat() / height - y
            // Hylkää kapeat suikaleet sekä alle puolen prosentin ja lähes koko kuvan alueet.
            if (w < .04f || h < .04f || w * h < .005f || w * h >= .9f) continue
            val rect = Rectangle(x, y, w, h)
            if (result.any { overlaps(it.coords, rect) }) continue
            val number = result.size + 1
            val label = when (box.category?.trim()?.lowercase()) {
                "fashion good", "fashion goods" -> "Vaate"
                "home good", "home goods" -> "Esine"
                "food" -> "Ruoka"
                "place" -> "Paikka"
                "plant" -> "Kasvi"
                else -> "Kohde $number"
            }
            result += VsdSuggestion(number, label, rect)
        }
        return result
    }

    // IoU sallii pienen erillisen kohteen suuremman sisällä mutta poistaa lähes samat kehykset.
    private fun overlaps(a: Rectangle, b: Rectangle): Boolean {
        val w = minOf(a.x + a.width, b.x + b.width) - maxOf(a.x, b.x)
        val h = minOf(a.y + a.height, b.y + b.height) - maxOf(a.y, b.y)
        val intersection = w.coerceAtLeast(0f) * h.coerceAtLeast(0f)
        return intersection >= .5f * (a.width * a.height + b.width * b.height - intersection)
    }
}
