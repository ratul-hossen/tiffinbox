package com.ratulhossen.tiffinbox.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * Guards the "no purple anywhere" rule: every fixed palette, light and dark,
 * must set every colour role itself, and none of them may be a purple or
 * lavender hue (the Material 3 baseline that used to leak through).
 */
class ThemePaletteTest {

    private val fixedPalettes = ThemePalette.entries.filter { it != ThemePalette.DYNAMIC }

    private fun ColorScheme.roles(): Map<String, Color> = mapOf(
        "primary" to primary, "onPrimary" to onPrimary,
        "primaryContainer" to primaryContainer, "onPrimaryContainer" to onPrimaryContainer,
        "inversePrimary" to inversePrimary,
        "secondary" to secondary, "onSecondary" to onSecondary,
        "secondaryContainer" to secondaryContainer, "onSecondaryContainer" to onSecondaryContainer,
        "tertiary" to tertiary, "onTertiary" to onTertiary,
        "tertiaryContainer" to tertiaryContainer, "onTertiaryContainer" to onTertiaryContainer,
        "background" to background, "onBackground" to onBackground,
        "surface" to surface, "onSurface" to onSurface,
        "surfaceVariant" to surfaceVariant, "onSurfaceVariant" to onSurfaceVariant,
        "surfaceTint" to surfaceTint,
        "inverseSurface" to inverseSurface, "inverseOnSurface" to inverseOnSurface,
        "error" to error, "onError" to onError,
        "errorContainer" to errorContainer, "onErrorContainer" to onErrorContainer,
        "outline" to outline, "outlineVariant" to outlineVariant, "scrim" to scrim,
        "surfaceBright" to surfaceBright, "surfaceDim" to surfaceDim,
        "surfaceContainer" to surfaceContainer,
        "surfaceContainerHigh" to surfaceContainerHigh,
        "surfaceContainerHighest" to surfaceContainerHighest,
        "surfaceContainerLow" to surfaceContainerLow,
        "surfaceContainerLowest" to surfaceContainerLowest
    )

    /** Hue in degrees and saturation (HSV) of an sRGB colour. */
    private fun hueSat(c: Color): Pair<Float, Float> {
        val r = c.red; val g = c.green; val b = c.blue
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val d = mx - mn
        val sat = if (mx == 0f) 0f else d / mx
        if (d == 0f) return 0f to 0f
        val h = when (mx) {
            r -> 60f * (((g - b) / d) % 6f)
            g -> 60f * (((b - r) / d) + 2f)
            else -> 60f * (((r - g) / d) + 4f)
        }
        return (if (h < 0) h + 360f else h) to sat
    }

    private fun isPurple(c: Color): Boolean {
        val (h, s) = hueSat(c)
        // Violet / purple / magenta-lilac band. Low-saturation greys are ignored,
        // but the M3 lavender greys (e.g. #E6E0E9, s ~ 0.04) are caught by the
        // baseline check below.
        // Near-black text colours (e.g. #111114) carry a hue the eye can't see.
        val brightness = max(c.red, max(c.green, c.blue))
        return brightness > 0.25f && s > 0.12f && h in 235f..330f
    }

    // A few Material 3 baseline values that used to show through.
    private val m3Baseline = setOf(
        Color(0xFF6750A4), Color(0xFFD0BCFF), Color(0xFFE6E0E9), Color(0xFFECE6F0),
        Color(0xFFF3EDF7), Color(0xFFF7F2FA), Color(0xFFFEF7FF), Color(0xFFE8DEF8),
        Color(0xFF625B71), Color(0xFF7D5260), Color(0xFF49454F), Color(0xFFCAC4D0),
        Color(0xFF322F35), Color(0xFF6200EE), Color(0xFFBB86FC), Color(0xFF3700B3)
    )

    @Test
    fun noPaletteHasAPurpleRole() {
        for (palette in fixedPalettes) for (dark in listOf(false, true)) {
            schemeFor(palette, dark).roles().forEach { (role, color) ->
                assertTrue("$palette dark=$dark $role is purple ($color)", !isPurple(color))
                assertTrue("$palette dark=$dark $role is a Material 3 baseline colour ($color)", color !in m3Baseline)
            }
        }
    }

    @Test
    fun biteDashIsSelectableAndOrange() {
        assertTrue(ThemePalette.valueOf("BITEDASH") == ThemePalette.BITEDASH)
        val (hue, sat) = hueSat(schemeFor(ThemePalette.BITEDASH, false).primary)
        assertTrue("BiteDash primary should be orange, hue=$hue", hue in 15f..35f && sat > 0.8f)
        assertTrue(schemeFor(ThemePalette.BITEDASH, false).background == Color.White)
    }

    @Test
    fun freshInstallGetsBiteDashFollowingThePhone() {
        assertTrue(DEFAULT_PALETTE == ThemePalette.BITEDASH)
        assertTrue(ThemePreferences.current == ThemePalette.BITEDASH)
        assertTrue(ThemePreferences.mode == ThemeMode.SYSTEM)
    }
}
