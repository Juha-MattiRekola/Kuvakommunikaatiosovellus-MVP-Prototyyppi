package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings

val AacNavigationRailWidth = 120.dp

/** Pystyvieritys molemmissa tiloissa. Vähennä sarakkeita ennen kuin osuma-alue alittaa 48 dp. */
class AacGridLayout(settings: AppSettings, landscape: Boolean, availableWidth: Dp) {
    val columns = (if (landscape) settings.landscapeGridColumns else settings.portraitColumns)
        .coerceAtMost(((availableWidth.value - 8) / 56).toInt().coerceAtLeast(1))
    val tileWidth = ((availableWidth - 8.dp) / columns - 8.dp).coerceAtLeast(48.dp)
    // Työkalupalkit lyhentävät vieritysikkunaa, eivät sen sisällä olevia kortteja.
    val tileHeight = if (landscape) tileWidth.coerceAtLeast(96.dp)
        else (tileWidth / .72f).coerceAtLeast(144.dp)

    fun tileModifier(): Modifier = Modifier.fillMaxWidth().height(tileHeight)
}
