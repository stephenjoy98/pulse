package io.github.stephenjoy98.pulse.ui

import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.IndeterminateHaptics
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.AccountPicture
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.Backup
import io.github.stephenjoy98.pulse.cloud.SyncWorker
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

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

/** One thing at a time that talks to the backup: what it's doing, and how it went in a snackbar. */
private class Work(private val scope: CoroutineScope, private val snackbar: SnackbarHostState, private val haptic: (Haptic) -> Unit) {
    var doing by mutableStateOf<String?>(null)
        private set

    fun start(what: String, done: String?, block: suspend () -> Unit) {
        if (doing != null) return
        doing = what
        scope.launch {
            val error = try {
                block()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            } finally {
                doing = null
            }
            if (error != null) { haptic(Haptic.REJECT); snackbar.showSnackbar(error) }
            else if (done != null) { haptic(Haptic.CONFIRM); snackbar.showSnackbar(done) }
        }
    }
}

@Composable
private fun rememberWork(snackbar: SnackbarHostState): Work {
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    return remember { Work(scope, snackbar) { haptic(it) } }
}

/** The account: who's signed in, and all that comes with it. */
@Composable
fun AccountScreen(open: (Page) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val work = rememberWork(snackbar)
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
    PageScaffold("", onBack, snackbar) { padding ->
        Column(Modifier.padding(padding)) {
            if (user != null) Column(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AccountPicture(accountPicture(user), accountInitial(user), 76.dp)
                Text(accountName(user), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 12.dp))
                user.email?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SettingsGroup(null) {
                tile {
                    SettingRow(R.drawable.ic_backup, "Backup", if (last == 0L) "Not backed up yet" else "Last backup: ${moment(context, last)}",
                        chevron = true, onClick = { open(Page.BACKUP) })
                }
                tile {
                    SettingRow(R.drawable.ic_devices, "Devices", when (others.size) {
                        0 -> "Only this ${Devices.self().kind.word}"
                        1 -> "This ${Devices.self().kind.word} and 1 other"
                        else -> "This ${Devices.self().kind.word} and ${others.size} others"
                    }, chevron = true, onClick = { open(Page.DEVICES) })
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsGroup(null) {
                tile { SettingRow(R.drawable.ic_logout, "Sign out", "Counts stay on this phone", onClick = { work.start("Signing out", null) { Account.signOut(context) } }) }
            }
        }
    }
}

/** Backing up, bringing back, and what's in the backup. */
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val snackbar = remember { SnackbarHostState() }
    val work = rememberWork(snackbar)
    val scope = rememberCoroutineScope()
    val last by Prefs.lastBackup.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val wifiOnly by Prefs.backupWifiOnly.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    val version by Counts.version.collectAsStateWithLifecycle()
    var restorable by remember { mutableStateOf<List<Device>?>(null) }
    var deleting by remember { mutableStateOf(false) }

    class Sizes(val touches: Int, val since: Long?, val onPhone: Long, val uploaded: Long)
    val sizes by produceState<Sizes?>(null, version, last) {
        value = withContext(Dispatchers.IO) {
            val counts = Counts.get(context)
            Sizes(counts.touches(0, Long.MAX_VALUE).all, counts.since, Counts.bytesOnPhone(context), counts.uploadedBytes)
        }
    }
    val findOld: (Boolean) -> Unit = { asked ->
        work.start("Looking in your backup", null) {
            val found = Backup.restorable()
            // By itself only for a reinstalled Pulse; this phone's own backup is offered when asked for.
            if (asked || found.any { it.id != Devices.self().id }) { haptic(Haptic.WARNING); restorable = found }
        }
    }
    LaunchedEffect(Unit) { if (Backup.isNewHere) findOld(false) }

    SettingsPage("Backup", onBack, snackbar) {
        Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Column(Modifier.padding(18.dp)) {
                Text(if (last == 0L) "Not backed up yet" else "Backed up: ${moment(context, last)}", style = MaterialTheme.typography.bodyLarge)
                Text(
                    sizes?.let { s -> "${number(s.touches)} touches" + (s.since?.let { " since ${date(context, it)}" } ?: "") }.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val still = work.doing == null
                    Button(
                        tapped { work.start("Backing up", "Backed up") { Backup.backUp(context) } }, Modifier.weight(1f).height(48.dp), enabled = still,
                    ) { Text("Back up now") }
                    FilledTonalButton(tapped { findOld(true) }, Modifier.weight(1f).height(48.dp), enabled = still) { Text("Restore…") }
                }
                work.doing?.let {
                    IndeterminateHaptics()
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("$it…", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        SettingsGroup("Automatic") {
            tile { SettingRow(R.drawable.ic_backup, "Back up by itself", "Every day, and when you open Pulse", checked = auto, onChecked = Prefs::setAutoBackup) }
            tile {
                SettingRow(R.drawable.ic_wifi, "Only on Wi-Fi", "Also for loading your other devices' counts", checked = wifiOnly,
                    onChecked = { Prefs.setBackupWifiOnly(it); SyncWorker.schedule(context) })
            }
            tile {
                val letters by Prefs.backupLetters.collectAsStateWithLifecycle()
                SettingRow(
                    R.drawable.ic_text_fields, "Include letter counts",
                    if (letters) "How often you pressed each letter on each day" else "Off: they stay on this phone. The next backup leaves them out.",
                    checked = letters, onChecked = { on ->
                        Prefs.setBackupLetters(on)
                        // Every day again, with them or without: turned off, they also go from what's there already.
                        scope.launch(Dispatchers.IO) { Counts.get(context).markAllChanged() }
                    },
                )
            }
            tile {
                val times by Prefs.backupTimes.collectAsStateWithLifecycle()
                SettingRow(
                    R.drawable.ic_schedule, "Include times and battery",
                    if (times) "When the screen and the charger were on, which app was open, and the battery, by the minute" else "Off: they stay on this phone. The next backup leaves them out.",
                    checked = times, onChecked = { on ->
                        Prefs.setBackupTimes(on)
                        scope.launch(Dispatchers.IO) { Counts.get(context).markAllChanged() }
                    },
                )
            }
        }
        SettingsGroup("What's in it") {
            tile { SettingRow(R.drawable.ic_storage, "On this phone", "Touches, heatmaps, app use" + sizes?.let { " · ${Formatter.formatShortFileSize(context, it.onPhone)}" }.orEmpty()) }
            tile {
                val n = others.size + if (last == 0L) 0 else 1
                val bytes = others.sumOf { it.bytes } + (sizes?.uploaded ?: 0)
                SettingRow(R.drawable.ic_cloud, "In your backup", if (n == 0) "Nothing yet" else
                    "The same, from ${if (n == 1) "1 device" else "$n devices"} · about ${Formatter.formatShortFileSize(context, bytes)}")
            }
            tile {
                SettingRow(R.drawable.ic_delete, "Delete the backup…", "Nothing on this phone changes", enabled = work.doing == null,
                    onClick = { haptic(Haptic.WARNING); deleting = true })
            }
        }
    }

    restorable?.let { found ->
        RestoreDialog(
            found, onDismiss = { restorable = null },
            onNotNow = {
                restorable = null
                // Answered, so this phone goes on as a device of its own and backing up by itself can begin.
                if (auto && Backup.isNewHere) work.start("Backing up", "Backed up") { Backup.backUp(context) }
            },
        ) { device ->
            restorable = null
            work.start("Restoring", "Restored") { Backup.restore(context, device) }
        }
    }
    if (deleting) WideAlertDialog(
        onDismiss = { deleting = false },
        title = "Delete the backup?",
        text = {
            Text("The counts of all your devices are deleted from your account. This can't be undone. What's on this phone stays, and " +
                "“Back up by itself” is turned off here. Another device that still backs up puts its own counts back.")
        },
        confirm = {
            TextButton(tapped(Haptic.REJECT) { deleting = false; work.start("Deleting the backup", "Backup deleted") { Backup.deleteAll(context) } }) { Text("Delete") }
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
    val work = rememberWork(snackbar)
    val name by Devices.name.collectAsStateWithLifecycle()
    val shared by Devices.shared.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    val word = Devices.self().kind.word
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Device?>(null) }
    val tell = { work.start("Saving", null) { Backup.describe() } }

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
                SettingRow(d.kind.icon, d.name, "Up to date as of ${moment(context, d.upTo)}", chevron = true, onClick = { haptic(Haptic.WARNING); removing = d })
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
            text = { OutlinedTextField(text, { text = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true) },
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
            confirm = { TextButton(tapped(Haptic.REJECT) { removing = null; work.start("Removing", "Removed") { Backup.remove(context, d.id) } }) { Text("Remove") } },
            dismiss = { TextButton(tapped { removing = null }) { Text("Cancel") } },
        )
    }
}
