package io.github.stephenjoy98.pulse.data

import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.ChargerLog
import io.github.stephenjoy98.pulse.touch.Power
import io.github.stephenjoy98.pulse.ui.BarPiece
import io.github.stephenjoy98.pulse.ui.BarPieces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StretchTest {
    private val m = Stretches.MINUTE_MS
    private fun s(from: Int, to: Int, on: Boolean) = Stretch(from * m, to * m, on)

    @Test fun tidying() {
        assertEquals(listOf(s(0, 9, true), s(9, 12, false)), Stretches.tidy(listOf(s(9, 12, false), s(0, 5, true), s(5, 9, true), s(3, 3, false))))
        assertEquals("a hole stays", 2, Stretches.tidy(listOf(s(0, 5, true), s(6, 9, true))).size)
    }

    @Test fun replacingAndFilling() {
        val old = listOf(s(0, 10, false), s(10, 20, true))
        assertEquals(listOf(s(0, 5, false), s(5, 15, true), s(15, 18, false), s(18, 20, true)), Stretches.replace(old, 5 * m, 18 * m, listOf(s(0, 15, true), s(15, 30, false))))
        assertEquals(listOf(s(0, 5, false), s(5, 8, true), s(8, 10, false)), Stretches.fill(listOf(s(5, 8, true)), listOf(s(0, 10, false))))
    }

    @Test fun screenFromHistory() {
        val switches = listOf(100 * m to true, 103 * m + 10_000 to false)
        // Off since the last known minute, as nothing was switched in between.
        assertEquals(listOf(s(90, 100, false), s(100, 103, true), s(103, 110, false)), Stretches.screen(switches, 0, 110 * m + 59_000, s(80, 90, false)))
        assertEquals("what was before isn't known", 100 * m, Stretches.screen(switches, 95 * m, 110 * m, s(80, 90, false)).first().from)
        assertEquals("no switch: as it was", listOf(s(90, 110, true)), Stretches.screen(emptyList(), 0, 110 * m, s(80, 90, true)))
        assertTrue(Stretches.screen(emptyList(), 0, 110 * m, null).isEmpty())
    }

    @Test fun chargerLooks() {
        val log = ChargerLog()
        log.see(0, 0, true)
        log.see(5 * m, 5 * m, true)
        assertEquals(listOf(s(0, 5, true)), log.take())
        assertTrue("nothing new within the minute", log.take().isEmpty())
        // Asleep for hours, woken by unplugging.
        log.see(300 * m, 300 * m, false)
        log.see(302 * m, 302 * m, false)
        assertEquals(listOf(s(5, 300, true), s(300, 302, false)), log.take())
        // A short failure leaves no hole, a long one does.
        log.see(303 * m, 303 * m, null)
        log.see(304 * m, 304 * m, false)
        assertEquals(listOf(s(302, 304, false)), log.take())
        log.see(305 * m, 305 * m, null)
        log.see(400 * m, 400 * m, false)
        log.see(401 * m, 401 * m, false)
        assertEquals(listOf(s(400, 401, false)), log.take())
        // The clock was set an hour back.
        log.see(342 * m, 402 * m, false)
        log.see(343 * m, 403 * m, false)
        assertEquals(listOf(s(342, 343, false)), log.take())
    }

    @Test fun chargerFromAndroid() {
        assertEquals(true, Power.isOn("Current Battery Service state:\n  AC powered: false\n  USB powered: true\n  Wireless powered: false\n  Dock powered: false\n  Max charging current: 0\n"))
        assertEquals(false, Power.isOn("  AC powered: false\r\n  USB powered: false\r\n"))
        assertNull(Power.isOn("Can't find service: battery"))
    }

    @Test fun surviveTheTrips() {
        val list = listOf(s(1, 5, true), s(5, 9, false))
        assertEquals(list, Batch.fromBytes(Batch(1, emptyMap(), charger = list).toBytes()).charger)
        val day = DayCounts(emptyMap(), emptyMap(), emptyMap(), stretches = mapOf(Switched.CHARGER to list))
        assertEquals(day.stretches, DayCounts.fromBytes(day.toBytes()).stretches)
    }

    @Test fun weekOfDays() {
        val zone = ZoneId.of("America/New_York")
        // The clocks went back on 1 November 2026: that day had 25 hours.
        val now = LocalDate.of(2026, 11, 2).atTime(6, 0).atZone(zone).toInstant().toEpochMilli()
        val sunday = Period.startOf(LocalDate.of(2026, 11, 1), zone)
        val days = Through.days(listOf(Stretch(sunday, sunday + 60 * m, true), Stretch(sunday + 60 * m, now - 60 * m, false)), LocalDate.of(2026, 10, 27), LocalDate.of(2026, 11, 8), now, Long.MAX_VALUE, zone)
        assertEquals(13, days.size)
        assertEquals(24 * 60 * m, days[5].offMs)
        assertEquals(60 * m, days[6].unknownMs)
        assertEquals(0L, days[5].unknownMs)
        assertEquals("today isn't over", 60 * m, Through.average(days))
        assertEquals("the only day counts even if it isn't over", days[6].onMs, Through.average(days.subList(6, 7)))
        assertTrue(!days[0].isKnown && !days[0].isToCome)
        assertTrue(days[7].isToCome && days[7].unknownMs == 0L)
    }

    @Test fun piecesFillTheBar() {
        val known = listOf(BarPiece(0f, 100f, false), BarPiece(100f, 101f, true), BarPiece(101f, 102f, false), BarPiece(102f, 103f, true), BarPiece(103f, 200f, false))
        assertEquals(
            listOf(BarPiece(0f, 100f, false), BarPiece(100f, 106f, true), BarPiece(106f, 200f, false), BarPiece(200f, 300f, null)),
            BarPieces.of(known, 300f, 4f),
        )
        assertEquals(listOf(BarPiece(0f, 300f, null)), BarPieces.of(emptyList(), 300f, 4f))
        assertEquals("the last minutes stay in the bar", listOf(BarPiece(0f, 296f, false), BarPiece(296f, 300f, true)), BarPieces.of(listOf(BarPiece(0f, 299f, false), BarPiece(299f, 300f, true)), 300f, 4f))
    }
}
