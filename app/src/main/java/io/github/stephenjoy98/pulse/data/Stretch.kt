package io.github.stephenjoy98.pulse.data

import java.time.LocalDate
import java.time.ZoneId

/** What can be on or off for a while. [key]: its name in the database and the backup. */
enum class Switched(val key: String) { SCREEN("screen"), CHARGER("charger") }

/** From [from] up to [to] (ms, whole minutes) it was [on] the whole time, or off. Time without a stretch isn't known. */
data class Stretch(val from: Long, val to: Long, val on: Boolean) {
    val ms get() = to - from
}

/** Lists of [Stretch]es that go by time and don't overlap. Plain Kotlin, unit-tested. */
object Stretches {
    const val MINUTE_MS = 60_000L

    /** The nearest minute, the smallest step these times are kept in. Rounding both ways keeps the sums right. */
    fun minute(time: Long): Long = Math.floorDiv(time + MINUTE_MS / 2, MINUTE_MS) * MINUTE_MS

    /** In order, without empty ones, and with those that go on where the last one ended joined to it. */
    fun tidy(list: List<Stretch>): List<Stretch> {
        val out = ArrayList<Stretch>()
        for (s in list.sortedBy { it.from }) {
            val last = out.lastOrNull()
            when {
                s.to <= s.from -> {}
                last != null && last.on == s.on && last.to >= s.from -> out[out.lastIndex] = last.copy(to = maxOf(last.to, s.to))
                else -> out += s
            }
        }
        return out
    }

    /** Only what lies between [from] and [to]. */
    fun cut(list: List<Stretch>, from: Long, to: Long): List<Stretch> =
        list.mapNotNull { s -> Stretch(maxOf(s.from, from), minOf(s.to, to), s.on).takeIf { it.to > it.from } }

    /** [old] with everything from [from] to [to] taken from [new] instead. */
    fun replace(old: List<Stretch>, from: Long, to: Long, new: List<Stretch>): List<Stretch> =
        tidy(cut(old, Long.MIN_VALUE, from) + cut(new, from, to) + cut(old, to, Long.MAX_VALUE))

    /** [here], and [more] where [here] knows nothing. */
    fun fill(here: List<Stretch>, more: List<Stretch>): List<Stretch> {
        var at = Long.MIN_VALUE
        val gaps = here.map { s -> (at to s.from).also { at = s.to } } + (at to Long.MAX_VALUE)
        return tidy(here + gaps.flatMap { (from, to) -> cut(more, from, to) })
    }

    /**
     * The screen up to [until], from when it was switched on (true) or off in Android's history. The history was read
     * from [since] on; [last] is the latest stretch already stored. If that reaches into the history, what lies between
     * it and the first switch is known too: nothing was switched there.
     */
    fun screen(switches: List<Pair<Long, Boolean>>, since: Long, until: Long, last: Stretch?): List<Stretch> {
        val end = Math.floorDiv(until, MINUTE_MS) * MINUTE_MS
        val sorted = switches.sortedBy { it.first }
        val first = sorted.firstOrNull()
        val out = ArrayList<Stretch>()
        if (last != null && last.to >= since) out += Stretch(last.to, first?.let { minute(it.first) } ?: end, if (first == null) last.on else !first.second)
        sorted.forEachIndexed { i, (time, on) -> out += Stretch(minute(time), sorted.getOrNull(i + 1)?.let { minute(it.first) } ?: end, on) }
        return cut(tidy(out), Long.MIN_VALUE, end)
    }
}

/** One day of [Through]: from midnight ([start]) to midnight ([end]), known up to now ([until]) at most. */
class DayLine(val day: LocalDate, val start: Long, val end: Long, val until: Long, val stretches: List<Stretch>) {
    val onMs = stretches.filter { it.on }.sumOf { it.ms }
    val offMs = stretches.filter { !it.on }.sumOf { it.ms }
    /** How much of the day so far nothing is known of. */
    val unknownMs get() = (until - start - onMs - offMs).coerceAtLeast(0)
    val isKnown get() = stretches.isNotEmpty()

    /** Where [time] is on this day, 0 to 1. Not 24 hours: two days a year are longer and shorter. */
    fun share(time: Long): Float = ((time - start).toDouble() / (end - start)).toFloat().coerceIn(0f, 1f)
}

/** When the screen and the charger were on during the last seven days, today last. */
class Through(val screen: List<DayLine>, val charger: List<DayLine>) {
    companion object {
        const val DAYS = 7

        fun load(source: Today.Source, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Through {
            val today = Period.dayOf(now, zone)
            fun lines(kind: Switched) = days(source.counts.stretches(kind, Period.startOf(today.minusDays(DAYS - 1L), zone), now), now, source.upTo, zone)
            return Through(lines(Switched.SCREEN), lines(Switched.CHARGER))
        }

        /** [upTo]: until when another device's counts are here; what's after that isn't missing, only not here yet. */
        fun days(all: List<Stretch>, now: Long, upTo: Long, zone: ZoneId): List<DayLine> {
            val today = Period.dayOf(now, zone)
            return (DAYS - 1L downTo 0).map { back ->
                val day = today.minusDays(back)
                val start = Period.startOf(day, zone)
                val end = Period.startOf(day.plusDays(1), zone)
                DayLine(day, start, end, minOf(end, now, maxOf(upTo, start)), Stretches.cut(all, start, end))
            }
        }

        /** On per day, over the days something is known of. Today isn't over, so it counts only when it's the only one. */
        fun average(days: List<DayLine>): Long {
            val known = days.filter { it.isKnown }
            return known.dropLast(if (known.size > 1 && known.last() === days.last()) 1 else 0).map { it.onMs }.average().let { if (it.isNaN()) 0 else it.toLong() }
        }
    }
}
