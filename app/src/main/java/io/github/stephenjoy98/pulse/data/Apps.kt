package io.github.stephenjoy98.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** What the Apps page sorts by. */
enum class AppSort(val label: String) { TOUCHES("Touches"), TIME("Time"), PER_MINUTE("Per minute"), OPENED("Opened") }

/** One app's totals in a period. */
data class AppTotals(
    val app: String, val touches: Touches = Touches(), val ms: Long = 0, val opens: Int = 0,
    /** The part of [ms] in hours in which touches were counted. Android's history also has the time before that. */
    val countedMs: Long = 0,
) {
    /** Touches per minute on screen; null when it was too short to say. */
    val perMinute: Double? get() = if (countedMs < 60_000 || touches.all == 0) null else touches.all / (countedMs / 60_000.0)

    /** What [sort] goes by, or null if this app has no place in that list. */
    fun by(sort: AppSort): Double? = when (sort) {
        AppSort.TOUCHES -> touches.all.toDouble()
        AppSort.TIME -> ms.toDouble()
        AppSort.PER_MINUTE -> perMinute
        AppSort.OPENED -> opens.toDouble()
    }?.takeIf { it > 0 }

    companion object {
        /** Adds up the same app on several devices. */
        fun merge(each: List<List<AppTotals>>): List<AppTotals> = each.flatten().groupBy { it.app }.map { (app, all) ->
            all.reduce { a, b -> AppTotals(app, a.touches + b.touches, a.ms + b.ms, a.opens + b.opens, a.countedMs + b.countedMs) }
        }

        fun sorted(apps: List<AppTotals>, sort: AppSort): List<AppTotals> =
            apps.filter { it.by(sort) != null }.sortedWith(compareByDescending<AppTotals> { it.by(sort) }.thenBy { it.app })

        fun load(sources: List<Today.Source>, period: Period): List<AppTotals> =
            merge(sources.map { it.counts.apps(period.from(), Long.MAX_VALUE) })
    }
}

/** Bars over time: hours of a day, days, or months if there are too many days. */
class Bars(val title: String, val labels: List<String>, val values: IntArray, val note: String) {
    companion object {
        private const val MOST_DAYS = 31L

        /** [byHour]: touches by when the hour began; [first]: the day counting began. */
        fun of(byHour: Map<Long, Int>, period: Period, first: LocalDate, today: LocalDate, zone: ZoneId, locale: Locale = Locale.getDefault()): Bars {
            if (period == Period.TODAY) {
                val hours = IntArray(24)
                byHour.forEach { (h, n) -> hours[Instant.ofEpochMilli(h).atZone(zone).hour] += n }
                return Bars("Hour by hour", HOURS, hours, busiest(hours))
            }
            val byDay = byHour.entries.groupBy({ Period.dayOf(it.key, zone) }, { it.value }).mapValues { it.value.sum() }
            val began = minOf(first, today)
            val from = if (period == Period.ALL) began else Period.dayOf(period.from(today, zone), zone)
            // Days before Pulse was there would pull the average down.
            val counted = ChronoUnit.DAYS.between(maxOf(from, began), today) + 1
            val note = "%,d a day".format(locale, Math.round(byDay.values.sum() / counted.toDouble()))
            val days = ChronoUnit.DAYS.between(from, today) + 1
            if (days <= MOST_DAYS) {
                val list = List(days.toInt()) { from.plusDays(it.toLong()) }
                val labels = if (days <= 7) list.map { it.dayOfWeek.getDisplayName(TextStyle.SHORT, locale) }
                else listOf(list.first(), list[list.size / 2], list.last()).map { "${it.dayOfMonth} ${it.month.getDisplayName(TextStyle.SHORT, locale)}" }
                return Bars("Day by day", labels, IntArray(list.size) { byDay[list[it]] ?: 0 }, note)
            }
            val months = generateSequence(YearMonth.from(from)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(today) }.toList()
            val byMonth = byDay.entries.groupBy({ YearMonth.from(it.key) }, { it.value }).mapValues { it.value.sum() }
            val name = { m: YearMonth -> m.month.getDisplayName(TextStyle.SHORT, locale) + if (months.size > 12) " ${m.year}" else "" }
            val labels = if (months.size <= 7) months.map(name) else listOf(months.first(), months[months.size / 2], months.last()).map(name)
            return Bars("Month by month", labels, IntArray(months.size) { byMonth[months[it]] ?: 0 }, note)
        }

        val HOURS = listOf("00", "06", "12", "18", "24")

        fun busiest(hours: IntArray): String =
            if (hours.all { it == 0 }) "" else String.format(Locale.ROOT, "Busiest: %02d:00", hours.indexOf(hours.max()))
    }
}

/** What an app's own page shows. */
class AppDetail(
    val totals: AppTotals,
    /** Its place by touches among all apps, from 1; 0 without touches. */
    val place: Int,
    val bars: Bars,
    /** Null for several devices together. */
    val heat: IntArray?,
    /** Whether [heat] is of the phone held sideways, as this app mostly is. */
    val turned: Boolean,
) {
    companion object {
        fun load(sources: List<Today.Source>, app: String, period: Period, approximate: Boolean, zone: ZoneId = ZoneId.systemDefault()): AppDetail {
            val today = LocalDate.now(zone)
            val from = period.from(today, zone)
            val all = AppTotals.sorted(AppTotals.load(sources, period), AppSort.TOUCHES)
            val totals = all.firstOrNull { it.app == app } ?: AppTotals.load(sources, period).firstOrNull { it.app == app } ?: AppTotals(app)
            val first = sources.mapNotNull { it.counts.since }.minOrNull()?.let { Period.dayOf(it, zone) } ?: today
            val hours = HashMap<Long, Int>()
            for (s in sources) for ((h, n) in s.counts.byHour(from, Long.MAX_VALUE, app)) hours.merge(h, n, Int::plus)
            val grids = sources.singleOrNull()?.counts?.let { c -> listOf(false, true).map { c.heat(from, Long.MAX_VALUE, app, it, HeatKind.ALL, approximate) } }
            val turned = grids != null && grids[1].sum() > grids[0].sum()
            return AppDetail(totals, all.indexOfFirst { it.app == app } + 1, Bars.of(hours, period, first, today, zone), grids?.get(if (turned) 1 else 0), turned)
        }
    }
}
