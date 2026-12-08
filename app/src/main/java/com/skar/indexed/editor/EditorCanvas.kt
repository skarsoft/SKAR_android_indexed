package com.skar.indexed.editor

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import com.skar.indexed.ui.icons.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.skar.indexed.ui.icons.FlipToBack
import com.skar.indexed.ui.icons.FlipToFront
import com.skar.indexed.ui.icons.FormatColorFill
import com.skar.indexed.ui.icons.LineWeight
import com.skar.indexed.ui.icons.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke as DrawStroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.skar.indexed.ui.cardview.drawCanvasObject
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor
import com.skar.indexed.card.CanvasObject
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.ImageItem
import com.skar.indexed.card.PenTool
import com.skar.indexed.card.Shape
import com.skar.indexed.card.Stroke
import com.skar.indexed.card.TextBox
import com.skar.indexed.card.add
import com.skar.indexed.card.bringToFront
import com.skar.indexed.card.duplicate
import com.skar.indexed.card.erasedAt
import com.skar.indexed.card.find
import com.skar.indexed.card.frame
import com.skar.indexed.card.hitTest
import com.skar.indexed.card.newObjectId
import com.skar.indexed.card.replace
import com.skar.indexed.card.resized
import com.skar.indexed.card.sendToBack
import com.skar.indexed.card.toFontFamily
import com.skar.indexed.card.translated
import com.skar.indexed.card.without
import com.skar.indexed.card.withoutIds
import com.skar.indexed.settings.ToolPrefs
import com.skar.indexed.ui.cardview.CardObjects
import com.skar.indexed.ui.cardview.CardTextStyle
import com.skar.indexed.ui.cardview.CardViewport
import com.skar.indexed.ui.cardview.CardZoomState
import com.skar.indexed.ui.cardview.TEXT_PADDING
import com.skar.indexed.ui.common.ColorPickerDialog
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val ERASER_RADIUS = 10f

private enum class Handle { TL, T, TR, R, BR, B, BL, L, ROTATE }

private sealed interface Draft {
    /** A stroke being drawn; [points] grows in place and [tick] tells the preview to redraw. */
    class Ink(val stroke: Stroke, val points: ArrayList<Float>) : Draft
    data class Figure(val shape: Shape) : Draft
}

/** Card coordinates are stored to 0.1 unit, which keeps cards and backups small. */
private fun round1(v: Float): Float = (v * 10f).roundToInt() / 10f

/** Minimum distance between saved pen points, in card units. */
private const val MIN_POINT_SPACING = 0.75f

/** The card being edited: rendering, drawing tools, selection, and the text box being typed in. */
@Composable
fun EditorCanvas(
    ui: EditorUiState,
    vm: EditorViewModel,
    prefs: ToolPrefs,
    zoom: CardZoomState,
    imageFile: (String) -> File,
    modifier: Modifier = Modifier,
) {
    val content = ui.snapshot.content
    var draft by remember { mutableStateOf<Draft?>(null) }
    var draftTick by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var moving by remember { mutableStateOf<CanvasObject?>(null) }
    var erasing by remember { mutableStateOf<Set<String>>(emptySet()) }
    var styleDialog by remember { mutableStateOf<String?>(null) }

    // Only a moved/resized object is merged into the card while dragging; drafts are drawn on top.
    val shown = moving?.let { content.replace(it) } ?: content
    val shownWithDraft = shown

    val uiNow by rememberUpdatedState(ui)
    val prefsNow by rememberUpdatedState(prefs)
    val contentNow by rememberUpdatedState(content)
    val density = LocalDensity.current
    val handleRadiusPx = with(density) { 24.dp.toPx() }
    val tolerancePx = with(density) { 12.dp.toPx() }
    val rotateOffsetPx = with(density) { 36.dp.toPx() }

    fun selectedObject(): CanvasObject? = contentNow.find(uiNow.selectedId)

    CardViewport(
        content = shownWithDraft,
        backgroundColor = ui.snapshot.backgroundColor,
        modifier = modifier,
        zoomState = zoom,
        cardContent = {
            CardObjects(
                content = shownWithDraft,
                imageFile = imageFile,
                hidden = setOfNotNull(ui.editingTextId),
                dimmed = erasing,
                onTextMeasured = vm::textMeasured,
            )
        },
        overlay = {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.isConsumed) return@awaitEachGesture
                            val start = zoom.toCard(down.position)
                            val tolCard = tolerancePx / zoom.scale
                            when (uiNow.tool) {
                                Tool.PEN -> {
                                    down.consume()
                                    val p = prefsNow
                                    val hl = p.penTool == PenTool.HIGHLIGHTER
                                    val pts = arrayListOf(round1(start.x), round1(start.y))
                                    val ink = Stroke(
                                        newObjectId(), p.penTool,
                                        if (hl) p.highlighterColor else p.penColor,
                                        if (hl) p.highlighterWidth else p.penWidth,
                                        emptyList(),
                                    )
                                    draft = Draft.Ink(ink, pts)
                                    val ok = track(down) { pos ->
                                        val c = zoom.toCard(pos)
                                        val lx = pts[pts.size - 2]
                                        val ly = pts[pts.size - 1]
                                        if (hypot(c.x - lx, c.y - ly) >= MIN_POINT_SPACING) {
                                            pts += round1(c.x); pts += round1(c.y)
                                            draftTick++
                                        }
                                    }
                                    draft = null
                                    if (ok) vm.commit(contentNow.add(ink.copy(points = pts.toList())))
                                }
                                Tool.ERASER -> {
                                    down.consume()
                                    var gone = contentNow.erasedAt(start, ERASER_RADIUS)
                                    erasing = gone
                                    val ok = track(down) { pos ->
                                        val more = contentNow.erasedAt(zoom.toCard(pos), ERASER_RADIUS)
                                        if (!gone.containsAll(more)) {
                                            gone = gone + more
                                            erasing = gone
                                        }
                                    }
                                    erasing = emptySet()
                                    if (ok && gone.isNotEmpty()) vm.commit(contentNow.withoutIds(gone))
                                }
                                Tool.SHAPE -> {
                                    down.consume()
                                    val p = prefsNow
                                    var shape = Shape(
                                        newObjectId(), p.shapeKind, start.x, start.y, start.x, start.y,
                                        p.shapeStrokeColor, p.shapeStrokeWidth, p.shapeFillColor,
                                    )
                                    draft = Draft.Figure(shape)
                                    val ok = track(down) { pos ->
                                        val c = zoom.toCard(pos)
                                        shape = shape.copy(x2 = c.x, y2 = c.y)
                                        draft = Draft.Figure(shape)
                                    }
                                    draft = null
                                    if (ok && hypot(shape.x2 - shape.x1, shape.y2 - shape.y1) >= 4f) {
                                        vm.commit(contentNow.add(shape.copy(
                                            x1 = round1(shape.x1), y1 = round1(shape.y1),
                                            x2 = round1(shape.x2), y2 = round1(shape.y2),
                                        )))
                                    }
                                }
                                Tool.TEXT -> {
                                    if (awaitSlop(down) != Slop.Tap) return@awaitEachGesture
                                    val hit = contentNow.objects.lastOrNull { it is TextBox && it.frame().contains(start) }
                                    when {
                                        hit != null -> vm.startEditingText(hit.id)
                                        uiNow.editingTextId != null -> vm.finishEditing()
                                        else -> vm.addTextBoxAt(start)
                                    }
                                }
                                Tool.SELECT -> {
                                    val sel = selectedObject()
                                    val handle = sel?.let { hitHandle(it, down.position, zoom, handleRadiusPx, rotateOffsetPx) }
                                    if (sel != null && handle != null) {
                                        down.consume()
                                        val startObj = sel
                                        var current: CanvasObject = sel
                                        moving = current
                                        val ok = track(down) { pos ->
                                            current = transformByHandle(startObj, handle, zoom.toCard(pos))
                                            moving = current
                                        }
                                        moving = null
                                        if (ok && current != startObj) vm.commit(contentNow.replace(current))
                                        return@awaitEachGesture
                                    }
                                    val hitId = contentNow.hitTest(start, tolCard)
                                    val dragged = when (val r = awaitSlop(down)) {
                                        Slop.Tap -> {
                                            // A tap: select what is under the finger (or nothing).
                                            vm.select(hitId)
                                            return@awaitEachGesture
                                        }
                                        Slop.Taken -> return@awaitEachGesture
                                        is Slop.Drag -> r.change
                                    }
                                    val obj = contentNow.find(hitId)
                                    if (obj == null || dragged.isConsumed) return@awaitEachGesture // empty space: let it scroll
                                    vm.select(obj.id)
                                    dragged.consume()
                                    var current: CanvasObject = obj
                                    moving = current
                                    val ok = track(down) { pos ->
                                        val c = zoom.toCard(pos)
                                        current = obj.translated(c.x - start.x, c.y - start.y)
                                        moving = current
                                    }
                                    moving = null
                                    if (ok && current != obj) vm.commit(contentNow.replace(current))
                                }
                            }
                        }
                    }
            ) {
                // Draft stroke or shape, drawn above the card without touching the card's layers.
                Canvas(Modifier.fillMaxSize()) {
                    draftTick // redraw as points are added
                    val d = draft ?: return@Canvas
                    val obj = when (d) {
                        is Draft.Ink -> d.stroke.copy(points = d.points.toList())
                        is Draft.Figure -> d.shape
                    }
                    clipRect {
                        translate(zoom.pan.x, zoom.pan.y) {
                            scale(zoom.scale, zoom.scale, pivot = Offset.Zero) { drawCanvasObject(obj) }
                        }
                    }
                }
                SelectionOverlay(shown, ui, zoom, rotateOffsetPx)
                val sel = shown.find(ui.selectedId)
                if (sel != null && moving == null && ui.tool == Tool.SELECT) {
                    SelectionActions(
                        obj = sel,
                        zoom = zoom,
                        onDelete = { vm.select(null); vm.commit(content.without(sel.id)) },
                        onDuplicate = {
                            val id = newObjectId()
                            vm.commit(content.duplicate(sel.id, id))
                            vm.select(id)
                        },
                        onFront = { vm.commit(content.bringToFront(sel.id)) },
                        onBack = { vm.commit(content.sendToBack(sel.id)) },
                        onEdit = { vm.startEditingText(sel.id) },
                        onStyle = { styleDialog = it },
                    )
                }
            }
        },
        topContent = {
            val rich = vm.editingText
            val box = content.find(ui.editingTextId) as? TextBox
            if (rich != null && box != null) {
                val focus = remember(box.id) { FocusRequester() }
                val d = LocalDensity.current
                Box(
                    Modifier
                        .offset(box.x.dp, box.y.dp)
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .width(box.width.dp)
                        .background(Color(box.boxColor))
                        .border(1.dp, Color(0x803F51B5))
                        .onSizeChanged { vm.textMeasured(box.id, with(d) { it.height.toDp().value }) }
                        .padding(TEXT_PADDING.dp)
                ) {
                    BasicRichTextEditor(
                        state = rich,
                        textStyle = CardTextStyle.copy(fontFamily = box.font.toFontFamily()),
                        cursorBrush = SolidColor(Color.Black),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                LaunchedEffect(box.id) {
                    focus.requestFocus()
                }
                LaunchedEffect(box.id, zoom.viewport) {
                    zoom.reveal(box.y, box.y + min(box.height, 160f))
                }
                // Keep the end of the text (where typing usually happens) above the keyboard as the box grows.
                LaunchedEffect(box.height) {
                    zoom.reveal(box.y + box.height - min(box.height, 48f), box.y + box.height)
                }
            }
        },
    )

    val styled = content.find(styleDialog?.substringAfter(':'))
    when (styleDialog?.substringBefore(':')) {
        "color" -> if (styled != null) {
            val initial = when (styled) {
                is TextBox -> styled.boxColor
                is Stroke -> styled.color
                is Shape -> styled.strokeColor
                else -> 0
            }
            ColorPickerDialog(
                title = if (styled is TextBox) stringResource(R.string.box_color) else stringResource(R.string.color),
                initial = initial,
                withOpacity = styled is TextBox,
                onPick = { c ->
                    styleDialog = null
                    if (c != 0) vm.addRecentColor(c)
                    vm.commit(content.replace(when (styled) {
                        is TextBox -> styled.copy(boxColor = c)
                        is Stroke -> styled.copy(color = c)
                        is Shape -> styled.copy(strokeColor = c)
                        else -> styled
                    }))
                },
                onDismiss = { styleDialog = null },
            )
        }
        "fill" -> if (styled is Shape) {
            ColorPickerDialog(
                title = stringResource(R.string.fill),
                initial = styled.fillColor,
                withOpacity = true,
                onPick = { c -> styleDialog = null; vm.commit(content.replace(styled.copy(fillColor = c))) },
                onDismiss = { styleDialog = null },
            )
        }
        "width" -> if (styled is Stroke || styled is Shape) {
            val initial = if (styled is Stroke) styled.width else (styled as Shape).strokeWidth
            var w by remember(styled.id) { mutableFloatStateOf(initial) }
            AlertDialog(
                onDismissRequest = { styleDialog = null },
                title = { Text(stringResource(R.string.thickness)) },
                text = { Slider(value = w, onValueChange = { w = it }, valueRange = 1f..30f) },
                confirmButton = {
                    TextButton(onClick = {
                        styleDialog = null
                        vm.commit(content.replace(if (styled is Stroke) styled.copy(width = w) else (styled as Shape).copy(strokeWidth = w)))
                    }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = { TextButton(onClick = { styleDialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

// ---- Gesture helpers ----

/** Follows one finger until it lifts (true) or a second finger / consumer takes over (false). */
private suspend fun AwaitPointerEventScope.track(down: PointerInputChange, onMove: (Offset) -> Unit): Boolean {
    while (true) {
        val e = awaitPointerEvent()
        val c = e.changes.firstOrNull { it.id == down.id } ?: return false
        if (e.changes.count { it.pressed } > 1) return false
        if (c.isConsumed && c.pressed) return false
        if (!c.pressed) {
            c.consume()
            return true
        }
        onMove(c.position)
        c.consume()
    }
}

private sealed interface Slop {
    /** Lifted without moving. */
    data object Tap : Slop
    /** A button or other child already handled the touch. */
    data object Taken : Slop
    /** Moved past touch slop (or a second finger came down). */
    data class Drag(val change: PointerInputChange) : Slop
}

private suspend fun AwaitPointerEventScope.awaitSlop(down: PointerInputChange): Slop {
    var total = Offset.Zero
    while (true) {
        val e = awaitPointerEvent()
        val c = e.changes.firstOrNull { it.id == down.id } ?: return Slop.Taken
        if (e.changes.count { it.pressed } > 1) return Slop.Drag(c)
        if (!c.pressed) return if (c.isConsumed) Slop.Taken else Slop.Tap
        total += c.positionChange()
        if (total.getDistance() > viewConfiguration.touchSlop) return Slop.Drag(c)
    }
}

// ---- Handles ----

private fun rotatePoint(p: Offset, center: Offset, degrees: Float): Offset {
    val r = Math.toRadians(degrees.toDouble())
    val c = cos(r).toFloat()
    val s = sin(r).toFloat()
    val d = p - center
    return Offset(center.x + d.x * c - d.y * s, center.y + d.x * s + d.y * c)
}

private fun handlesFor(o: CanvasObject): List<Handle> = when (o) {
    is TextBox -> listOf(Handle.L, Handle.R)
    is ImageItem -> Handle.entries.toList()
    else -> Handle.entries.filter { it != Handle.ROTATE }
}

private fun rotationOf(o: CanvasObject) = if (o is ImageItem) o.rotation else 0f

/** Handle positions in card units (rotated with the image). */
private fun handlePoints(o: CanvasObject, rotateOffsetCard: Float): Map<Handle, Offset> {
    val f = o.frame()
    val c = f.center
    val raw = mapOf(
        Handle.TL to f.topLeft, Handle.T to Offset(c.x, f.top), Handle.TR to f.topRight,
        Handle.R to Offset(f.right, c.y), Handle.BR to f.bottomRight, Handle.B to Offset(c.x, f.bottom),
        Handle.BL to f.bottomLeft, Handle.L to Offset(f.left, c.y),
        Handle.ROTATE to Offset(c.x, f.top - rotateOffsetCard),
    )
    val rot = rotationOf(o)
    return handlesFor(o).associateWith { h -> rotatePoint(raw.getValue(h), c, rot) }
}

private fun hitHandle(o: CanvasObject, screen: Offset, zoom: CardZoomState, radiusPx: Float, rotateOffsetPx: Float): Handle? {
    val pts = handlePoints(o, rotateOffsetPx / zoom.scale)
    return pts.entries
        .map { (h, p) -> h to (zoom.toScreen(p) - screen).getDistance() }
        .filter { it.second <= radiusPx }
        .minByOrNull { it.second }?.first
}

/** New object after dragging [handle] to card point [p]. */
private fun transformByHandle(o: CanvasObject, handle: Handle, p: Offset): CanvasObject {
    val f = o.frame()
    val center = f.center
    if (handle == Handle.ROTATE && o is ImageItem) {
        var deg = Math.toDegrees(atan2((p.y - center.y).toDouble(), (p.x - center.x).toDouble())).toFloat() + 90f
        deg = ((deg % 360f) + 360f) % 360f
        for (snap in listOf(0f, 90f, 180f, 270f, 360f)) if (abs(deg - snap) < 5f) deg = snap % 360f
        return o.copy(rotation = deg)
    }
    // Work in the object's own (unrotated) frame.
    val q = rotatePoint(p, center, -rotationOf(o))
    var l = f.left; var t = f.top; var r = f.right; var b = f.bottom
    when (handle) {
        Handle.TL -> { l = q.x; t = q.y }
        Handle.T -> t = q.y
        Handle.TR -> { r = q.x; t = q.y }
        Handle.R -> r = q.x
        Handle.BR -> { r = q.x; b = q.y }
        Handle.B -> b = q.y
        Handle.BL -> { l = q.x; b = q.y }
        Handle.L -> l = q.x
        Handle.ROTATE -> Unit
    }
    val corner = handle in setOf(Handle.TL, Handle.TR, Handle.BR, Handle.BL)
    if (o is ImageItem && corner && f.width > 0 && f.height > 0) {
        // Corners keep the picture's proportions, anchored at the opposite corner.
        val anchor = when (handle) {
            Handle.TL -> f.bottomRight; Handle.TR -> f.bottomLeft
            Handle.BR -> f.topLeft; else -> f.topRight
        }
        val s = max(abs(q.x - anchor.x) / f.width, abs(q.y - anchor.y) / f.height).coerceAtLeast(0.05f)
        val w = f.width * s
        val h = f.height * s
        val nl = if (q.x < anchor.x) anchor.x - w else anchor.x
        val nt = if (q.y < anchor.y) anchor.y - h else anchor.y
        return o.resized(Rect(nl, nt, nl + w, nt + h))
    }
    val rect = Rect(min(l, r), min(t, b), max(l, r), max(t, b))
    return if (o is TextBox) o.resized(Rect(rect.left, f.top, max(rect.right, rect.left + 40f), f.bottom)) else o.resized(rect)
}

@Composable
private fun SelectionOverlay(content: CardContent, ui: EditorUiState, zoom: CardZoomState, rotateOffsetPx: Float) {
    val sel = content.find(ui.selectedId) ?: return
    if (ui.tool != Tool.SELECT) return
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        val f = sel.frame()
        val rot = rotationOf(sel)
        val c = zoom.toScreen(f.center)
        val tl = zoom.toScreen(f.topLeft)
        val br = zoom.toScreen(f.bottomRight)
        rotate(rot, pivot = c) {
            drawRect(
                primary,
                topLeft = tl,
                size = androidx.compose.ui.geometry.Size(br.x - tl.x, br.y - tl.y),
                style = DrawStroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
            )
        }
        val pts = handlePoints(sel, rotateOffsetPx / zoom.scale)
        pts[Handle.ROTATE]?.let { rp ->
            drawLine(primary, zoom.toScreen(rotatePoint(Offset(f.center.x, f.top), f.center, rot)), zoom.toScreen(rp), 2.dp.toPx())
        }
        for ((h, p) in pts) {
            val s = zoom.toScreen(p)
            drawCircle(Color.White, radius = 9.dp.toPx(), center = s)
            drawCircle(primary, radius = 9.dp.toPx(), center = s, style = DrawStroke(width = 2.dp.toPx()))
            if (h == Handle.ROTATE) drawCircle(primary, radius = 4.dp.toPx(), center = s)
        }
    }
}

@Composable
private fun SelectionActions(
    obj: CanvasObject,
    zoom: CardZoomState,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
    onFront: () -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onStyle: (String) -> Unit,
) {
    val density = LocalDensity.current
    val bounds = zoom.toScreen(obj.frame())
    val barHeight = with(density) { 48.dp.toPx() }
    val gap = with(density) { 56.dp.toPx() }
    var barWidth by remember { mutableFloatStateOf(0f) }
    val y = (if (bounds.top - gap - barHeight > 0) bounds.top - gap - barHeight else bounds.bottom + gap)
        .coerceIn(0f, max(0f, zoom.viewport.height - barHeight))
    val x = (bounds.center.x - barWidth / 2).coerceIn(0f, max(0f, zoom.viewport.width - barWidth))
    Surface(
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .onSizeChanged { barWidth = it.width.toFloat() },
    ) {
        Row {
            if (obj is TextBox) {
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.edit_text)) }
                IconButton(onClick = { onStyle("color:${obj.id}") }) { Icon(Icons.Default.FormatColorFill, stringResource(R.string.box_color)) }
            }
            if (obj is Stroke || obj is Shape) {
                IconButton(onClick = { onStyle("color:${obj.id}") }) { Icon(Icons.Default.Palette, stringResource(R.string.color)) }
                IconButton(onClick = { onStyle("width:${obj.id}") }) { Icon(Icons.Default.LineWeight, stringResource(R.string.thickness)) }
            }
            if (obj is Shape) {
                IconButton(onClick = { onStyle("fill:${obj.id}") }) { Icon(Icons.Default.FormatColorFill, stringResource(R.string.fill)) }
            }
            IconButton(onClick = onDuplicate) { Icon(Icons.Default.ContentCopy, stringResource(R.string.duplicate)) }
            IconButton(onClick = onFront) { Icon(Icons.Default.FlipToFront, stringResource(R.string.bring_to_front)) }
            IconButton(onClick = onBack) { Icon(Icons.Default.FlipToBack, stringResource(R.string.send_to_back)) }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
        }
    }
}
