package io.github.stephenjoy98.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class UseTest {
    private val hour = 3_600_000L
    private val minute = 60_000L
    private fun of(vararg events: UseEvent, until: Long) = Use.of(events.toList(), until, { it / hour * hour })

    @Test fun timeIsSplitAtTheHour() {
        val use = of(UseEvent(UseEvent.Kind.OPENED, "a", 50 * minute), UseEvent(UseEvent.Kind.LEFT, "a", 75 * minute), until = 3 * hour)
        assertEquals(AppUse(10 * minute, 1), use.apps[0L to "a"])
        assertEquals(AppUse(15 * minute, 0), use.apps[hour to "a"])
    }

    @Test fun ownPagesAndUnlockingBackArentOpens() {
        val use = of(
            UseEvent(UseEvent.Kind.OPENED, "a", 0), UseEvent(UseEvent.Kind.OPENED, "a", minute),
            UseEvent(UseEvent.Kind.LEFT, "a", minute + 5), // the first page pausing late
            UseEvent(UseEvent.Kind.SCREEN_OFF, null, 2 * minute), UseEvent(UseEvent.Kind.UNLOCKED, null, 5 * minute),
            UseEvent(UseEvent.Kind.OPENED, "a", 5 * minute), UseEvent(UseEvent.Kind.OPENED, "b", 6 * minute), until = 7 * minute,
        )
        assertEquals(1, use.apps.getValue(0L to "a").opens)
        assertEquals(AppUse(minute, 1), use.apps[0L to "b"])
        assertEquals(mapOf(0L to 1), use.unlocks)
    }

    @Test fun deletedTimeDoesntComeBack() {
        val events = listOf(
            UseEvent(UseEvent.Kind.UNLOCKED, null, 0), UseEvent(UseEvent.Kind.OPENED, "a", 0), UseEvent(UseEvent.Kind.LEFT, "a", 10 * minute),
            UseEvent(UseEvent.Kind.OPENED, "b", 10 * minute), UseEvent(UseEvent.Kind.LEFT, "b", 20 * minute),
        )
        // Everything until 15 minutes past, while b was open.
        val all = Use.of(events, 30 * minute, { it / hour * hour }) { 15 * minute }
        assertEquals(mapOf((0L to "b") to AppUse(5 * minute, 0)), all.apps)
        assertEquals(emptyMap<Long, Int>(), all.unlocks)
        // Only app a.
        val one = Use.of(events, 30 * minute, { it / hour * hour }) { if (it == "a") 15 * minute else 0 }
        assertEquals(mapOf((0L to "b") to AppUse(10 * minute, 1)), one.apps)
        assertEquals(1, one.unlocks.size)
    }

    @Test fun usualNeedsThreeDaysAndComparesTheHoursThatAreOver() {
        val today = IntArray(24).also { it[8] = 30; it[9] = 1000 }
        val days = (0L..2L).associate { it * 24 * hour + 8 * hour to 20 } + mapOf(20 * hour to 500)
        assertEquals(0.5, Today.moreThanUsual(today, days, 9, ZoneOffset.UTC)!!, 1e-9)
        assertNull(Today.moreThanUsual(today, days.filterKeys { it < 48 * hour }, 9, ZoneOffset.UTC))
    }

    @Test fun periodsIncludeToday() {
        val day = LocalDate.of(2026, 12, 22)
        assertEquals(Period.startOf(day, ZoneOffset.UTC), Period.TODAY.from(day, ZoneOffset.UTC))
        assertEquals(Period.startOf(day.minusDays(6), ZoneOffset.UTC), Period.WEEK.from(day, ZoneOffset.UTC))
        assertEquals(0L, Period.ALL.from(day, ZoneOffset.UTC))
    }
}
