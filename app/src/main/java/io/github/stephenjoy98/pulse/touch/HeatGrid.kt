package io.github.stephenjoy98.pulse.touch

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.ln

/**
 * Touch counts per small square of the screen: all Pulse keeps of where a finger was. No order and no times, so what
 * was typed can't be read back from it.
 */
class HeatGrid(private val widthPx: Int, private val heightPx: Int) {
    val counts = IntArray(COLUMNS * ROWS)
    private val lastCell = IntArray(MAX_FINGERS) { -1 }
    private val lastX = FloatArray(MAX_FINGERS)
    private val lastY = FloatArray(MAX_FINGERS)

    /** Counts each square a finger enters once, filling in the squares between two reports of a fast swipe. */
    fun add(finger: Int, x: Float, y: Float, first: Boolean) {
        if (finger !in 0 until MAX_FINGERS) return
        if (first) {
            lastCell[finger] = -1
            enter(finger, x, y)
        } else {
            val fromX = lastX[finger]
            val fromY = lastY[finger]
            val step = minOf(widthPx / COLUMNS.toFloat(), heightPx / ROWS.toFloat()) / 2
            val steps = ceil(hypot(x - fromX, y - fromY) / step).toInt().coerceAtLeast(1)
            for (i in 1..steps) enter(finger, fromX + (x - fromX) * i / steps, fromY + (y - fromY) * i / steps)
        }
        lastX[finger] = x
        lastY[finger] = y
    }

    private fun enter(finger: Int, x: Float, y: Float) {
        val column = (x / widthPx * COLUMNS).toInt().coerceIn(0, COLUMNS - 1)
        val row = (y / heightPx * ROWS).toInt().coerceIn(0, ROWS - 1)
        val cell = row * COLUMNS + column
        if (cell != lastCell[finger]) counts[cell]++
        lastCell[finger] = cell
    }

    companion object {
        const val COLUMNS = 36
        const val ROWS = 78
        private const val MAX_FINGERS = 20

        /**
         * [counts] smoothed and brought to 0..1 for drawing. Logarithmic, because the keyboard and the navigation bar
         * get so many touches that everything else would vanish on a straight scale.
         */
        fun smooth(counts: IntArray): FloatArray {
            val kernel = floatArrayOf(0.06f, 0.24f, 0.4f, 0.24f, 0.06f)
            fun pass(from: FloatArray, across: Boolean) = FloatArray(from.size) { i ->
                val column = i % COLUMNS
                val row = i / COLUMNS
                var sum = 0f
                for (k in -2..2) {
                    val c = if (across) column + k else column
                    val r = if (across) row else row + k
                    if (c in 0 until COLUMNS && r in 0 until ROWS) sum += from[r * COLUMNS + c] * kernel[k + 2]
                }
                sum
            }
            val soft = pass(pass(FloatArray(counts.size) { counts[it].toFloat() }, across = true), across = false)
            val top = soft.maxOrNull() ?: 0f
            if (top <= 0f) return soft
            return FloatArray(soft.size) { ln(1 + soft[it] * 4) / ln(1 + top * 4) }
        }
    }
}
