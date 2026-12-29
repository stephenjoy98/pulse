package io.github.stephenjoy98.pulse

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import io.github.stephenjoy98.pulse.touch.ITouchReader
import io.github.stephenjoy98.pulse.touch.TouchReader
import io.github.stephenjoy98.pulse.touch.TouchService
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.pulse.basic.BasicService
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Usage
import io.github.stephenjoy98.pulse.touch.Batch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

/**
 * The way to [TouchService] through Shevery (or Shizuku: the same protocol). Shevery finds the app by its permissions
 * and hands it a connection when it starts; then the person allows it once; then our service is started.
 */
object Connection {
    /** How far along we are. */
    enum class Step { NO_SERVER, NO_PERMISSION, STARTING, FAILED, READY }

    data class State(val step: Step = Step.NO_SERVER, val denied: Boolean = false, val status: Bundle? = null, val error: String? = null, val startLog: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    @Volatile private var reader: ITouchReader? = null

    // Shevery doesn't say when the reader's process fails to start, so give up waiting after a while.
    private val main = Handler(Looper.getMainLooper())
    private val giveUp = Runnable {
        if (reader == null) {
            _state.update { it.copy(step = Step.FAILED, error = "No answer from the reader after ${START_TIMEOUT_MS / 1000} s") }
            thread { startLog().let { log -> _state.update { it.copy(startLog = log) } } }
        }
    }

    // A daemon outlives the app, which is the point: it counts while other apps are in front. The version makes an
    // update replace a service still running the old code.
    private val args = Shizuku.UserServiceArgs(ComponentName(BuildConfig.APPLICATION_ID, TouchService::class.java.name))
        .daemon(true).processNameSuffix("touch").tag("touch").debuggable(false).version(BuildConfig.VERSION_CODE)

    private val service = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            main.removeCallbacks(giveUp)
            reader = ITouchReader.Stub.asInterface(binder)
            _state.update { it.copy(step = Step.READY, error = null) }
            // Also after a restart: Shevery wakes the app once it runs, so counting goes on by itself.
            if (Prefs.counting.value) scope.launch { start() }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            reader = null
            // Not STARTING: nothing starts it until the next check, and Basic mode should count meanwhile.
            _state.update { it.copy(step = if (Shizuku.pingBinder()) Step.FAILED else Step.NO_SERVER, error = "The reader process ended") }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var app: Context

    fun init(context: Context) {
        app = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky { check() }
        Shizuku.addBinderDeadListener {
            reader = null
            _state.update { State(error = it.error) }
        }
        Shizuku.addRequestPermissionResultListener { _, result ->
            if (result == PackageManager.PERMISSION_GRANTED) check()
            else _state.update { it.copy(step = Step.NO_PERMISSION, denied = true) }
        }
    }

    /** Moves on to the next step if it can. */
    fun check() {
        if (reader != null) return
        try {
            when {
                !Shizuku.pingBinder() -> _state.update { it.copy(step = Step.NO_SERVER) }
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> _state.update { it.copy(step = Step.NO_PERMISSION) }
                else -> {
                    _state.update { it.copy(step = Step.STARTING, denied = false, error = null, startLog = null) }
                    main.removeCallbacks(giveUp)
                    main.postDelayed(giveUp, START_TIMEOUT_MS)
                    Shizuku.bindUserService(args, service)
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(error = e.toString()) }
        }
    }

    /** Throws away a reader that never answered and starts a new one. */
    fun retry() {
        runCatching { Shizuku.unbindUserService(args, service, true) }
        reader = null
        check()
    }

    /** Has Shevery ask the person whether Pulse may use it. */
    fun requestPermission() {
        try {
            Shizuku.requestPermission(1)
        } catch (e: Exception) {
            _state.update { it.copy(error = e.toString()) }
        }
    }

    /** Waits until the reader answers, at most [ms]. Returns whether it does. */
    suspend fun awaitReady(ms: Long): Boolean = withTimeoutOrNull(ms) { state.first { it.step == Step.READY } } != null

    /** Turns counting on or off for good. Returns whether it worked. */
    suspend fun setCounting(on: Boolean): Boolean {
        val worked = if (on) start() || Basic.on.value else call { it.stop(); true }
        // Off is off even when the reader can't be reached: it won't be started again.
        if (worked || !on) Prefs.setCounting(on)
        refresh()
        return worked || !on
    }

    /** Starts the reader, or leaves it if it's running. */
    private suspend fun start(): Boolean = call { reader ->
        // The touchscreen doesn't turn with the picture, so it needs the screen's size as held upright.
        val display = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val m = DisplayMetrics()
        @Suppress("DEPRECATION") display.getRealMetrics(m)
        val turned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        val width = if (turned) m.heightPixels else m.widthPixels
        val height = if (turned) m.widthPixels else m.heightPixels
        sendLetterChoice(reader)
        val error = reader.start(width, height, m.density, m.xdpi)
        _state.update { it.copy(error = error, status = reader.status()) }
        error == null
    }

    private fun sendLetterChoice(reader: ITouchReader) =
        reader.letters(Prefs.countLetters.value && Prefs.howShown.value, Prefs.notCounted.value.toTypedArray())

    /** Tells the reader whether to count letters, and in which apps not to. Without a reader it's told when it starts. */
    suspend fun sendLetterChoice() { call { sendLetterChoice(it); true } }

    /** The reader's next totals, or null when there are none or it can't be reached. */
    fun take(): Batch? = runCatching { reader?.take()?.let(Batch::fromBytes) }.getOrNull()

    /** Tells the reader batch [id] is stored. */
    fun taken(id: Long): Boolean = runCatching { reader!!.taken(id) }.isSuccess

    /** Has the reader give Pulse usage access, as Android's own settings page would. */
    suspend fun allowUsageAccess(): Boolean = call { it.allowUsageAccess(BuildConfig.APPLICATION_ID); Usage.allowed(app) }

    /** Has the reader let Basic mode run, as Android's accessibility settings would. */
    suspend fun allowBasic(): Boolean = call { it.allowAccessibility(ComponentName(app, BasicService::class.java).flattenToString()); true }

    /** Asks how the reader is doing; pages do this while they're open. */
    suspend fun refresh() {
        if (reader != null) call { reader ->
            val status = reader.status()
            _state.update { it.copy(status = status, error = status.getString(TouchReader.ERROR) ?: it.error) }
            true
        }
    }

    private suspend fun call(block: (ITouchReader) -> Boolean): Boolean = withContext(Dispatchers.IO) {
        val r = reader ?: return@withContext false
        try {
            block(r)
        } catch (e: Exception) {
            _state.update { it.copy(error = e.toString()) }
            false
        }
    }

    /**
     * What Shevery logged about starting the reader: only its own few tags, no other app's lines. The library keeps
     * running a command to itself (newProcess is private), hence the reflection; if that changes, the report says so.
     */
    private fun startLog(): String = try {
        val run = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        run.isAccessible = true
        val command = arrayOf("logcat", "-d", "-v", "time", "-t", "60", "ShizukuServiceStarter:V", "UserServiceManager:V", "UserServiceRecord:V", "UserService:V", "*:S")
        (run.invoke(null, command, null, null) as Process).inputStream.bufferedReader().readText().takeLast(6000)
    } catch (e: Exception) {
        "couldn't be read: ${e.cause ?: e}"
    }

    private const val START_TIMEOUT_MS = 20_000L

    /** What Shevery runs as, for the report. */
    fun serverInfo(): String = runCatching {
        "uid ${Shizuku.getUid()}, API ${Shizuku.getVersion()}, ${Shizuku.getSELinuxContext()}"
    }.getOrElse { "not connected" }
}
