package io.github.stephenjoy98.pulse.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** What one bar of the totals adds up. Weeks begin on Monday, as in the report. */
enum class Span(val label: String, private val unit: ChronoUnit) {
    DAY("Day", ChronoUnit.DAYS), WEEK("Week", ChronoUnit.WEEKS), MONTH("Month", ChronoUnit.MONTHS), YEAR("Year", ChronoUnit.YEARS);

    /** The first day of the one [day] is in. */
    fun startOf(day: LocalDate): LocalDate = when (this) {
        DAY -> day
        WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTH -> day.withDayOfMonth(1)
        YEAR -> day.withDayOfYear(1)
    }

    /** The first day of the one [n] after the one [day] is in; before it if [n] is negative. */
    fun plus(day: LocalDate, n: Int): LocalDate = startOf(day).plus(n.toLong(), unit)

    /** How many there are from the one of [a] to the one of [b]. */
    fun between(a: LocalDate, b: LocalDate): Int = unit.between(startOf(a), startOf(b)).toInt()
}

/** Finger travel, screen time and unlocks of some time. */
data class Total(val metres: Double = 0.0, val ms: Long = 0, val unlocks: Int = 0) {
    operator fun plus(o: Total) = Total(metres + o.metres, ms + o.ms, unlocks + o.unlocks)
}

/** What Records adds up over days, weeks, months, years and all time. Plain Kotlin, unit-tested. */
class Totals(private val days: Map<LocalDate, Total>, private val today: LocalDate) {
    val all = days.values.fold(Total(), Total::plus)

    /** The first day with any of what [what] picks, or null. */
    fun since(what: (Total) -> Double): LocalDate? = days.filterValues { what(it) > 0 }.keys.minOrNull()

    /** How many days there are from [since] to today, both included. */
    fun daysFrom(since: LocalDate): Int = ChronoUnit.DAYS.between(since, today).toInt() + 1

    /** From the first one with anything in it to the current one, which is last; those without anything are empty. */
    fun of(span: Span): List<Total> {
        val first = days.keys.minOrNull() ?: return listOf(Total())
        val sums = Array(maxOf(span.between(first, today), 0) + 1) { Total() }
        for ((day, t) in days) span.between(first, day).let { if (it in sums.indices) sums[it] += t }
        return sums.asList()
    }

    companion object {
        /** [sources] added up. */
        fun load(sources: List<Today.Source>, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Totals {
            val days = HashMap<LocalDate, Total>()
            fun add(hour: Long, t: Total) { days.merge(Period.dayOf(hour, zone), t, Total::plus) }
            for (s in sources) {
                s.counts.hourTotals().forEach { (h, t) -> add(h, Total(metres = t.metres)) }
                s.counts.useByHour().forEach { (h, ms) -> add(h, Total(ms = ms)) }
                s.counts.unlocksByHour(0, Long.MAX_VALUE).forEach { (h, n) -> add(h, Total(unlocks = n)) }
            }
            return Totals(days, Period.dayOf(now, zone))
        }
    }
}
