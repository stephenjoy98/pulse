package io.github.stephenjoy98.pulse.data

import android.app.Activity
import android.os.Bundle
import io.github.stephenjoy98.pulse.touch.Batch
import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.GestureKind
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.LetterKey
import io.github.stephenjoy98.pulse.touch.TouchReader
import kotlin.random.Random

/** Fills this phone's counts with [Demo] days. */
class DemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Demo.fill(Counts.get(this), 7)
        finish()
    }
}

/** Ten made-up days, so the emulator's pictures show pages in use. Debug builds only. */
object Demo {
    /** Fills [counts]; [part] of the touches of the busiest device. */
    fun fill(counts: Counts, seed: Int, part: Double = 1.0) {
        val random = Random(seed)
        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val apps = listOf(
            "com.android.chrome" to 5, "com.google.android.youtube" to 4, "com.google.android.apps.messaging" to 4,
            "com.google.android.apps.maps" to 2, "com.google.android.apps.photos" to 2, "com.android.settings" to 1,
        )
        val buckets = HashMap<BucketKey, Bucket>()
        val use = HashMap<Pair<Long, String>, AppUse>()
        val unlocks = HashMap<Long, Int>()
        for (back in 0 until 240) {
            val at = TouchReader.hourOf(now - back * hour)
            if (back % 24 in 9..15) continue // asleep
            unlocks[at] = random.nextInt(1, 6)
            for ((app, share) in apps) {
                if (random.nextInt(6) > share) continue
                val turned = app.endsWith("youtube") && back % 3 == 0
                val b = buckets.getOrPut(BucketKey(at, app, turned)) { Bucket() }
                repeat((random.nextInt(8, 14) * share * part).toInt()) { b.touch(random) }
                use[at to app] = AppUse(random.nextLong(1, 4) * share * 60_000, random.nextInt(1, 4))
            }
        }
        // About as often as in English.
        val often = "etaoinshrdlcumwfgypbvkjxqz"
        val letters = HashMap<LetterKey, Int>()
        for (back in 0..9L) {
            val day = Period.startOf(Period.dayOf(now).minusDays(back))
            for ((key, n) in mapOf("space" to 120, "backspace" to 52, "shift" to 15, "enter" to 9, "," to 4, "." to 17)) letters[LetterKey(day, key)] = (n * random.nextDouble(0.7, 1.3) * part).toInt() + 1
            for (digit in 0..9) letters[LetterKey(day, "$digit")] = random.nextInt(0, 9)
            often.forEachIndexed { i, c -> letters[LetterKey(day, "$c")] = ((26 - i) * (26 - i) * random.nextDouble(0.1, 0.2) * part).toInt() + 1 }
        }
        counts.add(Batch(1, buckets, letters))
        // Older days, smaller, so months and years have something to show: about fourteen months.
        val old = HashMap<BucketKey, Bucket>()
        val oldUse = HashMap(use)
        val oldUnlocks = HashMap(unlocks)
        for (back in 10L..420L) {
            val at = TouchReader.hourOf(Period.startOf(Period.dayOf(now).minusDays(back)) + 18 * hour)
            old[BucketKey(at, "com.android.chrome", false)] = Bucket().apply {
                swipes = (random.nextInt(900, 2200) * part).toInt()
                metres = swipes * 0.04
            }
            oldUse[at to "com.android.chrome"] = AppUse(random.nextLong(150, 420) * 60_000, random.nextInt(20, 40))
            oldUnlocks[at] = random.nextInt(40, 90)
        }
        counts.add(Batch(3, old))
        // Far enough back for another month. The screen on for some minutes at a time from seven to eleven, the charger at night and some afternoons.
        val today = Period.dayOf(now)
        val switches = ArrayList<Pair<Long, Boolean>>()
        val times = ArrayList<AppTime>()
        val charger = ArrayList<Stretch>()
        for (back in 40L downTo 0) {
            val start = Period.startOf(today.minusDays(back))
            fun at(minutes: Int) = start + minutes * Stretches.MINUTE_MS
            var t = random.nextInt(400, 460)
            while (t < 1380) {
                val on = listOf(2, 4, 7, 12, 20, 35).random(random)
                switches += at(t) to true
                switches += at(t + on) to false
                // One or two apps each time.
                val half = if (on > 6) on / 2 else on
                times += AppTime(apps.random(random).first, at(t), at(t + half))
                if (half < on) times += AppTime(apps.random(random).first, at(t + half), at(t + on))
                t += on + listOf(6, 12, 25, 40, 70).random(random)
            }
            val plugged = arrayListOf(0 to random.nextInt(370, 420))
            if (random.nextBoolean()) random.nextInt(800, 1000).let { plugged += it to it + random.nextInt(25, 80) }
            plugged += random.nextInt(1340, 1400) to 1440
            var last = 0
            for ((from, to) in plugged) { charger += Stretch(at(last), at(from), false); charger += Stretch(at(from), at(to), true); last = to }
        }
        counts.setScreen(0, now, switches.filter { it.first < now }, 0)
        counts.setUse(0, now, Use(oldUse, oldUnlocks, AppTimes.tidy(AppTimes.cut(times, 0, now))))
        // One night nothing looked, as after a restart without Shevery.
        val missing = Period.startOf(today.minusDays(2))
        counts.add(Batch(2, emptyMap(), charger = Stretches.cut(charger, 0, missing) + Stretches.cut(charger, missing + 5 * hour, now),
            battery = levels(charger, switches, now).filter { it.time !in missing until missing + 5 * hour }))
    }

    /** Full after an hour and a half on the charger, down to about a third over a day. */
    private fun levels(charger: List<Stretch>, switches: List<Pair<Long, Boolean>>, now: Long): List<Level> {
        val out = ArrayList<Level>()
        var level = 60.0
        var t = charger.first().from
        val on = switches.chunked(2).map { (a, b) -> a.first until b.first }
        while (t <= now) {
            val plugged = charger.any { it.on && t >= it.from && t < it.to }
            level = (level + if (plugged) 5.0 else if (on.any { t in it }) -0.8 else -0.12).coerceIn(4.0, 100.0)
            if (out.lastOrNull()?.percent != level.toInt()) out += Level(t, level.toInt())
            t += 5 * Stretches.MINUTE_MS
        }
        return out
    }

    /** One touch where thumbs go: the keyboard, the navigation bar, a scroll on the right, or anywhere. */
    private fun Bucket.touch(random: Random) {
        // Places are given on 36 x 78 squares and land anywhere in the four small ones there.
        fun small(column: Int, row: Int) = row * HeatGrid.COLUMNS + column
        fun cell(column: Int, row: Int) = small(column * 2 + random.nextInt(2), row * 2 + random.nextInt(2))
        when (random.nextInt(10)) {
            in 0..3 -> add(GestureKind.TAP, 0.0, 70, intArrayOf(cell(random.nextInt(1, 35), 56 + 5 * random.nextInt(4) + random.nextInt(2))))
            4 -> add(GestureKind.TAP, 0.0, 70, intArrayOf(cell(listOf(6, 18, 29).random(random), 75)))
            in 5..7 -> {
                val x = random.nextInt(46, 62)
                add(GestureKind.SWIPE, 0.04, 200, IntArray(random.nextInt(28, 60)) { small(x + it / 9, 116 - it) })
            }
            8 -> add(GestureKind.TAP, 0.0, 90, intArrayOf(cell(random.nextInt(36), random.nextInt(8, 70))))
            else -> add(if (random.nextInt(4) == 0) GestureKind.LONG_PRESS else GestureKind.TAP, 0.0, 600, intArrayOf(cell(random.nextInt(14, 24), random.nextInt(24, 44))))
        }
    }
}
