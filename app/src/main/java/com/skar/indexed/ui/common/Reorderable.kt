package com.skar.indexed.ui.common

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex

/**
 * A list whose rows can be dragged by a handle to reorder them. The dragged row follows the finger
 * directly; other rows jump into place (no animations, per the SKAR spec).
 */
@Composable
fun <T : Any> ReorderableList(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (List<T>) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    itemContent: @Composable (item: T, handle: Modifier, dragging: Boolean) -> Unit,
) {
    val listState = rememberLazyListState()
    var draggingKey by remember { mutableStateOf<Any?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    var working by remember { mutableStateOf(items) }
    if (draggingKey == null && working !== items) working = items

    LazyColumn(modifier, state = listState, contentPadding = contentPadding) {
        itemsIndexed(working, key = { _, it -> key(it) }) { _, item ->
            val k = key(item)
            val dragging = k == draggingKey
            val handle = Modifier.pointerInput(k) {
                detectDragGestures(
                    onDragStart = { draggingKey = k; offset = 0f },
                    onDragEnd = {
                        val result = working
                        draggingKey = null; offset = 0f
                        if (result != items) onReorder(result)
                    },
                    onDragCancel = { draggingKey = null; offset = 0f; working = items },
                ) { change, amount ->
                    change.consume()
                    offset += amount.y
                    val infos = listState.layoutInfo.visibleItemsInfo
                    val index = working.indexOfFirst { key(it) == k }
                    val me = infos.firstOrNull { it.key == k } ?: return@detectDragGestures
                    val center = me.offset + offset + me.size / 2f
                    val next = infos.firstOrNull { it.index == index + 1 }
                    val prev = infos.firstOrNull { it.index == index - 1 }
                    if (next != null && center > next.offset + next.size / 2f) {
                        working = working.toMutableList().apply { add(index + 1, removeAt(index)) }
                        offset -= next.size
                    } else if (prev != null && center < prev.offset + prev.size / 2f) {
                        working = working.toMutableList().apply { add(index - 1, removeAt(index)) }
                        offset += prev.size
                    }
                }
            }
            Box(
                Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) offset else 0f }
            ) {
                itemContent(item, handle, dragging)
            }
        }
    }
}
