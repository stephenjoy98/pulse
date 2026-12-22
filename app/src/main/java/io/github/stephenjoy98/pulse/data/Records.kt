package io.github.stephenjoy98.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Touches and finger travel of one hour. */
data class HourTotal(val touches: Int, val metres: Double) {
    operator fun plus(o: HourTotal) = HourTotal(touches + o.touches, metres + o.metres)
}

/** Something to reach: a number of touches, or a distance for the finger. */
class Milestone(val title: String, val goal: Double, val isDistance: Boolean, /** What it's called until then. */ val ahead: String = title)

/** Bests and milestones, worked out from all counts each time, so they also fit a restored backup. */
class Records(
    val busiestDay: Best<LocalDate>?, val busiestHour: Best<Instant>?, val longestDay: Best<LocalDate>?,
    /** In the order they were reached, last first. */
    val reached: List<Reached>,
    /** The next few of each kind, the nearest to being reached first. */
    val ahead: List<Ahead>,
) {
    class Best<T>(val at: T, val value: Double)
    class Reached(val milestone: Milestone, val on: LocalDate)
    class Ahead(val milestone: Milestone, val now: Double) {
        val share get() = now / milestone.goal
    }

    companion object {
        private const val AHEAD_OF_EACH = 2

        private fun touches(n: Int, text: String) = Milestone("$text touches", n.toDouble(), false)
        val MILESTONES = listOf(
            touches(1_000, "1,000"), touches(10_000, "10,000"), touches(50_000, "50,000"), touches(100_000, "100,000"), touches(250_000, "250,000"),
            touches(500_000, "500,000"), touches(1_000_000, "1 million"), touches(2_500_000, "2.5 million"), touches(5_000_000, "5 million"), touches(10_000_000, "10 million"),
            Milestone("A 100-metre dash", 100.0, true), Milestone("Climbed the CN Tower", 553.0, true, "Climb the CN Tower"), Milestone("Your finger walked 5 km", 5_000.0, true, "Your finger walks 5 km"),
            Milestone("Half a marathon of scrolling", 21_097.5, true), Milestone("A marathon of scrolling", 42_195.0, true), Milestone("100 km of scrolling", 100_000.0, true),
        )

        fun load(sources: List<Today.Source>, zone: ZoneId = ZoneId.systemDefault()): Records {
            val hours = HashMap<Long, HourTotal>()
            for (s in sources) for ((h, t) in s.counts.hourTotals()) hours.merge(h, t, HourTotal::plus)
            return of(hours, zone)
        }

        /** [hours]: totals by when the hour began. */
        fun of(hours: Map<Long, HourTotal>, zone: ZoneId): Records {
            val days = hours.entries.groupBy({ Period.dayOf(it.key, zone) }, { it.value }).mapValues { it.value.reduce(HourTotal::plus) }.toSortedMap()
            val reached = ArrayList<Reached>()
            var sum = HourTotal(0, 0.0)
            for ((day, t) in days) {
                val before = sum
                sum += t
                MILESTONES.filter { it.goal > before.of(it) && it.goal <= sum.of(it) }.forEach { reached += Reached(it, day) }
            }
            val ahead = MILESTONES.filter { it.goal > sum.of(it) }.groupBy { it.isDistance }.values.flatMap { it.take(AHEAD_OF_EACH) }
                .map { Ahead(it, sum.of(it)) }.sortedByDescending { it.share }
            return Records(
                days.entries.filter { it.value.touches > 0 }.maxByOrNull { it.value.touches }?.let { Best(it.key, it.value.touches.toDouble()) },
                hours.entries.filter { it.value.touches > 0 }.maxWithOrNull(compareBy<Map.Entry<Long, HourTotal>> { it.value.touches }.thenByDescending { it.key })
                    ?.let { Best(Instant.ofEpochMilli(it.key), it.value.touches.toDouble()) },
                days.entries.filter { it.value.metres > 0 }.maxByOrNull { it.value.metres }?.let { Best(it.key, it.value.metres) },
                reached.reversed(), ahead,
            )
        }

        private fun HourTotal.of(m: Milestone) = if (m.isDistance) metres else touches.toDouble()
    }
}
