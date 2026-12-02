package com.ratulhossen.tiffinbox.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * One accent "brand" per palette, on top of shared Apple-style neutrals
 * (iOS grouped-background greys in light mode, true black + elevated greys
 * in dark mode). [gradientStart]/[gradientEnd] drive every gradient in the
 * app (buttons, Home header, hero banner) via LocalBrandGradient.
 */
data class BrandColors(
    val primary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val primaryDark: Color,
    val onPrimaryDark: Color,
    val secondary: Color,
    val tertiary: Color,
    val gradientStart: Color,
    val gradientEnd: Color
)

val BlackRedBrand = BrandColors(
    primary = Color(0xFFE11D2E),
    primaryContainer = Color(0xFFFFE1E4),
    onPrimaryContainer = Color(0xFF7A0A16),
    primaryDark = Color(0xFFFF4D5E),
    onPrimaryDark = Color(0xFF2A0006),
    secondary = Color(0xFF1C1C1E),
    tertiary = Color(0xFFFF9F0A),
    gradientStart = Color(0xFFFF3B4E),
    gradientEnd = Color(0xFF8E0E1C)
)

val SunsetBrand = BrandColors(
    primary = Color(0xFFF2600C),
    primaryContainer = Color(0xFFFFE6D5),
    onPrimaryContainer = Color(0xFF6B2500),
    primaryDark = Color(0xFFFF8A3D),
    onPrimaryDark = Color(0xFF2E0E00),
    secondary = Color(0xFFD9265B),
    tertiary = Color(0xFFFFB800),
    gradientStart = Color(0xFFFF9500),
    gradientEnd = Color(0xFFFF2D55)
)

val OceanBrand = BrandColors(
    primary = Color(0xFF0A6CFF),
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF002A6B),
    primaryDark = Color(0xFF4D9BFF),
    onPrimaryDark = Color(0xFF001233),
    // Was iOS indigo (0xFF5E5CE6), which read as purple - now a deep navy blue.
    secondary = Color(0xFF0B3C8C),
    tertiary = Color(0xFF30D5C8),
    gradientStart = Color(0xFF32ADE6),
    gradientEnd = Color(0xFF0A4FD6)
)

val GreenBrand = BrandColors(
    primary = Color(0xFF059669),
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    primaryDark = Color(0xFF34D399),
    onPrimaryDark = Color(0xFF022C22),
    secondary = Color(0xFF0E7490),
    tertiary = Color(0xFFF59E0B),
    gradientStart = Color(0xFF34C759),
    gradientEnd = Color(0xFF0E7490)
)

/**
 * BiteDash: the flat, bright-orange-on-white food-delivery look of the
 * "UI/UX Case Study Template - BiteDash" Figma community file. Near-flat
 * gradient (two close oranges), charcoal secondary, warm white neutrals
 * ([BiteDashNeutrals]) instead of the iOS greys.
 */
val BiteDashBrand = BrandColors(
    primary = Color(0xFFF46A0D),
    primaryContainer = Color(0xFFFFEBDC),
    onPrimaryContainer = Color(0xFF6A2A00),
    primaryDark = Color(0xFFFF8A3D),
    onPrimaryDark = Color(0xFF2E1000),
    secondary = Color(0xFF1F1F1F),
    tertiary = Color(0xFFFFA41B),
    gradientStart = Color(0xFFFF7D1F),
    gradientEnd = Color(0xFFF0560A)
)

/**
 * Every neutral colour role of one palette. Filled out completely so no
 * Material 3 baseline colour (its lavender-tinted surfaces and purple
 * inversePrimary) can leak into a card, text field, sheet or dialog.
 */
data class Neutrals(
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val onSurface: Color,
    val onSurfaceMuted: Color,
    val outline: Color,
    val outlineVariant: Color,
    val containerLowest: Color,
    val containerLow: Color,
    val container: Color,
    val containerHigh: Color,
    val containerHighest: Color,
    val surfaceDim: Color,
    val surfaceBright: Color,
    val inverseSurface: Color,
    val inverseOnSurface: Color
)

// Apple-style neutrals shared by every palette.
val NeutralBackground = Color(0xFFF2F2F7)
val NeutralSurface = Color(0xFFFFFFFF)
val NeutralSurfaceVariant = Color(0xFFE9E9EF)
val NeutralOnSurface = Color(0xFF111114)
val NeutralOnSurfaceMuted = Color(0xFF6C6C72)
val NeutralOutline = Color(0xFFD8D8DE)

val NeutralBackgroundDark = Color(0xFF000000)
val NeutralSurfaceDark = Color(0xFF1C1C1E)
val NeutralSurfaceVariantDark = Color(0xFF2C2C2E)
val NeutralOnSurfaceDark = Color(0xFFF5F5F7)
val NeutralOnSurfaceMutedDark = Color(0xFFA1A1A8)
val NeutralOutlineDark = Color(0xFF3A3A3C)

val AppleNeutralsLight = Neutrals(
    background = NeutralBackground,
    surface = NeutralSurface,
    surfaceVariant = NeutralSurfaceVariant,
    onSurface = NeutralOnSurface,
    onSurfaceMuted = NeutralOnSurfaceMuted,
    outline = NeutralOutline,
    outlineVariant = NeutralOutline,
    containerLowest = Color.White,
    containerLow = NeutralSurface,
    container = NeutralSurface,
    containerHigh = NeutralSurface,
    containerHighest = NeutralSurfaceVariant,
    surfaceDim = Color(0xFFDCDCE1),
    surfaceBright = Color.White,
    inverseSurface = Color(0xFF2C2C2E),
    inverseOnSurface = Color(0xFFF5F5F7)
)

val AppleNeutralsDark = Neutrals(
    background = NeutralBackgroundDark,
    surface = NeutralSurfaceDark,
    surfaceVariant = NeutralSurfaceVariantDark,
    onSurface = NeutralOnSurfaceDark,
    onSurfaceMuted = NeutralOnSurfaceMutedDark,
    outline = NeutralOutlineDark,
    outlineVariant = NeutralOutlineDark,
    containerLowest = Color.Black,
    containerLow = NeutralSurfaceDark,
    container = NeutralSurfaceDark,
    containerHigh = NeutralSurfaceVariantDark,
    containerHighest = Color(0xFF3A3A3C),
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF3A3A3C),
    inverseSurface = Color(0xFFF5F5F7),
    inverseOnSurface = Color(0xFF1C1C1E)
)

// BiteDash: pure white page, warm off-white fills, soft warm-grey hairlines.
val BiteDashNeutralsLight = Neutrals(
    background = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF6F4F2),
    onSurface = Color(0xFF1F1F1F),
    onSurfaceMuted = Color(0xFF75706B),
    outline = Color(0xFFE6E1DC),
    outlineVariant = Color(0xFFEFEBE7),
    containerLowest = Color.White,
    containerLow = Color(0xFFFCFBFA),
    container = Color(0xFFFAF8F6),
    containerHigh = Color(0xFFF6F4F2),
    containerHighest = Color(0xFFF0EDEA),
    surfaceDim = Color(0xFFE8E4E0),
    surfaceBright = Color.White,
    inverseSurface = Color(0xFF1F1F1F),
    inverseOnSurface = Color(0xFFFAF8F6)
)

val BiteDashNeutralsDark = Neutrals(
    background = Color(0xFF121110),
    surface = Color(0xFF1C1A19),
    surfaceVariant = Color(0xFF2A2725),
    onSurface = Color(0xFFF6F3F0),
    onSurfaceMuted = Color(0xFFB0AAA4),
    outline = Color(0xFF3B3734),
    outlineVariant = Color(0xFF2F2C2A),
    containerLowest = Color(0xFF0D0C0B),
    containerLow = Color(0xFF181615),
    container = Color(0xFF1C1A19),
    containerHigh = Color(0xFF242220),
    containerHighest = Color(0xFF2E2B29),
    surfaceDim = Color(0xFF121110),
    surfaceBright = Color(0xFF363230),
    inverseSurface = Color(0xFFF6F3F0),
    inverseOnSurface = Color(0xFF1C1A19)
)

val ErrorRed = Color(0xFFFF3B30)
val ErrorRedContainer = Color(0xFFFFE2E0)

// Rating stars / success states, independent of palette.
val StarAmber = Color(0xFFFFB300)
val SuccessGreen = Color(0xFF34C759)
