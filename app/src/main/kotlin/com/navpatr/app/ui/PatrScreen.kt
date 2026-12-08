// Layout and animation values.
@file:Suppress("MagicNumber", "TooManyFunctions")

package com.navpatr.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.navpatr.app.R
import com.navpatr.core.designsystem.BrutalDimens
import com.navpatr.core.designsystem.BrutalTile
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
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PatrTopBar(patr.id, actions)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.patr_label),
                color = Lime,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
            )
            Text(
                patr.title,
                color = Paper,
                fontSize = 34.sp,
                lineHeight = 38.sp,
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
                Text(stringResource(R.string.patr_sample_handoff), color = Lime, fontWeight = FontWeight.Bold)
            }
        }
        Lines(patr, actions)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PatrTopBar(
    patrId: String,
    actions: PatrActions,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrutalTile(
            containerColor = Panel,
            borderColor = Paper,
            shadowColor = Lime,
            shadowOffset = 2.dp,
            cornerRadius = BrutalDimens.SmallCorner,
            role = Role.Button,
            onClick = actions.back,
        ) {
            Text(
                stringResource(R.string.back).uppercase(),
                color = Paper,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        val posterModeration = actions.moderationFor(patrId)
        if (posterModeration == null) {
            BrutalTile(
                containerColor = Panel,
                borderColor = Muted,
                shadowColor = Color.Black,
                shadowOffset = 2.dp,
                cornerRadius = BrutalDimens.SmallCorner,
                role = Role.Button,
                onClick = actions.hide,
            ) {
                Text(
                    stringResource(R.string.patr_hide).uppercase(),
                    color = Muted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        } else {
            ItemMenu(actions.hide, posterModeration, tint = Paper)
        }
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
    BrutalTile(
        containerColor = Panel,
        borderColor = if (patr.unlocked) Lime else Paper,
        shadowColor = if (patr.unlocked) Lime else Color.Black,
        shadowOffset = 4.dp,
        modifier =
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
    ) {
        PosterBoard(patr, Modifier.fillMaxWidth())
    }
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
    BrutalTile(
        containerColor = Panel,
        borderColor = Muted,
        shadowColor = Color.Black,
        shadowOffset = 3.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (patr.unlocked) {
                    stringResource(R.string.patr_unlocked).uppercase()
                } else {
                    pluralStringResource(R.plurals.patr_missing, patr.missing, patr.missing)
                },
                color = if (patr.unlocked) Lime else Paper,
                fontSize = 18.sp,
                fontWeight = FontWeight.Black,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(PatrRules.GOAL) { index ->
                    val color = patr.marks.getOrNull(index)?.let { Color(PosterArt.color(it.stamp)) } ?: Ink
                    Box(
                        Modifier
                            .weight(1f)
                            .height(10.dp)
                            .background(color, RoundedCornerShape(3.dp))
                            .border(1.dp, Paper.copy(alpha = 0.45f), RoundedCornerShape(3.dp)),
                    )
                }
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
        BrutalTile(
            containerColor = Lime,
            borderColor = Paper,
            shadowColor = Color.Black,
            shadowOffset = 4.dp,
            role = Role.Button,
            onClick = { scope.launch { failed = !sharePoster(context, patr) } },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.patr_share).uppercase(),
                    color = Ink,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                )
            }
        }
        Text(
            stringResource(if (failed) R.string.patr_share_failed else R.string.patr_share_note),
            color = Muted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun Waiting() {
    BrutalTile(
        containerColor = Panel,
        borderColor = Muted,
        shadowColor = Color.Black,
        shadowOffset = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.patr_waiting), color = Muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp))
    }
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
            shape = RoundedCornerShape(BrutalDimens.SmallCorner),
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
        val ready = line.isNotBlank()
        BrutalTile(
            containerColor = if (ready) Lime else Panel,
            borderColor = if (ready) Paper else Muted,
            shadowColor = Color.Black,
            shadowOffset = if (ready) 3.dp else 0.dp,
            enabled = ready,
            role = Role.Button,
            onClick = { onSign(stamp, line) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.patr_add).uppercase(),
                    color = if (ready) Ink else Muted,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun StampChoice(
    stamp: Stamp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val name = stringArrayResource(R.array.stamps)[stamp.ordinal]
    BrutalTile(
        containerColor = Color(PosterArt.color(stamp)),
        borderColor = if (selected) Paper else Ink,
        shadowColor = if (selected) Lime else Color.Black,
        shadowOffset = if (selected) 3.dp else 1.dp,
        cornerRadius = BrutalDimens.SmallCorner,
        borderWidth = if (selected) 2.5.dp else 1.5.dp,
        role = Role.RadioButton,
        onClick = onClick,
        modifier =
        Modifier
            .size(58.dp)
            .semantics {
                contentDescription = name
                this.selected = selected
            },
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    val stampColor = Color(PosterArt.color(mark.stamp))
    BrutalTile(
        containerColor = Panel,
        borderColor = if (readable) stampColor else Muted.copy(alpha = 0.45f),
        shadowColor = Color.Black,
        shadowOffset = 2.dp,
        borderWidth = BrutalDimens.ThinBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(14.dp)
                    .background(stampColor, RoundedCornerShape(3.dp))
                    .border(1.dp, Ink, RoundedCornerShape(3.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (readable) mark.line else stringResource(R.string.patr_locked_line),
                    color = if (readable) Paper else Muted,
                    fontSize = 16.sp,
                    fontWeight = if (readable) FontWeight.Bold else FontWeight.Normal,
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
}
