package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.usage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.VsdGeometry
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.symbol

@Composable
internal fun VsdMessageThumbnail(thumbnail: VsdThumbnail, modifier: Modifier) {
    val context = LocalContext.current
    val painter: Painter
    val failed: Boolean
    if (thumbnail.imagePath.startsWith("icon:")) {
        painter = rememberVectorPainter(symbol(thumbnail.imagePath.removePrefix("icon:")))
        failed = false
    } else {
        val file = remember(thumbnail.imagePath, context) {
            try { Result.success(MediaStorageManager(context).resolve(thumbnail.imagePath)) }
            catch (error: IllegalArgumentException) { Result.failure(error) }
        }
        val asyncPainter = rememberAsyncImagePainter(
            ImageRequest.Builder(context).data(file.getOrNull()).size(1024).build())
        val state by asyncPainter.state.collectAsState()
        painter = asyncPainter
        failed = file.isFailure || state is AsyncImagePainter.State.Error
    }
    Box(modifier.clip(RoundedCornerShape(8.dp))) {
        if (failed) {
            Text("Kuvaa ei voi näyttää")
        } else Canvas(Modifier.fillMaxSize()) {
            val intrinsic = painter.intrinsicSize
            if (intrinsic.width.isFinite() && intrinsic.height.isFinite() &&
                intrinsic.width > 0 && intrinsic.height > 0) {
                val bounds = VsdGeometry.thumbnailBounds(thumbnail.coords, intrinsic.width, intrinsic.height)
                // Coil pitää näytteistetyn kuvan välimuistissa; rajaus ei luo uusia bittikarttoja.
                val scale = minOf(size.width / (bounds.width * intrinsic.width),
                    size.height / (bounds.height * intrinsic.height))
                val full = Size(intrinsic.width * scale, intrinsic.height * scale)
                val left = (size.width - bounds.width * full.width) / 2 - bounds.x * full.width
                val top = (size.height - bounds.height * full.height) / 2 - bounds.y * full.height
                val cropLeft = (size.width - bounds.width * full.width) / 2
                val cropTop = (size.height - bounds.height * full.height) / 2
                clipRect(cropLeft, cropTop, size.width - cropLeft, size.height - cropTop) {
                    translate(left, top) { with(painter) { draw(full) } }
                }
            }
        }
    }
}
