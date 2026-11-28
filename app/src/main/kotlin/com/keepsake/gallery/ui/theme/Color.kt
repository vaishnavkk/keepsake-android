package com.keepsake.gallery.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light (Off-White Natural Gallery) palette calibrated to DESIGN.md & index.html
val LightSurface = Color(0xFFFAF9F6)
val LightSurfaceGlass = Color(0xF2FAF9F6) // ~95% frosted archival surface
val LightSurfaceLowest = Color(0xFFFFFFFF)
val LightSurfaceLow = Color(0xFFF4F3F0)
val LightSurfaceContainer = Color(0xFFEFEEEB)
val LightSurfaceHigh = Color(0xFFE9E8E5)
val LightSurfaceHighest = Color(0xFFE3E2DF)
val LightOnSurface = Color(0xFF1A1C1A)
val LightOnSurfaceVariant = Color(0xFF444748)
val LightPrimary = Color(0xFF171818)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFF2C2C2C)
val LightSecondary = Color(0xFF7A582F)
val LightGoldAccent = Color(0xFFC49A6C)
val LightSecondaryFixed = Color(0xFFFFDDBA)
val LightOnSecondaryFixed = Color(0xFF2B1700)
val LightOutlineVariant = Color(0xFFC4C7C7)
val LightHairline = Color(0xFFE8E6E1)

// Dark (Matte Dark Exhibition) palette
val DarkSurface = Color(0xFF141414)
val DarkSurfaceGlass = Color(0xF2141414) // ~95% frosted matte dark surface
val DarkSurfaceLowest = Color(0xFF1E1E1E)
val DarkSurfaceLow = Color(0xFF1A1A1A)
val DarkSurfaceContainer = Color(0xFF222222)
val DarkSurfaceHigh = Color(0xFF2A2A2A)
val DarkSurfaceHighest = Color(0xFF333333)
val DarkOnSurface = Color(0xFFEDEDED)
val DarkOnSurfaceVariant = Color(0xFF9A9A9E)
val DarkPrimary = Color(0xFFEDEDED)
val DarkOnPrimary = Color(0xFF141414)
val DarkPrimaryContainer = Color(0xFFEDEDED)
val DarkSecondary = Color(0xFFD4AA7D)
val DarkGoldAccent = Color(0xFFC49A6C)
val DarkSecondaryFixed = Color(0xFF3A2B1C)
val DarkOnSecondaryFixed = Color(0xFFF3D2AE)
val DarkOutlineVariant = Color(0xFF3A3A3C)
val DarkHairline = Color(0xFF2A2A2A)

// Exhibition Lightbox dedicated matte colors
val ExhibitionBlack = Color(0xFF141414)
val ExhibitionCard = Color(0xFF1E1E1E)
val ExhibitionGold = Color(0xFFD4AA7D)

@Immutable
data class KeepsakeColors(
    val isDark: Boolean,
    val surface: Color,
    val surfaceGlass: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val goldAccent: Color,
    val secondaryFixed: Color,
    val onSecondaryFixed: Color,
    val outlineVariant: Color,
    val hairline: Color,
)

val LightKeepsakeColors = KeepsakeColors(
    isDark = false,
    surface = LightSurface,
    surfaceGlass = LightSurfaceGlass,
    surfaceLowest = LightSurfaceLowest,
    surfaceLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceHigh = LightSurfaceHigh,
    surfaceHighest = LightSurfaceHighest,
    onSurface = LightOnSurface,
    onSurfaceVariant = LightOnSurfaceVariant,
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    secondary = LightSecondary,
    goldAccent = LightGoldAccent,
    secondaryFixed = LightSecondaryFixed,
    onSecondaryFixed = LightOnSecondaryFixed,
    outlineVariant = LightOutlineVariant,
    hairline = LightHairline,
)

val DarkKeepsakeColors = KeepsakeColors(
    isDark = true,
    surface = DarkSurface,
    surfaceGlass = DarkSurfaceGlass,
    surfaceLowest = DarkSurfaceLowest,
    surfaceLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceHigh = DarkSurfaceHigh,
    surfaceHighest = DarkSurfaceHighest,
    onSurface = DarkOnSurface,
    onSurfaceVariant = DarkOnSurfaceVariant,
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    secondary = DarkSecondary,
    goldAccent = DarkGoldAccent,
    secondaryFixed = DarkSecondaryFixed,
    onSecondaryFixed = DarkOnSecondaryFixed,
    outlineVariant = DarkOutlineVariant,
    hairline = DarkHairline,
)
