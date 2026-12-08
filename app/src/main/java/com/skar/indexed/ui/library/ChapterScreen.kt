package com.skar.indexed.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skar.indexed.data.CardSummary
import com.skar.indexed.data.ChapterTarget
import com.skar.indexed.testmode.TestSetupSheet
import com.skar.indexed.transfer.ExportScope
import com.skar.indexed.transfer.rememberTransfer
import com.skar.indexed.ui.common.ChooseChapterDialog
import com.skar.indexed.ui.common.ConfirmDialog
import com.skar.indexed.ui.common.NameDialog
import com.skar.indexed.ui.common.ReorderableList
import com.skar.indexed.ui.common.cardsLabel
import com.skar.indexed.ui.common.container
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChapterScreen(
    chapterId: Long,
    back: () -> Unit,
    openCard: (Long) -> Unit,
    startTest: (chapterIds: List<Long>, onlyStillLearning: Boolean, shuffle: Boolean) -> Unit,
) {
    val c = container()
    val vm: ChapterViewModel = viewModel(key = "chapter-$chapterId") { ChapterViewModel(c.repository, chapterId) }
    val chapter by vm.chapter.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val subjectColor by remember(chapter?.subjectId) {
        chapter?.subjectId?.let { c.repository.subject(it) } ?: kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val shuffle by c.settings.testShuffle.collectAsState(initial = true)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val transfer = rememberTransfer(snackbar)

    var menu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var cardMenu by remember { mutableStateOf<CardSummary?>(null) }
    var cardDialog by remember { mutableStateOf<Pair<String, CardSummary>?>(null) }
    var targets by remember { mutableStateOf<List<ChapterTarget>>(emptyList()) }
    var testSheet by remember { mutableStateOf(false) }

    var seen by remember { mutableStateOf(false) }
    LaunchedEffect(chapter) { if (chapter != null) seen = true else if (seen) back() }

    val list = cards.orEmpty()
    val learning = list.count { it.stillLearning }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(chapter?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { vm.addCard(openCard) }) { Icon(Icons.Default.Add, "Add card") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; dialog = "rename" })
                            DropdownMenuItem(text = { Text("Clear all marks") }, onClick = { menu = false; dialog = "clear" })
                            DropdownMenuItem(text = { Text("Share") }, onClick = { menu = false; transfer.share(ExportScope.Chapter(chapterId)) })
                            DropdownMenuItem(text = { Text("Save to file") }, onClick = { menu = false; transfer.saveToFile(ExportScope.Chapter(chapterId)) })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; dialog = "delete" })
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
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(48.dp),
                    ) { Text("Test") }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        when {
            cards == null -> Unit
            list.isEmpty() -> EmptyHint("No cards yet.\nTap + to write your first card.", Modifier.padding(padding))
            else -> ReorderableList(
                items = list,
                key = { it.id },
                onReorder = vm::reorder,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) { card, handle, dragging ->
                Surface(tonalElevation = if (dragging) 6.dp else 0.dp) {
                    Column {
                        Box {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .combinedClickable(onClick = { openCard(card.id) }, onLongClick = { cardMenu = card }),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.width(6.dp).fillMaxHeight().background(subjectColor?.color?.let { Color(it) } ?: Color.Transparent))
                                if (card.title.isBlank()) {
                                    Text("Untitled", fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
                                } else {
                                    Text(card.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
                                }
                                if (card.stillLearning) {
                                    Icon(Icons.Default.Flag, "Still learning", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.tertiary)
                                }
                                Icon(Icons.Default.DragHandle, "Drag to reorder", handle.padding(16.dp), tint = MaterialTheme.colorScheme.outline)
                            }
                            DropdownMenu(expanded = cardMenu?.id == card.id, onDismissRequest = { cardMenu = null }) {
                                if (card.stillLearning) {
                                    DropdownMenuItem(text = { Text("Clear mark") }, onClick = { cardMenu = null; vm.setMark(card.id, false) })
                                } else {
                                    DropdownMenuItem(text = { Text("Mark as still learning") }, onClick = { cardMenu = null; vm.setMark(card.id, true) })
                                }
                                DropdownMenuItem(text = { Text("Move to chapter") }, onClick = {
                                    cardMenu = null
                                    scope.launch { targets = vm.targets(); cardDialog = "move" to card }
                                })
                                DropdownMenuItem(text = { Text("Duplicate") }, onClick = { cardMenu = null; vm.duplicate(card.id) })
                                DropdownMenuItem(text = { Text("Delete") }, onClick = { cardMenu = null; cardDialog = "delete" to card })
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    val ch = chapter
    when (dialog) {
        "rename" -> NameDialog("Rename chapter", ch?.name.orEmpty(), "Rename", { vm.rename(it); dialog = null }, { dialog = null })
        "clear" -> ConfirmDialog(
            "Clear all marks?",
            "Every card in ${ch?.name.orEmpty()} will no longer be marked as still learning.",
            "Clear",
            { vm.clearMarks(); dialog = null },
            { dialog = null },
        )
        "delete" -> ConfirmDialog(
            "Delete ${ch?.name.orEmpty()}?",
            "${cardsLabel(list.size)} will be deleted.",
            "Delete",
            { dialog = null; vm.delete(back) },
            { dialog = null },
        )
    }
    cardDialog?.let { (kind, card) ->
        when (kind) {
            "move" -> ChooseChapterDialog(
                targets = targets,
                currentChapterId = chapterId,
                onPick = { vm.move(card.id, it); cardDialog = null },
                onDismiss = { cardDialog = null },
            )
            "delete" -> ConfirmDialog(
                "Delete card?",
                "\"${card.title.ifBlank { "Untitled" }}\" will be deleted.",
                "Delete",
                { vm.deleteCard(card.id); cardDialog = null },
                { cardDialog = null },
            )
        }
    }
    if (testSheet) {
        TestSetupSheet(
            title = "Test ${ch?.name.orEmpty()}",
            cardCount = list.size,
            learningCount = learning,
            shuffle = shuffle,
            onStart = { only, sh ->
                testSheet = false
                scope.launch { c.settings.setTestShuffle(sh) }
                startTest(listOf(chapterId), only, sh)
            },
            onDismiss = { testSheet = false },
        )
    }
}
