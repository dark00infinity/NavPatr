// Layout and animation values.
@file:Suppress("MagicNumber")

package com.navpatr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.navpatr.app.R
import com.navpatr.core.model.Mark
import com.navpatr.core.model.Patr
import com.navpatr.core.model.PatrRules
import com.navpatr.core.model.Stamp
import com.navpatr.core.model.TextRules
import kotlinx.coroutines.launch

private val Ink = Color(PosterArt.INK)
private val Panel = Color(PosterArt.PANEL)
private val Lime = Color(PosterArt.LIME)
private val Paper = Color(PosterArt.PAPER)
private val Muted = Color(PosterArt.MUTED)

/** What a person can do on a poster. */
class PatrActions(
    val sign: (Stamp, String) -> Unit,
    /** Null outside the preview. */
    val sampleHandoff: (() -> Unit)?,
    val hide: () -> Unit,
    val back: () -> Unit,
    /** Report and block for the poster or one mark, by its ID. */
    val moderationFor: (String) -> ModerationActions?,
)

@Composable
fun PatrScreen(
    patr: Patr,
    actions: PatrActions,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = actions.back) { Text(stringResource(R.string.back), color = Paper) }
            val posterModeration = actions.moderationFor(patr.id)
            if (posterModeration == null) {
                TextButton(onClick = actions.hide) { Text(stringResource(R.string.patr_hide), color = Muted) }
            } else {
                ItemMenu(actions.hide, posterModeration, tint = Muted)
            }
        }
        Column {
            Text(
                stringResource(R.string.patr_label),
                color = Lime,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Text(
                patr.title,
                color = Paper,
                fontSize = 36.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp,
                modifier = Modifier.semantics { heading() },
            )
        }
        RevealingBoard(patr)
        Progress(patr)
        when {
            patr.unlocked -> ShareButton(patr)
            patr.signedByMe -> Waiting()
            else -> AddMark(actions.sign)
        }
        if (!patr.unlocked && actions.sampleHandoff != null) {
            TextButton(onClick = actions.sampleHandoff, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.patr_sample_handoff), color = Lime)
            }
        }
        Lines(patr, actions)
        Spacer(Modifier.height(12.dp))
    }
}

/** The board pops, with a buzz, at the moment the last mark lands. */
@Composable
private fun RevealingBoard(patr: Patr) {
    val scale = remember(patr.id) { Animatable(1f) }
    val wasUnlocked = remember(patr.id) { patr.unlocked }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(patr.unlocked) {
        if (patr.unlocked && !wasUnlocked) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            scale.snapTo(0.82f)
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    PosterBoard(
        patr,
        Modifier.fillMaxWidth().graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
    )
}

@Composable
fun PosterBoard(
    patr: Patr,
    modifier: Modifier = Modifier,
) {
    val stamps = patr.marks.map { it.stamp }
    val description = stringResource(R.string.patr_board, patr.title, patr.marks.size, PatrRules.GOAL)
    Canvas(modifier.aspectRatio(PosterArt.BOARD_RATIO).semantics { contentDescription = description }) {
        drawIntoCanvas { PosterArt.board(it.nativeCanvas, size.width, size.height, stamps) }
    }
}

@Composable
private fun Progress(patr: Patr) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (patr.unlocked) {
                stringResource(R.string.patr_unlocked)
            } else {
                pluralStringResource(R.plurals.patr_missing, patr.missing, patr.missing)
            },
            color = Paper,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(PatrRules.GOAL) { index ->
                val color = patr.marks.getOrNull(index)?.let { Color(PosterArt.color(it.stamp)) } ?: Panel
                Box(Modifier.weight(1f).height(6.dp).background(color, CircleShape))
            }
        }
    }
}

@Composable
private fun ShareButton(patr: Patr) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(
            onClick = { scope.launch { failed = !sharePoster(context, patr) } },
            colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Ink),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text(stringResource(R.string.patr_share), fontSize = 16.sp) }
        Text(
            stringResource(if (failed) R.string.patr_share_failed else R.string.patr_share_note),
            color = Muted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun Waiting() {
    Text(stringResource(R.string.patr_waiting), color = Muted, fontSize = 15.sp)
}

@Composable
private fun AddMark(onSign: (Stamp, String) -> Unit) {
    var stamp by rememberSaveable { mutableStateOf(Stamp.Orbit) }
    var line by rememberSaveable { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stamp.entries.forEach { item -> StampChoice(item, item == stamp) { stamp = item } }
        }
        OutlinedTextField(
            value = line,
            onValueChange = { line = TextRules.limitLine(it, PatrRules.MAX_LINE, PatrRules.MAX_LINE_BYTES) },
            placeholder = { Text(stringResource(R.string.patr_line_hint)) },
            supportingText = { Text(stringResource(R.string.patr_line_count, line.length, PatrRules.MAX_LINE)) },
            singleLine = true,
            colors =
            OutlinedTextFieldDefaults.colors(
                focusedTextColor = Paper,
                unfocusedTextColor = Paper,
                focusedBorderColor = Lime,
                unfocusedBorderColor = Muted,
                cursorColor = Lime,
                focusedPlaceholderColor = Muted,
                unfocusedPlaceholderColor = Muted,
                focusedSupportingTextColor = Muted,
                unfocusedSupportingTextColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onSign(stamp, line) },
            enabled = line.isNotBlank(),
            colors =
            ButtonDefaults.buttonColors(
                containerColor = Lime,
                contentColor = Ink,
                disabledContainerColor = Panel,
                disabledContentColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text(stringResource(R.string.patr_add), fontSize = 16.sp) }
    }
}

@Composable
private fun StampChoice(
    stamp: Stamp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val name = stringArrayResource(R.array.stamps)[stamp.ordinal]
    Surface(
        color = Color(PosterArt.color(stamp)),
        shape = RoundedCornerShape(16.dp),
        border = if (selected) BorderStroke(4.dp, Paper) else null,
        modifier =
        Modifier
            .size(58.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        StampIcon(stamp, Modifier.fillMaxSize().padding(10.dp))
    }
}

@Composable
fun StampIcon(
    stamp: Stamp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.translate(size.width / 2, size.height / 2)
            canvas.scale(size.width / 42f, size.width / 42f)
            PosterArt.shape(canvas, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), stamp)
            canvas.restore()
        }
    }
}

@Composable
private fun Lines(
    patr: Patr,
    actions: PatrActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        patr.marks.forEach { mark ->
            val id = mark.id?.takeIf { !mark.mine }
            LineRow(mark, patr.canRead(mark), id, id?.let(actions.moderationFor), actions.hide)
        }
    }
}

@Composable
private fun LineRow(
    mark: Mark,
    readable: Boolean,
    id: String?,
    moderation: ModerationActions?,
    onHidePoster: () -> Unit,
) {
    val author = mark.author ?: stringResource(R.string.author_anonymous)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(Color(PosterArt.color(mark.stamp)), CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (readable) mark.line else stringResource(R.string.patr_locked_line),
                color = if (readable) Paper else Muted,
                fontSize = 17.sp,
            )
            Text(
                if (mark.mine) stringResource(R.string.author_you, author) else author,
                color = Muted,
                fontSize = 12.sp,
            )
        }
        if (id != null && moderation != null) ItemMenu(onHidePoster, moderation, tint = Muted, canHide = false)
    }
}
