package io.github.stephenjoy98.pulse.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Battery
import io.github.stephenjoy98.pulse.data.DayCounts
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Stretch
import io.github.stephenjoy98.pulse.data.Stretches
import io.github.stephenjoy98.pulse.data.Switched
import io.github.stephenjoy98.pulse.data.Timeline
import io.github.stephenjoy98.pulse.data.Window
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The screen, the charger and the battery on one line of time: drag for earlier, pinch for closer, hold and slide to read
 * a minute. It starts with all of today. [screen], [charger], [battery]: what to say when nothing is known of them.
 * [onDays]: this many days are needed.
 */
@Composable
fun DayTimeline(line: Timeline, screen: String, charger: String, battery: String, onDays: (Int) -> Unit) = Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val midnight = Period.startOf(today, zone)
    val tomorrow = Period.startOf(today.plusDays(1), zone)
    val first = minOf(Period.startOf(Period.dayOf(line.since, zone), zone), midnight)
    // Null: today, also once it's tomorrow. As two numbers, so it's still there after turning the phone.
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var span by rememberSaveable { mutableStateOf(tomorrow - midnight) }
    val view = from?.let { Window(it, span).within(first, tomorrow) } ?: Window(midnight, tomorrow - midnight)
    fun show(new: Window) {
        val w = new.within(first, tomorrow)
        span = w.span
        from = w.from.takeIf { w.span < Window.MOST_MS || w.from != tomorrow - w.span }
    }
    // Ahead of the finger, so there's something to see once it gets there.
    LaunchedEffect(view.from / DayCounts.DAY_MS, line.from) {
        val wanted = view.from - 2 * DayCounts.DAY_MS
        if (wanted < line.from && line.since < line.from) onDays(((midnight - wanted) / DayCounts.DAY_MS).toInt() + 14)
    }

    var held by remember { mutableStateOf<Float?>(null) }
    var plot by remember { mutableFloatStateOf(1f) }
    val gutter = with(LocalDensity.current) { GUTTER.toPx() }
    val at = held?.let { (view.from + (it / plot).coerceIn(0f, 1f).toDouble() * view.span).toLong().coerceIn(view.from, view.to - 1) }
    val app = at?.let(line::app)

    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    var moving by remember { mutableStateOf<Job?>(null) }
    // Read afresh at every call: several moves can come before the page is drawn again.
    fun now() = from?.let { Window(it, span).within(first, tomorrow) } ?: Window(midnight, tomorrow - midnight)
    val touch = object : GraphTouch {
        override fun onDown() { moving?.cancel() }
        override fun onDrag(dx: Float) = show(now().moved(-dx / plot))
        override fun onZoom(factor: Float, x: Float) = show(now().zoomed(factor, (x / plot).coerceIn(0f, 1f)))
        override fun onRelease(velocity: Float) {
            if (velocity == 0f) return
            moving = scope.launch {
                var last = 0f
                AnimationState(0f, velocity).animateDecay(decay) {
                    val before = now()
                    show(before.moved(-(value - last) / plot))
                    last = value
                    if (now() == before && abs(velocity) > 1f) cancelAnimation()
                }
            }
        }
        override fun onHold(x: Float?) {
            if (x != null && held == null) haptic(Haptic.LONG_PRESS)
            held = x
        }
    }
    // A tick for each other app passed.
    var passed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(app, at == null) {
        if (at != null && passed != null && app != null && app != passed) haptic(Haptic.SELECT)
        passed = if (at == null) null else app ?: passed
    }

    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(18.dp)) {
        val range = windowName(view, today, zone)
        GraphHead(48) {
            if (at != null) Reading(at, app, line.isOn(Switched.SCREEN, at), zone)
            else Text(range, style = MaterialTheme.typography.bodyMedium, color = grey)
        }
        val texts = listOf(Switched.SCREEN to screen, Switched.CHARGER to charger).map { (kind, none) ->
            val inside = Stretches.cut(line.stretches(kind), view.from, view.to)
            kind to when {
                line.stretches(kind).isEmpty() -> none
                at != null -> when (line.isOn(kind, at)) { null -> "Not known"; true -> if (kind == Switched.SCREEN) "On" else "On charger"; false -> if (kind == Switched.SCREEN) "Off" else "Off charger" }
                inside.isEmpty() -> "Not known"
                else -> "On " + inside.filter { it.on }.sumOf { it.ms }.let { if (it < 60_000) "0 min" else duration(it) }
            }
        }
        val level = when {
            line.battery.isEmpty() -> battery
            at != null -> Battery.at(line.battery, at)?.let { "${it.roundToInt()}%" } ?: "Not known"
            else -> line.battery.flatten().lastOrNull { it.time <= view.to }?.takeIf { it.time >= view.from }
                ?.let { l -> "${(Battery.at(line.battery, minOf(view.to, line.battery.last().last().time)) ?: l.percent.toDouble()).roundToInt()}%" } ?: "Not known"
        }
        Column(
            Modifier.graphTouch(touch).onSizeChanged { plot = maxOf(it.width - gutter, 1f) }.clearAndSetSemantics {
                contentDescription = "$range. Screen ${texts[0].second}, Charger ${texts[1].second}, Battery $level"
                customActions = listOf(
                    CustomAccessibilityAction("Earlier") { show(now().moved(-1f)); true }, CustomAccessibilityAction("Later") { show(now().moved(1f)); true },
                    CustomAccessibilityAction("Closer") { show(now().zoomed(2f, 0.5f)); true }, CustomAccessibilityAction("Further away") { show(now().zoomed(0.5f, 0.5f)); true },
                )
            },
        ) {
            GraphTitle(R.drawable.ic_smartphone, "Screen", texts[0].second)
            Capsules(line.screen, ScreenColour, view, zone, at)
            GraphTitle(R.drawable.ic_battery_charging_full, "Charger", texts[1].second)
            Capsules(line.charger, ChargerColour, view, zone, at)
            GraphTitle(R.drawable.ic_battery_std, "Battery", level)
            LevelGraph(line, view, at)
            TimeAxis(view, zone)
        }
    }
}

/** The time under the finger and what was on the screen then. */
@Composable
private fun Reading(at: Long, app: String?, screenOn: Boolean?, zone: ZoneId) = Pill {
    val time = Instant.ofEpochMilli(at).atZone(zone)
    // Named by the app it's for, so the last app's name never shows with another's icon.
    val info = app?.let { appInfo(it).value }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (app != null) AppIcon(info, 28.dp, Modifier.padding(end = 10.dp))
        Column {
            val what = if (app != null) info?.name else if (screenOn == false) "Screen off" else null
            Text(time.format(CLOCK) + what?.let { " · $it" }.orEmpty(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(time.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** "Today", "Mon 21 Dec", "Mon 21 Dec, 12:00 to Tue 22 Dec, 12:00", "Today, 17:00 to 23:00". */
internal fun windowName(view: Window, today: LocalDate, zone: ZoneId): String {
    fun near(time: Long) = Instant.ofEpochMilli(Stretches.minute(time)).atZone(zone)
    val a = near(view.from)
    val b = near(view.to)
    fun day(d: LocalDate) = if (d == today) "Today" else d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"))
    val whole = a.toLocalTime().toSecondOfDay() == 0 && b == a.toLocalDate().plusDays(1).atStartOfDay(zone)
    // Until midnight is still the same day: 24:00.
    val end = if (b.toLocalTime().toSecondOfDay() == 0) b.toLocalDate().minusDays(1) to "24:00" else b.toLocalDate() to b.format(CLOCK)
    return if (whole) day(a.toLocalDate()) else "${day(a.toLocalDate())}, ${a.format(CLOCK)} to ${if (end.first == a.toLocalDate()) "" else day(end.first) + ", "}${end.second}"
}

/** The midnights from the one before [view] to the one after it. */
private fun midnights(view: Window, zone: ZoneId): List<Long> {
    val first = Period.dayOf(view.from, zone)
    return generateSequence(first) { it.plusDays(1) }.map { Period.startOf(it, zone) }.takeWhile { it < view.to }.toList().let { it + Period.startOf(first.plusDays(it.size.toLong()), zone) }
}

/** An outlined capsule for each day, with a stripe for each time it was on. Cut flat where the graph ends, round at midnight. */
@Composable
private fun Capsules(stretches: List<Stretch>, colour: Color, view: Window, zone: ZoneId, at: Long?) {
    val off = offColour()
    val c = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(44.dp)) {
        val width = size.width - GUTTER.toPx()
        val line = 1.5.dp.toPx()
        fun x(time: Long) = ((time - view.from).toDouble() / view.span * width).toFloat()
        val inside = stretches.filter { it.to > view.from && it.from < view.to }
        clipRect(right = width) {
            midnights(view, zone).zipWithNext { start, end ->
                // At the edges of the graph the outline would be cut in half; at midnight there's a small gap.
                val left = x(start) + if (start == view.from) line / 2 else 2.dp.toPx()
                val right = x(end) - if (end == view.to) line / 2 else 2.dp.toPx()
                val capsule = Path().apply { addRoundRect(RoundRect(Rect(left, line / 2, right, size.height - line / 2), CornerRadius(size.height / 2))) }
                clipPath(capsule) {
                    for (s in Stretches.cut(inside, start, end)) {
                        val a = x(s.from)
                        val w = x(s.to) - a
                        drawRect(if (s.on) colour else off, Offset(a, 0f), Size(if (s.on) maxOf(w, 1.dp.toPx()) else w, size.height))
                    }
                }
                drawPath(capsule, c.outline, style = Stroke(line))
            }
        }
        if (at != null) fingerLine(x(at), c.onSurface)
    }
}

@Composable
private fun LevelGraph(line: Timeline, view: Window, at: Long?) {
    val measurer = rememberTextMeasurer()
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodySmall.copy(color = c.onSurfaceVariant)
    Canvas(Modifier.fillMaxWidth().height(94.dp)) {
        val width = size.width - GUTTER.toPx()
        val high = 10.dp.toPx()
        val low = size.height - 10.dp.toPx()
        fun x(time: Long) = ((time - view.from).toDouble() / view.span * width).toFloat()
        fun y(percent: Double) = (low - percent / 100 * (low - high)).toFloat()
        scaleLines(measurer, style, c.outlineVariant, listOf("0%", "50%", "100%"), width) { low - it * (low - high) }
        val colours = levelBrush(low, high)
        clipRect(right = width) {
            for (part in line.battery) {
                if (part.last().time < view.from || part.first().time > view.to) continue
                // One more on either side, so the line goes on to the edges.
                val a = part.indexOfLast { it.time <= view.from }.coerceAtLeast(0)
                val b = part.indexOfFirst { it.time >= view.to }.let { if (it < 0) part.lastIndex else it }
                val top = Path()
                for (i in a..b) part[i].let { if (i == a) top.moveTo(x(it.time), y(it.percent.toDouble())) else top.lineTo(x(it.time), y(it.percent.toDouble())) }
                val area = Path().apply { addPath(top); lineTo(x(part[b].time), low); lineTo(x(part[a].time), low); close() }
                drawPath(area, colours, alpha = 0.18f)
                drawPath(top, colours, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            }
        }
        if (at != null) {
            fingerLine(x(at), c.onSurface)
            Battery.at(line.battery, at)?.let {
                drawCircle(c.surfaceContainer, 7.dp.toPx(), Offset(x(at), y(it)))
                drawCircle(levelColour(it), 5.dp.toPx(), Offset(x(at), y(it)))
            }
        }
    }
}

/** The hours under the graphs: every one when it's close, else every second or fourth. */
@Composable
private fun TimeAxis(view: Window, zone: ZoneId) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val height = with(LocalDensity.current) { 18.sp.toDp() }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val width = size.width - GUTTER.toPx()
        val hours = view.span / 3_600_000.0
        val minutes = if (hours <= 2) 15 else if (hours <= 4) 30 else if (hours <= 8) 60 else if (hours <= 14) 120 else 240
        var t: ZonedDateTime = Instant.ofEpochMilli(view.from).atZone(zone).truncatedTo(ChronoUnit.HOURS)
        clipRect(left = -10.dp.toPx(), right = width + 14.dp.toPx()) {
            while (t.toInstant().toEpochMilli() <= view.to) {
                val ms = t.toInstant().toEpochMilli()
                if ((t.hour * 60 + t.minute) % minutes == 0 && ms >= view.from) {
                    val last = ms == view.to && t.hour == 0
                    val text = measurer.measure(if (minutes < 60) t.format(CLOCK) else if (last) "24" else "%02d".format(t.hour), style, maxLines = 1, softWrap = false)
                    val x = ((ms - view.from).toDouble() / view.span * width).toFloat() - text.size.width / 2f
                    drawText(text, topLeft = Offset(x.coerceIn(0f, width - text.size.width / 2f), 0f))
                }
                t = t.plusMinutes(minOf(minutes, 60).toLong())
            }
        }
    }
}
