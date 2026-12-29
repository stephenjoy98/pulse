package io.github.stephenjoy98.pulse.basic

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.data.Collector
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.PasswordBox
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Counts touches with Android's accessibility access while Shevery isn't connected. Android starts it by itself, also
 * after a restart, once the phone is unlocked. While the exact reader counts, this only waits: it has no window and gets
 * no events, so nothing is counted twice.
 *
 * - *That* the screen was touched comes from a window of one invisible pixel that asks to be told of touches outside it
 *   (FLAG_WATCH_OUTSIDE_TOUCH). Android tells it of every first finger that lands, but blanks where in other apps.
 * - *Where* comes from the button the app then says was pressed or the list it says was scrolled: the middle of it.
 *
 * It asks for the window in front, whether a password box is open and where the pressed button is. The events also carry
 * text; that's never looked at.
 */
class BasicService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val screen by lazy { getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }

    /** Asking an app something can take a while, so that and the counting have a thread of their own. */
    private val thread = HandlerThread("basic").apply { start() }
    private val worker = Handler(thread.looper)
    private val counter = BasicCounter { scene, gesture, cell ->
        Basic.add(BucketKey(TouchReader.hourOf(System.currentTimeMillis()), scene.app, scene.turned, basic = true), gesture, cell)
        if (Log.isLoggable(TAG, Log.VERBOSE)) Log.v(TAG, "$gesture ${if (cell < 0) "without a place" else "at ${cell % HeatGrid.COLUMNS}, ${cell / HeatGrid.COLUMNS}"}")
    }

    /** Which app a window is of; a window never changes hands. Used on [worker] only. */
    private val apps = object : LinkedHashMap<Int, String>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>) = size > 50
    }
    private var pixel: View? = null
    private var ended = false

    override fun onServiceConnected() {
        Basic.connected(this)
        scope.launch {
            combine(Connection.state, Prefs.counting) { connection, counting -> counting && connection.step in WITHOUT }.distinctUntilChanged().collectLatest { needed ->
                if (needed) {
                    // When Pulse itself starts, Shevery needs a moment to hand over a reader that may already be counting.
                    delay(SETTLE_IN_MS)
                    begin()
                    // Totals wait in memory, so at most this much is lost if the phone is switched off.
                    while (true) {
                        delay(STORE_MS)
                        Collector.collect(applicationContext)
                    }
                } else if (pixel != null) {
                    end()
                    delay(1000)
                    Collector.collect(applicationContext)
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun begin() {
        if (pixel != null) return
        val view = View(this)
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) event.eventTime.let { at -> worker.post { touched(at) } }
            false
        }
        val at = WindowManager.LayoutParams(
            1, 1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; title = "Pulse Basic mode" }
        try {
            getSystemService(WindowManager::class.java).addView(view, at)
        } catch (e: Exception) {
            Log.w(TAG, "No window for touches", e)
            return
        }
        pixel = view
        listen(EVENTS)
        Basic.counting(true)
    }

    private fun end() {
        val view = pixel ?: return
        pixel = null
        runCatching { getSystemService(WindowManager::class.java).removeViewImmediate(view) }
        listen(0)
        Basic.counting(false)
        worker.post { counter.settle(SystemClock.uptimeMillis(), all = true); apps.clear() }
    }

    private fun listen(events: Int) {
        val info: AccessibilityServiceInfo = serviceInfo ?: return
        info.eventTypes = events
        serviceInfo = info
    }

    /** A finger landed. Called on [worker], like everything below. */
    private fun touched(at: Long) {
        val late = SystemClock.uptimeMillis() - at > LATE_MS
        if (keyguard.isKeyguardLocked) return Basic.leftOut(password = false)
        val windows = runCatching { windows }.getOrDefault(emptyList())
        val password = if (windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }) passwordBox() else false
        if (password == true) return Basic.leftOut(password = true)
        val turned = screen.rotation.let { it == Surface.ROTATION_90 || it == Surface.ROTATION_270 }
        // Asked late, a password box may be closed again: then it can't be ruled out, so where it was isn't kept.
        counter.touched(at, BasicScene(appIn(windows) ?: TouchReader.UNKNOWN_APP, turned, mayPlace = password == false && !late))
        worker.postDelayed({ counter.settle(SystemClock.uptimeMillis()) }, BasicCounter.WAIT_MS + BasicCounter.LATE_MS + 100)
    }

    /** Whether the box being typed in is for a password; null when the app doesn't say. */
    private fun passwordBox(): Boolean? = runCatching { findFocus(AccessibilityNodeInfo.FOCUS_INPUT) }.getOrNull()?.let { it.isPassword || PasswordBox.isPassword(it.inputType) }

    private fun appIn(windows: List<AccessibilityWindowInfo>): String? {
        // From the front to the back. Over them may be the notifications or the keyboard, which aren't apps.
        val of = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val window = of.firstOrNull { it.isFocused } ?: of.firstOrNull { it.isActive } ?: of.firstOrNull() ?: return null
        return apps[window.id] ?: runCatching { window.root?.packageName?.toString() }.getOrNull()?.also { apps[window.id] = it }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (pixel == null) return
        // Android takes the event back when this returns.
        @Suppress("DEPRECATION") val copy = AccessibilityEvent.obtain(event)
        worker.post { runCatching { told(copy) } }
    }

    private fun told(event: AccessibilityEvent) {
        val app = event.packageName?.toString()
        val told = when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> Told.PRESSED
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> Told.HELD
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> Told.SCROLLED
            else -> {
                if (app != null && event.windowId >= 0) apps[event.windowId] = app
                return
            }
        }
        if (!counter.wants(event.eventTime, told, app)) return
        val source = event.source
        // A text box scrolls while someone types in it.
        if (told == Told.SCROLLED && source?.isEditable == true) return
        counter.told(event.eventTime, told, app, source?.let(::cellOf) ?: -1)
    }

    /** The square in the middle of [node], or -1. */
    private fun cellOf(node: AccessibilityNodeInfo): Int {
        val size = Point().also { @Suppress("DEPRECATION") screen.getRealSize(it) }
        val box = Rect().also(node::getBoundsInScreen)
        if (!box.intersect(0, 0, size.x, size.y)) return -1
        return HeatGrid.cellOnScreen(box.exactCenterX(), box.exactCenterY(), size.x, size.y)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        gone()
        return false
    }

    override fun onDestroy() {
        gone()
        super.onDestroy()
    }

    /** Android calls both onUnbind and onDestroy, and only the first may clean up: after that the thread has ended. */
    private fun gone() {
        if (ended) return
        ended = true
        end()
        Basic.connected(null)
        scope.cancel()
        thread.quitSafely()
    }

    private companion object {
        const val TAG = "PulseBasic"
        /** The steps in which the exact reader can't be counting. */
        val WITHOUT = setOf(Connection.Step.NO_SERVER, Connection.Step.NO_PERMISSION, Connection.Step.FAILED)
        const val EVENTS = AccessibilityEvent.TYPE_VIEW_CLICKED or AccessibilityEvent.TYPE_VIEW_LONG_CLICKED or
            AccessibilityEvent.TYPE_VIEW_SCROLLED or AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        const val SETTLE_IN_MS = 4000L
        const val STORE_MS = 15_000L
        const val LATE_MS = 300L
    }
}
