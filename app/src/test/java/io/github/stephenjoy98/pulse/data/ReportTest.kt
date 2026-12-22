package io.github.stephenjoy98.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

class ReportTest {
    private val zone = ZoneId.of("America/Vancouver")
    private val tuesday = LocalDate.of(2026, 12, 22)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val apps = listOf(
        AppHour(at(tuesday, 9), "a", Touches(taps = 5, longPresses = 1, swipes = 2, metres = 0.5)), AppHour(at(tuesday, 9), "b", Touches(taps = 3), 90_000),
        AppHour(at(tuesday, 10), "video", ms = 3_000_000), AppHour(at(tuesday, 10), "b", ms = 60_000),
        AppHour(at(tuesday.minusDays(2), 23), "b", Touches(taps = 40)),
    )
    private fun rows(step: Step, firstDay: DayOfWeek = DayOfWeek.MONDAY) = Report.rows(apps, mapOf(at(tuesday, 9) to 2, at(tuesday, 11) to 0), step, firstDay, zone)

    @Test
    fun hoursNewestFirst() {
        val r = rows(Step.HOUR)
        assertEquals(listOf(at(tuesday, 10), at(tuesday, 9), at(tuesday.minusDays(2), 23)), r.map { it.start })
        assertEquals("without touches, the app looked at longest", "video", r[0].top)
        assertEquals("a", r[1].top)
        assertEquals(11, r[1].touches.all)
        assertEquals(2, r[1].unlocks)
        assertNull(Report.rows(emptyList(), mapOf(at(tuesday, 9) to 1), Step.HOUR, DayOfWeek.MONDAY, zone).single().top)
    }

    @Test
    fun daysWeeksMonths() {
        assertEquals(listOf(11, 40), rows(Step.DAY).map { it.touches.all })
        // The 20th is a Sunday: another week if weeks start on Monday, the same if they start on Sunday.
        assertEquals(listOf(11, 40), rows(Step.WEEK).map { it.touches.all })
        assertEquals(at(LocalDate.of(2026, 12, 20), 0), rows(Step.WEEK, DayOfWeek.SUNDAY).single().start)
        val month = rows(Step.MONTH).single()
        assertEquals(at(LocalDate.of(2026, 12, 1), 0), month.start)
        assertEquals("b", month.top)
        assertEquals(3_150_000L, month.screenMs)
    }

    @Test
    fun gridOfAWeek() {
        val grid = Report.grid(rows(Step.HOUR), tuesday.minusDays(6), zone)
        assertEquals(11, grid[6][9])
        assertEquals(40, grid[4][23])
        assertEquals(51, grid.sumOf { it.sum() })
    }

    @Test
    fun bothHoursWhenTheClocksGoBack() {
        val first = LocalDate.of(2026, 11, 1).atTime(1, 0).atZone(ZoneId.of("America/New_York")).toInstant().toEpochMilli()
        val r = Report.rows(listOf(AppHour(first, "a", Touches(1)), AppHour(first + 3_600_000, "a", Touches(2))), emptyMap(), Step.HOUR, DayOfWeek.MONDAY, ZoneId.of("America/New_York"))
        assertEquals(listOf(2, 1), r.map { it.touches.all })
    }

    @Test
    fun csvIsSafeAndPlain() {
        val csv = Report.csv(rows(Step.HOUR), Step.HOUR, zone) { if (it == "a") "=Evil, \"app\"" else "Fine" }.split("\r\n")
        assertEquals("hour,touches,taps,long_presses,swipes,finger_travel_m,screen_time_min,unlocks,top_app,top_app_id", csv[0])
        assertEquals("2026-12-20 23:00,40,40,0,0,0.00,0.0,0,Fine,b", csv[1])
        assertEquals("2026-12-22 09:00,11,8,1,2,0.50,1.5,2,\"'=Evil, \"\"app\"\"\",a", csv[2])
        assertEquals(5, csv.size)
    }
}
