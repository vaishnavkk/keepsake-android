package com.keepsake.gallery.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalKeepsakeColors = staticCompositionLocalOf { LightKeepsakeColors }

private val KeepsakeLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightSecondaryFixed,
    onSecondaryContainer = LightOnSecondaryFixed,
    background = LightSurface,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceHighest,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceLowest,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutlineVariant,
    outlineVariant = LightHairline,
)

private val KeepsakeDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnPrimary,
    secondaryContainer = DarkSecondaryFixed,
    onSecondaryContainer = DarkOnSecondaryFixed,
    background = DarkSurface,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceHighest,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutlineVariant,
    outlineVariant = DarkHairline,
)

@Composable
fun KeepsakeTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val extendedColors = if (darkTheme) DarkKeepsakeColors else LightKeepsakeColors
    val colorScheme = if (darkTheme) KeepsakeDarkColorScheme else KeepsakeLightColorScheme

    CompositionLocalProvider(LocalKeepsakeColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KeepsakeTypography,
            content = content,
        )
    }
}

object KeepsakeThemeTokens {
    val colors: KeepsakeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKeepsakeColors.current
}
