@file:Suppress("TooManyFunctions")

package com.navpatr.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navpatr.app.Environment
import com.navpatr.app.MainViewModel
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTag
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.designsystem.LocalBrutalColors
import com.navpatr.core.model.Drop
import com.navpatr.core.model.DropKind

@Composable
fun HereScreen(
    state: UiState,
    environment: Environment,
    viewModel: MainViewModel,
    onSos: () -> Unit,
    onNewPatr: () -> Unit,
    onOpenPatr: (String) -> Unit,
) {
    val list = rememberLazyListState()
    // A new drop of mine or a new filter starts the list from the top.
    LaunchedEffect(state.filter, state.myDrops.size) { list.scrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.tab_here), onSos, subtitle = environment.areaName)
        LazyColumn(
            Modifier.fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (environment.isPreview) {
                item(key = "preview") { PreviewBanner() }
            }
            environment.nearby?.let { item(key = "nearby") { NearbyBanner(it) } }
            if (state.filter == null) {
                item(key = "stories") {
                    StoryRail(state, environment.drops.canPost, onNewPatr, onOpenPatr) {
                        viewModel.select(DropKind.Help)
                    }
                }
            }
            item(key = "filters") { Filters(environment.kinds, state.filter, viewModel::select) }
            if (state.feed.isEmpty()) {
                item(key = "empty") { EmptyFeedTile(environment.drops.canPost) }
            }
            items(state.feed, key = { it.id }) { drop ->
                DropRow(drop, state.nowMs, viewModel)
            }
        }
    }
}

@Composable
private fun EmptyFeedTile(canPost: Boolean) {
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowOffset = 3.dp,
    ) {
        Text(
            stringResource(if (canPost) R.string.empty_feed else R.string.empty_no_account),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(32.dp),
        )
    }
}

@Composable
private fun PreviewBanner() {
    val brutal = LocalBrutalColors.current
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = brutal.acid,
        shadowOffset = 2.dp,
        cornerRadius = BrutalDimens.SmallCorner,
    ) {
        Text(
            stringResource(R.string.preview_banner),
            style = MaterialTheme.typography.labelMedium,
            color = brutal.acidInk,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Filters(
    kinds: List<DropKind>,
    selected: DropKind?,
    onSelect: (DropKind?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(listOf<DropKind?>(null) + kinds) { kind ->
            val isSelected = selected == kind
            val bg =
                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
            val fg =
                if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
            BrutalTile(
                containerColor = bg,
                shadowOffset = if (isSelected) 0.dp else 2.dp,
                borderWidth = BrutalDimens.ThinBorder,
                cornerRadius = BrutalDimens.SmallCorner,
                role = Role.Tab,
                modifier = Modifier.semantics { this.selected = isSelected },
                onClick = { onSelect(kind) },
            ) {
                Text(
                    (kind?.label() ?: stringResource(R.string.filter_all)).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = fg,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
fun DropRow(
    drop: Drop,
    nowMs: Long,
    viewModel: MainViewModel,
) {
    val dividerColor = LocalBrutalColors.current.border.copy(alpha = 0.2f)
    BrutalTile(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        shadowOffset = BrutalDimens.Shadow,
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            val moderation = viewModel.moderationFor(drop.id).takeIf { !drop.mine }
            DropHeader(drop, nowMs, onHide = { viewModel.hide(drop.id) }, moderation)
            HorizontalDivider(
                color = dividerColor,
                thickness = BrutalDimens.ThinBorder,
                modifier = Modifier.padding(vertical = 10.dp),
            )
            Text(drop.text, style = MaterialTheme.typography.bodyLarge)
            drop.poll?.let { poll -> PollBlock(poll, drop.mine) { viewModel.vote(drop.id, it) } }
            drop.plan?.let { plan -> PlanBlock(plan, drop.mine) { viewModel.toggleJoin(drop.id) } }
            if (drop.helpOffered) {
                Text(
                    stringResource(R.string.help_offered),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            DropActions(drop, viewModel)
        }
    }
}

@Composable
private fun DropHeader(
    drop: Drop,
    nowMs: Long,
    onHide: () -> Unit,
    moderation: ModerationActions?,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LifeRingAvatar(drop.author, life = drop.lifeFraction(nowMs), ringColor = drop.kind.color(), size = 44.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                drop.authorName(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                BrutalTag(
                    text = drop.kind.label().uppercase(),
                    containerColor = drop.kind.color().copy(alpha = 0.14f),
                    contentColor = drop.kind.color(),
                    borderColor = drop.kind.color(),
                    padding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                )
                BrutalTag(
                    text = drop.timeLeft(nowMs),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    padding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        ItemMenu(onHide, moderation)
    }
}

@Composable
private fun DropActions(
    drop: Drop,
    viewModel: MainViewModel,
) {
    val canHelp = viewModel.environment.canOfferHelp
    if (canHelp && drop.kind == DropKind.Help && !drop.mine && !drop.helpOffered) {
        BrutalTile(
            containerColor = MaterialTheme.colorScheme.error,
            shadowOffset = 2.dp,
            cornerRadius = BrutalDimens.SmallCorner,
            role = Role.Button,
            onClick = { viewModel.offerHelp(drop.id) },
            modifier = Modifier.padding(bottom = 8.dp),
        ) {
            Text(
                stringResource(R.string.action_help),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onError,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            Reactions(drop) { viewModel.react(drop.id, it) }
        }
        Spacer(Modifier.width(8.dp))
        KeepTileButton(drop) { viewModel.toggleKeep(drop.id) }
    }
}

@Composable
private fun KeepTileButton(
    drop: Drop,
    onClick: () -> Unit,
) {
    val brutal = LocalBrutalColors.current
    val enabled = !drop.mine
    val bg =
        when {
            drop.mine -> MaterialTheme.colorScheme.surfaceContainerLow
            drop.keptByMe -> brutal.acid
            else -> MaterialTheme.colorScheme.surface
        }
    val fg =
        if (drop.keptByMe && !drop.mine) brutal.acidInk else MaterialTheme.colorScheme.onSurface
    BrutalTile(
        containerColor = bg,
        borderWidth = BrutalDimens.ThinBorder,
        shadowOffset = if (enabled && !drop.keptByMe) 2.dp else 0.dp,
        cornerRadius = BrutalDimens.SmallCorner,
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_keep), contentDescription = null, Modifier.size(16.dp), tint = fg)
            Spacer(Modifier.width(5.dp))
            Text(
                when {
                    drop.mine -> stringResource(R.string.keep_count, drop.keeps)
                    drop.keptByMe -> stringResource(R.string.action_kept)
                    else -> stringResource(R.string.action_keep)
                },
                style = MaterialTheme.typography.labelLarge,
                color = fg,
            )
        }
    }
}
