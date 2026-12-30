package io.github.stephenjoy98.pulse.data

import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.BatteryLog
import io.github.stephenjoy98.pulse.touch.Power
import io.github.stephenjoy98.pulse.ui.Scale
import io.github.stephenjoy98.pulse.ui.dateName
import io.github.stephenjoy98.pulse.ui.rangeName
import io.github.stephenjoy98.pulse.ui.windowName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class TimelineTest {
    private val m = Stretches.MINUTE_MS
    private val h = 60 * m
    private fun s(from: Int, to: Int, on: Boolean) = Stretch(from * m, to * m, on)
    private fun l(at: Int, percent: Int) = Level(at * m, percent)
    private fun a(app: String, from: Int, to: Int) = AppTime(app, from * m, to * m)

    init { Locale.setDefault(Locale.CANADA) }

    @Test fun appsByTheMinute() {
        fun e(kind: UseEvent.Kind, app: String?, minute: Int, seconds: Int = 0) = UseEvent(kind, app, minute * m + seconds * 1000L)
        val events = listOf(
            e(UseEvent.Kind.OPENED, "a", 1), e(UseEvent.Kind.OPENED, "a", 3), e(UseEvent.Kind.OPENED, "b", 5, 10),
            e(UseEvent.Kind.SCREEN_OFF, null, 9), e(UseEvent.Kind.OPENED, "c", 20, 1), e(UseEvent.Kind.LEFT, "c", 20, 9),
        )
        assertEquals("c was there for too short", listOf(a("a", 1, 5), a("b", 5, 9)), Use.of(events, 30 * m, { 0 }).times)
        assertEquals("deleted until 4", listOf(a("a", 4, 5), a("b", 5, 9)), Use.of(events, 30 * m, { 0 }) { 4 * m }.times)
    }

    @Test fun restoringFillsTheGaps() {
        assertEquals(listOf(a("b", 0, 2), a("b", 5, 8), a("c", 8, 9)), AppTimes.missing(listOf(a("a", 2, 5)), listOf(a("b", 0, 8), a("c", 8, 9))))
        assertEquals(listOf(a("b", 0, 8)), AppTimes.missing(emptyList(), listOf(a("b", 0, 8))))
    }

    @Test fun batteryLooks() {
        val log = BatteryLog()
        log.see(0, 80); log.see(15_000, 80); log.see(5 * m, 79); log.see(5 * m + 9000, 78)
        assertEquals(listOf(l(0, 80), l(5, 78)), log.take())
        log.see(6 * m, 78)
        assertTrue(log.take().isEmpty())
        log.see(7 * m, null); log.see(90 * m, 78)
        assertEquals("told again after a time nobody looked", listOf(l(90, 78)), log.take())
    }

    @Test fun batteryFromAndroid() {
        val dump = "Current Battery Service state:\n  AC powered: true\n  status: 2\n  level: 71\n  scale: 100\n  voltage: 4123\n"
        assertEquals(71, Power.percent(dump))
        assertEquals(true, Power.look(dump).on)
        assertEquals(50, Power.percent("  level: 100\n  scale: 200\n"))
        assertNull(Power.percent("Can't find service: battery"))
    }

    @Test fun batteryLines() {
        val lines = Battery.lines(listOf(l(10, 80), l(20, 70), l(100, 90)), listOf(s(0, 15, false), s(15, 40, true), s(100, 130, false)))
        // The charger was known from 0 on, the battery only from 10.
        assertEquals(listOf(listOf(l(10, 80), l(20, 70), l(40, 70)), listOf(l(100, 90), l(130, 90))), lines)
        assertEquals(75.0, Battery.at(lines, 15 * m)!!, 1e-9)
        assertEquals(80.0, Battery.at(lines, 10 * m)!!, 1e-9)
        assertEquals(90.0, Battery.at(lines, 130 * m)!!, 1e-9)
        assertNull(Battery.at(lines, 50 * m))
        assertNull(Battery.at(lines, 0))
        val used = Battery.lines(listOf(l(0, 80), l(10, 60), l(20, 100), l(30, 90)), listOf(s(0, 40, false)))
        assertEquals("charging in between doesn't take off", 30.0, Battery.used(used, 0, 40 * m), 1e-9)
        assertEquals(10.0, Battery.used(used, 5 * m, 20 * m), 1e-9)
        assertEquals(0.0, Battery.used(used, 50 * m, 60 * m), 1e-9)
        val day = Battery.hours(listOf(listOf(l(70, 50), l(200, 50))), 0, 24 * h)
        assertEquals(listOf(null, 50.0, 50.0, 50.0, null), day.take(5))
    }

    @Test fun newTimesSurviveTheTrips() {
        val levels = listOf(l(3, 88), l(9, 87))
        assertEquals(levels, Batch.fromBytes(Batch(1, emptyMap(), battery = levels).toBytes()).battery)
        val apps = listOf(a("a", 0, 3), a("b", 3, 5), a("a", 5, 6))
        val back = DayCounts.fromBytes(DayCounts(emptyMap(), emptyMap(), emptyMap(), appTimes = apps, battery = levels).toBytes())
        assertEquals(apps, back.appTimes)
        assertEquals(levels, back.battery)
        assertTrue(back.stretches.isEmpty())
    }

    @Test fun windowStaysInside() {
        val w = Window(100 * h, 24 * h)
        assertEquals(Window(88 * h, 24 * h), w.moved(-0.5f))
        assertEquals(6 * h, w.zoomed(4f, 0.5f).span)
        assertEquals("the middle stays", 112 * h, w.zoomed(4f, 0.5f).let { it.from + it.span / 2 })
        assertEquals(Window.LEAST_MS, w.zoomed(1000f, 0f).span)
        assertEquals(Window.MOST_MS, w.zoomed(0.1f, 0f).span)
        assertEquals(76 * h, w.within(0, 100 * h).from)
        assertEquals(100 * h, w.moved(-3f).within(100 * h, 200 * h).from)
        assertEquals("a first day with an hour less", 0L, Window(5, 24 * h).within(h, 24 * h).from)
    }

    @Test fun windowNames() {
        // Canadian English has "Dec." with some versions of Java and "Dec" with others.
        Locale.setDefault(Locale.US)
        val zone = ZoneOffset.UTC
        val today = LocalDate.of(2026, 12, 22)
        val t = Period.startOf(today, zone)
        assertEquals("Today", windowName(Window(t, 24 * h), today, zone))
        assertEquals("Today 17:00 – 23:00", windowName(Window(t + 17 * h, 6 * h), today, zone))
        assertEquals("Today 18:00 – 24:00", windowName(Window(t + 18 * h, 6 * h), today, zone))
        assertEquals("21 Dec 12:00 – 22 Dec 12:00", windowName(Window(t - 12 * h, 24 * h), today, zone))
        assertEquals("Mon, 2026-12-21", windowName(Window(t - 24 * h, 24 * h), today, zone))
        val vancouver = ZoneId.of("America/Vancouver")
        val short = LocalDate.of(2026, 3, 8)
        assertEquals("23 hours are a whole day too", "Today", windowName(Window(Period.startOf(short, vancouver), 23 * h), short, vancouver))
    }

    @Test fun dateNames() {
        val today = LocalDate.of(2026, 12, 23) // a Wednesday
        assertEquals("Today", dateName(Span.DAY, today, today, ZoneOffset.UTC))
        assertEquals("This week", dateName(Span.WEEK, today.minusDays(2), today, ZoneOffset.UTC))
        assertEquals("14 to 20 December", dateName(Span.WEEK, today.minusDays(3), today, ZoneOffset.UTC))
        assertEquals("December 2026", dateName(Span.MONTH, today, today, ZoneOffset.UTC))
    }

    @Test fun batteryRange() {
        val lines = listOf(listOf(Level(0, 100), Level(10 * h, 50), Level(12 * h, 80)))
        assertEquals("in between two levels too", 75.0 to 90.0, Battery.range(lines, 2 * h, 5 * h))
        assertEquals(50.0 to 80.0, Battery.range(lines, 10 * h, 40 * h))
        assertNull(Battery.range(lines, 12 * h, 40 * h))
    }

    @Test fun totalsPerSpan() {
        val today = LocalDate.of(2026, 12, 22) // a Tuesday
        val totals = Totals(mapOf(today to Total(1.0, 10, 1), today.minusDays(1) to Total(2.0, 20, 2), today.minusDays(2) to Total(4.0, 40, 4), LocalDate.of(2025, 12, 31) to Total(unlocks = 8)), today)
        assertEquals(listOf(4.0, 2.0, 1.0), totals.of(Span.DAY).takeLast(3).map { it.metres })
        assertEquals(357, totals.of(Span.DAY).size)
        assertEquals("the week begins on Monday", listOf(4.0, 3.0), totals.of(Span.WEEK).takeLast(2).map { it.metres })
        assertEquals(13, totals.of(Span.MONTH).size)
        assertEquals(listOf(8, 7), totals.of(Span.YEAR).map { it.unlocks })
        assertEquals(15, totals.all.unlocks)
        assertEquals(today.minusDays(2), totals.since { it.metres })
        assertEquals(3, totals.daysFrom(today.minusDays(2)))
        assertEquals(LocalDate.of(2026, 12, 14), Span.WEEK.plus(today, -1))
        assertEquals("nothing yet: one empty bar", listOf(Total()), Totals(emptyMap(), today).of(Span.DAY))
    }

    @Test fun rangeNames() {
        val today = LocalDate.of(2026, 12, 22)
        assertEquals("9 to 22 December", rangeName(Span.DAY, today.minusDays(13), today, today))
        assertEquals("29 November to 12 December", rangeName(Span.DAY, LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 12), today))
        assertEquals("a week isn't over yet", "21 to 22 December", rangeName(Span.WEEK, LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 21), today))
        assertEquals("January to December 2026", rangeName(Span.MONTH, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 1), today))
    }

    @Test fun roundScales() {
        assertEquals(Scale(200.0, listOf("0", "100 m", "200 m")), Scale.metres(140.0))
        assertEquals(Scale(3000.0, listOf("0", "1.5 km", "3 km")), Scale.metres(2550.0))
        assertEquals(Scale(8 * 3_600_000.0, listOf("0", "4 h", "8 h")), Scale.time(7.1 * 3_600_000))
        assertEquals(listOf("0", "20 min", "40 min"), Scale.time(25 * 60_000.0).labels)
        assertEquals(listOf("0", "50", "100"), Scale.count(84.0).labels)
        assertEquals("no half an unlock", listOf("0", "2", "4"), Scale.count(3.0).labels)
        assertEquals(listOf("0", "1", "2"), Scale.count(0.0).labels)
    }
}
