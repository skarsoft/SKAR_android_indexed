package com.skar.indexed.editor

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mohamedrejeb.richeditor.model.RichTextState
import com.skar.indexed.card.CARD_WIDTH
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.CardFont
import com.skar.indexed.card.CardFormatException
import com.skar.indexed.card.CardJson
import com.skar.indexed.card.ImageItem
import com.skar.indexed.card.TextBox
import com.skar.indexed.card.WHITE
import com.skar.indexed.card.add
import com.skar.indexed.card.find
import com.skar.indexed.card.htmlToPlainText
import com.skar.indexed.card.isBlankCard
import com.skar.indexed.card.newObjectId
import com.skar.indexed.card.replace
import com.skar.indexed.card.without
import com.skar.indexed.data.CardStore
import com.skar.indexed.settings.SettingsRepository
import com.skar.indexed.settings.ToolPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.min

enum class Tool { SELECT, TEXT, PEN, ERASER, SHAPE }

data class EditorUiState(
    val loaded: Boolean = false,
    val missing: Boolean = false,
    val title: String = "",
    val snapshot: EditorSnapshot = EditorSnapshot(CardContent(), WHITE),
    val chapterId: Long = 0,
    val tool: Tool = Tool.TEXT,
    val selectedId: String? = null,
    val editingTextId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
)

private const val SAVE_DELAY_MS = 500L

class EditorViewModel(
    private val cardId: Long,
    private val store: CardStore,
    private val settings: SettingsRepository,
    private val saveScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state

    val toolPrefs: StateFlow<ToolPrefs> = settings.toolPrefs.stateIn(viewModelScope, SharingStarted.Eagerly, ToolPrefs())

    private var history = EditorHistory(EditorSnapshot(CardContent(), WHITE))
    private var delayJob: Job? = null
    private var watchJob: Job? = null
    private val saveLock = Mutex()
    private var left = false

    /** Rich text state of the box being edited (shared by the canvas and the formatting bar). */
    var editingText: RichTextState? = null
        private set

    init {
        viewModelScope.launch {
            val card = store.getCard(cardId)
            if (card == null) {
                _state.update { it.copy(loaded = true, missing = true) }
                return@launch
            }
            val content = try {
                CardJson.decode(card.contentJson)
            } catch (e: CardFormatException) {
                CardContent()
            }
            history = EditorHistory(EditorSnapshot(content, card.backgroundColor.takeIf { it != 0 } ?: WHITE))
            _state.update {
                it.copy(loaded = true, title = card.title, snapshot = history.current, chapterId = card.chapterId)
            }
            // A fresh card opens ready for typing.
            val only = content.objects.singleOrNull()
            if (card.title.isBlank() && only is TextBox && htmlToPlainText(only.html).isBlank()) {
                startEditingText(only.id)
            }
        }
    }

    private val content: CardContent get() = history.current.content

    private fun publish() {
        _state.update {
            it.copy(snapshot = history.current, canUndo = history.canUndo || editingCanUndo(), canRedo = history.canRedo || editingCanRedo())
        }
    }

    private fun editingCanUndo() = editingText?.history?.canUndo == true
    private fun editingCanRedo() = editingText?.history?.canRedo == true

    // ---- Changes ----

    fun setTitle(t: String) {
        _state.update { it.copy(title = t) }
        scheduleSave()
    }

    fun commit(newContent: CardContent) {
        history.push(history.current.copy(content = newContent))
        publish()
        scheduleSave()
    }

    fun commitBackground(color: Int) {
        history.push(history.current.copy(backgroundColor = color))
        publish()
        scheduleSave()
    }

    /** Text heights measured on screen: updates the card without an undo step. */
    fun textMeasured(id: String, height: Float) {
        val box = content.find(id) as? TextBox ?: return
        if (kotlin.math.abs(box.height - height) <= 0.5f) return
        history.replaceCurrent(history.current.copy(content = content.replace(box.copy(height = height))))
        publish()
        scheduleSave()
    }

    fun undo() {
        val t = editingText
        if (t != null && t.history.canUndo) {
            t.history.undo()
            publish()
            return
        }
        if (t != null) finishEditing()
        if (history.undo() != null) {
            dropMissingSelection()
            publish()
            scheduleSave()
        }
    }

    fun redo() {
        val t = editingText
        if (t != null && t.history.canRedo) {
            t.history.redo()
            publish()
            return
        }
        if (t != null) finishEditing()
        if (history.redo() != null) {
            dropMissingSelection()
            publish()
            scheduleSave()
        }
    }

    private fun dropMissingSelection() {
        val sel = _state.value.selectedId
        if (sel != null && content.find(sel) == null) _state.update { it.copy(selectedId = null) }
    }

    // ---- Tools and selection ----

    fun setTool(t: Tool) {
        if (editingText != null) finishEditing()
        _state.update { it.copy(tool = t, selectedId = if (t == Tool.SELECT) it.selectedId else null) }
    }

    fun select(id: String?) {
        _state.update { it.copy(selectedId = id) }
    }

    fun updateToolPrefs(transform: (ToolPrefs) -> ToolPrefs) {
        viewModelScope.launch { settings.updateToolPrefs(transform) }
    }

    fun addRecentColor(argb: Int) {
        viewModelScope.launch { settings.addRecentColor(argb) }
    }

    // ---- Text editing ----

    /** Creates a text box at a card point and starts editing it. */
    fun addTextBoxAt(p: Offset) {
        val x = p.x.coerceIn(0f, CARD_WIDTH - 60f)
        val box = TextBox(id = newObjectId(), x = x, y = p.y.coerceAtLeast(0f), width = min(240f, CARD_WIDTH - x - 8f))
        commit(content.add(box))
        startEditingText(box.id)
    }

    fun startEditingText(id: String) {
        if (_state.value.editingTextId == id) return
        if (editingText != null) finishEditing()
        val box = content.find(id) as? TextBox ?: return
        val rich = RichTextState().apply { setHtml(box.html) }
        // Loading the text must not be undoable.
        rich.history.clear()
        editingText = rich
        _state.update { it.copy(editingTextId = id, selectedId = null, tool = Tool.TEXT) }
        watchJob?.cancel()
        watchJob = viewModelScope.launch {
            snapshotFlow { rich.annotatedString }.drop(1).collect {
                publish()
                scheduleSave()
            }
        }
        publish()
    }

    /** Ends text editing: keeps the text as one undo step, or removes the box if it is empty. */
    fun finishEditing() {
        val rich = editingText ?: return
        val id = _state.value.editingTextId
        watchJob?.cancel()
        watchJob = null
        editingText = null
        _state.update { it.copy(editingTextId = null) }
        val box = content.find(id) as? TextBox
        if (box != null) {
            val html = rich.toHtml()
            when {
                htmlToPlainText(html).isBlank() -> commit(content.without(box.id))
                html != box.html -> commit(content.replace(box.copy(html = html)))
                else -> publish()
            }
        } else {
            publish()
        }
    }

    fun setEditingFont(font: CardFont) {
        val id = _state.value.editingTextId ?: return
        val box = content.find(id) as? TextBox ?: return
        commit(content.replace(box.copy(font = font)))
    }

    fun setBoxColor(id: String, color: Int) {
        val box = content.find(id) as? TextBox ?: return
        commit(content.replace(box.copy(boxColor = color)))
    }

    // ---- Pictures ----

    fun insertImage(name: String, pixelWidth: Int, pixelHeight: Int, visibleCenter: Offset) {
        if (editingText != null) finishEditing()
        val maxW = CARD_WIDTH * 0.8f
        val ratio = if (pixelWidth > 0 && pixelHeight > 0) pixelHeight.toFloat() / pixelWidth else 0.75f
        val w = maxW
        val h = w * ratio
        val item = ImageItem(
            id = newObjectId(),
            x = ((visibleCenter.x - w / 2)).coerceIn(0f, CARD_WIDTH - w),
            y = (visibleCenter.y - h / 2).coerceAtLeast(0f),
            width = w,
            height = h,
            file = name,
        )
        commit(content.add(item))
        _state.update { it.copy(tool = Tool.SELECT, selectedId = item.id) }
    }

    // ---- Saving ----

    /** What is saved: the current snapshot with any text being typed merged in. */
    private fun contentForSave(): CardContent {
        val rich = editingText ?: return content
        val box = content.find(_state.value.editingTextId) as? TextBox ?: return content
        return content.replace(box.copy(html = rich.toHtml()))
    }

    /*
     * Saving. All of this runs on the main thread, so the values written are read consistently.
     * Each change bumps [changeVersion]; a write captures the content and its version at once and
     * runs in [saveScope] under a FIFO lock, so a write that has started is never cancelled and
     * writes land in order. Leaving or backgrounding the app writes whatever is newer at once.
     */
    private var changeVersion = 0L
    private var queuedVersion = 0L

    private fun scheduleSave() {
        if (left || !_state.value.loaded || _state.value.missing) return
        changeVersion++
        delayJob?.cancel()
        delayJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            persist()
        }
    }

    /** Starts writing the current state if it is newer than what was already queued. */
    private fun persist(force: Boolean = false): Job? {
        delayJob?.cancel()
        if (!force && changeVersion <= queuedVersion) return null
        queuedVersion = changeVersion
        val title = _state.value.title
        val c = contentForSave()
        val bg = history.current.backgroundColor
        return saveScope.launch {
            withContext(NonCancellable) {
                saveLock.withLock { store.saveCard(cardId, title, bg, c) }
            }
        }
    }

    /** App going to the background: save now. */
    fun onStop() {
        if (left) return
        persist()
    }

    /** Leaving the card: save now, or delete it if it is completely blank. */
    fun onLeave() {
        if (left) return
        if (!_state.value.loaded || _state.value.missing) return
        val title = _state.value.title
        val c = contentForSave()
        if (isBlankCard(title, c)) {
            left = true
            delayJob?.cancel()
            saveScope.launch { withContext(NonCancellable) { saveLock.withLock { store.deleteCard(cardId) } } }
        } else {
            persist()
            left = true
        }
    }

    /** The card was deleted: never save it again. */
    fun discard() {
        left = true
        delayJob?.cancel()
    }

    /** Saves at once and waits (before duplicating the card). */
    suspend fun flushNow() {
        persist(force = true)?.join()
    }

    fun setStillLearning(on: Boolean) {
        saveScope.launch { store.setStillLearning(cardId, on) }
    }
}
