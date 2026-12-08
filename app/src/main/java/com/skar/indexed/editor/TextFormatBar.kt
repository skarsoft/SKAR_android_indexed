package com.skar.indexed.editor

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.skar.indexed.ui.icons.mirrored.FormatAlignLeft
import com.skar.indexed.ui.icons.mirrored.FormatAlignRight
import com.skar.indexed.ui.icons.mirrored.FormatListBulleted
import com.skar.indexed.ui.icons.FormatAlignCenter
import com.skar.indexed.ui.icons.FormatBold
import com.skar.indexed.ui.icons.FormatColorFill
import com.skar.indexed.ui.icons.FormatColorText
import com.skar.indexed.ui.icons.FormatItalic
import com.skar.indexed.ui.icons.FormatListNumbered
import com.skar.indexed.ui.icons.FormatStrikethrough
import com.skar.indexed.ui.icons.FormatUnderlined
import com.skar.indexed.ui.icons.FormatSize
import com.skar.indexed.ui.icons.BorderColor
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.sp
import com.mohamedrejeb.richeditor.model.HeadingStyle
import com.mohamedrejeb.richeditor.model.RichTextState
import com.skar.indexed.card.CardFont
import com.skar.indexed.card.TextBox
import com.skar.indexed.card.labelRes
import com.skar.indexed.card.toFontFamily
import com.skar.indexed.ui.common.ColorPickerDialog
import com.skar.indexed.ui.common.ColorSwatch

private val SIZES = listOf(12, 14, 16, 20, 24, 32, 40)

/** Formatting tools for the text box being edited. Sits above the keyboard. */
@Composable
fun TextFormatBar(
    rich: RichTextState,
    box: TextBox,
    recent: List<Int>,
    onFont: (CardFont) -> Unit,
    onBoxColor: (Int) -> Unit,
    onRememberColor: (Int) -> Unit,
) {
    var menu by remember { mutableStateOf<String?>(null) }
    val span = rich.currentSpanStyle
    val heading = rich.currentHeadingStyle
    val align = rich.currentParagraphStyle.textAlign

    Surface(tonalElevation = 3.dp) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Font family (whole box)
            Box {
                TextButton(onClick = { menu = "font" }) { Text(stringResource(box.font.labelRes), fontFamily = box.font.toFontFamily()) }
                DropdownMenu(expanded = menu == "font", onDismissRequest = { menu = null }) {
                    CardFont.entries.forEach { f ->
                        DropdownMenuItem(text = { Text(stringResource(f.labelRes), fontFamily = f.toFontFamily()) }, onClick = { menu = null; onFont(f) })
                    }
                }
            }
            // Size
            Box {
                IconButton(onClick = { menu = "size" }) { Icon(Icons.Default.FormatSize, stringResource(R.string.text_size)) }
                DropdownMenu(expanded = menu == "size", onDismissRequest = { menu = null }) {
                    SIZES.forEach { n ->
                        val current = span.fontSize.isSpecified && span.fontSize.value.toInt() == n
                        DropdownMenuItem(
                            text = { Text("$n", fontSize = (n.coerceAtMost(28)).sp, fontWeight = if (current) FontWeight.Bold else null) },
                            onClick = { menu = null; rich.addSpanStyle(SpanStyle(fontSize = n.sp)) },
                        )
                    }
                }
            }
            Divider()
            Toggle(Icons.Default.FormatBold, stringResource(R.string.bold), span.fontWeight == FontWeight.Bold) {
                rich.toggleSpanStyle(SpanStyle(fontWeight = FontWeight.Bold))
            }
            Toggle(Icons.Default.FormatItalic, stringResource(R.string.italic), span.fontStyle == FontStyle.Italic) {
                rich.toggleSpanStyle(SpanStyle(fontStyle = FontStyle.Italic))
            }
            Toggle(Icons.Default.FormatUnderlined, stringResource(R.string.underline), span.textDecoration?.contains(TextDecoration.Underline) == true) {
                rich.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.Underline))
            }
            Toggle(Icons.Default.FormatStrikethrough, stringResource(R.string.strikethrough), span.textDecoration?.contains(TextDecoration.LineThrough) == true) {
                rich.toggleSpanStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
            }
            Divider()
            // Text color and highlight
            ColorMenu(
                icon = Icons.Default.FormatColorText,
                label = stringResource(R.string.text_color),
                current = if (span.color.isSpecified) span.color.toArgb() else 0xFF000000.toInt(),
                recent = recent,
                withNone = false,
                open = menu == "color",
                setOpen = { menu = if (it) "color" else null },
                onPick = { c -> rich.addSpanStyle(SpanStyle(color = Color(c))) },
                onRememberColor = onRememberColor,
            )
            ColorMenu(
                icon = Icons.Default.BorderColor,
                label = stringResource(R.string.highlight),
                current = if (span.background.isSpecified) span.background.toArgb() else 0,
                recent = recent,
                withNone = true,
                open = menu == "highlight",
                setOpen = { menu = if (it) "highlight" else null },
                onPick = { c ->
                    if (c == 0) rich.removeSpanStyle(SpanStyle(background = span.background))
                    else rich.addSpanStyle(SpanStyle(background = Color(c)))
                },
                onRememberColor = onRememberColor,
            )
            Divider()
            // Headings
            listOf(HeadingStyle.H1 to "H1", HeadingStyle.H2 to "H2", HeadingStyle.H3 to "H3").forEach { (h, label) ->
                val on = heading == h
                TextButton(
                    onClick = { rich.setHeadingStyle(if (on) HeadingStyle.Normal else h) },
                    modifier = if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier,
                ) { Text(label, fontWeight = FontWeight.Bold) }
            }
            Divider()
            Toggle(Icons.AutoMirrored.Default.FormatListBulleted, stringResource(R.string.bullet_list), rich.isUnorderedList) { rich.toggleUnorderedList() }
            Toggle(Icons.Default.FormatListNumbered, stringResource(R.string.numbered_list), rich.isOrderedList) { rich.toggleOrderedList() }
            Divider()
            Toggle(Icons.AutoMirrored.Default.FormatAlignLeft, stringResource(R.string.align_left), align == TextAlign.Left || align == TextAlign.Start || align == TextAlign.Unspecified) {
                rich.addParagraphStyle(ParagraphStyle(textAlign = TextAlign.Left))
            }
            Toggle(Icons.Default.FormatAlignCenter, stringResource(R.string.align_center), align == TextAlign.Center) {
                rich.addParagraphStyle(ParagraphStyle(textAlign = TextAlign.Center))
            }
            Toggle(Icons.AutoMirrored.Default.FormatAlignRight, stringResource(R.string.align_right), align == TextAlign.Right || align == TextAlign.End) {
                rich.addParagraphStyle(ParagraphStyle(textAlign = TextAlign.Right))
            }
            Divider()
            // Box background
            ColorMenu(
                icon = Icons.Default.FormatColorFill,
                label = stringResource(R.string.box_color),
                current = box.boxColor,
                recent = recent,
                withNone = true,
                open = menu == "box",
                setOpen = { menu = if (it) "box" else null },
                onPick = onBoxColor,
                onRememberColor = onRememberColor,
            )
        }
    }
}

@Composable
private fun Divider() {
    VerticalDivider(Modifier.padding(horizontal = 4.dp).size(width = 1.dp, height = 24.dp))
}

@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)) else Modifier,
    ) { Icon(icon, label, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
}

/** Icon that opens recent colors, stringResource(R.string.none) (optional) and stringResource(R.string.more_colors). */
@Composable
private fun ColorMenu(
    icon: ImageVector,
    label: String,
    current: Int,
    recent: List<Int>,
    withNone: Boolean,
    open: Boolean,
    setOpen: (Boolean) -> Unit,
    onPick: (Int) -> Unit,
    onRememberColor: (Int) -> Unit,
) {
    var picker by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { setOpen(true) }) {
            Box(contentAlignment = Alignment.BottomCenter) {
                Icon(icon, label)
                ColorSwatch(current, Modifier.size(width = 18.dp, height = 5.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { setOpen(false) }) {
            if (recent.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    recent.forEach { c ->
                        ColorSwatch(c, Modifier.padding(end = 8.dp).size(28.dp).clickable { setOpen(false); onPick(c) })
                    }
                }
            }
            if (withNone) DropdownMenuItem(text = { Text(stringResource(R.string.none)) }, onClick = { setOpen(false); onPick(0) })
            DropdownMenuItem(text = { Text(stringResource(R.string.more_colors)) }, onClick = { setOpen(false); picker = true })
        }
    }
    if (picker) {
        ColorPickerDialog(
            title = label,
            initial = if (current == 0) 0xFFFFEB3B.toInt() else current,
            withOpacity = withNone,
            onPick = { c -> picker = false; onPick(c); if (c != 0) onRememberColor(c) },
            onDismiss = { picker = false },
        )
    }
}
