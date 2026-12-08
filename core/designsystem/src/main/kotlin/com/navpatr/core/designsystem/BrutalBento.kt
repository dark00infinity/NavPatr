@file:Suppress("MatchingDeclarationName")

package com.navpatr.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object BrutalDimens {
    val Corner = 10.dp
    val SmallCorner = 6.dp
    val Border = 2.dp
    val ThinBorder = 1.5.dp
    val Shadow = 4.dp
    val SmallShadow = 2.dp
}

/**
 * Modular Bento container with Neo-Brutalist border and hard offset shadow.
 * When [onClick] is supplied, pressing depresses the tile into its shadow.
 */
@Composable
fun BrutalTile(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalBrutalColors.current.border,
    shadowColor: Color = LocalBrutalColors.current.shadow,
    cornerRadius: Dp = BrutalDimens.Corner,
    borderWidth: Dp = BrutalDimens.Border,
    shadowOffset: Dp = BrutalDimens.Shadow,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shift = if (pressed && onClick != null && enabled) shadowOffset / 2 else 0.dp
    val shape = RoundedCornerShape(cornerRadius)
    val clickModifier =
        if (onClick != null) {
            Modifier.clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick,
            )
        } else {
            Modifier
        }

    Box(
        modifier
            .padding(
                start = shift,
                top = shift,
                end = shadowOffset - shift,
                bottom = shadowOffset - shift,
            )
            .drawBehind {
                val activeShadow = (shadowOffset - shift).toPx()
                if (activeShadow > 0f) {
                    val radius = cornerRadius.toPx()
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(activeShadow, activeShadow),
                        size = size,
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            }
            .clip(shape)
            .background(containerColor)
            .border(borderWidth, borderColor, shape)
            .then(clickModifier),
        content = content,
    )
}

/** Compact brutalist badge/tag used inside bento tiles for kind, counts, or status. */
@Composable
fun BrutalTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    borderColor: Color = LocalBrutalColors.current.border,
    padding: PaddingValues = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
) {
    val shape = RoundedCornerShape(BrutalDimens.SmallCorner)
    Box(
        modifier
            .clip(shape)
            .background(containerColor)
            .border(BrutalDimens.ThinBorder, borderColor, shape)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
        )
    }
}
