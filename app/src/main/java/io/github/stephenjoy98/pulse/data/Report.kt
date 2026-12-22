package io.github.stephenjoy98.pulse.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** How finely the report is split. An hour is the finest Pulse keeps. */
enum class Step(val label: String) { HOUR("Hour"), DAY("Day"), WEEK("Week"), MONTH("Month") }

/** One app in one hour, as the report adds them up. */
class AppHour(val hour: Long, val app: String, val touches: Touches = Touches(), val ms: Long = 0)

/** One line of the report. [start]: when its hour, day, week or month began. */
class ReportRow(val start: Long, val touches: Touches, val screenMs: Long, val unlocks: Int, /** The app touched most, or else looked at longest. */ val top: String?)

/** The hourly report: lines for the page, and the same as a table to keep. */
object Report {
    fun load(sources: List<Today.Source>, from: Long, to: Long, step: Step, firstDay: DayOfWeek, zone: ZoneId = ZoneId.systemDefault()): List<ReportRow> {
        val unlocks = HashMap<Long, Int>()
        for (s in sources) for ((h, n) in s.counts.unlocksByHour(from, to)) unlocks.merge(h, n, Int::plus)
        return rows(sources.flatMap { it.counts.appHours(from, to) }, unlocks, step, firstDay, zone)
    }

    /** Newest first, only those with anything in them. */
    fun rows(apps: List<AppHour>, unlocks: Map<Long, Int>, step: Step, firstDay: DayOfWeek, zone: ZoneId): List<ReportRow> {
        val startOf = HashMap<Long, Long>()
        fun start(hour: Long) = startOf.getOrPut(hour) { start(hour, step, firstDay, zone) }
        val byStart = apps.groupBy { start(it.hour) }
        val unlocked = unlocks.entries.groupBy({ start(it.key) }, { it.value }).mapValues { it.value.sum() }
        return (byStart.keys + unlocked.filterValues { it > 0 }.keys).sortedDescending().map { at ->
            val all = byStart[at].orEmpty()
            val totals = all.groupBy { it.app }.map { (app, l) -> Triple(app, l.sumOf { it.touches.all }, l.sumOf { it.ms }) }
            ReportRow(
                at, all.fold(Touches()) { sum, a -> sum + a.touches }, all.sumOf { it.ms }, unlocked[at] ?: 0,
                totals.filter { it.second > 0 || it.third > 0 }.maxWithOrNull(compareBy({ it.second }, { it.third }))?.first,
            )
        }
    }

    private fun start(hour: Long, step: Step, firstDay: DayOfWeek, zone: ZoneId): Long {
        // Kept as it is: when the clocks go back there are two hours called 01:00.
        if (step == Step.HOUR) return hour
        val day = Period.dayOf(hour, zone)
        return Period.startOf(
            when (step) {
                Step.WEEK -> day.with(TemporalAdjusters.previousOrSame(firstDay))
                Step.MONTH -> day.withDayOfMonth(1)
                else -> day
            }, zone,
        )
    }

    /** Touches for each hour of the seven days from [first] on. */
    fun grid(rows: List<ReportRow>, first: LocalDate, zone: ZoneId): Array<IntArray> {
        val grid = Array(7) { IntArray(24) }
        for (r in rows) {
            val at = Instant.ofEpochMilli(r.start).atZone(zone)
            val day = ChronoUnit.DAYS.between(first, at.toLocalDate())
            if (day in 0..6) grid[day.toInt()][at.hour] += r.touches.all
        }
        return grid
    }

    /** A table any spreadsheet opens, oldest first. [nameOf]: what people call an app. */
    fun csv(rows: List<ReportRow>, step: Step, zone: ZoneId, nameOf: (String) -> String): String = buildString {
        append("${step.name.lowercase()},touches,taps,long_presses,swipes,finger_travel_m,screen_time_min,unlocks,top_app,top_app_id\r\n")
        for (r in rows.asReversed()) {
            val at = Instant.ofEpochMilli(r.start).atZone(zone)
            val t = r.touches
            append(at.format(if (step == Step.HOUR) DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT) else DateTimeFormatter.ISO_LOCAL_DATE))
            append(",${t.all},${t.taps},${t.longPresses},${t.swipes},")
            append(String.format(Locale.ROOT, "%.2f,%.1f,%d,", t.metres, r.screenMs / 60_000.0, r.unlocks))
            append(cell(r.top?.let(nameOf).orEmpty())).append(',').append(cell(r.top.orEmpty())).append("\r\n")
        }
    }

    /** Quoted if needed. An app's name starting like a formula gets a ' in front, or a spreadsheet would run it. */
    private fun cell(text: String): String {
        val safe = if (text.isNotEmpty() && text[0] in "=+-@\t\r") "'$text" else text
        return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
