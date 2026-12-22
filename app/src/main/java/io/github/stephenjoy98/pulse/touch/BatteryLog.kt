package io.github.stephenjoy98.pulse.touch

import io.github.stephenjoy98.pulse.data.Level
import io.github.stephenjoy98.pulse.data.Stretches

/** Keeps the battery's level when it changes, out of looks some seconds apart. Not safe for several threads by itself. */
class BatteryLog {
    private var waiting = ArrayList<Level>()
    /** What the last look saw; null before the first and after one that failed, so the next is always kept. */
    var current: Int? = null
        private set

    fun see(now: Long, percent: Int?) {
        if (percent != null && percent != current) {
            val minute = Stretches.minute(now)
            // One level a minute is enough: the last.
            if (waiting.lastOrNull()?.time == minute) waiting.removeAt(waiting.lastIndex)
            waiting += Level(minute, percent)
        }
        current = percent
    }

    /** The levels that haven't been taken yet. */
    fun take(): List<Level> = waiting.also { waiting = ArrayList() }
}
