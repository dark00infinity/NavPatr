// Palette hex literals and type scale.
@file:Suppress("MagicNumber")

package com.navpatr.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Colours that carry meaning in NavPatr and have no Material equivalent. */
@Immutable
data class KindColors(
    val chat: Color,
    val help: Color,
    val lost: Color,
    val fix: Color,
    val plan: Color,
    val poll: Color,
)

/** Structural tokens for the Neo-Brutalist Bento surfaces. */
@Immutable
data class BrutalColors(
    val border: Color,
    val shadow: Color,
    val acid: Color,
    val acidInk: Color,
    val cardAlt: Color,
)

val LocalKindColors = staticCompositionLocalOf<KindColors> { error("NavPatrTheme is missing") }
val LocalBrutalColors = staticCompositionLocalOf<BrutalColors> { error("NavPatrTheme is missing") }

private val Light =
    lightColorScheme(
        primary = Color(0xFF2B24E8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDCFF78),
        onPrimaryContainer = Color(0xFF111118),
        error = Color(0xFFE01E37),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFD6DC),
        onErrorContainer = Color(0xFF4F000C),
        background = Color(0xFFF4F1E8),
        onBackground = Color(0xFF111118),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF111118),
        surfaceVariant = Color(0xFFE8E4D9),
        onSurfaceVariant = Color(0xFF424252),
        surfaceContainerLow = Color(0xFFFAF8F2),
        outline = Color(0xFF111118),
        secondaryContainer = Color(0xFF111118),
        onSecondaryContainer = Color(0xFFDCFF78),
        outlineVariant = Color(0xFFC9C4B5),
    )

private val Dark =
    darkColorScheme(
        primary = Color(0xFF9F9BFF),
        onPrimary = Color(0xFF100E4A),
        primaryContainer = Color(0xFFDCFF78),
        onPrimaryContainer = Color(0xFF111118),
        error = Color(0xFFFF6B7A),
        onError = Color(0xFF3E0009),
        errorContainer = Color(0xFF54141D),
        onErrorContainer = Color(0xFFFFDADD),
        background = Color(0xFF0E0E15),
        onBackground = Color(0xFFF3F0E6),
        surface = Color(0xFF171722),
        onSurface = Color(0xFFF3F0E6),
        surfaceVariant = Color(0xFF232333),
        onSurfaceVariant = Color(0xFFB9B5C7),
        surfaceContainerLow = Color(0xFF1D1D2B),
        outline = Color(0xFFEAE6DC),
        secondaryContainer = Color(0xFFF3F0E6),
        onSecondaryContainer = Color(0xFF111118),
        outlineVariant = Color(0xFF3A3A4E),
    )

private val LightKinds =
    KindColors(
        chat = Color(0xFF2B24E8),
        help = Color(0xFFE01E37),
        lost = Color(0xFFB35C00),
        fix = Color(0xFF007A52),
        plan = Color(0xFFB41B6F),
        poll = Color(0xFF6A28D4),
    )
private val DarkKinds =
    KindColors(
        chat = Color(0xFF9F9BFF),
        help = Color(0xFFFF6B7A),
        lost = Color(0xFFFFB84D),
        fix = Color(0xFF5FE0AD),
        plan = Color(0xFFFF88C3),
        poll = Color(0xFFD2ADFF),
    )

private val LightBrutal =
    BrutalColors(
        border = Color(0xFF111118),
        shadow = Color(0xFF111118),
        acid = Color(0xFFDCFF78),
        acidInk = Color(0xFF111118),
        cardAlt = Color(0xFFEAE5D9),
    )

private val DarkBrutal =
    BrutalColors(
        border = Color(0xFFEAE6DC),
        shadow = Color(0xFF000000),
        acid = Color(0xFFDCFF78),
        acidInk = Color(0xFF111118),
        cardAlt = Color(0xFF212130),
    )

// System fonts, so Devanagari that people type still renders (Build Spec §2.1).
private val Type =
    Typography().run {
        copy(
            displaySmall =
            TextStyle(
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1).sp,
            ),
            titleLarge =
            TextStyle(
                fontSize = 21.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
            ),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold),
            bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold),
            labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
        )
    }

@Composable
fun NavPatrTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalKindColors provides if (dark) DarkKinds else LightKinds,
        LocalBrutalColors provides if (dark) DarkBrutal else LightBrutal,
    ) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
