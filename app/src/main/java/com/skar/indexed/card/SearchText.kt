package com.skar.indexed.card

import androidx.compose.ui.text.font.FontFamily
import com.mohamedrejeb.ksoup.entities.KsoupEntities

private val blockTags = Regex("(?i)<\\s*(br\\s*/?|/p|/li|/h[1-6]|/div|/ul|/ol)\\s*>")
private val anyTag = Regex("<[^>]*>")
private val spaces = Regex("\\s+")

/** Plain text of a rich text box's HTML, for search and blank checks. */
fun htmlToPlainText(html: String): String {
    if (html.isBlank()) return ""
    val noBlocks = blockTags.replace(html, " ")
    val noTags = anyTag.replace(noBlocks, "")
    return KsoupEntities.decodeHtml(noTags).replace(' ', ' ').replace(spaces, " ").trim()
}

/** Title plus the text of every text box, used for full-text search. */
fun searchTextOf(title: String, content: CardContent): String =
    (listOf(title) + content.objects.filterIsInstance<TextBox>().map { htmlToPlainText(it.html) })
        .filter { it.isNotBlank() }
        .joinToString(" ")

/** True when the card has no title and nothing but empty text boxes. */
fun isBlankCard(title: String, content: CardContent): Boolean =
    title.isBlank() && content.objects.all { it is TextBox && htmlToPlainText(it.html).isBlank() }

fun CardFont.toFontFamily(): FontFamily = when (this) {
    CardFont.DEFAULT -> FontFamily.Default
    CardFont.SERIF -> FontFamily.Serif
    CardFont.MONOSPACE -> FontFamily.Monospace
    CardFont.CURSIVE -> FontFamily.Cursive
}

val CardFont.label: String
    get() = when (this) {
        CardFont.DEFAULT -> "Default"
        CardFont.SERIF -> "Serif"
        CardFont.MONOSPACE -> "Monospace"
        CardFont.CURSIVE -> "Cursive"
    }
