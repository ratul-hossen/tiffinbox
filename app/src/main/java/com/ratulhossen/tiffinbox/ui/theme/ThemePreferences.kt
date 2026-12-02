package com.ratulhossen.tiffinbox.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * User-selectable color themes (Settings -> Theme). Enum names are what's
 * persisted, so never rename an existing entry - only add new ones.
 */
enum class ThemePalette {
    BLACK_RED,
    SUNSET_ORANGE,
    OCEAN_BLUE,
    CLASSIC_GREEN,
    /** Flat bright orange on white, after the "BiteDash" Figma community template. */
    BITEDASH,
    /** Material You: colors taken from the phone's wallpaper (Android 12+, falls back to BLACK_RED below that). */
    DYNAMIC
}

/** Light / dark appearance, independent of the color palette. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

/**
 * What a fresh install (or anyone who never picked a theme) gets: BiteDash,
 * the white/orange theme, in the phone's own light/dark mode (ThemeMode.SYSTEM).
 * Anyone who already chose a palette keeps their choice - it's saved by name.
 */
val DEFAULT_PALETTE = ThemePalette.BITEDASH

private const val PREFS_NAME = "tiffinbox_prefs"
private const val KEY_PALETTE = "theme_palette"
private const val KEY_MODE = "theme_mode"

/**
 * Persisted via plain SharedPreferences (no new Gradle dependency, unlike
 * DataStore). [current]/[mode] are Compose-observable, so switching them in
 * SettingsScreen recomposes the whole app's theme immediately. [init] must
 * be called once, early (MainActivity.onCreate), before any composable
 * reads them.
 */
object ThemePreferences {

    var current by mutableStateOf(DEFAULT_PALETTE)
        private set

    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        current = prefs.getString(KEY_PALETTE, null)
            ?.let { runCatching { ThemePalette.valueOf(it) }.getOrNull() }
            ?: DEFAULT_PALETTE
        mode = prefs.getString(KEY_MODE, null)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }

    fun setPalette(context: Context, palette: ThemePalette) {
        current = palette
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PALETTE, palette.name)
            .apply()
    }

    fun setMode(context: Context, newMode: ThemeMode) {
        mode = newMode
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, newMode.name)
            .apply()
    }
}
