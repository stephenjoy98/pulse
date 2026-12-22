package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.theme.AppTheme
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.ThemeMode

// The theme itself (colours, type, shapes, motion) lives in app-common's AppTheme, shared by every app by
// @stephenjoy98; this file only feeds it Pulse's own settings.

/** Whether Pulse is dark right now: Settings › Appearance › Theme, with System following the phone. */
@Composable
fun isDarkTheme(): Boolean {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    return when (theme) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

/**
 * Pulse's theme: app-common's [AppTheme] with the "Colours from wallpaper" and "Material expressive" switches.
 */
@Composable
fun PulseTheme(dark: Boolean = isDarkTheme(), content: @Composable () -> Unit) {
    val dynamic by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    AppTheme(dark = dark, dynamicColor = dynamic, expressive = expressive) { content() }
}
