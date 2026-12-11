package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

fun Modifier.scanHighlight(active: Boolean): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(active) { if (active) requester.bringIntoView() }
    this.bringIntoViewRequester(requester).semantics {
        if (active) stateDescription = "Skannausvuorossa"
    }.drawWithContent {
        drawContent()
        if (active) {
            val inset = 6.dp.toPx()
            val outline = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f))
            drawRect(Color.Black, Offset(inset, inset), outline, style = Stroke(12.dp.toPx()))
            drawRect(Color.White, Offset(inset, inset), outline, style = Stroke(7.dp.toPx()))
            drawRect(Color(0xFFFFD600), Offset(inset, inset), outline, style = Stroke(3.dp.toPx()))
        }
    }
}
