package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CameraCaptureMode { SQUARE_CARD, VSD_SCENE }

internal data class CameraCrop(val left: Int, val top: Int, val width: Int, val height: Int = width) {
    val side: Int get() = width
}

internal object CameraCropGeometry {
    const val GUIDE_FRACTION = .9f

    /** Map the centered guide through PreviewView's FILL_CENTER transform. */
    fun crop(imageWidth: Int, imageHeight: Int, viewWidth: Int, viewHeight: Int,
        mode: CameraCaptureMode = CameraCaptureMode.SQUARE_CARD): CameraCrop {
        require(min(min(imageWidth, imageHeight), min(viewWidth, viewHeight)) > 0)
        val scale = max(viewWidth.toDouble() / imageWidth, viewHeight.toDouble() / imageHeight)
        val guideWidth = if (mode == CameraCaptureMode.SQUARE_CARD) min(viewWidth, viewHeight) else viewWidth
        val guideHeight = if (mode == CameraCaptureMode.SQUARE_CARD) min(viewWidth, viewHeight) else viewHeight
        val width = (guideWidth * GUIDE_FRACTION / scale).roundToInt().coerceIn(1, imageWidth)
        val height = (guideHeight * GUIDE_FRACTION / scale).roundToInt().coerceIn(1, imageHeight)
        return CameraCrop((imageWidth - width) / 2, (imageHeight - height) / 2, width, height)
    }
}
