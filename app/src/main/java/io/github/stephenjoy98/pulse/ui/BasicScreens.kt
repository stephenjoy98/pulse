package io.github.stephenjoy98.pulse.ui

import android.content.Intent
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.IndeterminateHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.pulse.data.Prefs
import kotlinx.coroutines.launch

/** Offers Basic mode, once, while Shevery is connected and can turn it on. [onByHand]: that didn't work, so the person has to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicOffer(onDismiss: () -> Unit, onByHand: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var busy by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp)) {
            Text("Keep counting after a restart?", style = MaterialTheme.typography.headlineSmall)
            Text(
                "When your phone restarts, nothing is counted until Shevery is connected again. Basic mode fills that gap by itself.",
                Modifier.padding(top = 4.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Point(R.drawable.ic_touch_app, "Counts touches, with approximate places")
                Point(R.drawable.ic_link, "Stops as soon as Shevery is connected")
                Point(R.drawable.ic_accessibility_new, "Uses Android's accessibility access, which could read the screen. Pulse only looks at where the button you press is.")
            }
            if (busy) IndeterminateHaptics()
            Button(
                tapped {
                    busy = true
                    scope.launch {
                        val worked = Basic.turnOn()
                        if (worked) Prefs.setBasicTried()
                        haptic(if (worked) Haptic.CONFIRM else Haptic.REJECT)
                        sheet.hide()
                        onDismiss()
                        if (!worked) onByHand()
                    }
                },
                Modifier.padding(top = 20.dp).fillMaxWidth().height(52.dp), enabled = !busy,
            ) { Text("Turn on Basic mode") }
            TextButton(tapped { scope.launch { sheet.hide(); onDismiss() } }, Modifier.padding(top = 4.dp).fillMaxWidth().height(48.dp), enabled = !busy) { Text("Not now") }
        }
    }
}

@Composable
private fun Point(@DrawableRes icon: Int, text: String) = Row {
    MaterialIcon(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyMedium)
}

/** How to turn Basic mode on by hand: without Shevery only Android's own settings can. Closes itself once it's on. */
@Composable
fun BasicSetupScreen(onBack: () -> Unit) = SettingsPage("Set up Basic mode", onBack) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val on by Basic.on.collectAsStateWithLifecycle()
    LaunchedEffect(on) {
        if (on) {
            Prefs.setBasicTried()
            // Without Shevery there was no way to start counting before; that's what it was turned on for.
            Connection.setCounting(true)
            haptic(Haptic.CONFIRM)
            onBack()
        }
    }
    Text(
        "For a phone without Shevery, or when it isn't connected yet. You do this once.",
        Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SettingsGroup(null) {
        tile { SetupStep(1, "Open Android's accessibility settings", "Choose Pulse, often under Downloaded apps, then turn it on") }
        tile { SetupStep(2, "Does Android say it's restricted?", "Open Pulse's app info, tap the three dots, then Allow restricted settings. Come back to step 1.") }
    }
    Button(
        tapped { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(52.dp),
    ) { Text("Open accessibility settings") }
    SettingsGroup("What Pulse does with it") {
        tile { SettingRow(R.drawable.ic_check_circle, "Looks at which button you press", "Only its place and which app it's in") }
        tile { SettingRow(R.drawable.ic_block, "Never keeps text or pictures", "Nothing you read, write or see on the screen") }
        tile { SettingRow(R.drawable.ic_block, "Leaves out passwords", "And the lock screen, as always") }
    }
}

@Composable
private fun SetupStep(number: Int, title: String, text: String) = Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(28.dp).background(c.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
        Text("$number", style = MaterialTheme.typography.labelLarge, color = c.onSecondaryContainer)
    }
    Column(Modifier.padding(start = 16.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
    }
}
