package com.navpatr.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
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
        modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Button(
            onClick = onSos,
            colors =
            ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = MaterialTheme.colorScheme.onError,
            ),
        ) { Text(stringResource(R.string.sos)) }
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
        val hours = (remaining / DropRules.HOUR_MS).toInt()
        pluralStringResource(R.plurals.hours_left, hours, hours)
    } else {
        val minutes = (remaining / (DropRules.HOUR_MS / 60)).toInt().coerceAtLeast(1)
        pluralStringResource(R.plurals.minutes_left, minutes, minutes)
    }
}
