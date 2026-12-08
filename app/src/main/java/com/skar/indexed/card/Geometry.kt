package com.skar.indexed.card

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Axis-aligned bounds in card units. */
fun CanvasObject.bounds(): Rect = when (this) {
    is TextBox -> Rect(x, y, x + width, y + height)
    is ImageItem -> {
        val cx = x + width / 2
        val cy = y + height / 2
        val r = Math.toRadians(rotation.toDouble())
        val c = abs(cos(r)).toFloat()
        val s = abs(sin(r)).toFloat()
        val hw = (width * c + height * s) / 2
        val hh = (width * s + height * c) / 2
        Rect(cx - hw, cy - hh, cx + hw, cy + hh)
    }
    is Stroke -> {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        var i = 0
        while (i + 1 < points.size) {
            l = min(l, points[i]); r = max(r, points[i])
            t = min(t, points[i + 1]); b = max(b, points[i + 1])
            i += 2
        }
        if (l == Float.MAX_VALUE) Rect.Zero else {
            val p = width / 2
            Rect(l - p, t - p, r + p, b + p)
        }
    }
    is Shape -> {
        val p = strokeWidth / 2
        Rect(min(x1, x2) - p, min(y1, y2) - p, max(x1, x2) + p, max(y1, y2) + p)
    }
}

/** Unpadded rectangle used for resizing (the box the handles sit on). */
fun CanvasObject.frame(): Rect = when (this) {
    is TextBox -> Rect(x, y, x + width, y + height)
    is ImageItem -> Rect(x, y, x + width, y + height)
    is Stroke -> bounds().deflate(width / 2)
    is Shape -> Rect(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
}

fun CardContent.canvasHeight(): Float {
    val bottom = objects.maxOfOrNull { it.bounds().bottom } ?: 0f
    return max(CARD_MIN_HEIGHT, bottom + CARD_BOTTOM_MARGIN)
}

private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Distance from [p] to the drawn geometry of a stroke or shape outline. */
private fun CanvasObject.distanceTo(p: Offset): Float = when (this) {
    is Stroke -> {
        if (points.size < 4) {
            if (points.size >= 2) hypot(p.x - points[0], p.y - points[1]) else Float.MAX_VALUE
        } else {
            var best = Float.MAX_VALUE
            var i = 0
            while (i + 3 < points.size) {
                best = min(best, distToSegment(p, Offset(points[i], points[i + 1]), Offset(points[i + 2], points[i + 3])))
                i += 2
            }
            best
        }
    }
    is Shape -> when (kind) {
        ShapeKind.LINE, ShapeKind.ARROW -> distToSegment(p, Offset(x1, y1), Offset(x2, y2))
        ShapeKind.RECTANGLE -> {
            val r = frame()
            if (fillColor != 0 && r.contains(p)) 0f else listOf(
                distToSegment(p, r.topLeft, r.topRight),
                distToSegment(p, r.topRight, r.bottomRight),
                distToSegment(p, r.bottomRight, r.bottomLeft),
                distToSegment(p, r.bottomLeft, r.topLeft),
            ).min()
        }
        ShapeKind.ELLIPSE -> {
            val r = frame()
            val rx = max(r.width / 2, 0.001f)
            val ry = max(r.height / 2, 0.001f)
            val nx = (p.x - r.center.x) / rx
            val ny = (p.y - r.center.y) / ry
            val d = hypot(nx, ny)
            if (fillColor != 0 && d <= 1f) 0f else abs(d - 1f) * min(rx, ry)
        }
    }
    else -> if (bounds().contains(p)) 0f else Float.MAX_VALUE
}

private fun CanvasObject.thickness(): Float = when (this) {
    is Stroke -> width
    is Shape -> strokeWidth
    else -> 0f
}

/** Id of the topmost object under [p], or null. */
fun CardContent.hitTest(p: Offset, tolerance: Float): String? =
    objects.lastOrNull { o ->
        when (o) {
            is Stroke, is Shape -> o.distanceTo(p) <= tolerance + o.thickness() / 2
            else -> o.bounds().inflate(tolerance).contains(p)
        }
    }?.id

fun CanvasObject.translated(dx: Float, dy: Float): CanvasObject = when (this) {
    is TextBox -> copy(x = x + dx, y = y + dy)
    is ImageItem -> copy(x = x + dx, y = y + dy)
    is Stroke -> copy(points = points.mapIndexed { i, v -> if (i % 2 == 0) v + dx else v + dy })
    is Shape -> copy(x1 = x1 + dx, y1 = y1 + dy, x2 = x2 + dx, y2 = y2 + dy)
}

/** Fits the object's [frame] into [to]. Text boxes only take x and width (height follows content). */
fun CanvasObject.resized(to: Rect): CanvasObject {
    val from = frame()
    fun mapX(v: Float) = if (from.width == 0f) to.left else to.left + (v - from.left) * to.width / from.width
    fun mapY(v: Float) = if (from.height == 0f) to.top else to.top + (v - from.top) * to.height / from.height
    return when (this) {
        is TextBox -> copy(x = to.left, y = to.top, width = max(to.width, 40f))
        is ImageItem -> copy(x = to.left, y = to.top, width = max(to.width, 8f), height = max(to.height, 8f))
        is Stroke -> copy(points = points.mapIndexed { i, v -> if (i % 2 == 0) mapX(v) else mapY(v) })
        is Shape -> copy(x1 = mapX(x1), y1 = mapY(y1), x2 = mapX(x2), y2 = mapY(y2))
    }
}

/** Removes strokes and shapes that the eraser path touches. Text and images are never erased. */
fun CardContent.erase(path: List<Offset>, radius: Float): CardContent {
    if (path.isEmpty()) return this
    val kept = objects.filter { o ->
        if (o !is Stroke && o !is Shape) return@filter true
        val reach = radius + o.thickness() / 2
        val box = o.bounds().inflate(radius)
        path.none { p -> box.contains(p) && o.distanceTo(p) <= reach }
    }
    return if (kept.size == objects.size) this else copy(objects = kept)
}

fun CardContent.find(id: String?): CanvasObject? = id?.let { i -> objects.firstOrNull { it.id == i } }

fun CardContent.replace(obj: CanvasObject): CardContent =
    copy(objects = objects.map { if (it.id == obj.id) obj else it })

fun CardContent.add(obj: CanvasObject): CardContent = copy(objects = objects + obj)

fun CardContent.without(id: String): CardContent = copy(objects = objects.filterNot { it.id == id })

fun CardContent.bringToFront(id: String): CardContent {
    val o = find(id) ?: return this
    return copy(objects = objects.filterNot { it.id == id } + o)
}

fun CardContent.sendToBack(id: String): CardContent {
    val o = find(id) ?: return this
    return copy(objects = listOf(o) + objects.filterNot { it.id == id })
}

fun CanvasObject.withId(newId: String): CanvasObject = when (this) {
    is TextBox -> copy(id = newId)
    is ImageItem -> copy(id = newId)
    is Stroke -> copy(id = newId)
    is Shape -> copy(id = newId)
}

/** Inserts a copy of [id] right after it, shifted by [offset]. */
fun CardContent.duplicate(id: String, newId: String, offset: Float = 16f): CardContent {
    val index = objects.indexOfFirst { it.id == id }
    if (index < 0) return this
    val copy = objects[index].translated(offset, offset).withId(newId)
    return copy(objects = objects.toMutableList().apply { add(index + 1, copy) })
}
