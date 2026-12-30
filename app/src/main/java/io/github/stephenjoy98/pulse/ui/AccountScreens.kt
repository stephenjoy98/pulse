package io.github.stephenjoy98.pulse.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.ui.AppTextField
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.AccountPage
import io.github.stephenjoy98.common.settings.BackupPage
import io.github.stephenjoy98.common.settings.BackupSwitch
import io.github.stephenjoy98.common.settings.PhoneStorage
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.StoragePart
import io.github.stephenjoy98.common.settings.rememberBackupWork
import io.github.stephenjoy98.common.settings.section
import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.Backup
import io.github.stephenjoy98.pulse.cloud.SyncWorker
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** "18:02" today, "Sunday, 18:02" this week, "3 Dec" before. */
fun moment(context: Context, time: Long): String {
    val day = Period.dayOf(time)
    val today = LocalDate.now()
    val clock = DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_TIME)
    return when {
        day == today -> clock
        day > today.minusDays(6) -> DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_WEEKDAY) + ", $clock"
        else -> date(context, time)
    }
}

private fun date(context: Context, time: Long): String = DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE)

/** The account: who's signed in, and all that comes with it. app-common's page, the same in every app. */
@Composable
fun AccountScreen(open: (Page) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val work = rememberBackupWork(snackbar)
    val user = Account.user.collectAsStateWithLifecycle().value
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    // Signed out, here or elsewhere.
    LaunchedEffect(user == null) { if (user == null) onBack() }
    LaunchedEffect(Unit) {
        // First time with this account. A reinstalled Pulse goes on from its old backup rather than beside it.
        if (user != null && Backup.isNewHere) {
            val old = runCatching { Backup.restorable() }.getOrDefault(emptyList())
            if (old.any { it.id != Devices.self().id }) open(Page.BACKUP) else SyncWorker.onOpen(context)
        }
    }
    SettingsPage("", onBack, snackbar) {
        if (user != null) AccountPage(
            true, user.displayName, user.email, user.photoUrl?.toString(), last, onBackup = { open(Page.BACKUP) },
            stays = "Counts stay on this phone", onSignOut = { work.start("Signing out…") { Account.signOut(context); null } },
            more = {
                section(R.drawable.ic_devices, "Devices", when (others.size) {
                    0 -> "Only this ${Devices.self().kind.word}"
                    1 -> "This ${Devices.self().kind.word} and 1 other"
                    else -> "This ${Devices.self().kind.word} and ${others.size} others"
                }) { open(Page.DEVICES) }
            },
        )
    }
}

/** Backing up, bringing back, and what's in the backup. app-common's page, the same in every app. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val work = rememberBackupWork(snackbar)
    val scope = rememberCoroutineScope()
    val user by Account.user.collectAsStateWithLifecycle()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val every by Prefs.backupEveryHours.collectAsStateWithLifecycle()
    val wifiOnly by Prefs.backupWifiOnly.collectAsStateWithLifecycle()
    val letters by Prefs.backupLetters.collectAsStateWithLifecycle()
    val times by Prefs.backupTimes.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    val version by Counts.version.collectAsStateWithLifecycle()
    var restorable by remember { mutableStateOf<List<Device>?>(null) }
    var deleting by remember { mutableStateOf(false) }

    class Sizes(val touches: Int, val phone: PhoneStorage, val uploaded: Long)
    val sizes by produceState<Sizes?>(null, version, last) {
        value = withContext(Dispatchers.IO) {
            val counts = Counts.get(context)
            Sizes(counts.touches(0, Long.MAX_VALUE).all, PhoneStorage.measure(context, listOf(StoragePart("Your counts", Counts.bytesOnPhone(context)))), counts.uploadedBytes)
        }
    }
    val backUp = { work.start("Backing up…") { Backup.backUp(context); "Backed up" } }
    val findOld: (Boolean) -> Unit = { asked ->
        work.start("Looking in your backup…") {
            val found = Backup.restorable()
            // By itself only for a reinstalled Pulse; this phone's own backup is offered when asked for.
            if (asked || found.any { it.id != Devices.self().id }) { haptic(Haptic.WARNING); restorable = found }
            null
        }
    }
    LaunchedEffect(Unit) { if (Backup.isNewHere) findOld(false) }

    SettingsPage("Backup", onBack, snackbar) {
        BackupPage(
            // Only reached signed in; someone signed out elsewhere signs in again from here.
            "Pulse", work, user != null, user?.email, signIn = { PulseSignInRow(snackbar) {} },
            last = last, held = sizes?.let { "${number(it.touches)} touches" }, onBackUp = backUp, onRestore = { findOld(true) },
            automatic = auto, onAutomatic = Prefs::setAutoBackup,
            everyHours = every, onEveryHours = { Prefs.setBackupEveryHours(it); SyncWorker.schedule(context) },
            phone = sizes?.phone,
            cloud = sizes?.let { s -> listOf(StoragePart("This ${Devices.self().kind.word}", s.uploaded), StoragePart("Other devices", others.sumOf { it.bytes })) },
            switches = {
                BackupSwitch("Only on Wi-Fi", "Also for loading your other devices' counts", wifiOnly) { Prefs.setBackupWifiOnly(it); SyncWorker.schedule(context) }
                // Every day is sent again, with them or without: turned off, they also go from what's there already.
                BackupSwitch(
                    "Include key counts",
                    if (letters) "How often you pressed each key on each day" else "Off: they stay on this phone. The next backup leaves them out.", letters,
                ) { on ->
                    Prefs.setBackupLetters(on)
                    scope.launch(Dispatchers.IO) { Counts.get(context).markAllChanged() }
                }
                BackupSwitch(
                    "Include times and battery",
                    if (times) "When the screen and the charger were on, which app was open, and the battery, by the minute"
                    else "Off: they stay on this phone. The next backup leaves them out.", times,
                ) { on ->
                    Prefs.setBackupTimes(on)
                    scope.launch(Dispatchers.IO) { Counts.get(context).markAllChanged() }
                }
            },
            below = {
                if (user != null) tile {
                    SettingRow(R.drawable.ic_delete, "Delete the backup…", "Nothing on this phone changes", enabled = work.doing == null,
                        onClick = { deleting = true }, feel = Haptic.WARNING)
                }
            },
        )
    }

    restorable?.let { found ->
        RestoreDialog(
            found, onDismiss = { restorable = null },
            onNotNow = {
                restorable = null
                // Answered, so this phone goes on as a device of its own and backing up by itself can begin.
                if (auto && Backup.isNewHere) backUp()
            },
        ) { device ->
            restorable = null
            work.start("Restoring…") { Backup.restore(context, device); "Restored" }
        }
    }
    if (deleting) WideAlertDialog(
        onDismiss = { deleting = false },
        title = "Delete the backup?",
        text = {
            Text("The counts of all your devices are deleted from your account. This can't be undone. What's on this phone stays, and " +
                "“Back up automatically” is turned off here. Another device that still backs up puts its own counts back.")
        },
        confirm = {
            TextButton(tapped(Haptic.REJECT) { deleting = false; work.start("Deleting the backup…") { Backup.deleteAll(context); "Backup deleted" } }) { Text("Delete") }
        },
        dismiss = { TextButton(tapped { deleting = false }) { Text("Cancel") } },
    )
}

/** Picks what to go on from. Only backups of this model are offered; other devices' counts are seen under Devices. */
@Composable
private fun RestoreDialog(found: List<Device>, onDismiss: () -> Unit, onNotNow: () -> Unit, onRestore: (Device) -> Unit) {
    val context = LocalContext.current
    val own = Devices.self().id
    var picked by remember { mutableStateOf(found.firstOrNull { it.id != own } ?: found.firstOrNull()) }
    WideAlertDialog(
        onDismiss,
        title = if (found.isEmpty()) "Nothing to restore" else "Restore from your backup?",
        text = {
            Column {
                Text(
                    if (found.isEmpty()) "Your backup has no counts from a phone of this model. Those of your other devices are shown under Devices."
                    else "This phone goes on with the counts from its backup, together with what's counted since. Pick a backup of this same phone, " +
                        "from before Pulse was reinstalled, not of another one you still use.",
                )
                for (d in found) Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp).selectable(d == picked, role = Role.RadioButton, onClick = tapped(Haptic.SELECT) { picked = d }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(d == picked, null)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(d.name + if (d.id == own) " (as it is now)" else "", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text("${number(d.touches)} touches, last backup ${moment(context, d.upTo)}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirm = {
            val d = picked
            if (d == null) TextButton(tapped(onClick = onDismiss)) { Text("OK") } else TextButton(tapped { onRestore(d) }) { Text("Restore") }
        },
        dismiss = if (picked == null) null else ({ TextButton(tapped(onClick = onNotNow)) { Text("Not now") } }),
    )
}

/** This device's name and whether the others show it, then the others. */
@Composable
fun DevicesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val work = rememberBackupWork(snackbar)
    val name by Devices.name.collectAsStateWithLifecycle()
    val shared by Devices.shared.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    val word = Devices.self().kind.word
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Device?>(null) }
    val tell = { work.start("Saving…") { Backup.describe(); null } }

    SettingsPage("Devices", onBack, snackbar) {
        SettingsGroup("This $word") {
            tile { SettingRow(R.drawable.ic_edit, "Name", name, onClick = { naming = true }) }
            tile {
                SettingRow(R.drawable.ic_visibility, "Show on my other devices", "If off, its counts are still backed up, but only seen here",
                    checked = shared, onChecked = { Devices.setShared(it); tell() })
            }
        }
        SettingsGroup("Other devices") {
            for (d in others) tile {
                SettingRow(d.kind.icon, d.name, "Up to date as of ${moment(context, d.upTo)}", chevron = true, onClick = { removing = d }, feel = Haptic.WARNING)
            }
            if (others.isEmpty()) tile {
                SettingRow(R.drawable.ic_devices, "None yet", "Install Pulse on another device and sign in there with the same account. Its counts then show up here.")
            }
        }
    }
    if (naming) {
        var text by remember { mutableStateOf(name) }
        WideAlertDialog(
            onDismiss = { naming = false },
            title = "This $word's name",
            text = { AppTextField(text, { text = it.take(40) }, Modifier.fillMaxWidth()) },
            confirm = { TextButton(tapped(Haptic.CONFIRM) { naming = false; Devices.setName(text.trim()); tell() }, enabled = text.isNotBlank()) { Text("Save") } },
            dismiss = { TextButton(tapped { naming = false }) { Text("Cancel") } },
        )
    }
    removing?.let { d ->
        WideAlertDialog(
            onDismiss = { removing = null },
            title = "Remove ${d.name}?",
            text = {
                Text("Its ${number(d.touches)} touches are deleted from your account and this $word. This can't be undone. " +
                    "If Pulse is still in use there, turn off its backup first, or it comes back.")
            },
            confirm = { TextButton(tapped(Haptic.REJECT) { removing = null; work.start("Removing…") { Backup.remove(context, d.id); "Removed" } }) { Text("Remove") } },
            dismiss = { TextButton(tapped { removing = null }) { Text("Cancel") } },
        )
    }
}
