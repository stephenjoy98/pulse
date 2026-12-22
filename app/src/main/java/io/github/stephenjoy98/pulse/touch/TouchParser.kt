package io.github.stephenjoy98.pulse.touch

import kotlin.math.hypot

/** What one finger did between touching the screen and leaving it. */
enum class GestureKind { TAP, LONG_PRESS, SWIPE }

/** One finished touch. Positions and [distance] are in screen pixels, screen held upright. */
data class Gesture(val kind: GestureKind, val x: Float, val y: Float, val distance: Float, val durationMs: Long)

/** The ranges a touchscreen reports; often finer than the screen's pixels (0–4095 on many Samsungs). */
data class TouchRange(val minX: Int, val maxX: Int, val minY: Int, val maxY: Int)

/**
 * Turns the kernel's raw touch events (multi-touch protocol B, see
 * https://docs.kernel.org/input/multi-touch-protocol.html) into gestures. Plain Kotlin, so it's unit-tested.
 *
 * A "slot" is a finger. The kernel only sends what changed, so a second tap on exactly the same spot comes without
 * coordinates: each slot must remember its last ones.
 *
 * @param slop how far (px) a finger may move and still count as a tap, as Android's own touch slop
 */
class TouchParser(
    private val range: TouchRange,
    private val widthPx: Int,
    private val heightPx: Int,
    private val slop: Float,
    private val listener: Listener,
) {
    interface Listener {
        /** A finger touched. Return false to leave the whole touch out (the phone is locked). */
        fun onDown(): Boolean
        /** The finger is at ([x], [y]); called for the first contact and each move, only for touches let in. */
        fun onPoint(finger: Int, x: Float, y: Float, first: Boolean)
        fun onGesture(gesture: Gesture)
    }

    private class Slot {
        var rawX = 0
        var rawY = 0
        var touching = false // what the kernel says
        var palm = false
        var active = false // a touch we're following
        var counted = false
        var startMs = 0L
        var startX = 0f
        var startY = 0f
        var x = 0f
        var y = 0f
        var distance = 0f
        var furthest = 0f
        var dirty = false
    }

    private val slots = Array(MAX_FINGERS) { Slot() }
    private var slot = 0
    private var dropping = false

    /** Position reports while a finger was down, and for how long: together the screen's touch rate. */
    var reports = 0L
        private set

    /** Times the kernel's queue overflowed and events were lost. */
    var overflows = 0
        private set

    val fingersDown: Int get() = slots.count { it.active }

    fun event(type: Int, code: Int, value: Int, timeMs: Long) {
        if (type == EV_SYN && code == SYN_DROPPED) {
            overflows++
            dropping = true
            return
        }
        if (dropping) {
            // Everything up to the next report is incomplete. Forget the touches in progress: their end may be lost.
            if (type == EV_SYN && code == SYN_REPORT) {
                dropping = false
                slots.forEach { it.active = false; it.touching = false; it.dirty = false }
            }
            return
        }
        when (type) {
            EV_ABS -> if (code == ABS_MT_SLOT) slot = value else slots.getOrNull(slot)?.let { s ->
                when (code) {
                    ABS_MT_TRACKING_ID -> { s.touching = value >= 0; if (value >= 0) s.palm = false }
                    ABS_MT_POSITION_X -> s.rawX = value
                    ABS_MT_POSITION_Y -> s.rawY = value
                    ABS_MT_TOOL_TYPE -> s.palm = value == MT_TOOL_PALM
                    else -> return
                }
                s.dirty = true
            }
            EV_SYN -> if (code == SYN_REPORT) report(timeMs)
        }
    }

    private fun report(timeMs: Long) {
        var moved = false
        slots.forEachIndexed { finger, s ->
            if (!s.dirty) return@forEachIndexed
            s.dirty = false
            when {
                s.palm -> s.active = false
                s.touching && !s.active -> { begin(finger, s, timeMs); moved = true }
                s.touching -> { move(finger, s); moved = true }
                s.active -> end(s, timeMs)
            }
        }
        if (moved) reports++
    }

    private fun begin(finger: Int, s: Slot, timeMs: Long) {
        s.active = true
        s.startMs = timeMs
        s.x = toX(s.rawX)
        s.y = toY(s.rawY)
        s.startX = s.x
        s.startY = s.y
        s.distance = 0f
        s.furthest = 0f
        s.counted = listener.onDown()
        if (s.counted) listener.onPoint(finger, s.x, s.y, first = true)
    }

    private fun move(finger: Int, s: Slot) {
        val x = toX(s.rawX)
        val y = toY(s.rawY)
        s.distance += hypot(x - s.x, y - s.y)
        s.furthest = maxOf(s.furthest, hypot(x - s.startX, y - s.startY))
        s.x = x
        s.y = y
        if (s.counted) listener.onPoint(finger, x, y, first = false)
    }

    private fun end(s: Slot, timeMs: Long) {
        s.active = false
        if (!s.counted) return
        val held = timeMs - s.startMs
        val kind = when {
            s.furthest > slop -> GestureKind.SWIPE
            held >= LONG_PRESS_MS -> GestureKind.LONG_PRESS
            else -> GestureKind.TAP
        }
        // A resting finger trembles; only a swipe has travelled.
        val distance = if (kind == GestureKind.SWIPE) s.distance else 0f
        listener.onGesture(Gesture(kind, s.startX, s.startY, distance, held))
    }

    private fun toX(raw: Int) = scale(raw, range.minX, range.maxX, widthPx)
    private fun toY(raw: Int) = scale(raw, range.minY, range.maxY, heightPx)

    private fun scale(raw: Int, min: Int, max: Int, px: Int): Float =
        ((raw - min).toFloat() / (max - min + 1).coerceAtLeast(1) * px).coerceIn(0f, px - 1f)

    companion object {
        /** Android's default long-press time (ViewConfiguration), which people can change in accessibility settings. */
        const val LONG_PRESS_MS = 400L
        private const val MAX_FINGERS = 20

        // From linux/input-event-codes.h
        const val EV_SYN = 0
        const val EV_ABS = 3
        const val SYN_REPORT = 0
        const val SYN_DROPPED = 3
        const val ABS_MT_SLOT = 0x2f
        const val ABS_MT_POSITION_X = 0x35
        const val ABS_MT_POSITION_Y = 0x36
        const val ABS_MT_TOOL_TYPE = 0x37
        const val ABS_MT_TRACKING_ID = 0x39
        private const val MT_TOOL_PALM = 2
    }
}
