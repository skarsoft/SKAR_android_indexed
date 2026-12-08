package com.skar.indexed.ui.common

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.Color as AColor

private val SWATCHES = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835,
    0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF8E24AA, 0xFFFF00FF, 0xFF6D4C41,
).map { it.toInt() }

/** A round color sample. Transparent colors show over a checkerboard; fully clear shows a slash. */
@Composable
fun ColorSwatch(argb: Int, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(CircleShape).border(1.dp, Color.Gray, CircleShape)) {
        val cell = size.minDimension / 4
        for (i in 0 until 4) for (j in 0 until 4) {
            drawRect(
                if ((i + j) % 2 == 0) Color.LightGray else Color.White,
                Offset(i * cell, j * cell), Size(cell, cell),
            )
        }
        drawRect(Color(argb))
        if (AColor.alpha(argb) == 0) {
            drawLine(Color.Red, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx())
        }
    }
}

/**
 * Pick any color: quick swatches, a saturation/brightness square with a hue bar, or a hex code.
 * With [withOpacity], also an opacity slider and a stringResource(R.string.none) button (fully transparent).
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initial: Int,
    withOpacity: Boolean,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val start = remember { FloatArray(3).also { AColor.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(start[0]) }
    var sat by remember { mutableFloatStateOf(start[1]) }
    var value by remember { mutableFloatStateOf(start[2]) }
    var alpha by remember {
        mutableFloatStateOf(if (withOpacity) AColor.alpha(initial).let { if (it == 0) 1f else it / 255f } else 1f)
    }
    fun argb(a: Float = alpha) = AColor.HSVToColor((a * 255).toInt(), floatArrayOf(hue, sat, value))
    fun hexOf(c: Int) = "%06X".format(c and 0xFFFFFF)
    var hex by remember { mutableStateOf(hexOf(argb())) }

    fun set(c: Int) {
        val hsv = FloatArray(3)
        AColor.colorToHSV(c, hsv)
        hue = hsv[0]; sat = hsv[1]; value = hsv[2]
        hex = hexOf(c)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                // Swatches, two rows of six.
                for (row in SWATCHES.chunked(6)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { c -> ColorSwatch(c, Modifier.size(32.dp).clickable { set(c) }) }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // Saturation (left→right) and brightness (top→bottom) for the current hue.
                val pure = Color(AColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                fun at(p: Offset) {
                                    sat = (p.x / size.width).coerceIn(0f, 1f)
                                    value = 1f - (p.y / size.height).coerceIn(0f, 1f)
                                    hex = hexOf(argb())
                                }
                                at(awaitFirstDown().also { it.consume() }.position)
                                do {
                                    val ev = awaitPointerEvent()
                                    ev.changes.forEach { if (it.pressed) { at(it.position); it.consume() } }
                                } while (ev.changes.any { it.pressed })
                            }
                        },
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, pure)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val p = Offset(sat * size.width, (1f - value) * size.height)
                    drawCircle(Color.Black, 9.dp.toPx(), p, style = Stroke(3.dp.toPx()))
                    drawCircle(Color.White, 9.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
                }
                Spacer(Modifier.height(10.dp))

                // Hue bar.
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                fun at(p: Offset) {
                                    hue = (p.x / size.width).coerceIn(0f, 1f) * 360f
                                    hex = hexOf(argb())
                                }
                                at(awaitFirstDown().also { it.consume() }.position)
                                do {
                                    val ev = awaitPointerEvent()
                                    ev.changes.forEach { if (it.pressed) { at(it.position); it.consume() } }
                                } while (ev.changes.any { it.pressed })
                            }
                        },
                ) {
                    val hues = (0..6).map { Color(AColor.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }
                    drawRect(Brush.horizontalGradient(hues))
                    val x = hue / 360f * size.width
                    drawCircle(Color.White, size.height / 2 - 2.dp.toPx(), Offset(x, size.height / 2), style = Stroke(3.dp.toPx()))
                }
                Spacer(Modifier.height(10.dp))

                if (withOpacity) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.opacity), fontSize = 13.sp)
                        Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0.05f..1f, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                        Text("${(alpha * 100).toInt()}%", fontSize = 13.sp, modifier = Modifier.width(40.dp))
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hex,
                        onValueChange = { v ->
                            val clean = v.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                            hex = clean
                            if (clean.length == 6) {
                                val c = clean.toLong(16).toInt() or 0xFF000000.toInt()
                                val hsv = FloatArray(3)
                                AColor.colorToHSV(c, hsv)
                                hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                            }
                        },
                        prefix = { Text("#") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.width(140.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    ColorSwatch(argb(), Modifier.size(44.dp))
                }
            }
        },
        confirmButton = { Button(onClick = { onPick(argb()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = {
            Row {
                if (withOpacity) TextButton(onClick = { onPick(0) }) { Text(stringResource(R.string.none)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
