package io.github.stephenjoy98.pulse.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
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
import io.github.stephenjoy98.common.theme.effectsSpring
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.DayLine
import io.github.stephenjoy98.pulse.data.Prefs
import io.github.stephenjoy98.pulse.data.Stretch
import io.github.stephenjoy98.pulse.data.Through
import java.time.format.TextStyle
import java.util.Locale

/** What one of the two graphs is about. [none]: what to say when nothing is known at all. */
private class Subject(val icon: Int, val title: String, val on: String, val off: String, val colour: Color, val none: String)

/**
 * When the screen and the charger were on, midnight to midnight, for today or the last seven days. Drawn as an
 * overview in the style of the Pixel's battery settings, or in detail, with every minute where it was.
 */
@Composable
fun ThroughTheDay(through: Through, other: Boolean) {
    val detailed by Prefs.detailedGraphs.collectAsStateWithLifecycle()
    var span by rememberSaveable { mutableIntStateOf(0) }
    ConnectedButtonGroup(listOf("Overview", "Detailed"), if (detailed) 1 else 0, { Prefs.setDetailedGraphs(it == 1) }, Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    ConnectedButtonGroup(listOf("Day", "Week"), span, { span = it }, Modifier.fillMaxWidth())
    val elsewhere = "Not in this device's backup"
    val graphs = listOf(
        Subject(R.drawable.ic_smartphone, "Screen", "On", "Off", HeatColours[0], if (other) elsewhere else "Shown once Pulse may see screen time") to through.screen,
        Subject(R.drawable.ic_battery_charging_full, "Charger", "On charger", "Off charger", HeatColours[1], if (other) elsewhere else "Shown a few minutes after counting starts") to through.charger,
    )
    Crossfade(detailed to span, animationSpec = effectsSpring(), label = "graphs") { (inDetail, days) ->
        Column {
            for ((about, lines) in graphs) {
                val shown = if (days == 0) lines.takeLast(1) else lines
                if (inDetail) Detailed(about, shown) else Overview(about, shown)
            }
        }
    }
}

@Composable
private fun Overview(about: Subject, days: List<DayLine>) = Column(Modifier.padding(horizontal = 8.dp).padding(top = 24.dp)) {
    val inset = Modifier.padding(horizontal = 4.dp)
    Text(about.title, inset, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    if (days.none { it.isKnown }) return@Column None(about, inset)
    if (days.size == 1) {
        val day = days.single()
        Big(day.onMs, inset)
        Pieces(day, 40.dp, 18.dp, 4.dp, 2.dp, Modifier.padding(top = 8.dp).clearAndSetSemantics { })
        Hours(inset.padding(top = 6.dp))
        Text(
            "${about.on} today • ${about.off.replaceFirstChar { it.lowercase() }} ${time(day.offMs)}" + unknown(day)?.let { " • $it" }.orEmpty(),
            inset.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge,
        )
    } else {
        Big(Through.average(days), inset)
        Text("${about.on} per day, on average", inset.padding(top = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyLarge)
        for (day in days) WeekRow(day, about) { Pieces(day, 20.dp, 9.dp, 2.dp, 1.dp, it) }
        WeekHours()
    }
}

@Composable
private fun Detailed(about: Subject, days: List<DayLine>) = Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
    Column(Modifier.padding(18.dp)) {
        val grey = MaterialTheme.colorScheme.onSurfaceVariant
        val known = days.any { it.isKnown }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MaterialIcon(about.icon, null, Modifier.size(20.dp), tint = grey)
            Text(about.title, Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (days.size == 1) "Today" else if (known) "On ${time(Through.average(days))} a day" else "",
                style = MaterialTheme.typography.bodyMedium, color = grey,
            )
        }
        if (!known) return@Column None(about, Modifier)
        if (days.size == 1) {
            val day = days.single()
            Stripes(day, about.colour, 44.dp, Modifier.padding(top = 14.dp).clearAndSetSemantics { })
            Hours(Modifier.padding(top = 6.dp))
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Key(about.colour, about.on, day.onMs, Modifier.weight(1f))
                Key(offColour(), about.off, day.offMs, Modifier.weight(1f))
            }
            unknown(day)?.let { Text(it.replaceFirstChar { c -> c.uppercase() }, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = grey) }
        } else {
            Spacer(Modifier.height(8.dp))
            for (day in days) WeekRow(day, about) { Stripes(day, about.colour, 18.dp, it) }
            WeekHours()
        }
    }
}

@Composable
private fun None(about: Subject, modifier: Modifier) =
    Text(about.none, modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** The time in large numbers with small units. */
@Composable
private fun Big(ms: Long, modifier: Modifier) {
    val minutes = ms / 60_000
    Text(
        buildAnnotatedString {
            fun part(n: Long, unit: String) {
                append("$n")
                withStyle(SpanStyle(fontSize = 16.sp, letterSpacing = 0.sp)) { append(" $unit") }
            }
            if (minutes >= 60) { part(minutes / 60, "h"); withStyle(SpanStyle(fontSize = 24.sp)) { append(" ") } }
            part(minutes % 60, "min")
        },
        modifier, fontSize = 52.sp, lineHeight = 60.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp,
    )
}

@Composable
private fun Key(colour: Color, name: String, ms: Long, modifier: Modifier) = Row(modifier) {
    Box(Modifier.padding(top = 4.dp).size(12.dp).background(colour, RoundedCornerShape(4.dp)))
    Column(Modifier.padding(start = 10.dp)) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(time(ms), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private val DAY_WIDTH = 40.dp
private val SUM_WIDTH = 48.dp

@Composable
private fun WeekRow(day: DayLine, about: Subject, bar: @Composable (Modifier) -> Unit) {
    val name = day.day.dayOfWeek
    Row(
        Modifier.padding(top = 6.dp).clearAndSetSemantics {
            contentDescription = name.getDisplayName(TextStyle.FULL, Locale.getDefault()) + ": " + if (day.isKnown) "${about.on} ${time(day.onMs)}" else "not known"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.width(DAY_WIDTH), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        bar(Modifier.weight(1f))
        Text(
            if (day.isKnown) String.format(Locale.getDefault(), "%.1f h", day.onMs / 3_600_000.0) else "–",
            Modifier.width(SUM_WIDTH), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, maxLines = 1,
        )
    }
}

@Composable
private fun WeekHours() = Hours(Modifier.padding(start = DAY_WIDTH, end = SUM_WIDTH, top = 6.dp))

@Composable
private fun Hours(modifier: Modifier) = Row(modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.SpaceBetween) {
    for (h in listOf("00", "06", "12", "18", "24")) Text(h, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** In between the background and the text in both themes. */
@Composable
private fun offColour() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)

/** A bar of separate pieces, one for each stretch: only the ends of the bar are round. */
@Composable
private fun Pieces(day: DayLine, height: Dp, end: Dp, inner: Dp, gap: Dp, modifier: Modifier) {
    val on = MaterialTheme.colorScheme.primary
    val off = offColour()
    val none = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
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
            drawPath(shape, when (p.on) { true -> on; false -> off; null -> none })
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

/** An outlined capsule with a stripe for each time it was on, like a chromosome in an ideogram. Empty: not known, or still to come. */
@Composable
private fun Stripes(day: DayLine, colour: Color, height: Dp, modifier: Modifier) {
    val off = offColour()
    val outline = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(height)) {
        val line = 1.5.dp.toPx()
        val round = CornerRadius(size.height / 2)
        val capsule = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), round)) }
        clipPath(capsule) {
            for (s in day.stretches) {
                val from = day.share(s.from) * size.width
                val width = day.share(s.to) * size.width - from
                drawRect(if (s.on) colour else off, Offset(from, 0f), Size(if (s.on) maxOf(width, 1.dp.toPx()) else width, size.height))
            }
            if (day.until < day.end) {
                val now = day.share(day.until) * size.width
                val dash = 3.dp.toPx()
                drawLine(outline, Offset(now, 0f), Offset(now, size.height), line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
            }
        }
        drawRoundRect(outline, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, Stroke(line))
    }
}

/** "4 h 30 min not known", or null when it's next to nothing. */
private fun unknown(day: DayLine): String? = day.unknownMs.takeIf { it >= 5 * 60_000 }?.let { "${time(it)} not known" }

/** Like [duration], but zero is a time too. */
private fun time(ms: Long) = if (ms < 60_000) "0 min" else duration(ms)
