package com.navpatr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navpatr.app.Environment
import com.navpatr.app.MainViewModel
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.LifeRingAvatar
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
        LazyColumn(Modifier.fillMaxSize(), state = list) {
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
                item(key = "empty") {
                    Text(
                        stringResource(
                            if (environment.drops.canPost) R.string.empty_feed else R.string.empty_no_account,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(40.dp),
                    )
                }
            }
            items(state.feed, key = { it.id }) { drop ->
                DropRow(drop, state.nowMs, viewModel)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun PreviewBanner() {
    Text(
        stringResource(R.string.preview_banner),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier =
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun Filters(
    kinds: List<DropKind>,
    selected: DropKind?,
    onSelect: (DropKind?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(listOf<DropKind?>(null) + kinds) { kind ->
            FilterChip(
                selected = selected == kind,
                onClick = { onSelect(kind) },
                label = { Text(kind?.label() ?: stringResource(R.string.filter_all)) },
                modifier = Modifier.heightIn(min = 40.dp),
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
fun DropRow(
    drop: Drop,
    nowMs: Long,
    viewModel: MainViewModel,
) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
        LifeRingAvatar(drop.author, life = drop.lifeFraction(nowMs), ringColor = drop.kind.color())
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val moderation = viewModel.moderationFor(drop.id).takeIf { !drop.mine }
            DropHeader(drop, nowMs, onHide = { viewModel.hide(drop.id) }, moderation)
            Text(
                drop.text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 6.dp, end = 12.dp),
            )
            drop.poll?.let { poll -> PollBlock(poll, drop.mine) { viewModel.vote(drop.id, it) } }
            drop.plan?.let { plan -> PlanBlock(plan, drop.mine) { viewModel.toggleJoin(drop.id) } }
            if (drop.helpOffered) {
                Text(
                    stringResource(R.string.help_offered),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, end = 12.dp),
                )
            }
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
        Column(Modifier.weight(1f)) {
            Text(
                drop.authorName(),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row {
                Text(drop.kind.label(), style = MaterialTheme.typography.labelMedium, color = drop.kind.color())
                Text(
                    " · " + drop.timeLeft(nowMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        Button(onClick = { viewModel.offerHelp(drop.id) }, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.action_help))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            Reactions(drop) { viewModel.react(drop.id, it) }
        }
        TextButton(
            onClick = { viewModel.toggleKeep(drop.id) },
            enabled = !drop.mine,
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Icon(painterResource(R.drawable.ic_keep), contentDescription = null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    drop.mine -> stringResource(R.string.keep_count, drop.keeps)
                    drop.keptByMe -> stringResource(R.string.action_kept)
                    else -> stringResource(R.string.action_keep)
                },
            )
        }
    }
}
