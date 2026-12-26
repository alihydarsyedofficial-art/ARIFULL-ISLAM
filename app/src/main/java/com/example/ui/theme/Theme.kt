package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.example.model.ThemeMode

private val OledColorScheme = darkColorScheme(
    primary = OledPrimary,
    onPrimary = OledOnPrimary,
    primaryContainer = OledPrimaryContainer,
    onPrimaryContainer = OledOnPrimaryContainer,
    secondary = OledSecondary,
    onSecondary = OledOnSecondary,
    secondaryContainer = OledSecondaryContainer,
    onSecondaryContainer = OledOnSecondaryContainer,
    tertiary = OledSecondary,
    onTertiary = OledOnSecondary,
    tertiaryContainer = OledTertiaryContainer,
    onTertiaryContainer = OledOnTertiaryContainer,
    background = OledBackground,
    onBackground = TextPrimary,
    surface = OledSurface,
    onSurface = TextPrimary,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = OledSurfaceContainerLowest,
    surfaceContainerLow = OledSurfaceContainerLow,
    surfaceContainer = OledSurfaceContainer,
    surfaceContainerHigh = OledSurfaceContainerHigh,
    surfaceContainerHighest = OledSurfaceContainerHighest,
    surfaceTint = Color.Transparent,
    outline = OledOutline,
    outlineVariant = OledOutlineVariant
)

private val AmoledColorScheme = darkColorScheme(
    primary = AmoledPrimary,
    onPrimary = AmoledOnPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = AmoledOnPrimaryContainer,
    secondary = AmoledSecondary,
    onSecondary = AmoledOnSecondary,
    secondaryContainer = AmoledSecondaryContainer,
    onSecondaryContainer = AmoledOnSecondaryContainer,
    tertiary = AmoledSecondary,
    onTertiary = AmoledOnSecondary,
    tertiaryContainer = AmoledTertiaryContainer,
    onTertiaryContainer = AmoledOnTertiaryContainer,
    background = AmoledBackground,
    onBackground = TextPrimary,
    surface = AmoledSurface,
    onSurface = TextPrimary,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    surfaceTint = Color.Transparent,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant
)

private val CinemaColorScheme = darkColorScheme(
    primary = CinemaPrimary,
    onPrimary = CinemaOnPrimary,
    primaryContainer = CinemaPrimaryContainer,
    onPrimaryContainer = CinemaOnPrimaryContainer,
    secondary = CinemaSecondary,
    onSecondary = CinemaOnSecondary,
    secondaryContainer = CinemaSecondaryContainer,
    onSecondaryContainer = CinemaOnSecondaryContainer,
    tertiary = CinemaPrimary,
    onTertiary = CinemaOnPrimary,
    tertiaryContainer = CinemaTertiaryContainer,
    onTertiaryContainer = CinemaOnTertiaryContainer,
    background = CinemaBackground,
    onBackground = TextPrimary,
    surface = CinemaSurface,
    onSurface = TextPrimary,
    surfaceVariant = CinemaSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = CinemaSurfaceContainerLowest,
    surfaceContainerLow = CinemaSurfaceContainerLow,
    surfaceContainer = CinemaSurfaceContainer,
    surfaceContainerHigh = CinemaSurfaceContainerHigh,
    surfaceContainerHighest = CinemaSurfaceContainerHighest,
    surfaceTint = Color.Transparent,
    outline = CinemaOutline,
    outlineVariant = CinemaOutlineVariant
)

@Composable
fun TrickA4ifTubeTheme(
    themeMode: ThemeMode = ThemeMode.OLED,
    accentColorOverride: Color? = null,
    highContrastMode: Boolean = false,
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val finalScheme = remember(themeMode, accentColorOverride, highContrastMode) {
        val baseScheme = when (themeMode) {
            ThemeMode.OLED -> OledColorScheme
            ThemeMode.AMOLED -> AmoledColorScheme
            ThemeMode.CINEMA -> CinemaColorScheme
        }
        val withAccent = if (accentColorOverride != null) {
            baseScheme.copy(
                primary = accentColorOverride,
                primaryContainer = accentColorOverride.copy(alpha = 0.22f),
                onPrimaryContainer = Color.White,
                onPrimary = Color(0xFF0A0A0F)
            )
        } else {
            baseScheme
        }
        if (highContrastMode) {
            withAccent.copy(
                outline = Color.White.copy(alpha = 0.58f),
                outlineVariant = Color.White.copy(alpha = 0.34f),
                onSurface = Color.White,
                onBackground = Color.White,
                onSurfaceVariant = Color(0xFFE4E4E7)
            )
        } else {
            withAccent
        }
    }
    val baseDensity = LocalDensity.current
    val safeFontScale = fontScaleMultiplier.coerceIn(0.9f, 1.25f)
    val scaledDensity = remember(baseDensity.density, baseDensity.fontScale, safeFontScale) {
        Density(
            density = baseDensity.density,
            fontScale = baseDensity.fontScale * safeFontScale
        )
    }

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = AppTypography,
            content = content
        )
    }
}

