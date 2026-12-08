package com.skar.indexed.ui.cardview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mohamedrejeb.richeditor.model.RichTextState
import com.mohamedrejeb.richeditor.ui.BasicRichText
import com.skar.indexed.card.CARD_WIDTH
import com.skar.indexed.card.CanvasObject
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.ImageItem
import com.skar.indexed.card.PenTool
import com.skar.indexed.card.Shape
import com.skar.indexed.card.ShapeKind
import com.skar.indexed.card.Stroke
import com.skar.indexed.card.TextBox
import com.skar.indexed.card.canvasHeight
import com.skar.indexed.card.toFontFamily
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke

const val MIN_ZOOM = 1f
const val MAX_ZOOM = 4f

/** Inner padding of text boxes, in card units. */
const val TEXT_PADDING = 4f

/** Default text: 16 units, black (cards are paper-like whatever the app theme). */
val CardTextStyle = TextStyle(fontSize = 16.sp, color = Color.Black)

/** Zoom and scroll position of a card on screen. Screen values are pixels within the viewport. */
@Stable
class CardZoomState {
    var zoom by mutableFloatStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set
    var viewport by mutableStateOf(IntSize.Zero)
        internal set
    var contentHeight by mutableFloatStateOf(0f)
        internal set

    /** Screen pixels per card unit. */
    val scale: Float get() = if (viewport.width == 0) 1f else viewport.width / CARD_WIDTH * zoom

    fun toCard(screen: Offset): Offset = (screen - pan) / scale
    fun toScreen(card: Offset): Offset = card * scale + pan
    fun toScreen(r: Rect): Rect = Rect(toScreen(r.topLeft), toScreen(r.bottomRight))

    /** Pinch/pan around [centroid]. */
    fun applyTransform(centroid: Offset, panChange: Offset, zoomChange: Float) {
        val newZoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val cardPoint = toCard(centroid)
        zoom = newZoom
        pan = centroid - cardPoint * scale + panChange
        clamp()
    }

    fun scrollBy(delta: Offset) {
        pan += delta
        clamp()
    }

    /** Makes sure [cardY] (a card coordinate) is visible, scrolling as little as possible. */
    fun reveal(cardTop: Float, cardBottom: Float, visibleHeightPx: Int = viewport.height) {
        val top = toScreen(Offset(0f, cardTop)).y
        val bottom = toScreen(Offset(0f, cardBottom)).y
        when {
            bottom > visibleHeightPx -> scrollBy(Offset(0f, visibleHeightPx - bottom - 16f))
            top < 0 -> scrollBy(Offset(0f, -top + 16f))
        }
    }

    internal fun clamp() {
        val w = CARD_WIDTH * scale
        val h = contentHeight * scale
        val minX = min(0f, viewport.width - w)
        // Allow scrolling a little past the end so content at the bottom can be reached above the keyboard.
        val minY = min(0f, viewport.height - h - viewport.height * 0.4f)
        pan = Offset(pan.x.coerceIn(minX, 0f), pan.y.coerceIn(minY, 0f))
    }
}

@Composable
fun rememberCardZoomState(): CardZoomState = remember { CardZoomState() }

/**
 * Shows a card scaled to the screen width. Two fingers always pan and zoom; with
 * [oneFingerScroll], one finger scrolls too (unless a child consumed the touch).
 *
 * [content] and [topContent] are laid out in card units (1.dp = 1.sp = 1 card unit) on the card;
 * [overlay] sits between them in screen coordinates (use [CardZoomState.toCard]).
 */
@Composable
fun CardViewport(
    content: CardContent,
    backgroundColor: Int,
    modifier: Modifier = Modifier,
    zoomState: CardZoomState = rememberCardZoomState(),
    oneFingerScroll: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
    topContent: @Composable BoxScope.() -> Unit = {},
    cardContent: @Composable BoxScope.() -> Unit,
) {
    val height = content.canvasHeight()
    SideEffect { zoomState.contentHeight = height }
    Box(
        modifier
            .clipToBounds()
            .onSizeChanged { zoomState.viewport = it; zoomState.clamp() }
            .pointerInput(Unit) {
                // Initial pass: two fingers always pan and zoom, before children see the touch.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.changes.count { it.pressed } >= 2) {
                            zoomState.applyTransform(e.calculateCentroid(), e.calculatePan(), e.calculateZoom())
                            e.changes.forEach { it.consume() }
                        }
                    } while (e.changes.any { it.pressed })
                }
            }
            .pointerInput(oneFingerScroll) {
                if (!oneFingerScroll) return@pointerInput
                // Final pass: one finger scrolls only if no child (drawing, dragging) used the touch.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    var scrolling = false
                    var travelled = Offset.Zero
                    do {
                        val e = awaitPointerEvent(PointerEventPass.Final)
                        val change = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (e.changes.count { it.pressed } != 1 || change.isConsumed) continue
                        val delta = change.positionChange()
                        if (!scrolling) {
                            travelled += delta
                            if (travelled.getDistance() > viewConfiguration.touchSlop) scrolling = true
                        }
                        if (scrolling) {
                            zoomState.scrollBy(if (zoomState.zoom > 1f) delta else Offset(0f, delta.y))
                            change.consume()
                        }
                    } while (e.changes.any { it.pressed })
                }
            }
    ) {
        if (zoomState.viewport.width > 0) {
            CardLayer(content, zoomState, Modifier.background(Color(backgroundColor)), cardContent)
            overlay()
            CardLayer(content, zoomState, Modifier, topContent)
        }
    }
}

@Composable
private fun CardLayer(
    content: CardContent,
    zoomState: CardZoomState,
    modifier: Modifier,
    body: @Composable BoxScope.() -> Unit,
) {
    val scale = zoomState.scale
    val pan = zoomState.pan
    CompositionLocalProvider(LocalDensity provides Density(density = scale, fontScale = 1f)) {
        Box(
            Modifier
                .offset { IntOffset(pan.x.roundToInt(), pan.y.roundToInt()) }
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(CARD_WIDTH.dp, content.canvasHeight().dp)
                .then(modifier),
            content = body,
        )
    }
}

/** Draws every object of a card in z-order. Runs of strokes/shapes share one canvas. */
@Composable
fun BoxScope.CardObjects(
    content: CardContent,
    imageFile: (String) -> File,
    hidden: Set<String> = emptySet(),
    dimmed: Set<String> = emptySet(),
    onTextMeasured: (id: String, height: Float) -> Unit = { _, _ -> },
) {
    val runs = remember(content) { groupRuns(content.objects) }
    for (run in runs) {
        val first = run.first()
        if (first is TextBox || first is ImageItem) {
            val o = first
            if (o.id in hidden) continue
            when (o) {
                is TextBox -> TextBoxView(o, Modifier.graphicsLayer { alpha = if (o.id in dimmed) 0.3f else 1f }, onTextMeasured)
                is ImageItem -> ImageView(o, imageFile, if (o.id in dimmed) 0.3f else 1f)
                else -> Unit
            }
        } else {
            val paths = remember(run) { run.filterIsInstance<Stroke>().associate { it.id to strokePath(it.points) } }
            Canvas(Modifier.matchParentSize()) {
                scale(density, density, pivot = Offset.Zero) {
                    for (o in run) {
                        if (o.id in hidden) continue
                        val alpha = if (o.id in dimmed) 0.3f else 1f
                        if (o is Stroke) drawStrokeObject(o, alpha, paths[o.id]) else drawCanvasObject(o, alpha)
                    }
                }
            }
        }
    }
}

private fun groupRuns(objects: List<CanvasObject>): List<List<CanvasObject>> {
    val runs = mutableListOf<MutableList<CanvasObject>>()
    for (o in objects) {
        val drawn = o is Stroke || o is Shape
        val last = runs.lastOrNull()
        if (drawn && last != null && (last.first() is Stroke || last.first() is Shape)) last += o
        else runs += mutableListOf(o)
    }
    return runs
}

@Composable
private fun TextBoxView(box: TextBox, modifier: Modifier, onTextMeasured: (String, Float) -> Unit) {
    val state = remember(box.html) { RichTextState().apply { setHtml(box.html) } }
    val density = LocalDensity.current
    Box(
        modifier
            .offset(box.x.dp, box.y.dp)
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .width(box.width.dp)
            .background(Color(box.boxColor))
            .onSizeChanged { size ->
                val h = with(density) { size.height.toDp().value }
                if (kotlin.math.abs(h - box.height) > 0.5f) onTextMeasured(box.id, h)
            }
            .padding(TEXT_PADDING.dp)
    ) {
        BasicRichText(state = state, style = CardTextStyle.copy(fontFamily = box.font.toFontFamily()))
    }
}

@Composable
private fun ImageView(item: ImageItem, imageFile: (String) -> File, alpha: Float) {
    AsyncImage(
        model = imageFile(item.file),
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
            .offset(item.x.dp, item.y.dp)
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .size(item.width.dp, item.height.dp)
            .graphicsLayer {
                rotationZ = item.rotation
                this.alpha = alpha
            },
    )
}

/** Draws a stroke or shape in card units (the caller scales to pixels). */
fun DrawScope.drawCanvasObject(o: CanvasObject, alpha: Float = 1f) {
    when (o) {
        is Stroke -> drawStrokeObject(o, alpha)
        is Shape -> drawShapeObject(o, alpha)
        else -> Unit
    }
}

fun strokePath(points: List<Float>): Path {
    val path = Path()
    if (points.size < 2) return path
    path.moveTo(points[0], points[1])
    if (points.size == 2) {
        path.lineTo(points[0] + 0.01f, points[1])
        return path
    }
    var i = 2
    var px = points[0]
    var py = points[1]
    while (i + 1 < points.size) {
        val x = points[i]
        val y = points[i + 1]
        path.quadraticTo(px, py, (px + x) / 2, (py + y) / 2)
        px = x; py = y
        i += 2
    }
    path.lineTo(px, py)
    return path
}

private fun DrawScope.drawStrokeObject(s: Stroke, alpha: Float, cached: Path? = null) {
    val highlighter = s.tool == PenTool.HIGHLIGHTER
    drawPath(
        path = cached ?: strokePath(s.points),
        color = Color(s.color),
        alpha = alpha * if (highlighter) 0.4f else 1f,
        style = DrawStroke(width = s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        blendMode = if (highlighter) BlendMode.Multiply else BlendMode.SrcOver,
    )
}

private fun DrawScope.drawShapeObject(s: Shape, alpha: Float) {
    val color = Color(s.strokeColor)
    val style = DrawStroke(width = s.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val tl = Offset(min(s.x1, s.x2), min(s.y1, s.y2))
    val size = Size(kotlin.math.abs(s.x2 - s.x1), kotlin.math.abs(s.y2 - s.y1))
    when (s.kind) {
        ShapeKind.LINE -> drawLine(color, Offset(s.x1, s.y1), Offset(s.x2, s.y2), s.strokeWidth, StrokeCap.Round, alpha = alpha)
        ShapeKind.ARROW -> {
            val a = Offset(s.x1, s.y1)
            val b = Offset(s.x2, s.y2)
            drawLine(color, a, b, s.strokeWidth, StrokeCap.Round, alpha = alpha)
            val angle = atan2(b.y - a.y, b.x - a.x)
            val head = max(12f, 4 * s.strokeWidth)
            for (side in listOf(-1, 1)) {
                val t = angle + Math.PI.toFloat() + side * Math.toRadians(30.0).toFloat()
                drawLine(color, b, Offset(b.x + head * cos(t), b.y + head * sin(t)), s.strokeWidth, StrokeCap.Round, alpha = alpha)
            }
        }
        ShapeKind.RECTANGLE -> {
            if (s.fillColor != 0) drawRect(Color(s.fillColor), tl, size, alpha = alpha, style = Fill)
            drawRect(color, tl, size, alpha = alpha, style = style)
        }
        ShapeKind.ELLIPSE -> {
            if (s.fillColor != 0) drawOval(Color(s.fillColor), tl, size, alpha = alpha, style = Fill)
            drawOval(color, tl, size, alpha = alpha, style = style)
        }
    }
}

/** A whole card, read-only, with pinch zoom and scrolling. Used by test mode. */
@Composable
fun ReadOnlyCard(
    content: CardContent,
    backgroundColor: Int,
    imageFile: (String) -> File,
    modifier: Modifier = Modifier,
) {
    CardViewport(content, backgroundColor, modifier.fillMaxSize()) {
        CardObjects(content, imageFile)
    }
}
