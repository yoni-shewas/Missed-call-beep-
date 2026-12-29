package com.pingback.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Exact color tokens sampled from Design_inspo Figma PNG exports (Light & Dark).
 * No drop shadows are used; elevation is conveyed strictly through tonal layers
 * and 1dp hairline borders.
 */
object PingBackPalette {
    // Light
    val LightBackground = Color(0xFFF8F8FE)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceSubtle = Color(0xFFEEF0FA)
    val LightPrimary = Color(0xFF3D50B2)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFE1E7FF)
    val LightOnPrimaryContainer = Color(0xFF3D50B2)
    val LightOutline = Color(0xFFDDE1EF)
    val LightOnBackground = Color(0xFF191D32)
    val LightOnSurfaceVariant = Color(0xFF555D75)
    val LightSwitchUncheckedThumb = Color(0xFF555D75)
    val LightSwitchUncheckedTrack = Color(0xFFEEF0FA)
    val LightWarningContainer = Color(0xFFFFF4DC)
    val LightOnWarningContainer = Color(0xFF7A5200)
    val LightError = Color(0xFFB3261E)
    val LightErrorContainer = Color(0xFFFCE8E6)
    val LightOnErrorContainer = Color(0xFF8C1D18)

    // Dark
    val DarkBackground = Color(0xFF11131B)
    val DarkSurface = Color(0xFF191C27)
    val DarkSurfaceSubtle = Color(0xFF212635)
    val DarkPrimary = Color(0xFFB8C5FF)
    val DarkOnPrimary = Color(0xFF161E48)
    val DarkPrimaryContainer = Color(0xFF2D3450)
    val DarkOnPrimaryContainer = Color(0xFFB8C5FF)
    val DarkOutline = Color(0xFF33384A)
    val DarkOnBackground = Color(0xFFF0F1FA)
    val DarkOnSurfaceVariant = Color(0xFFABB1C6)
    val DarkSwitchUncheckedThumb = Color(0xFFABB1C6)
    val DarkSwitchUncheckedTrack = Color(0xFF212635)
    val DarkWarningContainer = Color(0xFF362B16)
    val DarkOnWarningContainer = Color(0xFFF5CA72)
    val DarkError = Color(0xFFF2B8B5)
    val DarkErrorContainer = Color(0xFF422121)
    val DarkOnErrorContainer = Color(0xFFF6C6C3)
}
