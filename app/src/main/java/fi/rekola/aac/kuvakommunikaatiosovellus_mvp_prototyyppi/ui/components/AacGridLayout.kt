package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.datastore.AppSettings

val AacNavigationRailWidth = 120.dp

/** Both modes use the same columns, spacing, scroll direction and tile proportions. */
class AacGridLayout(settings: AppSettings, val landscape: Boolean, availableWidth: Dp) {
    val columns = (if (landscape) settings.landscapeColumns else settings.portraitColumns)
        .coerceAtMost(((availableWidth.value - 8) / 56).toInt().coerceAtLeast(1))
    val tileWidth = ((availableWidth - 16.dp) / columns - 8.dp).coerceAtLeast(48.dp)

    fun tileModifier(): Modifier = if (landscape) Modifier.width(tileWidth).fillMaxHeight()
        else Modifier.fillMaxWidth().heightIn(min = 144.dp).aspectRatio(.72f)
}
