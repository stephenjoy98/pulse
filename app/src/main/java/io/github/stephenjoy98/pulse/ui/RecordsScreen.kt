package io.github.stephenjoy98.pulse.ui

import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.common.ui.dockInset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Records
import io.github.stephenjoy98.pulse.data.Through
import io.github.stephenjoy98.pulse.data.Totals
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Bests over all time, totals per day to year, and what happened through the day. [records], [totals], [through]: null
 * while loading. [several]: all devices are shown together. [onDays]: this many days of [through] are needed.
 */
@Composable
fun RecordsScreen(
    records: Records?, totals: Totals?, through: Through?, other: Device?, several: Boolean, corner: @Composable () -> Unit, onDays: (Int) -> Unit,
) {
    PageScaffold("Records", onBack = {}, navIcon = {}, actions = corner) { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(bottom = dockInset())) {
            if (other != null) DeviceLine(other)
            if (records == null || totals == null || through == null) return@Column
            Column(Modifier.padding(horizontal = 12.dp)) {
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
                Heading("Totals")
                TotalsSection(totals)
                // Two phones' screens can't share one bar.
                Heading(if (several) "Through the day, on this device" else "Through the day")
                ThroughTheDay(through, other != null, onDays)
            }
        }
    }
}

/** [rows] as one group of tiles. */
@Composable
fun Tiles(rows: List<@Composable () -> Unit>) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    rows.forEachIndexed { i, row -> Surface(Modifier.snowOnFirst(i), shape = tileShape(i, rows.size, cardCorner()), color = MaterialTheme.colorScheme.surfaceContainer, content = row) }
}

/** A tile with an icon, two lines and a number at the end. */
@Composable
fun RecordRow(icon: Int, title: String, text: String, value: String) = Line(icon, MaterialTheme.colorScheme.onSurfaceVariant, title, text) {
    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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

/** "Saturday, 12 December", with the year once it's long ago. */
private fun day(d: LocalDate): String {
    val pattern = "EEEE, d MMMM" + if (ChronoUnit.MONTHS.between(d, LocalDate.now()) >= 10) " yyyy" else ""
    return d.format(DateTimeFormatter.ofPattern(pattern))
}
