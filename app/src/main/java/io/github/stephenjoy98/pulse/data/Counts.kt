package io.github.stephenjoy98.pulse.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.Cells
import io.github.stephenjoy98.pulse.touch.HeatGrid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** Touch totals of a period. */
data class Touches(val taps: Int = 0, val longPresses: Int = 0, val swipes: Int = 0, val metres: Double = 0.0) {
    val all get() = taps + longPresses + swipes
}

/** Which touches a heatmap shows. */
enum class HeatKind { ALL, TAPS, SWIPES }

/**
 * All that Pulse keeps, in the app's private database `counts.db`:
 *
 * - `touches`: one row per hour, app and way of holding the phone, with the totals and the two grids ([Cells])
 * - `app_use`: per hour and app, how long it was in front and how often it was opened
 * - `unlocks`: per hour
 *
 * There's no row for a single touch, and nothing finer than an hour. Call from a background thread.
 */
class Counts private constructor(context: Context) : SQLiteOpenHelper(context, "counts.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE touches (hour INTEGER NOT NULL, app TEXT NOT NULL, turned INTEGER NOT NULL,
                taps INTEGER NOT NULL, long_presses INTEGER NOT NULL, swipes INTEGER NOT NULL, metres REAL NOT NULL,
                held_ms INTEGER NOT NULL, tap_cells BLOB NOT NULL, swipe_cells BLOB NOT NULL, PRIMARY KEY (hour, app, turned))""",
        )
        db.execSQL("CREATE TABLE app_use (hour INTEGER NOT NULL, app TEXT NOT NULL, ms INTEGER NOT NULL, opens INTEGER NOT NULL, PRIMARY KEY (hour, app))")
        db.execSQL("CREATE TABLE unlocks (hour INTEGER NOT NULL PRIMARY KEY, n INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE meta (name TEXT NOT NULL PRIMARY KEY, value INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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
                val sum = Bucket()
                rawQuery(
                    "SELECT taps, long_presses, swipes, metres, held_ms, tap_cells, swipe_cells FROM touches WHERE hour = ? AND app = ? AND turned = ?",
                    arrayOf(key.hour.toString(), key.app, if (key.turned) "1" else "0"),
                ).use {
                    if (it.moveToFirst()) {
                        sum.taps = it.getInt(0); sum.longPresses = it.getInt(1); sum.swipes = it.getInt(2)
                        sum.metres = it.getDouble(3); sum.heldMs = it.getLong(4)
                        Cells.addTo(sum.tapCells, it.getBlob(5)); Cells.addTo(sum.swipeCells, it.getBlob(6))
                    }
                }
                sum.add(b)
                replaceOrThrow("touches", null, ContentValues().apply {
                    put("hour", key.hour); put("app", key.app); put("turned", if (key.turned) 1 else 0)
                    put("taps", sum.taps); put("long_presses", sum.longPresses); put("swipes", sum.swipes)
                    put("metres", sum.metres); put("held_ms", sum.heldMs)
                    put("tap_cells", Cells.encode(sum.tapCells)); put("swipe_cells", Cells.encode(sum.swipeCells))
                })
            }
            setMeta("batch", batch.id)
        }
    }

    /** Until when app use has been stored, or null. */
    val useStoredUntil: Long? get() = meta("use_until")

    /** Replaces the app use from [from] on (the start of an hour) with [use], which goes up to [until]. */
    fun setUse(from: Long, until: Long, use: Use) = inTransaction {
        delete("app_use", "hour >= ?", arrayOf(from.toString()))
        delete("unlocks", "hour >= ?", arrayOf(from.toString()))
        for ((key, v) in use.apps) if (key.first >= from) insertOrThrow("app_use", null, ContentValues().apply {
            put("hour", key.first); put("app", key.second); put("ms", v.ms); put("opens", v.opens)
        })
        for ((hour, n) in use.unlocks) if (hour >= from) insertOrThrow("unlocks", null, ContentValues().apply { put("hour", hour); put("n", n) })
        setMeta("use_until", until)
    }

    // What the pages ask. Periods are from [from] up to, not including, [to].

    private fun range(from: Long, to: Long) = arrayOf(from.toString(), to.toString())

    fun touches(from: Long, to: Long): Touches = readableDatabase.rawQuery(
        "SELECT SUM(taps), SUM(long_presses), SUM(swipes), SUM(metres) FROM touches WHERE hour >= ? AND hour < ?", range(from, to),
    ).use { it.moveToFirst(); Touches(it.getInt(0), it.getInt(1), it.getInt(2), it.getDouble(3)) }

    /** Touches per hour, by when the hour began. */
    fun byHour(from: Long, to: Long): Map<Long, Int> = readableDatabase.rawQuery(
        "SELECT hour, SUM(taps + long_presses + swipes) FROM touches WHERE hour >= ? AND hour < ? GROUP BY hour", range(from, to),
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getLong(0), c.getInt(1)) } }

    /** Touches per app, most first. */
    fun byApp(from: Long, to: Long): List<Pair<String, Int>> = readableDatabase.rawQuery(
        "SELECT app, SUM(taps + long_presses + swipes) AS n FROM touches WHERE hour >= ? AND hour < ? GROUP BY app ORDER BY n DESC, app", range(from, to),
    ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) } }

    /** Time in front per app, in ms. */
    fun useByApp(from: Long, to: Long): Map<String, Long> = readableDatabase.rawQuery(
        "SELECT app, SUM(ms) FROM app_use WHERE hour >= ? AND hour < ? GROUP BY app", range(from, to),
    ).use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getLong(1)) } }

    fun unlocks(from: Long, to: Long): Int = readableDatabase.rawQuery(
        "SELECT SUM(n) FROM unlocks WHERE hour >= ? AND hour < ?", range(from, to),
    ).use { it.moveToFirst(); it.getInt(0) }

    /** The summed grid of a period, for one [app] or all (null). */
    fun heat(from: Long, to: Long, app: String?, turned: Boolean, kind: HeatKind): IntArray {
        val cells = IntArray(HeatGrid.CELLS)
        readableDatabase.rawQuery(
            "SELECT tap_cells, swipe_cells FROM touches WHERE hour >= ? AND hour < ? AND turned = ?" + if (app != null) " AND app = ?" else "",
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
        private val _version = MutableStateFlow(0)
        /** Goes up with every change, so pages know to look again. */
        val version: StateFlow<Int> = _version

        @Volatile private var instance: Counts? = null
        fun get(context: Context): Counts = instance ?: synchronized(this) {
            instance ?: Counts(context.applicationContext).also { instance = it }
        }
    }
}
