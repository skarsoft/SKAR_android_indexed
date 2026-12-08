package com.skar.indexed.testmode

import androidx.compose.ui.res.stringResource
import com.skar.indexed.R
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.skar.indexed.ui.common.cardsLabel

/** Options before a test: all cards or only "still learning" ones, and shuffle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestSetupSheet(
    title: String,
    cardCount: Int,
    learningCount: Int,
    shuffle: Boolean,
    onStart: (onlyStillLearning: Boolean, shuffle: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var onlyLearning by remember { mutableStateOf(false) }
    var shuffleOn by remember { mutableStateOf(shuffle) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OptionRow(selected = !onlyLearning, enabled = true, text = stringResource(R.string.all_cards, cardsLabel(cardCount))) {
                onlyLearning = false
            }
            OptionRow(
                selected = onlyLearning,
                enabled = learningCount > 0,
                text = stringResource(R.string.only_still_learning, cardsLabel(learningCount)),
                hint = if (learningCount == 0) stringResource(R.string.no_cards_marked) else null,
            ) { onlyLearning = true }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.shuffle), Modifier.weight(1f))
                Switch(checked = shuffleOn, onCheckedChange = { shuffleOn = it })
            }
            Button(
                onClick = { onStart(onlyLearning, shuffleOn) },
                enabled = cardCount > 0,
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            ) { Text(stringResource(R.string.start)) }
        }
    }
}

@Composable
private fun OptionRow(selected: Boolean, enabled: Boolean, text: String, hint: String? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 12.dp)) {
            Text(text, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
    }
}
