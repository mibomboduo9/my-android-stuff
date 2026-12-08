package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PlazaBlitzColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = SlateBackdrop,
    primaryContainer = ElectricCyanDark,
    onPrimaryContainer = TextPrimary,
    secondary = AmberAlert,
    onSecondary = SlateBackdrop,
    secondaryContainer = SlateSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldReady,
    onTertiary = SlateBackdrop,
    error = CrimsonBlood,
    onError = TextPrimary,
    errorContainer = CrimsonDeep,
    onErrorContainer = TextPrimary,
    background = SlateBackdrop,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = SlateSurfaceBorder
)

@Composable
fun PlazaBlitzTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PlazaBlitzColorScheme,
        typography = AppTypography,
        content = content
    )
}
