package io.github.stephenjoy98.pulse.touch

import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.ln

/**
 * The squares one finger enters between touching and leaving, in screen pixels held upright. Fills in the squares
 * between two reports of a fast swipe. Lives only until the touch is counted.
 */
class CellPath(private val widthPx: Int, private val heightPx: Int) {
    private var cells = IntArray(16)
    private var size = 0
    private var lastX = 0f
    private var lastY = 0f

    fun add(x: Float, y: Float) {
        if (size == 0) enter(x, y) else {
            val step = minOf(widthPx / HeatGrid.COLUMNS.toFloat(), heightPx / HeatGrid.ROWS.toFloat()) / 2
            val steps = ceil(hypot(x - lastX, y - lastY) / step).toInt().coerceAtLeast(1)
            val fromX = lastX
            val fromY = lastY
            for (i in 1..steps) enter(fromX + (x - fromX) * i / steps, fromY + (y - fromY) * i / steps)
        }
        lastX = x
        lastY = y
    }

    private fun enter(x: Float, y: Float) {
        val column = (x / widthPx * HeatGrid.COLUMNS).toInt().coerceIn(0, HeatGrid.COLUMNS - 1)
        val row = (y / heightPx * HeatGrid.ROWS).toInt().coerceIn(0, HeatGrid.ROWS - 1)
        val cell = row * HeatGrid.COLUMNS + column
        if (size > 0 && cells[size - 1] == cell || size >= MOST) return
        if (size == cells.size) cells = cells.copyOf(size * 2)
        cells[size++] = cell
    }

    /** Where the finger went; only where it landed for a tap, which may tremble over an edge. */
    fun cells(kind: GestureKind): IntArray = cells.copyOf(if (kind == GestureKind.SWIPE) size else minOf(size, 1))

    private companion object {
        /** A finger held on a drawing or a game for minutes mustn't fill the memory. */
        const val MOST = 20_000
    }
}

/** The grid all heatmaps are kept in, and the maths to draw them. Plain Kotlin, unit-tested. */
object HeatGrid {
    // About 1 mm on a phone.
    const val COLUMNS = 72
    const val ROWS = 156
    /** Until 0.6 the squares were twice as wide and high; see [finer]. */
    const val OLD_COLUMNS = COLUMNS / 2
    const val OLD_ROWS = ROWS / 2
    const val CELLS = COLUMNS * ROWS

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
        return FloatArray(soft.size) { ln(1 + soft[it] * 8) / ln(1 + top * 8) }
    }

    /**
     * A grid from before 0.7 on today's squares, each count spread over the four that took its square's place. A tap is
     * in one of them; a swipe [passes] through about two. Where in the old square they were isn't known.
     */
    fun finer(old: IntArray, passes: Int): IntArray = IntArray(CELLS).also { grid ->
        for (cell in old.indices) if (old[cell] != 0) {
            val column = cell % OLD_COLUMNS * 2
            val row = cell / OLD_COLUMNS * 2
            // Starting elsewhere from square to square, so the odd ones don't all end up in the same corner.
            val order = intArrayOf(0, COLUMNS + 1, 1, COLUMNS)
            val n = old[cell] * passes
            for (k in 0..3) grid[row * COLUMNS + column + order[(k + cell) % 4]] += n / 4 + if (k < n % 4) 1 else 0
        }
    }

    /** [levels], [columns] wide, with [by] times as many points each way, those between worked out from their neighbours. */
    fun enlarge(levels: FloatArray, columns: Int, by: Int): FloatArray {
        val rows = levels.size / columns
        val wide = columns * by
        return FloatArray(wide * rows * by) { i ->
            val x = ((i % wide + 0.5f) / by - 0.5f).coerceIn(0f, columns - 1f)
            val y = ((i / wide + 0.5f) / by - 0.5f).coerceIn(0f, rows - 1f)
            val c = x.toInt().coerceAtMost(columns - 2)
            val r = y.toInt().coerceAtMost(rows - 2)
            fun across(row: Int) = levels[row * columns + c].let { it + (levels[row * columns + c + 1] - it) * (x - c) }
            across(r).let { it + (across(r + 1) - it) * (y - r) }
        }
    }

    /**
     * The square of a point of the picture as it's shown now, [width] x [height]. A sideways one is turned to
     * ROTATION_90, upright or not is all that's kept; see [sideways] for the way back.
     */
    fun cellOnScreen(x: Float, y: Float, width: Int, height: Int): Int {
        val across = x / width
        val down = y / height
        val (column, row) = if (width > height) (1 - down) to across else across to down
        return (row * ROWS).toInt().coerceIn(0, ROWS - 1) * COLUMNS + (column * COLUMNS).toInt().coerceIn(0, COLUMNS - 1)
    }

    /** The square half a turn away: for a phone held upside down, or sideways to the right. */
    fun halfTurn(cell: Int): Int = CELLS - 1 - cell

    /** An upright grid as seen with the phone sideways (Surface.ROTATION_90): [ROWS] wide, [COLUMNS] high. */
    fun sideways(grid: FloatArray): FloatArray = FloatArray(CELLS) { i ->
        val column = i % ROWS
        val row = i / ROWS
        grid[column * COLUMNS + (COLUMNS - 1 - row)]
    }
}
