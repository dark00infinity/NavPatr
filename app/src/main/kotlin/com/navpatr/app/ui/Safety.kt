@file:Suppress("MatchingDeclarationName") // Report, block and the nearby banner together.

package com.navpatr.app.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.navpatr.app.MainViewModel
import com.navpatr.app.Nearby
import com.navpatr.app.NearbyStatus
import com.navpatr.app.R
import com.navpatr.core.model.Moderation
import com.navpatr.core.model.Report
import com.navpatr.core.model.ReportReason

/** What a person can do about one item that someone else posted. */
class ModerationActions(
    val report: (ReportReason) -> Unit,
    val block: () -> Unit,
)

fun MainViewModel.moderationFor(id: String): ModerationActions? = environment.moderation?.let {
    ModerationActions(report = { reason -> report(id, reason) }, block = { block(id) })
}

/** Hide, report and block. A child-safety report takes two taps. */
@Composable
fun ItemMenu(
    onHide: () -> Unit,
    moderation: ModerationActions?,
    tint: Color = LocalContentColor.current,
    canHide: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    var reasons by remember { mutableStateOf(false) }
    val close = {
        open = false
        reasons = false
    }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.action_more),
                tint = tint,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = close) {
            val choose = { action: () -> Unit ->
                close()
                action()
            }
            if (reasons && moderation != null) {
                MenuLine(R.string.report_abuse) { choose { moderation.report(ReportReason.Abuse) } }
                MenuLine(R.string.report_spam) { choose { moderation.report(ReportReason.Spam) } }
                MenuLine(R.string.report_else) { choose { moderation.report(ReportReason.Other) } }
            } else {
                if (canHide) MenuLine(R.string.action_hide) { choose(onHide) }
                if (moderation != null) {
                    MenuLine(R.string.report_child) { choose { moderation.report(ReportReason.ChildSafety) } }
                    MenuLine(R.string.report_other_title) { reasons = true }
                    MenuLine(R.string.action_block) { choose(moderation.block) }
                }
            }
        }
    }
}

@Composable
private fun MenuLine(
    label: Int,
    onClick: () -> Unit,
) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

/** Says whether posts are travelling, and asks for permission after explaining what it means. */
@Composable
fun NearbyBanner(nearby: Nearby) {
    val state by nearby.state.collectAsStateWithLifecycle()
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            nearby.start()
        }
    val needsPermission = state.status == NearbyStatus.NeedsPermission
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val color = MaterialTheme.colorScheme.onPrimaryContainer
        if (needsPermission) {
            Text(stringResource(R.string.nearby_consent), color = color, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            when (state.status) {
                NearbyStatus.Looking -> stringResource(R.string.nearby_looking, state.exchanges)
                NearbyStatus.BluetoothOff -> stringResource(R.string.nearby_bluetooth)
                NearbyStatus.Unsupported -> stringResource(R.string.nearby_unsupported)
                NearbyStatus.Off, NearbyStatus.NeedsPermission -> stringResource(R.string.nearby_off)
            },
            color = color,
            style = MaterialTheme.typography.labelMedium,
        )
        if (needsPermission) {
            Button(onClick = { ask.launch(nearby.permissions.toTypedArray()) }) {
                Text(stringResource(R.string.nearby_turn_on))
            }
        } else if (state.status != NearbyStatus.Looking) {
            OutlinedButton(
                onClick = {
                    nearby.stop()
                    nearby.start()
                },
            ) { Text(stringResource(R.string.nearby_retry)) }
        }
    }
}

/** Reports kept on this phone, and the people it has blocked. */
@Composable
fun SafetySection(moderation: Moderation) {
    val reports by moderation.reports.collectAsStateWithLifecycle()
    var blocked by remember { mutableStateOf(moderation.blockedCount) }
    blocked = moderation.blockedCount
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(stringResource(R.string.safety_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.safety_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.safety_reports, reports.size))
        if (reports.isNotEmpty()) {
            val title = stringResource(R.string.safety_send)
            // The person chooses where it goes; nothing is sent by itself.
            OutlinedButton(
                onClick = {
                    val send =
                        Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, reports.joinToString("\n", transform = ::line))
                    runCatching { context.startActivity(Intent.createChooser(send, title)) }
                },
            ) { Text(title) }
        }
        Text(stringResource(R.string.safety_blocked, blocked))
        if (blocked > 0) {
            OutlinedButton(
                onClick = {
                    moderation.unblockAll()
                    blocked = 0
                },
            ) { Text(stringResource(R.string.safety_unblock)) }
        }
    }
}

private fun line(report: Report): String = listOf(
    report.reason,
    report.kind,
    "sender ${report.sender}",
    "item ${report.itemId}",
    report.atMs,
    report.text,
).joinToString(" | ")
