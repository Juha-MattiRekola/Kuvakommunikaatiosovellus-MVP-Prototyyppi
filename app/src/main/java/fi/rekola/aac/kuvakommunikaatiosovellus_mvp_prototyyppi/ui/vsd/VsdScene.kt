package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.ui.vsd

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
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
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.input.HoldGesturePolicy
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.service.vision.VsdSuggestion

/** Kuva, alueet ja ehdotukset käyttävät samaa Fit- ja zoom-muunnosta myös osumatestissä. */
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
    adjustId: Long? = null,
    onAdjust: (Long, VsdHotspotCoords) -> Unit = { _, _ -> },
    zoom: VsdZoomTransform = VsdZoomTransform(),
    onZoom: (VsdZoomTransform) -> Unit = {},
    editorEnabled: Boolean = true,
    suggestions: List<VsdSuggestion> = emptyList(),
    onSuggestion: (VsdSuggestion) -> Unit = {},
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
    var adjustPreview by remember { mutableStateOf<Pair<Long, VsdHotspotCoords>?>(null) }
    val fitRect = imageSize?.takeIf { viewSize.width > 0 && viewSize.height > 0 }?.let {
        VsdGeometry.fit(it.width, it.height, viewSize.width.toFloat(), viewSize.height.toFloat())
    }
    val viewport = if (editing && fitRect != null)
        zoom.constrained(fitRect, viewSize.width.toFloat(), viewSize.height.toFloat()) else VsdZoomTransform()
    val rect = fitRect?.let(viewport::imageRect)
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
    val currentValid by rememberUpdatedState(valid)
    val currentAdjust by rememberUpdatedState(onAdjust)
    val currentZoom by rememberUpdatedState(viewport)
    val currentOnZoom by rememberUpdatedState(onZoom)
    val currentSuggestion by rememberUpdatedState(onSuggestion)
    LaunchedEffect(viewport, zoom) {
        if (editing && fitRect != null && viewport != zoom) currentOnZoom(viewport)
    }
    LaunchedEffect(pressing, minPressMs) {
        progress.snapTo(0f)
        if (pressing != null && minPressMs > 0) withContext(object : MotionDurationScale {
            override val scaleFactor = 1f
        }) {
            progress.animateTo(1f, tween(minPressMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), easing = LinearEasing))
        }
    }
    Box(modifier.onSizeChanged { viewSize = it }.clipToBounds()) {
        val imageModifier = Modifier.fillMaxSize().graphicsLayer {
            scaleX = viewport.scale; scaleY = viewport.scale
            translationX = viewport.panX; translationY = viewport.panY
        }
        if (path?.startsWith("icon:") == true) {
            Icon(symbol(path.removePrefix("icon:")), null, imageModifier, tint = Color.Black)
        } else if (file.isSuccess && file.getOrNull() != null && !failed) {
            AsyncImage(file.getOrNull(), null, imageModifier, contentScale = ContentScale.Fit,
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
            val drawing = Modifier.pointerInput(rect, valid, minPressMs) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val row = hit(down.position) ?: return@awaitEachGesture
                    val callbacks = currentActivation(row)
                    val accepted = callbacks.begin(down.id.value)
                    pressing = row.id.takeIf { accepted }
                    try {
                        var activated = false
                        val up = if (accepted && minPressMs > 0) {
                            try {
                                withTimeout(minPressMs) { waitForSceneRelease(down, holding = true) {
                                    at(it)?.let { point ->
                                        VsdGeometry.contains(valid.first { it.first.id == row.id }.second,
                                            point, rect.width, rect.height)
                                    } == true
                                } }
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
            val editor = Modifier.pointerInput(fitRect, drawTool, adjustId, editorEnabled, suggestions) {
                if (!editorEnabled || fitRect == null) return@pointerInput
                // Zoom ja luonnoksen päivitykset eivät käynnistä meneillään olevaa elettä uudelleen.
                awaitEachGesture {
                    val down = awaitFirstDown(pass = PointerEventPass.Initial)
                    var transform = currentZoom
                    val startRect = transform.imageRect(fitRect)
                    val startPoint = startRect.relative(down.position.x, down.position.y)
                    val shape = currentValid.firstOrNull { it.first.id == adjustId }?.second
                    val handle = shape?.let {
                        VsdGeometry.nearestHandle(adjustHandles(it, startRect).map { p -> p.x to p.y },
                            down.position.x, down.position.y, 32.dp.toPx())
                    }
                    val moving = shape != null && (handle != null || startPoint?.let {
                        VsdGeometry.contains(shape, it, startRect.width, startRect.height)
                    } == true)
                    val drawingShape = startPoint != null && drawTool in listOf("RECTANGLE", "CIRCLE")
                    var multiple = currentEvent.changes.count { it.pressed } >= 2
                    var cancelled = false
                    var lastPosition = down.position
                    if (!multiple && drawingShape) { dragStart = startPoint; dragEnd = startPoint }
                    if (drawTool != null || moving || multiple) down.consume()
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                multiple = true
                                dragStart = null; dragEnd = null; adjustPreview = null
                                val focus = event.calculateCentroid(useCurrent = false)
                                if (focus != Offset.Unspecified) {
                                    val pan = event.calculatePan()
                                    transform = transform.gesture(fitRect, size.width.toFloat(), size.height.toFloat(),
                                        event.calculateZoom(), focus.x, focus.y, pan.x, pan.y)
                                    currentOnZoom(transform)
                                }
                            }
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (multiple) {
                                // Myös jäljelle jäänyt sormi kuuluu zoom-eleeseen, ei uuteen piirtoon.
                                event.changes.forEach { it.consume() }
                            } else if (change != null && !cancelled) {
                                if (change.isConsumed) cancelled = true
                                lastPosition = change.position
                                if (drawingShape) {
                                    startRect.relative(change.position.x, change.position.y)?.let { dragEnd = it }
                                } else if (moving && shape != null && adjustId != null) {
                                    val delta = change.position - down.position
                                    adjustedCoords(shape, handle, delta.x / startRect.width, delta.y / startRect.height, startRect)
                                        ?.let { adjustPreview = adjustId to it }
                                }
                                if (drawTool != null || moving) change.consume()
                                else if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop)
                                    cancelled = true
                            }
                            if (event.changes.none { it.pressed }) break
                            if (!multiple && drawTool == null && !moving &&
                                awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) cancelled = true
                        }
                        if (!multiple && !cancelled) {
                            when {
                                moving -> adjustPreview?.let { currentAdjust(it.first, it.second) }
                                drawingShape -> dragCoords(drawTool, checkNotNull(startPoint), dragEnd ?: startPoint, startRect)
                                    ?.let { currentDraw(it) }
                                drawTool == "FREEFORM" && (lastPosition - down.position).getDistance() <= viewConfiguration.touchSlop ->
                                    startRect.relative(lastPosition.x, lastPosition.y)?.let { currentPoint(it) }
                                drawTool == null && adjustId == null -> startRect.relative(lastPosition.x, lastPosition.y)?.let { point ->
                                    val suggestion = suggestions.lastOrNull {
                                        VsdGeometry.contains(it.coords, point, startRect.width, startRect.height)
                                    }
                                    if (suggestion != null) currentSuggestion(suggestion)
                                    else currentValid.lastOrNull { (_, coords) ->
                                        VsdGeometry.contains(coords, point, startRect.width, startRect.height)
                                    }?.first?.let { currentActivation(it).accessible() }
                                }
                            }
                        }
                    } finally {
                        dragStart = null; dragEnd = null; adjustPreview = null
                    }
                }
            }
            val displayed = valid.map { (row, coords) ->
                row to (adjustPreview?.takeIf { it.first == row.id }?.second ?: coords)
            }
            Canvas(Modifier.fillMaxSize().then(if (editing) editor else drawing)) {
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
                displayed.forEach { (row, coords) ->
                    if (editing || row.showOutline || row.id == highlightedId || row.id == pressing)
                        outline(coords, row.id == highlightedId || row.id == pressing || row.id == adjustId)
                }
                suggestions.forEach {
                    val bounds = VsdGeometry.bounds(it.coords, rect)
                    val origin = Offset(bounds.x, bounds.y)
                    val extent = Size(bounds.width, bounds.height)
                    drawRect(Color.Black, origin, extent, style = Stroke(5.dp.toPx()))
                    drawRect(Color.Yellow, origin, extent, style = Stroke(3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 5.dp.toPx()))))
                }
                displayed.firstOrNull { it.first.id == adjustId }?.let { (_, coords) ->
                    adjustHandles(coords, rect).forEach {
                        drawCircle(Color.Black, 13.dp.toPx(), it)
                        drawCircle(Color.White, 10.dp.toPx(), it)
                        drawCircle(Color(0xFF0D2B52), 4.dp.toPx(), it)
                    }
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
            suggestions.forEach { suggestion ->
                val bounds = VsdGeometry.bounds(suggestion.coords, rect)
                // Pelkkä tunniste ei kaappaa nipistystä. Vastaava painike on kuvan alla.
                Text("${suggestion.number}", Modifier.absoluteOffset {
                    IntOffset(bounds.x.roundToInt(), bounds.y.roundToInt())
                }.background(Color.Yellow).padding(3.dp).clearAndSetSemantics {}, color = Color.Black)
            }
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
                    // Surface pysäyttäisi kuvan eleet tekstilapun kohdalla.
                    if (editing && row.id != adjustId) Box(Modifier.background(Color.Black)) {
                        Text("#${index + 1} ${row.label}", Modifier.padding(4.dp), color = Color.White, maxLines = 2)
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
    down: PointerInputChange, holding: Boolean = false, hit: (Offset) -> Boolean,
): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        val pointer = event.changes.firstOrNull { it.id == down.id } ?: return null
        if (HoldGesturePolicy.shouldCancel(hit(pointer.position), pointer.isConsumed) ||
            (!holding && (pointer.position - down.position).getDistance() > viewConfiguration.touchSlop)) return null
        if (!pointer.pressed) return pointer
        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) return null
    }
}

private fun dragCoords(tool: String?, a: VsdPoint, b: VsdPoint, rect: VsdImageRect): VsdHotspotCoords? {
    if (tool == "RECTANGLE") {
        return VsdGeometry.initialRectangle(a, b)
    }
    if (tool == "CIRCLE") {
        return VsdGeometry.initialCircle(a, b, rect)
    }
    return null
}

private const val MIN_ADJUST_SIZE = .02f

private fun clampRange(value: Float, low: Float, high: Float): Float =
    if (low > high) (low + high) / 2 else value.coerceIn(low, high)

/** Säätökahvojen paikat näkymän pikseleinä. Suorakulmiolla järjestys kiertää vasemmasta yläkulmasta myötäpäivään. */
internal fun adjustHandles(coords: VsdHotspotCoords, rect: VsdImageRect): List<Offset> {
    val b = VsdGeometry.bounds(coords, rect)
    return when (coords) {
        is VsdHotspotCoords.Rectangle -> {
            val l = b.x; val t = b.y; val r = b.x + b.width; val btm = b.y + b.height
            val mx = l + b.width / 2; val my = t + b.height / 2
            listOf(Offset(l, t), Offset(mx, t), Offset(r, t), Offset(r, my),
                Offset(r, btm), Offset(mx, btm), Offset(l, btm), Offset(l, my))
        }
        is VsdHotspotCoords.Circle -> {
            val cx = b.x + b.width / 2; val cy = b.y + b.height / 2; val radius = b.width / 2
            listOf(Offset(cx + radius, cy), Offset(cx, cy + radius), Offset(cx - radius, cy), Offset(cx, cy - radius))
        }
        is VsdHotspotCoords.Freeform -> coords.points.map { Offset(rect.x + it.x * rect.width, rect.y + it.y * rect.height) }
    }
}

/** Laskee säädetyn alueen alkuperäisestä alueesta ja kokonaissiirrosta. Kahva null siirtää koko aluetta. */
internal fun adjustedCoords(
    start: VsdHotspotCoords, handle: Int?, dx: Float, dy: Float, rect: VsdImageRect,
): VsdHotspotCoords? = try {
    when (start) {
        is VsdHotspotCoords.Rectangle -> {
            var l = start.x; var t = start.y
            var r = start.x + start.width; var b = start.y + start.height
            if (handle == null) {
                l = clampRange(l + dx, 0f, 1f - start.width); t = clampRange(t + dy, 0f, 1f - start.height)
                r = l + start.width; b = t + start.height
            } else {
                if (handle in setOf(0, 6, 7)) l = clampRange(l + dx, 0f, r - MIN_ADJUST_SIZE)
                if (handle in setOf(2, 3, 4)) r = clampRange(r + dx, l + MIN_ADJUST_SIZE, 1f)
                if (handle in setOf(0, 1, 2)) t = clampRange(t + dy, 0f, b - MIN_ADJUST_SIZE)
                if (handle in setOf(4, 5, 6)) b = clampRange(b + dy, t + MIN_ADJUST_SIZE, 1f)
            }
            VsdHotspotCoords.Rectangle(l, t, (r - l).coerceAtMost(1f - l), (b - t).coerceAtMost(1f - t))
        }
        is VsdHotspotCoords.Circle -> {
            val side = min(rect.width, rect.height)
            if (handle == null) {
                val rx = start.radius * side / rect.width; val ry = start.radius * side / rect.height
                VsdHotspotCoords.Circle(clampRange(start.cx + dx, rx, 1f - rx), clampRange(start.cy + dy, ry, 1f - ry), start.radius)
            } else {
                val px = start.cx * rect.width; val py = start.cy * rect.height
                val handleOffset = when (handle) { 0 -> Offset(1f, 0f); 1 -> Offset(0f, 1f); 2 -> Offset(-1f, 0f); else -> Offset(0f, -1f) }
                val hx = px + handleOffset.x * start.radius * side + dx * rect.width
                val hy = py + handleOffset.y * start.radius * side + dy * rect.height
                val limit = minOf(px, rect.width - px, py, rect.height - py)
                val radius = (min(hypot(hx - px, hy - py), limit) / side).coerceIn(.01f, .5f)
                VsdHotspotCoords.Circle(start.cx, start.cy, radius)
            }
        }
        is VsdHotspotCoords.Freeform -> if (handle == null) {
            val x = clampRange(dx, -start.points.minOf { it.x }, 1 - start.points.maxOf { it.x })
            val y = clampRange(dy, -start.points.minOf { it.y }, 1 - start.points.maxOf { it.y })
            VsdHotspotCoords.Freeform(start.points.map { VsdPoint((it.x + x).coerceIn(0f, 1f), (it.y + y).coerceIn(0f, 1f)) })
        } else VsdHotspotCoords.Freeform(start.points.mapIndexed { index, point ->
            if (index == handle) VsdPoint((point.x + dx).coerceIn(0f, 1f), (point.y + dy).coerceIn(0f, 1f)) else point
        })
    }
} catch (_: IllegalArgumentException) { null }
