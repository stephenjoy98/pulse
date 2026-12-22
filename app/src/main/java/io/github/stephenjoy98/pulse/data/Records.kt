package io.github.stephenjoy98.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Touches and finger travel of one hour. */
data class HourTotal(val touches: Int, val metres: Double) {
    operator fun plus(o: HourTotal) = HourTotal(touches + o.touches, metres + o.metres)
}

/** Bests, worked out from all counts each time, so they also fit a restored backup. */
class Records(val busiestDay: Best<LocalDate>?, val busiestHour: Best<Instant>?, val longestDay: Best<LocalDate>?) {
    class Best<T>(val at: T, val value: Double)

    companion object {
        fun load(sources: List<Today.Source>, zone: ZoneId = ZoneId.systemDefault()): Records {
            val hours = HashMap<Long, HourTotal>()
            for (s in sources) for ((h, t) in s.counts.hourTotals()) hours.merge(h, t, HourTotal::plus)
            return of(hours, zone)
        }

        /** [hours]: totals by when the hour began. */
        fun of(hours: Map<Long, HourTotal>, zone: ZoneId): Records {
            val days = hours.entries.groupBy({ Period.dayOf(it.key, zone) }, { it.value }).mapValues { it.value.reduce(HourTotal::plus) }.toSortedMap()
            return Records(
                days.entries.filter { it.value.touches > 0 }.maxByOrNull { it.value.touches }?.let { Best(it.key, it.value.touches.toDouble()) },
                hours.entries.filter { it.value.touches > 0 }.maxWithOrNull(compareBy<Map.Entry<Long, HourTotal>> { it.value.touches }.thenByDescending { it.key })
                    ?.let { Best(Instant.ofEpochMilli(it.key), it.value.touches.toDouble()) },
                days.entries.filter { it.value.metres > 0 }.maxByOrNull { it.value.metres }?.let { Best(it.key, it.value.metres) },
            )
        }
    }
}
