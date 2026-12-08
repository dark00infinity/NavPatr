@file:Suppress("TooManyFunctions")

package com.navpatr.app.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.navpatr.app.Contact
import com.navpatr.app.Environment
import com.navpatr.app.MainViewModel
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.designsystem.LocalBrutalColors
import com.navpatr.core.model.Patr

@Composable
fun PeopleScreen(
    environment: Environment,
    onSos: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.tab_people), onSos)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                BrutalTile(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowOffset = 2.dp,
                ) {
                    Text(
                        stringResource(
                            if (environment.contacts.isEmpty()) R.string.people_empty else R.string.people_note,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            items(environment.contacts, key = { it.name }) { contact ->
                ContactTile(contact)
            }
        }
    }
}

@Composable
private fun ContactTile(contact: Contact) {
    BrutalTile(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface,
        shadowOffset = 3.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LifeRingAvatar(contact.name, size = 46.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(contact.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    contact.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { ProfileBentoRow(environment.userName, state.wall.size, state.myDrops.size) }
            environment.moderation?.let { item { SafetySection(it) } }
            // Where posts travel, every phone goes by its tag and there is no name to switch on.
            if (environment.userName != null && environment.nearby == null) {
                item { PostNamedTile(state.postNamed, viewModel::setPostNamed) }
            }
            item { PosterWall(state.wall, onOpenPatr) }
            item { DropsSectionHeader(state.myDrops.isEmpty()) }
            items(state.myDrops, key = { it.id }) { drop ->
                DropRow(drop, state.nowMs, viewModel)
            }
        }
    }
}

private const val PROFILE_WEIGHT = 1.65f

@Composable
private fun ProfileBentoRow(
    userName: String?,
    posterCount: Int,
    dropCount: Int,
) {
    val brutal = LocalBrutalColors.current
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrutalTile(
            modifier = Modifier.weight(PROFILE_WEIGHT).fillMaxHeight(),
            containerColor = MaterialTheme.colorScheme.surface,
            shadowOffset = BrutalDimens.Shadow,
        ) {
            Row(
                Modifier.fillMaxSize().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LifeRingAvatar(userName, size = 60.dp)
                Text(
                    userName ?: stringResource(R.string.me_no_account),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        BrutalTile(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            containerColor = brutal.acid,
            shadowOffset = BrutalDimens.Shadow,
        ) {
            Column(
                Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                StatLine(posterCount, stringResource(R.string.me_stat_posters), brutal.acidInk)
                StatLine(dropCount, stringResource(R.string.me_stat_drops), brutal.acidInk)
            }
        }
    }
}

@Composable
private fun StatLine(
    count: Int,
    label: String,
    color: Color,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black,
            color = color,
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun PostNamedTile(
    postNamed: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        shadowOffset = 3.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = postNamed, role = Role.Switch, onValueChange = onToggle)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.me_post_named), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.me_post_named_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = postNamed, onCheckedChange = null)
        }
    }
}

@Composable
private fun DropsSectionHeader(empty: Boolean) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(R.string.me_your_drops).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
        )
        if (empty) {
            BrutalTile(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowOffset = 2.dp,
            ) {
                Text(
                    stringResource(R.string.me_no_drops),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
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
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.me_wall).uppercase(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Black,
        )
        if (posters.isEmpty()) {
            BrutalTile(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowOffset = 2.dp,
            ) {
                Text(
                    stringResource(R.string.me_wall_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }
        posters.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { patr ->
                    BrutalTile(
                        modifier = Modifier.weight(1f),
                        containerColor = Color(PosterArt.INK),
                        shadowOffset = 3.dp,
                        role = Role.Button,
                        onClick = { onOpen(patr.id) },
                    ) {
                        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PosterBoard(patr, Modifier.fillMaxWidth())
                            Text(
                                patr.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(PosterArt.PAPER),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
    val brutal = LocalBrutalColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(BrutalDimens.Corner),
        title = { Text(stringResource(R.string.sos_title), fontWeight = FontWeight.Black) },
        text = { Text(stringResource(R.string.sos_body)) },
        confirmButton = {
            Button(
                onClick = {
                    // Opens the dialler only. The person decides whether to call.
                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, "tel:112".toUri())) }
                    onDismiss()
                },
                shape = RoundedCornerShape(BrutalDimens.SmallCorner),
                border = BorderStroke(BrutalDimens.ThinBorder, brutal.border),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.sos_dial)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
