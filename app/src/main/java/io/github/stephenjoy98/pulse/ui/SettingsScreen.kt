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
import io.github.stephenjoy98.common.settings.SettingsGroupScope
import io.github.stephenjoy98.common.theme.dynamicColorSupported
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.ThemeMode
import kotlinx.coroutines.launch

/** What's counted, what's never kept, and how Pulse looks. */
@Composable
fun SettingsScreen(connection: Connection.State, counting: Boolean, usageAllowed: Boolean, onUsage: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    PageScaffold("Settings", onBack) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 32.dp)) {
            SettingsGroup("Counting") {
                connectionTiles(connection, counting)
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
            SettingsGroup("Look") {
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
            }
            SettingsGroup("Feel") { vibrationTile() }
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

/** The switch for counting, and what stands in its way, if anything. On Today until it's all set, and in Settings. */
fun SettingsGroupScope.connectionTiles(state: Connection.State, counting: Boolean) {
    if (state.step == Connection.Step.READY || counting) tile {
        val scope = rememberCoroutineScope()
        val haptic = rememberHaptic()
        SettingRow(
            R.drawable.ic_touch_app, "Count touches",
            when {
                state.step != Connection.Step.READY -> "Waiting for the connection"
                counting -> "On, also while Pulse is closed"
                else -> "Off"
            },
            checked = counting,
            onChecked = { on -> scope.launch { if (!Connection.setCounting(on)) haptic(Haptic.REJECT) } },
        )
    }
    tile {
        val context = LocalContext.current
        when (state.step) {
            Connection.Step.NO_SERVER -> {
                val open = SERVERS.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
                SettingRow(
                    R.drawable.ic_link_off, "Shevery isn't connected",
                    if (open != null) "Tap to open it and check that it's running, then come back" else "Install Shevery (or Shizuku) and start it",
                    onClick = open?.let { { context.startActivity(it) } },
                )
            }
            Connection.Step.NO_PERMISSION -> SettingRow(
                R.drawable.ic_shield, "Allow Pulse to use Shevery",
                if (state.denied) "Not allowed. If tapping doesn't ask again, allow Pulse in Shevery's app list" else "Tap, then choose Allow",
                onClick = { Connection.requestPermission() },
            )
            Connection.Step.STARTING -> SettingRow(R.drawable.ic_link, "Starting the touch reader", "This takes a few seconds")
            Connection.Step.FAILED -> SettingRow(
                R.drawable.ic_refresh, "The touch reader didn't start",
                "Tap to try again. If it keeps failing, Copy report in Settings has the reason", onClick = { Connection.retry() },
            )
            Connection.Step.READY -> SettingRow(R.drawable.ic_check_circle, "Connected", "The touch reader is ready")
        }
    }
    val error = state.error
    if (error != null) tile { SettingRow(R.drawable.ic_info, "Something went wrong", error) }
}
