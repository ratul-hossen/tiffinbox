package com.ratulhossen.tiffinbox.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** The current palette's two gradient colors - read via [brandGradient]. */
data class BrandGradient(val start: Color, val end: Color)

val LocalBrandGradient = staticCompositionLocalOf { BrandGradient(BiteDashBrand.gradientStart, BiteDashBrand.gradientEnd) }

/**
 * How strongly the root backdrop's colour blobs show (1 = as designed).
 * BiteDash is a flat white look, so it keeps only a faint warm glow.
 */
val LocalBackdropStrength = staticCompositionLocalOf { 1f }

/** Diagonal brand gradient for buttons, headers and banners. */
@Composable
fun brandGradient(): Brush {
    val g = LocalBrandGradient.current
    return Brush.linearGradient(listOf(g.start, g.end))
}

/*
 * Every colour role is set explicitly. lightColorScheme()/darkColorScheme()
 * fall back to the Material 3 baseline for any role left out, and that
 * baseline is purple/lavender (surfaceContainerHighest #E6E0E9, inversePrimary
 * #D0BCFF, ...). Filled Cards, TextFields, Switch tracks, Chips, menus and
 * snackbars read those roles, which is how purple showed up even on the
 * white theme. Do not drop a role from these two functions.
 */
private fun lightScheme(b: BrandColors, n: Neutrals): ColorScheme = lightColorScheme(
    primary = b.primary,
    onPrimary = Color.White,
    primaryContainer = b.primaryContainer,
    onPrimaryContainer = b.onPrimaryContainer,
    inversePrimary = b.primaryDark,
    secondary = b.secondary,
    onSecondary = Color.White,
    secondaryContainer = n.surfaceVariant,
    onSecondaryContainer = n.onSurface,
    tertiary = b.tertiary,
    onTertiary = Color.White,
    tertiaryContainer = b.primaryContainer,
    onTertiaryContainer = b.onPrimaryContainer,
    background = n.background,
    onBackground = n.onSurface,
    surface = n.surface,
    onSurface = n.onSurface,
    surfaceVariant = n.surfaceVariant,
    onSurfaceVariant = n.onSurfaceMuted,
    surfaceTint = b.primary,
    inverseSurface = n.inverseSurface,
    inverseOnSurface = n.inverseOnSurface,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorRedContainer,
    onErrorContainer = Color(0xFF7A0B05),
    outline = n.outline,
    outlineVariant = n.outlineVariant,
    scrim = Color.Black,
    surfaceBright = n.surfaceBright,
    surfaceContainer = n.container,
    surfaceContainerHigh = n.containerHigh,
    surfaceContainerHighest = n.containerHighest,
    surfaceContainerLow = n.containerLow,
    surfaceContainerLowest = n.containerLowest,
    surfaceDim = n.surfaceDim
)

private fun darkScheme(b: BrandColors, n: Neutrals): ColorScheme = darkColorScheme(
    primary = b.primaryDark,
    onPrimary = b.onPrimaryDark,
    primaryContainer = b.onPrimaryContainer,
    onPrimaryContainer = b.primaryContainer,
    inversePrimary = b.primary,
    secondary = b.secondary,
    onSecondary = Color.White,
    secondaryContainer = n.surfaceVariant,
    onSecondaryContainer = n.onSurface,
    tertiary = b.tertiary,
    onTertiary = Color.Black,
    tertiaryContainer = b.onPrimaryContainer,
    onTertiaryContainer = b.primaryContainer,
    background = n.background,
    onBackground = n.onSurface,
    surface = n.surface,
    onSurface = n.onSurface,
    surfaceVariant = n.surfaceVariant,
    onSurfaceVariant = n.onSurfaceMuted,
    surfaceTint = b.primaryDark,
    inverseSurface = n.inverseSurface,
    inverseOnSurface = n.inverseOnSurface,
    error = Color(0xFFFF6961),
    onError = Color.Black,
    errorContainer = Color(0xFF5C0A05),
    onErrorContainer = ErrorRedContainer,
    outline = n.outline,
    outlineVariant = n.outlineVariant,
    scrim = Color.Black,
    surfaceBright = n.surfaceBright,
    surfaceContainer = n.container,
    surfaceContainerHigh = n.containerHigh,
    surfaceContainerHighest = n.containerHighest,
    surfaceContainerLow = n.containerLow,
    surfaceContainerLowest = n.containerLowest,
    surfaceDim = n.surfaceDim
)

internal fun brandFor(palette: ThemePalette): BrandColors = when (palette) {
    ThemePalette.BLACK_RED -> BlackRedBrand
    ThemePalette.SUNSET_ORANGE -> SunsetBrand
    ThemePalette.OCEAN_BLUE -> OceanBrand
    ThemePalette.CLASSIC_GREEN -> GreenBrand
    ThemePalette.BITEDASH -> BiteDashBrand
    ThemePalette.DYNAMIC -> BlackRedBrand
}

internal fun neutralsFor(palette: ThemePalette, dark: Boolean): Neutrals = when (palette) {
    ThemePalette.BITEDASH -> if (dark) BiteDashNeutralsDark else BiteDashNeutralsLight
    else -> if (dark) AppleNeutralsDark else AppleNeutralsLight
}

/** The full colour scheme of a non-dynamic palette (also used by unit tests). */
internal fun schemeFor(palette: ThemePalette, dark: Boolean): ColorScheme {
    val brand = brandFor(palette)
    val neutrals = neutralsFor(palette, dark)
    return if (dark) darkScheme(brand, neutrals) else lightScheme(brand, neutrals)
}

@Composable
fun TiffinBoxTheme(
    palette: ThemePalette = ThemePreferences.current,
    darkTheme: Boolean = when (ThemePreferences.mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    },
    content: @Composable () -> Unit
) {
    val useDynamic = palette == ThemePalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colors: ColorScheme
    val gradient: BrandGradient
    if (useDynamic) {
        val context = LocalContext.current
        val wallpaper = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        // Only the accent roles come from the wallpaper. Its surfaces are tinted
        // with the wallpaper hue (lavender on the stock purple wallpaper), so
        // the neutral roles stay the app's own greys.
        val base = schemeFor(ThemePalette.BLACK_RED, darkTheme)
        colors = base.copy(
            primary = wallpaper.primary,
            onPrimary = wallpaper.onPrimary,
            primaryContainer = wallpaper.primaryContainer,
            onPrimaryContainer = wallpaper.onPrimaryContainer,
            inversePrimary = wallpaper.inversePrimary,
            secondary = wallpaper.secondary,
            onSecondary = wallpaper.onSecondary,
            tertiary = wallpaper.tertiary,
            onTertiary = wallpaper.onTertiary,
            tertiaryContainer = wallpaper.tertiaryContainer,
            onTertiaryContainer = wallpaper.onTertiaryContainer,
            surfaceTint = wallpaper.primary
        )
        gradient = BrandGradient(colors.primary, colors.tertiary)
    } else {
        val brand = brandFor(palette)
        colors = schemeFor(palette, darkTheme)
        gradient = BrandGradient(brand.gradientStart, brand.gradientEnd)
    }
    val backdrop = if (palette == ThemePalette.BITEDASH) 0.3f else 1f
    CompositionLocalProvider(LocalBrandGradient provides gradient, LocalBackdropStrength provides backdrop) {
        MaterialTheme(
            colorScheme = colors,
            typography = TiffinTypography,
            shapes = TiffinShapes,
            content = content
        )
    }
}
