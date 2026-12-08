package com.navpatr.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * NavPatr's signature: an avatar whose ring is the time a drop has left.
 * Decorative for screen readers; the time is always written beside it.
 * Pass a null [life] for a plain avatar.
 */
@Composable
fun LifeRingAvatar(
    name: String?,
    modifier: Modifier = Modifier,
    life: Float? = null,
    ringColor: Color = MaterialTheme.colorScheme.primary,
    size: Dp = 48.dp,
) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val border = LocalBrutalColors.current.border
    Box(modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        if (life != null) {
            Canvas(Modifier.fillMaxSize().padding(2.dp)) {
                val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Butt)
                drawArc(track, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
                drawArc(
                    ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * life.coerceIn(0f, 1f),
                    useCenter = false,
                    style = stroke,
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .padding(if (life != null) 7.dp else 0.dp)
                .clip(CircleShape)
                .background(name?.let(::avatarColor) ?: MaterialTheme.colorScheme.surfaceVariant)
                .border(1.5.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name?.firstOrNull()?.uppercase() ?: "•",
                style = MaterialTheme.typography.titleMedium,
                fontSize = (size.value * 0.34f).sp,
                color = if (name == null) MaterialTheme.colorScheme.onSurface else Color.White,
            )
        }
    }
}

// All dark enough for white initials (at least 4.5:1).
private val AvatarColors =
    listOf(
        Color(0xFF2B24E8),
        Color(0xFF00695C),
        Color(0xFF9C2A6B),
        Color(0xFF8A4B00),
        Color(0xFF1F5FA8),
        Color(0xFF6D3AB8),
    )

/** The same name always gets the same colour. */
private fun avatarColor(name: String): Color = AvatarColors[(name.hashCode() and Int.MAX_VALUE) % AvatarColors.size]
