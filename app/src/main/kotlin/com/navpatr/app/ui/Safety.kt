@file:Suppress("MatchingDeclarationName", "TooManyFunctions") // Report, block and the nearby banner together.

package com.navpatr.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.navpatr.app.MainViewModel
import com.navpatr.app.Nearby
import com.navpatr.app.NearbyStatus
import com.navpatr.app.R
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LocalBrutalColors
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
    val context = LocalContext.current
    val brutal = LocalBrutalColors.current
    var asked by remember { mutableStateOf(false) }
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            asked = true
            nearby.start()
        }
    val needsPermission = state.status == NearbyStatus.NeedsPermission
    val looking = state.status == NearbyStatus.Looking
    val bg = if (looking) brutal.acid else MaterialTheme.colorScheme.surfaceContainerLow
    val fg = if (looking) brutal.acidInk else MaterialTheme.colorScheme.onSurface
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = bg,
        shadowOffset = 3.dp,
        cornerRadius = BrutalDimens.Corner,
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (needsPermission) {
                Text(stringResource(R.string.nearby_consent), color = fg, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                when (state.status) {
                    NearbyStatus.Looking -> stringResource(R.string.nearby_looking, state.exchanges)
                    NearbyStatus.BluetoothOff -> stringResource(R.string.nearby_bluetooth)
                    NearbyStatus.Unsupported -> stringResource(R.string.nearby_unsupported)
                    NearbyStatus.Off, NearbyStatus.NeedsPermission -> stringResource(R.string.nearby_off)
                },
                color = fg,
                style = MaterialTheme.typography.labelLarge,
            )
            NearbyActionButtons(needsPermission, looking, asked, nearby, context) {
                ask.launch(nearby.permissions.toTypedArray())
            }
        }
    }
}

@Composable
private fun NearbyActionButtons(
    needsPermission: Boolean,
    looking: Boolean,
    asked: Boolean,
    nearby: Nearby,
    context: android.content.Context,
    onAskPermission: () -> Unit,
) {
    if (needsPermission) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrutalActionTile(stringResource(R.string.nearby_turn_on), primary = true, onClick = onAskPermission)
            if (asked) {
                BrutalActionTile(stringResource(R.string.nearby_settings), primary = false) {
                    val settings =
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", context.packageName, null))
                    runCatching { context.startActivity(settings) }
                }
            }
        }
    } else if (!looking) {
        BrutalActionTile(stringResource(R.string.nearby_retry), primary = false) {
            nearby.stop()
            nearby.start()
        }
    }
}

/** Reports kept on this phone, and the people it has blocked, in a 2-cell Bento grid. */
@Composable
fun SafetySection(moderation: Moderation) {
    val reports by moderation.reports.collectAsStateWithLifecycle()
    var blocked by remember { mutableStateOf(moderation.blockedCount) }
    blocked = moderation.blockedCount
    val context = LocalContext.current
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        shadowOffset = BrutalDimens.Shadow,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.safety_title).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
            )
            Text(
                stringResource(R.string.safety_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCell(
                    label = stringResource(R.string.safety_reports, reports.size),
                    modifier = Modifier.weight(1f),
                ) {
                    if (reports.isNotEmpty()) {
                        val title = stringResource(R.string.safety_send)
                        BrutalActionTile(title, primary = false) {
                            val send =
                                Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, reports.joinToString("\n", transform = ::line))
                            runCatching { context.startActivity(Intent.createChooser(send, title)) }
                        }
                    }
                }
                StatCell(
                    label = stringResource(R.string.safety_blocked, blocked),
                    modifier = Modifier.weight(1f),
                ) {
                    if (blocked > 0) {
                        BrutalActionTile(stringResource(R.string.safety_unblock), primary = false) {
                            moderation.unblockAll()
                            blocked = 0
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit,
) {
    BrutalTile(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderWidth = BrutalDimens.ThinBorder,
        shadowOffset = 0.dp,
        cornerRadius = BrutalDimens.SmallCorner,
    ) {
        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            action()
        }
    }
}

@Composable
private fun BrutalActionTile(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    BrutalTile(
        containerColor = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        borderWidth = BrutalDimens.ThinBorder,
        shadowOffset = 2.dp,
        cornerRadius = BrutalDimens.SmallCorner,
        role = Role.Button,
        onClick = onClick,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        )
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
