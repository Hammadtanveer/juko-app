package com.juko.app.core.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * Unloop Design System - Strict Dark Mode Only
 */
private val JukoDarkColorScheme = darkColorScheme(
    primary = JukoPrimary,
    onPrimary = JukoOnPrimary,
    primaryContainer = JukoPrimaryContainer,
    onPrimaryContainer = JukoOnPrimaryContainer,
    inversePrimary = JukoInversePrimary,
    secondary = JukoSecondary,
    onSecondary = JukoOnSecondary,
    secondaryContainer = JukoSecondaryContainer,
    onSecondaryContainer = JukoOnSecondaryContainer,
    tertiary = JukoTertiary,
    onTertiary = JukoOnTertiary,
    tertiaryContainer = JukoTertiaryContainer,
    onTertiaryContainer = JukoOnTertiaryContainer,
    error = JukoError,
    onError = JukoOnError,
    errorContainer = JukoErrorContainer,
    onErrorContainer = JukoOnErrorContainer,
    surface = JukoSurface,
    onSurface = JukoOnSurface,
    surfaceDim = JukoSurfaceDim,
    surfaceBright = JukoSurfaceBright,
    surfaceContainerLowest = JukoSurfaceContainerLowest,
    surfaceContainerLow = JukoSurfaceContainerLow,
    surfaceContainer = JukoSurfaceContainer,
    surfaceContainerHigh = JukoSurfaceContainerHigh,
    surfaceContainerHighest = JukoSurfaceContainerHighest,
    surfaceVariant = JukoSurfaceVariant,
    onSurfaceVariant = JukoOnSurfaceVariant,
    inverseSurface = JukoInverseSurface,
    inverseOnSurface = JukoInverseOnSurface,
    outline = JukoOutline,
    outlineVariant = JukoOutlineVariant,
    background = JukoBackground,
    onBackground = JukoOnBackground
)

@Composable
fun JukoTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSpacing provides DefaultSpacing) {
        MaterialTheme(
            colorScheme = JukoDarkColorScheme,
            typography = JukoTypography,
            shapes = JukoShapes,
            content = content
        )
    }
}
