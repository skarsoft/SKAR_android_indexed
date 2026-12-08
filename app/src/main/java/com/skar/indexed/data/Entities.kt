package com.skar.indexed.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import com.skar.indexed.card.WHITE

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: Int,
    val position: Int,
)

@Entity(
    tableName = "chapters",
    foreignKeys = [ForeignKey(
        entity = SubjectEntity::class,
        parentColumns = ["id"],
        childColumns = ["subjectId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("subjectId")],
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "cards",
    foreignKeys = [ForeignKey(
        entity = ChapterEntity::class,
        parentColumns = ["id"],
        childColumns = ["chapterId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("chapterId")],
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chapterId: Long,
    val title: String,
    val position: Int,
    val stillLearning: Boolean = false,
    val backgroundColor: Int = WHITE,
    val contentJson: String,
    /** Title plus all text box text, indexed by [CardFts]. */
    val searchText: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Fts4(contentEntity = CardEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "cards_fts")
data class CardFts(val searchText: String)

data class SubjectSummary(
    val id: Long,
    val name: String,
    val color: Int,
    val chapterCount: Int,
    val cardCount: Int,
    val learningCount: Int,
)

data class ChapterSummary(
    val id: Long,
    val subjectId: Long,
    val name: String,
    val cardCount: Int,
    val learningCount: Int,
)

data class CardSummary(
    val id: Long,
    val chapterId: Long,
    val title: String,
    val stillLearning: Boolean,
)

data class SearchHit(
    val cardId: Long,
    val title: String,
    val subjectName: String,
    val chapterName: String,
)

data class ChapterTarget(
    val chapterId: Long,
    val subjectName: String,
    val chapterName: String,
)

data class TestCard(
    val id: Long,
    val title: String,
)
