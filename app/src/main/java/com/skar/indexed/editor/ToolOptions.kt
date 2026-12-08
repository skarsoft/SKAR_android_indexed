package com.skar.indexed.editor

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import com.skar.indexed.ui.icons.Brush
import com.skar.indexed.ui.icons.Circle
import com.skar.indexed.ui.icons.CropSquare
import androidx.compose.material.icons.filled.Edit
import com.skar.indexed.ui.icons.FormatColorFill
import com.skar.indexed.ui.icons.mirrored.ArrowRightAlt
import com.skar.indexed.ui.icons.HorizontalRule
import com.skar.indexed.ui.icons.Palette
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.skar.indexed.card.PenTool
import com.skar.indexed.card.ShapeKind
import com.skar.indexed.settings.ToolPrefs
import com.skar.indexed.ui.common.ColorPickerDialog
import com.skar.indexed.ui.common.ColorSwatch

/** A color swatch button plus the recently used colors; "more" opens the full picker. */
@Composable
fun ColorChoice(
    label: String,
    current: Int,
    recent: List<Int>,
    withOpacity: Boolean,
    onPick: (Int) -> Unit,
    onRemember: (Int) -> Unit,
) {
    var picker by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { picker = true }) { Icon(Icons.Default.Palette, label) }
        ColorSwatch(current, Modifier.size(28.dp).clickable { picker = true })
        recent.filter { it != current }.take(6).forEach { c ->
            ColorSwatch(c, Modifier.padding(start = 6.dp).size(22.dp).clickable { onPick(c) })
        }
    }
    if (picker) {
        ColorPickerDialog(
            title = label,
            initial = current,
            withOpacity = withOpacity,
            onPick = { c -> picker = false; onPick(c); if (c != 0) onRemember(c) },
            onDismiss = { picker = false },
        )
    }
}

@Composable
private fun WidthSlider(value: Float, range: ClosedFloatingPointRange<Float>, onDone: (Float) -> Unit) {
    var w by remember(value) { mutableFloatStateOf(value) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Circle, null, Modifier.size(8.dp))
        Slider(
            value = w,
            onValueChange = { w = it },
            onValueChangeFinished = { onDone(w) },
            valueRange = range,
            modifier = Modifier.width(140.dp),
        )
        Icon(Icons.Default.Circle, null, Modifier.size(18.dp))
    }
}

@Composable
private fun ToggleIcon(selected: Boolean, icon: ImageVector, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
        modifier = Modifier.padding(end = 6.dp),
    )
}

@Composable
fun PenOptions(prefs: ToolPrefs, update: ((ToolPrefs) -> ToolPrefs) -> Unit, onRememberColor: (Int) -> Unit) {
    val hl = prefs.penTool == PenTool.HIGHLIGHTER
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleIcon(!hl, Icons.Default.Edit, stringResource(R.string.tool_pen)) { update { it.copy(penTool = PenTool.PEN) } }
        ToggleIcon(hl, Icons.Default.Brush, stringResource(R.string.highlighter)) { update { it.copy(penTool = PenTool.HIGHLIGHTER) } }
        ColorChoice(
            label = if (hl) stringResource(R.string.highlighter_color) else stringResource(R.string.pen_color),
            current = if (hl) prefs.highlighterColor else prefs.penColor,
            recent = prefs.recentColors,
            withOpacity = false,
            onPick = { c -> update { if (hl) it.copy(highlighterColor = c) else it.copy(penColor = c) } },
            onRemember = onRememberColor,
        )
        WidthSlider(if (hl) prefs.highlighterWidth else prefs.penWidth, 1f..30f) { w ->
            update { if (hl) it.copy(highlighterWidth = w) else it.copy(penWidth = w) }
        }
    }
}

@Composable
fun ShapeOptions(prefs: ToolPrefs, update: ((ToolPrefs) -> ToolPrefs) -> Unit, onRememberColor: (Int) -> Unit) {
    var fillPicker by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        listOf(
            Triple(ShapeKind.LINE, Icons.Default.HorizontalRule, R.string.shape_line),
            Triple(ShapeKind.ARROW, Icons.AutoMirrored.Default.ArrowRightAlt, R.string.shape_arrow),
            Triple(ShapeKind.RECTANGLE, Icons.Default.CropSquare, R.string.shape_rectangle),
            Triple(ShapeKind.ELLIPSE, Icons.Default.Circle, R.string.shape_ellipse),
        ).forEach { (kind, icon, label) ->
            val selected = prefs.shapeKind == kind
            IconButton(
                onClick = { update { it.copy(shapeKind = kind) } },
                modifier = if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
            ) { Icon(icon, stringResource(label)) }
        }
        ColorChoice(
            label = stringResource(R.string.line_color),
            current = prefs.shapeStrokeColor,
            recent = prefs.recentColors,
            withOpacity = false,
            onPick = { c -> update { it.copy(shapeStrokeColor = c) } },
            onRemember = onRememberColor,
        )
        IconButton(onClick = { fillPicker = true }) { Icon(Icons.Default.FormatColorFill, stringResource(R.string.fill)) }
        ColorSwatch(prefs.shapeFillColor, Modifier.size(22.dp).clickable { fillPicker = true })
        WidthSlider(prefs.shapeStrokeWidth, 1f..20f) { w -> update { it.copy(shapeStrokeWidth = w) } }
    }
    if (fillPicker) {
        ColorPickerDialog(
            title = stringResource(R.string.fill),
            initial = prefs.shapeFillColor,
            withOpacity = true,
            onPick = { c -> fillPicker = false; update { it.copy(shapeFillColor = c) } },
            onDismiss = { fillPicker = false },
        )
    }
}
