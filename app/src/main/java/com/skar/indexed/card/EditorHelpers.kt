package com.skar.indexed.card

import androidx.compose.ui.geometry.Offset

/** Ids of strokes/shapes that erasing at [p] would remove. */
fun CardContent.erasedAt(p: Offset, radius: Float): Set<String> {
    val after = erase(listOf(p), radius)
    if (after === this) return emptySet()
    val kept = after.objects.mapTo(HashSet()) { it.id }
    return objects.filter { it.id !in kept }.mapTo(HashSet()) { it.id }
}

fun CardContent.withoutIds(ids: Set<String>): CardContent =
    if (ids.isEmpty()) this else copy(objects = objects.filterNot { it.id in ids })
