package io.github.stephenjoy98.pulse.touch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class BucketTest {
    @Test fun batchSurvivesTheTrip() {
        val b = Bucket()
        b.add(GestureKind.TAP, 0.0, 80, intArrayOf(5))
        b.add(GestureKind.LONG_PRESS, 0.0, 900, intArrayOf(HeatGrid.CELLS - 1))
        b.add(GestureKind.SWIPE, 0.12, 200, intArrayOf(5, 41, 77))
        val back = Batch.fromBytes(Batch(42, mapOf(BucketKey(3_600_000, "a.b", true) to b, BucketKey(0, "?", false) to Bucket())).toBytes())
        assertEquals(42L, back.id)
        assertEquals(2, back.buckets.size)
        val r = back.buckets.getValue(BucketKey(3_600_000, "a.b", true))
        assertEquals(listOf(1, 1, 1), listOf(r.taps, r.longPresses, r.swipes))
        assertEquals(0.12, r.metres, 1e-9)
        assertEquals(1180L, r.heldMs)
        assertArrayEquals(b.tapCells, r.tapCells)
        assertArrayEquals(b.swipeCells, r.swipeCells)
    }

    @Test fun addingBucketsAddsEverySquare() {
        val a = Bucket().apply { add(GestureKind.TAP, 1.0, 10, intArrayOf(7)) }
        val b = Bucket().apply { add(GestureKind.TAP, 2.0, 20, intArrayOf(7)) }
        a.add(b)
        assertEquals(2, a.taps)
        assertEquals(2, a.tapCells[7])
        assertEquals(3.0, a.metres, 1e-9)
    }

    @Test fun hoursFollowTheClockEvenHalfAnHourOff() {
        val india = TimeZone.getTimeZone("Asia/Kolkata") // UTC+5:30: its hours begin at half past in UTC
        assertEquals(1_800_000L, TouchReader.hourOf(3_600_000, india))
        assertEquals(3_600_000L, TouchReader.hourOf(7_199_999, TimeZone.getTimeZone("UTC")))
    }

    @Test fun turningTheGrid() {
        assertEquals(HeatGrid.CELLS - 1, HeatGrid.halfTurn(0))
        // Turned to the left (ROTATION_90), the phone's top right corner is at the top left.
        val grid = FloatArray(HeatGrid.CELLS).also { it[HeatGrid.COLUMNS - 1] = 1f }
        assertEquals(0, HeatGrid.sideways(grid).indexOfFirst { it == 1f })
    }

    @Test fun oldSquaresOnTheNewGrid() {
        val old = IntArray(HeatGrid.OLD_COLUMNS * HeatGrid.OLD_ROWS).also { it[HeatGrid.OLD_COLUMNS + 3] = 6 }
        val new = HeatGrid.finer(old, 1)
        assertEquals(6, new.sum())
        assertEquals(setOf(6, 7), new.indices.filter { new[it] > 0 }.map { it % HeatGrid.COLUMNS }.toSet())
        assertEquals(setOf(2, 3), new.indices.filter { new[it] > 0 }.map { it / HeatGrid.COLUMNS }.toSet())
        assertEquals(12, HeatGrid.finer(old, 2).sum())
    }

    @Test fun enlargingKeepsTheLevels() {
        val big = HeatGrid.enlarge(floatArrayOf(0f, 1f, 0f, 1f), 2, 4)
        assertEquals(64, big.size)
        assertEquals(0f, big.first(), 0f)
        assertEquals(1f, big.last(), 0f)
        assertTrue(big.toList().chunked(8).all { it == it.sorted() })
    }

    private fun sample(name: String) = javaClass.getResource("/input_method/$name.txt")!!.readText()

    @Test fun passwordBoxesOnAndroid16And17() {
        for (version in listOf("36", "37.2")) {
            assertEquals(false, PasswordBox.isOpen(sample("$version-none")))
            assertEquals(true, PasswordBox.isOpen(sample("$version-password")))
            assertEquals(true, PasswordBox.isOpen(sample("$version-pin")))
        }
        assertNull(PasswordBox.isOpen("Can't find service: input_method"))
    }

    @Test fun whichBoxTheKeyboardIsFor() {
        val box = "curEditorInfo:\n  inputType=0x200001 imeOptions=0x6\n  packageName=a.b fieldId=-1\n"
        assertEquals("inputType=0x200001 imeOptions=0x6 packageName=a.b fieldId=-1", PasswordBox.field(box + "mInputShown=true\n"))
        assertNull("closed", PasswordBox.field(box + "mInputShown=false\n"))
        assertNull(PasswordBox.field("Can't find service: input_method"))
        for (version in listOf("36", "37.2")) assertTrue(PasswordBox.field(sample("$version-pin")) != PasswordBox.field(sample("$version-password")))
    }

    @Test fun kindsOfPassword() {
        for (t in listOf(0x81, 0x91, 0xe1, 0x12, 0x200081)) assertEquals(true, PasswordBox.isPassword(t))
        for (t in listOf(0, 0x1, 0x21, 0x2, 0x3, 0x2002)) assertEquals(false, PasswordBox.isPassword(t)) // e-mail, number, phone…
    }
}
