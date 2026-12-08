// Percent and corner values.
@file:Suppress("MagicNumber")

package com.navpatr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTag
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.designsystem.LocalBrutalColors
import com.navpatr.core.model.Drop
import com.navpatr.core.model.Plan
import com.navpatr.core.model.Poll
import com.navpatr.core.model.Reaction

/** Two choices as brutalist bento buttons until I vote, then as bordered fill bars. */
@Composable
fun PollBlock(
    poll: Poll,
    mine: Boolean,
    onVote: (Int) -> Unit,
) {
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        poll.options.forEachIndexed { index, option ->
            if (poll.myVote == null && !mine) {
                BrutalTile(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    shadowOffset = 2.dp,
                    cornerRadius = BrutalDimens.SmallCorner,
                    role = Role.Button,
                    onClick = { onVote(index) },
                ) {
                    Text(
                        option,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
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
    val brutal = LocalBrutalColors.current
    val fill = if (chosen) brutal.acid else MaterialTheme.colorScheme.surfaceVariant
    val labelColor = if (chosen) brutal.acidInk else MaterialTheme.colorScheme.onSurface
    BrutalTile(
        modifier =
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics(mergeDescendants = true) { selected = chosen },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderWidth = BrutalDimens.ThinBorder,
        shadowOffset = 0.dp,
        cornerRadius = BrutalDimens.SmallCorner,
    ) {
        Box(
            Modifier
                .fillMaxWidth(percent / 100f)
                .fillMaxHeight()
                .background(fill),
        )
        Row(
            Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val style = if (chosen) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
            Text(if (chosen) "✓ $option" else option, style = style, color = labelColor)
            Text("$percent%", style = style, fontWeight = FontWeight.Black, color = labelColor)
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
    BrutalTile(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        borderWidth = BrutalDimens.ThinBorder,
        shadowOffset = 2.dp,
        cornerRadius = BrutalDimens.SmallCorner,
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                    plan.others.take(MAX_FACES).forEach { LifeRingAvatar(it, size = 30.dp) }
                }
                if (plan.others.isNotEmpty()) Spacer(Modifier.width(10.dp))
                BrutalTag(
                    text = stringResource(R.string.plan_going, plan.going, plan.spots),
                    containerColor = MaterialTheme.colorScheme.surface,
                )
                Spacer(Modifier.weight(1f))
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
    val active = plan.joinedByMe || plan.requested
    val label =
        when {
            plan.joinedByMe -> R.string.plan_joined
            plan.requested -> R.string.plan_requested
            plan.isFull -> R.string.plan_full
            else -> R.string.plan_join
        }
    val open = !active && !plan.isFull
    val bg =
        when {
            open -> MaterialTheme.colorScheme.primary
            active -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
    val fg =
        when {
            open -> MaterialTheme.colorScheme.onPrimary
            active -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    BrutalTile(
        containerColor = bg,
        shadowOffset = if (open) 2.dp else 0.dp,
        borderWidth = BrutalDimens.ThinBorder,
        cornerRadius = BrutalDimens.SmallCorner,
        enabled = active || !plan.isFull,
        role = Role.Button,
        onClick = onToggle,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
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
    val brutal = LocalBrutalColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Reaction.entries.forEach { reaction ->
            val chosen = drop.myReaction == reaction
            // Only the author sees counts; everyone else sees their own choice.
            val count = drop.reactions[reaction] ?: return@forEach
            if (!drop.mine && !chosen) return@forEach
            BrutalTile(
                containerColor = if (chosen) brutal.acid else MaterialTheme.colorScheme.surfaceVariant,
                borderWidth = BrutalDimens.ThinBorder,
                shadowOffset = if (chosen) 0.dp else 2.dp,
                cornerRadius = BrutalDimens.SmallCorner,
                role = Role.Button,
                onClick = { onReact(reaction) },
                modifier = Modifier.semantics { selected = chosen },
            ) {
                Text(
                    if (drop.mine) "${reaction.emoji} $count" else reaction.emoji,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (chosen) brutal.acidInk else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Box {
            val label = stringResource(R.string.action_react)
            BrutalTile(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                borderWidth = BrutalDimens.ThinBorder,
                shadowOffset = 2.dp,
                cornerRadius = BrutalDimens.SmallCorner,
                role = Role.Button,
                onClick = { menu = true },
                modifier = Modifier.heightIn(min = 34.dp).semantics { contentDescription = label },
            ) {
                Text(
                    "☺+",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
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
