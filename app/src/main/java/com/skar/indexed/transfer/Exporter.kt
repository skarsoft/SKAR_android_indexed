@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.skar.indexed.transfer

import com.skar.indexed.card.CardFormatException
import com.skar.indexed.card.CardJson
import com.skar.indexed.card.ImageItem
import com.skar.indexed.card.imageFiles
import kotlinx.serialization.json.encodeToStream
import java.io.FilterOutputStream
import com.skar.indexed.data.ImageStore
import com.skar.indexed.data.IndexedDatabase
import com.skar.indexed.data.SubjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Writes subjects, chapters and cards (with their pictures) to a zip file. */
class Exporter(private val db: IndexedDatabase, private val images: ImageStore) {
    private val dao = db.dao()

    suspend fun export(scope: ExportScope, out: OutputStream) = withContext(Dispatchers.IO) {
        val manifest = buildManifest(scope)
        val files = manifest.subjects.flatMap { s -> s.chapters.flatMap { c -> c.cards.flatMap { it.content.imageFiles() } } }.toSet()
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_NAME))
            // Streamed, so a big library doesn't need the whole JSON text in memory.
            CardJson.json.encodeToStream(ExportManifest.serializer(), manifest, NonClosing(zip))
            zip.closeEntry()
            for (name in files) {
                val f = images.file(name)
                if (!f.isFile) continue
                zip.putNextEntry(ZipEntry(IMAGES_PREFIX + name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private suspend fun buildManifest(scope: ExportScope): ExportManifest {
        val keepMarks = scope is ExportScope.All
        suspend fun chaptersOf(subjectId: Long, onlyChapter: Long? = null): List<ExChapter> =
            dao.chaptersOf(subjectId).filter { onlyChapter == null || it.id == onlyChapter }.map { ch ->
                ExChapter(
                    name = ch.name,
                    cards = dao.cardsOf(ch.id).mapNotNull { k ->
                        val decoded = try { CardJson.decode(k.contentJson) } catch (e: CardFormatException) { return@mapNotNull null }
                        // A picture file that has gone missing is left out, so the backup can still be restored.
                        val content = decoded.copy(objects = decoded.objects.filter { it !is ImageItem || images.file(it.file).isFile })
                        ExCard(
                            title = k.title,
                            stillLearning = keepMarks && k.stillLearning,
                            backgroundColor = k.backgroundColor,
                            content = content,
                            createdAt = k.createdAt,
                            updatedAt = k.updatedAt,
                        )
                    },
                )
            }

        fun SubjectEntity.ex(chapters: List<ExChapter>) = ExSubject(name, color, chapters)

        return when (scope) {
            ExportScope.All -> ExportManifest(
                EXPORT_FORMAT_VERSION, ExportKind.BACKUP,
                dao.allSubjects().map { it.ex(chaptersOf(it.id)) },
            )
            is ExportScope.Subject -> {
                val s = dao.subject(scope.id) ?: error("Subject not found")
                ExportManifest(EXPORT_FORMAT_VERSION, ExportKind.SUBJECT, listOf(s.ex(chaptersOf(s.id))))
            }
            is ExportScope.Chapter -> {
                val c = dao.chapter(scope.id) ?: error("Chapter not found")
                val s = dao.subject(c.subjectId) ?: error("Subject not found")
                ExportManifest(EXPORT_FORMAT_VERSION, ExportKind.CHAPTER, listOf(s.ex(chaptersOf(s.id, c.id))))
            }
        }
    }

    suspend fun suggestedName(scope: ExportScope, today: LocalDate = LocalDate.now()): String = when (scope) {
        ExportScope.All -> "Indexed-backup-$today.zip"
        is ExportScope.Subject -> safeFileName(dao.subject(scope.id)?.name ?: "Subject") + ".zip"
        is ExportScope.Chapter -> safeFileName(dao.chapter(scope.id)?.name ?: "Chapter") + ".zip"
    }
}

/** Lets the JSON writer flush without closing the zip stream underneath. */
private class NonClosing(out: OutputStream) : FilterOutputStream(out) {
    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
    override fun close() = flush()
}

private val unsafeChars = Regex("[^\\p{L}\\p{N} _-]")

fun safeFileName(name: String): String = unsafeChars.replace(name, "_").trim().ifEmpty { "Indexed" }.take(80)
