package com.skar.indexed.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    // ---- Subjects ----

    @Query(
        """
        SELECT s.id, s.name, s.color,
            (SELECT COUNT(*) FROM chapters c WHERE c.subjectId = s.id) AS chapterCount,
            (SELECT COUNT(*) FROM cards k JOIN chapters c ON k.chapterId = c.id WHERE c.subjectId = s.id) AS cardCount,
            (SELECT COUNT(*) FROM cards k JOIN chapters c ON k.chapterId = c.id
                WHERE c.subjectId = s.id AND k.stillLearning = 1) AS learningCount
        FROM subjects s ORDER BY s.position, s.id
        """
    )
    fun subjectSummaries(): Flow<List<SubjectSummary>>

    @Query("SELECT * FROM subjects ORDER BY position, id")
    suspend fun allSubjects(): List<SubjectEntity>

    @Query("SELECT * FROM subjects WHERE id = :id")
    fun subjectFlow(id: Long): Flow<SubjectEntity?>

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun subject(id: Long): SubjectEntity?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM subjects")
    suspend fun nextSubjectPosition(): Int

    @Insert
    suspend fun insertSubject(s: SubjectEntity): Long

    @Query("UPDATE subjects SET name = :name WHERE id = :id")
    suspend fun renameSubject(id: Long, name: String)

    @Query("UPDATE subjects SET color = :color WHERE id = :id")
    suspend fun setSubjectColor(id: Long, color: Int)

    @Query("UPDATE subjects SET position = :position WHERE id = :id")
    suspend fun setSubjectPosition(id: Long, position: Int)

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun deleteSubject(id: Long)

    // ---- Chapters ----

    @Query(
        """
        SELECT c.id, c.subjectId, c.name,
            (SELECT COUNT(*) FROM cards k WHERE k.chapterId = c.id) AS cardCount,
            (SELECT COUNT(*) FROM cards k WHERE k.chapterId = c.id AND k.stillLearning = 1) AS learningCount
        FROM chapters c WHERE c.subjectId = :subjectId ORDER BY c.position, c.id
        """
    )
    fun chapterSummaries(subjectId: Long): Flow<List<ChapterSummary>>

    @Query("SELECT * FROM chapters WHERE subjectId = :subjectId ORDER BY position, id")
    suspend fun chaptersOf(subjectId: Long): List<ChapterEntity>

    @Query("SELECT * FROM chapters WHERE id = :id")
    fun chapterFlow(id: Long): Flow<ChapterEntity?>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun chapter(id: Long): ChapterEntity?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM chapters WHERE subjectId = :subjectId")
    suspend fun nextChapterPosition(subjectId: Long): Int

    @Insert
    suspend fun insertChapter(c: ChapterEntity): Long

    @Query("UPDATE chapters SET name = :name WHERE id = :id")
    suspend fun renameChapter(id: Long, name: String)

    @Query("UPDATE chapters SET position = :position WHERE id = :id")
    suspend fun setChapterPosition(id: Long, position: Int)

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun deleteChapter(id: Long)

    @Query(
        """
        SELECT c.id AS chapterId, s.name AS subjectName, c.name AS chapterName
        FROM chapters c JOIN subjects s ON c.subjectId = s.id
        ORDER BY s.position, s.id, c.position, c.id
        """
    )
    suspend fun chapterTargets(): List<ChapterTarget>

    // ---- Cards ----

    @Query(
        """
        SELECT id, chapterId, title, stillLearning FROM cards
        WHERE chapterId = :chapterId ORDER BY position, id
        """
    )
    fun cardSummaries(chapterId: Long): Flow<List<CardSummary>>

    @Query("SELECT * FROM cards WHERE chapterId = :chapterId ORDER BY position, id")
    suspend fun cardsOf(chapterId: Long): List<CardEntity>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun card(id: Long): CardEntity?

    @Query("SELECT stillLearning FROM cards WHERE id = :id")
    fun stillLearningFlow(id: Long): Flow<Boolean?>

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM cards WHERE chapterId = :chapterId")
    suspend fun nextCardPosition(chapterId: Long): Int

    @Insert
    suspend fun insertCard(c: CardEntity): Long

    @Update
    suspend fun updateCard(c: CardEntity)

    @Query(
        """
        UPDATE cards SET title = :title, backgroundColor = :backgroundColor, contentJson = :contentJson,
            searchText = :searchText, updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun saveCard(id: Long, title: String, backgroundColor: Int, contentJson: String, searchText: String, updatedAt: Long)

    @Query("UPDATE cards SET position = position + 1 WHERE chapterId = :chapterId AND position > :after")
    suspend fun shiftCardsAfter(chapterId: Long, after: Int)

    @Query("UPDATE cards SET position = :position WHERE id = :id")
    suspend fun setCardPosition(id: Long, position: Int)

    @Query("UPDATE cards SET chapterId = :chapterId, position = :position WHERE id = :id")
    suspend fun moveCard(id: Long, chapterId: Long, position: Int)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCard(id: Long)

    @Query("UPDATE cards SET stillLearning = :on WHERE id = :id")
    suspend fun setStillLearning(id: Long, on: Boolean)

    @Query("UPDATE cards SET stillLearning = 0 WHERE chapterId = :chapterId")
    suspend fun clearMarksInChapter(chapterId: Long)

    @Query("UPDATE cards SET stillLearning = 0 WHERE chapterId IN (SELECT id FROM chapters WHERE subjectId = :subjectId)")
    suspend fun clearMarksInSubject(subjectId: Long)

    @Query(
        """
        SELECT k.id AS cardId, k.title AS title, s.name AS subjectName, c.name AS chapterName
        FROM cards k
        JOIN cards_fts ON k.id = cards_fts.rowid
        JOIN chapters c ON k.chapterId = c.id
        JOIN subjects s ON c.subjectId = s.id
        WHERE cards_fts MATCH :match
        ORDER BY s.position, s.id, c.position, c.id, k.position, k.id
        LIMIT 200
        """
    )
    suspend fun search(match: String): List<SearchHit>

    @Query(
        """
        SELECT k.id, k.title FROM cards k JOIN chapters c ON k.chapterId = c.id
        WHERE k.chapterId IN (:chapterIds) AND (:onlyStillLearning = 0 OR k.stillLearning = 1)
        ORDER BY c.position, c.id, k.position, k.id
        """
    )
    suspend fun cardsForTest(chapterIds: List<Long>, onlyStillLearning: Boolean): List<TestCard>

    @Query("SELECT contentJson FROM cards")
    suspend fun allContentJson(): List<String>
}
