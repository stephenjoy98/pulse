package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.dockInset
import io.github.stephenjoy98.common.winter.snowRoom
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.stephenjoy98.pulse.data.Device
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.pulse.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.pulse.data.Bars
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Today
import io.github.stephenjoy98.pulse.data.Usage
import io.github.stephenjoy98.pulse.touch.HeatGrid
import kotlin.math.abs
import kotlin.math.roundToInt

/** Today so far: totals, a small heatmap, the hours, and the most touched apps. [corner]: what's at the top right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    today: Today?, usageAllowed: Boolean, corner: @Composable () -> Unit, onHeatmap: () -> Unit, onApp: (String) -> Unit, onReport: () -> Unit, onKeyboard: () -> Unit, onUsage: () -> Unit,
    /** Set when another device is shown. */
    other: Device?, onDevice: (Device) -> Unit,
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Today") }, scrollBehavior = scroll,
                actions = { corner() },
            )
        },
    ) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset()).snowRoom()) {
            if (today == null) return@Column
            if (other != null) DeviceLine(other)
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Basic mode doesn't know how far a finger travelled, and 0 would be wrong.
                val allBasic = today.basic > 0 && today.basic == today.touches.all
                Total(today, if (today.heat == null) null else onHeatmap)
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(R.drawable.ic_route, if (allBasic) "–" else distance(today.touches.metres), "finger travel", Modifier.weight(1f))
                    Stat(
                        R.drawable.ic_schedule, if (usageAllowed) duration(today.screenMs) else "Allow",
                        if (usageAllowed) "screen time" else "for screen time", Modifier.weight(1f), if (usageAllowed) null else onUsage,
                    )
                    if (Usage.unlocksKnown) Stat(
                        R.drawable.ic_lock, if (usageAllowed) number(today.unlocks) else "Allow",
                        if (usageAllowed) "unlocks" else "for unlocks", Modifier.weight(1f), if (usageAllowed) null else onUsage,
                    )
                }
                BarChart(Bars("Hour by hour", Bars.HOURS, today.hours, Bars.busiest(today.hours)), onReport)
                val countLetters by Prefs.countLetters.collectAsStateWithLifecycle()
                if (today.letters > 0 || countLetters) Card(Modifier.fillMaxWidth()) {
                    SettingRow(R.drawable.ic_text_fields, "Keyboard", "${number(today.letters)} ${if (today.letters == 1) "key" else "keys"} pressed", chevron = true, onClick = onKeyboard)
                }
                if (today.devices.isNotEmpty()) ByDevice(today, usageAllowed, onDevice)
                if (today.apps.isNotEmpty()) MostTouched(today, onApp)
            }
        }
    }
}

@Composable
private fun Total(today: Today, onClick: (() -> Unit)?) = Card(Modifier.fillMaxWidth()) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Row((if (onClick != null) Modifier.clickable(onClick = tapped(onClick = onClick)) else Modifier).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(number(today.touches.all), style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
            val usual = today.moreThanUsual?.let {
                val percent = (abs(it) * 100).roundToInt()
                if (percent < 3) " · about as usual" else " · $percent% ${if (it > 0) "more" else "less"} than usual"
            }
            Text("touches so far" + if (today.basic > 0 && today.basic == today.touches.all) " · all in Basic mode" else usual.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = grey)
            Column(Modifier.padding(top = 12.dp)) {
                for ((n, what) in listOf(today.touches.taps to "tap", today.touches.swipes to "swipe", today.touches.longPresses to "long press")) {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)) { append(number(n)) }
                            append(" $what" + if (n == 1) "" else if (what.endsWith("s")) "es" else "s")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = grey,
                    )
                }
            }
        }
        // Several devices have several screens, so there's no picture of them together.
        if (today.heat != null) HeatPicture(
            today.heat, "Where you touched today",
            Modifier.padding(start = 12.dp).width(74.dp).aspectRatio(HeatGrid.COLUMNS / HeatGrid.ROWS.toFloat()).clip(RoundedCornerShape(12.dp)),
        )
    }
}

@Composable
private fun Stat(icon: Int, value: String, label: String, modifier: Modifier, onClick: (() -> Unit)? = null) = Card(modifier.fillMaxHeight()) {
    Column((if (onClick != null) Modifier.clickable(onClick = tapped(onClick = onClick)) else Modifier).padding(14.dp)) {
        MaterialIcon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Each device's share, as bars against the most touched one. */
@Composable
private fun ByDevice(today: Today, usageAllowed: Boolean, onDevice: (Device) -> Unit) = Column {
    Heading("By device")
    val most = today.devices.maxOf { it.touches }.coerceAtLeast(1)
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        today.devices.forEachIndexed { i, share ->
            Surface(Modifier.snowOnFirst(i), shape = tileShape(i, today.devices.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = tapped { onDevice(share.device) }).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MaterialIcon(share.device.kind.icon, null, tint = grey)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(share.device.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Meter(share.touches / most.toFloat())
                        if (usageAllowed || share.screenMs > 0) Text(duration(share.screenMs), style = MaterialTheme.typography.bodyMedium, color = grey)
                    }
                    Text(number(share.touches), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MostTouched(today: Today, onApp: (String) -> Unit) = Column {
    Heading("Most touched")
    val shown = today.apps.take(8)
    // SettingsGroup brings its own side padding, so these tiles are laid out here.
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEachIndexed { i, (app, n) ->
            val info by appInfo(app)
            Surface(
                Modifier.snowOnFirst(i),
                shape = tileShape(i, shown.size, cardCorner()),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = tapped { onApp(app) }).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(info, 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        Text(info?.name.orEmpty(), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        today.use[app]?.let {
                            Text(duration(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(number(n), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
