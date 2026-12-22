package io.github.stephenjoy98.pulse.touch

import android.os.Bundle
import android.os.Process
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/**
 * Reads the touchscreen straight from the kernel (/dev/input/event*), which only ADB's user and the system may do, and
 * keeps totals in memory. Nothing is written to storage.
 *
 * It only listens: apps get their touches exactly as before.
 *
 * @param isLocked whether the lock screen is up, or null when that can't be told. Touches are then left out, so a PIN
 *   never counts; how many were left out is reported.
 */
class TouchReader(private val isLocked: () -> Boolean?) {
    private val lock = Any()
    private var grid: HeatGrid? = null
    private var screens = emptyList<Touchscreen>()
    private var parsers = emptyList<TouchParser>()
    private var taps = 0
    private var longPresses = 0
    private var swipes = 0
    private var leftOut = 0
    private var lockUnknown = 0
    private var distancePx = 0.0
    private var heldMs = 0L
    private var dpi = 0f
    private var mostFingers = 0
    private var error: String? = null

    /** Writing to this wakes the reading threads so they can stop; closing a file doesn't interrupt a poll. */
    private var stopPipe: Array<FileDescriptor>? = null
    private var threads = emptyList<Thread>()

    /** Starts from zero. Returns what went wrong, or null. */
    fun start(widthPx: Int, heightPx: Int, density: Float, dpi: Float): String? {
        stop()
        val listing = try {
            ProcessBuilder("getevent", "-p").redirectErrorStream(true).start().let { p ->
                p.outputStream.close()
                p.inputStream.bufferedReader().readText().also { p.waitFor() }
            }
        } catch (e: Exception) {
            return "getevent failed: $e"
        }
        val found = Touchscreens.parse(listing)
        if (found.isEmpty()) return "No touchscreen found. getevent said: ${listing.take(300)}"
        val opened = mutableListOf<Pair<Touchscreen, FileDescriptor>>()
        for (screen in found) {
            try {
                opened += screen to Os.open(screen.path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0)
            } catch (e: Exception) {
                opened.forEach { Os.close(it.second) }
                return "Can't open ${screen.path}: $e"
            }
        }
        val pipe = Os.pipe()
        synchronized(lock) {
            val heat = HeatGrid(widthPx, heightPx)
            grid = heat
            screens = found
            taps = 0; longPresses = 0; swipes = 0; leftOut = 0; lockUnknown = 0; mostFingers = 0
            distancePx = 0.0; heldMs = 0
            this.dpi = dpi
            error = null
            stopPipe = pipe
            parsers = opened.map { (screen, _) ->
                TouchParser(screen.range, widthPx, heightPx, slop = 8 * density, Counter(heat))
            }
            threads = opened.mapIndexed { i, (screen, file) ->
                thread(name = "touch-$i") { read(file, pipe[0], parsers[i], screen) }
            }
        }
        return null
    }

    /** Stops reading; the counts stay until the next [start]. */
    fun stop() {
        val (pipe, running) = synchronized(lock) {
            (stopPipe to threads).also { stopPipe = null; threads = emptyList() }
        }
        if (pipe == null) return
        Os.write(pipe[1], byteArrayOf(1), 0, 1) // never read, so it wakes every thread
        running.forEach { it.join(1000) }
        pipe.forEach { runCatching { Os.close(it) } }
    }

    private fun read(file: FileDescriptor, stop: FileDescriptor, parser: TouchParser, screen: Touchscreen) {
        // struct input_event is a timeval (two longs), then type, code and value: 24 bytes, or 16 in a 32-bit process.
        val wide = Process.is64Bit()
        val size = if (wide) 24 else 16
        val bytes = ByteArray(size * 64)
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder())
        val waits = arrayOf(file, stop).map { d ->
            StructPollfd().apply { fd = d; events = OsConstants.POLLIN.toShort() }
        }.toTypedArray()
        try {
            while (true) {
                // Sleeps until the screen is touched, so it costs nothing in between.
                Os.poll(waits, -1)
                if (waits[1].revents.toInt() != 0) break
                val n = Os.read(file, bytes, 0, bytes.size)
                if (n <= 0) break
                synchronized(lock) {
                    for (at in 0..n - size step size) {
                        val seconds = if (wide) buffer.getLong(at) else buffer.getInt(at).toLong()
                        val micros = if (wide) buffer.getLong(at + 8) else buffer.getInt(at + 4).toLong()
                        val rest = at + size - 8
                        parser.event(
                            buffer.getShort(rest).toInt() and 0xffff,
                            buffer.getShort(rest + 2).toInt() and 0xffff,
                            buffer.getInt(rest + 4),
                            seconds * 1000 + micros / 1000,
                        )
                    }
                    mostFingers = maxOf(mostFingers, parsers.sumOf { it.fingersDown })
                }
            }
        } catch (e: Exception) {
            synchronized(lock) { error = "Reading ${screen.path} stopped: $e" }
        } finally {
            runCatching { Os.close(file) }
        }
    }

    private inner class Counter(private val heat: HeatGrid) : TouchParser.Listener {
        override fun onDown(): Boolean {
            val locked = isLocked()
            if (locked == null) lockUnknown++
            if (locked != false) leftOut++
            return locked == false
        }

        override fun onPoint(finger: Int, x: Float, y: Float, first: Boolean) = heat.add(finger, x, y, first)

        override fun onGesture(gesture: Gesture) {
            when (gesture.kind) {
                GestureKind.TAP -> taps++
                GestureKind.LONG_PRESS -> longPresses++
                GestureKind.SWIPE -> swipes++
            }
            distancePx += gesture.distance
            heldMs += gesture.durationMs
        }
    }

    /** The counts so far. */
    fun snapshot(): Bundle = synchronized(lock) {
        Bundle().apply {
            putBoolean(RUNNING, threads.any { it.isAlive })
            putInt(TAPS, taps)
            putInt(LONG_PRESSES, longPresses)
            putInt(SWIPES, swipes)
            putInt(LEFT_OUT, leftOut)
            putInt(LOCK_UNKNOWN, lockUnknown)
            putInt(MOST_FINGERS, mostFingers)
            putDouble(METRES, if (dpi > 0) distancePx / dpi * 0.0254 else 0.0)
            putLong(HELD_MS, heldMs)
            putLong(REPORTS, parsers.sumOf { it.reports })
            putInt(OVERFLOWS, parsers.sumOf { it.overflows })
            putString(ERROR, error)
            putStringArray(SCREENS, screens.map {
                "${it.name} ${it.path} x ${it.range.minX}..${it.range.maxX} y ${it.range.minY}..${it.range.maxY}"
            }.toTypedArray())
            putIntArray(GRID, grid?.counts?.copyOf())
            putInt(UID, Process.myUid())
        }
    }

    companion object {
        const val RUNNING = "running"
        const val TAPS = "taps"
        const val LONG_PRESSES = "longPresses"
        const val SWIPES = "swipes"
        const val LEFT_OUT = "leftOut"
        const val LOCK_UNKNOWN = "lockUnknown"
        const val MOST_FINGERS = "mostFingers"
        const val METRES = "metres"
        const val HELD_MS = "heldMs"
        const val REPORTS = "reports"
        const val OVERFLOWS = "overflows"
        const val ERROR = "error"
        const val SCREENS = "screens"
        const val GRID = "grid"
        const val UID = "uid"
    }
}
