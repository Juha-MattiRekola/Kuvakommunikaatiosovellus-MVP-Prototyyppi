package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.domain

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.json.JSONException
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.hypot

data class VsdPoint(val x: Float, val y: Float) {
    init { require(x.isFinite() && y.isFinite() && x in 0f..1f && y in 0f..1f) { "Alueen piste on kuvan ulkopuolella." } }
}

data class VsdImageRect(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun screen(point: VsdPoint): Pair<Float, Float> = x + point.x * width to y + point.y * height

    fun relative(px: Float, py: Float): VsdPoint? =
        if (width > 0 && height > 0 && px in x..(x + width) && py in y..(y + height))
            VsdPoint(((px - x) / width).coerceIn(0f, 1f), ((py - y) / height).coerceIn(0f, 1f)) else null
}

/** Pan on näkymän pikseleitä. Fit-kuvan keskipiste on myös zoomauksen keskipiste. */
data class VsdZoomTransform(val scale: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    init {
        require(scale.isFinite() && scale in 1f..4f && panX.isFinite() && panY.isFinite()) {
            "Kuvan zoomaus tai siirto on virheellinen."
        }
    }

    fun constrained(image: VsdImageRect, viewWidth: Float, viewHeight: Float): VsdZoomTransform {
        require(image.width > 0 && image.height > 0 && viewWidth > 0 && viewHeight > 0)
        val limitX = ((image.width * scale - viewWidth) / 2).coerceAtLeast(0f)
        val limitY = ((image.height * scale - viewHeight) / 2).coerceAtLeast(0f)
        return copy(panX = if (limitX == 0f) 0f else panX.coerceIn(-limitX, limitX),
            panY = if (limitY == 0f) 0f else panY.coerceIn(-limitY, limitY))
    }

    fun imageRect(image: VsdImageRect): VsdImageRect = VsdImageRect(
        image.x - image.width * (scale - 1f) / 2 + panX,
        image.y - image.height * (scale - 1f) / 2 + panY,
        image.width * scale, image.height * scale,
    )

    fun relative(image: VsdImageRect, screenX: Float, screenY: Float): VsdPoint? =
        imageRect(image).relative(screenX, screenY)

    fun screen(image: VsdImageRect, point: VsdPoint): Pair<Float, Float> = imageRect(image).screen(point)

    /** Sama kuvan piste säilyy sormien alla, ellei näkymän reuna rajoita siirtoa. */
    fun gesture(image: VsdImageRect, viewWidth: Float, viewHeight: Float, zoom: Float,
        focusX: Float, focusY: Float, dx: Float = 0f, dy: Float = 0f): VsdZoomTransform {
        require(zoom.isFinite() && zoom > 0 && listOf(focusX, focusY, dx, dy).all { it.isFinite() })
        val nextScale = (scale * zoom).coerceIn(1f, 4f)
        val ratio = nextScale / scale
        val cx = image.x + image.width / 2
        val cy = image.y + image.height / 2
        return VsdZoomTransform(nextScale,
            panX * ratio + (focusX - cx) * (1f - ratio) + dx,
            panY * ratio + (focusY - cy) * (1f - ratio) + dy,
        ).constrained(image, viewWidth, viewHeight)
    }
}

sealed interface VsdHotspotCoords {
    val shapeType: String
    data class Rectangle(val x: Float, val y: Float, val width: Float, val height: Float) : VsdHotspotCoords {
        override val shapeType = "RECTANGLE"
        init {
            VsdPoint(x, y)
            require(width.isFinite() && height.isFinite() && width > 0 && height > 0 &&
                width <= 1f - x && height <= 1f - y) { "Suorakulmion koko on virheellinen." }
        }
    }
    // Säde on osuus kuvan lyhyemmästä sivusta, ei suhteellisen koordinaatiston säde.
    data class Circle(val cx: Float, val cy: Float, val radius: Float) : VsdHotspotCoords {
        override val shapeType = "CIRCLE"
        init {
            VsdPoint(cx, cy)
            require(radius.isFinite() && radius > 0 && radius <= .5f) { "Ympyrän säde on virheellinen." }
        }
    }
    data class Freeform(val points: List<VsdPoint>) : VsdHotspotCoords {
        override val shapeType = "FREEFORM"
        init {
            require(points.size in 3..4096 && abs(points.indices.sumOf {
                val a = points[it]; val b = points[(it + 1) % points.size]
                (a.x * b.y - b.x * a.y).toDouble()
            }) > .000001) { "Vapaassa alueessa on oltava vähintään kolme erillistä kulmapistettä." }
        }
    }
}

/**
 * Yhteinen geometria piirtämiselle, osumatestille ja kuvarajauksille. Tallennetut pisteet
 * ovat suhteessa itse kuvaan, eivät sitä ympäröiviin tyhjiin reunoihin. Zoomaus ja panorointi
 * kuuluvat vain näkymään, joten laitekoon vaihto ei siirrä aktiivisuusalueita.
 */
object VsdGeometry {
    const val INITIAL_RECT_WIDTH = .32f
    const val INITIAL_RECT_HEIGHT = .28f
    const val INITIAL_CIRCLE_RADIUS = .18f

    fun initialRectangle(a: VsdPoint, b: VsdPoint): VsdHotspotCoords.Rectangle {
        val width = maxOf(abs(a.x - b.x), INITIAL_RECT_WIDTH).coerceAtMost(1f)
        val height = maxOf(abs(a.y - b.y), INITIAL_RECT_HEIGHT).coerceAtMost(1f)
        var x = minOf(a.x, b.x).coerceIn(0f, 1f - width)
        var y = minOf(a.y, b.y).coerceIn(0f, 1f - height)
        // Siirrä reunaa yhden liukulukuaskeleen verran sisään: vähimmäiskoko ei saa pienentyä pyöristyksessä.
        if (width > 1f - x) x = Math.nextDown(x).coerceAtLeast(0f)
        if (height > 1f - y) y = Math.nextDown(y).coerceAtLeast(0f)
        return VsdHotspotCoords.Rectangle(x, y, width, height)
    }

    fun initialCircle(a: VsdPoint, b: VsdPoint, image: VsdImageRect): VsdHotspotCoords.Circle {
        require(image.width > 0 && image.height > 0)
        val side = min(image.width, image.height)
        val radius = (hypot((b.x - a.x) * image.width, (b.y - a.y) * image.height) / side)
            .coerceIn(INITIAL_CIRCLE_RADIUS, .5f)
        val rx = radius * side / image.width
        val ry = radius * side / image.height
        return VsdHotspotCoords.Circle(a.x.coerceIn(rx, 1f - rx), a.y.coerceIn(ry, 1f - ry), radius)
    }

    /** Pisteet ovat näkymän pikseleitä, osumasäde muunnetaan dp:stä kutsuvassa näkymässä. */
    fun nearestHandle(handles: List<Pair<Float, Float>>, x: Float, y: Float, hitRadius: Float): Int? {
        require(hitRadius > 0)
        return handles.indices.minByOrNull { hypot(handles[it].first - x, handles[it].second - y) }
            ?.takeIf { hypot(handles[it].first - x, handles[it].second - y) <= hitRadius }
    }

    fun thumbnailBounds(coords: VsdHotspotCoords, imageWidth: Float, imageHeight: Float,
        margin: Float = .07f): VsdImageRect {
        require(imageWidth.isFinite() && imageHeight.isFinite() && imageWidth > 0 && imageHeight > 0)
        require(margin.isFinite() && margin in 0f..1f)
        val bounds = bounds(coords, VsdImageRect(0f, 0f, imageWidth, imageHeight))
        val left = (bounds.x / imageWidth - margin).coerceIn(0f, 1f)
        val top = (bounds.y / imageHeight - margin).coerceIn(0f, 1f)
        val right = ((bounds.x + bounds.width) / imageWidth + margin).coerceIn(left, 1f)
        val bottom = ((bounds.y + bounds.height) / imageHeight + margin).coerceIn(top, 1f)
        return VsdImageRect(left, top, right - left, bottom - top)
    }

    fun fit(imageWidth: Float, imageHeight: Float, viewWidth: Float, viewHeight: Float): VsdImageRect {
        require(listOf(imageWidth, imageHeight, viewWidth, viewHeight).all { it.isFinite() && it > 0 }) {
            "Kuvan ja näkymän koon on oltava positiivinen."
        }
        val scale = min(viewWidth / imageWidth, viewHeight / imageHeight)
        val width = imageWidth * scale
        val height = imageHeight * scale
        return VsdImageRect((viewWidth - width) / 2, (viewHeight - height) / 2, width, height)
    }

    fun encode(coords: VsdHotspotCoords): String = when (coords) {
        is VsdHotspotCoords.Rectangle -> JSONObject().put("x", coords.x).put("y", coords.y)
            .put("width", coords.width).put("height", coords.height)
        is VsdHotspotCoords.Circle -> JSONObject().put("cx", coords.cx).put("cy", coords.cy).put("radius", coords.radius)
        is VsdHotspotCoords.Freeform -> JSONObject().put("points", JSONArray(coords.points.map {
            JSONArray(listOf(it.x, it.y))
        }))
    }.toString()

    fun decode(shape: String, json: String): VsdHotspotCoords = try {
        decodeValue(shape, json)
    } catch (error: JSONException) {
        throw IllegalArgumentException("Alueen sijaintitiedot ovat virheelliset.", error)
    }

    private fun decodeValue(shape: String, json: String): VsdHotspotCoords {
        require(json.length <= 262144) { "Alueen sijaintitiedot ovat liian suuret." }
        val reader = JSONTokener(json)
        val value = reader.nextValue()
        require(reader.nextClean() == '\u0000') { "Alueen sijaintitiedoissa on ylimääräistä tietoa." }
        fun number(key: String, index: Int): Float {
            val n = when (value) {
                is JSONObject -> value.get(key)
                is JSONArray -> value.get(index)
                else -> null
            }
            require(n is Number && n.toFloat().isFinite()) { "Alueen sijaintitiedot ovat virheelliset." }
            return n.toFloat()
        }
        return when (shape) {
            "RECT", "RECTANGLE" -> VsdHotspotCoords.Rectangle(number("x", 0), number("y", 1),
                number("width", 2), number("height", 3))
            "CIRCLE" -> VsdHotspotCoords.Circle(number("cx", 0), number("cy", 1), number("radius", 2))
            "POLYGON", "FREEFORM" -> {
                val points = if (value is JSONObject) value.getJSONArray("points") else value as? JSONArray
                require(points != null && points.length() in 3..4096) { "Vapaan alueen pisteet puuttuvat." }
                VsdHotspotCoords.Freeform(List(points.length()) { i ->
                    val point = points.get(i)
                    fun component(key: String, index: Int): Float {
                        val n = if (point is JSONObject) point.get(key) else (point as? JSONArray)?.get(index)
                        require(n is Number) { "Alueen piste on virheellinen." }
                        return n.toFloat()
                    }
                    VsdPoint(component("x", 0), component("y", 1))
                })
            }
            else -> throw IllegalArgumentException("Tuntematon alueen muoto.")
        }
    }

    fun bounds(coords: VsdHotspotCoords, image: VsdImageRect): VsdImageRect = when (coords) {
        is VsdHotspotCoords.Rectangle -> VsdImageRect(image.x + coords.x * image.width,
            image.y + coords.y * image.height, coords.width * image.width, coords.height * image.height)
        is VsdHotspotCoords.Circle -> {
            val r = coords.radius * min(image.width, image.height)
            VsdImageRect(image.x + coords.cx * image.width - r, image.y + coords.cy * image.height - r, 2 * r, 2 * r)
        }
        is VsdHotspotCoords.Freeform -> {
            val x = coords.points.minOf { it.x }; val y = coords.points.minOf { it.y }
            VsdImageRect(image.x + x * image.width, image.y + y * image.height,
                (coords.points.maxOf { it.x } - x) * image.width, (coords.points.maxOf { it.y } - y) * image.height)
        }
    }

    fun contains(coords: VsdHotspotCoords, point: VsdPoint, imageWidth: Float, imageHeight: Float): Boolean {
        require(imageWidth > 0 && imageHeight > 0)
        return when (coords) {
            is VsdHotspotCoords.Rectangle -> point.x in coords.x..(coords.x + coords.width) &&
                point.y in coords.y..(coords.y + coords.height)
            is VsdHotspotCoords.Circle -> {
                val dx = (point.x - coords.cx) * imageWidth
                val dy = (point.y - coords.cy) * imageHeight
                val r = coords.radius * min(imageWidth, imageHeight)
                dx * dx + dy * dy <= r * r * 1.000001f
            }
            is VsdHotspotCoords.Freeform -> {
                var inside = false
                var previous = coords.points.last()
                for (p in coords.points) {
                    val cross = (point.x - p.x) * (previous.y - p.y) - (point.y - p.y) * (previous.x - p.x)
                    if (abs(cross) < .000001f && point.x in minOf(p.x, previous.x)..maxOf(p.x, previous.x) &&
                        point.y in minOf(p.y, previous.y)..maxOf(p.y, previous.y)) return true
                    if ((p.y > point.y) != (previous.y > point.y) &&
                        point.x < (previous.x - p.x) * (point.y - p.y) / (previous.y - p.y) + p.x) inside = !inside
                    previous = p
                }
                inside
            }
        }
    }

    /** Kiertää alueen 90° myötäpäivään samassa suhteessa kuin taustakuva kierretään. */
    fun rotateClockwise(coords: VsdHotspotCoords): VsdHotspotCoords = when (coords) {
        is VsdHotspotCoords.Rectangle -> {
            val x = (1f - coords.y - coords.height).coerceIn(0f, 1f)
            val y = coords.x.coerceIn(0f, 1f)
            VsdHotspotCoords.Rectangle(x, y, coords.height.coerceAtMost(1f - x), coords.width.coerceAtMost(1f - y))
        }
        is VsdHotspotCoords.Circle -> VsdHotspotCoords.Circle((1f - coords.cy).coerceIn(0f, 1f), coords.cx, coords.radius)
        is VsdHotspotCoords.Freeform -> VsdHotspotCoords.Freeform(coords.points.map { VsdPoint((1f - it.y).coerceIn(0f, 1f), it.x) })
    }
}
