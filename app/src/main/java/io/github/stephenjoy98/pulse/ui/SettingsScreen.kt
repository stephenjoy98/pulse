package io.github.stephenjoy98.pulse.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseUser
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.IndeterminateHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.haptics.vibrationTile
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.theme.dynamicColorSupported
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.FirebaseGate
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.ThemeMode
import kotlinx.coroutines.launch

/** Room between groups that have no heading. */
private val GROUP_GAP = 14.dp

/**
 * Settings: one short list of sections, each with a page of its own (the owner's order: the account first with all that
 * belongs to it, look and feel second, the rest in the middle, updates and About last).
 */
@Composable
fun SettingsScreen(connection: Connection.State, counting: Boolean, corner: @Composable () -> Unit, open: (Page) -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    val user by Account.user.collectAsStateWithLifecycle()
    PageScaffold("Settings", onBack = {}, snackbar = snackbar, navIcon = {}, actions = corner) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset())) {
            SettingsGroup(null) {
                tile { user?.let { u -> AccountRow(u) { open(Page.ACCOUNT) } } ?: SignInRow(snackbar) { open(Page.ACCOUNT) } }
            }
            Spacer(Modifier.height(GROUP_GAP))
            SettingsGroup(null) {
                tile { SettingRow(R.drawable.ic_palette, "Look and feel", "Theme, colours, vibration", chevron = true, onClick = { open(Page.LOOK) }) }
            }
            Spacer(Modifier.height(GROUP_GAP))
            SettingsGroup(null) {
                tile {
                    SettingRow(
                        R.drawable.ic_touch_app, "Counting", "${CountingState.of(connection, counting).label} · touches, screen time",
                        chevron = true, onClick = { open(Page.COUNTING) },
                    )
                }
                tile { SettingRow(R.drawable.ic_lock, "Privacy", "What's counted, left out and kept", chevron = true, onClick = { open(Page.PRIVACY) }) }
            }
            Spacer(Modifier.height(GROUP_GAP))
            SettingsGroup(null) {
                tile {
                    SettingRow(R.drawable.ic_system_update, "Updates", "Version ${BuildConfig.VERSION_NAME} · ${updateStatus().replaceFirstChar(Char::lowercase)}",
                        chevron = true, dot = updateWaiting(), onClick = { open(Page.UPDATES) })
                }
                tile { SettingRow(R.drawable.ic_info, "About Pulse", "Features, changelog, more apps", chevron = true, onClick = { open(Page.ABOUT) }) }
            }
        }
    }
}

/** A row like [SettingRow] with a round picture; the name and icons line up with the rows below. */
@Composable
private fun PictureRow(picture: @Composable () -> Unit, title: String, subtitle: String, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = tapped(onClick = onClick)) else Modifier)
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onClick != null) MaterialIcon(R.drawable.ic_chevron_right, null, Modifier.size(20.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountRow(user: FirebaseUser, onClick: () -> Unit) =
    PictureRow({ AccountPicture(user, 44.dp) }, accountName(user), "Backup, devices", onClick)

fun accountName(user: FirebaseUser): String = user.displayName?.ifBlank { null } ?: user.email ?: "Your account"

/** The account's picture, or its first letter. */
@Composable
fun AccountPicture(user: FirebaseUser, size: Dp) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, user.uid) { value = Account.picture(context, user)?.asImageBitmap() }
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(size).clip(CircleShape).background(c.secondaryContainer), contentAlignment = Alignment.Center) {
        picture?.let { Image(it, null, Modifier.fillMaxSize()) } ?: Text(
            accountName(user).take(1).uppercase(), color = c.onSecondaryContainer,
            style = if (size > 60.dp) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun SignInRow(snackbar: SnackbarHostState, onSignedIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    var busy by remember { mutableStateOf(false) }
    val possible = remember { FirebaseGate.isConfigured(context) }
    val c = MaterialTheme.colorScheme
    if (busy) IndeterminateHaptics()
    PictureRow(
        {
            Box(Modifier.size(44.dp).background(c.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) else MaterialIcon(R.drawable.ic_person, null, tint = c.onSecondaryContainer)
            }
        },
        if (possible) "Sign in with Google" else "No backup in this build",
        if (possible) "To back up, and see your other devices" else "It was built without the Firebase project",
        if (!possible || busy) null else ({
            busy = true
            scope.launch {
                try {
                    Account.signIn(context as Activity)
                    haptic(Haptic.CONFIRM)
                    onSignedIn()
                } catch (e: GetCredentialCancellationException) {
                    // Closed by the person: nothing to say.
                } catch (e: Exception) {
                    haptic(Haptic.REJECT)
                    snackbar.showSnackbar("Couldn't sign in: ${e.message ?: e.javaClass.simpleName}")
                } finally {
                    busy = false
                }
            }
        }),
    )
}

/** A page inside Settings: a title, a back arrow and tiles that scroll. */
@Composable
fun SettingsPage(title: String, onBack: () -> Unit, snackbar: SnackbarHostState? = null, content: @Composable ColumnScope.() -> Unit) =
    PageScaffold(title, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).navigationBarsPadding().padding(bottom = 24.dp), content = content)
    }

@Composable
fun LookScreen(onBack: () -> Unit) = SettingsPage("Look and feel", onBack) {
    SettingsGroup(null) {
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
}

@Composable
private fun ThemeChoice() {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    Column(Modifier.padding(16.dp)) {
        Text("Theme", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 12.dp))
        ConnectedButtonGroup(listOf("Light", "Dark", "System"), theme.ordinal, { Prefs.setTheme(ThemeMode.entries[it]) })
    }
}

@Composable
fun CountingScreen(connection: Connection.State, counting: Boolean, usageAllowed: Boolean, onUsage: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    SettingsPage("Counting", onBack) {
        SettingsGroup(null) {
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
            tile {
                val letters by Prefs.countLetters.collectAsStateWithLifecycle()
                SettingRow(
                    R.drawable.ic_text_fields, "Count letters", "How often, never in which order", checked = letters,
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
        tile { SettingRow(R.drawable.ic_shield, "Totals only", "Touches are added up per hour, app and small square of the screen, letters per day. Their order and exact time aren't kept.") }
        tile { SettingRow(R.drawable.ic_schedule, "Screen and charger", "When they went on and off is kept by the minute") }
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
