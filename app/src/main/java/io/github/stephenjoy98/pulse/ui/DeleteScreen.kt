package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.WideAlertDialog
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.cloud.Account
import io.github.stephenjoy98.pulse.cloud.SyncWorker
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.DayTotal
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A question before something is deleted, and how to. */
private class Asked(val title: String, val text: String, val delete: Counts.(now: Long) -> Unit)

/** Deletes a day, an app or everything from this phone's counts, always after asking. */
@Composable
fun DeleteScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = ZoneId.systemDefault()
    val version by Counts.version.collectAsStateWithLifecycle()
    val user by Account.user.collectAsStateWithLifecycle()
    val auto by Prefs.autoBackup.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var byApp by rememberSaveable { mutableIntStateOf(0) }
    var asked by remember { mutableStateOf<Asked?>(null) }
    var busy by remember { mutableStateOf(false) }
    val lists by produceState<Pair<List<DayTotal>, List<Pair<String, Int>>>?>(null, version) {
        value = withContext(Dispatchers.IO) { Counts.get(context).run { days(zone) to apps() } }
    }
    PageScaffold("Delete counts", onBack, snackbar) { padding ->
        val (days, apps) = lists ?: return@PageScaffold
        LazyColumn(Modifier.padding(top = padding.calculateTopPadding()), contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
            item("what") {
                Text(
                    "What you delete here is gone from this phone for good. " + when {
                        user == null -> ""
                        auto -> "It's deleted from your backup with the next backup, which starts by itself."
                        else -> "It stays in your backup until you back up again."
                    },
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
                if (days.isNotEmpty()) SettingsGroup(null) {
                    tile {
                        SettingRow(R.drawable.ic_delete_sweep, "Delete everything", "All counts of this phone", feel = Haptic.WARNING, onClick = {
                            asked = Asked("Delete everything?", "All touches, key counts, app times, screen and charger times and battery levels of this phone are deleted. This can't be undone. " +
                                "Your settings stay, and Pulse goes on counting.") { now -> deleteEverything(now) }
                        })
                    }
                }
                if (days.isNotEmpty()) ConnectedButtonGroup(listOf("Days", "Apps"), byApp, { byApp = it }, Modifier.padding(horizontal = 12.dp, vertical = 16.dp))
                else Text("Nothing has been counted yet", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
            }
            if (byApp == 0) itemsIndexed(days, key = { _, d -> d.day.toString() }) { i, d ->
                val name = dayName(d.day)
                Entry(name.replaceFirstChar { it.uppercase() }, listOfNotNull(touches(d.touches), if (d.ms > 0) duration(d.ms) + " in apps" else null).joinToString(" · "), i, days.size, null) {
                    asked = Asked("Delete $name?", "Everything counted on this day is deleted, in all apps. This can't be undone.") { now ->
                        deleteDay(Period.startOf(d.day, zone), Period.startOf(d.day.plusDays(1), zone), now)
                    }
                }
            } else itemsIndexed(apps, key = { _, a -> a.first }) { i, (app, n) ->
                val info by appInfo(app)
                Entry(info?.name.orEmpty(), touches(n), i, apps.size, { AppIcon(info, 36.dp) }) {
                    asked = Asked(
                        "Delete ${info?.name ?: "this app"}?",
                        "Its touches and the time in it are deleted, on all days. This can't be undone. Key counts and unlocks are kept without their app, so they stay. " +
                            "Pulse goes on counting the app; to stop that, use Apps not counted.",
                    ) { now -> deleteApp(app, now) }
                }
            }
        }
    }
    asked?.let { ask ->
        WideAlertDialog(
            onDismiss = { asked = null }, title = ask.title, text = { Text(ask.text) },
            confirm = {
                TextButton(tapped(Haptic.REJECT) {
                    asked = null
                    busy = true
                    scope.launch {
                        val done = runCatching { Collector.delete(context, ask.delete) }.isSuccess
                        busy = false
                        if (done) SyncWorker.onDeleted(context)
                        snackbar.showSnackbar(if (done) "Deleted" else "Couldn't delete it. Try again.")
                    }
                }, enabled = !busy) { Text("Delete") }
            },
            dismiss = { TextButton(tapped { asked = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Entry(title: String, text: String, i: Int, of: Int, icon: (@Composable () -> Unit)?, onClick: () -> Unit) =
    Surface(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 2.dp).snowOnFirst(i), tileShape(i, of, cardCorner()), MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Delete", onClick = tapped(Haptic.WARNING, onClick)).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.invoke()
            Column(Modifier.weight(1f).padding(start = if (icon == null) 0.dp else 16.dp, end = 16.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MaterialIcon(R.drawable.ic_delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

private fun touches(n: Int) = "${number(n)} ${if (n == 1) "touch" else "touches"}"

private fun dayName(d: LocalDate): String = when (d) {
    LocalDate.now() -> "today"
    LocalDate.now().minusDays(1) -> "yesterday"
    else -> d.format(DateTimeFormatter.ofPattern(if (d.year == LocalDate.now().year) "EEEE, d MMMM" else "EEEE, d MMMM yyyy"))
}
