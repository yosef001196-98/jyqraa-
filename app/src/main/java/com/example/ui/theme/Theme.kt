package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/**
 * How the app picks its colours.
 *
 * SYSTEM follows the phone's light/dark setting, which is what he gets until he chooses otherwise.
 * LIGHT and DARK are the two he picked from renders, and SEPIA is the warm reading theme that was
 * already there.
 */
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
        sentenceHighlight = PaperHighlight,
        accentBar = PaperInk,
        wordSelectedBg = PaperInk,
        wordSelectedText = PaperCard,
        borderSubtle = PaperBorder,
        playerSurface = PaperCard,
        isDark = false,
    )
}

private val JyLightColorScheme = lightColorScheme(
    primary = PaperAccent,
    onPrimary = PaperCard,
    primaryContainer = PaperHighlight,
    onPrimaryContainer = PaperInk,
    secondary = PaperTrack,
    onSecondary = PaperCard,
    secondaryContainer = PaperHighlight,
    onSecondaryContainer = PaperInk,
    tertiary = PaperMuted,
    onTertiary = PaperCard,
    background = PaperPage,
    onBackground = PaperInk,
    surface = PaperCard,
    onSurface = PaperInk,
    surfaceVariant = PaperHighlight,
    onSurfaceVariant = PaperMuted,
    outline = PaperBorder,
    error = DangerRed,
    onError = Color.White,
)

private val JyDarkColorScheme = darkColorScheme(
    primary = NightAccent,
    onPrimary = NightInk,
    primaryContainer = NightHighlight,
    onPrimaryContainer = NightText,
    secondary = NightTrack,
    onSecondary = NightInk,
    secondaryContainer = NightCard,
    onSecondaryContainer = NightText,
    tertiary = NightMuted,
    onTertiary = NightInk,
    background = NightPage,
    onBackground = NightText,
    surface = NightCard,
    onSurface = NightText,
    surfaceVariant = NightHighlight,
    onSurfaceVariant = NightMuted,
    outline = NightBorder,
    error = DangerRed,
    onError = Color.White,
)

private val JySepiaColorScheme = lightColorScheme(
    primary = SepiaAccent,
    onPrimary = Color.White,
    primaryContainer = SepiaHighlight,
    onPrimaryContainer = SepiaInk,
    secondary = SepiaMuted,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBE0C9),
    onSecondaryContainer = SepiaInk,
    tertiary = SepiaMuted,
    onTertiary = SepiaCard,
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

/**
 * The activity behind a composable, so the window itself can be told which theme is showing.
 * With edge-to-edge the strip behind the status and navigation bars is the window's own
 * background, and the bar icons are drawn by the system: both have to follow the theme he picked
 * rather than the phone's setting, or a manual dark choice leaves dark icons on a dark bar.
 */
private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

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
            wordSelectedText = SepiaCard,
            borderSubtle = SepiaBorder,
            playerSurface = SepiaCard,
            isDark = false,
        )
        useDark -> JyExtendedColors(
            sentenceHighlight = NightHighlight,
            accentBar = NightAccent,
            wordSelectedBg = NightAccent,
            wordSelectedText = NightInk,
            borderSubtle = NightBorder,
            playerSurface = NightCard,
            isDark = true,
        )
        else -> JyExtendedColors(
            sentenceHighlight = PaperHighlight,
            accentBar = PaperInk,
            wordSelectedBg = PaperInk,
            wordSelectedText = PaperCard,
            borderSubtle = PaperBorder,
            playerSurface = PaperCard,
            isDark = false,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            window.setBackgroundDrawable(ColorDrawable(colorScheme.background.toArgb()))
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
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
