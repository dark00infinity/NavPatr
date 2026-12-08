@file:Suppress("MagicNumber")

package com.navpatr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTag
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.designsystem.LocalBrutalColors
import com.navpatr.core.model.Drop
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrRules

private val TILE_HEIGHT = 114.dp

/** The top Bento strip of Here: start a poster, add to one, or answer someone who needs help. */
@Composable
fun StoryRail(
    state: UiState,
    canPost: Boolean,
    onNewPatr: () -> Unit,
    onOpenPatr: (String) -> Unit,
    onOpenHelp: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (canPost) {
            item(key = "new") { NewPatrTile(onNewPatr) }
        }
        items(state.urgent, key = { "help-" + it.id }) { drop ->
            HelpBentoTile(drop, state.nowMs, onOpenHelp)
        }
        // Posters still waiting for me come first.
        val current = state.patrs.filter { it.isLive(state.nowMs) }
        items(current.sortedBy { it.signedByMe || it.unlocked }, key = { it.id }) { patr ->
            PatrBentoTile(patr) { onOpenPatr(patr.id) }
        }
    }
}

@Composable
private fun NewPatrTile(onClick: () -> Unit) {
    val brutal = LocalBrutalColors.current
    BrutalTile(
        modifier = Modifier.width(106.dp).height(TILE_HEIGHT),
        containerColor = brutal.acid,
        shadowOffset = 3.dp,
        role = Role.Button,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .background(brutal.acidInk, RoundedCornerShape(BrutalDimens.SmallCorner)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    tint = brutal.acid,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                stringResource(R.string.patr_new),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = brutal.acidInk,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HelpBentoTile(
    drop: Drop,
    nowMs: Long,
    onClick: () -> Unit,
) {
    BrutalTile(
        modifier = Modifier.width(148.dp).height(TILE_HEIGHT),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        borderColor = MaterialTheme.colorScheme.error,
        shadowOffset = 3.dp,
        role = Role.Button,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LifeRingAvatar(
                    drop.author,
                    life = drop.lifeFraction(nowMs),
                    ringColor = drop.kind.color(),
                    size = 40.dp,
                )
                BrutalTag(
                    text = stringResource(R.string.kind_help).uppercase(),
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                )
            }
            Text(
                stringResource(R.string.story_help, drop.authorName()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PatrBentoTile(
    patr: Patr,
    onClick: () -> Unit,
) {
    val ink = Color(PosterArt.INK)
    val panel = Color(PosterArt.PANEL)
    val lime = Color(PosterArt.LIME)
    val paper = Color(PosterArt.PAPER)
    BrutalTile(
        modifier = Modifier.width(136.dp).height(TILE_HEIGHT),
        containerColor = ink,
        borderColor = LocalBrutalColors.current.border,
        shadowOffset = 3.dp,
        role = Role.Button,
        onClick = onClick,
    ) {
        Column(
            Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (patr.unlocked) "★" else "${patr.marks.size}/${PatrRules.GOAL}",
                    color = lime,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
                BrutalTag(
                    text = stringResource(R.string.patr_label),
                    containerColor = panel,
                    contentColor = lime,
                    borderColor = lime,
                    padding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(PatrRules.GOAL) { index ->
                    val filled = index < patr.marks.size
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .background(if (filled) lime else panel, RoundedCornerShape(2.dp))
                            .border(0.5.dp, if (filled) lime else Color(PosterArt.MUTED), RoundedCornerShape(2.dp)),
                    )
                }
            }
            Text(
                patr.title,
                style = MaterialTheme.typography.labelLarge,
                color = paper,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
