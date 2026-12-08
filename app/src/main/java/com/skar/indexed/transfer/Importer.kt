@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.skar.indexed.transfer

import androidx.room.withTransaction
import com.skar.indexed.card.CardContent
import com.skar.indexed.card.CardJson
import com.skar.indexed.card.ImageItem
import com.skar.indexed.card.imageFiles
import com.skar.indexed.card.searchTextOf
import com.skar.indexed.data.CardEntity
import com.skar.indexed.data.ChapterEntity
import com.skar.indexed.data.ImageStore
import com.skar.indexed.data.IndexedDatabase
import com.skar.indexed.data.SubjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.decodeFromStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

class ImportException(val userMessage: String) : Exception(userMessage)

data class ParsedImport(val manifest: ExportManifest, internal val extractedDir: File)

sealed interface ImportTarget {
    /** Every subject in the file becomes a new subject. */
    data object AsNewSubjects : ImportTarget
    /** A chapter file goes into an existing subject. */
    data class IntoSubject(val id: Long) : ImportTarget
    /** A chapter file goes into a new subject with this name. */
    data class IntoNewSubject(val name: String) : ImportTarget
}

data class ImportResult(val subjects: Int, val chapters: Int, val cards: Int)

private val imageName = Regex("^[A-Za-z0-9._-]{1,100}$")
private const val MAX_MANIFEST_BYTES = 512L * 1024 * 1024
/** Where the manifest is unpacked; not a valid picture name ("+" is not allowed), so no clash. */
private const val MANIFEST_FILE = "+manifest.json"
private const val MAX_IMAGE_BYTES = 64L * 1024 * 1024

/** Reads Indexed zip files. Always adds to the library; never changes or replaces what is there. */
class Importer(private val db: IndexedDatabase, private val images: ImageStore, private val workDir: File) {
    private val dao = db.dao()

    /** Unpacks and checks a file. Nothing is added to the library yet. */
    suspend fun read(input: InputStream): ParsedImport = withContext(Dispatchers.IO) {
        val dir = File(workDir, UUID.randomUUID().toString())
        dir.mkdirs()
        try {
            var manifestFound = false
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val name = entry.name
                    when {
                        entry.isDirectory && (name == "images/" || name == "images") -> Unit
                        name == MANIFEST_NAME -> {
                            File(dir, MANIFEST_FILE).outputStream().use { out -> copyLimited(zip, out, MAX_MANIFEST_BYTES) }
                            manifestFound = true
                        }
                        name.startsWith(IMAGES_PREFIX) -> {
                            val file = name.removePrefix(IMAGES_PREFIX)
                            if (!imageName.matches(file) || file == "." || file == ".." || file == MANIFEST_FILE) throw notIndexed()
                            File(dir, file).outputStream().use { out -> copyLimited(zip, out, MAX_IMAGE_BYTES) }
                        }
                        else -> throw notIndexed()
                    }
                }
            }
            if (!manifestFound) throw notIndexed()
            val manifestFile = File(dir, MANIFEST_FILE)
            val manifest = try {
                manifestFile.inputStream().buffered().use {
                    CardJson.json.decodeFromStream(ExportManifest.serializer(), it)
                }
            } catch (e: SerializationException) {
                throw notIndexed()
            } catch (e: IllegalArgumentException) {
                throw notIndexed()
            }
            manifestFile.delete()
            if (manifest.formatVersion > EXPORT_FORMAT_VERSION ||
                manifest.subjects.any { s -> s.chapters.any { c -> c.cards.any { it.content.version > com.skar.indexed.card.CARD_FORMAT_VERSION } } }
            ) {
                throw ImportException("This file was made by a newer version of Indexed")
            }
            if (manifest.kind == ExportKind.CHAPTER && (manifest.subjects.size != 1 || manifest.subjects[0].chapters.size != 1)) {
                throw notIndexed()
            }
            val needed = manifest.subjects.flatMap { s -> s.chapters.flatMap { c -> c.cards.flatMap { it.content.imageFiles() } } }
            if (needed.any { !imageName.matches(it) || !File(dir, it).isFile }) {
                throw ImportException("The file is incomplete")
            }
            ParsedImport(manifest, dir)
        } catch (e: ImportException) {
            dir.deleteRecursively()
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            dir.deleteRecursively()
            throw e
        } catch (e: IOException) {
            dir.deleteRecursively()
            throw ImportException(if (e is ZipException) "This file is damaged or isn't an Indexed file" else "Couldn't read the file")
        } catch (e: Exception) {
            // e.g. IllegalArgumentException("MALFORMED") for entry names that aren't UTF-8.
            dir.deleteRecursively()
            throw ImportException("This file is damaged or isn't an Indexed file")
        }
    }

    fun discard(parsed: ParsedImport) {
        parsed.extractedDir.deleteRecursively()
    }

    /** Adds the parsed file to the library in one transaction. On failure nothing is left behind. */
    suspend fun commit(parsed: ParsedImport, target: ImportTarget): ImportResult = withContext(Dispatchers.IO) {
        val copied = mutableListOf<File>()
        try {
            val m = parsed.manifest
            // Copy pictures under fresh names, so they never clash with existing ones.
            val renamed = mutableMapOf<String, String>()
            images.dir.mkdirs()
            for (old in m.subjects.flatMap { s -> s.chapters.flatMap { c -> c.cards.flatMap { it.content.imageFiles() } } }.toSet()) {
                val new = images.newName()
                val dest = images.file(new)
                File(parsed.extractedDir, old).copyTo(dest)
                copied += dest
                renamed[old] = new
            }
            fun CardContent.remapped() = copy(objects = objects.map { o ->
                if (o is ImageItem) o.copy(file = renamed.getValue(o.file)) else o
            })

            var subjects = 0
            var chapters = 0
            var cards = 0
            db.withTransaction {
                suspend fun insertChapter(subjectId: Long, ch: ExChapter) {
                    val chapterId = dao.insertChapter(
                        ChapterEntity(subjectId = subjectId, name = ch.name, position = dao.nextChapterPosition(subjectId))
                    )
                    chapters++
                    ch.cards.forEachIndexed { i, k ->
                        val content = k.content.remapped()
                        dao.insertCard(
                            CardEntity(
                                chapterId = chapterId,
                                title = k.title,
                                position = i,
                                stillLearning = k.stillLearning,
                                backgroundColor = k.backgroundColor,
                                contentJson = CardJson.encode(content),
                                searchText = searchTextOf(k.title, content),
                                createdAt = k.createdAt,
                                updatedAt = k.updatedAt,
                            )
                        )
                        cards++
                    }
                }

                suspend fun newSubject(name: String, color: Int): Long {
                    subjects++
                    return dao.insertSubject(SubjectEntity(name = name, color = color, position = dao.nextSubjectPosition()))
                }

                when (target) {
                    ImportTarget.AsNewSubjects -> for (s in m.subjects) {
                        val id = newSubject(s.name, s.color)
                        s.chapters.forEach { insertChapter(id, it) }
                    }
                    is ImportTarget.IntoSubject -> {
                        if (dao.subject(target.id) == null) throw ImportException("That subject no longer exists")
                        m.subjects.forEach { s -> s.chapters.forEach { insertChapter(target.id, it) } }
                    }
                    is ImportTarget.IntoNewSubject -> {
                        val color = m.subjects.firstOrNull()?.color ?: 0xFF3F51B5.toInt()
                        val id = newSubject(target.name.ifBlank { m.subjects.firstOrNull()?.name ?: "Imported" }, color)
                        m.subjects.forEach { s -> s.chapters.forEach { insertChapter(id, it) } }
                    }
                }
            }
            ImportResult(subjects, chapters, cards)
        } catch (e: Exception) {
            copied.forEach { it.delete() }
            if (e is ImportException) throw e
            throw ImportException("Import failed, nothing was changed")
        } finally {
            parsed.extractedDir.deleteRecursively()
        }
    }

    private fun notIndexed() = ImportException("This isn't an Indexed file")

    private fun copyLimited(input: InputStream, out: java.io.OutputStream, limit: Long) {
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw ImportException("This file is too large")
            out.write(buf, 0, n)
        }
    }
}
