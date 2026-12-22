package io.github.stephenjoy98.pulse.cloud

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.auth.GoogleAuthProvider
import io.github.stephenjoy98.pulse.data.Counts
import io.github.stephenjoy98.pulse.data.DayCounts
import io.github.stephenjoy98.pulse.data.Demo
import io.github.stephenjoy98.pulse.data.Device
import io.github.stephenjoy98.pulse.data.DeviceKind
import io.github.stephenjoy98.pulse.data.Devices
import io.github.stephenjoy98.pulse.data.HeatKind
import io.github.stephenjoy98.pulse.data.Switched
import io.github.stephenjoy98.pulse.touch.HeatGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * For the emulator test, with [TestFirebase]: `--es do signin` signs in as a made-up person, `devices` puts two other
 * devices in that account's backup, `totals` says what's on this phone. Answers in the log as "CloudTest".
 */
class CloudTestActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val what = intent.getStringExtra("do")
        lifecycleScope.launch {
            val answer = runCatching { withContext(Dispatchers.IO) { run(what) } }.getOrElse { "FAILED $it" }
            Log.i("CloudTest", "$what: $answer")
            finish()
        }
    }

    private suspend fun run(what: String?): String = when (what) {
        "signin" -> {
            check(FirebaseGate.testApp != null) { "not the test's Firebase" }
            // The Auth emulator takes the token's contents instead of a real token.
            val token = """{"sub": "tester", "email": "tester@example.com", "email_verified": true, "name": "Test Person"}"""
            FirebaseGate.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            "ok"
        }
        "devices" -> {
            val now = System.currentTimeMillis()
            add(Device("made-up-1", "Galaxy S22 Ultra", DeviceKind.PHONE, "SM-S908W", 1440 / 3088f, now - 40 * 60_000), 11, 0.4)
            add(Device("made-up-2", "Pixel Tablet", DeviceKind.TABLET, "Pixel Tablet", 1600 / 2560f, now - 3 * 86_400_000L), 13, 0.2)
            "ok"
        }
        "uploaded" -> {
            var n = 0
            Backup.eachDay(Backup.devices().document(Devices.self().id), null) { _, bytes -> n += DayCounts.fromBytes(bytes).letters.values.sum() }
            "$n"
        }
        "uploaded-touches" -> {
            var n = 0
            Backup.eachDay(Backup.devices().document(Devices.self().id), null) { _, bytes -> n += DayCounts.fromBytes(bytes).touches.values.sumOf { it.taps + it.longPresses + it.swipes } }
            "$n"
        }
        "touches" -> "${Counts.get(this).touches(0, Long.MAX_VALUE).all}"
        "uploaded-times" -> {
            var ms = 0L
            Backup.eachDay(Backup.devices().document(Devices.self().id), null) { _, bytes -> ms += DayCounts.fromBytes(bytes).stretches.values.flatten().sumOf { it.ms } }
            "$ms"
        }
        "times" -> "${Switched.entries.sumOf { kind -> Counts.get(this).stretches(kind, 0, Long.MAX_VALUE).sumOf { it.ms } }}"
        // What belongs to the times since 0.9.0: minutes in apps and levels of the battery.
        "apps-battery" -> Counts.get(this).let { c -> "${c.appTimes(0, Long.MAX_VALUE).sumOf { it.to - it.from } / 60_000 + c.battery(0, Long.MAX_VALUE).size}" }
        "uploaded-apps-battery" -> {
            var n = 0L
            Backup.eachDay(Backup.devices().document(Devices.self().id), null) { _, bytes -> DayCounts.fromBytes(bytes).let { d -> n += d.appTimes.sumOf { it.to - it.from } / 60_000 + d.battery.size } }
            "$n"
        }
        "upgrade" -> upgrade()
        "letters" -> "${Counts.get(this).letters(0, Long.MAX_VALUE).values.sum()}"
        else -> {
            val counts = Counts.get(this)
            val heat = counts.heat(0, Long.MAX_VALUE, null, false, HeatKind.ALL).sum()
            "touches ${counts.touches(0, Long.MAX_VALUE).all} heat $heat others ${Devices.others.value.size}"
        }
    }

    /** Opens a database as 0.6.0 left it, with one tap and one swipe in the old, larger squares. */
    private fun upgrade(): String {
        val file = getDatabasePath("device-old.db")
        deleteDatabase(file.name)
        file.parentFile!!.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("""CREATE TABLE touches (hour INTEGER NOT NULL, app TEXT NOT NULL, turned INTEGER NOT NULL,
                taps INTEGER NOT NULL, long_presses INTEGER NOT NULL, swipes INTEGER NOT NULL, metres REAL NOT NULL,
                held_ms INTEGER NOT NULL, tap_cells BLOB NOT NULL, swipe_cells BLOB NOT NULL, PRIMARY KEY (hour, app, turned))""")
            db.execSQL("CREATE TABLE app_use (hour INTEGER NOT NULL, app TEXT NOT NULL, ms INTEGER NOT NULL, opens INTEGER NOT NULL, PRIMARY KEY (hour, app))")
            db.execSQL("CREATE TABLE unlocks (hour INTEGER NOT NULL PRIMARY KEY, n INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE meta (name TEXT NOT NULL PRIMARY KEY, value INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE names (app TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
            db.execSQL("CREATE TABLE changed (day INTEGER NOT NULL PRIMARY KEY, stamp INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE uploaded (day INTEGER NOT NULL PRIMARY KEY, bytes INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE letters (day INTEGER NOT NULL, letter TEXT NOT NULL, n INTEGER NOT NULL, PRIMARY KEY (day, letter)) WITHOUT ROWID")
            // The last of the old squares, 36 x 78, so the last four of today's.
            val cell = byteArrayOf(0x0a, 0xf7.toByte(), 0, 0, 0, 1)
            db.execSQL("INSERT INTO touches VALUES (0, 'a.b', 0, 1, 0, 1, 0.5, 100, ?, ?)", arrayOf<Any>(cell, cell))
            db.version = 3
        }
        val counts = Counts.other(this, "old")
        val heat = counts.heat(0, Long.MAX_VALUE, null, false, HeatKind.ALL)
        val touches = counts.touches(0, Long.MAX_VALUE).all
        Counts.forget(this, "old")
        val where = heat.indices.filter { heat[it] > 0 }.map { it / HeatGrid.COLUMNS }.toSet()
        check(touches == 2 && heat.sum() == 3 && where.all { it >= HeatGrid.ROWS - 2 }) { "touches $touches, heat ${heat.sum()} in rows $where" }
        return "ok"
    }

    private suspend fun add(device: Device, seed: Int, part: Double) {
        val counts = Counts.other(this, device.id)
        Demo.fill(counts, seed, part)
        Backup.upload(this, device, counts)
        Counts.forget(this, device.id)
    }
}
