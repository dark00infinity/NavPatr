// Percent and corner values.
@file:Suppress("MagicNumber")

package com.navpatr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.model.Drop
import com.navpatr.core.model.Plan
import com.navpatr.core.model.Poll
import com.navpatr.core.model.Reaction

private val Bar = RoundedCornerShape(14.dp)

/** Two choices as buttons until I vote, then as bars. The author sees bars from the start. */
@Composable
fun PollBlock(
    poll: Poll,
    mine: Boolean,
    onVote: (Int) -> Unit,
) {
    Column(Modifier.padding(top = 10.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        poll.options.forEachIndexed { index, option ->
            if (poll.myVote == null && !mine) {
                OutlinedButton(onClick = { onVote(index) }, shape = Bar, modifier = Modifier.fillMaxWidth()) {
                    Text(option)
                }
            } else {
                PollResult(option, poll.percent(index), chosen = poll.myVote == index)
            }
        }
        Text(
            pluralStringResource(R.plurals.votes, poll.total, poll.total) +
                " · " + stringResource(R.string.poll_non_binding),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PollResult(
    option: String,
    percent: Int,
    chosen: Boolean,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(Bar)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics(mergeDescendants = true) { selected = chosen },
    ) {
        Box(
            Modifier
                .fillMaxWidth(percent / 100f)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
        Row(
            Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val style = if (chosen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
            Text(if (chosen) "✓ $option" else option, style = style)
            Text("$percent%", style = style)
        }
    }
}

/** Who is going, how many spots are left, and one tap to join. */
@Composable
fun PlanBlock(
    plan: Plan,
    mine: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = Bar,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, end = 12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    plan.others.take(MAX_FACES).forEach { LifeRingAvatar(it, size = 30.dp) }
                }
                if (plan.others.isNotEmpty()) Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.plan_going, plan.going, plan.spots),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (!mine) JoinButton(plan, onToggle)
            }
            Text(
                stringResource(if (mine) R.string.plan_hosting else R.string.plan_safety),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val MAX_FACES = 4

@Composable
private fun JoinButton(
    plan: Plan,
    onToggle: () -> Unit,
) {
    if (plan.joinedByMe || plan.requested) {
        val label = if (plan.joinedByMe) R.string.plan_joined else R.string.plan_requested
        OutlinedButton(onClick = onToggle) { Text(stringResource(label)) }
    } else {
        Button(onClick = onToggle, enabled = !plan.isFull) {
            Text(stringResource(if (plan.isFull) R.string.plan_full else R.string.plan_join))
        }
    }
}

private val Reaction.emoji: String
    get() =
        when (this) {
            Reaction.Love -> "❤️"
            Reaction.Laugh -> "😂"
            Reaction.Fire -> "🔥"
            Reaction.Eyes -> "👀"
        }

/** Reactions already on a drop, plus a button to add one. */
@Composable
fun Reactions(
    drop: Drop,
    onReact: (Reaction) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Reaction.entries.forEach { reaction ->
            val chosen = drop.myReaction == reaction
            // Only the author sees counts; everyone else sees their own choice.
            val count = drop.reactions[reaction] ?: return@forEach
            if (!drop.mine && !chosen) return@forEach
            Surface(
                color =
                if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50),
                modifier = Modifier.semantics { selected = chosen },
            ) {
                Text(
                    if (drop.mine) "${reaction.emoji} $count" else reaction.emoji,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable { onReact(reaction) }.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
        Box {
            val label = stringResource(R.string.action_react)
            TextButton(
                onClick = { menu = true },
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = label },
            ) { Text("☺+") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Reaction.entries.forEach { reaction ->
                    DropdownMenuItem(
                        text = { Text(reaction.emoji, style = MaterialTheme.typography.titleLarge) },
                        onClick = {
                            menu = false
                            onReact(reaction)
                        },
                    )
                }
            }
        }
    }
}
