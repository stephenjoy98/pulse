package io.github.stephenjoy98.pulse.touch

import io.github.stephenjoy98.pulse.data.Level
import io.github.stephenjoy98.pulse.data.Stretch
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

/**
 * What a count belongs to: the hour it happened in ([hour], when that hour began in ms), the app in front, and whether
 * the phone was held sideways. An hour is the finest step Pulse knows; nothing finer ever leaves the reader.
 * [basic]: counted by Basic mode, so its places are approximate and it has no finger travel.
 */
data class BucketKey(val hour: Long, val app: String, val turned: Boolean, val basic: Boolean = false)

/** The totals of one [BucketKey]. Adding is all it can do, so no order can be read back from it. */
class Bucket {
    var taps = 0
    var longPresses = 0
    var swipes = 0
    var metres = 0.0
    var heldMs = 0L
    /** Taps and long presses per square of [HeatGrid]. */
    val tapCells = IntArray(HeatGrid.CELLS)
    /** Swipes per square they passed. */
    val swipeCells = IntArray(HeatGrid.CELLS)

    fun add(gesture: GestureKind, metres: Double, heldMs: Long, cells: IntArray) {
        when (gesture) {
            GestureKind.TAP -> taps++
            GestureKind.LONG_PRESS -> longPresses++
            GestureKind.SWIPE -> swipes++
        }
        this.metres += metres
        this.heldMs += heldMs
        val grid = if (gesture == GestureKind.SWIPE) swipeCells else tapCells
        for (c in cells) grid[c]++
    }

    fun add(other: Bucket) {
        taps += other.taps
        longPresses += other.longPresses
        swipes += other.swipes
        metres += other.metres
        heldMs += other.heldMs
        for (i in tapCells.indices) {
            tapCells[i] += other.tapCells[i]
            swipeCells[i] += other.swipeCells[i]
        }
    }
}

/** What a letter's count belongs to: the day (when it began, in ms) and the letter. Not the app and not the hour. */
data class LetterKey(val day: Long, val letter: String)

/** A handful of buckets on their way from the reader to the app; [id] lets the app store each batch only once. */
class Batch(
    val id: Long, val buckets: Map<BucketKey, Bucket>, val letters: Map<LetterKey, Int> = emptyMap(),
    /** When the phone was on and off the charger. */
    val charger: List<Stretch> = emptyList(),
    /** The battery, each time its level changed. */
    val battery: List<Level> = emptyList(),
) {
    fun toBytes(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            writeLong(id)
            writeInt(buckets.size)
            for ((key, b) in buckets) {
                writeLong(key.hour); writeUTF(key.app); writeBoolean(key.turned)
                writeInt(b.taps); writeInt(b.longPresses); writeInt(b.swipes); writeDouble(b.metres); writeLong(b.heldMs)
                for (cells in listOf(b.tapCells, b.swipeCells)) Cells.encode(cells).let { writeInt(it.size); write(it) }
            }
            writeInt(letters.size)
            // By the alphabet, so not even which letter came first is passed on.
            for ((key, n) in letters.entries.sortedWith(compareBy({ it.key.day }, { it.key.letter }))) { writeLong(key.day); writeUTF(key.letter); writeInt(n) }
            writeInt(charger.size)
            for (s in charger) { writeLong(s.from); writeLong(s.to); writeBoolean(s.on) }
            writeInt(battery.size)
            for (l in battery) { writeLong(l.time); writeInt(l.percent) }
        }
    }.toByteArray()

    companion object {
        fun fromBytes(bytes: ByteArray): Batch = DataInputStream(ByteArrayInputStream(bytes)).run {
            val id = readLong()
            val buckets = List(readInt()) {
                val key = BucketKey(readLong(), readUTF(), readBoolean())
                val b = Bucket()
                b.taps = readInt(); b.longPresses = readInt(); b.swipes = readInt(); b.metres = readDouble(); b.heldMs = readLong()
                for (cells in listOf(b.tapCells, b.swipeCells)) Cells.addTo(cells, ByteArray(readInt()).also { readFully(it) })
                key to b
            }.toMap()
            val letters = List(readInt()) { LetterKey(readLong(), readUTF()) to readInt() }.toMap()
            Batch(id, buckets, letters, List(readInt()) { Stretch(readLong(), readLong(), readBoolean()) }, List(readInt()) { Level(readLong(), readInt()) })
        }
    }
}

/** Grids as bytes, squares without touches left out: most of a screen is never touched in an hour. */
object Cells {
    fun encode(cells: IntArray): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).run {
            cells.forEachIndexed { i, n -> if (n != 0) { writeShort(i); writeInt(n) } }
        }
    }.toByteArray()

    /** Adds what [encode] wrote to [cells]. */
    fun addTo(cells: IntArray, bytes: ByteArray) {
        val from = ByteBuffer.wrap(bytes)
        repeat(bytes.size / 6) {
            val i = from.getShort().toInt() and 0xffff
            val n = from.getInt()
            if (i < cells.size) cells[i] += n
        }
    }
}
