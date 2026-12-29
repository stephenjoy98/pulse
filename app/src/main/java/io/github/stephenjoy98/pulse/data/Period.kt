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
    /** Null for several devices together: their screens differ. */
    val heat: IntArray?,
    /** Each device's touches and screen time, most touches first; empty for one device. */
    val devices: List<Share> = emptyList(),
    /** Letters pressed. */
    val letters: Int = 0,
    /** How many of the touches Basic mode counted. It doesn't know finger travel. */
    val basic: Int = 0,
) {
    /** Touches in the hours [moreThanUsual] compares. */
    private var soFar = 0

    class Share(val device: Device, val touches: Int, val screenMs: Long)

    /** Counts to show, complete up to [upTo]. */
    class Source(val device: Device, val counts: Counts, val upTo: Long)

    companion object {
        /** Days to compare with, and how many of them are needed before "usual" means anything. */
        private const val USUAL_DAYS = 14L
        private const val USUAL_NEEDS = 3

        /** Today on one device, or on several added up; with Basic mode's places in the heatmap if [approximate]. */
        fun load(sources: List<Source>, approximate: Boolean, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Today {
            val each = sources.map { load(it.counts, minOf(now, it.upTo), approximate, now, zone) }
            each.singleOrNull()?.let { return it }
            val hours = IntArray(24) { h -> each.sumOf { it.hours[h] } }
            // Against what was usual on the devices that have a usual, each up to when its counts end.
            val compared = each.filter { it.moreThanUsual != null }
            val usual = compared.sumOf { it.soFar / (1 + it.moreThanUsual!!) }
            return Today(
                Touches(each.sumOf { it.touches.taps }, each.sumOf { it.touches.longPresses }, each.sumOf { it.touches.swipes }, each.sumOf { it.touches.metres }),
                hours, if (usual > 0) compared.sumOf { it.soFar } / usual - 1 else null,
                each.sumOf { it.screenMs }, each.sumOf { it.unlocks },
                each.flatMap { it.apps }.groupBy({ it.first }, { it.second }).map { it.key to it.value.sum() }.sortedByDescending { it.second },
                each.flatMap { it.use.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() },
                heat = null,
                sources.zip(each) { s, t -> Share(s.device, t.touches.all, t.screenMs) }.sortedByDescending { it.touches },
                each.sumOf { it.letters }, each.sumOf { it.basic },
            )
        }

        private fun load(counts: Counts, upTo: Long, approximate: Boolean, now: Long, zone: ZoneId): Today {
            val today = Period.dayOf(now, zone)
            val from = Period.startOf(today, zone)
            val to = Period.startOf(today.plusDays(1), zone)
            val hours = IntArray(24)
            counts.byHour(from, to).forEach { (h, n) -> hours[Instant.ofEpochMilli(h).atZone(zone).hour] += n }
            val before = counts.byHour(Period.startOf(today.minusDays(USUAL_DAYS), zone), from)
            val use = counts.useByApp(from, to)
            return Today(
                counts.touches(from, to), hours, 
                if (upTo >= from) moreThanUsual(hours, before, Instant.ofEpochMilli(upTo).atZone(zone).hour, zone) else null,
                use.values.sum(), counts.unlocks(from, to), counts.byApp(from, to), use,
                counts.heat(from, to, null, turned = false, HeatKind.ALL, approximate),
                letters = counts.letters(from, to).values.sum(), basic = counts.basicTouches(from, to),
            ).also { it.soFar = hours.take(Instant.ofEpochMilli(maxOf(upTo, from)).atZone(zone).hour).sum() }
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
