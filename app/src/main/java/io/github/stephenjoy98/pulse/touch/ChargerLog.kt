package io.github.stephenjoy98.pulse.touch

import io.github.stephenjoy98.pulse.data.Stretch
import io.github.stephenjoy98.pulse.data.Stretches
import kotlin.math.abs

/**
 * Turns looks at the charger, some seconds apart, into stretches on and off it, in whole minutes. While the phone
 * sleeps nobody looks, but plugging in or unplugging wakes it, so what the last look saw holds until the next one.
 * Plain Kotlin, unit-tested. Not safe for several threads by itself.
 */
class ChargerLog {
    private val done = ArrayList<Stretch>()
    /** What the last look saw, null before the first; and from when on that hasn't been handed over. */
    private var on: Boolean? = null
    private var from = 0L
    private var seen = 0L
    private var seenElapsed = 0L
    /** Since when looking has failed or been stopped, or null. */
    private var lostSince: Long? = null

    /** What it is now, or null while looking fails. */
    val current: Boolean? get() = if (lostSince == null) on else null

    /** A look at [now] (and [elapsed] since the phone started, which nobody can set). [state]: null if it can't be told. */
    fun see(now: Long, elapsed: Long, state: Boolean?) {
        val was = on
        if (state == null) {
            if (was != null && lostSince == null) lostSince = elapsed
            return
        }
        val lost = lostSince?.let { elapsed - it > SHORT_MS } ?: false
        val clockSet = abs((now - seen) - (elapsed - seenElapsed)) > SHORT_MS
        val minute = Stretches.minute(now)
        if (was == null || lost || clockSet) {
            if (was != null) done += Stretch(from, Stretches.minute(seen), was)
            from = minute
        } else if (state != was) {
            done += Stretch(from, minute, was)
            from = minute
        }
        on = state
        seen = now
        seenElapsed = elapsed
        lostSince = null
    }

    /** Everything up to the last look that hasn't been taken yet; empty within the same minute. */
    fun take(): List<Stretch> {
        on?.let {
            val to = Stretches.minute(seen)
            if (to > from) { done += Stretch(from, to, it); from = to }
        }
        return Stretches.tidy(done).also { done.clear() }
    }

    private companion object {
        /** Shorter than this, not having looked doesn't leave a hole. */
        const val SHORT_MS = 120_000L
    }
}
