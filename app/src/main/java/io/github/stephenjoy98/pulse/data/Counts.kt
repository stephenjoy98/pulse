package io.github.stephenjoy98.pulse.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.Cells
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.LetterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Touch totals of a period. */
data class Touches(val taps: Int = 0, val longPresses: Int = 0, val swipes: Int = 0, val metres: Double = 0.0) {
    val all get() = taps + longPresses + swipes
    operator fun plus(o: Touches) = Touches(taps + o.taps, longPresses + o.longPresses, swipes + o.swipes, metres + o.metres)
}

/** What there is of a day: touches and time in apps. */
class DayTotal(val day: LocalDate, val touches: Int, val ms: Long)

/** Which touches a heatmap shows. */
enum class HeatKind { ALL, TAPS, SWIPES }

/**
 * All that Pulse keeps of one device. This phone's counts are in the app's private database `counts.db`; what was
 * downloaded of another device is in a file of its own with the same tables ([other]), so counts never mix:
 *
 * - `touches`: one row per hour, app and way of holding the phone, with the totals and the two grids ([Cells]). What
 *   Basic mode counted is in rows of its own (`basic` is 1), as its places are approximate
 * - `app_use`: per hour and app, how long it was in front and how often it was opened
 * - `unlocks`: per hour
 * - `letters`: how often each letter was pressed on a day, without the app
 * - `stretches`: when the screen and the charger were on and off, by the minute; time in no row isn't known
 * - `app_times`: when which app was in front, by the minute, and `battery`: its level each time that changed
 * - `names`: what the apps of another device are called, as they may not be installed here
 * - `changed`: the days not backed up yet, and `uploaded`: how large each day is in the backup
 *
 * There's no row for a single touch, and nothing about touches finer than an hour. Call from a background thread.
 */
class Counts private constructor(context: Context, file: String) : SQLiteOpenHelper(context, file, null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        createTouches(db)
        db.execSQL("CREATE TABLE app_use (hour INTEGER NOT NULL, app TEXT NOT NULL, ms INTEGER NOT NULL, opens INTEGER NOT NULL, PRIMARY KEY (hour, app))")
        db.execSQL("CREATE TABLE unlocks (hour INTEGER NOT NULL PRIMARY KEY, n INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE meta (name TEXT NOT NULL PRIMARY KEY, value INTEGER NOT NULL)")
        createBackupTables(db)
        createLetters(db)
        createStretches(db)
        createTimes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createBackupTables(db)
            db.markAllChanged()
        }
        if (oldVersion < 3) createLetters(db)
        if (oldVersion < 4) {
            createStretches(db)
            db.refineGrids()
        }
        if (oldVersion < 5) createTimes(db)
        if (oldVersion < 6) db.tellBasicApart()
    }

    private fun createTouches(db: SQLiteDatabase) = db.execSQL(
        """CREATE TABLE touches (hour INTEGER NOT NULL, app TEXT NOT NULL, turned INTEGER NOT NULL, basic INTEGER NOT NULL,
            taps INTEGER NOT NULL, long_presses INTEGER NOT NULL, swipes INTEGER NOT NULL, metres REAL NOT NULL,
            held_ms INTEGER NOT NULL, tap_cells BLOB NOT NULL, swipe_cells BLOB NOT NULL, PRIMARY KEY (hour, app, turned, basic))""",
    )

    /** Basic mode's touches (0.15) are rows of their own, so the table's key has to have them, and that can't be changed in place. */
    private fun SQLiteDatabase.tellBasicApart() {
        execSQL("ALTER TABLE touches RENAME TO touches_before")
        createTouches(this)
        execSQL("INSERT INTO touches SELECT hour, app, turned, 0, $BUCKET FROM touches_before")
        execSQL("DROP TABLE touches_before")
    }

    /** To the squares half as wide and high of 0.7. A row at a time, as all grids together may not fit in memory. */
    private fun SQLiteDatabase.refineGrids() {
        val rows = rawQuery("SELECT rowid FROM touches", null).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        fun finer(old: ByteArray, passes: Int) =
            Cells.encode(HeatGrid.finer(IntArray(HeatGrid.OLD_COLUMNS * HeatGrid.OLD_ROWS).also { Cells.addTo(it, old) }, passes))
        for (id in rows) {
            val (taps, swipes) = rawQuery("SELECT tap_cells, swipe_cells FROM touches WHERE rowid = ?", arrayOf(id.toString()))
                .use { it.moveToFirst(); it.getBlob(0) to it.getBlob(1) }
            update("touches", ContentValues().apply { put("tap_cells", finer(taps, 1)); put("swipe_cells", finer(swipes, 2)) }, "rowid = ?", arrayOf(id.toString()))
        }
    }

    private fun createStretches(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE stretches (kind TEXT NOT NULL, start INTEGER NOT NULL, until INTEGER NOT NULL, is_on INTEGER NOT NULL, PRIMARY KEY (kind, start)) WITHOUT ROWID")

    private fun createTimes(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE app_times (start INTEGER NOT NULL PRIMARY KEY, until INTEGER NOT NULL, app TEXT NOT NULL)")
        db.execSQL("CREATE TABLE battery (time INTEGER NOT NULL PRIMARY KEY, percent INTEGER NOT NULL)")
    }

    private fun createLetters(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE letters (day INTEGER NOT NULL, letter TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, letter)) WITHOUT ROWID")

    private fun createBackupTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE names (app TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE changed (day INTEGER NOT NULL PRIMARY KEY, stamp INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE uploaded (day INTEGER NOT NULL PRIMARY KEY, bytes INTEGER NOT NULL)")
    }

    private fun meta(name: String): Long? = readableDatabase.rawQuery("SELECT value FROM meta WHERE name = ?", arrayOf(name))
        .use { if (it.moveToFirst()) it.getLong(0) else null }

    private fun setMeta(name: String, value: Long) {
        writableDatabase.replaceOrThrow("meta", null, ContentValues().apply { put("name", name); put("value", value) })
    }

    private fun inTransaction(block: SQLiteDatabase.() -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.block()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        _version.update { it + 1 }
    }

    /** Adds [batch], unless it was already added (the app was closed between storing and confirming it). */
    fun add(batch: Batch) {
        if (meta("batch") == batch.id) return
        inTransaction {
            for ((key, b) in batch.buckets) {
                put(key, stored(key)?.apply { add(b) } ?: b)
                markChanged(DayCounts.dayOf(key.hour))
            }
            for ((key, n) in batch.letters) putLetters(key, storedLetters(key) + n)
            batch.letters.keys.map { DayCounts.dayOf(it.day) }.toSet().forEach { markChanged(it) }
            for (s in batch.charger) {
                putStretches(Switched.CHARGER, s.from, s.to, listOf(s))
                markChanged(s)
            }
            for (l in batch.battery) { putLevel(l); markChanged(DayCounts.dayOf(l.time)) }
            setMeta("batch", batch.id)
        }
    }

    /** Adds what Basic mode counted. It hands it over only once, so there's nothing to compare. */
    fun add(buckets: Map<BucketKey, Bucket>) = inTransaction {
        for ((key, b) in buckets) {
            put(key, stored(key)?.apply { add(b) } ?: b)
            markChanged(DayCounts.dayOf(key.hour))
        }
    }

    private fun SQLiteDatabase.stored(key: BucketKey): Bucket? = rawQuery(
        "SELECT $BUCKET FROM touches WHERE hour = ? AND app = ? AND turned = ? AND basic = ?",
        arrayOf(key.hour.toString(), key.app, if (key.turned) "1" else "0", if (key.basic) "1" else "0"),
    ).use { if (it.moveToFirst()) it.bucket() else null }

    /** The bucket in a row of [BUCKET]. */
    private fun Cursor.bucket() = Bucket().also { b ->
        b.taps = getInt(0); b.longPresses = getInt(1); b.swipes = getInt(2); b.metres = getDouble(3); b.heldMs = getLong(4)
        Cells.addTo(b.tapCells, getBlob(5)); Cells.addTo(b.swipeCells, getBlob(6))
    }

    private fun SQLiteDatabase.put(key: BucketKey, b: Bucket) {
        replaceOrThrow("touches", null, ContentValues().apply {
            put("hour", key.hour); put("app", key.app); put("turned", if (key.turned) 1 else 0); put("basic", if (key.basic) 1 else 0)
            put("taps", b.taps); put("long_presses", b.longPresses); put("swipes", b.swipes)
            put("metres", b.metres); put("held_ms", b.heldMs)
            put("tap_cells", Cells.encode(b.tapCells)); put("swipe_cells", Cells.encode(b.swipeCells))
        })
    }

    private fun SQLiteDatabase.putUse(hour: Long, app: String, v: AppUse) {
        replaceOrThrow("app_use", null, ContentValues().apply { put("hour", hour); put("app", app); put("ms", v.ms); put("opens", v.opens) })
    }

    private fun SQLiteDatabase.putUnlocks(hour: Long, n: Int) {
        replaceOrThrow("unlocks", null, ContentValues().apply { put("hour", hour); put("n", n) })
    }

    private fun SQLiteDatabase.putLetters(key: LetterKey, n: Int) {
        replaceOrThrow("letters", null, ContentValues().apply { put("day", key.day); put("letter", key.letter); put("n", n) })
    }

    private fun SQLiteDatabase.storedLetters(key: LetterKey): Int =
        rawQuery("SELECT n FROM letters WHERE day = ? AND letter = ?", arrayOf(key.day.toString(), key.letter)).use { if (it.moveToFirst()) it.getInt(0) else 0 }

    /** Takes the stretches of [kind] from [from] to [to] from [new], joined to what's stored on both sides. */
    private fun SQLiteDatabase.putStretches(kind: Switched, from: Long, to: Long, new: List<Stretch>) {
        if (to <= from) return
        val near = arrayOf(kind.key, from.toString(), to.toString())
        val old = rawQuery("SELECT start, until, is_on FROM stretches WHERE kind = ? AND until >= ? AND start <= ?", near).use { it.stretches() }
        delete("stretches", "kind = ? AND until >= ? AND start <= ?", near)
        for (s in Stretches.replace(old, from, to, new)) {
            insertOrThrow("stretches", null, ContentValues().apply { put("kind", kind.key); put("start", s.from); put("until", s.to); put("is_on", if (s.on) 1 else 0) })
        }
    }

    private fun SQLiteDatabase.putLevel(l: Level) {
        replaceOrThrow("battery", null, ContentValues().apply { put("time", l.time); put("percent", l.percent) })
    }

    private fun SQLiteDatabase.putAppTimes(times: List<AppTime>) {
        for (t in times) replaceOrThrow("app_times", null, ContentValues().apply { put("start", t.from); put("until", t.to); put("app", t.app) })
    }

    /** Takes the time from [from] to [to] out of the app times; what sticks out on either side stays. */
    private fun SQLiteDatabase.clearAppTimes(from: Long, to: Long, leave: Set<String> = emptySet()) {
        val near = rawQuery("SELECT app, start, until FROM app_times WHERE until > ? AND start < ?", range(from, to)).use { it.appTimes() }.filter { it.app !in leave }
        for (t in near) delete("app_times", "start = ?", arrayOf(t.from.toString()))
        putAppTimes(AppTimes.cut(near, Long.MIN_VALUE, from) + AppTimes.cut(near, to, Long.MAX_VALUE))
    }

    private fun Cursor.appTimes(): List<AppTime> = buildList { while (moveToNext()) add(AppTime(getString(0), getLong(1), getLong(2))) }

    /** Which app was in front between [from] and [to], in order. */
    fun appTimes(from: Long, to: Long): List<AppTime> = readableDatabase.rawQuery(
        "SELECT app, start, until FROM app_times WHERE until > ? AND start < ? ORDER BY start", range(from, to),
    ).use { AppTimes.tidy(AppTimes.cut(it.appTimes(), from, to)) }

    /** The battery's levels between [from] and [to], in order. */
    fun battery(from: Long, to: Long): List<Level> = readableDatabase.rawQuery("SELECT time, percent FROM battery WHERE time >= ? AND time < ? ORDER BY time", range(from, to))
        .use { c -> buildList { while (c.moveToNext()) add(Level(c.getLong(0), c.getInt(1))) } }

    /** The last level before [time], which may still hold then. */
    fun batteryBefore(time: Long): Level? = readableDatabase.rawQuery("SELECT time, percent FROM battery WHERE time < ? ORDER BY time DESC LIMIT 1", arrayOf(time.toString()))
        .use { if (it.moveToFirst()) Level(it.getLong(0), it.getInt(1)) else null }

    /** When the first thing the graphs of the day show was recorded, or null. */
    val timesSince: Long? get() = readableDatabase.rawQuery(
        "SELECT MIN(t) FROM (SELECT MIN(start) AS t FROM stretches UNION ALL SELECT MIN(start) FROM app_times UNION ALL SELECT MIN(time) FROM battery)", null,
    ).use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }

    private fun Cursor.stretches(): List<Stretch> = buildList { while (moveToNext()) add(Stretch(getLong(0), getLong(1), getInt(2) != 0)) }

    /** When [kind] was on and off between [from] and [to], in order. */
    fun stretches(kind: Switched, from: Long, to: Long): List<Stretch> = readableDatabase.rawQuery(
        "SELECT start, until, is_on FROM stretches WHERE kind = ? AND until > ? AND start < ? ORDER BY start", arrayOf(kind.key, *range(from, to)),
    ).use { Stretches.cut(it.stretches(), from, to) }

    /** Takes the screen's times from [from] to [until] from Android's history, read from [since] on; see [Stretches.screen]. */
    fun setScreen(from: Long, until: Long, switches: List<Pair<Long, Boolean>>, since: Long) = inTransaction {
        val last = rawQuery("SELECT start, until, is_on FROM stretches WHERE kind = ? ORDER BY start DESC LIMIT 1", arrayOf(Switched.SCREEN.key)).use { it.stretches().firstOrNull() }
        val new = Stretches.screen(switches, since, until, last)
        // Up to the first thing the history knows, what's stored stays.
        val start = maxOf(from, new.firstOrNull()?.from ?: return@inTransaction)
        putStretches(Switched.SCREEN, start, maxOf(new.last().to, last?.to ?: 0), new)
        Stretches.cut(new, start, Long.MAX_VALUE).forEach { markChanged(it) }
    }

    /** Until when app use has been stored, or null. */
    val useStoredUntil: Long? get() = meta("use_until")

    /** Whether [setUse] has stored when apps were in front before; versions before 0.9.0 didn't. */
    val hasAppTimes: Boolean get() = meta("app_times") != null

    /**
     * Replaces the app use from [from] on (the start of an hour) with [use], which goes up to [until]. The apps in
     * [leaveOut] are no longer counted: nothing is added for them, and what's there stays. When apps were in front is replaced from
     * [timesFrom] on.
     */
    fun setUse(from: Long, until: Long, use: Use, leaveOut: Set<String> = emptySet(), timesFrom: Long = from) = inTransaction {
        delete("app_use", "hour >= ? AND app NOT IN (${leaveOut.joinToString { "?" }})", arrayOf(from.toString(), *leaveOut.toTypedArray()))
        delete("unlocks", "hour >= ?", arrayOf(from.toString()))
        for ((key, v) in use.apps) if (key.first >= from && key.second !in leaveOut) putUse(key.first, key.second, v)
        for ((hour, n) in use.unlocks) if (hour >= from) putUnlocks(hour, n)
        // Only days with something in them: right after installing, [from] can be long ago.
        (use.apps.keys.map { it.first } + use.unlocks.keys).filter { it >= from }.map(DayCounts::dayOf).toSet().forEach { markChanged(it) }
        val times = AppTimes.cut(use.times.filter { it.app !in leaveOut }, timesFrom, Long.MAX_VALUE)
        clearAppTimes(timesFrom, Long.MAX_VALUE, leaveOut)
        putAppTimes(times)
        times.flatMap { listOf(DayCounts.dayOf(it.from), DayCounts.dayOf(it.to - 1)) }.toSet().forEach { markChanged(it) }
        setMeta("app_times", 1)
        setMeta("use_until", until)
    }

    // Deleting. Android still has its history, so from when on it may be read again is kept too.

    /** From when on usage counts: of everything (null), and of single apps. */
    fun floors(): Map<String?, Long> = readableDatabase.rawQuery("SELECT name, value FROM meta WHERE name = 'floor' OR name LIKE 'floor:%'", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0).substringAfter(':', "").ifEmpty { null }, c.getLong(1)) } }

    private fun raiseFloor(app: String?, to: Long) = (if (app == null) "floor" else "floor:$app").let { setMeta(it, maxOf(meta(it) ?: 0, to)) }

    /** Deletes everything from [from] to [to], a day of the phone's time zone. */
    fun deleteDay(from: Long, to: Long, now: Long) = inTransaction {
        val range = range(from, to)
        for (table in listOf("touches", "app_use", "unlocks")) delete(table, "hour >= ? AND hour < ?", range)
        delete("letters", "day >= ? AND day < ?", range)
        for (kind in Switched.entries) putStretches(kind, from, to, emptyList())
        clearAppTimes(from, to)
        delete("battery", "time >= ? AND time < ?", range)
        raiseFloor(null, minOf(to, now))
        (DayCounts.dayOf(from)..DayCounts.dayOf(to - 1)).forEach { markChanged(it) }
    }

    /** Deletes the touches in [app] and the time in it. Letters and unlocks are kept without their app, so they stay. */
    fun deleteApp(app: String, now: Long) = inTransaction {
        val days = rawQuery("SELECT hour FROM touches WHERE app = ? UNION SELECT hour FROM app_use WHERE app = ?", arrayOf(app, app))
            .use { c -> buildSet { while (c.moveToNext()) add(DayCounts.dayOf(c.getLong(0))) } }
        for (table in listOf("touches", "app_use", "app_times")) delete(table, "app = ?", arrayOf(app))
        raiseFloor(app, now)
        days.forEach { markChanged(it) }
    }

    /** Deletes all of this phone's counts. Days in the backup are marked as changed, so they're emptied there too. */
    fun deleteEverything(now: Long) = inTransaction {
        val uploaded = rawQuery("SELECT day FROM uploaded", null).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        markAllDays()
        uploaded.forEach { markChanged(it) }
        for (table in listOf("touches", "app_use", "unlocks", "letters", "stretches", "app_times", "battery")) delete(table, null, null)
        raiseFloor(null, now)
    }

    /** What there is of each day of [zone], newest first. */
    fun days(zone: ZoneId): List<DayTotal> {
        val touches = HashMap<LocalDate, Int>()
        val ms = HashMap<LocalDate, Long>()
        val db = readableDatabase
        fun each(sql: String, use: (LocalDate, Cursor) -> Unit) = db.rawQuery(sql, null).use { c -> while (c.moveToNext()) use(Period.dayOf(c.getLong(0), zone), c) }
        each("SELECT hour, SUM(taps + long_presses + swipes) FROM touches GROUP BY hour") { day, c -> touches.merge(day, c.getInt(1), Int::plus) }
        each("SELECT hour, SUM(ms) FROM app_use GROUP BY hour") { day, c -> ms.merge(day, c.getLong(1), Long::plus) }
        val others = HashSet<LocalDate>()
        each("SELECT hour FROM unlocks UNION SELECT day FROM letters UNION SELECT time FROM battery") { day, _ -> others += day }
        db.rawQuery("SELECT start, until, is_on FROM stretches", null).use { it.stretches() }.forEach { s ->
            var day = Period.dayOf(s.from, zone)
            while (day <= Period.dayOf(s.to - 1, zone)) { others += day; day = day.plusDays(1) }
        }
        return (touches.keys + ms.keys + others).sortedDescending().map { DayTotal(it, touches[it] ?: 0, ms[it] ?: 0) }
    }

    /** Every app there is something of, with its touches; most first. */
    fun apps(): List<Pair<String, Int>> = readableDatabase.rawQuery(
        "SELECT app, SUM(n) AS n FROM (SELECT app, taps + long_presses + swipes AS n FROM touches UNION ALL SELECT app, 0 FROM app_use) GROUP BY app ORDER BY n DESC, app", null,
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }

    // For the backup, which goes by days of UTC, so a day stays the same when the phone changes time zone.

    /** A new stamp each time, so a day that changes while it's being uploaded isn't taken for done. */
    private fun SQLiteDatabase.markChanged(day: Long) =
        execSQL("INSERT OR REPLACE INTO changed VALUES (?, 1 + IFNULL((SELECT stamp FROM changed WHERE day = ?), 0))", arrayOf<Any>(day, day))

    private fun SQLiteDatabase.markChanged(s: Stretch) = (DayCounts.dayOf(s.from)..DayCounts.dayOf(s.to - 1)).forEach { markChanged(it) }

    private fun SQLiteDatabase.markAllChanged() {
        execSQL("DELETE FROM uploaded")
        markAllDays()
    }

    private fun SQLiteDatabase.markAllDays() {
        rawQuery("SELECT hour FROM touches UNION SELECT hour FROM app_use UNION SELECT hour FROM unlocks UNION SELECT day FROM letters UNION SELECT start FROM app_times UNION SELECT time FROM battery", null)
            .use { c -> buildSet { while (c.moveToNext()) add(DayCounts.dayOf(c.getLong(0))) } }.forEach { markChanged(it) }
        rawQuery("SELECT start, until, is_on FROM stretches", null).use { it.stretches() }.forEach { markChanged(it) }
    }

    /** Everything has to be uploaded again: to another account, or because the backup was deleted. */
    fun markAllChanged() = inTransaction { markAllChanged() }

    /** Days to back up, with the stamp to give to [setUploaded]. */
    fun changedDays(): List<Pair<Long, Long>> = readableDatabase.rawQuery("SELECT day, stamp FROM changed ORDER BY day", null)
        .use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getLong(1)) } }

    /** [day] is in the backup, taking [bytes] there, unless it changed since [stamp]. */
    fun setUploaded(day: Long, stamp: Long, bytes: Int) {
        writableDatabase.delete("changed", "day = ? AND stamp = ?", arrayOf(day.toString(), stamp.toString()))
        writableDatabase.replaceOrThrow("uploaded", null, ContentValues().apply { put("day", day); put("bytes", bytes) })
    }

    /** How large [day] was when it was last uploaded, null if that isn't known. */
    fun uploadedBytes(day: Long): Long? = readableDatabase.rawQuery("SELECT bytes FROM uploaded WHERE day = ?", arrayOf(day.toString()))
        .use { if (it.moveToFirst()) it.getLong(0) else null }

    val uploadedBytes: Long get() = readableDatabase.rawQuery("SELECT SUM(bytes) FROM uploaded", null).use { it.moveToFirst(); it.getLong(0) }

    /** When the first hour with touches began, or null. */
    val since: Long? get() = readableDatabase.rawQuery("SELECT MIN(hour) FROM touches", null)
        .use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }

    /** All of one day; its letters only [withLetters]; the times of the screen, charger and apps and the battery only [withTimes]. */
    fun day(day: Long, withLetters: Boolean, withTimes: Boolean): DayCounts {
        val hours = range(day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS)
        val db = readableDatabase
        return DayCounts(
            db.rawQuery("SELECT $BUCKET, hour, app, turned, basic FROM touches WHERE hour >= ? AND hour < ?", hours).use { c ->
                buildMap { while (c.moveToNext()) put(BucketKey(c.getLong(7), c.getString(8), c.getInt(9) != 0, c.getInt(10) != 0), c.bucket()) }
            },
            db.rawQuery("SELECT hour, app, ms, opens FROM app_use WHERE hour >= ? AND hour < ?", hours).use { c ->
                buildMap { while (c.moveToNext()) put(c.getLong(0) to c.getString(1), AppUse(c.getLong(2), c.getInt(3))) }
            },
            db.rawQuery("SELECT hour, n FROM unlocks WHERE hour >= ? AND hour < ?", hours).use { c ->
                buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) }
            },
            letters = if (!withLetters) emptyMap() else db.rawQuery("SELECT day, letter, n FROM letters WHERE day >= ? AND day < ?", hours).use { c ->
                buildMap { while (c.moveToNext()) put(LetterKey(c.getLong(0), c.getString(1)), c.getInt(2)) }
            },
            stretches = if (!withTimes) emptyMap() else Switched.entries.associateWith { stretches(it, day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS) }.filterValues { it.isNotEmpty() },
            appTimes = if (withTimes) appTimes(day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS) else emptyList(),
            battery = if (withTimes) battery(day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS) else emptyList(),
        )
    }

    /** Replaces [day] with what another device uploaded. */
    fun setDay(day: Long, counts: DayCounts) = inTransaction {
        val hours = range(day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS)
        for (table in listOf("touches", "app_use", "unlocks")) delete(table, "hour >= ? AND hour < ?", hours)
        delete("letters", "day >= ? AND day < ?", hours)
        for ((key, n) in counts.letters) putLetters(key, n)
        for (kind in Switched.entries) putStretches(kind, day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS, counts.stretches[kind].orEmpty())
        clearAppTimes(day * DayCounts.DAY_MS, (day + 1) * DayCounts.DAY_MS)
        putAppTimes(counts.appTimes)
        delete("battery", "time >= ? AND time < ?", hours)
        counts.battery.forEach { putLevel(it) }
        for ((key, b) in counts.touches) put(key, b)
        for ((key, v) in counts.use) putUse(key.first, key.second, v)
        for ((hour, n) in counts.unlocks) putUnlocks(hour, n)
        for ((app, name) in counts.names) replaceOrThrow("names", null, ContentValues().apply { put("app", app); put("name", name) })
    }

    /**
     * Brings this phone's own backup back, in one go so it can't end up half done. With [add], the backup is from
     * before Pulse was reinstalled, so its touches are others than the ones here; without, they're the same touches and
     * the larger count is kept. App use and unlocks come from Android's history, which a reinstalled Pulse reads again.
     */
    fun restore(days: Sequence<DayCounts>, add: Boolean) = inTransaction {
        for (day in days) {
            for ((key, b) in day.touches) {
                val here = stored(key)
                if (here == null) put(key, b)
                else if (add) put(key, here.apply { add(b) })
                else if (b.taps + b.longPresses + b.swipes > here.taps + here.longPresses + here.swipes) put(key, b)
            }
            for ((key, v) in day.use) {
                val here = rawQuery("SELECT ms FROM app_use WHERE hour = ? AND app = ?", arrayOf(key.first.toString(), key.second))
                    .use { if (it.moveToFirst()) it.getLong(0) else -1 }
                if (v.ms > here) putUse(key.first, key.second, v)
            }
            for ((key, n) in day.letters) storedLetters(key).let { here -> putLetters(key, if (add) here + n else maxOf(here, n)) }
            // These are times, not counts: they're only missing or not.
            for ((kind, there) in day.stretches) {
                val (from, to) = there.minOf { it.from } to there.maxOf { it.to }
                val here = rawQuery("SELECT start, until, is_on FROM stretches WHERE kind = ? AND until > ? AND start < ? ORDER BY start", arrayOf(kind.key, *range(from, to)))
                    .use { Stretches.cut(it.stretches(), from, to) }
                putStretches(kind, from, to, Stretches.fill(here, there))
            }
            if (day.appTimes.isNotEmpty()) {
                val near = range(day.appTimes.minOf { it.from }, day.appTimes.maxOf { it.to })
                val here = rawQuery("SELECT app, start, until FROM app_times WHERE until > ? AND start < ?", near).use { it.appTimes() }
                putAppTimes(AppTimes.missing(here, day.appTimes))
            }
            for (l in day.battery) {
                insertWithOnConflict("battery", null, ContentValues().apply { put("time", l.time); put("percent", l.percent) }, SQLiteDatabase.CONFLICT_IGNORE)
            }
            for ((hour, n) in day.unlocks) {
                val here = rawQuery("SELECT n FROM unlocks WHERE hour = ?", arrayOf(hour.toString())).use { if (it.moveToFirst()) it.getInt(0) else -1 }
                if (n > here) putUnlocks(hour, n)
            }
        }
        markAllChanged()
    }

    /** What the device calls [app], or null. */
    fun nameOf(app: String): String? = readableDatabase.rawQuery("SELECT name FROM names WHERE app = ?", arrayOf(app))
        .use { if (it.moveToFirst()) it.getString(0) else null }

    // What the pages ask. Periods are from [from] up to, not including, [to].

    private fun range(from: Long, to: Long) = arrayOf(from.toString(), to.toString())

    fun touches(from: Long, to: Long): Touches = readableDatabase.rawQuery(
        "SELECT SUM(taps), SUM(long_presses), SUM(swipes), SUM(metres) FROM touches WHERE hour >= ? AND hour < ?", range(from, to),
    ).use { it.moveToFirst(); Touches(it.getInt(0), it.getInt(1), it.getInt(2), it.getDouble(3)) }

    /** How many of the touches a heatmap would show were counted by Basic mode. */
    fun basicTouches(from: Long, to: Long, app: String? = null, turned: Boolean? = null, kind: HeatKind = HeatKind.ALL): Int {
        val what = when (kind) { HeatKind.ALL -> "taps + long_presses + swipes"; HeatKind.TAPS -> "taps + long_presses"; HeatKind.SWIPES -> "swipes" }
        return readableDatabase.rawQuery(
            "SELECT SUM($what) FROM touches WHERE basic = 1 AND hour >= ? AND hour < ?" + (if (turned != null) " AND turned = ${if (turned) 1 else 0}" else "") + if (app != null) " AND app = ?" else "",
            listOfNotNull(from.toString(), to.toString(), app).toTypedArray(),
        ).use { it.moveToFirst(); it.getInt(0) }
    }

    /** Touches per hour, by when the hour began, in one [app] or all (null). */
    fun byHour(from: Long, to: Long, app: String? = null): Map<Long, Int> = readableDatabase.rawQuery(
        "SELECT hour, SUM(taps + long_presses + swipes) FROM touches WHERE hour >= ? AND hour < ?" + (if (app != null) " AND app = ?" else "") + " GROUP BY hour",
        listOfNotNull(from.toString(), to.toString(), app).toTypedArray(),
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Touches per app, most first. */
    fun byApp(from: Long, to: Long): List<Pair<String, Int>> = readableDatabase.rawQuery(
        "SELECT app, SUM(taps + long_presses + swipes) AS n FROM touches WHERE hour >= ? AND hour < ? GROUP BY app ORDER BY n DESC, app", range(from, to),
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }

    /** Touches and finger travel of every hour there is, by when it began. */
    fun hourTotals(): Map<Long, HourTotal> = readableDatabase.rawQuery("SELECT hour, SUM(taps + long_presses + swipes), SUM(metres) FROM touches GROUP BY hour", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), HourTotal(c.getInt(1), c.getDouble(2))) } }

    /** Time in apps in every hour there is, by when it began. */
    fun useByHour(): Map<Long, Long> = readableDatabase.rawQuery("SELECT hour, SUM(ms) FROM app_use GROUP BY hour", null)
        .use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getLong(1)) } }

    /** Each app in each hour: its touches and its time come as separate entries. */
    fun appHours(from: Long, to: Long): List<AppHour> = buildList {
        readableDatabase.rawQuery("SELECT hour, app, taps, long_presses, swipes, metres FROM touches WHERE hour >= ? AND hour < ?", range(from, to))
            .use { c -> while (c.moveToNext()) add(AppHour(c.getLong(0), c.getString(1), Touches(c.getInt(2), c.getInt(3), c.getInt(4), c.getDouble(5)))) }
        readableDatabase.rawQuery("SELECT hour, app, ms FROM app_use WHERE hour >= ? AND hour < ?", range(from, to))
            .use { c -> while (c.moveToNext()) add(AppHour(c.getLong(0), c.getString(1), ms = c.getLong(2))) }
    }

    /** How often each letter was pressed. Days begin at midnight, so [from] and [to] should too. */
    fun letters(from: Long, to: Long): Map<String, Int> = readableDatabase.rawQuery("SELECT letter, SUM(n) FROM letters WHERE day >= ? AND day < ? GROUP BY letter", range(from, to))
        .use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getInt(1)) } }

    fun unlocksByHour(from: Long, to: Long): Map<Long, Int> = readableDatabase.rawQuery("SELECT hour, n FROM unlocks WHERE hour >= ? AND hour < ?", range(from, to))
        .use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Every app that was touched or in front, with its totals. */
    fun apps(from: Long, to: Long): List<AppTotals> {
        val touches = readableDatabase.rawQuery(
            "SELECT app, SUM(taps), SUM(long_presses), SUM(swipes), SUM(metres) FROM touches WHERE hour >= ? AND hour < ? GROUP BY app", range(from, to),
        ).use { c -> buildList { while (c.moveToNext()) add(AppTotals(c.getString(0), Touches(c.getInt(1), c.getInt(2), c.getInt(3), c.getDouble(4)))) } }
        val use = readableDatabase.rawQuery(
            """SELECT app, SUM(ms), SUM(opens), SUM(CASE WHEN hour IN (SELECT hour FROM touches) THEN ms ELSE 0 END)
                FROM app_use WHERE hour >= ? AND hour < ? GROUP BY app""", range(from, to),
        ).use { c -> buildList { while (c.moveToNext()) add(AppTotals(c.getString(0), ms = c.getLong(1), opens = c.getInt(2), countedMs = c.getLong(3))) } }
        return AppTotals.merge(listOf(touches, use))
    }

    /** Time in front per app, in ms. */
    fun useByApp(from: Long, to: Long): Map<String, Long> = readableDatabase.rawQuery(
        "SELECT app, SUM(ms) FROM app_use WHERE hour >= ? AND hour < ? GROUP BY app", range(from, to),
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) } }

    fun unlocks(from: Long, to: Long): Int = readableDatabase.rawQuery(
        "SELECT SUM(n) FROM unlocks WHERE hour >= ? AND hour < ?", range(from, to),
    ).use { it.moveToFirst(); it.getInt(0) }

    /** The summed grid of a period, for one [app] or all (null); Basic mode's places only if [approximate]. */
    fun heat(from: Long, to: Long, app: String?, turned: Boolean, kind: HeatKind, approximate: Boolean = false): IntArray {
        val cells = IntArray(HeatGrid.CELLS)
        readableDatabase.rawQuery(
            "SELECT tap_cells, swipe_cells FROM touches WHERE hour >= ? AND hour < ? AND turned = ?" + (if (approximate) "" else " AND basic = 0") + if (app != null) " AND app = ?" else "",
            listOfNotNull(from.toString(), to.toString(), if (turned) "1" else "0", app).toTypedArray(),
        ).use {
            while (it.moveToNext()) {
                if (kind != HeatKind.SWIPES) Cells.addTo(cells, it.getBlob(0))
                if (kind != HeatKind.TAPS) Cells.addTo(cells, it.getBlob(1))
            }
        }
        return cells
    }

    companion object {
        private const val BUCKET = "taps, long_presses, swipes, metres, held_ms, tap_cells, swipe_cells"
        private const val FILE = "counts.db"
        private fun fileOf(device: String) = "device-$device.db"

        private val _version = MutableStateFlow(0)
        /** Goes up with every change, so pages know to look again. */
        val version: StateFlow<Int> = _version

        private val open = HashMap<String, Counts>()

        private fun open(context: Context, file: String): Counts = synchronized(open) {
            open.getOrPut(file) { Counts(context.applicationContext, file) }
        }

        /** This phone's own counts. */
        fun get(context: Context): Counts = open(context, FILE)

        /** What was downloaded of another device. */
        fun other(context: Context, device: String): Counts = open(context, fileOf(device))

        fun forget(context: Context, device: String) {
            synchronized(open) {
                open.remove(fileOf(device))?.close()
                context.deleteDatabase(fileOf(device))
            }
            _version.update { it + 1 }
        }

        /** The room all counts take on this phone, those of other devices included. */
        fun bytesOnPhone(context: Context): Long =
            context.databaseList().filter { it.startsWith(FILE) || it.startsWith("device-") }.sumOf { File(context.getDatabasePath(it).path).length() }
    }
}
