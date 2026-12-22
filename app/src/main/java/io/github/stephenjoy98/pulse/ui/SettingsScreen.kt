package io.github.stephenjoy98.pulse.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.vibrationTile
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.theme.dynamicColorSupported
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.ThemeMode
import kotlinx.coroutines.launch

/** Look and feel first, what's counted and kept in the middle, the app itself last (the owner's order). */
@Composable
fun SettingsScreen(connection: Connection.State, counting: Boolean, usageAllowed: Boolean, corner: @Composable () -> Unit, onUsage: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    PageScaffold("Settings", onBack = {}, navIcon = {}, actions = corner) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset())) {
            SettingsGroup("Look and feel") {
                tile { ThemeChoice() }
                tile {
                    val on by Prefs.dynamicColor.collectAsStateWithLifecycle()
                    SettingRow(R.drawable.ic_palette, "Colours from wallpaper", if (dynamicColorSupported) null else "Needs Android 12",
                        checked = on && dynamicColorSupported, enabled = dynamicColorSupported, onChecked = Prefs::setDynamicColor)
                }
                tile {
                    val on by Prefs.expressive.collectAsStateWithLifecycle()
                    SettingRow(R.drawable.ic_auto_awesome, "Material expressive", "Rounder shapes and livelier motion", checked = on, onChecked = Prefs::setExpressive)
                }
                vibrationTile()
            }
            SettingsGroup("Counting") {
                tile {
                    SettingRow(
                        R.drawable.ic_touch_app, "Count touches",
                        when {
                            !counting -> "Off"
                            connection.step == Connection.Step.READY -> "On, also while Pulse is closed"
                            else -> "On, but nothing is counted until the connection is back"
                        },
                        checked = counting, enabled = counting || connection.step == Connection.Step.READY,
                        onChecked = { on -> scope.launch { if (!Connection.setCounting(on)) haptic(Haptic.REJECT) } },
                    )
                }
                tile {
                    SettingRow(
                        R.drawable.ic_schedule, "Screen time and unlocks",
                        if (usageAllowed) "From Android's usage history" else "Tap to allow usage access", onClick = if (usageAllowed) null else onUsage,
                    )
                }
            }
            SettingsGroup("Privacy") {
                tile { SettingRow(R.drawable.ic_shield, "Totals only", "Touches are added up per hour, app and small square of the screen. Their order and exact time aren't kept.") }
                tile { SettingRow(R.drawable.ic_lock, "Always left out", "The lock screen, and typing in password and PIN boxes") }
                tile { SettingRow(R.drawable.ic_storage, "Only on this phone", "This version can't use the internet") }
            }
            SettingsGroup("App") {
                tile {
                    SettingRow(R.drawable.ic_content_copy, "Copy report", "How the touch reader is doing, to paste when something is wrong", onClick = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pulse report", report(context, connection)))
                        haptic(Haptic.CONFIRM)
                    })
                }
                tile { SettingRow(R.drawable.ic_info, "Pulse", "Version ${BuildConfig.VERSION_NAME}, a test version") }
            }
        }
    }
}

@Composable
private fun ThemeChoice() {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp)) {
        Text("Theme", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 12.dp))
        ConnectedButtonGroup(listOf("Light", "Dark", "System"), theme.ordinal, { Prefs.setTheme(ThemeMode.entries[it]) })
    }
}
