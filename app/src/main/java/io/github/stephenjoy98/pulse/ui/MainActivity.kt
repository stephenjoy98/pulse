package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.sharing.SharedSettings
import androidx.lifecycle.lifecycleScope
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.common.winter.Snowfall
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import io.github.stephenjoy98.common.changelog.Changelog
import io.github.stephenjoy98.common.changelog.Release
import io.github.stephenjoy98.common.changelog.WhatsNewSheet
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.cloud.SyncWorker
import io.github.stephenjoy98.pulse.data.AppDetail
import io.github.stephenjoy98.pulse.data.AppSort
import io.github.stephenjoy98.pulse.data.AppTotals
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Records
import io.github.stephenjoy98.pulse.data.Through
import io.github.stephenjoy98.pulse.update.UpdateWorker
import io.github.stephenjoy98.pulse.update.Updater
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Today
import io.github.stephenjoy98.pulse.data.Totals
import io.github.stephenjoy98.pulse.data.Usage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var stoppedAt = 0L
    /** A page a notification asks for. */
    private val requested = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requested.value = intent?.getStringExtra(EXTRA_OPEN)
        setContent {
            PulseTheme {
                Box {
                    App(requested.value) { requested.value = null }
                    // The winter theme, in front of every page. It takes no touches.
                    Snowfall()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.getStringExtra(EXTRA_OPEN)
    }

    override fun onStart() {
        super.onStart()
        // Back after a while away counts as opening Pulse again: a new version may be offered once more.
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > NEW_SESSION_AFTER_MS) UpdatePrompt.offeredThisSession = false
        // What was chosen in my other apps meanwhile, such as the date format.
        lifecycleScope.launch { SharedSettings.pull(this@MainActivity) }
        UpdateWorker.runNow(this)
        SyncWorker.onOpen(this)
    }

    override fun onResume() {
        super.onResume()
        Connection.check()
        Updater.inForeground = true
        // An update still "installing" when you come back means Android's confirmation was missed: offer it again.
        if (Updater.resumeMissedInstall()) UpdatePrompt.offeredThisSession = false
    }

    override fun onPause() {
        super.onPause()
        Updater.inForeground = false
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
        // An update downloaded while Pulse was open installs once you leave it.
        if (Prefs.autoUpdate.value) {
            val app = applicationContext
            CoroutineScope(Dispatchers.IO).launch { Updater.installIfWaiting(app) }
        }
    }

    companion object {
        private const val EXTRA_OPEN = "open"
        const val OPEN_UPDATES = "updates"
        private const val NEW_SESSION_AFTER_MS = 30 * 60_000L

        /** A tap target for notifications; each page has its own request code and action, so their intents stay apart. */
        fun openIntent(context: Context, page: String?): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .setAction("open.${page ?: "app"}")
                .apply { if (page != null) putExtra(EXTRA_OPEN, page) }
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(context, (page ?: "app").hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}

@Composable
private fun App(requested: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val connection by Connection.state.collectAsStateWithLifecycle()
    val counting by Prefs.counting.collectAsStateWithLifecycle()
    val basicOn by Basic.on.collectAsStateWithLifecycle()
    val basic by Basic.active.collectAsStateWithLifecycle()
    val approximate by Prefs.approximate.collectAsStateWithLifecycle()
    /** Whether Basic mode is being offered. */
    var offer by rememberSaveable { mutableStateOf(false) }
    val version by Counts.version.collectAsStateWithLifecycle()
    var usageAllowed by remember { mutableStateOf(Usage.allowed(context)) }
    val viewed by Devices.viewed.collectAsStateWithLifecycle()
    val others by Devices.others.collectAsStateWithLifecycle()
    val ownName by Devices.name.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(Page.TODAY) }
    val saved = rememberSaveableStateHolder()
    var whatsNew by remember { mutableStateOf<List<Release>?>(null) }
    var appsPeriod by rememberSaveable { mutableIntStateOf(Period.WEEK.ordinal) }
    var appsSort by rememberSaveable { mutableIntStateOf(AppSort.TOUCHES.ordinal) }
    /** The app on its own page, the period shown there, and the page it was opened from. */
    var app by rememberSaveable { mutableStateOf<String?>(null) }
    var appPeriod by rememberSaveable { mutableIntStateOf(0) }
    var appFrom by rememberSaveable { mutableStateOf(Page.APPS) }
    var howFrom by rememberSaveable { mutableStateOf(Page.PRIVACY) }
    val howShown by Prefs.howShown.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    /** Opens by itself once, on a new phone: the icon alone wouldn't tell what to do first. */
    var sheet by rememberSaveable { mutableStateOf(!Prefs.introShown) }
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

    LaunchedEffect(requested) {
        if (requested == MainActivity.OPEN_UPDATES) { backwards = false; page = Page.UPDATES }
        if (requested != null) onHandled()
    }
    LaunchedEffect(Unit) {
        val last = Prefs.lastSeenVersion
        if (last != null && last != BuildConfig.VERSION_NAME) {
            whatsNew = Changelog.whatsNew(Changelog.load(context), last, BuildConfig.VERSION_NAME).ifEmpty { null }
        }
        Prefs.lastSeenVersion = BuildConfig.VERSION_NAME
    }

    // Once, while Shevery can turn it on, and never over another sheet.
    val mayOffer = counting && !basicOn && howShown && connection.step == Connection.Step.READY && page == Page.TODAY && !sheet && !picking && whatsNew == null
    LaunchedEffect(mayOffer) {
        if (!mayOffer || Prefs.basicOffered) return@LaunchedEffect
        // Right after opening, Android may still be starting Basic mode.
        delay(2000)
        Prefs.basicOffered = true
        offer = true
    }

    // Heatmaps are of one screen: with all devices chosen, this one's.
    val pictured = if (viewed == Devices.ALL) null else viewed
    val other = others.firstOrNull { it.id == pictured }
    val self = remember(ownName) { Devices.self() }
    val today by produceState<Today?>(null, version, day, viewed, others, approximate) {
        value = withContext(Dispatchers.IO) { Today.load(Devices.sources(context, viewed), approximate) }
    }
    val grid by produceState<IntArray?>(null, version, day, choice, pictured, others, approximate) {
        value = withContext(Dispatchers.IO) {
            Devices.sources(context, pictured).first().counts.heat(choice.period.from(), Long.MAX_VALUE, choice.app, choice.turned, choice.kind, approximate)
        }
    }
    val basicTouches by produceState(0, version, day, choice, pictured, others) {
        value = withContext(Dispatchers.IO) {
            Devices.sources(context, pictured).first().counts.basicTouches(choice.period.from(), Long.MAX_VALUE, choice.app, choice.turned, choice.kind)
        }
    }
    val apps by produceState(emptyList<String>(), version, day, pictured, others) {
        value = withContext(Dispatchers.IO) { Devices.sources(context, pictured).first().counts.byApp(0, Long.MAX_VALUE).map { it.first } }
    }

    val period = Period.entries[appsPeriod]
    val totals by produceState<List<AppTotals>?>(null, version, day, viewed, others, period, page == Page.APPS) {
        if (page == Page.APPS) value = withContext(Dispatchers.IO) { AppTotals.load(Devices.sources(context, viewed), period) }
    }
    val records by produceState<Records?>(null, version, day, viewed, others, page == Page.RECORDS) {
        if (page == Page.RECORDS) value = withContext(Dispatchers.IO) { Records.load(Devices.sources(context, viewed)) }
    }
    val sums by produceState<Totals?>(null, version, day, viewed, others, page == Page.RECORDS) {
        if (page == Page.RECORDS) value = withContext(Dispatchers.IO) { Totals.load(Devices.sources(context, viewed)) }
    }
    // More of it once someone scrolls back that far.
    var throughDays by rememberSaveable { mutableIntStateOf(Through.DAYS) }
    // Asked again every minute as the version goes up: the reader hands the charger's minutes over as they pass.
    val through by produceState<Through?>(null, version, day, pictured, others, throughDays, page == Page.RECORDS) {
        if (page == Page.RECORDS) value = withContext(Dispatchers.IO) { Through.load(Devices.sources(context, pictured).first(), throughDays) }
    }
    // With its app and period, so the page never shows one app's name over another's counts.
    val detail by produceState<Triple<String, Int, AppDetail>?>(null, version, day, viewed, others, app, appPeriod, approximate) {
        val (a, p) = app to appPeriod
        if (a != null) value = Triple(a, p, withContext(Dispatchers.IO) { AppDetail.load(Devices.sources(context, viewed), a, Period.entries[p], approximate) })
    }

    fun parentOf(p: Page): Page? = when (p) { Page.APP -> appFrom; Page.HOW -> howFrom; else -> p.parent }
    fun openApp(name: String, of: Period) {
        appFrom = page; app = name; appPeriod = of.ordinal
        backwards = false; page = Page.APP
    }
    fun open(to: Page) { if (to == Page.HOW) howFrom = page; backwards = false; page = to }
    fun back() {
        val from = page
        backwards = true
        page = parentOf(from) ?: return
        // Opened again, a page starts at its top; the tabs stay where they were.
        if (from.tab == null) saved.removeState(from)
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

    val icon: @Composable () -> Unit = { ConnectionIcon(CountingState.of(connection, counting, basic)) { sheet = true } }
    val corner: @Composable () -> Unit = {
        if (others.isNotEmpty()) DevicePill(if (page != Page.HEATMAP && viewed == Devices.ALL) null else other ?: self) { picking = true }
        icon()
    }
    // A Surface, not only a background: it also makes text and icons on pages without a Scaffold readable in the dark.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      // Before anything else, once: also for someone who updates, as more keys are new to them.
      if (!howShown) HowScreen(onBack = null, onDone = { Prefs.setHowShown(); scope.launch { Connection.sendLetterChoice() } })
      else Box {
        PredictiveBackPages(
            current = page, previous = parentOf(page) ?: page, canGoBack = page.parent != null, backwards = backwards, onBack = ::back,
        ) { shown ->
            saved.SaveableStateProvider(shown) {
                when (shown) {
                    Page.TODAY -> TodayScreen(
                        today, usageAllowed, corner,
                        onHeatmap = { choice = HeatChoice(null, Period.TODAY); open(Page.HEATMAP) }, onApp = { openApp(it, Period.TODAY) },
                        onReport = { open(Page.REPORT) }, onKeyboard = { open(Page.KEYBOARD) },
                        onUsage = allowUsage, other = other, onDevice = { d -> Devices.view(d.id.takeIf { it != self.id }) },
                    )
                    Page.HEATMAP -> HeatmapScreen(
                        choice, grid, apps, (other ?: self).screenRatio, corner, basicTouches, approximate, Prefs::setApproximate, letters = { LetterCounts(pictured, it, day, connection) },
                    ) { choice = it }
                    Page.APPS -> AppsScreen(
                        totals, period, AppSort.entries[appsSort], usageAllowed, other, corner,
                        onPeriod = { appsPeriod = it.ordinal }, onSort = { appsSort = it.ordinal }, onApp = { openApp(it, period) }, onUsage = allowUsage,
                    )
                    Page.APP -> app?.let { name ->
                        AppScreen(
                            name, detail?.takeIf { it.first == name && it.second == appPeriod }?.third, Period.entries[appPeriod], (other ?: self).screenRatio, mine = viewed == null,
                            onHeatmap = { turned -> choice = HeatChoice(name, Period.entries[appPeriod], turned); open(Page.HEATMAP) }, onBack = ::back,
                        )
                    }
                    Page.REPORT -> ReportScreen(viewed, other, day, ::back)
                    Page.KEYBOARD -> KeyboardScreen(viewed, other, day, connection, ::open, ::back)
                    Page.HOW -> HowScreen(::back, onDone = null)
                    Page.RECORDS -> RecordsScreen(records, sums, through, other, viewed == Devices.ALL, corner, onDays = { if (it > throughDays) throughDays = it })
                    Page.NOT_COUNTED -> NotCountedScreen(::back)
                    Page.DELETE -> DeleteScreen(::back)
                    Page.SETTINGS -> SettingsScreen(connection, counting, basic, icon, ::open)
                    Page.ACCOUNT -> AccountScreen(::open, ::back)
                    Page.BACKUP -> BackupScreen(::back)
                    Page.DEVICES -> DevicesScreen(::back)
                    Page.LOOK -> LookScreen(::back)
                    Page.LOCALIZATION -> LocalizationScreen(::back)
                    Page.COUNTING -> CountingScreen(connection, counting, basic, usageAllowed, allowUsage, onBasicByHand = { open(Page.BASIC) }, ::back)
                    Page.BASIC -> BasicSetupScreen(::back)
                    Page.PRIVACY -> PrivacyScreen(::open, ::back)
                    Page.UPDATES -> UpdatesScreen(::back)
                    Page.ABOUT -> AboutScreen(::back, ::open)
                    Page.FEATURES -> FeaturesScreen(::back)
                    Page.CHANGELOG -> ChangelogScreen(::back)
                }
            }
        }
        page.tab?.let { tab ->
            Dock(tab, { backwards = it.ordinal < tab.ordinal; page = it.page }, Modifier.align(Alignment.BottomCenter))
        }
        if (sheet) ConnectionSheet(connection, counting, basic) { sheet = false; Prefs.setIntroShown() }
        if (picking) DevicesSheet(viewed, others, all = page != Page.HEATMAP, { picking = false }, Devices::view)
        whatsNew?.let { WhatsNewSheet(it) { whatsNew = null } }
        if (offer) BasicOffer(onDismiss = { offer = false }, onByHand = { open(Page.BASIC) })
        // A newer version is offered on Today, once per session, never over another sheet.
        UpdateSheet(onHome = page == Page.TODAY && !sheet && !picking && !offer && whatsNew == null)
      }
    }
}
