package io.github.stephenjoy98.pulse.basic

import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.GestureKind
import io.github.stephenjoy98.pulse.touch.HeatGrid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Basic mode as the rest of the app sees it. It counts while Shevery isn't connected: after a restart, until wireless
 * debugging is back. [BasicService] does the counting; its totals wait here until the collector stores them.
 */
object Basic {
    private val _on = MutableStateFlow(false)
    /** Whether Android lets Basic mode run. It then starts by itself, also after a restart. */
    val on: StateFlow<Boolean> = _on
    private val _active = MutableStateFlow(false)
    /** Whether it's counting now. */
    val active: StateFlow<Boolean> = _active

    @Volatile private var service: BasicService? = null
    private var buckets = LinkedHashMap<BucketKey, Bucket>()

    // For the report, since the app's process started.
    private val total = Bucket()
    private var placed = 0
    private var lockedOut = 0
    private var passwordsOut = 0

    internal fun connected(service: BasicService?) {
        this.service = service
        if (service == null) _active.value = false
        _on.value = service != null
    }

    internal fun counting(active: Boolean) { _active.value = active }

    @Synchronized internal fun leftOut(password: Boolean) { if (password) passwordsOut++ else lockedOut++ }

    @Synchronized internal fun add(key: BucketKey, gesture: GestureKind, cell: Int) {
        val cells = if (cell in 0 until HeatGrid.CELLS) intArrayOf(cell) else IntArray(0)
        placed += cells.size
        buckets.getOrPut(key) { Bucket() }.add(gesture, 0.0, 0, cells)
        total.add(gesture, 0.0, 0, cells)
    }

    /** What was counted since the last time. */
    @Synchronized fun take(): Map<BucketKey, Bucket> = buckets.also { buckets = LinkedHashMap() }

    /**
     * Turns Basic mode on through Shevery, without Android's settings. False if that isn't possible now: then only the
     * person can, in Android's accessibility settings.
     */
    suspend fun turnOn(): Boolean = on.value || Connection.allowBasic() && withTimeoutOrNull(START_MS) { on.first { it } } != null

    /** Takes the access back, as switching it off in Android's settings would. */
    fun turnOff() { service?.disableSelf() }

    @Synchronized fun report(): String =
        "Basic mode: ${if (_active.value) "counting" else if (_on.value) "waiting" else "off"}, offered ${Prefs.basicOffered}, taps ${total.taps}, " +
            "long presses ${total.longPresses}, swipes ${total.swipes}, with a place $placed, left out: lock screen $lockedOut, passwords $passwordsOut"

    private const val START_MS = 6000L
}
