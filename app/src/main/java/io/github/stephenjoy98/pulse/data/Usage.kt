package io.github.stephenjoy98.pulse.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import io.github.stephenjoy98.pulse.touch.TouchReader.Companion.hourOf

/**
 * Screen time, opens and unlocks from Android's own usage history, which needs the person's "usage access". Android
 * forgets the details after some days, so they're stored per hour in [Counts].
 */
object Usage {
    private const val HOUR_MS = 3_600_000L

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
        val from = hourOf(maxOf((counts.useStoredUntil ?: 0) - 2 * HOUR_MS, now - 7 * 24 * HOUR_MS))
        // Some hours earlier, to know which app was already open then.
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(from - 6 * HOUR_MS, now) ?: return
        val list = ArrayList<UseEvent>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val kind = when (e.eventType) {
                1 /* ACTIVITY_RESUMED */ -> UseEvent.Kind.OPENED
                2 /* ACTIVITY_PAUSED */ -> UseEvent.Kind.LEFT
                16 /* SCREEN_NON_INTERACTIVE */, 26 /* DEVICE_SHUTDOWN */ -> UseEvent.Kind.SCREEN_OFF
                18 /* KEYGUARD_HIDDEN */ -> UseEvent.Kind.UNLOCKED
                else -> continue
            }
            list += UseEvent(kind, e.packageName, e.timeStamp)
        }
        counts.setUse(from, now, Use.of(list, now, ::hourOf), Prefs.notCounted.value)
    }

    /** Android reports unlocks from version 9. */
    val unlocksKnown get() = Build.VERSION.SDK_INT >= 28
}
