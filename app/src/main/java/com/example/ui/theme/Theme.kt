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

enum class ReaderThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    SEPIA,
}

@Immutable
data class JyExtendedColors(
    val sentenceHighlight: Color,
    val accentBar: Color,
    val wordSelectedBg: Color,
    val wordSelectedText: Color,
    val borderSubtle: Color,
    val playerSurface: Color,
    val isDark: Boolean,
)

val LocalJyColors = staticCompositionLocalOf {
    JyExtendedColors(
        sentenceHighlight = SunYellowSoft,
        accentBar = InkBlack,
        wordSelectedBg = InkBlack,
        wordSelectedText = SunYellow,
        borderSubtle = SkyBlueBorder,
        playerSurface = CardWhite,
        isDark = false,
    )
}

private val JyLightColorScheme = lightColorScheme(
    primary = SkyBlueDeep,
    onPrimary = Color.White,
    primaryContainer = SunYellow,
    onPrimaryContainer = InkBlack,
    secondary = SkyBlue,
    onSecondary = InkBlack,
    secondaryContainer = SkyBlueLight,
    onSecondaryContainer = InkBlack,
    tertiary = SunYellowMuted,
    onTertiary = InkBlack,
    background = SkyBlueLight,
    onBackground = InkBlack,
    surface = CardWhite,
    onSurface = InkBlack,
    surfaceVariant = Color(0xFFDFF1FC),
    onSurfaceVariant = SlateMuted,
    outline = SkyBlueBorder,
    error = DangerRed,
    onError = Color.White,
)

private val JyDarkColorScheme = darkColorScheme(
    primary = SunYellow,
    onPrimary = InkBlack,
    primaryContainer = SunYellow,
    onPrimaryContainer = InkBlack,
    secondary = SkyBlue,
    onSecondary = InkBlack,
    secondaryContainer = Color(0xFF132F42),
    onSecondaryContainer = Color(0xFFBEE9FD),
    tertiary = SunYellowMuted,
    onTertiary = InkBlack,
    background = DarkBg,
    onBackground = DarkText,
    surface = DarkCard,
    onSurface = DarkText,
    surfaceVariant = Color(0xFF232329),
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    error = DangerRed,
    onError = Color.White,
)

private val JySepiaColorScheme = lightColorScheme(
    primary = Color(0xFF8C5A1E),
    onPrimary = Color.White,
    primaryContainer = SunYellow,
    onPrimaryContainer = InkBlack,
    secondary = SkyBlueDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBE0C9),
    onSecondaryContainer = SepiaInk,
    tertiary = SunYellowMuted,
    onTertiary = InkBlack,
    background = SepiaBg,
    onBackground = SepiaInk,
    surface = SepiaCard,
    onSurface = SepiaInk,
    surfaceVariant = Color(0xFFEDE2CE),
    onSurfaceVariant = SepiaMuted,
    outline = SepiaBorder,
    error = DangerRed,
    onError = Color.White,
)

private val JyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun JyStoryTheme(
    themeMode: ReaderThemeMode = ReaderThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ReaderThemeMode.DARK -> true
        ReaderThemeMode.LIGHT, ReaderThemeMode.SEPIA -> false
        ReaderThemeMode.SYSTEM -> systemDark
    }

    val colorScheme = when {
        themeMode == ReaderThemeMode.SEPIA -> JySepiaColorScheme
        useDark -> JyDarkColorScheme
        else -> JyLightColorScheme
    }

    val extended = when {
        themeMode == ReaderThemeMode.SEPIA -> JyExtendedColors(
            sentenceHighlight = SepiaHighlight,
            accentBar = SepiaInk,
            wordSelectedBg = SepiaInk,
            wordSelectedText = SunYellow,
            borderSubtle = SepiaBorder,
            playerSurface = SepiaCard,
            isDark = false,
        )
        useDark -> JyExtendedColors(
            sentenceHighlight = DarkHighlight,
            accentBar = SunYellow,
            wordSelectedBg = SunYellow,
            wordSelectedText = InkBlack,
            borderSubtle = DarkBorder,
            playerSurface = DarkCard,
            isDark = true,
        )
        else -> JyExtendedColors(
            sentenceHighlight = SunYellowSoft,
            accentBar = InkBlack,
            wordSelectedBg = InkBlack,
            wordSelectedText = SunYellow,
            borderSubtle = SkyBlueBorder,
            playerSurface = CardWhite,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalJyColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = JyShapes,
            content = content,
        )
    }
}
