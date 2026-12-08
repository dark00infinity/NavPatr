package com.navpatr.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navpatr.app.R
import com.navpatr.app.UiState
import com.navpatr.core.designsystem.LifeRingAvatar
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrRules

/** The top of Here: start a poster, add to one, or answer someone who needs help. */
@Composable
fun StoryRail(
    state: UiState,
    canPost: Boolean,
    onNewPatr: () -> Unit,
    onOpenPatr: (String) -> Unit,
    onOpenHelp: () -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (canPost) {
            item(key = "new") {
                Story(stringResource(R.string.patr_new), onNewPatr) { NewPatrCircle() }
            }
        }
        items(state.urgent, key = { "help-" + it.id }) { drop ->
            Story(stringResource(R.string.story_help, drop.authorName()), onOpenHelp) {
                val life = drop.lifeFraction(state.nowMs)
                LifeRingAvatar(drop.author, life = life, ringColor = drop.kind.color(), size = 72.dp)
            }
        }
        // Posters still waiting for me come first.
        val current = state.patrs.filter { it.isLive(state.nowMs) }
        items(current.sortedBy { it.signedByMe || it.unlocked }, key = { it.id }) { patr ->
            Story(patr.title, { onOpenPatr(patr.id) }) { PatrCircle(patr) }
        }
    }
}

@Composable
private fun Story(
    label: String,
    onClick: () -> Unit,
    circle: @Composable () -> Unit,
) {
    Column(
        Modifier.width(84.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        circle()
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun NewPatrCircle() {
    Box(
        Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_add),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** A ring in five pieces, one for each mark already on the poster. */
@Composable
fun PatrCircle(patr: Patr) {
    val empty = MaterialTheme.colorScheme.outlineVariant
    val done = MaterialTheme.colorScheme.primary
    Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(2.dp)) {
            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            val slice = 360f / PatrRules.GOAL
            repeat(PatrRules.GOAL) { index ->
                val filled = index < patr.marks.size
                drawArc(
                    // Pastel stamp colours are too faint on white, so filled pieces use the theme colour.
                    color = if (filled) done else empty,
                    startAngle = -90f + index * slice + 6f,
                    sweepAngle = slice - 12f,
                    useCenter = false,
                    style = stroke,
                )
            }
        }
        Box(
            Modifier.fillMaxSize().padding(8.dp).clip(CircleShape).background(Color(PosterArt.INK)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (patr.unlocked) "★" else "${patr.marks.size}/${PatrRules.GOAL}",
                color = Color(PosterArt.LIME),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}
