package io.github.stephenjoy98.pulse.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Span
import io.github.stephenjoy98.pulse.data.Total
import io.github.stephenjoy98.pulse.data.Totals
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One of the three things that are added up. */
private class Sum(val icon: Int, val title: String, val of: (Total) -> Double, val scale: (Double) -> Scale, val text: (Double) -> String)

private val SUMS = listOf(
    Sum(R.drawable.ic_route, "Finger travel", { it.metres }, Scale::metres, ::distance),
    Sum(R.drawable.ic_schedule, "Screen time", { it.ms.toDouble() }, Scale::time, { hours(it.toLong()) }),
    Sum(R.drawable.ic_lock, "Unlocks", { it.unlocks.toDouble() }, Scale::count, { number(it.roundToInt()) }),
)

/** Like [duration], but minutes no longer matter from a hundred hours on, and zero is a time too. */
private fun hours(ms: Long) = if (ms >= 360_000_000) "${number((ms / 3_600_000).toInt())} h" else if (ms < 60_000) "0 min" else duration(ms)

/** Finger travel, screen time and unlocks per day, week, month or year as bars that can be scrolled, or of all time. */
@Composable
fun TotalsSection(totals: Totals) {
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    ConnectedButtonGroup(Span.entries.map { it.label } + "All", chosen, { chosen = it }, Modifier.fillMaxWidth(), showCheck = false)
    Spacer(Modifier.height(12.dp))
    Crossfade(chosen, animationSpec = effectsSpring(), label = "totals") { i ->
        val span = Span.entries.getOrNull(i)
        if (span != null) SpanGraphs(totals, span)
        else Tiles(SUMS.map { sum ->
            {
                val all = sum.of(totals.all)
                val since = totals.since(sum.of)
                RecordRow(
                    sum.icon, sum.title,
                    if (since == null) "Nothing yet" else "Since ${since.format(DATE)} · ${sum.text(all / totals.daysFrom(since))} a day", sum.text(all),
                )
            }
        })
    }
}

/** How many bars fit next to each other. */
private val Span.shown get() = when (this) { Span.DAY -> 14; Span.WEEK, Span.MONTH -> 12; Span.YEAR -> 6 }

@Composable
private fun SpanGraphs(totals: Totals, span: Span) {
    val bars = remember(totals, span) { totals.of(span) }
    val shown = span.shown
    // How many bars it's scrolled back from the newest.
    var back by remember(span) { mutableFloatStateOf(0f) }
    val furthest = maxOf(bars.size - shown, 0).toFloat()
    val first by remember(span, bars) { derivedStateOf { bars.size - shown - back.roundToInt() } }
    var held by remember(span) { mutableStateOf<Float?>(null) }
    var plot by remember { mutableFloatStateOf(1f) }
    // The bar under the finger, from the oldest one.
    val picked by remember(span, bars) {
        derivedStateOf { held?.let { x -> floor(bars.size - shown - back + x / plot * shown).toInt().coerceIn(maxOf(first, 0), first + shown - 1).coerceAtMost(bars.lastIndex) } }
    }
    val today = LocalDate.now()
    fun start(i: Int) = span.plus(today, i - bars.lastIndex)

    val scope = rememberCoroutineScope()
    val haptic = rememberHaptic()
    val decay = rememberSplineBasedDecay<Float>()
    val gutter = with(LocalDensity.current) { GUTTER.toPx() }
    var moving by remember(span) { mutableStateOf<Job?>(null) }
    fun go(to: Float) { moving?.cancel(); moving = scope.launch { animate(back, to.coerceIn(0f, furthest), animationSpec = effectsSpring()) { v, _ -> back = v } } }
    val touch = object : GraphTouch {
        override fun onDown() { moving?.cancel() }
        override fun onDrag(dx: Float) { back = (back + dx / plot * shown).coerceIn(0f, furthest) }
        override fun onRelease(velocity: Float) {
            // Rolls on as a list would, and comes to rest on whole bars.
            val rest = decay.calculateTargetValue(0f, velocity) / plot * shown
            go((back + rest).coerceIn(0f, furthest).roundToInt().toFloat())
        }
        override fun onHold(x: Float?) {
            val before = picked
            if (x != null && held == null) haptic(Haptic.LONG_PRESS)
            held = x
            if (x != null && before != null && before != picked) haptic(Haptic.STEP)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        val at = picked
        val grey = MaterialTheme.colorScheme.onSurfaceVariant
        val visible = (0 until shown).mapNotNull { bars.getOrNull(first + it) }
        val whole = visible.fold(Total(), Total::plus)
        Column(Modifier.padding(18.dp)) {
            GraphHead(40) {
                if (at != null) Pill { Text(name(span, start(at), today), fontWeight = FontWeight.SemiBold) }
                else Text(rangeName(span, start(first), start(first + shown - 1), today), style = MaterialTheme.typography.bodyMedium, color = grey)
            }
            Column(
                Modifier.graphTouch(touch).onSizeChanged { plot = maxOf(it.width - gutter, 1f) }.clearAndSetSemantics {
                    contentDescription = rangeName(span, start(first), start(first + shown - 1), today) + ". " + SUMS.joinToString { "${it.title} ${it.text(it.of(at?.let(bars::get) ?: whole))}" }
                    customActions = listOf(
                        CustomAccessibilityAction("Earlier") { go(back + shown); true },
                        CustomAccessibilityAction("Later") { go(back - shown); true },
                    )
                },
            ) {
                for (sum in SUMS) {
                    GraphTitle(sum.icon, sum.title, sum.text(sum.of(at?.let(bars::get) ?: whole)))
                    val scale = sum.scale(visible.maxOfOrNull(sum.of) ?: 0.0)
                    val top by animateFloatAsState(scale.top.toFloat(), effectsSpring(), label = "top")
                    BarsGraph(bars.size, { sum.of(bars[it]).toFloat() }, { top }, scale.labels, shown, { back }, at)
                }
                Labels(span, bars.size, shown, { back }, at, ::start)
            }
        }
    }
}

/** "9 to 22 December", "January to December 2026". */
internal fun rangeName(span: Span, from: LocalDate, last: LocalDate, today: LocalDate): String {
    val to = minOf(span.plus(last, 1).minusDays(1), today)
    fun f(d: LocalDate, pattern: String) = d.format(DateTimeFormatter.ofPattern(pattern))
    return when (span) {
        Span.YEAR -> "${from.year} to ${to.year}"
        Span.MONTH -> f(from, if (from.year == to.year) "MMMM" else "MMMM yyyy") + " to " + f(to, "MMMM yyyy")
        else -> f(from, if (from.year != to.year) "d MMMM yyyy" else if (from.month != to.month) "d MMMM" else "d") + " to " +
            f(to, if (to.year != today.year || from.year != to.year) "d MMMM yyyy" else "d MMMM")
    }
}

/** What one bar is called. */
private fun name(span: Span, start: LocalDate, today: LocalDate): String = when (span) {
    Span.DAY -> start.format(DateTimeFormatter.ofPattern(if (start.year == today.year) "EEEE, d MMMM" else "EEE, d MMMM yyyy"))
    Span.WEEK -> if (start == today) start.format(DateTimeFormatter.ofPattern("d MMMM")) else rangeName(span, start, start, today)
    Span.MONTH -> start.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
    Span.YEAR -> "${start.year}"
}

private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy")

/** The room for the numbers at the right of a graph; grows with the text size. */
val GUTTER = 44.sp

/** The line over the graphs. Always as high as a pill needs, so nothing jumps when a finger is held. */
@Composable
fun GraphHead(height: Int, content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = height.dp), contentAlignment = Alignment.TopCenter) { content() }

/** What the finger is on. */
@Composable
fun Pill(content: @Composable () -> Unit) =
    Box(Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 5.dp)) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSecondaryContainer) { content() }
    }

@Composable
fun GraphTitle(icon: Int, title: String, value: String) = Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    MaterialIcon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(title, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
}

/** Lines at nothing, half and the top of a graph, with [labels] at the right; [y] gives their places. */
fun DrawScope.scaleLines(measurer: TextMeasurer, style: TextStyle, line: Color, labels: List<String>, width: Float, y: (Float) -> Float) {
    labels.forEachIndexed { i, label ->
        val at = y(i / (labels.size - 1f))
        drawLine(line, Offset(0f, at), Offset(width, at), 1.dp.toPx())
        val text = measurer.measure(label, style, maxLines = 1)
        drawText(text, topLeft = Offset(size.width - text.size.width, at - text.size.height / 2f))
    }
}

/** The dashed line through all graphs under the finger. */
fun DrawScope.fingerLine(x: Float, colour: Color) {
    val dash = 3.dp.toPx()
    drawLine(colour, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
}

@Composable
private fun BarsGraph(count: Int, value: (Int) -> Float, top: () -> Float, labels: List<String>, shown: Int, back: () -> Float, picked: Int?) {
    val measurer = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(color = c.onSurfaceVariant)
    Canvas(Modifier.fillMaxWidth().height(94.dp)) {
        val width = size.width - GUTTER.toPx()
        val high = 10.dp.toPx()
        val low = size.height - 10.dp.toPx()
        scaleLines(measurer, style, c.outlineVariant, labels, width) { low - it * (low - high) }
        val step = width / shown
        val bar = minOf(16.dp.toPx(), step - 6.dp.toPx())
        val left = count - shown - back()
        fun middle(i: Int) = (i - left + 0.5f) * step
        // Of the bars in sight; it moves along when the graph is dragged.
        val highest = (0 until count).filter { middle(it) in 0f..width }.maxByOrNull(value)
        clipRect(right = width) {
            for (i in maxOf(floor(left).toInt(), 0)..minOf(left.toInt() + shown + 1, count - 1)) {
                val h = value(i) / top() * (low - high)
                if (h <= 0f) continue
                val round = CornerRadius(minOf(4.dp.toPx(), h))
                val shape = Path().apply { addRoundRect(RoundRect(Rect(middle(i) - bar / 2, low - h, middle(i) + bar / 2, low), round, round, CornerRadius.Zero, CornerRadius.Zero)) }
                drawPath(shape, if (i == highest) HighestColour else BarColour, alpha = if (picked == null || picked == i) 1f else 0.35f)
            }
        }
        if (picked != null) fingerLine(middle(picked), c.onSurface)
    }
}

/** What the bars are, under the last graph. */
@Composable
private fun Labels(span: Span, count: Int, shown: Int, back: () -> Float, picked: Int?, start: (Int) -> LocalDate) {
    val measurer = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp)
    val pattern = remember(span) { DateTimeFormatter.ofPattern(when (span) { Span.DAY -> "d"; Span.WEEK -> "d MMM"; Span.MONTH -> "MMM"; Span.YEAR -> "yyyy" }) }
    val height = with(LocalDensity.current) { 16.sp.toDp() }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val width = size.width - GUTTER.toPx()
        val step = width / shown
        val left = count - shown - back()
        // Not every one if they would touch. Counted from the newest, so they stay with their bars.
        val widest = measurer.measure(if (span == Span.DAY) "30" else if (span == Span.WEEK) "30 Nov" else if (span == Span.MONTH) "May" else "2026", style).size.width + 4.dp.toPx()
        val every = maxOf(1, ceil(widest / step).toInt())
        clipRect(left = -18.dp.toPx(), right = width + 6.dp.toPx()) {
            for (i in floor(left).toInt()..(left.toInt() + shown + 1)) {
                if (i > count - 1 || (count - 1 - i) % every != 0) continue
                val text = measurer.measure(start(i).format(pattern), style.copy(color = if (i == picked) c.onSurface else c.onSurfaceVariant), maxLines = 1, softWrap = false)
                drawText(text, topLeft = Offset((i - left + 0.5f) * step - text.size.width / 2f, 0f))
            }
        }
    }
}
