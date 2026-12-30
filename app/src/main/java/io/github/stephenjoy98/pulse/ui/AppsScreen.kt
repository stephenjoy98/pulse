package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.BackButton
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.dockInset
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import io.github.stephenjoy98.common.ui.SearchField
import io.github.stephenjoy98.common.haptics.switched
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.AppDetail
import io.github.stephenjoy98.pulse.data.AppNames
import io.github.stephenjoy98.pulse.data.AppSort
import io.github.stephenjoy98.pulse.data.AppTotals
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

private val PERIODS = listOf("Day", "Week", "Month", "All")

/** Every app used in a period, by touches, time, touches a minute or how often it was opened. [apps]: null while loading. */
@Composable
fun AppsScreen(
    apps: List<AppTotals>?, period: Period, sort: AppSort, usageAllowed: Boolean, other: Device?, corner: @Composable () -> Unit,
    onPeriod: (Period) -> Unit, onSort: (AppSort) -> Unit, onApp: (String) -> Unit, onUsage: () -> Unit,
) {
    val context = LocalContext.current
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // Names are only needed to search; reading them takes a moment with many apps.
    val names by produceState(emptyMap<String, String>(), apps, searching) {
        if (searching) value = withContext(Dispatchers.IO) { apps.orEmpty().associate { it.app to AppNames.of(context, it.app).name } }
    }
    val sorted = remember(apps, sort) { apps?.let { AppTotals.sorted(it, sort) } }
    val shown = sorted?.filter { query.isBlank() || names[it.app].orEmpty().contains(query.trim(), ignoreCase = true) }
    PageScaffold("Apps", onBack = {}, navIcon = {}, actions = {
        TipIconButton(if (searching) R.drawable.ic_close else R.drawable.ic_search, if (searching) "Close search" else "Search", { searching = !searching; query = "" })
        corner()
    }) { padding ->
        LazyColumn(Modifier.padding(top = padding.calculateTopPadding()), contentPadding = PaddingValues(bottom = dockInset())) {
            item("choices") {
                Column {
                    if (other != null) DeviceLine(other)
                    if (searching) AppSearch(query) { query = it }
                    ConnectedButtonGroup(PERIODS, period.ordinal, { onPeriod(Period.entries[it]) }, Modifier.padding(horizontal = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (s in AppSort.entries) SortChip(s.label, s == sort) { onSort(s) }
                    }
                }
            }
            if (shown == null) return@LazyColumn
            val most = sorted.firstOrNull()?.by(sort) ?: 1.0
            itemsIndexed(shown, key = { _, a -> a.app }) { i, a ->
                AppRow(a, sort, a.by(sort)!! / most, Modifier.animateItem().padding(start = 12.dp, end = 12.dp, bottom = 2.dp).snowOnFirst(i), tileShape(i, shown.size, cardCorner())) { onApp(a.app) }
            }
            if (shown.isEmpty()) item("none") {
                if (sort != AppSort.TOUCHES && !usageAllowed && query.isBlank()) SettingsGroup(null) {
                    tile { SettingRow(R.drawable.ic_schedule, "Allow usage access", "The time in each app comes from Android's usage history", chevron = true, onClick = onUsage) }
                } else Text(
                    if (query.isBlank()) "Nothing counted here yet" else "No app called “${query.trim()}” in this period",
                    Modifier.fillMaxWidth().padding(28.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun AppSearch(query: String, onQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    // Not again when coming back to the page with a search still in it.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!focused) { focused = true; focus.requestFocus() } }
    SearchField(query, onQuery, "Search apps", Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).focusRequester(focus))
}

@Composable
private fun SortChip(label: String, chosen: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(
        chosen, tapped(Haptic.SELECT, onClick), Modifier.semantics { role = Role.RadioButton }, shape = RoundedCornerShape(12.dp),
        color = if (chosen) c.secondaryContainer else c.surfaceContainerHigh, contentColor = if (chosen) c.onSecondaryContainer else c.onSurface,
    ) {
        Box(Modifier.height(36.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge) }
    }
}

@Composable
private fun AppRow(a: AppTotals, sort: AppSort, share: Double, modifier: Modifier, shape: RoundedCornerShape, onClick: () -> Unit) {
    val info by appInfo(a.app)
    Surface(modifier, shape, MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().clickable(onClick = tapped(onClick = onClick)).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(info, 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(info?.name.orEmpty(), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Meter(share.toFloat())
                val time = if (a.ms > 0) duration(a.ms) else null
                val touches = plural(a.touches.all, "touch", "touches")
                val below = when (sort) {
                    AppSort.TOUCHES, AppSort.OPENED -> time
                    AppSort.TIME -> touches
                    AppSort.PER_MINUTE -> listOfNotNull(touches, time).joinToString(" · ")
                }
                if (below != null) Text(below, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                when (sort) {
                    AppSort.TOUCHES -> number(a.touches.all)
                    AppSort.TIME -> duration(a.ms)
                    AppSort.PER_MINUTE -> perMinute(a.perMinute)
                    AppSort.OPENED -> number(a.opens)
                },
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun perMinute(v: Double?): String = when {
    v == null -> "–"
    v < 10 -> String.format(Locale.getDefault(), "%.1f", v)
    else -> number(v.roundToInt())
}

private fun plural(n: Int, one: String, many: String) = "${number(n)} ${if (n == 1) one else many}"

/** "most", "2nd most", "13th most". */
private fun nthMost(place: Int): String = if (place == 1) "most" else "$place" + when {
    place % 100 in 11..13 -> "th"
    place % 10 == 1 -> "st"
    place % 10 == 2 -> "nd"
    place % 10 == 3 -> "rd"
    else -> "th"
} + " most"

/** One app in a period. [detail]: null while loading; [mine]: whether this phone's own counts are shown, so it can be left out of them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(app: String, detail: AppDetail?, period: Period, screenRatio: Float, mine: Boolean, onHeatmap: (turned: Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val info by appInfo(app)
    val c = MaterialTheme.colorScheme
    Scaffold(topBar = { TopAppBar(title = {}, navigationIcon = { BackButton(onBack) }, actions = { AppMenu(app) }) }) { padding ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(padding).navigationBarsPadding().padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(info, 56.dp)
                Column(Modifier.padding(start = 16.dp)) {
                    Text(info?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val place = detail?.place?.takeIf { it > 0 }?.let { " · ${nthMost(it)} touched app" }.orEmpty()
                    Text(period.label + place, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            if (detail == null) return@Column
            val t = detail.totals
            val stats = listOf(
                number(t.touches.all) to if (t.touches.all == 1) "touch" else "touches",
                (if (t.touches.all == 0) "–" else "${(t.touches.swipes * 100.0 / t.touches.all).roundToInt()}%") to "swipes",
                distance(t.touches.metres) to "finger travel", perMinute(t.perMinute) to "touches a minute",
            )
            val ratio = screenRatio.coerceIn(0.3f, 3f)
            val shape = RoundedCornerShape(20.dp)
            val frame = Modifier.clip(shape).border(2.dp, c.outlineVariant, shape).clickable(onClickLabel = "Open in Heatmap", onClick = tapped { onHeatmap(detail.turned) })
            if (detail.heat != null && !detail.turned) Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeatPicture(detail.heat, "Where you touched it", Modifier.weight(0.47f).aspectRatio(ratio).then(frame))
                Column(Modifier.weight(0.53f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((value, label) in stats) Fact(value, label, Modifier.weight(1f).fillMaxWidth())
                }
            } else {
                // Held sideways the picture is wide; several devices have none together.
                if (detail.heat != null) HeatPicture(detail.heat, "Where you touched it", Modifier.fillMaxWidth().aspectRatio(1 / ratio).then(frame), turned = true)
                for (pair in stats.chunked(2)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((value, label) in pair) Fact(value, label, Modifier.weight(1f))
                }
            }
            BarChart(detail.bars)
            AppTiles(app, t, mine)
        }
    }
}

@Composable
private fun Fact(value: String, label: String, modifier: Modifier) = Card(modifier) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AppTiles(app: String, t: AppTotals, mine: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val left by Prefs.notCounted.collectAsState()
    val tiles = buildList<@Composable () -> Unit> {
        if (t.ms > 0) add {
            val opened = if (t.opens > 0) "Opened ${plural(t.opens, "time", "times")}, ${duration(t.ms / t.opens)} each" else null
            SettingRow(R.drawable.ic_schedule, "${duration(t.ms).replaceFirstChar(Char::uppercase)} on screen", opened)
        }
        if (mine && app != TouchReader.UNKNOWN_APP) add {
            SettingRow(
                R.drawable.ic_visibility_off, "Don't count this app", if (app in left) "What was counted before stays" else null,
                checked = app in left, onChecked = { out -> scope.launch { Collector.leaveOut(context, app, out) } },
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tiles.forEachIndexed { i, tile -> Surface(Modifier.snowOnFirst(i), shape = tileShape(i, tiles.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer, content = tile) }
    }
}

/** Opens the app or Android's page about it; nothing for one that isn't installed here. */
@Composable
private fun AppMenu(app: String) {
    val context = LocalContext.current
    val launch = remember(app) { context.packageManager.getLaunchIntentForPackage(app) } ?: return
    var open by remember { mutableStateOf(false) }
    Box {
        TipIconButton(R.drawable.ic_more_vert, "More", { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp)) {
            DropdownMenuItem({ Text("Open the app") }, tapped { open = false; context.startActivity(launch) }, leadingIcon = { MaterialIcon(R.drawable.ic_open_in_new, null) })
            DropdownMenuItem({ Text("App info") }, tapped {
                open = false
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app, null)))
            }, leadingIcon = { MaterialIcon(R.drawable.ic_info, null) })
        }
    }
}

/** Which apps are left out, to choose before or after they were used. Those left out come first. */
@Composable
fun NotCountedScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val left by Prefs.notCounted.collectAsState()
    class Item(val app: String, val info: AppNames.Info)
    val apps by produceState<List<Item>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val installed = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo.packageName }
            val counted = Counts.get(context).byApp(0, Long.MAX_VALUE).map { it.first }
            val out = Prefs.notCounted.value
            (installed + counted + out).distinct().filter { it != TouchReader.UNKNOWN_APP }.map { Item(it, AppNames.of(context, it)) }
                .sortedWith(compareBy<Item> { it.app !in out }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.info.name })
        }
    }
    PageScaffold("Apps not counted", onBack) { padding ->
        LazyColumn(Modifier.padding(top = padding.calculateTopPadding()), contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
            item("what") {
                Text(
                    "Turn an app on to leave it out. Its touches and time are then no longer counted; what was counted before stays.",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            val list = apps.orEmpty()
            itemsIndexed(list, key = { _, a -> a.app }) { i, a ->
                Surface(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 2.dp).snowOnFirst(i), tileShape(i, list.size, cardCorner()), MaterialTheme.colorScheme.surfaceContainer) {
                    ToggleAppRow(a.info, a.app in left) { out -> scope.launch { Collector.leaveOut(context, a.app, out) } }
                }
            }
        }
    }
}

@Composable
private fun ToggleAppRow(info: AppNames.Info, on: Boolean, onChange: (Boolean) -> Unit) {
    val change = switched(onChange)
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(info, 36.dp)
        Text(info.name, Modifier.weight(1f).padding(horizontal = 16.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Switch(on, null)
    }
}
