package com.navpatr.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.core.model.Draft
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRules
import com.navpatr.core.model.PatrRules
import com.navpatr.core.model.TextRules

@OptIn(ExperimentalMaterial3Api::class)
@Composable
@Suppress("LongMethod") // One form, read top to bottom.
fun ComposeSheet(
    kinds: List<DropKind>,
    /** Whether posts go to other phones. */
    shared: Boolean,
    onDismiss: () -> Unit,
    onPost: (Draft) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(DropKind.Chat) }
    var first by rememberSaveable { mutableStateOf("") }
    var second by rememberSaveable { mutableStateOf("") }
    var spots by rememberSaveable { mutableIntStateOf(DropRules.DEFAULT_SPOTS) }
    val draft = Draft(text, kind, if (kind == DropKind.Poll) listOf(first, second) else emptyList(), spots)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.compose_title), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEach { item ->
                    FilterChip(selected = kind == item, onClick = { kind = item }, label = { Text(item.label()) })
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = DropRules.limitText(it, DropRules.maxTextBytes(kind)) },
                placeholder = { Text(stringResource(R.string.compose_hint)) },
                supportingText = {
                    Text(
                        stringResource(
                            R.string.compose_bytes,
                            text.encodeToByteArray().size,
                            DropRules.maxTextBytes(kind),
                        ),
                    )
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            if (kind == DropKind.Poll) {
                Text(stringResource(R.string.poll_non_binding), style = MaterialTheme.typography.labelMedium)
                Choice(1, first) { first = it }
                Choice(2, second) { second = it }
            }
            if (kind == DropKind.Plan) Spots(spots) { spots = it }
            Text(
                stringResource(if (shared) R.string.compose_note_shared else R.string.compose_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { onPost(draft) },
                enabled = draft.isComplete,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.compose_send)) }
        }
    }
}

@Composable
private fun Choice(
    number: Int,
    value: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(TextRules.limitLine(it, DropRules.MAX_OPTION, DropRules.MAX_OPTION_BYTES)) },
        label = { Text(stringResource(R.string.compose_option, number)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Spots(
    spots: Int,
    onChange: (Int) -> Unit,
) {
    val fewer = stringResource(R.string.compose_fewer)
    val more = stringResource(R.string.compose_more)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.compose_spots, spots), modifier = Modifier.weight(1f))
        OutlinedButton(
            onClick = { onChange(spots - 1) },
            enabled = spots > DropRules.MIN_SPOTS,
            modifier = Modifier.semantics { contentDescription = fewer },
        ) { Text("−") }
        OutlinedButton(
            onClick = { onChange(spots + 1) },
            enabled = spots < DropRules.MAX_SPOTS,
            modifier = Modifier.semantics { contentDescription = more },
        ) { Text("+") }
    }
}

@Composable
fun NewPatrDialog(
    onDismiss: () -> Unit,
    onStart: (String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.patr_new_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.patr_new_body))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = TextRules.limitLine(it, PatrRules.MAX_TITLE, PatrRules.MAX_TITLE_BYTES) },
                    placeholder = { Text(stringResource(R.string.patr_name_hint)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onStart(title) }, enabled = title.isNotBlank()) {
                Text(stringResource(R.string.patr_start))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
