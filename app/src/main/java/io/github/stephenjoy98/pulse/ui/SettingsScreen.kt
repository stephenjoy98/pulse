package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.localization.LocalizationTiles
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.dockInset
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.settings.*
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.FirebaseGate
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.ThemeMode
import kotlinx.coroutines.launch

/** Settings: a short list of sections, each with a page of its own. app-common's [SettingsTree] decides their order. */
@Composable
fun SettingsScreen(connection: Connection.State, counting: Boolean, basic: Boolean, corner: @Composable () -> Unit, open: (Page) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    val user by Account.user.collectAsStateWithLifecycle()
    PageScaffold("Settings", onBack = {}, snackbar = snackbar, navIcon = {}, actions = corner) { padding ->
        SettingsTree(
            "Pulse", BuildConfig.VERSION_NAME, updateStatus(), updateWaiting(),
            onLook = { open(Page.LOOK) }, onUpdates = { open(Page.UPDATES) }, onAbout = { open(Page.ABOUT) },
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset()),
            account = {
                user?.let { u -> SignedInRow(u.displayName, u.email, u.photoUrl?.toString(), "Backup, devices") { open(Page.ACCOUNT) } }
                    ?: PulseSignInRow(snackbar) { open(Page.ACCOUNT) }
            },
            onLocalization = { open(Page.LOCALIZATION) },
        ) {
            group {
                section(R.drawable.ic_touch_app, "Counting", "${CountingState.of(connection, counting, basic).label} · touches, screen time") { open(Page.COUNTING) }
                section(R.drawable.ic_lock, "Privacy", "What's counted, left out and kept") { open(Page.PRIVACY) }
            }
        }
    }
}

/** Signing in, from Settings or from Backup. */
@Composable
fun PulseSignInRow(snackbar: SnackbarHostState, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    SignInRow(remember { FirebaseGate.isConfigured(context) }, "To back up, and see your other devices", snackbar, { Account.signIn(it) }, onSignedIn)
}

/** A page inside Settings: a title, a back arrow and tiles that scroll. */
@Composable
fun SettingsPage(title: String, onBack: () -> Unit, snackbar: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit) =
    PageScaffold(title, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).navigationBarsPadding().padding(bottom = 24.dp), content = content)
    }

@Composable
fun LookScreen(onBack: () -> Unit) = SettingsPage("Look and feel", onBack) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val wallpaper by Prefs.dynamicColor.collectAsStateWithLifecycle()
    val expressive by Prefs.expressive.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        lookTiles(
            ThemeOption.valueOf(theme.name), { Prefs.setTheme(ThemeMode.valueOf(it.name)) },
            wallpaper, Prefs::setDynamicColor, expressive, Prefs::setExpressive,
        )
    }
}

/** How dates are written, and whether my other apps on this phone have the same. All of it is app-common's. */
@Composable
fun LocalizationScreen(onBack: () -> Unit) = SettingsPage("Localization", onBack) { LocalizationTiles("Pulse") }

@Composable
fun CountingScreen(connection: Connection.State, counting: Boolean, basic: Boolean, usageAllowed: Boolean, onUsage: () -> Unit, onBasicByHand: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val basicOn by Basic.on.collectAsStateWithLifecycle()
    val basicTried by Prefs.basicTried.collectAsStateWithLifecycle()
    val ready = connection.step == Connection.Step.READY
    SettingsPage("Counting", onBack) {
        SettingsGroup(null) {
            tile {
                SettingRow(
                    R.drawable.ic_touch_app, "Count touches",
                    when {
                        !counting -> "Off"
                        ready -> "On, also while Pulse is closed"
                        basic -> "On, in Basic mode until Shevery is back"
                        else -> "On, but nothing is counted until the connection is back"
                    },
                    checked = counting, enabled = counting || ready || basicOn,
                    onChecked = { on -> scope.launch { if (!Connection.setCounting(on)) haptic(Haptic.REJECT) } },
                )
            }
            tile(highlight = !basicTried) {
                SettingRow(
                    R.drawable.ic_autorenew, "Basic mode", "Counts after a restart, until Shevery is connected. Places are approximate.", new = !basicTried, checked = basicOn,
                    onChecked = { on ->
                        if (!on) Basic.turnOff()
                        else if (!ready) onBasicByHand()
                        else scope.launch { if (Basic.turnOn()) Prefs.setBasicTried() else { haptic(Haptic.REJECT); onBasicByHand() } }
                    },
                )
            }
            tile {
                SettingRow(
                    R.drawable.ic_schedule, "Screen time and unlocks",
                    if (usageAllowed) "From Android's usage history" else "Tap to allow usage access", onClick = if (usageAllowed) null else onUsage,
                )
            }
            tile {
                val letters by Prefs.countLetters.collectAsStateWithLifecycle()
                SettingRow(
                    R.drawable.ic_text_fields, "Count keys", "How often, never in which order. Not in Basic mode.", checked = letters,
                    onChecked = { Prefs.setCountLetters(it); scope.launch { Connection.sendLetterChoice() } },
                )
            }
        }
        SettingsGroup("If something is wrong") {
            tile {
                SettingRow(R.drawable.ic_content_copy, "Copy report", "How the touch reader is doing, to paste in a message", onClick = {
                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Pulse report", report(context, connection)))
                    haptic(Haptic.CONFIRM)
                })
            }
        }
    }
}

@Composable
fun PrivacyScreen(open: (Page) -> Unit, onBack: () -> Unit) = SettingsPage("Privacy", onBack) {
    val user by Account.user.collectAsStateWithLifecycle()
    SettingsGroup(null) {
        tile { SettingRow(R.drawable.ic_help_outline, "How Pulse counts", "What is kept and what never is", chevron = true, onClick = { open(Page.HOW) }) }
        tile { SettingRow(R.drawable.ic_shield, "Totals only", "Touches are added up per hour, app and small square of the screen, keys per day. Their order and exact time aren't kept.") }
        tile { SettingRow(R.drawable.ic_schedule, "By the minute", "When the screen and the charger were on, which app was open and how full the battery was") }
        tile { SettingRow(R.drawable.ic_accessibility_new, "Basic mode's access", "Only if you turn Basic mode on: where the button you press is, and in which app. What's on the screen isn't kept.") }
        tile { SettingRow(R.drawable.ic_lock, "Always left out", "The lock screen, and typing in password and PIN boxes") }
        tile {
            val left by Prefs.notCounted.collectAsStateWithLifecycle()
            SettingRow(
                R.drawable.ic_visibility_off, "Apps not counted", when (left.size) { 0 -> "None"; 1 -> "1 app"; else -> "${left.size} apps" },
                chevron = true, onClick = { open(Page.NOT_COUNTED) },
            )
        }
        tile { SettingRow(R.drawable.ic_delete, "Delete counts", "A day, an app or everything", chevron = true, onClick = { open(Page.DELETE) }) }
        tile {
            SettingRow(
                R.drawable.ic_storage, "Where counts are kept",
                if (user == null) "Only on this phone. If you sign in, also in a backup that only you can read."
                else "On this phone, and in the backup in your account, which only you can read",
            )
        }
        tile { SettingRow(R.drawable.ic_wifi, "What uses the internet", "Your backup if you sign in, and looking for updates and my other apps on GitHub. No ads or tracking.") }
    }
}
