package io.github.stephenjoy98.pulse.touch

import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.view.Surface
import io.github.stephenjoy98.pulse.data.Level
import io.github.stephenjoy98.pulse.data.Stretch
import java.io.FileDescriptor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.concurrent.thread

/**
 * Reads the touchscreen straight from the kernel (/dev/input/event*), which only ADB's user and the system may do, and
 * adds each touch to the totals of its hour and app. The totals wait in memory until the app has fetched and stored
 * them ([take], [taken]); this process writes nothing to storage.
 *
 * It only listens: apps get their touches exactly as before.
 *
 * What a touch belongs to is looked up on a thread of its own, started when the finger lands, so a slow answer never
 * makes the kernel's queue overflow. Until then the touch is held back: on the lock screen, in a password box, or when
 * Android won't say whether the phone is locked, it's thrown away without being counted.
 *
 * @param look finds the scene for a touch; its argument says whether the finger is low enough to be on a keyboard
 * @param power looks at the charger and the battery
 * @param keys asks the open keyboard for its keys, in the coordinates of the picture as it's turned
 */
class TouchReader(private val look: (Boolean) -> Scene, private val power: () -> PowerLook, private val keys: () -> List<Key>?) {
    private val lock = Any()
    private var screens = emptyList<Touchscreen>()
    private var parsers = emptyList<TouchParser>()
    private var buckets = LinkedHashMap<BucketKey, Bucket>()
    private var pending: Batch? = null
    private var nextBatch = SecureRandom().nextLong()
    private val total = Bucket()
    private var lockedOut = 0
    private var passwordsOut = 0
    private var lockUnknown = 0
    private var passwordUnknown = 0
    private var appUnknown = 0
    private var dpi = 0f
    private var size = ""
    private var mostFingers = 0
    private var error: String? = null

    /** Looks scenes up and counts, one after the other: a touch's scene is always there before it's counted. */
    private val counting = Executors.newSingleThreadExecutor()

    /** Asking the keyboard can take a while, so letters have a thread of their own. */
    private val lettering = Executors.newSingleThreadExecutor()
    private val letterCounter = LetterCounter(SystemClock::elapsedRealtime, { synchronized(lock) { countLetters }.let { if (it) keys() else null } }, ::addLetter)
    private var countLetters = false
    private var noLettersIn = emptySet<String>()
    private var letters = HashMap<LetterKey, Int>()
    private var lettersTotal = 0

    private val charger = ChargerLog()
    private val battery = BatteryLog()
    private var chargerWatch: Thread? = null

    /** Writing to this wakes the reading threads so they can stop; closing a file doesn't interrupt a poll. */
    private var stopPipe: Array<FileDescriptor>? = null
    private var threads = emptyList<Thread>()

    /** Starts reading, or goes on if it already is. Returns what went wrong, or null. */
    fun start(widthPx: Int, heightPx: Int, density: Float, dpi: Float): String? {
        val wanted = "$widthPx x $heightPx, $density"
        synchronized(lock) { if (size == wanted && threads.any { it.isAlive }) return null }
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
            screens = found
            mostFingers = 0
            size = wanted
            this.dpi = dpi
            error = null
            stopPipe = pipe
            parsers = opened.map { (screen, _) ->
                TouchParser(screen.range, widthPx, heightPx, slop = 8 * density, Counter(widthPx, heightPx))
            }
            threads = opened.mapIndexed { i, (screen, file) ->
                thread(name = "touch-$i") { read(file, pipe[0], parsers[i], screen) }
            }
            chargerWatch = thread(name = "charger") { watchCharger() }
        }
        return null
    }

    /** Stops reading; the counts stay until they're fetched. */
    fun stop() {
        val (pipe, running) = synchronized(lock) {
            (stopPipe to threads).also { stopPipe = null; threads = emptyList() }
        }
        if (pipe == null) return
        Os.write(pipe[1], byteArrayOf(1), 0, 1) // never read, so it wakes every thread
        running.forEach { it.join(1000) }
        chargerWatch?.run { interrupt(); join(1000) }
        chargerWatch = null
        seePower(null)
        pipe.forEach { runCatching { Os.close(it) } }
    }

    /** Android tells only apps it runs itself when the charger changes, so this looks. While the phone sleeps, so does this. */
    private fun watchCharger() {
        try {
            while (true) {
                seePower(runCatching(power).getOrNull())
                Thread.sleep(CHARGER_MS)
            }
        } catch (_: InterruptedException) {
            // Stopped.
        }
    }

    private fun seePower(look: PowerLook?) = synchronized(lock) {
        val now = System.currentTimeMillis()
        charger.see(now, SystemClock.elapsedRealtime(), look?.on)
        battery.see(now, look?.percent)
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

    /** Follows the fingers on one touchscreen. */
    private inner class Counter(private val widthPx: Int, private val heightPx: Int) : TouchParser.Listener {
        private val starts = Array(TouchParser.MAX_FINGERS) { FloatArray(2) }
        private val paths = arrayOfNulls<CellPath>(TouchParser.MAX_FINGERS)
        private val scenes = arrayOfNulls<Future<Scene>>(TouchParser.MAX_FINGERS)

        override fun onDown(finger: Int, x: Float, y: Float) {
            paths[finger] = CellPath(widthPx, heightPx).apply { add(x, y) }
            starts[finger] = floatArrayOf(x, y)
            // Upright, a keyboard is in the lower part; sideways or upside down it can be anywhere on the panel.
            val low = y > heightPx * KEYBOARD_FROM
            val touched = SystemClock.elapsedRealtime()
            scenes[finger] = counting.submit<Scene> {
                // Asked late (the thread was busy), a password box may be closed again: then it can't be ruled out.
                val late = SystemClock.elapsedRealtime() - touched > LATE_MS
                val scene = look(low).let { if (low || it.rotation == 0) it else look(true) }
                if (late && scene.password == false) Scene(scene.locked, scene.app, scene.rotation, null, scene.field) else scene
            }
        }

        /** Hands a press on the keyboard to the letter counter. Not where it might have been a password. */
        private fun letter(gesture: Gesture, start: FloatArray, scene: Scene) {
            val field = scene.field ?: return
            if (scene.locked != false || scene.password != false || scene.app == null) return
            synchronized(lock) { if (!countLetters || scene.app in noLettersIn) return }
            val (x, y) = start.map { it.toInt() }
            // The touchscreen doesn't turn with the picture; the keyboard's keys do.
            val (sx, sy) = when (scene.rotation) {
                Surface.ROTATION_90 -> y to widthPx - 1 - x
                Surface.ROTATION_180 -> widthPx - 1 - x to heightPx - 1 - y
                Surface.ROTATION_270 -> heightPx - 1 - y to x
                else -> x to y
            }
            letterCounter.put(Press(sx, sy, gesture.kind == GestureKind.TAP, "${scene.rotation} $field"))
            lettering.execute(letterCounter::next)
        }

        override fun onMove(finger: Int, x: Float, y: Float) {
            paths[finger]?.add(x, y)
        }

        override fun onGesture(finger: Int, gesture: Gesture) {
            val path = paths[finger] ?: return
            val scene = scenes[finger] ?: return
            val start = starts[finger]
            paths[finger] = null
            counting.execute { runCatching { scene.get() }.getOrNull()?.let { count(gesture, path, it); letter(gesture, start, it) } }
        }
    }

    private fun count(gesture: Gesture, path: CellPath, scene: Scene) = synchronized(lock) {
        if (scene.locked != false) {
            if (scene.locked == null) lockUnknown++ else lockedOut++
            return@synchronized
        }
        if (scene.password == true) {
            passwordsOut++
            return@synchronized
        }
        if (scene.app == null) appUnknown++
        var cells = path.cells(gesture.kind)
        if (scene.password == null) {
            // It might be a password: count the touch, but not where it was.
            passwordUnknown++
            cells = IntArray(0)
        }
        // Half a turn is taken back, so there's one kind of upright and one kind of sideways (ROTATION_90).
        if (scene.rotation >= 2) for (i in cells.indices) cells[i] = HeatGrid.halfTurn(cells[i])
        val metres = if (dpi > 0) gesture.distance / dpi * 0.0254 else 0.0
        val key = BucketKey(hourOf(System.currentTimeMillis()), scene.app ?: UNKNOWN_APP, scene.rotation % 2 == 1)
        buckets.getOrPut(key) { Bucket() }.add(gesture.kind, metres, gesture.durationMs, cells)
        total.add(gesture.kind, metres, gesture.durationMs, cells)
    }

    /** Turns counting letters on or off. Those in the apps [leaveOut] never count. */
    fun letters(count: Boolean, leaveOut: Set<String>) = synchronized(lock) {
        countLetters = count
        noLettersIn = leaveOut
    }

    private fun addLetter(letter: String) = synchronized(lock) {
        if (!countLetters) return@synchronized
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(System.currentTimeMillis()).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        letters.merge(LetterKey(day, letter), 1, Int::plus)
        lettersTotal++
    }

    /**
     * The next few totals to store, or null if there are none. The same ones come again until [taken] confirms them,
     * so nothing is lost when the app is closed halfway.
     */
    fun take(): ByteArray? = synchronized(lock) {
        val batch = pending ?: run {
            val times = charger.take()
            val levels = battery.take()
            if (buckets.isEmpty() && letters.isEmpty() && times.isEmpty() && levels.isEmpty()) return null
            // A few at a time: a call between processes can carry about 1 MB.
            val some = buckets.entries.take(BATCH).associate { it.key to it.value }
            buckets = LinkedHashMap(buckets.filterKeys { it !in some })
            Batch(nextBatch++, some, letters, times, levels).also { pending = it; letters = HashMap() }
        }
        batch.toBytes()
    }

    /** The app has stored batch [id]. */
    fun taken(id: Long) = synchronized(lock) { if (pending?.id == id) pending = null }

    /** How it's going, with totals since this process started (for the report). */
    fun status(): Bundle = synchronized(lock) {
        Bundle().apply {
            putBoolean(RUNNING, threads.any { it.isAlive })
            putInt(TAPS, total.taps)
            putInt(LONG_PRESSES, total.longPresses)
            putInt(SWIPES, total.swipes)
            putDouble(METRES, total.metres)
            putLong(HELD_MS, total.heldMs)
            putInt(LOCKED_OUT, lockedOut)
            putInt(PASSWORDS_OUT, passwordsOut)
            putInt(LOCK_UNKNOWN, lockUnknown)
            putInt(PASSWORD_UNKNOWN, passwordUnknown)
            putInt(APP_UNKNOWN, appUnknown)
            putInt(WAITING, buckets.size + (pending?.buckets?.size ?: 0))
            charger.current?.let { putBoolean(CHARGER, it) }
            battery.current?.let { putInt(BATTERY, it) }
            putInt(LETTERS, lettersTotal)
            putInt(KEY_READS, letterCounter.reads)
            putLong(KEY_READ_MS, letterCounter.readMs)
            putInt(KEYS_SILENT, letterCounter.silent)
            putInt(MOST_FINGERS, mostFingers)
            putLong(REPORTS, parsers.sumOf { it.reports })
            putInt(OVERFLOWS, parsers.sumOf { it.overflows })
            putString(ERROR, error)
            putStringArray(SCREENS, screens.map {
                "${it.name} ${it.path} x ${it.range.minX}..${it.range.maxX} y ${it.range.minY}..${it.range.maxY}"
            }.toTypedArray())
            putInt(UID, Process.myUid())
        }
    }

    /** All that's waiting, for the emulator test. */
    fun waiting(): Map<BucketKey, Bucket> = synchronized(lock) { buckets.toMap() }

    fun waitingLetters(): Map<LetterKey, Int> = synchronized(lock) { letters.toMap() }

    fun waitingCharger(): List<Stretch> = synchronized(lock) { charger.take() }

    fun waitingBattery(): List<Level> = synchronized(lock) { battery.take() }

    companion object {
        const val RUNNING = "running"
        const val TAPS = "taps"
        const val LONG_PRESSES = "longPresses"
        const val SWIPES = "swipes"
        const val METRES = "metres"
        const val HELD_MS = "heldMs"
        const val LOCKED_OUT = "lockedOut"
        const val PASSWORDS_OUT = "passwordsOut"
        const val LOCK_UNKNOWN = "lockUnknown"
        const val PASSWORD_UNKNOWN = "passwordUnknown"
        const val APP_UNKNOWN = "appUnknown"
        const val WAITING = "waiting"
        const val MOST_FINGERS = "mostFingers"
        /** Whether the phone is on a charger; missing if that isn't known. */
        const val CHARGER = "charger"
        /** How full the battery is; missing if that isn't known. */
        const val BATTERY = "battery"
        const val LETTERS = "letters"
        /** How often a keyboard was asked for its keys, how long that took, and how often it told no letters. */
        const val KEY_READS = "keyReads"
        const val KEY_READ_MS = "keyReadMs"
        const val KEYS_SILENT = "keysSilent"
        const val REPORTS = "reports"
        const val OVERFLOWS = "overflows"
        const val ERROR = "error"
        const val SCREENS = "screens"
        const val UID = "uid"
        /** Added by [TouchService]: password lookups and the time they took. */
        const val LOOKUPS = "lookups"
        const val LOOKUP_MS = "lookupMs"

        /** The app's name when Android didn't tell which one was in front. */
        const val UNKNOWN_APP = "?"
        private const val BATCH = 3
        private const val CHARGER_MS = 15_000L
        /** Touches above this part of the upright screen can't be on a keyboard. */
        private const val KEYBOARD_FROM = 0.4f
        private const val LATE_MS = 300L
        private const val HOUR_MS = 3_600_000L

        /** When the hour of [time] began on the clock, also where clocks are half an hour off. */
        fun hourOf(time: Long, zone: TimeZone = TimeZone.getDefault()): Long {
            val offset = zone.getOffset(time)
            return Math.floorDiv(time + offset, HOUR_MS) * HOUR_MS - offset
        }
    }
}
