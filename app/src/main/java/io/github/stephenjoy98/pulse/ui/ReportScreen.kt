package io.github.stephenjoy98.pulse.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.stephenjoy98.common.haptics.Haptic
import io.github.stephenjoy98.common.haptics.rememberHaptic
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.common.settings.tileShape
import io.github.stephenjoy98.common.ui.ConnectedButtonGroup
import io.github.stephenjoy98.common.ui.MaterialIcon
import io.github.stephenjoy98.common.ui.TipIconButton
import io.github.stephenjoy98.common.ui.PageScaffold
import io.github.stephenjoy98.pulse.R
import io.github.stephenjoy98.pulse.data.AppNames
import io.github.stephenjoy98.pulse.data.Bars
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.Period
import io.github.stephenjoy98.pulse.data.Report
import io.github.stephenjoy98.pulse.data.ReportRow
import io.github.stephenjoy98.pulse.data.Step
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.sqrt

/** How strongly to colour a square with [n] touches: the root, so quiet hours can still be told apart. */
internal fun shade(n: Int, most: Int): Float = if (n == 0 || most == 0) 0f else sqrt(n / most.toFloat())

private const val WEEK_DAYS = 7L

/** What the page has loaded, with the choices it was loaded for. */
private class Loaded(val step: Step, val first: LocalDate, val rows: List<ReportRow>, val since: LocalDate?)

private enum class Kind(val mime: String, val ending: String, val label: String) { CSV("text/csv", "csv", "CSV"), PDF("application/pdf", "pdf", "PDF") }

/** Touches by the hour, day, week or month, to look at, save or share. [viewed]: as in [Devices.viewed]. */
@Composable
fun ReportScreen(viewed: String?, other: Device?, today: LocalDate, onBack: () -> Unit) {
    val context = LocalContext.current
    val haptic = rememberHaptic()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val zone = ZoneId.systemDefault()
    val version by Counts.version.collectAsStateWithLifecycle()
    var stepAt by rememberSaveable { mutableIntStateOf(0) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    val step = Step.entries[stepAt]
    val first = today.minusDays(WEEK_DAYS * (back + 1) - 1)
    val loaded by produceState<Loaded?>(null, version, viewed, stepAt, first) {
        value = withContext(Dispatchers.IO) {
            val sources = Devices.sources(context, viewed)
            val since = sources.mapNotNull { it.counts.since }.minOrNull()?.let { Period.dayOf(it, zone) }
            val rows = if (step == Step.HOUR) Report.load(sources, Period.startOf(first, zone), Period.startOf(first.plusDays(WEEK_DAYS), zone), step, firstDay(), zone)
            else Report.load(sources, 0, Long.MAX_VALUE, step, firstDay(), zone)
            Loaded(step, first, rows, since)
        }
    }

    fun attempt(done: String?, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                if (done != null) { haptic(Haptic.CONFIRM); snackbar.showSnackbar(done) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                haptic(Haptic.REJECT)
                snackbar.showSnackbar("That didn't work: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }
    fun save(kind: Kind, to: Uri?) {
        if (to != null) attempt("Saved") {
            val bytes = make(context, kind, viewed, step, first, weekName(back, first), zone)
            withContext(Dispatchers.IO) { (context.contentResolver.openOutputStream(to, "wt") ?: error("The file can't be written")).use { it.write(bytes) } }
        }
    }
    val saveCsv = rememberLauncherForActivityResult(CreateDocument(Kind.CSV.mime)) { save(Kind.CSV, it) }
    val savePdf = rememberLauncherForActivityResult(CreateDocument(Kind.PDF.mime)) { save(Kind.PDF, it) }
    val share: (Kind) -> Unit = { kind ->
        attempt(null) {
            val bytes = make(context, kind, viewed, step, first, weekName(back, first), zone)
            val uri = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "share").apply { deleteRecursively(); mkdirs() }
                val file = File(dir, fileName(step, kind, today)).apply { writeBytes(bytes) }
                FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            }
            val send = Intent(Intent.ACTION_SEND).setType(kind.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // The chooser shows the file's name and may read it only through this.
            send.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(Intent.createChooser(send, null))
        }
    }

    PageScaffold("Report", onBack, snackbar, actions = { ShareMenu(share) }) { padding ->
        LazyColumn(Modifier.padding(top = padding.calculateTopPadding()), contentPadding = PaddingValues(bottom = 24.dp + padding.calculateBottomPadding())) {
            item("top") {
                Column {
                    if (other != null) DeviceLine(other)
                    ConnectedButtonGroup(Step.entries.map { it.label }, stepAt, { stepAt = it }, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp))
                }
            }
            // Not another choice's lines while the new ones load.
            val now = loaded?.takeIf { it.step == step && it.first == first } ?: return@LazyColumn
            val rows = now.rows
            if (step == Step.HOUR) {
                item("grid") {
                    WeekGrid(weekName(back, first), first, Report.grid(rows, first, zone), onEarlier = { back += 1 }.takeIf { now.since != null && first > now.since }, onLater = { back -= 1 }.takeIf { back > 0 })
                }
                for ((day, hours) in rows.groupBy { Period.dayOf(it.start, zone) }) {
                    item("day $day") { Column(Modifier.padding(horizontal = 12.dp)) { Heading(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM"))) } }
                    item("head $day") { TableHead(step, hours.size + 1) }
                    itemsIndexed(hours, key = { _, r -> r.start }) { i, r -> TableRow(r, step, zone, i + 1, hours.size + 1) }
                }
            } else if (rows.isNotEmpty()) {
                item("chart") {
                    val shown = rows.take(if (step == Step.DAY) 14 else 12).asReversed()
                    val labels = if (shown.size == 1) listOf(label(shown[0], step, zone)) else listOf(shown.first(), shown.last()).map { label(it, step, zone) }
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                        BarChart(Bars("${step.label} by ${step.label.lowercase()}", labels, IntArray(shown.size) { shown[it].touches.all }, ""))
                    }
                }
                item("head") { TableHead(step, rows.size + 1) }
                itemsIndexed(rows, key = { _, r -> r.start }) { i, r -> TableRow(r, step, zone, i + 1, rows.size + 1) }
            }
            if (rows.isEmpty()) item("none") {
                Text("Nothing counted ${if (step == Step.HOUR) "in these seven days" else "yet"}", Modifier.padding(28.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
            if (now.since != null) item("save") {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(tapped { saveCsv.launch(fileName(step, Kind.CSV, today)) }, Modifier.weight(1f).height(52.dp)) {
                            MaterialIcon(R.drawable.ic_description, null, Modifier.padding(end = 8.dp).size(20.dp)); Text("Save as CSV")
                        }
                        FilledTonalButton(tapped { savePdf.launch(fileName(step, Kind.PDF, today)) }, Modifier.weight(1f).height(52.dp)) {
                            MaterialIcon(R.drawable.ic_picture_as_pdf, null, Modifier.padding(end = 8.dp).size(20.dp)); Text("Save as PDF")
                        }
                    }
                    if (step == Step.HOUR) Text(
                        "The PDF has these seven days, the CSV every hour since ${now.since.format(DateTimeFormatter.ofPattern("d MMMM"))}.",
                        Modifier.padding(horizontal = 4.dp, vertical = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private fun firstDay() = WeekFields.of(Locale.getDefault()).firstDayOfWeek

private fun fileName(step: Step, kind: Kind, today: LocalDate) = "pulse-by-${step.name.lowercase()}-$today.${kind.ending}"

/** "This week", or "9 Dec – 15 Dec". */
private fun weekName(back: Int, first: LocalDate): String {
    val f = DateTimeFormatter.ofPattern("d MMM")
    return if (back == 0) "This week" else "${first.format(f)} – ${first.plusDays(WEEK_DAYS - 1).format(f)}"
}

private fun label(r: ReportRow, step: Step, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(r.start).atZone(zone)
    return at.format(DateTimeFormatter.ofPattern(when (step) { Step.HOUR -> "HH:mm"; Step.DAY -> "EEE d MMM"; Step.WEEK -> "d MMM yy"; Step.MONTH -> "MMM yyyy" }))
}

/** "374", "12k": the columns are narrow. */
internal fun short(n: Int): String = if (n < 10_000) number(n) else "${number(n / 1000)}k"

private fun tapsAndSwipes(r: ReportRow) = "${short(r.touches.taps + r.touches.longPresses)} / ${short(r.touches.swipes)}"

/** "42 min", "4.6 h". */
private fun brief(ms: Long): String = when {
    ms == 0L -> "–"
    ms < 60_000 -> "< 1 min"
    ms < 3_600_000 -> "${ms / 60_000} min"
    ms < 360_000_000 -> String.format(Locale.getDefault(), "%.1f h", ms / 3_600_000.0)
    else -> "${number((ms / 3_600_000).toInt())} h"
}

/** The file's contents. For the hour, the PDF has the week shown and the CSV everything: thousands of lines are for a spreadsheet. */
private suspend fun make(context: Context, kind: Kind, viewed: String?, step: Step, first: LocalDate, week: String, zone: ZoneId): ByteArray = withContext(Dispatchers.IO) {
    val sources = Devices.sources(context, viewed)
    val onlyWeek = kind == Kind.PDF && step == Step.HOUR
    val rows = if (onlyWeek) Report.load(sources, Period.startOf(first, zone), Period.startOf(first.plusDays(WEEK_DAYS), zone), step, firstDay(), zone)
    else Report.load(sources, 0, Long.MAX_VALUE, step, firstDay(), zone)
    val nameOf = { app: String -> AppNames.of(context, app).name }
    // The mark tells Excel that names are in UTF-8.
    if (kind == Kind.CSV) return@withContext ("\uFEFF" + Report.csv(rows, step, zone, nameOf)).toByteArray()
    val lines = ArrayList<ReportPdf.Line>()
    var day: LocalDate? = null
    for (r in rows) {
        if (step == Step.HOUR && Period.dayOf(r.start, zone) != day) {
            day = Period.dayOf(r.start, zone)
            lines += ReportPdf.Line(listOf(day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy"))))
        }
        lines += ReportPdf.Line(listOf(label(r, step, zone), number(r.touches.all), tapsAndSwipes(r), brief(r.screenMs), number(r.unlocks), r.top?.let(nameOf).orEmpty()))
    }
    val whose = if (sources.size > 1) "All devices" else sources.single().device.name
    val dates = DateTimeFormatter.ofPattern("d MMMM yyyy")
    val range = if (onlyWeek) "${first.format(dates)} – ${first.plusDays(WEEK_DAYS - 1).format(dates)}" else "By ${step.name.lowercase()}, until ${LocalDate.now(zone).format(dates)}"
    ByteArrayOutputStream().also { out ->
        ReportPdf.write(
            out, if (onlyWeek) "$week, hour by hour" else "${step.label} by ${step.label.lowercase()}", "$whose · $range",
            listOf(step.label, "Touches", "Taps / swipes", "Screen", "Unlocks", "Top app"), lines, dayNames(first), if (onlyWeek) Report.grid(rows, first, zone) else null,
        )
    }.toByteArray()
}

private fun dayNames(first: LocalDate) = List(7) { first.plusDays(it.toLong()).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }

@Composable
private fun ShareMenu(onShare: (Kind) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TipIconButton(R.drawable.ic_share, "Share", { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(16.dp)) {
            for (kind in Kind.entries) DropdownMenuItem(
                { Text("Share as ${kind.label}") }, tapped { open = false; onShare(kind) },
                leadingIcon = { MaterialIcon(if (kind == Kind.CSV) R.drawable.ic_description else R.drawable.ic_picture_as_pdf, null) },
            )
        }
    }
}

/** Seven days of 24 squares, coloured by how many touches. */
@Composable
private fun WeekGrid(title: String, first: LocalDate, grid: Array<IntArray>, onEarlier: (() -> Unit)?, onLater: (() -> Unit)?) = Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    val none = MaterialTheme.colorScheme.surfaceContainerHighest
    val colours = hourColours()
    val most = grid.maxOf { it.max() }
    val names = dayNames(first)
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$title, hour by hour", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            TipIconButton(R.drawable.ic_chevron_left, "Earlier week", onEarlier ?: {}, enabled = onEarlier != null)
            TipIconButton(R.drawable.ic_chevron_right, "Later week", onLater ?: {}, enabled = onLater != null)
        }
        grid.forEachIndexed { d, hours ->
            Row(
                Modifier.padding(top = 2.dp).clearAndSetSemantics { contentDescription = "${names[d]}: ${number(hours.sum())} touches" },
                horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(names[d], Modifier.width(36.dp), grey, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                for (n in hours) Box(Modifier.weight(1f).aspectRatio(0.62f).background(none, RoundedCornerShape(3.dp))) {
                    if (n > 0) Box(Modifier.matchParentSize().background(colourAt(colours, shade(n, most)), RoundedCornerShape(3.dp)))
                }
            }
        }
        Row(Modifier.padding(top = 4.dp)) {
            Box(Modifier.width(38.dp))
            for (h in listOf("00", "06", "12", "18")) Text(h, Modifier.weight(1f), grey, style = MaterialTheme.typography.bodySmall)
        }
        FewToMany(colours, Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp))
    }
}

@Composable
private fun Line(i: Int, count: Int, onDraw: @Composable RowScope.() -> Unit) = Surface(
    Modifier.padding(start = 12.dp, end = 12.dp, bottom = 2.dp).snowOnFirst(i), tileShape(i, count, cardCorner()), MaterialTheme.colorScheme.surfaceContainer,
) { Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = onDraw) }

/** How wide the columns are, against each other. */
private fun widths(step: Step) = floatArrayOf(if (step == Step.HOUR) 1f else 1.6f, 1.15f, 1.75f, 1.15f)

@Composable
private fun TableHead(step: Step, count: Int) = Line(0, count) {
    val w = widths(step)
    listOf(step.label, "Touches", "Taps / swipes", "Screen").forEachIndexed { i, h ->
        Text(h, Modifier.weight(w[i]), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
    Text("Top", Modifier.width(28.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun TableRow(r: ReportRow, step: Step, zone: ZoneId, i: Int, count: Int) = Line(i, count) {
    val w = widths(step)
    val style = MaterialTheme.typography.bodyMedium
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    Text(label(r, step, zone), Modifier.weight(w[0]), style = style, maxLines = 1)
    Text(short(r.touches.all), Modifier.weight(w[1]), style = style, fontWeight = FontWeight.SemiBold, maxLines = 1)
    Text(tapsAndSwipes(r), Modifier.weight(w[2]), grey, style = style, maxLines = 1)
    Text(brief(r.screenMs), Modifier.weight(w[3]), grey, style = style, maxLines = 1)
    val info = r.top?.let { appInfo(it).value }
    Box(Modifier.size(28.dp).clearAndSetSemantics { contentDescription = "Top app: ${info?.name ?: "none"}" }) { if (r.top != null) AppIcon(info, 28.dp) }
}
