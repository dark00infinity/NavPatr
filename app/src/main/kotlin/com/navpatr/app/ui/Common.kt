package com.navpatr.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTag
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LocalKindColors
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind
import com.navpatr.core.model.DropRules

@Composable
fun ScreenHeader(
    title: String,
    onSos: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrutalTile(
            modifier = Modifier.weight(1f),
            shadowOffset = 3.dp,
            cornerRadius = BrutalDimens.Corner,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title.uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (subtitle != null) {
                    BrutalTag(
                        text = subtitle,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
        BrutalTile(
            containerColor = MaterialTheme.colorScheme.error,
            shadowOffset = 3.dp,
            cornerRadius = BrutalDimens.Corner,
            role = Role.Button,
            onClick = onSos,
        ) {
            Text(
                stringResource(R.string.sos),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

@Composable
fun DropKind.label(): String = stringResource(
    when (this) {
        DropKind.Chat -> R.string.kind_chat
        DropKind.Plan -> R.string.kind_plan
        DropKind.Poll -> R.string.kind_poll
        DropKind.Help -> R.string.kind_help
        DropKind.Lost -> R.string.kind_lost
        DropKind.Fix -> R.string.kind_fix
    },
)

@Composable
fun DropKind.color(): Color = with(LocalKindColors.current) {
    when (this@color) {
        DropKind.Chat -> chat
        DropKind.Plan -> plan
        DropKind.Poll -> poll
        DropKind.Help -> help
        DropKind.Lost -> lost
        DropKind.Fix -> fix
    }
}

/** Shows what others would see, so an anonymous drop never carries the user's name. */
@Composable
fun Drop.authorName(): String {
    val shown = author ?: stringResource(R.string.author_anonymous)
    return if (mine) stringResource(R.string.author_you, shown) else shown
}

@Composable
fun Drop.timeLeft(nowMs: Long): String {
    val remaining = remainingMs(nowMs)
    return if (remaining >= DropRules.HOUR_MS) {
        // Rounded up, so a post that has just been made says 8 hours, not 7.
        val hours = ((remaining + DropRules.HOUR_MS - 1) / DropRules.HOUR_MS).toInt()
        pluralStringResource(R.plurals.hours_left, hours, hours)
    } else {
        val minutes = (remaining / (DropRules.HOUR_MS / 60)).toInt().coerceAtLeast(1)
        pluralStringResource(R.plurals.minutes_left, minutes, minutes)
    }
}
