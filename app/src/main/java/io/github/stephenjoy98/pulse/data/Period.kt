package io.github.stephenjoy98.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The stretches of time a page can show. Week and month are the last 7 and 30 days, today included. */
enum class Period(val label: String, private val days: Long?) {
    TODAY("Today", 1), WEEK("This week", 7), MONTH("This month", 30), ALL("All time", null);

    /** When it began, in ms. */
    fun from(today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Long =
        if (days == null) 0 else startOf(today.minusDays(days - 1), zone)

    companion object {
        fun startOf(day: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()
        fun dayOf(time: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    }
}

/** What the Today page shows. */
class Today(
    val touches: Touches,
    /** Touches in each hour of the day, 0 to 23. */
    val hours: IntArray,
    /** How much more (0.12) or less (-0.12) than on the days before by this time; null with too few days. */
    val moreThanUsual: Double?,
    val screenMs: Long,
    val unlocks: Int,
    val apps: List<Pair<String, Int>>,
    val use: Map<String, Long>,
    val heat: IntArray,
) {
    companion object {
        /** Days to compare with, and how many of them are needed before "usual" means anything. */
        private const val USUAL_DAYS = 14L
        private const val USUAL_NEEDS = 3

        fun load(counts: Counts, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Today {
            val today = Period.dayOf(now, zone)
            val from = Period.startOf(today, zone)
            val to = Period.startOf(today.plusDays(1), zone)
            val hours = IntArray(24)
            counts.byHour(from, to).forEach { (h, n) -> hours[Instant.ofEpochMilli(h).atZone(zone).hour] += n }
            val before = counts.byHour(Period.startOf(today.minusDays(USUAL_DAYS), zone), from)
            val use = counts.useByApp(from, to)
            return Today(
                counts.touches(from, to), hours, moreThanUsual(hours, before, Instant.ofEpochMilli(now).atZone(zone).hour, zone),
                use.values.sum(), counts.unlocks(from, to), counts.byApp(from, to), use,
                counts.heat(from, to, null, turned = false, HeatKind.ALL),
            )
        }

        /** Compares the hours of today that are over with the same hours of earlier days that had any touches. */
        fun moreThanUsual(today: IntArray, before: Map<Long, Int>, hourNow: Int, zone: ZoneId): Double? {
            val days = before.entries.groupBy { Period.dayOf(it.key, zone) }
            if (days.size < USUAL_NEEDS) return null
            val usual = days.values.sumOf { day -> day.filter { Instant.ofEpochMilli(it.key).atZone(zone).hour < hourNow }.sumOf { it.value } } / days.size.toDouble()
            if (usual < 1) return null
            return today.take(hourNow).sum() / usual - 1
        }
    }
}
