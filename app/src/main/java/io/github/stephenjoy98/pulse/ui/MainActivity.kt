package io.github.stephenjoy98.pulse.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.settings.SettingRow
import io.github.stephenjoy98.common.settings.SettingsGroup
import io.github.stephenjoy98.common.theme.AppTheme
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** The test build's one page: connect, count, look, copy the report. The real app's pages come from its mockups. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme(dark = isSystemInDarkTheme(), dynamicColor = false, expressive = true) { TestPage() }
        }
    }

    override fun onResume() {
        super.onResume()
        Connection.check()
    }
}

private val SHEVERY = listOf("com.hamondev.shevery", "moe.shizuku.privileged.api")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestPage() {
    val context = LocalContext.current
    val state by Connection.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val counts = state.counts
    val running = counts?.getBoolean(TouchReader.RUNNING) == true
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                Connection.refresh()
                delay(500)
            }
        }
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Pulse touch test") },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = 32.dp)) {
            SettingsGroup("Connection") {
                tile {
                    when (state.step) {
                        Connection.Step.NO_SERVER -> {
                            val open = SHEVERY.firstNotNullOfOrNull { context.packageManager.getLaunchIntentForPackage(it) }
                            SettingRow(
                                R.drawable.ic_link_off, "Shevery isn't connected",
                                if (open != null) "Tap to open it and check that it's running, then come back"
                                else "Install Shevery (or Shizuku) and start it",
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
                            R.drawable.ic_refresh, "The touch reader didn't start", "Tap to try again. If it keeps failing, Copy report has the reason", onClick = { Connection.retry() },
                        )
                        Connection.Step.READY -> SettingRow(R.drawable.ic_check_circle, "Connected", "The touch reader is ready")
                    }
                }
                val error = state.error
                if (error != null) tile { SettingRow(R.drawable.ic_info, "Something went wrong", error) }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = state.step == Connection.Step.READY,
                    onClick = {
                        scope.launch {
                            val worked = if (running) Connection.stop() else Connection.start(context)
                            haptic(if (!worked) Haptic.REJECT else if (running) Haptic.OFF else Haptic.ON)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) { Text(if (running) "Stop" else "Start counting") }
                OutlinedButton(
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Pulse report", report(context, state)))
                        haptic(Haptic.CONFIRM)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) { Text("Copy report") }
            }

            if (counts != null && counts.getStringArray(TouchReader.SCREENS)?.isNotEmpty() == true) {
                SettingsGroup("Counted") {
                    tile { SettingRow(R.drawable.ic_touch_app, "${counts.getInt(TouchReader.TAPS)} taps", "${counts.getInt(TouchReader.LONG_PRESSES)} long presses") }
                    tile {
                        SettingRow(
                            R.drawable.ic_route, "${counts.getInt(TouchReader.SWIPES)} swipes",
                            String.format(Locale.getDefault(), "%.2f m travelled", counts.getDouble(TouchReader.METRES)),
                        )
                    }
                    tile { SettingRow(R.drawable.ic_lock, "${counts.getInt(TouchReader.LEFT_OUT)} left out", if (counts.getInt(TouchReader.LOCK_UNKNOWN) > 0) "Pulse can't tell whether the phone is locked, so it doesn't count" else "Touches on the lock screen aren't counted") }
                }
                val grid = counts.getIntArray(TouchReader.GRID)
                if (grid != null) Heatmap(grid, Modifier.padding(top = 24.dp).align(Alignment.CenterHorizontally))
            } else {
                Text(
                    "Start counting, use other apps for a minute, then come back. The heatmap shows here.\n\n" +
                        "Only totals per small square of the screen are kept, in memory, and Pulse has no internet access.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 28.dp),
                )
            }
        }
    }
}

/** The grid drawn as a phone-shaped heatmap, screen held upright. */
@Composable
private fun Heatmap(grid: IntArray, modifier: Modifier = Modifier) {
    val picture = remember(grid) {
        val pixels = HeatGrid.smooth(grid).map { heatColour(it).toArgb() }.toIntArray()
        Bitmap.createBitmap(pixels, HeatGrid.COLUMNS, HeatGrid.ROWS, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val shape = RoundedCornerShape(28.dp)
    Canvas(
        modifier.fillMaxWidth(0.72f).aspectRatio(HeatGrid.COLUMNS / HeatGrid.ROWS.toFloat())
            .clip(shape).border(2.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .semantics { contentDescription = "Heatmap" },
    ) {
        drawRect(Color(0xFF101820))
        drawImage(picture, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.High)
    }
}

/** The icon's colours, from clear through teal, green, yellow and orange to deep red. */
private val RAMP = listOf(Color(0x0021B6C9), Color(0xFF21B6C9), Color(0xFF63C96F), Color(0xFFF7D038), Color(0xFFF5722A), Color(0xFFC2183F))

private fun heatColour(level: Float): Color {
    val at = level.coerceIn(0f, 1f) * (RAMP.size - 1)
    val i = at.toInt().coerceAtMost(RAMP.size - 2)
    return lerp(RAMP[i], RAMP[i + 1], at - i)
}

/** What's needed to judge the phone. No positions: the heatmap stays in the app. */
private fun report(context: Context, state: Connection.State): String = buildString {
    appendLine("Pulse ${BuildConfig.VERSION_NAME} touch test")
    appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    val installed = SHEVERY.mapNotNull { p -> runCatching { "$p ${context.packageManager.getPackageInfo(p, 0).versionName}" }.getOrNull() }
    appendLine("Server: ${installed.joinToString().ifEmpty { "none installed" }}; ${Connection.serverInfo()}")
    appendLine("Step: ${state.step}; error: ${state.error ?: "none"}")
    state.startLog?.let { appendLine("Shevery's log of the start:\n$it") }
    val c = state.counts ?: return@buildString
    appendLine("Reader: uid ${c.getInt(TouchReader.UID)}, running ${c.getBoolean(TouchReader.RUNNING)}")
    c.getStringArray(TouchReader.SCREENS)?.forEach { appendLine("Screen: $it") }
    appendLine("Taps ${c.getInt(TouchReader.TAPS)}, long presses ${c.getInt(TouchReader.LONG_PRESSES)}, swipes ${c.getInt(TouchReader.SWIPES)}, most fingers ${c.getInt(TouchReader.MOST_FINGERS)}")
    val held = c.getLong(TouchReader.HELD_MS)
    val reports = c.getLong(TouchReader.REPORTS)
    appendLine(String.format(Locale.ROOT, "Travelled %.2f m, finger down %d ms, %d position reports", c.getDouble(TouchReader.METRES), held, reports))
    appendLine("Left out ${c.getInt(TouchReader.LEFT_OUT)} (lock state unknown ${c.getInt(TouchReader.LOCK_UNKNOWN)}), queue overflows ${c.getInt(TouchReader.OVERFLOWS)}")
}
