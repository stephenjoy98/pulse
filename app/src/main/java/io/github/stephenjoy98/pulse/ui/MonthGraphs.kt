package io.github.stephenjoy98.pulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stephenjoy98.pulse.data.Battery
import io.github.stephenjoy98.pulse.data.DayLine
import io.github.stephenjoy98.pulse.data.Level

/** A bar for each day of a month, the highest in its own colour; a stub where [values] has none. */
@Composable
internal fun MonthBars(values: List<Float?>, colour: Color) {
    val none = greys().unused
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val step = size.width / values.size
        val gap = 3.dp.toPx()
        val most = values.maxOf { it ?: 0f }
        val highest = if (most > 0) values.indexOf(most) else -1
        values.forEachIndexed { i, value ->
            val h = if (value == null || most <= 0) 3.dp.toPx() else maxOf(value / most * size.height, 2.dp.toPx())
            val round = CornerRadius(minOf(3.dp.toPx(), h))
            val left = i * step + gap / 2
            val bar = Path().apply { addRoundRect(RoundRect(Rect(left, size.height - h, left + step - gap, size.height), round, round, CornerRadius.Zero, CornerRadius.Zero)) }
            drawPath(bar, if (value == null) none else if (i == highest) HighestColour else colour)
        }
    }
}

/** An outlined capsule for each day of a month, upright with midnight at the top, and a stripe for each time it was on. */
@Composable
internal fun MonthCapsules(days: List<DayLine>, colour: Color) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val greys = greys()
    Canvas(Modifier.fillMaxWidth().height(118.dp)) {
        val step = (size.width - GUTTER.toPx()) / days.size
        val line = 1.dp.toPx()
        val wide = step - 2.dp.toPx()
        days.forEachIndexed { i, day ->
            val left = i * step + 1.dp.toPx()
            val capsule = Path().apply { addRoundRect(RoundRect(Rect(left, line / 2, left + wide, size.height - line / 2), CornerRadius(wide / 2))) }
            clipPath(capsule) {
                drawRect(greys.unused)
                for (s in day.stretches) {
                    val top = day.share(s.from) * size.height
                    val h = day.share(s.to) * size.height - top
                    drawRect(if (s.on) colour else greys.off, Offset(left, top), Size(wide, if (s.on) maxOf(h, line) else h))
                }
            }
            drawPath(capsule, if (day.isToCome) greys.later else greys.outline, style = Stroke(line))
        }
        for ((share, label) in listOf(0f to "00", 0.5f to "12", 1f to "24")) {
            val text = measurer.measure(label, style, maxLines = 1)
            drawText(text, topLeft = Offset(size.width - text.size.width, share * (size.height - text.size.height)))
        }
    }
}

/** From the battery's lowest to its highest on each of [days]. */
@Composable
internal fun MonthLevels(days: List<DayLine>, lines: List<List<Level>>) {
    val measurer = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(color = c.onSurfaceVariant)
    val ranges = remember(days, lines) { days.map { Battery.range(lines, it.start, it.end) } }
    Canvas(Modifier.fillMaxWidth().height(94.dp)) {
        val width = size.width - GUTTER.toPx()
        val high = 10.dp.toPx()
        val low = size.height - 10.dp.toPx()
        fun y(percent: Double) = (low - percent / 100 * (low - high)).toFloat()
        scaleLines(measurer, style, c.outlineVariant, listOf("0%", "50%", "100%"), width) { low - it * (low - high) }
        val colours = levelBrush(low, high)
        val step = width / days.size
        val gap = 3.dp.toPx()
        ranges.forEachIndexed { i, range ->
            if (range == null) return@forEachIndexed
            // Full all day is still something to see.
            val h = maxOf(y(range.first) - y(range.second), 4.dp.toPx())
            val top = y(range.second).coerceAtMost(low - h)
            // As a path: the colours have to stay where they are on the scale, not begin at each bar.
            drawPath(Path().apply { addRoundRect(RoundRect(Rect(i * step + gap / 2, top, (i + 1) * step - gap / 2, top + h), CornerRadius(3.dp.toPx()))) }, colours)
        }
    }
}

/** The first of each week and the last of a month's [count] days under its bars, which end [gutter] before the edge. */
@Composable
internal fun DaysAxis(count: Int, gutter: TextUnit) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val height = with(LocalDensity.current) { 22.sp.toDp() }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val step = (size.width - gutter.toPx()) / count
        for (day in listOf(1, 8, 15, 22, count)) {
            val text = measurer.measure("$day", style, maxLines = 1, softWrap = false)
            drawText(text, topLeft = Offset(((day - 0.5f) * step - text.size.width / 2f).coerceIn(0f, size.width - text.size.width), 4.dp.toPx()))
        }
    }
}
