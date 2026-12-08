package com.skar.indexed.transfer

import com.skar.indexed.card.CardContent
import kotlinx.serialization.Serializable

const val EXPORT_FORMAT_VERSION = 1
const val MANIFEST_NAME = "manifest.json"
const val IMAGES_PREFIX = "images/"

@Serializable
enum class ExportKind { BACKUP, SUBJECT, CHAPTER }

@Serializable
data class ExportManifest(
    val formatVersion: Int,
    val kind: ExportKind,
    val subjects: List<ExSubject>,
)

@Serializable
data class ExSubject(val name: String, val color: Int, val chapters: List<ExChapter>)

@Serializable
data class ExChapter(val name: String, val cards: List<ExCard>)

@Serializable
data class ExCard(
    val title: String,
    val stillLearning: Boolean,
    val backgroundColor: Int,
    val content: CardContent,
    val createdAt: Long,
    val updatedAt: Long,
)

sealed interface ExportScope {
    data object All : ExportScope
    data class Subject(val id: Long) : ExportScope
    data class Chapter(val id: Long) : ExportScope
}

val ExportManifest.chapterCount: Int get() = subjects.sumOf { it.chapters.size }
val ExportManifest.cardCount: Int get() = subjects.sumOf { s -> s.chapters.sumOf { it.cards.size } }
