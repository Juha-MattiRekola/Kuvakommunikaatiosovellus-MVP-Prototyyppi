package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlin.math.max
import kotlin.math.min

data class AacActivation(
    val begin: (Long) -> Boolean,
    val cancel: (Long) -> Unit,
    val release: (Long) -> Unit,
    val accessible: () -> Unit,
)

data class TileEditActions(val edit: () -> Unit, val select: () -> Unit, val selected: Boolean = false)

fun contrastingColor(background: Color, preferred: Color): Color {
    fun ratio(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + .05f) / (min(a.luminance(), b.luminance()) + .05f)
    val opaque = preferred.copy(alpha = 1f)
    if (ratio(background, opaque) >= 3f) return opaque
    return if (ratio(background, Color.Black) >= ratio(background, Color.White)) Color.Black else Color.White
}

private object FolderShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(Path().apply {
            val tab = min(size.height * .08f, with(density) { 16.dp.toPx() })
            moveTo(0f, 0f)
            lineTo(size.width * .42f, 0f)
            lineTo(size.width * .5f, tab)
            lineTo(size.width, tab)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        })
}

@Composable
fun FolderTile(
    folder: FolderWithImages,
    activation: AacActivation,
    minPressDurationMs: Long,
    modifier: Modifier = Modifier,
    editActions: TileEditActions? = null,
    imageModifier: Modifier = Modifier,
) = AacTile(
    label = folder.folder.title, description = "Kansio", images = folder.images,
    background = Color(folder.folder.bgColor).copy(alpha = 1f),
    text = Color(folder.folder.textColor), border = Color(folder.folder.textColor),
    shape = FolderShape, activation = activation,
    minPressDurationMs = minPressDurationMs, modifier = modifier,
    showImage = true, compact = false,
    editActions = editActions,
    imageModifier = imageModifier,
)

@Composable
fun PictureCardTile(
    card: CardWithImages,
    activation: AacActivation,
    minPressDurationMs: Long,
    modifier: Modifier = Modifier,
    showImage: Boolean = true,
    compact: Boolean = false,
    editActions: TileEditActions? = null,
    imageModifier: Modifier = Modifier,
) = AacTile(
    label = card.card.label, description = "Kuvakortti", images = card.images,
    background = Color(card.card.bgColor).copy(alpha = 1f),
    text = Color(card.card.textColor), border = Color(card.card.borderColor),
    shape = RoundedCornerShape(16.dp), activation = activation,
    minPressDurationMs = minPressDurationMs, modifier = modifier,
    showImage = showImage, compact = compact,
    editActions = editActions,
    imageModifier = imageModifier,
)

@Composable
private fun AacTile(
    label: String,
    description: String,
    images: List<fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.KuvaresurssiEntity>,
    background: Color,
    text: Color,
    border: Color,
    shape: Shape,
    activation: AacActivation,
    minPressDurationMs: Long,
    modifier: Modifier,
    showImage: Boolean,
    compact: Boolean,
    editActions: TileEditActions?,
    imageModifier: Modifier,
) {
    var pressed by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(activation)
    val currentEdit by rememberUpdatedState(editActions)
    val foreground = contrastingColor(background, text)
    Surface(
        modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$description: $label"
                role = Role.Button
                if (editActions != null) {
                    selected = editActions.selected
                    customActions = listOf(
                        CustomAccessibilityAction("Muokkaa") { editActions.edit(); true },
                        CustomAccessibilityAction("Valitse poistettavaksi") { editActions.select(); true },
                    )
                }
                if (pressed && minPressDurationMs > 0) stateDescription = "Pidä painettuna"
                onClick(label = if (description == "Kansio") "Avaa kansio" else "Valitse kuvakortti") {
                    current.accessible()
                    true
                }
            }
            .onKeyEvent {
                if (it.key in listOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)) {
                    if (it.type == KeyEventType.KeyUp) current.accessible()
                    true
                } else false
            }
            .focusable()
            .pointerInput(editActions != null) {
                if (editActions != null) {
                    detectTapGestures(
                        onTap = { current.accessible() },
                        onDoubleTap = { currentEdit?.edit?.invoke() },
                        onLongPress = { currentEdit?.select?.invoke() },
                    )
                    return@pointerInput
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val callbacks = current
                    val accepted = callbacks.begin(down.id.value)
                    pressed = accepted
                    try {
                        val up = waitForUpOrCancellation()
                        if (accepted && up != null) {
                            up.consume()
                            callbacks.release(down.id.value)
                        }
                    } finally {
                        callbacks.cancel(down.id.value)
                        pressed = false
                    }
                }
            },
        shape = shape, color = background, contentColor = foreground,
        border = BorderStroke(
            if (pressed || editActions?.selected == true) 4.dp else 2.dp,
            if (pressed || editActions?.selected == true) foreground else contrastingColor(background, border),
        ),
    ) {
        Column(Modifier.padding(top = if (compact) 6.dp else 14.dp, start = 6.dp, end = 6.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (showImage) BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AacImage(images, Modifier.size(minOf(maxWidth, maxHeight)).then(imageModifier), foreground)
            }
            Text(label, style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center, maxLines = if (compact) 4 else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}
