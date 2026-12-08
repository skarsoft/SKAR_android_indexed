package com.skar.indexed.transfer

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.skar.indexed.AppContainer
import com.skar.indexed.data.SubjectEntity
import com.skar.indexed.ui.common.BusyDialog
import com.skar.indexed.ui.common.ChooseDialog
import com.skar.indexed.ui.common.container
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Backup, share, save and import actions for one screen, with their dialogs and messages. */
class TransferController internal constructor(
    private val context: Context,
    private val c: AppContainer,
    private val scope: CoroutineScope,
    private val snackbar: SnackbarHostState,
    /** What the open "create document" picker is for; saveable, so it survives activity recreation. */
    private val pendingSaveState: androidx.compose.runtime.MutableState<String?>,
) {
    internal var busy by mutableStateOf<String?>(null)
    private var pendingSave: ExportScope?
        get() = when (val v = pendingSaveState.value) {
            null -> null
            "all" -> ExportScope.All
            else -> v.substring(2).toLongOrNull()?.let { if (v.startsWith("s:")) ExportScope.Subject(it) else ExportScope.Chapter(it) }
        }
        set(value) {
            pendingSaveState.value = when (value) {
                null -> null
                ExportScope.All -> "all"
                is ExportScope.Subject -> "s:${value.id}"
                is ExportScope.Chapter -> "c:${value.id}"
            }
        }
    internal var chapterImport by mutableStateOf<Pair<ParsedImport, List<SubjectEntity>>?>(null)
    internal lateinit var launchCreate: (String) -> Unit
    internal lateinit var launchOpen: () -> Unit

    /** Save a file through the system file picker. */
    fun saveToFile(exportScope: ExportScope) {
        scope.launch {
            pendingSave = exportScope
            launchCreate(c.exporter.suggestedName(exportScope))
        }
    }

    fun backupAll() = saveToFile(ExportScope.All)

    /** Send a subject or chapter to another app. */
    fun share(exportScope: ExportScope) {
        scope.launch {
            busy = context.getString(R.string.preparing)
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val f = File(dir, c.exporter.suggestedName(exportScope))
                    f.outputStream().use { c.exporter.export(exportScope, it) }
                    f
                }
                val uri = FileProvider.getUriForFile(context, "com.skar.indexed.files", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri(file.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(send, context.getString(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e: Exception) {
                snackbar.showSnackbar(context.getString(R.string.prepare_failed))
            } catch (e: OutOfMemoryError) {
                snackbar.showSnackbar(context.getString(R.string.prepare_no_memory))
            } finally {
                busy = null
            }
        }
    }

    fun import() = launchOpen()

    internal fun onCreated(uri: Uri?) {
        val target = pendingSave
        pendingSave = null
        if (uri == null) return
        if (target == null) {
            // Should not happen; never leave an empty file looking like a backup.
            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
            scope.launch { snackbar.showSnackbar(context.getString(R.string.save_try_again)) }
            return
        }
        scope.launch {
            busy = context.getString(R.string.saving)
            val ok = try {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { c.exporter.export(target, it) }
                        ?: throw IOException("Can't open")
                }
                true
            } catch (e: Exception) {
                false
            } catch (e: OutOfMemoryError) {
                false
            }
            if (!ok) runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
            busy = null
            snackbar.showSnackbar(context.getString(if (ok) R.string.saved else R.string.save_failed))
        }
    }

    internal fun onOpened(uri: Uri?) {
        if (uri == null) return
        scope.launch {
            busy = context.getString(R.string.reading)
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val input = try {
                        context.contentResolver.openInputStream(uri)
                    } catch (e: Exception) {
                        null
                    } ?: throw ImportException(R.string.import_unreadable)
                    input.use { c.importer.read(it) }
                }
                if (parsed.manifest.kind == ExportKind.CHAPTER) {
                    busy = null
                    chapterImport = parsed to c.repository.allSubjects()
                } else {
                    commit(parsed, ImportTarget.AsNewSubjects)
                }
            } catch (e: ImportException) {
                busy = null
                snackbar.showSnackbar(context.getString(e.messageRes))
            }
        }
    }

    internal fun commit(parsed: ParsedImport, target: ImportTarget) {
        scope.launch {
            busy = context.getString(R.string.importing)
            try {
                val r = c.importer.commit(parsed, target)
                busy = null
                val parts = buildList {
                    val res = context.resources
                    if (r.subjects > 0) add(res.getQuantityString(R.plurals.subjects, r.subjects, r.subjects))
                    add(res.getQuantityString(R.plurals.chapters, r.chapters, r.chapters))
                    add(res.getQuantityString(R.plurals.cards, r.cards, r.cards))
                }
                snackbar.showSnackbar(context.getString(R.string.imported, parts.joinToString(", ")))
            } catch (e: ImportException) {
                busy = null
                snackbar.showSnackbar(context.getString(e.messageRes))
            }
        }
    }

    internal fun cancelChapterImport() {
        chapterImport?.let { c.importer.discard(it.first) }
        chapterImport = null
    }
}

@Composable
fun rememberTransfer(snackbar: SnackbarHostState): TransferController {
    val context = LocalContext.current
    val c = container()
    val scope = rememberCoroutineScope()
    val pendingSave = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val controller = remember { TransferController(context, c, scope, snackbar, pendingSave) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        controller.onCreated(it)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        controller.onOpened(it)
    }
    controller.launchCreate = { name -> create.launch(name) }
    controller.launchOpen = { open.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) }

    controller.busy?.let { BusyDialog(it) }
    controller.chapterImport?.let { (parsed, subjects) ->
        val subjectName = parsed.manifest.subjects.firstOrNull()?.name ?: stringResource(R.string.imported_subject_name)
        val options: List<Pair<ImportTarget, String>> =
            listOf<Pair<ImportTarget, String>>(ImportTarget.IntoNewSubject(subjectName) to stringResource(R.string.new_subject_named, subjectName)) +
                subjects.map { ImportTarget.IntoSubject(it.id) to it.name }
        ChooseDialog(
            title = stringResource(R.string.add_chapter_to),
            options = options,
            onPick = { target ->
                controller.chapterImport = null
                controller.commit(parsed, target)
            },
            onDismiss = { controller.cancelChapterImport() },
        )
    }
    return controller
}
