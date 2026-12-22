package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs

/** What a finger on a graph does. All in pixels. */
interface GraphTouch {
    /** A finger landed: whatever still moves stops. */
    fun onDown()
    /** Dragged sideways by [dx]; positive is to the right, so to earlier times. */
    fun onDrag(dx: Float)
    /** Let go while moving sideways at [velocity] a second, or standing still (0). */
    fun onRelease(velocity: Float)
    /** Held, then slid to [x]; null once the finger is lifted. */
    fun onHold(x: Float?)
    /** Two fingers around [x] moved apart by [factor]. */
    fun onZoom(factor: Float, x: Float) {}
}

/**
 * Drag sideways, hold and slide, and pinch, on a graph inside a page that scrolls up and down: a finger that moves up or
 * down first is left to the page.
 */
@Composable
fun Modifier.graphTouch(touch: GraphTouch): Modifier {
    val current by rememberUpdatedState(touch)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            current.onDown()
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            fun fingers(e: PointerEvent) = e.changes.count { it.pressed }

            // What it's going to be. True: sideways or two fingers; false: not for the graph; null: time ran out, so held.
            var way = Offset.Zero
            val moves: Boolean? = try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed || c.isConsumed) return@withTimeout false
                        if (fingers(e) > 1) return@withTimeout true
                        velocity.addPosition(c.uptimeMillis, c.position)
                        way = c.position - down.position
                        if (abs(way.x) > viewConfiguration.touchSlop && abs(way.x) > abs(way.y)) { c.consume(); return@withTimeout true }
                        if (abs(way.y) > viewConfiguration.touchSlop) return@withTimeout false
                    }
                    @Suppress("UNREACHABLE_CODE") false
                }
            } catch (e: PointerEventTimeoutCancellationException) {
                null
            }
            when (moves) {
                false -> current.onRelease(0f)
                null -> try {
                    current.onHold(down.position.x + way.x)
                    while (true) {
                        val e = awaitPointerEvent()
                        e.changes.forEach { it.consume() }
                        val c = e.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed) break
                        current.onHold(c.position.x)
                    }
                } finally {
                    // Also when the page goes away under the finger.
                    current.onHold(null)
                    current.onRelease(0f)
                }
                true -> {
                    var pinched = false
                    var speed = 0f
                    try {
                        while (true) {
                            val e = awaitPointerEvent()
                            if (fingers(e) == 0) break
                            if (fingers(e) > 1) {
                                pinched = true
                                val zoom = e.calculateZoom()
                                if (zoom != 1f) current.onZoom(zoom, e.calculateCentroid(useCurrent = false).x)
                            }
                            val pan = e.calculatePan().x
                            if (pan != 0f) current.onDrag(pan)
                            e.changes.firstOrNull { it.id == down.id }?.let { velocity.addPosition(it.uptimeMillis, it.position) }
                            e.changes.forEach { it.consume() }
                        }
                        // After a pinch the last finger's speed says nothing about where to go.
                        if (!pinched) speed = velocity.calculateVelocity().x
                    } finally {
                        current.onRelease(speed)
                    }
                }
            }
        }
    }
}
