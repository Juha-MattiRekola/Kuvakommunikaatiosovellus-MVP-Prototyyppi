package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.data.local.entity.VsdHotspotEntity
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain.*
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.media.MediaStorageManager
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.AacActivation
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.components.symbol
import kotlinx.coroutines.withContext
import kotlin.math.*

@Composable
internal fun VsdScene(
    path: String?,
    hotspots: List<VsdHotspotEntity>,
    modifier: Modifier = Modifier,
    highlightedId: Long? = null,
    editing: Boolean = false,
    minPressMs: Long = 0,
    activation: (VsdHotspotEntity) -> AacActivation,
    drawTool: String? = null,
    freePoints: List<VsdPoint> = emptyList(),
    onFreePoint: (VsdPoint) -> Unit = {},
    onDraw: (VsdHotspotCoords) -> Unit = {},
) {
    val context = LocalContext.current
    val storage = remember(context) { MediaStorageManager(context) }
    val file = remember(path, storage) {
        try { Result.success(path?.takeUnless { it.startsWith("icon:") }?.let(storage::resolve)) }
        catch (error: IllegalArgumentException) { Result.failure(error) }
    }
    var imageSize by remember(path) { mutableStateOf<Size?>(if (path?.startsWith("icon:") == true) Size(1f, 1f) else null) }
    var failed by remember(path) { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var pressing by remember { mutableStateOf<Long?>(null) }
    val progress = remember { Animatable(0f) }
    var dragStart by remember { mutableStateOf<VsdPoint?>(null) }
    var dragEnd by remember { mutableStateOf<VsdPoint?>(null) }
    val rect = imageSize?.takeIf { viewSize.width > 0 && viewSize.height > 0 }?.let {
        VsdGeometry.fit(it.width, it.height, viewSize.width.toFloat(), viewSize.height.toFloat())
    }
    val parsed = remember(hotspots) {
        hotspots.filterNot { it.isDeleted }.map { row ->
            row to try { Result.success(VsdGeometry.decode(row.shapeType, row.coordsJson)) }
            catch (error: IllegalArgumentException) { Result.failure(error) }
        }
    }
    val valid = parsed.mapNotNull { (row, result) -> result.getOrNull()?.let { row to it } }
    val currentActivation by rememberUpdatedState(activation)
    val currentDraw by rememberUpdatedState(onDraw)
    val currentPoint by rememberUpdatedState(onFreePoint)
    LaunchedEffect(pressing, minPressMs) {
        progress.snapTo(0f)
        if (pressing != null && minPressMs > 0) withContext(object : MotionDurationScale {
            override val scaleFactor = 1f
        }) {
            progress.animateTo(1f, tween(minPressMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), easing = LinearEasing))
        }
    }
    Box(modifier.onSizeChanged { viewSize = it }) {
        if (path?.startsWith("icon:") == true) {
            Icon(symbol(path.removePrefix("icon:")), null, Modifier.fillMaxSize(), tint = Color.Black)
        } else if (file.isSuccess && file.getOrNull() != null && !failed) {
            AsyncImage(file.getOrNull(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                onSuccess = {
                    val size = it.painter.intrinsicSize
                    if (size.width > 0 && size.height > 0) imageSize = size else failed = true
                }, onError = { failed = true })
        }
        if (failed || file.isFailure || path == null) Text("Taustakuvaa ei voi näyttää.",
            Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        if (parsed.any { it.second.isFailure }) Text("Aktiivisuuskentän sijainti on virheellinen. Korjaa se muokkaustilassa.",
            Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        if (rect != null && !failed) {
            fun at(position: Offset) = rect.relative(position.x, position.y)
            fun hit(position: Offset) = at(position)?.let { point ->
                valid.lastOrNull { (_, coords) -> VsdGeometry.contains(coords, point, rect.width, rect.height) }?.first
            }
            val drawing = Modifier.pointerInput(rect, drawTool, valid, minPressMs, editing) {
                when (drawTool) {
                    "FREEFORM" -> detectTapGestures { position -> at(position)?.let { currentPoint(it) } }
                    "RECTANGLE", "CIRCLE" -> detectDragGestures(
                        onDragStart = { dragStart = at(it); dragEnd = dragStart },
                        onDragCancel = { dragStart = null; dragEnd = null },
                        onDragEnd = {
                            val coords = dragStart?.let { a -> dragEnd?.let { b -> dragCoords(drawTool, a, b, rect) } }
                            dragStart = null; dragEnd = null
                            coords?.let { currentDraw(it) }
                        },
                    ) { change, _ -> dragEnd = at(change.position); change.consume() }
                    else -> awaitEachGesture {
                        val down = awaitFirstDown()
                        val row = hit(down.position) ?: return@awaitEachGesture
                        val callbacks = currentActivation(row)
                        val accepted = callbacks.begin(down.id.value)
                        pressing = row.id.takeIf { accepted }
                        try {
                            var activated = false
                            val up = if (accepted && minPressMs > 0 && !editing) {
                                try {
                                    withTimeout(minPressMs) { waitForSceneRelease(down) { hit(it)?.id == row.id } }
                                } catch (_: PointerEventTimeoutCancellationException) {
                                    callbacks.hold(down.id.value)
                                    activated = true
                                    var lifted: PointerInputChange?
                                    do { lifted = awaitPointerEvent().changes.firstOrNull { it.id == down.id } }
                                    while (lifted?.pressed == true)
                                    lifted
                                }
                            } else waitForSceneRelease(down) { hit(it)?.id == row.id }
                            if (accepted && up != null) {
                                up.consume()
                                if (!activated) callbacks.release(down.id.value)
                            }
                        } finally {
                            callbacks.cancel(down.id.value)
                            pressing = null
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxSize().then(drawing)) {
                fun outline(coords: VsdHotspotCoords, selected: Boolean) {
                    val bounds = VsdGeometry.bounds(coords, rect)
                    val shape = Path().apply {
                        when (coords) {
                            is VsdHotspotCoords.Rectangle -> addRect(androidx.compose.ui.geometry.Rect(
                                bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height))
                            is VsdHotspotCoords.Circle -> addOval(androidx.compose.ui.geometry.Rect(
                                bounds.x, bounds.y, bounds.x + bounds.width, bounds.y + bounds.height))
                            is VsdHotspotCoords.Freeform -> {
                                coords.points.forEachIndexed { index, p ->
                                    val x = rect.x + p.x * rect.width; val y = rect.y + p.y * rect.height
                                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                                }
                                close()
                            }
                        }
                    }
                    // Musta ja valkoinen viiva erottuvat myös kirjavalta valokuvalta.
                    clipRect(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height) {
                        drawPath(shape, Color.Black, style = Stroke(if (selected) 12.dp.toPx() else 5.dp.toPx()))
                        drawPath(shape, Color.White, style = Stroke(if (selected) 7.dp.toPx() else 2.dp.toPx()))
                        if (selected) drawPath(shape, Color(0xFFFFD600), style = Stroke(3.dp.toPx()))
                    }
                }
                valid.forEach { (row, coords) ->
                    if (editing || row.showOutline || row.id == highlightedId || row.id == pressing)
                        outline(coords, row.id == highlightedId || row.id == pressing)
                }
                dragStart?.let { a -> dragEnd?.let { b -> dragCoords(drawTool, a, b, rect)?.let { outline(it, true) } } }
                if (freePoints.isNotEmpty()) {
                    val points = freePoints.map { Offset(rect.x + it.x * rect.width, rect.y + it.y * rect.height) }
                    points.zipWithNext().forEach { (a, b) ->
                        drawLine(Color.Black, a, b, 7.dp.toPx()); drawLine(Color.White, a, b, 3.dp.toPx())
                    }
                    points.forEach { drawCircle(Color.Black, 7.dp.toPx(), it); drawCircle(Color.White, 4.dp.toPx(), it) }
                }
            }
            val density = LocalDensity.current
            valid.forEachIndexed { index, (row, coords) ->
                val bounds = VsdGeometry.bounds(coords, rect)
                val width = with(density) { bounds.width.toDp().coerceAtLeast(48.dp) }
                val height = with(density) { bounds.height.toDp().coerceAtLeast(48.dp) }
                Box(Modifier.absoluteOffset {
                    IntOffset((bounds.x + bounds.width / 2 - with(density) { width.toPx() } / 2).roundToInt(),
                        (bounds.y + bounds.height / 2 - with(density) { height.toPx() } / 2).roundToInt())
                }.size(width, height).semantics(mergeDescendants = true) {
                    contentDescription = "Aktiivisuuskenttä: ${row.label}"
                    role = Role.Button
                    if (row.id == highlightedId) stateDescription = "Skannausvuorossa"
                    onClick(if (editing) "Muokkaa aktiivisuuskenttää" else if (row.targetId != null) "Avaa kohdekansio" else "Toista ja valitse") {
                        currentActivation(row).accessible(); true
                    }
                }.focusable()) {
                    if (editing) Surface(color = Color.Black, contentColor = Color.White) {
                        Text("#${index + 1} ${row.label}", Modifier.padding(4.dp), maxLines = 2)
                    }
                    if (row.id == pressing && minPressMs > 0) LinearProgressIndicator(
                        progress = { progress.value }, modifier = Modifier.fillMaxWidth(),
                        color = Color.Black, trackColor = Color.White)
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.waitForSceneRelease(
    down: PointerInputChange, hit: (Offset) -> Boolean,
): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        val pointer = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (pointer.isConsumed || !hit(pointer.position) ||
            (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop) return null
        if (!pointer.pressed) return pointer
        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return null
    }
}

private fun dragCoords(tool: String?, a: VsdPoint, b: VsdPoint, rect: VsdImageRect): VsdHotspotCoords? {
    if (tool == "RECTANGLE") {
        val width = abs(a.x - b.x); val height = abs(a.y - b.y)
        return if (width > .005f && height > .005f)
            VsdHotspotCoords.Rectangle(min(a.x, b.x), min(a.y, b.y), width, height) else null
    }
    if (tool == "CIRCLE") {
        val side = min(rect.width, rect.height)
        val radius = minOf(
            hypot((b.x - a.x) * rect.width, (b.y - a.y) * rect.height),
            a.x * rect.width, (1 - a.x) * rect.width, a.y * rect.height, (1 - a.y) * rect.height,
        ) / side
        return if (radius > .005f) VsdHotspotCoords.Circle(a.x, a.y, radius) else null
    }
    return null
}
