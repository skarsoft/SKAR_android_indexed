package com.skar.indexed.testmode

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skar.indexed.ui.cardview.ReadOnlyCard
import com.skar.indexed.ui.common.ConfirmDialog
import com.skar.indexed.ui.common.cardsLabel
import com.skar.indexed.ui.common.indexedApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestScreen(
    chapterIds: List<Long>,
    onlyStillLearning: Boolean,
    shuffle: Boolean,
    back: () -> Unit,
    retestStillLearning: () -> Unit,
) {
    val app = indexedApp()
    val vm: TestViewModel = viewModel {
        TestViewModel(app.container.repository, app.appScope, chapterIds, onlyStillLearning, shuffle)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val shown by vm.shown.collectAsStateWithLifecycle()
    val title by vm.title.collectAsStateWithLifecycle()
    val anyMarked by vm.anyMarked.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }

    val s = state
    val inProgress = s != null && !s.finished && s.index > 0
    BackHandler(enabled = inProgress) { confirmLeave = true }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { if (inProgress) confirmLeave = true else back() }) { Icon(Icons.Default.Close, "End test") }
                },
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                actions = {
                    if (s != null && !s.finished) {
                        Text(s.counterText, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 16.dp))
                    }
                },
            )
        },
        bottomBar = {
            if (s != null && !s.finished) {
                Surface(tonalElevation = 3.dp) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(onClick = vm::markStillLearning, modifier = Modifier.weight(1.3f).height(56.dp)) {
                            Icon(Icons.Default.Flag, null, Modifier.padding(end = 4.dp))
                            Text("Still learning", maxLines = 1)
                        }
                        FilledTonalButton(onClick = vm::toggleReveal, modifier = Modifier.weight(1f).height(56.dp)) {
                            Text(if (s.revealed) "Hide" else "Show")
                        }
                        Button(onClick = vm::next, modifier = Modifier.weight(1f).height(56.dp)) { Text("Next") }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                s == null -> Unit
                s.total == 0 -> EndView(
                    text = "There are no cards to test.",
                    canRetest = false,
                    retest = retestStillLearning,
                    done = back,
                )
                s.finished -> EndView(
                    text = "${cardsLabel(s.total)} · ${s.markedIds.size} marked still learning",
                    canRetest = anyMarked,
                    retest = retestStillLearning,
                    done = back,
                )
                s.revealed && shown != null -> {
                    val card = shown!!
                    ReadOnlyCard(card.content, card.backgroundColor, app.container.imageStore::file)
                }
                else -> {
                    val t = s.current?.title.orEmpty()
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        if (t.isBlank()) {
                            Text("Untitled", style = MaterialTheme.typography.headlineMedium, fontStyle = FontStyle.Italic,
                                color = MaterialTheme.colorScheme.outline)
                        } else {
                            Text(t, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }

    if (confirmLeave) {
        ConfirmDialog(
            title = "End test?",
            text = "Cards you marked as still learning stay marked.",
            confirmLabel = "End test",
            onConfirm = { confirmLeave = false; back() },
            onDismiss = { confirmLeave = false },
        )
    }
}

@Composable
private fun EndView(text: String, canRetest: Boolean, retest: () -> Unit, done: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        if (canRetest) {
            Button(onClick = retest, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Test still-learning cards now") }
            Spacer(Modifier.height(12.dp))
        }
        OutlinedButton(onClick = done, modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.outlinedButtonColors()) {
            Text("Done")
        }
    }
}
