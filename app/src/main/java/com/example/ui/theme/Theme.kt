package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class BuddiesExtendedColors(
    val outgoingBubble: Color,
    val incomingBubble: Color,
    val cardElevated: Color,
    val subtleDivider: Color,
    val secondaryText: Color,
    val isDark: Boolean
)

val LocalBuddiesColors = staticCompositionLocalOf {
    BuddiesExtendedColors(
        outgoingBubble = OutgoingBubbleDark,
        incomingBubble = IncomingBubbleDark,
        cardElevated = DarkCard,
        subtleDivider = DarkDivider,
        secondaryText = DarkTextSecondary,
        isDark = true
    )
}

private val BuddiesDarkScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = SoftEmeraldTint,
    onPrimaryContainer = MintAccent,
    secondary = MintAccent,
    onSecondary = DarkBg,
    secondaryContainer = DarkElevated,
    onSecondaryContainer = DarkTextPrimary,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkCard,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkDivider,
    error = DangerRed,
    onError = Color.White
)

private val BuddiesAmoledScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E291D),
    onPrimaryContainer = MintAccent,
    secondary = MintAccent,
    onSecondary = AmoledBg,
    secondaryContainer = AmoledCard,
    onSecondaryContainer = DarkTextPrimary,
    background = AmoledBg,
    onBackground = DarkTextPrimary,
    surface = AmoledSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = AmoledCard,
    onSurfaceVariant = DarkTextSecondary,
    outline = Color(0xFF1A241F),
    error = DangerRed,
    onError = Color.White
)

private val BuddiesLightScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F4E5),
    onPrimaryContainer = DeepEmerald,
    secondary = DeepEmerald,
    onSecondary = Color.White,
    secondaryContainer = LightCard,
    onSecondaryContainer = LightTextPrimary,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider,
    error = DangerRed,
    onError = Color.White
)

private val BuddiesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BuddiesTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when (themeMode) {
        ThemeMode.AMOLED -> BuddiesAmoledScheme
        ThemeMode.DARK -> BuddiesDarkScheme
        ThemeMode.LIGHT -> BuddiesLightScheme
        ThemeMode.SYSTEM -> if (systemDark) BuddiesDarkScheme else BuddiesLightScheme
    }

    val extended = when {
        themeMode == ThemeMode.AMOLED -> BuddiesExtendedColors(
            outgoingBubble = OutgoingBubbleDark,
            incomingBubble = AmoledCard,
            cardElevated = AmoledCard,
            subtleDivider = Color(0xFF1A241F),
            secondaryText = DarkTextSecondary,
            isDark = true
        )
        useDark -> BuddiesExtendedColors(
            outgoingBubble = OutgoingBubbleDark,
            incomingBubble = IncomingBubbleDark,
            cardElevated = DarkCard,
            subtleDivider = DarkDivider,
            secondaryText = DarkTextSecondary,
            isDark = true
        )
        else -> BuddiesExtendedColors(
            outgoingBubble = OutgoingBubbleLight,
            incomingBubble = IncomingBubbleLight,
            cardElevated = LightCard,
            subtleDivider = LightDivider,
            secondaryText = LightTextSecondary,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalBuddiesColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BuddiesTypography,
            shapes = BuddiesShapes,
            content = content
        )
    }
}
