package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.BackButton
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.pulse.R

/**
 * What Pulse counts, what it never keeps, and where it stays. Shown once before anything else ([onDone] closes it; no
 * key is counted before that), and then in Settings and from the Keyboard page ([onBack]).
 */
@Composable
fun HowScreen(onBack: (() -> Unit)?, onDone: (() -> Unit)?) = PageScaffold("How Pulse counts", onBack ?: {}, navIcon = { if (onBack != null) BackButton(onBack) }) { padding ->
    // The button stays above the navigation bar; without it the page goes on behind the bar, like the others.
    val bar = padding.calculateBottomPadding()
    Column(Modifier.padding(top = padding.calculateTopPadding(), bottom = if (onDone != null) bar else 0.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp + if (onDone != null) 0.dp else bar)) {
            Text(
                "Pulse adds up touches. It can tell how often you pressed E this week, but not what you wrote.",
                Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge,
            )
            SettingsGroup("What it counts") {
                tile { SettingRow(R.drawable.ic_touch_app, "Taps, swipes and where they land", "Added up per small square of the screen, app and hour, also on the keyboard") }
                tile {
                    SettingRow(R.drawable.ic_text_fields, "Keys on the keyboard", "How often each letter, digit and key like Space or Backspace was pressed, added up per day. To know which key is where, " +
                        "Pulse asks your keyboard, as a screen reader would. You can turn this off in Settings, Counting.")
                }
                tile { SettingRow(R.drawable.ic_schedule, "Time in each app", "And how often you open it and unlock the phone") }
                tile { SettingRow(R.drawable.ic_battery_charging_full, "What was on, and when", "When the screen and the charger were on, which app was open and how full the battery was, by the minute, for the graphs in Records") }
                tile {
                    SettingRow(R.drawable.ic_accessibility_new, "Basic mode, if you turn it on", "While Shevery isn't connected, Android's accessibility access tells that you touched the screen and where the " +
                        "button you pressed is. Those places are approximate, and keys aren't counted. What's on the screen isn't kept.")
                }
            }
            SettingsGroup("What it never keeps") {
                tile { SettingRow(R.drawable.ic_block, "The order or time of a tap", "For touches the smallest step is one hour, for keys one day") }
                tile { SettingRow(R.drawable.ic_block, "Words, messages or pictures", "The screen itself is never recorded") }
                tile { SettingRow(R.drawable.ic_block, "Keys on number pads", "PINs, codes and card numbers are mostly typed there. Digits typed on the full keyboard are counted.") }
                tile { SettingRow(R.drawable.ic_block, "The lock screen and password boxes", "Not even counted. A password in a box that doesn't say it's one can't be recognised.") }
            }
            SettingsGroup("Where it stays") {
                tile { SettingRow(R.drawable.ic_shield, "On this phone", "If you sign in, also in a backup only you can read. Key counts, and anything kept by the minute, are left out of it unless you turn them on.") }
            }
        }
        if (onDone != null) Button(tapped(Haptic.CONFIRM, onDone), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).height(52.dp)) { Text("Got it") }
    }
}
