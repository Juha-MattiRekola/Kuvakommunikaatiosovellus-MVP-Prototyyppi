package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.edit

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.symbol
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

@Composable
internal fun RotateImageButton(
    path: String, enabled: Boolean, vm: EditViewModel, storage: MediaStorageManager,
    accept: (String) -> Unit,
) {
    val painter = if (path.startsWith("icon:")) rememberVectorPainter(symbol(path.removePrefix("icon:"))) else null
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    EditButton("Käännä kuvaa 90°", Icons.Default.Rotate90DegreesCw, enabled, Modifier.fillMaxWidth()) {
        vm.mediaAction("Kuvan kääntäminen epäonnistui. Yritä uudelleen.") {
            withContext(NonCancellable) {
                val bitmap = painter?.let {
                    ImageBitmap(512, 512).also { image ->
                        CanvasDrawScope().draw(density, direction, Canvas(image), Size(512f, 512f)) {
                            with(it) { draw(Size(512f, 512f)) }
                        }
                    }.asAndroidBitmap()
                }
                try {
                    val rotated = storage.rotateImageClockwise(path, bitmap)
                    vm.trackMedia(listOf(rotated))
                    accept(rotated)
                } finally {
                    bitmap?.takeUnless { it.isRecycled }?.recycle()
                }
            }
        }
    }
}
