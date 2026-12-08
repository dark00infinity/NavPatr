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

val LocalKindColors = staticCompositionLocalOf<KindColors> { error("NavPatrTheme is missing") }

private val Light =
    lightColorScheme(
        primary = Color(0xFF3730E0),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE4E2FF),
        onPrimaryContainer = Color(0xFF14106B),
        error = Color(0xFFC4162F),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFE3E5),
        onErrorContainer = Color(0xFF5C0511),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF0F0F17),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF0F0F17),
        surfaceVariant = Color(0xFFF1F1F6),
        onSurfaceVariant = Color(0xFF55556A),
        surfaceContainerLow = Color(0xFFF7F7FB),
        outline = Color(0xFF8A8AA0),
        secondaryContainer = Color(0xFF0F0F17),
        onSecondaryContainer = Color(0xFFFFFFFF),
        outlineVariant = Color(0xFFE7E7EF),
    )

private val Dark =
    darkColorScheme(
        primary = Color(0xFFA9A5FF),
        onPrimary = Color(0xFF12106A),
        primaryContainer = Color(0xFF27249B),
        onPrimaryContainer = Color(0xFFE4E2FF),
        error = Color(0xFFFF8A94),
        onError = Color(0xFF52000D),
        errorContainer = Color(0xFF4A1019),
        onErrorContainer = Color(0xFFFFDADD),
        background = Color(0xFF0B0B10),
        onBackground = Color(0xFFF2F2F7),
        surface = Color(0xFF0B0B10),
        onSurface = Color(0xFFF2F2F7),
        surfaceVariant = Color(0xFF1B1B24),
        onSurfaceVariant = Color(0xFFABABBF),
        surfaceContainerLow = Color(0xFF14141C),
        outline = Color(0xFF74748A),
        secondaryContainer = Color(0xFFF2F2F7),
        onSecondaryContainer = Color(0xFF0B0B10),
        outlineVariant = Color(0xFF262631),
    )

private val LightKinds =
    KindColors(
        chat = Color(0xFF3730E0),
        help = Color(0xFFC4162F),
        lost = Color(0xFF8A4B00),
        fix = Color(0xFF00734D),
        plan = Color(0xFF9C2A6B),
        poll = Color(0xFF6D3AB8),
    )
private val DarkKinds =
    KindColors(
        chat = Color(0xFFA9A5FF),
        help = Color(0xFFFF8A94),
        lost = Color(0xFFFFC061),
        fix = Color(0xFF5FE0AD),
        plan = Color(0xFFFF9BC7),
        poll = Color(0xFFD9BAFF),
    )

// System fonts, so Devanagari that people type still renders (Build Spec §2.1).
private val Type =
    Typography().run {
        copy(
            displaySmall = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
            titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
            titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
            bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 25.sp),
            bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
            labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
            labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
        )
    }

@Composable
fun NavPatrTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalKindColors provides if (dark) DarkKinds else LightKinds) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
