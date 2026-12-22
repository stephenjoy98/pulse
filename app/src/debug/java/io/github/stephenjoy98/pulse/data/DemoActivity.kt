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
            often.forEachIndexed { i, c -> letters[LetterKey(day, "$c")] = ((26 - i) * (26 - i) * random.nextDouble(0.1, 0.2) * part).toInt() + 1 }
        }
        counts.add(Batch(1, buckets, letters))
        counts.setUse(0, now, Use(use, unlocks))
    }

    /** One touch where thumbs go: the keyboard, the navigation bar, a scroll on the right, or anywhere. */
    private fun Bucket.touch(random: Random) {
        fun cell(column: Int, row: Int) = row * HeatGrid.COLUMNS + column
        when (random.nextInt(10)) {
            in 0..3 -> add(GestureKind.TAP, 0.0, 70, intArrayOf(cell(random.nextInt(1, 35), 56 + 5 * random.nextInt(4) + random.nextInt(2))))
            4 -> add(GestureKind.TAP, 0.0, 70, intArrayOf(cell(listOf(6, 18, 29).random(random), 75)))
            in 5..7 -> {
                val x = random.nextInt(23, 31)
                add(GestureKind.SWIPE, 0.04, 200, IntArray(random.nextInt(14, 30)) { cell(x + it / 9, 58 - it) })
            }
            8 -> add(GestureKind.TAP, 0.0, 90, intArrayOf(cell(random.nextInt(36), random.nextInt(8, 70))))
            else -> add(if (random.nextInt(4) == 0) GestureKind.LONG_PRESS else GestureKind.TAP, 0.0, 600, intArrayOf(cell(random.nextInt(14, 24), random.nextInt(24, 44))))
        }
    }
}
