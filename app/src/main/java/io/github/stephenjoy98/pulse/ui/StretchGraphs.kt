package io.github.stephenjoy98.pulse.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Battery
import io.github.stephenjoy98.pulse.data.DayLine
import io.github.stephenjoy98.pulse.data.Level
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Span
import io.github.stephenjoy98.pulse.data.Switched
import io.github.stephenjoy98.pulse.data.Through
import io.github.stephenjoy98.pulse.data.Window
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** What one of the graphs is about. [none]: what to say when nothing is known at all. */
internal class Subject(val icon: Int, val title: String, val on: String, val colour: Color, val none: String)

/**
 * When the screen and the charger were on and how full the battery was, on a day, in a week or in a month, any that Pulse
 * knows. Drawn as an overview in the style of the Pixel's battery settings, or in detail, with every minute where it was.
 * All of it can be dragged sideways, a day, week or month at a time; the detailed day is a [DayTimeline], which goes
 * smoothly. [onDays]: this many days of it are needed.
 */
@Composable
fun ThroughTheDay(through: Through, other: Boolean, onDays: (Int) -> Unit) {
    val detailed by Prefs.detailedGraphs.collectAsStateWithLifecycle()
    var spanAt by rememberSaveable { mutableIntStateOf(0) }
    val span = SPANS[spanAt]
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    // A day in what's shown. Null: the current one, also once that's another.
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    // The part of the line the detailed day shows, if it isn't a whole day. As two numbers, so it's still there after turning the phone.
    var from by rememberSaveable { mutableStateOf<Long?>(null) }
    var width by rememberSaveable { mutableLongStateOf(0) }
    val window = { from?.let { Window(it, width) } }
    var at by remember { mutableStateOf<Long?>(null) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val first = minOf(through.first, today)
    val shown = (picked ?: today).coerceIn(first, today)

    fun show(day: LocalDate) { from = null; picked = day.takeIf { it < today } }
    // One period more than what's shown, so there's something to see when it's dragged.
    LaunchedEffect(span, shown, through.line.from) {
        val wanted = span.plus(shown, -1)
        if (Period.startOf(wanted, zone) < through.line.from && through.line.since < through.line.from) onDays(ChronoUnit.DAYS.between(wanted, today).toInt() + 14)
    }

    ConnectedButtonGroup(SPANS.map { it.label }, spanAt, { spanAt = it; from = null }, Modifier.fillMaxWidth())
    // Always as high as what the finger is on needs, with any text size, so nothing jumps when it's held.
    val high = with(LocalDensity.current) { 46.sp.toDp() } + 12.dp
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(high), contentAlignment = Alignment.Center) {
        val time = at
        if (time != null) Reading(time, through.line.app(time), through.line.isOn(Switched.SCREEN, time), zone)
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StyleMenu(detailed) { Prefs.setDetailedGraphs(it); from = null }
            val part = if (detailed && span == Span.DAY) window() else null
            DateButton(if (part != null) windowName(part, today, zone) else dateName(span, shown, today, zone), Modifier.weight(1f)) { calendar = true }
        }
    }
    val elsewhere = "Not in this device's backup"
    val screen = Subject(R.drawable.ic_smartphone, "Screen", "On", ScreenColour, if (other) elsewhere else "Shown once Pulse may see screen time")
    val charger = Subject(R.drawable.ic_battery_charging_full, "Charger", "On charger", ChargerColour, if (other) elsewhere else "Shown a few minutes after counting starts")
    val battery = Subject(R.drawable.ic_battery_std, "Battery", "", ChargerColour, charger.none)
    Crossfade(detailed to span, animationSpec = effectsSpring(), label = "graphs") { drawn ->
        val (inDetail, of) = drawn
        if (inDetail && of == Span.DAY) DayTimeline(
            through.line, shown, window, { w ->
                val whole = wholeDay(today, zone)
                from = w.from.takeIf { w != whole }
                width = w.span
                picked = Period.dayOf(w.from + w.span / 2, zone).takeIf { it < today }
            }, at, { at = it }, screen.none.short(), charger.none.short(), charger.none.short(), onDays,
        )
        else Pages(of, first, today, shown, isLive = { drawn == Prefs.detailedGraphs.value to SPANS[spanAt] }, ::show) { start ->
            val last = of.plus(start, 1).minusDays(1)
            val graphs = remember(through, start, last) { DayGraphs(through, start, last) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (inDetail) Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp)) {
                        if (of == Span.WEEK) DetailedWeek(screen, charger, battery, graphs) else DetailedMonth(screen, charger, battery, graphs)
                    }
                } else {
                    OverviewCard(screen, graphs.screen, graphs.knowsScreen, of)
                    OverviewCard(charger, graphs.charger, graphs.knowsCharger, of)
                    BatteryCard(battery, graphs, of, other)
                }
            }
        }
    }
    if (calendar) CalendarSheet(span, shown, first, today, { s, day -> spanAt = SPANS.indexOf(s); show(day) }) { calendar = false }
}

/** What the graphs can show at once. */
internal val SPANS = listOf(Span.DAY, Span.WEEK, Span.MONTH)

/**
 * The days from [start] to [last] with all that is drawn of them. The battery's days are the charger's, as the two are
 * looked at together.
 */
internal class DayGraphs(through: Through, start: LocalDate, last: LocalDate) {
    val screen = through.days(Switched.SCREEN, start, last)
    val charger = through.days(Switched.CHARGER, start, last)
    /** Whether anything at all is known, on any day. */
    val knowsScreen = through.line.screen.isNotEmpty()
    val knowsCharger = through.line.charger.isNotEmpty()
    /** The battery's levels on these days. */
    val levels = through.line.battery.filter { it.last().time > charger.first().start && it.first().time < charger.last().end }
    val knowsBattery = through.line.battery.isNotEmpty()
    val now = through.line.battery.lastOrNull()?.last()
    /** How much of the battery was used on each day, null where nothing is known of it. */
    val used = charger.map { d -> if (levels.any { it.last().time > d.start && it.first().time < d.end }) Battery.used(levels, d.start, d.end) else null }
    val usedADay = charger.zip(used).mapNotNull { (day, n) -> n?.let { day to it } }.toMap().let { known -> Through.average(known.keys.toList(), known::getValue).roundToInt() }
}

/**
 * [content] for each day, week or month from the one with [first] to the current one, side by side to be dragged. It shows
 * the one with [shown] and tells [onShown] when it's dragged to another, while [isLive]: not while it fades away.
 */
@Composable
private fun Pages(span: Span, first: LocalDate, today: LocalDate, shown: LocalDate, isLive: () -> Boolean, onShown: (LocalDate) -> Unit, content: @Composable (start: LocalDate) -> Unit) = key(first) {
    val count = span.between(first, today) + 1
    val target = span.between(first, shown).coerceIn(0, count - 1)
    val pager = rememberPagerState(target) { count }
    val haptic = rememberHaptic()
    val isShown by rememberUpdatedState(target)
    val live by rememberUpdatedState(isLive)
    val tell by rememberUpdatedState(onShown)
    LaunchedEffect(target) { if (pager.currentPage != target && !pager.isScrollInProgress) pager.scrollToPage(target) }
    LaunchedEffect(pager, today) {
        snapshotFlow { pager.currentPage }.collect { page ->
            if (!pager.isScrollInProgress || page == isShown || !live()) return@collect
            haptic(Haptic.SELECT)
            // Of the current week or month today, so that changing to days goes there.
            tell(if (page == span.between(first, today)) today else span.plus(first, page))
        }
    }
    HorizontalPager(pager, pageSpacing = 12.dp, verticalAlignment = Alignment.Top) { content(span.plus(first, it)) }
}

/** Beside a graph's title there's little room. */
private fun String.short() = if (startsWith("Not in")) "Not in its backup" else if (this == "Not known") this else "Not known yet"

/** What to say instead of a graph, when nothing is known at all or only not of these days. */
private fun Subject.missing(known: Boolean) = if (known) "Not known" else none

/** One of Overview's cards. [spoken]: what a screen reader says instead of reading the parts. */
@Composable
private fun GraphCard(title: String, spoken: String?, content: @Composable () -> Unit) = Card(Modifier.fillMaxWidth()) {
    Column((if (spoken != null) Modifier.clearAndSetSemantics { contentDescription = spoken } else Modifier).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        content()
    }
}

/** The screen or the charger over [days]: one day, a week or a month. */
@Composable
private fun OverviewCard(about: Subject, days: List<DayLine>, known: Boolean, span: Span) {
    if (days.none { it.isKnown }) return GraphCard(about.title, null) { None(about.missing(known)) }
    val day = days.first()
    val gap = unknown(day).takeIf { span == Span.DAY }
    val spoken = when (span) {
        Span.DAY -> "${about.title} on ${time(day.onMs)}" + gap?.let { ", $it" }.orEmpty()
        Span.MONTH -> "${about.title} on ${time(Through.average(days))} per day, on average"
        else -> null
    }
    GraphCard(about.title, spoken) {
        if (span == Span.DAY) {
            Big(day.onMs)
            Pieces(day, about.colour, 40.dp, 18.dp, 4.dp, 2.dp, Modifier.padding(top = 4.dp))
            Hours(Modifier.padding(top = 6.dp))
            if (gap != null) Text(gap, Modifier.padding(top = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        } else {
            Big(Through.average(days))
            Text("${about.on} per day, on average", Modifier.padding(top = 2.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium)
            if (span == Span.WEEK) {
                for (d in days) WeekRow(d, about) { Pieces(d, about.colour, 20.dp, 9.dp, 2.dp, 1.dp, it) }
                WeekHours()
            } else {
                MonthBars(days.map { if (it.isKnown) it.onMs.toFloat() else null }, about.colour)
                DaysAxis(days.size, 0.sp)
            }
        }
    }
}

/** How full the battery was over a day, or how much of it was used on each. */
@Composable
private fun BatteryCard(about: Subject, graphs: DayGraphs, span: Span, other: Boolean) {
    if (graphs.used.all { it == null }) return GraphCard(about.title, null) { None(about.missing(graphs.knowsBattery)) }
    val day = graphs.charger.first()
    // The day that isn't over says how full it is; the others how much was used.
    val now = graphs.now?.percent?.takeIf { day.until < day.end }
    val unit = if (now == null) "% used" else if (other) "% last known" else "% now"
    val number = now ?: graphs.used.first()?.roundToInt()
    val spoken = when (span) { Span.DAY -> "Battery $number$unit"; Span.MONTH -> "Battery ${graphs.usedADay}% used per day, on average"; else -> null }
    GraphCard(about.title, spoken) {
        if (span == Span.DAY) {
            BigNumbers(listOf("$number" to unit))
            Levels(day, graphs.levels, 74.dp, Modifier.padding(top = 4.dp))
            Hours(Modifier.padding(top = 6.dp))
        } else {
            BigNumbers(listOf("${graphs.usedADay}" to "%"))
            Text("Used per day, on average", Modifier.padding(top = 2.dp, bottom = 10.dp), style = MaterialTheme.typography.bodyMedium)
            if (span == Span.WEEK) {
                BatteryWeek(graphs) { d, modifier -> Levels(d, graphs.levels, 24.dp, modifier) }
                WeekHours()
            } else {
                MonthBars(graphs.used.map { it?.toFloat() }, about.colour)
                DaysAxis(graphs.used.size, 0.sp)
            }
        }
    }
}

@Composable
private fun BatteryWeek(graphs: DayGraphs, bar: @Composable (DayLine, Modifier) -> Unit) = graphs.charger.forEachIndexed { i, day ->
    val used = graphs.used[i]?.let { "${it.roundToInt()}%" }
    WeekRow(day.day.dayOfWeek, if (used != null) "$used used" else if (day.isToCome) "still to come" else "not known", used ?: if (day.isToCome) "" else "–") { bar(day, it) }
}

/** The screen, the charger and the battery with a row for each day. */
@Composable
private fun DetailedWeek(screen: Subject, charger: Subject, battery: Subject, graphs: DayGraphs) {
    for ((about, days, knows) in listOf(Triple(screen, graphs.screen, graphs.knowsScreen), Triple(charger, graphs.charger, graphs.knowsCharger))) {
        val known = days.any { it.isKnown }
        GraphTitle(about.icon, about.title, if (known) "On ${time(Through.average(days))} a day" else about.missing(knows).short())
        if (known) { for (day in days) WeekRow(day, about) { Stripes(day, about.colour, 18.dp, it) }; WeekHours() }
    }
    val known = graphs.used.any { it != null }
    GraphTitle(battery.icon, battery.title, if (known) "${graphs.usedADay}% used a day" else battery.missing(graphs.knowsBattery).short())
    if (known) { BatteryWeek(graphs) { day, modifier -> LevelLine(day, graphs.levels, modifier.height(24.dp)) }; WeekHours() }
}

/** The same with a column for each day of a month, and the battery from its lowest to its highest. */
@Composable
private fun DetailedMonth(screen: Subject, charger: Subject, battery: Subject, graphs: DayGraphs) {
    for ((about, days, knows) in listOf(Triple(screen, graphs.screen, graphs.knowsScreen), Triple(charger, graphs.charger, graphs.knowsCharger))) {
        val known = days.any { it.isKnown }
        GraphTitle(about.icon, about.title, if (known) "On ${time(Through.average(days))} a day" else about.missing(knows).short())
        if (known) MonthCapsules(days, about.colour)
    }
    val known = graphs.used.any { it != null }
    GraphTitle(battery.icon, battery.title, if (known) "Lowest to highest" else battery.missing(graphs.knowsBattery).short())
    if (known) MonthLevels(graphs.charger, graphs.levels)
    DaysAxis(graphs.charger.size, GUTTER)
}

/** How full the battery was in each hour of [day]; a stub where that isn't known or still to come. */
@Composable
private fun Levels(day: DayLine, lines: List<List<Level>>, height: Dp, modifier: Modifier) {
    val none = greys().unused
    val levels = remember(day, lines) { Battery.hours(lines, day.start, day.end) }
    Canvas(modifier.fillMaxWidth().height(height)) {
        val gap = 2.dp.toPx()
        val colours = levelBrush(size.height, 0f)
        val step = (size.width + gap) / levels.size
        levels.forEachIndexed { i, level ->
            val h = if (level == null) 2.dp.toPx() else maxOf((level / 100 * size.height).toFloat(), 2.dp.toPx())
            val round = CornerRadius(minOf(4.dp.toPx(), h, (step - gap) / 2))
            val bar = Path().apply { addRoundRect(RoundRect(Rect(i * step, size.height - h, i * step + step - gap, size.height), round, round, CornerRadius.Zero, CornerRadius.Zero)) }
            if (level == null) drawPath(bar, none) else drawPath(bar, colours)
        }
    }
}

/** The battery on [day] as a small line. */
@Composable
private fun LevelLine(day: DayLine, lines: List<List<Level>>, modifier: Modifier) {
    val base = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth()) {
        val thick = 2.dp.toPx()
        fun x(time: Long) = ((time - day.start).toDouble() / (day.end - day.start) * size.width).toFloat()
        fun y(percent: Int) = size.height - thick - percent / 100f * (size.height - 2 * thick)
        drawLine(base, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), 1.dp.toPx())
        clipRect {
            for (part in lines) {
                if (part.last().time < day.start || part.first().time > day.end) continue
                val path = Path()
                part.forEachIndexed { i, l -> if (i == 0) path.moveTo(x(l.time), y(l.percent)) else path.lineTo(x(l.time), y(l.percent)) }
                drawPath(path, levelBrush(size.height - thick, thick), style = Stroke(thick, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun None(text: String) =
    Text(text, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The time in large numbers with small units. */
@Composable
private fun Big(ms: Long) {
    val minutes = ms / 60_000
    BigNumbers(listOfNotNull(if (minutes >= 60) "${minutes / 60}" to " h" else null, "${minutes % 60}" to " min"))
}

/** Large numbers, each with its small unit. */
@Composable
private fun BigNumbers(parts: List<Pair<String, String>>) = Text(
    buildAnnotatedString {
        parts.forEachIndexed { i, (n, unit) ->
            if (i > 0) withStyle(SpanStyle(fontSize = 24.sp)) { append(" ") }
            append(n)
            withStyle(SpanStyle(fontSize = 16.sp, letterSpacing = 0.sp)) { append(unit) }
        }
    },
    fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp,
)

private val DAY_WIDTH = 40.dp
private val SUM_WIDTH = 48.dp

@Composable
private fun WeekRow(day: DayLine, about: Subject, bar: @Composable (Modifier) -> Unit) = WeekRow(
    day.day.dayOfWeek, if (day.isKnown) "${about.on} ${time(day.onMs)}" else if (day.isToCome) "still to come" else "not known",
    if (day.isKnown) String.format(Locale.getDefault(), "%.1f h", day.onMs / 3_600_000.0) else if (day.isToCome) "" else "–", bar,
)

/** One day of the week. [spoken]: what a screen reader says of it. */
@Composable
private fun WeekRow(day: DayOfWeek, spoken: String, value: String, bar: @Composable (Modifier) -> Unit) = Row(
    Modifier.padding(top = 6.dp).clearAndSetSemantics { contentDescription = day.getDisplayName(TextStyle.FULL, Locale.getDefault()) + ": " + spoken },
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.width(DAY_WIDTH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    bar(Modifier.weight(1f))
    Text(value, Modifier.width(SUM_WIDTH), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, maxLines = 1)
}

@Composable
private fun WeekHours() = Hours(Modifier.padding(start = DAY_WIDTH, end = SUM_WIDTH, top = 6.dp))

@Composable
private fun Hours(modifier: Modifier) = Row(modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
    for (h in listOf("00", "06", "12", "18", "24")) Text(h, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A bar of separate pieces, one for each stretch: only the ends of the bar are round. */
@Composable
private fun Pieces(day: DayLine, on: Color, height: Dp, end: Dp, inner: Dp, gap: Dp, modifier: Modifier) {
    val greys = greys()
    Canvas(modifier.fillMaxWidth().height(height)) {
        val space = gap.toPx()
        val pieces = BarPieces.of(day.stretches.map { BarPiece(day.share(it.from) * size.width, day.share(it.to) * size.width, it.on) }, size.width, 1.5.dp.toPx() + space)
        pieces.forEachIndexed { i, p ->
            val from = if (i == 0) p.from else p.from + space / 2
            val to = if (i == pieces.lastIndex) p.to else p.to - space / 2
            val left = if (i == 0) end.toPx() else inner.toPx()
            val right = if (i == pieces.lastIndex) end.toPx() else inner.toPx()
            // A piece narrower than its corners keeps their proportions.
            val fit = minOf(1f, (to - from) / (left + right))
            val l = CornerRadius(left * fit)
            val r = CornerRadius(right * fit)
            val shape = Path().apply { addRoundRect(RoundRect(Rect(from, 0f, to, size.height), l, r, r, l)) }
            drawPath(shape, when (p.on) { true -> on; false -> greys.off; null -> greys.unused })
        }
    }
}

/** A piece of a bar in pixels; [on]: null where nothing is known. */
internal data class BarPiece(val from: Float, val to: Float, val on: Boolean?)

/** Works out what can be drawn of a day's stretches. Plain Kotlin, unit-tested. */
internal object BarPieces {
    /** Pieces that fill [width], none narrower than [least]. Time on is widened to be seen; what's too narrow between is joined. */
    fun of(known: List<BarPiece>, width: Float, least: Float): List<BarPiece> {
        val on = ArrayList<BarPiece>()
        for (s in known.filter { it.on == true }) {
            var from = if (s.from < least) 0f else s.from
            var to = maxOf(s.to, from + least)
            if (width - to < least && s.to >= width - least) { to = width; from = minOf(from, width - least) }
            val last = on.lastOrNull()
            if (last != null && from - last.to < least) on[on.lastIndex] = last.copy(to = maxOf(last.to, to)) else on += BarPiece(from, to, true)
        }
        val out = ArrayList<BarPiece>()
        var at = 0f
        for (s in on + BarPiece(width, width, null)) {
            out += between(known, at, s.from, least)
            if (s.to > s.from) out += s
            at = s.to
        }
        return out
    }

    /** What's off and what isn't known from [from] to [to], where nothing was on that can be seen. */
    private fun between(known: List<BarPiece>, from: Float, to: Float, least: Float): List<BarPiece> {
        if (to <= from) return emptyList()
        val raw = ArrayList<BarPiece>()
        var at = from
        for (s in known) {
            val a = maxOf(s.from, at)
            val b = minOf(s.to, to)
            if (b <= a) continue
            if (a > at) raw += BarPiece(at, a, null)
            raw += BarPiece(a, b, false)
            at = b
        }
        if (at < to) raw += BarPiece(at, to, null)
        val out = ArrayList<BarPiece>()
        for (s in raw) {
            val last = out.lastOrNull()
            when {
                last == null -> out += s
                last.on == s.on || s.to - s.from < least -> out[out.lastIndex] = last.copy(to = s.to)
                last.to - last.from < least -> {
                    // The one before was too narrow to stand alone.
                    out[out.lastIndex] = BarPiece(last.from, s.to, s.on)
                }
                else -> out += s
            }
        }
        return out
    }
}

/** An outlined capsule with a stripe for each time it was on, like a chromosome in an ideogram. */
@Composable
private fun Stripes(day: DayLine, colour: Color, height: Dp, modifier: Modifier) {
    val greys = greys()
    val outline = if (day.isToCome) greys.later else greys.outline
    Canvas(modifier.fillMaxWidth().height(height)) {
        val line = 1.5.dp.toPx()
        val round = CornerRadius(size.height / 2)
        val capsule = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), round)) }
        clipPath(capsule) {
            drawRect(greys.unused)
            for (s in day.stretches) {
                val from = day.share(s.from) * size.width
                val width = day.share(s.to) * size.width - from
                drawRect(if (s.on) colour else greys.off, Offset(from, 0f), Size(if (s.on) maxOf(width, 1.dp.toPx()) else width, size.height))
            }
        }
        drawRoundRect(outline, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
    }
}

/** "4 h 30 min not known", or null when it's next to nothing. */
private fun unknown(day: DayLine): String? = day.unknownMs.takeIf { it >= 5 * 60_000 }?.let { "${time(it)} not known" }

/** Like [duration], but zero is a time too. */
internal fun time(ms: Long) = if (ms < 60_000) "0 min" else duration(ms)
