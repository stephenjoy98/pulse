package io.github.stephenjoy98.pulse.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.theme.spatialSpring
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Milestone
import io.github.stephenjoy98.pulse.data.Records
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val DONE_COLOUR = Color(0xFF63C96F)

/** Bests and milestones over all time. [records]: null while loading. */
@Composable
fun RecordsScreen(records: Records?, other: Device?, corner: @Composable () -> Unit) {
    PageScaffold("Records", onBack = {}, navIcon = {}, actions = corner) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset())) {
            if (other != null) DeviceLine(other)
            if (records == null) return@Column
            Column(Modifier.padding(horizontal = 12.dp)) {
                val next = records.ahead.firstOrNull()
                if (next != null) Next(next)
                val bests = buildList<@Composable () -> Unit> {
                    records.busiestDay?.let { add { RecordRow(R.drawable.ic_bar_chart, "Busiest day", day(it.at), number(it.value.toInt())) } }
                    records.busiestHour?.let {
                        add {
                            val at = it.at.atZone(ZoneId.systemDefault())
                            RecordRow(R.drawable.ic_timer, "Busiest hour", "${day(at.toLocalDate())}, ${"%02d:00".format(at.hour)}", number(it.value.toInt()))
                        }
                    }
                    records.longestDay?.let { add { RecordRow(R.drawable.ic_route, "Longest day of scrolling", day(it.at), distance(it.value)) } }
                }
                if (bests.isNotEmpty()) { Heading("Bests"); Tiles(bests) }
                Heading("Milestones")
                Tiles(
                    records.reached.map { r -> @Composable { MilestoneRow(r.milestone.title, reached(r), true) } } +
                        // The nearest one is at the top of the page already.
                        records.ahead.drop(1).map { a -> @Composable { MilestoneRow(a.milestone.ahead, progress(a), false) } },
                )
            }
        }
    }
}

@Composable
private fun Next(next: Records.Ahead) = Card(Modifier.fillMaxWidth()) {
    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
        val share by animateFloatAsState(next.share.toFloat(), spatialSpring(), label = "ring")
        val rest = MaterialTheme.colorScheme.surfaceContainerHighest
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 11.dp.toPx()
                val at = Offset(w / 2, w / 2)
                val inner = Size(size.width - w, size.height - w)
                drawArc(rest, 0f, 360f, false, at, inner, style = Stroke(w))
                drawArc(BarColour, -90f, 360f * share, false, at, inner, style = Stroke(w))
            }
            // Rounded down: 100% would say it's reached.
            Text("${(next.share * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.padding(start = 18.dp)) {
            Text(progress(next), style = MaterialTheme.typography.titleLarge)
            Text("Next milestone: ${next.milestone.ahead.replaceFirstChar { it.lowercase() }}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Tiles(rows: List<@Composable () -> Unit>) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    rows.forEachIndexed { i, row -> Surface(shape = tileShape(i, rows.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer, content = row) }
}

@Composable
private fun RecordRow(icon: Int, title: String, text: String, value: String) = Line(icon, MaterialTheme.colorScheme.onSurfaceVariant, title, text) {
    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun MilestoneRow(title: String, text: String, done: Boolean) =
    Line(R.drawable.ic_emoji_events, if (done) BarHighlight else MaterialTheme.colorScheme.outline, title, text) {
        if (done) MaterialIcon(R.drawable.ic_check_circle, "Reached", tint = DONE_COLOUR)
    }

@Composable
private fun Line(icon: Int, tint: Color, title: String, text: String, end: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        MaterialIcon(icon, null, tint = tint)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        end()
    }

private fun amount(m: Milestone, value: Double) = if (m.isDistance) distance(value) else number(value.toInt())

/** "3.1 km of 5.0 km", "61,204 of 100,000". */
private fun progress(a: Records.Ahead) = "${amount(a.milestone, a.now)} of ${amount(a.milestone, a.milestone.goal)}"

private fun reached(r: Records.Reached) =
    (if (r.milestone.isDistance) "${distance(r.milestone.goal)} of finger travel · " else "Reached ") + day(r.on, weekday = false)

/** "Saturday, 12 December", with the year once it's long ago. */
private fun day(d: LocalDate, weekday: Boolean = true): String {
    val pattern = (if (weekday) "EEEE, " else "") + "d MMMM" + if (ChronoUnit.MONTHS.between(d, LocalDate.now()) >= 10) " yyyy" else ""
    return d.format(DateTimeFormatter.ofPattern(pattern))
}
