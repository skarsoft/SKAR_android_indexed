package com.skar.indexed.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.skar.indexed.data.ChapterEntity
import com.skar.indexed.data.ChapterSummary
import com.skar.indexed.data.ChapterTarget
import com.skar.indexed.data.CardSummary
import com.skar.indexed.data.LibraryRepository
import com.skar.indexed.data.SearchHit
import com.skar.indexed.data.SubjectEntity
import com.skar.indexed.data.SubjectSummary
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Colors given to new subjects in turn. */
val SUBJECT_COLORS = listOf(
    0xFF3F51B5, 0xFFE53935, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1, 0xFFD81B60, 0xFF6D4C41,
).map { it.toInt() }

private fun <T> kotlinx.coroutines.flow.Flow<T>.state(vm: ViewModel, initial: T): StateFlow<T> =
    stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

class HomeViewModel(private val repo: LibraryRepository) : ViewModel() {
    /** null until loaded. */
    val subjects: StateFlow<List<SubjectSummary>?> = repo.subjects().state(this, null)

    fun addSubject(name: String) = viewModelScope.launch {
        val n = subjects.value?.size ?: 0
        repo.addSubject(name, SUBJECT_COLORS[n % SUBJECT_COLORS.size])
    }

    fun reorder(list: List<SubjectSummary>) = viewModelScope.launch { repo.reorderSubjects(list.map { it.id }) }
}

class SubjectViewModel(private val repo: LibraryRepository, val subjectId: Long) : ViewModel() {
    val subject: StateFlow<SubjectEntity?> = repo.subject(subjectId).state(this, null)
    val chapters: StateFlow<List<ChapterSummary>?> = repo.chapters(subjectId).state(this, null)

    fun rename(name: String) = viewModelScope.launch { repo.renameSubject(subjectId, name) }
    fun setColor(color: Int) = viewModelScope.launch { repo.setSubjectColor(subjectId, color) }
    fun delete(done: () -> Unit) = viewModelScope.launch { repo.deleteSubject(subjectId); done() }
    fun clearMarks() = viewModelScope.launch { repo.clearMarksInSubject(subjectId) }
    fun addChapter(name: String) = viewModelScope.launch { repo.addChapter(subjectId, name) }
    fun renameChapter(id: Long, name: String) = viewModelScope.launch { repo.renameChapter(id, name) }
    fun deleteChapter(id: Long) = viewModelScope.launch { repo.deleteChapter(id) }
    fun reorder(list: List<ChapterSummary>) = viewModelScope.launch { repo.reorderChapters(list.map { it.id }) }
}

class ChapterViewModel(private val repo: LibraryRepository, val chapterId: Long) : ViewModel() {
    val chapter: StateFlow<ChapterEntity?> = repo.chapter(chapterId).state(this, null)
    val cards: StateFlow<List<CardSummary>?> = repo.cards(chapterId).state(this, null)

    fun rename(name: String) = viewModelScope.launch { repo.renameChapter(chapterId, name) }
    fun delete(done: () -> Unit) = viewModelScope.launch { repo.deleteChapter(chapterId); done() }
    fun clearMarks() = viewModelScope.launch { repo.clearMarksInChapter(chapterId) }
    fun addCard(open: (Long) -> Unit) = viewModelScope.launch { open(repo.addCard(chapterId)) }
    fun setMark(cardId: Long, on: Boolean) = viewModelScope.launch { repo.setStillLearning(cardId, on) }
    fun duplicate(cardId: Long) = viewModelScope.launch { repo.duplicateCard(cardId) }
    fun deleteCard(cardId: Long) = viewModelScope.launch { repo.deleteCard(cardId) }
    fun move(cardId: Long, toChapterId: Long) = viewModelScope.launch { repo.moveCard(cardId, toChapterId) }
    fun reorder(list: List<CardSummary>) = viewModelScope.launch { repo.reorderCards(list.map { it.id }) }
    suspend fun targets(): List<ChapterTarget> = repo.chapterTargets()
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModel(private val repo: LibraryRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val results: StateFlow<List<SearchHit>> = query
        .debounce(200)
        .distinctUntilChanged()
        .mapLatest { repo.search(it) }
        .state(this, emptyList())
}
