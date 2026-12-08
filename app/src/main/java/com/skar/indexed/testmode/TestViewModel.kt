package com.skar.indexed.testmode

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.CardFormatException
import com.skar.indexed.card.CardJson
import com.skar.indexed.card.WHITE
import com.skar.indexed.data.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class ShownCard(val id: Long, val content: CardContent, val backgroundColor: Int)

class TestViewModel(
    private val repo: LibraryRepository,
    private val saveScope: CoroutineScope,
    private val chapterIds: List<Long>,
    onlyStillLearning: Boolean,
    shuffle: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow<TestState?>(null)
    /** null while loading. */
    val state: StateFlow<TestState?> = _state

    private val _shown = MutableStateFlow<ShownCard?>(null)
    val shown: StateFlow<ShownCard?> = _shown

    /** Whether any card in this test's chapters is marked (for "test still-learning cards now"). */
    private val _anyMarked = MutableStateFlow(false)
    val anyMarked: StateFlow<Boolean> = _anyMarked

    /** Subject or chapter name; [TestTitle.chapters] > 0 when only some of a subject's chapters are tested. */
    private val _title = MutableStateFlow(TestTitle())
    val title: StateFlow<TestTitle> = _title

    init {
        viewModelScope.launch {
            _state.value = startTest(repo.cardsForTest(chapterIds, onlyStillLearning), shuffle)
            _title.value = scopeTitle()
        }
    }

    private suspend fun scopeTitle(): TestTitle {
        if (chapterIds.size == 1) return TestTitle(repo.chapterById(chapterIds[0])?.name.orEmpty())
        val subjectId = repo.chapterById(chapterIds.firstOrNull() ?: return TestTitle())?.subjectId ?: return TestTitle()
        val subject = repo.subjectById(subjectId)?.name.orEmpty()
        val all = repo.chapterIdsOf(subjectId)
        return TestTitle(subject, if (all.size == chapterIds.size) 0 else chapterIds.size)
    }

    fun toggleReveal() {
        val s = _state.value ?: return
        val next = s.toggleReveal()
        _state.value = next
        if (next.revealed) load(next.current?.id) else _shown.value = null
    }

    fun next() {
        _state.value = _state.value?.next()
        _shown.value = null
        refreshAnyMarked()
    }

    fun markStillLearning() {
        val s = _state.value ?: return
        val id = s.current?.id ?: return
        saveScope.launch { repo.setStillLearning(id, true) }
        _state.value = s.markStillLearning()
        _shown.value = null
        if (_state.value?.finished == true) _anyMarked.value = true
    }

    private fun refreshAnyMarked() {
        if (_state.value?.finished != true) return
        viewModelScope.launch {
            _anyMarked.value = (_state.value?.markedIds?.isNotEmpty() == true) ||
                repo.cardsForTest(chapterIds, onlyStillLearning = true).isNotEmpty()
        }
    }

    private fun load(id: Long?) {
        id ?: return
        viewModelScope.launch {
            val card = repo.getCard(id) ?: return@launch
            val content = try {
                CardJson.decode(card.contentJson)
            } catch (e: CardFormatException) {
                CardContent()
            }
            if (_state.value?.current?.id == id) {
                _shown.value = ShownCard(id, content, card.backgroundColor.takeIf { it != 0 } ?: WHITE)
            }
        }
    }
}

data class TestTitle(val name: String = "", val chapters: Int = 0)
