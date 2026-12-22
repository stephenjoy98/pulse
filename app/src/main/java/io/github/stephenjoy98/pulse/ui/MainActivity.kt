package io.github.stephenjoy98.pulse.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.ui.PredictiveBackPages
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Today
import io.github.stephenjoy98.pulse.data.Usage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PulseTheme { App() } }
    }

    override fun onResume() {
        super.onResume()
        Connection.check()
    }
}

/** What fills the screen: a tab, or Settings on top of it. */
private enum class Page { TODAY, HEATMAP, SETTINGS }

@Composable
private fun App() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val connection by Connection.state.collectAsStateWithLifecycle()
    val counting by Prefs.counting.collectAsStateWithLifecycle()
    val version by Counts.version.collectAsStateWithLifecycle()
    var usageAllowed by remember { mutableStateOf(Usage.allowed(context)) }
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var backwards by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf(HeatChoice()) }
    /** Changes at midnight and when Pulse is opened again, so "today" is today. */
    var day by remember { mutableStateOf(Period.dayOf(System.currentTimeMillis())) }

    // While Pulse is on screen, bring the counts in every few seconds.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var round = 0
            while (true) {
                day = Period.dayOf(System.currentTimeMillis())
                usageAllowed = Usage.allowed(context)
                Connection.refresh()
                Collector.collect(context)
                if (round++ % 20 == 0) withContext(Dispatchers.IO) { runCatching { Usage.store(context) } }
                delay(3000)
            }
        }
    }

    val today by produceState<Today?>(null, version, day) { value = withContext(Dispatchers.IO) { Today.load(Counts.get(context)) } }
    val grid by produceState<IntArray?>(null, version, day, choice) {
        value = withContext(Dispatchers.IO) { Counts.get(context).heat(choice.period.from(), Long.MAX_VALUE, choice.app, choice.turned, choice.kind) }
    }
    val apps by produceState(emptyList<String>(), version, day) {
        value = withContext(Dispatchers.IO) { Counts.get(context).byApp(0, Long.MAX_VALUE).map { it.first } }
    }

    val allowUsage: () -> Unit = {
        scope.launch {
            // The reader can allow it on the spot; without it, Android's own page is the way.
            if (Connection.allowUsageAccess()) {
                usageAllowed = true
                haptic(Haptic.CONFIRM)
                withContext(Dispatchers.IO) { runCatching { Usage.store(context) } }
            } else {
                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        }
    }

    val page = if (settings) Page.SETTINGS else if (tab == Tab.HEATMAP) Page.HEATMAP else Page.TODAY
    fun back() {
        backwards = true
        if (settings) settings = false else tab = Tab.TODAY
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PredictiveBackPages(
            current = page,
            previous = if (settings && tab == Tab.HEATMAP) Page.HEATMAP else Page.TODAY,
            canGoBack = page != Page.TODAY, backwards = backwards, onBack = ::back,
        ) { shown ->
            when (shown) {
                Page.TODAY -> TodayScreen(
                    today, connection, counting, usageAllowed,
                    onSettings = { backwards = false; settings = true },
                    onHeatmap = { app -> backwards = false; choice = HeatChoice(app, Period.TODAY); tab = Tab.HEATMAP },
                    onUsage = allowUsage,
                )
                Page.HEATMAP -> HeatmapScreen(choice, grid, apps) { choice = it }
                Page.SETTINGS -> SettingsScreen(connection, counting, usageAllowed, allowUsage, ::back)
            }
        }
        if (!settings) Dock(tab, { backwards = it.ordinal < tab.ordinal; tab = it }, Modifier.align(Alignment.BottomCenter))
    }
}
