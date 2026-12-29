package com.pingback.core.designsystem.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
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
import androidx.core.view.WindowCompat
import com.pingback.core.designsystem.components.LocalPingBackBackdrop
import com.pingback.core.designsystem.components.PingBackBackdropConfig
import com.pingback.core.model.BackgroundPatternStyle
import com.pingback.core.model.PatternIntensity
import com.pingback.core.model.ThemeMode

@Immutable
data class PingBackExtendedColors(
    val surfaceSubtle: Color,
    val border: Color,
    val iconTileBackground: Color,
    val highlightCardBackground: Color,
    val highlightIconBackground: Color,
    val switchUncheckedThumb: Color,
    val switchUncheckedTrack: Color,
    val switchCheckedThumb: Color,
    val switchCheckedTrack: Color,
    val navBarBackground: Color,
    val navPillBackground: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val isDark: Boolean,
)

private val LightExtendedColors = PingBackExtendedColors(
    surfaceSubtle = PingBackPalette.LightSurfaceSubtle,
    border = PingBackPalette.LightOutline,
    iconTileBackground = PingBackPalette.LightSurfaceSubtle,
    highlightCardBackground = PingBackPalette.LightPrimaryContainer,
    highlightIconBackground = PingBackPalette.LightSurface,
    switchUncheckedThumb = PingBackPalette.LightSwitchUncheckedThumb,
    switchUncheckedTrack = PingBackPalette.LightSwitchUncheckedTrack,
    switchCheckedThumb = PingBackPalette.LightOnPrimary,
    switchCheckedTrack = PingBackPalette.LightPrimary,
    navBarBackground = PingBackPalette.LightSurface,
    navPillBackground = PingBackPalette.LightPrimaryContainer,
    warningContainer = PingBackPalette.LightWarningContainer,
    onWarningContainer = PingBackPalette.LightOnWarningContainer,
    isDark = false,
)

private val DarkExtendedColors = PingBackExtendedColors(
    surfaceSubtle = PingBackPalette.DarkSurfaceSubtle,
    border = PingBackPalette.DarkOutline,
    iconTileBackground = PingBackPalette.DarkSurfaceSubtle,
    highlightCardBackground = PingBackPalette.DarkPrimaryContainer,
    highlightIconBackground = PingBackPalette.DarkSurface,
    switchUncheckedThumb = PingBackPalette.DarkSwitchUncheckedThumb,
    switchUncheckedTrack = PingBackPalette.DarkSwitchUncheckedTrack,
    switchCheckedThumb = PingBackPalette.DarkOnPrimary,
    switchCheckedTrack = PingBackPalette.DarkPrimary,
    navBarBackground = PingBackPalette.DarkSurface,
    navPillBackground = PingBackPalette.DarkPrimaryContainer,
    warningContainer = PingBackPalette.DarkWarningContainer,
    onWarningContainer = PingBackPalette.DarkOnWarningContainer,
    isDark = true,
)

private val LightColorScheme = lightColorScheme(
    primary = PingBackPalette.LightPrimary,
    onPrimary = PingBackPalette.LightOnPrimary,
    primaryContainer = PingBackPalette.LightPrimaryContainer,
    onPrimaryContainer = PingBackPalette.LightOnPrimaryContainer,
    secondary = PingBackPalette.LightPrimary,
    onSecondary = PingBackPalette.LightOnPrimary,
    secondaryContainer = PingBackPalette.LightSurfaceSubtle,
    onSecondaryContainer = PingBackPalette.LightOnBackground,
    background = PingBackPalette.LightBackground,
    onBackground = PingBackPalette.LightOnBackground,
    surface = PingBackPalette.LightSurface,
    onSurface = PingBackPalette.LightOnBackground,
    surfaceVariant = PingBackPalette.LightSurfaceSubtle,
    onSurfaceVariant = PingBackPalette.LightOnSurfaceVariant,
    outline = PingBackPalette.LightOutline,
    outlineVariant = PingBackPalette.LightOutline,
    error = PingBackPalette.LightError,
    onError = Color.White,
    errorContainer = PingBackPalette.LightErrorContainer,
    onErrorContainer = PingBackPalette.LightOnErrorContainer,
)

private val DarkColorScheme = darkColorScheme(
    primary = PingBackPalette.DarkPrimary,
    onPrimary = PingBackPalette.DarkOnPrimary,
    primaryContainer = PingBackPalette.DarkPrimaryContainer,
    onPrimaryContainer = PingBackPalette.DarkOnPrimaryContainer,
    secondary = PingBackPalette.DarkPrimary,
    onSecondary = PingBackPalette.DarkOnPrimary,
    secondaryContainer = PingBackPalette.DarkSurfaceSubtle,
    onSecondaryContainer = PingBackPalette.DarkOnBackground,
    background = PingBackPalette.DarkBackground,
    onBackground = PingBackPalette.DarkOnBackground,
    surface = PingBackPalette.DarkSurface,
    onSurface = PingBackPalette.DarkOnBackground,
    surfaceVariant = PingBackPalette.DarkSurfaceSubtle,
    onSurfaceVariant = PingBackPalette.DarkOnSurfaceVariant,
    outline = PingBackPalette.DarkOutline,
    outlineVariant = PingBackPalette.DarkOutline,
    error = PingBackPalette.DarkError,
    onError = Color(0xFF601410),
    errorContainer = PingBackPalette.DarkErrorContainer,
    onErrorContainer = PingBackPalette.DarkOnErrorContainer,
)

val LocalPingBackColors = staticCompositionLocalOf { LightExtendedColors }

object PingBackTheme {
    val colors: PingBackExtendedColors
        @Composable get() = LocalPingBackColors.current
}

@Composable
fun PingBackTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    patternStyle: BackgroundPatternStyle = BackgroundPatternStyle.HARMONIC,
    patternIntensity: PatternIntensity = PatternIntensity.BALANCED,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors
    val backdropConfig = PingBackBackdropConfig(style = patternStyle, intensity = patternIntensity)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.Transparent.toArgb()
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.Transparent.toArgb()
        }
    }

    CompositionLocalProvider(
        LocalPingBackColors provides extendedColors,
        LocalPingBackBackdrop provides backdropConfig,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PingBackTypography,
            shapes = PingBackShapes,
            content = content,
        )
    }
}
