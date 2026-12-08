package com.skar.indexed.ui.library

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import com.skar.indexed.ui.icons.DragHandle
import com.skar.indexed.ui.icons.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skar.indexed.data.SubjectSummary
import com.skar.indexed.transfer.rememberTransfer
import com.skar.indexed.ui.common.NameDialog
import com.skar.indexed.ui.common.ReorderableList
import com.skar.indexed.ui.common.cardsLabel
import com.skar.indexed.ui.common.container

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    openSubject: (Long) -> Unit,
    openSearch: () -> Unit,
    openSettings: () -> Unit,
) {
    val c = container()
    val vm: HomeViewModel = viewModel { HomeViewModel(c.repository) }
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val transfer = rememberTransfer(snackbar)
    var adding by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Indexed") },
                actions = {
                    IconButton(onClick = openSearch) { Icon(Icons.Default.Search, stringResource(R.string.search)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.back_up_everything)) }, onClick = { menu = false; transfer.backupAll() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.import_file)) }, onClick = { menu = false; transfer.import() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.settings)) }, onClick = { menu = false; openSettings() })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Default.Add, stringResource(R.string.add_subject)) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = subjects
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyHint(
                stringResource(R.string.home_empty),
                Modifier.padding(padding),
            )
            else -> ReorderableList(
                items = list,
                key = { it.id },
                onReorder = vm::reorder,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 88.dp),
            ) { s, handle, dragging ->
                SubjectRow(s, handle, dragging) { openSubject(s.id) }
            }
        }
    }

    if (adding) {
        NameDialog(stringResource(R.string.new_subject), "", stringResource(R.string.add), onConfirm = { vm.addSubject(it); adding = false }, onDismiss = { adding = false })
    }
}

@Composable
private fun SubjectRow(s: SubjectSummary, handle: Modifier, dragging: Boolean, onClick: () -> Unit) {
    Surface(tonalElevation = if (dragging) 6.dp else 0.dp) {
        Column {
            Row(
                Modifier.fillMaxWidth().height(72.dp).clickable(onClick = onClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(8.dp).fillMaxHeight().background(Color(s.color)))
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    CountLine(s.cardCount, s.learningCount)
                }
                Icon(Icons.Default.DragHandle, stringResource(R.string.drag_to_reorder), handle.padding(16.dp), tint = MaterialTheme.colorScheme.outline)
            }
            HorizontalDivider()
        }
    }
}

/** "12 cards · 3 ⚑" */
@Composable
fun CountLine(cards: Int, learning: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(cardsLabel(cards), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (learning > 0) {
            Text("  ·  $learning ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.Default.Flag, stringResource(R.string.still_learning), Modifier.padding(top = 1.dp).width(16.dp), tint = MaterialTheme.colorScheme.tertiary)
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
