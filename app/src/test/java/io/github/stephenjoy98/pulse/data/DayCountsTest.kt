package io.github.stephenjoy98.pulse.data

import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.GestureKind
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.LetterKey
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream

class DayCountsTest {
    private val hour = 3_600_000L

    private fun packed(json: String) = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o).use { it.write(json.toByteArray()) } }.toByteArray()

    /** A version before 0.15 doesn't look at "basic", and so can't put it in the place of the exact counts. */
    @Test fun basicModeStaysApart() {
        val exact = BucketKey(7_200_000, "a", false)
        val counts = DayCounts(mapOf(exact to Bucket().apply { taps = 5 }, exact.copy(basic = true) to Bucket().apply { taps = 2; tapCells[9] = 2 }), emptyMap(), emptyMap())
        val back = DayCounts.fromBytes(counts.toBytes()).touches
        assertEquals(5, back.getValue(exact).taps)
        assertEquals(2, back.getValue(exact.copy(basic = true)).tapCells[9])
        assertEquals(2, back.size)
    }

    @Test
    fun comesBackAsItWas() {
        val b = Bucket().apply {
            add(GestureKind.TAP, 0.0, 70, intArrayOf(5))
            add(GestureKind.LONG_PRESS, 0.0, 700, intArrayOf(HeatGrid.CELLS - 1))
            add(GestureKind.SWIPE, 0.041, 200, intArrayOf(5, 6, 7))
        }
        val key = BucketKey(7 * hour, "app.one", true)
        val day = DayCounts(mapOf(key to b), mapOf((7 * hour to "app.one") to AppUse(61_000, 2)), mapOf(7 * hour to 3), mapOf("app.one" to "Één \"app\""))
        val back = DayCounts.fromBytes(day.toBytes())
        val r = back.touches.getValue(key)
        assertEquals(listOf(1, 1, 1), listOf(r.taps, r.longPresses, r.swipes))
        assertEquals(b.metres, r.metres, 1e-9)
        assertEquals(b.heldMs, r.heldMs)
        assertArrayEquals(b.tapCells, r.tapCells)
        assertArrayEquals(b.swipeCells, r.swipeCells)
        assertEquals(day.use, back.use)
        assertEquals(day.unlocks, back.unlocks)
        assertEquals(day.names, back.names)
    }

    @Test
    fun lettersComeBackAndSayNothingOfTheirOrder() {
        val a = mapOf(LetterKey(0, "e") to 9, LetterKey(0, "a") to 2, LetterKey(3 * hour, "é") to 1)
        val b = a.entries.reversed().associate { it.key to it.value }
        val day = DayCounts(emptyMap(), emptyMap(), emptyMap(), letters = a)
        assertEquals(a, DayCounts.fromBytes(day.toBytes()).letters)
        assertArrayEquals(day.toBytes(), DayCounts(emptyMap(), emptyMap(), emptyMap(), letters = b).toBytes())
        assertArrayEquals(Batch(1, emptyMap(), a).toBytes(), Batch(1, emptyMap(), b).toBytes())
        assertEquals(a, Batch.fromBytes(Batch(1, emptyMap(), a).toBytes()).letters)
    }

    /** What a later Pulse, or one on a computer, may write. */
    @Test
    fun skipsWhatItDoesNotKnow() {
        val day = DayCounts.fromBytes(packed("""{"mouse": [{"h": 0, "clicks": 4}], "use": [{"h": 0, "app": "x.exe", "ms": 5}]}"""))
        assertTrue(day.touches.isEmpty())
        assertEquals(5L, day.use.getValue(0L to "x.exe").ms)
        val other = DayCounts.fromBytes(packed("""{"grid": [50, 50], "touches": [{"h": 0, "app": "a", "taps": 2, "tapCells": [3, 2]}]}""")).touches.values.single()
        assertEquals(2, other.taps)
        assertEquals("squares of another grid", 0, other.tapCells.sum())
    }

    /** Backups made up to 0.6.0. */
    @Test
    fun squaresFromBefore() {
        val json = """{"grid": [36, 78], "touches": [{"h": 0, "app": "a.b", "taps": 3, "swipes": 2, "tapCells": [2807, 3], "swipeCells": [0, 2]}]}"""
        val bytes = java.io.ByteArrayOutputStream().also { out -> java.util.zip.DeflaterOutputStream(out).use { it.write(json.toByteArray()) } }.toByteArray()
        val b = DayCounts.fromBytes(bytes).touches.values.single()
        assertEquals(3, b.tapCells.sum())
        assertTrue(b.tapCells.last() > 0)
        assertEquals(listOf(1, 1), b.swipeCells.take(2))
    }

    @Test
    fun daysAreOfUtc() {
        assertEquals(0L, DayCounts.dayOf(23 * hour))
        assertEquals(1L, DayCounts.dayOf(24 * hour))
        assertEquals(-1L, DayCounts.dayOf(-1))
    }

    /** A full day must stay well within a Firestore document. */
    @Test
    fun aBusyDayIsSmall() {
        val random = kotlin.random.Random(1)
        val day = DayCounts((0 until 18).flatMap { h -> (0 until 10).map { a ->
            BucketKey(h * hour, "com.example.app$a", false) to Bucket().apply { repeat(60) { add(GestureKind.TAP, 0.0, 70, intArrayOf(random.nextInt(HeatGrid.CELLS))) } }
        } }.toMap(), emptyMap(), emptyMap())
        val size = day.toBytes().size
        assertTrue("$size bytes", size < 100_000)
    }
}
