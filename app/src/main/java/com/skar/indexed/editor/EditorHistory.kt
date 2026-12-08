package com.skar.indexed.editor

import com.skar.indexed.card.CardContent

data class EditorSnapshot(val content: CardContent, val backgroundColor: Int)

/** Undo/redo of card snapshots. Lives only while the card is open. */
class EditorHistory(initial: EditorSnapshot, private val limit: Int = 100) {
    private val undoStack = ArrayDeque<EditorSnapshot>()
    private val redoStack = ArrayDeque<EditorSnapshot>()

    var current: EditorSnapshot = initial
        private set

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Records a new step. */
    fun push(s: EditorSnapshot) {
        if (s == current) return
        undoStack.addLast(current)
        while (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
        current = s
    }

    /** Changes the current state without a new undo step (e.g. a measured text height). */
    fun replaceCurrent(s: EditorSnapshot) {
        current = s
    }

    fun undo(): EditorSnapshot? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        current = prev
        return prev
    }

    fun redo(): EditorSnapshot? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        current = next
        return next
    }
}
