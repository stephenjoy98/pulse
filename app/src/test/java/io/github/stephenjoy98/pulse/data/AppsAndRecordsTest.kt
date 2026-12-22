package io.github.stephenjoy98.pulse.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class AppsAndRecordsTest {
    private val zone = ZoneId.of("America/Vancouver")
    private val today = LocalDate.of(2026, 12, 22)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun sortsByWhatIsAsked() {
        val a = AppTotals("a", Touches(taps = 100), ms = 600_000, opens = 1, countedMs = 600_000)
        val b = AppTotals("b", Touches(taps = 50), ms = 7_200_000, opens = 9, countedMs = 120_000)
        val onlyWatched = AppTotals("c", Touches(), ms = 900_000, opens = 2, countedMs = 900_000)
        val all = listOf(a, b, onlyWatched)
        fun order(sort: AppSort) = AppTotals.sorted(all, sort).joinToString("") { it.app }
        assertEquals("ab", order(AppSort.TOUCHES))
        assertEquals("bca", order(AppSort.TIME))
        assertEquals("ba", order(AppSort.PER_MINUTE))
        assertEquals("bca", order(AppSort.OPENED))
        assertEquals("only the time in which touches were counted", 25.0, b.perMinute!!, 1e-9)
        assertNull(AppTotals("d", Touches(taps = 9), countedMs = 59_000).perMinute)
    }

    @Test
    fun addsUpDevices() {
        val sum = AppTotals.merge(listOf(
            listOf(AppTotals("a", Touches(1, 2, 3, 0.5), 10, 1, 5)), listOf(AppTotals("a", Touches(1, 1, 1, 0.5), 20, 2, 6), AppTotals("b")),
        )).associateBy { it.app }
        assertEquals(AppTotals("a", Touches(2, 3, 4, 1.0), 30, 3, 11), sum["a"])
        assertEquals(2, sum.size)
    }

    @Test
    fun barsOfAWeek() {
        val hours = mapOf(at(today, 0) to 10, at(today, 23) to 20, at(today.minusDays(2), 5) to 30)
        val bars = Bars.of(hours, Period.WEEK, today.minusDays(2), today, zone, Locale.ENGLISH)
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 30, 0, 30), bars.values)
        assertEquals(listOf("Wed", "Thu", "Fri", "Sat", "Sun", "Mon", "Tue"), bars.labels)
        assertEquals("over the three days since counting began", "20 a day", bars.note)
    }

    @Test
    fun barsOfAllTimeBecomeMonths() {
        val first = LocalDate.of(2026, 10, 31)
        val bars = Bars.of(mapOf(at(first, 23) to 5, at(today, 1) to 7), Period.ALL, first, today, zone, Locale.ENGLISH)
        assertEquals("Month by month", bars.title)
        assertEquals(listOf("Oct", "Nov", "Dec"), bars.labels)
        assertArrayEquals(intArrayOf(5, 0, 7), bars.values)
        assertEquals("Day by day", Bars.of(emptyMap(), Period.ALL, today.minusDays(30), today, zone).title)
        assertEquals(1, Bars.of(emptyMap(), Period.ALL, today, today, zone).values.size)
    }

    @Test
    fun bestsAndMilestones() {
        val d1 = today.minusDays(3)
        val r = Records.of(mapOf(
            at(d1, 9) to HourTotal(900, 90.0), at(d1, 10) to HourTotal(50, 5.0),
            at(today, 8) to HourTotal(500, 480.0), at(today, 9) to HourTotal(500, 20.0),
        ), zone)
        assertEquals(today, r.busiestDay!!.at)
        assertEquals(1000.0, r.busiestDay!!.value, 0.0)
        assertEquals(at(d1, 9), r.busiestHour!!.at.toEpochMilli())
        assertEquals(500.0, r.longestDay!!.value, 1e-9)
        assertEquals(setOf("1,000 touches", "A 100-metre dash", "Climbed the CN Tower"), r.reached.map { it.milestone.title }.toSet())
        assertTrue(r.reached.all { it.on == today })
        assertEquals(4, r.ahead.size)
        assertEquals("10,000 touches", r.ahead.first().milestone.title)
        assertEquals(0.195, r.ahead.first().share, 1e-9)
    }

    @Test
    fun nothingYet() {
        val r = Records.of(emptyMap(), zone)
        assertNull(r.busiestDay)
        assertTrue(r.reached.isEmpty())
        assertEquals(0.0, r.ahead.first().share, 0.0)
    }
}
