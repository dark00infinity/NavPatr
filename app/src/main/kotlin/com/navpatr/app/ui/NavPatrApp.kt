package com.navpatr.app.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.navpatr.app.MainViewModel
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTile
import com.navpatr.core.designsystem.LocalBrutalColors
import kotlinx.serialization.Serializable

@Serializable
data object HereKey : NavKey

@Serializable
data object PeopleKey : NavKey

@Serializable
data object MeKey : NavKey

@Serializable
data class PatrKey(
    val id: String,
) : NavKey

@Composable
fun NavPatrApp(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(HereKey)
    var composing by rememberSaveable { mutableStateOf(false) }
    var sosOpen by rememberSaveable { mutableStateOf(false) }
    var namingPatr by rememberSaveable { mutableStateOf(false) }
    val openPatr = { id: String -> backStack.add(PatrKey(id)) }
    val environment = viewModel.environment

    Scaffold(
        bottomBar = {
            BottomBar(
                current = backStack.lastOrNull(),
                canCompose = environment.drops.canPost,
                onSelect = { backStack.show(it) },
                onCompose = { composing = true },
            )
        },
    ) { padding ->
        NavDisplay(
            backStack = backStack,
            modifier = Modifier.fillMaxSize().padding(padding),
            onBack = { backStack.removeLastOrNull() },
            entryProvider =
            entryProvider {
                entry<HereKey> {
                    HereScreen(
                        state,
                        environment,
                        viewModel,
                        onSos = { sosOpen = true },
                        onNewPatr = { namingPatr = true },
                        onOpenPatr = { openPatr(it) },
                    )
                }
                entry<PeopleKey> { PeopleScreen(environment, onSos = { sosOpen = true }) }
                entry<MeKey> {
                    MeScreen(state, environment, viewModel, onSos = { sosOpen = true }, onOpenPatr = { openPatr(it) })
                }
                entry<PatrKey> { key -> PatrEntry(key.id, state, viewModel, backStack) }
            },
        )
    }

    if (composing) {
        ComposeSheet(
            kinds = environment.kinds,
            shared = environment.nearby != null,
            onDismiss = { composing = false },
            onPost = { draft ->
                if (viewModel.post(draft)) {
                    composing = false
                    backStack.show(HereKey)
                }
            },
        )
    }
    if (namingPatr) NamePatr(viewModel, onDone = { namingPatr = false }, onStarted = { openPatr(it) })
    if (sosOpen) SosDialog(onDismiss = { sosOpen = false })
}

@Composable
private fun PatrEntry(
    id: String,
    state: UiState,
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
) {
    val patr = state.patrs.firstOrNull { it.id == id }
    if (patr == null) {
        LaunchedEffect(id) {
            if (backStack.lastOrNull() == PatrKey(id)) backStack.removeLastOrNull()
        }
        return
    }
    PatrScreen(
        patr,
        PatrActions(
            sign = { stamp, line -> viewModel.signPatr(id, stamp, line) },
            sampleHandoff = viewModel.environment.sampleHandoff?.let { send -> { send(id) } },
            hide = {
                backStack.removeLastOrNull()
                viewModel.hidePatr(id)
            },
            back = { backStack.removeLastOrNull() },
            moderationFor = { itemId ->
                viewModel.moderationFor(itemId)?.let { actions ->
                    // Leaving first: a reported or blocked item disappears.
                    ModerationActions(
                        report = { reason ->
                            if (itemId == id) backStack.removeLastOrNull()
                            actions.report(reason)
                        },
                        block = {
                            if (itemId == id) backStack.removeLastOrNull()
                            actions.block()
                        },
                    )
                }
            },
        ),
    )
}

@Composable
private fun NamePatr(
    viewModel: MainViewModel,
    onDone: () -> Unit,
    onStarted: (String) -> Unit,
) {
    NewPatrDialog(
        onDismiss = onDone,
        onStart = { title ->
            viewModel.startPatr(title)?.let {
                onDone()
                onStarted(it)
            }
        },
    )
}

/** Tabs sit one level above Here, so Back always returns to Here and then leaves the app. */
private fun NavBackStack<NavKey>.show(key: NavKey) {
    if (lastOrNull() == key) return
    while (size > 1) removeAt(lastIndex)
    if (key != HereKey) add(key)
}

@Composable
private fun BottomBar(
    current: NavKey?,
    canCompose: Boolean,
    onSelect: (NavKey) -> Unit,
    onCompose: () -> Unit,
) {
    val brutal = LocalBrutalColors.current
    Surface(color = MaterialTheme.colorScheme.surface) {
        HorizontalDivider(color = brutal.border, thickness = BrutalDimens.Border)
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab(R.string.tab_here, R.drawable.ic_here, current == HereKey, Modifier.weight(1f)) { onSelect(HereKey) }
            Tab(R.string.tab_people, R.drawable.ic_people, current == PeopleKey, Modifier.weight(1f)) {
                onSelect(PeopleKey)
            }
            BrutalTile(
                modifier = Modifier.heightIn(min = 50.dp).weight(1f),
                containerColor = if (canCompose) brutal.acid else MaterialTheme.colorScheme.surfaceVariant,
                shadowOffset = if (canCompose) 2.dp else 0.dp,
                cornerRadius = BrutalDimens.SmallCorner,
                enabled = canCompose,
                role = Role.Button,
                onClick = onCompose,
            ) {
                Box(Modifier.fillMaxWidth().heightIn(min = 50.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.compose_action),
                        tint = if (canCompose) brutal.acidInk else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Tab(R.string.tab_me, R.drawable.ic_me, current == MeKey, Modifier.weight(1f)) { onSelect(MeKey) }
        }
    }
}

@Composable
private fun Tab(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface
    val fg =
        if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.layout.Column(
        modifier
            .heightIn(min = 54.dp)
            .background(bg, androidx.compose.foundation.shape.RoundedCornerShape(BrutalDimens.SmallCorner))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = fg)
        Text(stringResource(label).uppercase(), style = MaterialTheme.typography.labelMedium, color = fg)
    }
}
