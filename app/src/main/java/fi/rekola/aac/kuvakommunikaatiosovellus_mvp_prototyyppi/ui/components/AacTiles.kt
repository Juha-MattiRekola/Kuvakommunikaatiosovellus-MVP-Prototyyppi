package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.CardWithImages
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.model.FolderWithImages
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.withContext
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.HoldGesturePolicy

data class AacActivation(
    val begin: (Long) -> Boolean,
    val cancel: (Long) -> Unit,
    val release: (Long) -> Unit,
    val accessible: () -> Unit,
    val hold: (Long) -> Unit = release,
)

private suspend fun AwaitPointerEventScope.waitForTileRelease(down: PointerInputChange,
    holding: Boolean = false): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        val pointer = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (HoldGesturePolicy.shouldCancel(!pointer.isOutOfBounds(size, Size.Zero), pointer.isConsumed) ||
            (!holding && (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop)
        ) return null
        if (!pointer.pressed) return pointer
        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return null
    }
}

private suspend fun AwaitPointerEventScope.waitForTileLift(pointerId: PointerId): PointerInputChange? {
    while (true) {
        val pointer = awaitPointerEvent().changes.firstOrNull { it.id == pointerId } ?: return null
        if (!pointer.pressed) return pointer
    }
}

data class TileEditActions(
    val edit: () -> Unit,
    val select: () -> Unit,
    val selected: Boolean = false,
    val deleting: Boolean = false,
)

fun contrastingColor(background: Color, preferred: Color): Color {
    fun ratio(a: Color, b: Color): Float =
        (max(a.luminance(), b.luminance()) + .05f) / (min(a.luminance(), b.luminance()) + .05f)
    val opaque = preferred.copy(alpha = 1f)
    if (ratio(background, opaque) >= 3f) return opaque
    return if (ratio(background, Color.Black) >= ratio(background, Color.White)) Color.Black else Color.White
}

internal data class AacBorderColors(val color: Color, val contrastEdge: Color?)

internal fun aacBorderColors(background: Color, preferred: Color): AacBorderColors {
    val visible = preferred.compositeOver(background)
    val contrasting = contrastingColor(background, visible)
    return AacBorderColors(preferred, contrasting.takeUnless { it == visible })
}

internal fun parseColorOrNull(hex: String): Int? {
    val value = hex.trim().takeIf { it.startsWith('#') }?.drop(1) ?: return null
    if (value.length != 6 && value.length != 8) return null
    if (value.any { it.digitToIntOrNull(16) == null }) return null
    val argb = value.toLongOrNull(16) ?: return null
    return (if (value.length == 6) argb or 0xFF000000L else argb).toInt()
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
    shortenLabel: Boolean = false,
    imageContentScale: ContentScale = ContentScale.Crop,
) {
    val vsd = folder.folder.pageType == "VSD"
    AacTile(
        label = folder.folder.title, description = if (vsd) "Tilannekuvasivu" else "Kansio", images = folder.coverImages,
        background = Color(folder.folder.bgColor).copy(alpha = 1f),
        text = Color(folder.folder.textColor), border = Color(folder.folder.textColor),
        shape = if (vsd) RoundedCornerShape(10.dp) else FolderShape, activation = activation,
        minPressDurationMs = minPressDurationMs, modifier = modifier,
        showImage = true, compact = false,
        editActions = editActions,
        imageModifier = imageModifier,
        imageContentScale = imageContentScale,
        sceneFrame = vsd,
        shortenLabel = shortenLabel,
    )
}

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
    scanningSymbol: Boolean = false,
    shortenLabel: Boolean = false,
) = AacTile(
    label = card.card.label, description = "Kuvakortti", images = card.images,
    background = Color(card.card.bgColor).copy(alpha = 1f),
    text = Color(card.card.textColor), border = Color(card.card.borderColor),
    shape = RoundedCornerShape(16.dp), activation = activation,
    minPressDurationMs = minPressDurationMs, modifier = modifier,
    showImage = showImage, compact = compact,
    editActions = editActions,
    imageModifier = imageModifier,
    scanningSymbol = scanningSymbol,
    shortenLabel = shortenLabel,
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
    imageContentScale: ContentScale = ContentScale.Crop,
    sceneFrame: Boolean = false,
    scanningSymbol: Boolean = false,
    shortenLabel: Boolean = false,
) {
    var pressed by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    var holdCompleted by remember { mutableStateOf(false) }
    LaunchedEffect(pressed, minPressDurationMs) {
        progress.snapTo(0f)
        if (pressed && minPressDurationMs > 0) {
            // Pitopalkki mittaa aikaa myös silloin, kun laitteen animaatiot on poistettu käytöstä.
            withContext(object : MotionDurationScale { override val scaleFactor = 1f }) {
                progress.animateTo(1f, tween(
                    minPressDurationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), easing = LinearEasing,
                ))
            }
        }
    }
    val current by rememberUpdatedState(activation)
    val currentEdit by rememberUpdatedState(editActions)
    val foreground = contrastingColor(background, text)
    val borderColors = aacBorderColors(background, border)
    Surface(
        modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$description: $label"
                role = Role.Button
                if (editActions != null) {
                    selected = editActions.selected
                    if (!editActions.deleting) customActions = listOf(
                        CustomAccessibilityAction("Muokkaa") { editActions.edit(); true },
                        CustomAccessibilityAction("Vaihda muokkausvalinta") { editActions.select(); true },
                    )
                }
                if (pressed && minPressDurationMs > 0) stateDescription = "Pidä painettuna"
                onClick(label = when {
                    editActions?.deleting == true -> if (editActions.selected) "Poista valinta" else "Valitse poistettavaksi"
                    description == "Kansio" -> "Avaa kansio"
                    description == "Tilannekuvasivu" -> "Avaa tilannekuva"
                    else -> "Valitse kuvakortti"
                }) {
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
            .pointerInput(editActions != null, editActions?.deleting, minPressDurationMs) {
                if (editActions != null) {
                    detectTapGestures(
                        onTap = { current.accessible() },
                        onDoubleTap = if (editActions.deleting) null else { { currentEdit?.edit?.invoke() } },
                        onLongPress = if (editActions.deleting) null else { { currentEdit?.select?.invoke() } },
                    )
                    return@pointerInput
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val callbacks = current
                    val accepted = callbacks.begin(down.id.value)
                    holdCompleted = false
                    pressed = accepted
                    try {
                        var activated = false
                        val up = if (accepted && minPressDurationMs > 0) {
                            try {
                                withTimeout(minPressDurationMs) { waitForTileRelease(down, holding = true) }
                            } catch (_: PointerEventTimeoutCancellationException) {
                                holdCompleted = true
                                callbacks.hold(down.id.value)
                                activated = true
                                waitForTileLift(down.id)
                            }
                        } else waitForTileRelease(down)
                        if (accepted && up != null) {
                            up.consume()
                            if (!activated) callbacks.release(down.id.value)
                        }
                    } finally {
                        callbacks.cancel(down.id.value)
                        pressed = false
                    }
                }
            },
        shape = shape, color = background, contentColor = foreground,
        border = BorderStroke(
            if (pressed) 4.dp else 3.dp,
            borderColors.color,
        ),
    ) {
      BoxWithConstraints(
          if (sceneFrame) Modifier.fillMaxSize().drawBehind {
              // Katkoviivainen kuvakehys erottaa tilannekuvasivun tavallisesta kansiosta.
              val inset = 5.dp.toPx()
              drawRoundRect(
                  color = borderColors.color,
                  topLeft = Offset(inset, inset),
                  size = Size(size.width - inset * 2, size.height - inset * 2),
                  cornerRadius = CornerRadius(6.dp.toPx()),
                  style = Stroke(width = 2.5.dp.toPx(),
                      pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))),
              )
          } else Modifier,
          propagateMinConstraints = !sceneFrame,
      ) {
        val tileWidth = maxWidth
        val tileHeight = maxHeight
        borderColors.contrastEdge?.let { edge ->
            Box(Modifier.matchParentSize().padding(if (pressed) 4.dp else 3.dp).border(1.dp, edge, shape))
        }
        Column((if (sceneFrame) Modifier.fillMaxSize() else Modifier)
            .padding(top = if (sceneFrame) 25.dp else 5.dp, start = 4.dp, end = 4.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (showImage && scanningSymbol) {
                AacImage(images, Modifier.requiredSize(36.dp), foreground)
                Spacer(Modifier.height(4.dp))
            } else if (showImage) BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().testTag("tile-image"),
                contentAlignment = Alignment.Center) {
                AacImage(images, Modifier.size(minOf(maxWidth, maxHeight)).then(imageModifier), foreground,
                    contentScale = imageContentScale, symbolPadding = 1.dp)
            }
            if (showImage && !scanningSymbol) Spacer(Modifier.height(2.dp))
            val labelStyle = when {
                scanningSymbol -> MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 14.sp)
                tileWidth < 90.dp -> MaterialTheme.typography.bodySmall.copy(lineHeight = 14.sp)
                compact || tileWidth < 120.dp -> MaterialTheme.typography.bodyMedium.copy(lineHeight = 17.sp)
                else -> MaterialTheme.typography.titleMedium
            }
            Text(label, modifier = if (showImage && !scanningSymbol)
                Modifier.heightIn(max = tileHeight * .42f) else Modifier,
                style = labelStyle,
                textAlign = TextAlign.Center, softWrap = !shortenLabel,
                maxLines = if (shortenLabel) 1 else if (scanningSymbol) 2 else if (compact) 4 else 3,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        if (minPressDurationMs > 0 && editActions == null && pressed) {
            LinearProgressIndicator(
                progress = { if (holdCompleted) 1f else progress.value },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                color = foreground,
                trackColor = foreground.copy(alpha = .15f),
            )
        }
        val showSceneLabel = !shortenLabel && maxWidth >= 140.dp
        if (sceneFrame) Row(
            Modifier.align(Alignment.TopStart).padding(8.dp)
                .background(foreground, RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(Icons.Default.PhotoCamera, null, Modifier.size(16.dp), tint = background)
            if (showSceneLabel) Text("Tilannekuva", color = background,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        if (editActions?.selected == true) {
            val selectionColor = if (editActions.deleting) Color(0xFF8B0000) else Color(0xFF0D2B52)
            Box(Modifier.matchParentSize().padding(4.dp).border(2.dp, selectionColor, shape))
            Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(26.dp)
               .background(selectionColor, androidx.compose.foundation.shape.CircleShape)
               .border(1.dp, Color.White, androidx.compose.foundation.shape.CircleShape),
               contentAlignment = Alignment.Center) {
               Icon(Icons.Default.Check, null, Modifier.size(19.dp), tint = Color.White)
            }
        }
      }
    }
}
