package com.navpatr.app.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.navpatr.app.Environment
import com.navpatr.app.MainViewModel
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.model.Patr

@Composable
fun PeopleScreen(
    environment: Environment,
    onSos: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.tab_people), onSos)
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text(
                    stringResource(
                        if (environment.contacts.isEmpty()) R.string.people_empty else R.string.people_note,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            items(environment.contacts, key = { it.name }) { contact ->
                ListItem(
                    headlineContent = { Text(contact.name, style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text(contact.note) },
                    leadingContent = { LifeRingAvatar(contact.name) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
fun MeScreen(
    state: UiState,
    environment: Environment,
    viewModel: MainViewModel,
    onSos: () -> Unit,
    onOpenPatr: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.tab_me), onSos)
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(
                    Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LifeRingAvatar(environment.userName, size = 72.dp)
                    Text(
                        environment.userName ?: stringResource(R.string.me_no_account),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            environment.moderation?.let { item { SafetySection(it) } }
            // Where posts travel, every phone goes by its tag and there is no name to switch on.
            if (environment.userName != null && environment.nearby == null) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.me_post_named)) },
                        supportingContent = { Text(stringResource(R.string.me_post_named_hint)) },
                        trailingContent = { Switch(checked = state.postNamed, onCheckedChange = null) },
                        modifier =
                        Modifier.toggleable(
                            value = state.postNamed,
                            role = Role.Switch,
                            onValueChange = viewModel::setPostNamed,
                        ),
                    )
                }
            }
            item { PosterWall(state.wall, onOpenPatr) }
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.me_your_drops),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                if (state.myDrops.isEmpty()) {
                    Text(
                        stringResource(R.string.me_no_drops),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
            items(state.myDrops, key = { it.id }) { drop ->
                DropRow(drop, state.nowMs, viewModel)
            }
        }
    }
}

/** What I have made with others. It stands where a follower count would be. */
@Composable
private fun PosterWall(
    posters: List<Patr>,
    onOpen: (String) -> Unit,
) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.me_wall), style = MaterialTheme.typography.titleMedium)
        if (posters.isEmpty()) {
            Text(stringResource(R.string.me_wall_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        posters.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { patr ->
                    Column(Modifier.weight(1f).clickable(role = Role.Button) { onOpen(patr.id) }) {
                        PosterBoard(patr, Modifier.fillMaxWidth())
                        Text(patr.title, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Honest placeholder: SOS is never shown as working before the mesh exists. */
@Composable
fun SosDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sos_title)) },
        text = { Text(stringResource(R.string.sos_body)) },
        confirmButton = {
            Button(
                onClick = {
                    // Opens the dialler only. The person decides whether to call.
                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:112".toUri())) }
                    onDismiss()
                },
            ) { Text(stringResource(R.string.sos_dial)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
