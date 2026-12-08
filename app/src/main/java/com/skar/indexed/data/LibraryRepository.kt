package com.skar.indexed.data

import androidx.room.withTransaction
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.CardFormatException
import com.skar.indexed.card.CardJson
import com.skar.indexed.card.imageFiles
import com.skar.indexed.card.newCardContent
import com.skar.indexed.card.searchTextOf
import kotlinx.coroutines.flow.Flow

/** What the card editor needs from storage. */
interface CardStore {
    suspend fun getCard(id: Long): CardEntity?
    suspend fun saveCard(id: Long, title: String, backgroundColor: Int, content: CardContent)
    suspend fun deleteCard(id: Long)
    suspend fun setStillLearning(cardId: Long, on: Boolean)
}

class LibraryRepository(
    private val db: IndexedDatabase,
    private val now: () -> Long = System::currentTimeMillis,
) : CardStore {
    private val dao = db.dao()

    fun subjects(): Flow<List<SubjectSummary>> = dao.subjectSummaries()
    fun subject(id: Long): Flow<SubjectEntity?> = dao.subjectFlow(id)
    fun chapters(subjectId: Long): Flow<List<ChapterSummary>> = dao.chapterSummaries(subjectId)
    fun chapter(id: Long): Flow<ChapterEntity?> = dao.chapterFlow(id)
    fun cards(chapterId: Long): Flow<List<CardSummary>> = dao.cardSummaries(chapterId)
    fun stillLearning(cardId: Long): Flow<Boolean?> = dao.stillLearningFlow(cardId)

    suspend fun allSubjects(): List<SubjectEntity> = dao.allSubjects()
    suspend fun chapterById(id: Long): ChapterEntity? = dao.chapter(id)
    suspend fun subjectById(id: Long): SubjectEntity? = dao.subject(id)

    suspend fun addSubject(name: String, color: Int): Long = db.withTransaction {
        dao.insertSubject(SubjectEntity(name = name, color = color, position = dao.nextSubjectPosition()))
    }

    suspend fun renameSubject(id: Long, name: String) = dao.renameSubject(id, name)
    suspend fun setSubjectColor(id: Long, color: Int) = dao.setSubjectColor(id, color)
    suspend fun deleteSubject(id: Long) = dao.deleteSubject(id)

    suspend fun addChapter(subjectId: Long, name: String): Long = db.withTransaction {
        dao.insertChapter(ChapterEntity(subjectId = subjectId, name = name, position = dao.nextChapterPosition(subjectId)))
    }

    suspend fun renameChapter(id: Long, name: String) = dao.renameChapter(id, name)
    suspend fun deleteChapter(id: Long) = dao.deleteChapter(id)

    suspend fun addCard(chapterId: Long): Long = db.withTransaction {
        val content = newCardContent()
        val t = now()
        dao.insertCard(
            CardEntity(
                chapterId = chapterId,
                title = "",
                position = dao.nextCardPosition(chapterId),
                contentJson = CardJson.encode(content),
                searchText = "",
                createdAt = t,
                updatedAt = t,
            )
        )
    }

    override suspend fun getCard(id: Long): CardEntity? = dao.card(id)

    override suspend fun saveCard(id: Long, title: String, backgroundColor: Int, content: CardContent) {
        dao.saveCard(id, title, backgroundColor, CardJson.encode(content), searchTextOf(title, content), now())
    }

    override suspend fun deleteCard(id: Long) = dao.deleteCard(id)

    /** Copy placed right after the original. Image files are shared, not copied. */
    suspend fun duplicateCard(id: Long): Long = db.withTransaction {
        val c = dao.card(id) ?: error("Card $id not found")
        dao.shiftCardsAfter(c.chapterId, c.position)
        val t = now()
        dao.insertCard(c.copy(id = 0, position = c.position + 1, createdAt = t, updatedAt = t))
    }

    suspend fun moveCard(id: Long, toChapterId: Long) = db.withTransaction {
        val c = dao.card(id) ?: return@withTransaction
        if (c.chapterId == toChapterId) return@withTransaction
        dao.moveCard(id, toChapterId, dao.nextCardPosition(toChapterId))
    }

    suspend fun reorderSubjects(ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { i, id -> dao.setSubjectPosition(id, i) }
    }

    suspend fun reorderChapters(ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { i, id -> dao.setChapterPosition(id, i) }
    }

    suspend fun reorderCards(ids: List<Long>) = db.withTransaction {
        ids.forEachIndexed { i, id -> dao.setCardPosition(id, i) }
    }

    override suspend fun setStillLearning(cardId: Long, on: Boolean) = dao.setStillLearning(cardId, on)
    suspend fun clearMarksInChapter(chapterId: Long) = dao.clearMarksInChapter(chapterId)
    suspend fun clearMarksInSubject(subjectId: Long) = dao.clearMarksInSubject(subjectId)

    suspend fun search(query: String): List<SearchHit> {
        val match = FtsQuery.build(query) ?: return emptyList()
        return dao.search(match)
    }

    suspend fun cardsForTest(chapterIds: List<Long>, onlyStillLearning: Boolean): List<TestCard> =
        if (chapterIds.isEmpty()) emptyList() else dao.cardsForTest(chapterIds, onlyStillLearning)

    suspend fun chapterIdsOf(subjectId: Long): List<Long> = dao.chaptersOf(subjectId).map { it.id }

    suspend fun chapterTargets(): List<ChapterTarget> = dao.chapterTargets()

    /**
     * Every image file any card refers to, or null if some card can't be read (then nothing may be
     * deleted, because that card's pictures are unknown).
     */
    suspend fun referencedImages(): Set<String>? {
        val all = mutableSetOf<String>()
        for (json in dao.allContentJson()) {
            try {
                all += CardJson.decode(json).imageFiles()
            } catch (e: CardFormatException) {
                return null
            }
        }
        return all
    }
}
