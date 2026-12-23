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
    /** Not begun yet, or not in the other device's counts. */
    val isToCome get() = until == start

    /** Where [time] is on this day, 0 to 1. Not 24 hours: two days a year are longer and shorter. */
    fun share(time: Long): Float = ((time - start).toDouble() / (end - start)).toFloat().coerceIn(0f, 1f)
}

/** The screen, the charger, the battery and the app in front from [from] until [until], as one line of time that can be scrolled. */
class Timeline(
    val from: Long, val until: Long,
    /** When the first of it was recorded, which can be before [from]. */
    val since: Long,
    val screen: List<Stretch>, val charger: List<Stretch>, val battery: List<List<Level>>, val apps: List<AppTime>,
) {
    fun stretches(kind: Switched) = if (kind == Switched.SCREEN) screen else charger

    /** Whether [kind] was on at [time], null if that isn't known. */
    fun isOn(kind: Switched, time: Long): Boolean? = stretches(kind).firstOrNull { time >= it.from && time < it.to }?.on

    /** The app in front at [time], null with the screen off or when it isn't known. */
    fun app(time: Long): String? = apps.firstOrNull { time >= it.from && time < it.to }?.app
}

/** What part of a [Timeline] is looked at. */
data class Window(val from: Long, val span: Long) {
    val to get() = from + span

    /** Moved by [share] of its width; more is later. */
    fun moved(share: Float) = copy(from = from + (span * share.toDouble()).toLong())

    /** [factor] times as close, with the time at [focus] (0 to 1) staying where it is. */
    fun zoomed(factor: Float, focus: Float): Window {
        val new = (span / factor.toDouble()).toLong().coerceIn(LEAST_MS, MOST_MS)
        return Window(from + ((span - new) * focus.toDouble()).toLong(), new)
    }

    /** Moved as little as needed to lie between [first] and [last]. */
    fun within(first: Long, last: Long) = copy(from = from.coerceAtMost(last - span).coerceAtLeast(minOf(first, last - span)))

    companion object {
        const val LEAST_MS = 3_600_000L
        const val MOST_MS = DayCounts.DAY_MS
    }
}

/** What was on and off on any day, out of [line]. [now], [upTo]: see [days]. */
class Through(val line: Timeline, private val now: Long, private val upTo: Long, private val zone: ZoneId = ZoneId.systemDefault()) {
    /** The first day anything was recorded on. */
    val first: LocalDate = Period.dayOf(minOf(line.since, now), zone)

    /** [kind] on each day from [from] to [to], both included. */
    fun days(kind: Switched, from: LocalDate, to: LocalDate): List<DayLine> = days(line.stretches(kind), from, to, now, upTo, zone)

    companion object {
        /** How many days are loaded to begin with. */
        const val DAYS = 14

        /** With the last [days] days, at least [DAYS], in the timeline. */
        fun load(source: Today.Source, days: Int = DAYS, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Through {
            val from = Period.startOf(Period.dayOf(now, zone).minusDays(maxOf(days, DAYS) - 1L), zone)
            val counts = source.counts
            // From the last change of the level on: the battery can be full for longer than the days asked for.
            val levels = minOf(from, counts.batteryBefore(from)?.time ?: from)
            val charger = counts.stretches(Switched.CHARGER, levels, now)
            val line = Timeline(
                from, minOf(now, source.upTo), counts.timesSince ?: now, counts.stretches(Switched.SCREEN, from, now), charger,
                Battery.lines(counts.battery(levels, now + 1), charger), counts.appTimes(from, now),
            )
            return Through(line, now, source.upTo, zone)
        }

        /** [upTo]: until when another device's counts are here; what's after that isn't missing, only not here yet. */
        fun days(all: List<Stretch>, from: LocalDate, to: LocalDate, now: Long, upTo: Long, zone: ZoneId): List<DayLine> =
            generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { day ->
                val start = Period.startOf(day, zone)
                val end = Period.startOf(day.plusDays(1), zone)
                DayLine(day, start, end, minOf(end, now, upTo).coerceAtLeast(start), Stretches.cut(all, start, end))
            }.toList()

        /** On per day, over the days something is known of. */
        fun average(days: List<DayLine>): Long = average(days.filter { it.isKnown }) { it.onMs.toDouble() }.toLong()

        /** The same for any number [of] a day. A day that isn't over counts only when it's the only one. */
        fun average(days: List<DayLine>, of: (DayLine) -> Double): Double {
            val over = days.filter { it.until == it.end }
            return over.ifEmpty { days }.map(of).average().let { if (it.isNaN()) 0.0 else it }
        }
    }
}
