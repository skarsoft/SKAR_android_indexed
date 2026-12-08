package com.skar.indexed.ui.library

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.skar.indexed.R
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import com.skar.indexed.ui.icons.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skar.indexed.data.ChapterSummary
import com.skar.indexed.testmode.TestSetupSheet
import com.skar.indexed.transfer.ExportScope
import com.skar.indexed.transfer.rememberTransfer
import com.skar.indexed.ui.common.ColorPickerDialog
import com.skar.indexed.ui.common.ConfirmDialog
import com.skar.indexed.ui.common.NameDialog
import com.skar.indexed.ui.common.ReorderableList
import com.skar.indexed.ui.common.cardsLabel
import com.skar.indexed.ui.common.chaptersLabel
import com.skar.indexed.ui.common.container
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SubjectScreen(
    subjectId: Long,
    back: () -> Unit,
    openChapter: (Long) -> Unit,
    startTest: (chapterIds: List<Long>, onlyStillLearning: Boolean, shuffle: Boolean) -> Unit,
) {
    val c = container()
    val vm: SubjectViewModel = viewModel(key = "subject-$subjectId") { SubjectViewModel(c.repository, subjectId) }
    val subject by vm.subject.collectAsStateWithLifecycle()
    val chapters by vm.chapters.collectAsStateWithLifecycle()
    val shuffle by c.settings.testShuffle.collectAsState(initial = true)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val transfer = rememberTransfer(snackbar)

    var ticked by rememberSaveable { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var chapterMenu by remember { mutableStateOf<ChapterSummary?>(null) }
    var chapterDialog by remember { mutableStateOf<Pair<String, ChapterSummary>?>(null) }
    var testSheet by remember { mutableStateOf(false) }

    // Leave when the subject is deleted.
    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(subject) { if (subject != null) seen = true else if (seen) back() }

    val list = chapters.orEmpty()
    val liveTicked = ticked.filterTo(mutableSetOf()) { id -> list.any { it.id == id } }
    if (liveTicked.size != ticked.size) SideEffect { ticked = liveTicked }
    val scopeChapters = if (ticked.isEmpty()) list else list.filter { it.id in ticked }
    val scopeCards = scopeChapters.sumOf { it.cardCount }
    val scopeLearning = scopeChapters.sumOf { it.learningCount }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(subject?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Default.ArrowBack, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(),
                actions = {
                    IconButton(onClick = { dialog = "add" }) { Icon(Icons.Default.Add, stringResource(R.string.add_chapter)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { menu = false; dialog = "rename" })
                            DropdownMenuItem(text = { Text(stringResource(R.string.color)) }, onClick = { menu = false; dialog = "color" })
                            DropdownMenuItem(text = { Text(stringResource(R.string.clear_all_marks)) }, onClick = { menu = false; dialog = "clear" })
                            DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menu = false; transfer.share(ExportScope.Subject(subjectId)) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.save_to_file)) }, onClick = { menu = false; transfer.saveToFile(ExportScope.Subject(subjectId)) })
                            DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { menu = false; dialog = "delete" })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (list.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = { testSheet = true },
                        enabled = scopeCards > 0,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(48.dp),
                    ) {
                        Text(if (ticked.isEmpty()) stringResource(R.string.test_subject) else pluralStringResource(R.plurals.test_chapters, ticked.size, ticked.size))
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            chapters == null -> Unit
            list.isEmpty() -> EmptyHint(stringResource(R.string.subject_empty), Modifier.padding(padding))
            else -> ReorderableList(
                items = list,
                key = { it.id },
                onReorder = vm::reorder,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) { ch, handle, dragging ->
                Surface(tonalElevation = if (dragging) 6.dp else 0.dp) {
                    Column {
                        Box {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                                    .combinedClickable(onClick = { openChapter(ch.id) }, onLongClick = { chapterMenu = ch }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = ch.id in ticked,
                                    onCheckedChange = { on -> ticked = if (on) ticked + ch.id else ticked - ch.id },
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(ch.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    CountLine(ch.cardCount, ch.learningCount)
                                }
                                Icon(Icons.Default.DragHandle, stringResource(R.string.drag_to_reorder), handle.padding(16.dp), tint = MaterialTheme.colorScheme.outline)
                            }
                            DropdownMenu(expanded = chapterMenu?.id == ch.id, onDismissRequest = { chapterMenu = null }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, onClick = { chapterMenu = null; chapterDialog = "rename" to ch })
                                DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, onClick = { chapterMenu = null; chapterDialog = "delete" to ch })
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    val s = subject
    when (dialog) {
        "add" -> NameDialog(stringResource(R.string.new_chapter), "", stringResource(R.string.add), { vm.addChapter(it); dialog = null }, { dialog = null })
        "rename" -> NameDialog(stringResource(R.string.rename_subject), s?.name.orEmpty(), stringResource(R.string.rename), { vm.rename(it); dialog = null }, { dialog = null })
        "color" -> ColorPickerDialog(
            title = stringResource(R.string.subject_color),
            initial = s?.color ?: SUBJECT_COLORS[0],
            withOpacity = false,
            onPick = { vm.setColor(it or 0xFF000000.toInt()); dialog = null },
            onDismiss = { dialog = null },
        )
        "clear" -> ConfirmDialog(
            stringResource(R.string.clear_all_marks_title),
            stringResource(R.string.clear_all_marks_text, s?.name.orEmpty()),
            stringResource(R.string.clear),
            { vm.clearMarks(); dialog = null },
            { dialog = null },
        )
        "delete" -> ConfirmDialog(
            stringResource(R.string.delete_named, s?.name.orEmpty()),
            stringResource(R.string.will_be_deleted_two, chaptersLabel(list.size), cardsLabel(list.sumOf { it.cardCount })),
            stringResource(R.string.delete),
            { dialog = null; vm.delete(back) },
            { dialog = null },
        )
    }
    chapterDialog?.let { (kind, ch) ->
        when (kind) {
            "rename" -> NameDialog(stringResource(R.string.rename_chapter), ch.name, stringResource(R.string.rename), { vm.renameChapter(ch.id, it); chapterDialog = null }, { chapterDialog = null })
            "delete" -> ConfirmDialog(
                stringResource(R.string.delete_named, ch.name),
                stringResource(R.string.will_be_deleted, cardsLabel(ch.cardCount)),
                stringResource(R.string.delete),
                { vm.deleteChapter(ch.id); chapterDialog = null },
                { chapterDialog = null },
            )
        }
    }
    if (testSheet) {
        TestSetupSheet(
            title = if (ticked.isEmpty()) stringResource(R.string.test_named, s?.name.orEmpty()) else pluralStringResource(R.plurals.test_some_chapters, list.size, ticked.size, list.size),
            cardCount = scopeCards,
            learningCount = scopeLearning,
            shuffle = shuffle,
            onStart = { only, sh ->
                testSheet = false
                scope.launch { c.settings.setTestShuffle(sh) }
                startTest(scopeChapters.map { it.id }, only, sh)
            },
            onDismiss = { testSheet = false },
        )
    }
}
