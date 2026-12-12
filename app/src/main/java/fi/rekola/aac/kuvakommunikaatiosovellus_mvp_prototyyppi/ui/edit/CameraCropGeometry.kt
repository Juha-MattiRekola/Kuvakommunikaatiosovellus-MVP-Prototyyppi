package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class CameraCrop(val left: Int, val top: Int, val side: Int)

internal object CameraCropGeometry {
    const val GUIDE_FRACTION = .9f

    /** Map the centered guide through PreviewView's FILL_CENTER transform. */
    fun crop(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int): CameraCrop {
        require(min(min(imageWidth, imageHeight), min(viewWidth, viewHeight)) > 0)
        val scale = max(viewWidth.toDouble() / imageWidth, viewHeight.toDouble() / imageHeight)
        val side = (min(viewWidth, viewHeight) * GUIDE_FRACTION / scale).roundToInt()
            .coerceIn(1, min(imageWidth, imageHeight))
        return CameraCrop((imageWidth - side) / 2, (imageHeight - side) / 2, side)
    }
}
