package io.github.stephenjoy98.pulse.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import io.github.stephenjoy98.pulse.touch.TouchReader.Companion.hourOf

/**
 * Screen time, opens, unlocks and when the screen was on, from Android's own usage history, which needs the person's "usage access". Android
 * forgets the details after some days, so they're stored in [Counts], per hour or for the screen per minute.
 */
object Usage {
    private const val HOUR_MS = 3_600_000L
    private const val BEFORE_MS = 6 * HOUR_MS

    fun allowed(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION") // its replacement needs API 29
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /** Brings [Counts] up to date. */
    fun store(context: Context) {
        if (!allowed(context)) return
        val counts = Counts.get(context)
        val now = System.currentTimeMillis()
        // The last two hours again (Android delivers some events late), at most a week back.
        // Nor further than what was deleted, or it would come back.
        val floors = counts.floors()
        val all = floors[null] ?: 0
        val week = now - 7 * 24 * HOUR_MS
        val from = hourOf(maxOf(all, (counts.useStoredUntil ?: 0) - 2 * HOUR_MS, week))
        // The first time with 0.9.0 the graphs take all Android still has. App use doesn't: it may have forgotten some of it.
        val timesFrom = if (counts.hasAppTimes) from else hourOf(maxOf(all, week))
        // Some hours earlier, to know which app was already open then.
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(timesFrom - BEFORE_MS, now) ?: return
        val list = ArrayList<UseEvent>()
        val screen = ArrayList<Pair<Long, Boolean>>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                15 /* SCREEN_INTERACTIVE */ -> screen += e.timeStamp to true
                16 /* SCREEN_NON_INTERACTIVE */, 26 /* DEVICE_SHUTDOWN */ -> screen += e.timeStamp to false
            }
            val kind = when (e.eventType) {
                1 /* ACTIVITY_RESUMED */ -> UseEvent.Kind.OPENED
                2 /* ACTIVITY_PAUSED */ -> UseEvent.Kind.LEFT
                16 /* SCREEN_NON_INTERACTIVE */, 26 /* DEVICE_SHUTDOWN */ -> UseEvent.Kind.SCREEN_OFF
                18 /* KEYGUARD_HIDDEN */ -> UseEvent.Kind.UNLOCKED
                else -> continue
            }
            list += UseEvent(kind, e.packageName, e.timeStamp)
        }
        counts.setUse(from, now, Use.of(list, now, ::hourOf) { app -> maxOf(all, floors[app] ?: 0) }, Prefs.notCounted.value, timesFrom)
        if (screenKnown) counts.setScreen(maxOf(timesFrom, all), now, screen, timesFrom - BEFORE_MS)
    }

    /** Android reports unlocks from version 9. */
    val unlocksKnown get() = Build.VERSION.SDK_INT >= 28

    /** And the same for the screen going on and off. */
    val screenKnown get() = Build.VERSION.SDK_INT >= 28
}
