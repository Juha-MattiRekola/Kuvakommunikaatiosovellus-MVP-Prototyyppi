package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager

@Composable
fun AacImage(
    images: List<KuvaresurssiEntity>,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    contentScale: ContentScale = ContentScale.Fit,
    symbolPadding: Dp = 4.dp,
) {
    val context = LocalContext.current
    val storage = remember(context) { MediaStorageManager(context) }
    Box(modifier.aspectRatio(1f).clipToBounds()) {
        if (images.isEmpty()) Icon(
            Icons.Default.Image, contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(symbolPadding), tint = tint,
        )
        images.sortedWith(compareBy({ it.sortOrder }, { it.id })).forEach { image ->
            val transformed = Modifier.fillMaxSize().graphicsLayer {
                scaleX = image.scale
                scaleY = image.scale
                // Siirtymät tallennetaan kuvan kokoon suhteutettuina osuuksina.
                translationX = image.offsetX * size.width
                translationY = image.offsetY * size.height
            }
            if (image.imagePath.startsWith("icon:")) {
                Icon(symbol(image.imagePath.removePrefix("icon:")), null,
                    transformed.padding(symbolPadding), tint = tint)
            } else {
                val file = remember(image.imagePath, storage) {
                    try {
                        Result.success(storage.resolve(image.imagePath))
                    } catch (error: IllegalArgumentException) {
                        Result.failure(error)
                    }
                }
                var failed by remember(image.imagePath) { mutableStateOf(false) }
                if (file.isFailure || failed) {
                    Text("Kuvaa ei voi näyttää", modifier = Modifier.padding(4.dp), color = tint)
                } else {
                    AsyncImage(
                        model = file.getOrNull(), contentDescription = null,
                        modifier = transformed, contentScale = contentScale,
                        onError = { failed = true },
                    )
                }
            }
        }
    }
}

internal fun symbol(id: String): ImageVector = when (id) {
    "home" -> Icons.Default.Home
    "restaurant" -> Icons.Default.Restaurant
    "directions_run" -> Icons.AutoMirrored.Filled.DirectionsRun
    "sentiment_satisfied" -> Icons.Default.SentimentSatisfied
    "school" -> Icons.Default.School
    "check" -> Icons.Default.Check
    "close" -> Icons.Default.Close
    "undo" -> Icons.AutoMirrored.Filled.Undo
    "replay" -> Icons.Default.Replay
    "sos" -> Icons.Default.Sos
    "water_drop" -> Icons.Default.WaterDrop
    "bakery_dining" -> Icons.Default.BakeryDining
    "nutrition" -> AppleSymbol
    "local_drink" -> Icons.Default.LocalDrink
    "toys" -> Icons.Default.Toys
    "bedtime" -> Icons.Default.Bedtime
    "sentiment_dissatisfied" -> Icons.Default.SentimentDissatisfied
    "mood_bad" -> Icons.Default.MoodBad
    "sentiment_very_dissatisfied" -> Icons.Default.SentimentVeryDissatisfied
    "wc" -> Icons.Default.Wc
    "menu_book" -> Icons.AutoMirrored.Filled.MenuBook
    "people" -> Icons.Default.People
    "pets" -> Icons.Default.Pets
    "local_florist" -> Icons.Default.LocalFlorist
    "sunny" -> Icons.Default.WbSunny
    "cloud" -> Icons.Default.Cloud
    "umbrella" -> Icons.Default.Umbrella
    "music_note" -> Icons.Default.MusicNote
    "sports_soccer" -> Icons.Default.SportsSoccer
    "brush" -> Icons.Default.Brush
    "phone" -> Icons.Default.Phone
    "favorite" -> Icons.Default.Favorite
    "local_hospital" -> Icons.Default.LocalHospital
    "shower" -> Icons.Default.Shower
    "bed" -> Icons.Default.Bed
    "directions_car" -> Icons.Default.DirectionsCar
    "directions_bus" -> Icons.Default.DirectionsBus
    "cake" -> Icons.Default.Cake
    "icecream" -> Icons.Default.Icecream
    "egg" -> Icons.Default.Egg
    "chair" -> Icons.Default.Chair
    "handshake" -> Icons.Default.Handshake
    else -> Icons.Default.Image
}

private val AppleSymbol = ImageVector.Builder(
    name = "Omena", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 7f)
        curveTo(5f, 2f, 1f, 9f, 4f, 16f)
        curveTo(6f, 23f, 10f, 23f, 12f, 21f)
        curveTo(14f, 23f, 18f, 23f, 20f, 16f)
        curveTo(23f, 9f, 19f, 2f, 12f, 7f)
        close()
        moveTo(12f, 6f)
        curveTo(11f, 2f, 14f, 1f, 17f, 1f)
        curveTo(17f, 4f, 15f, 6f, 12f, 6f)
        close()
    }
}.build()
