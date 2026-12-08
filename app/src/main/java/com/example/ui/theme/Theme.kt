package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val HaiWallLightColorScheme = lightColorScheme(
    primary = HaiWallYellow,
    onPrimary = HaiWallInk,
    primaryContainer = HaiWallYellowContainer,
    onPrimaryContainer = HaiWallInk,
    secondary = HaiWallPink,
    onSecondary = HaiWallInk,
    secondaryContainer = HaiWallPinkContainer,
    onSecondaryContainer = HaiWallInk,
    tertiary = HaiWallBlue,
    onTertiary = HaiWallInk,
    tertiaryContainer = HaiWallBlueContainer,
    onTertiaryContainer = HaiWallInk,
    background = LightBackground,
    onBackground = HaiWallInk,
    surface = LightSurface,
    onSurface = HaiWallInk,
    surfaceVariant = LightSurfaceContainerHigh,
    onSurfaceVariant = HaiWallInkSoft,
    surfaceContainerLowest = LightSurfaceContainerLow,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = LightSurfaceContainerHighest,
    outline = HaiWallInk,
    outlineVariant = LightOutlineVariant,
    inverseSurface = HaiWallInk,
    inverseOnSurface = LightBackground,
    inversePrimary = HaiWallYellowDark,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer,
)

private val ColorDarkPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF3E3A18)

private val HaiWallDarkColorScheme = darkColorScheme(
    primary = HaiWallYellow,
    onPrimary = HaiWallInk,
    primaryContainer = ColorDarkPrimaryContainer,
    onPrimaryContainer = HaiWallYellow,
    secondary = HaiWallPink,
    onSecondary = HaiWallInk,
    secondaryContainer = HaiWallPinkMuted,
    onSecondaryContainer = HaiWallPink,
    tertiary = HaiWallBlue,
    onTertiary = HaiWallInk,
    tertiaryContainer = HaiWallBlueMuted,
    onTertiaryContainer = HaiWallBlue,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainerHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = DarkSurfaceContainerHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    inverseSurface = DarkOnSurface,
    inverseOnSurface = HaiWallInk,
    inversePrimary = HaiWallYellow,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
)

/**
 * HaiWall Material 3 theme matching the website's neo-brutalist identity.
 * Intentionally disables dynamic color so brand colors stay consistent.
 */
@Composable
fun HaiWallTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) HaiWallDarkColorScheme else HaiWallLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = HaiWallTypography,
        shapes = HaiWallShapes,
        content = content,
    )
}
