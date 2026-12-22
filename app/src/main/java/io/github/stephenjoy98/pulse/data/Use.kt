package io.github.stephenjoy98.pulse.data

/** Something Android's usage history says happened. */
data class UseEvent(val kind: Kind, val app: String?, val time: Long) {
    enum class Kind { OPENED, LEFT, SCREEN_OFF, UNLOCKED }
}

/** Time in front and opens of one app in one hour. */
data class AppUse(var ms: Long = 0, var opens: Int = 0)

/** App use and unlocks per hour. The key is (start of the hour, app). Plain Kotlin, unit-tested. */
class Use(val apps: Map<Pair<Long, String>, AppUse>, val unlocks: Map<Long, Int>) {
    companion object {
        private const val HOUR_MS = 3_600_000L

        /**
         * Adds up [events] (oldest first) until [until]. One app is in front at a time: the last one opened, so two apps
         * side by side aren't counted twice. An app counts as opened when another was in front before it; moving between
         * its own pages, or unlocking back into it, isn't opening it.
         *
         * [floor]: from when on an app counts, or for null unlocks: what was before that was deleted.
         */
        fun of(events: List<UseEvent>, until: Long, hourOf: (Long) -> Long, floor: (String?) -> Long = { 0 }): Use {
            val apps = HashMap<Pair<Long, String>, AppUse>()
            val unlocks = HashMap<Long, Int>()
            var front: String? = null
            var since = 0L
            var before: String? = null

            fun close(at: Long) {
                val app = front ?: return
                var from = maxOf(since, floor(app))
                while (from < at) {
                    val hour = hourOf(from)
                    val end = minOf(at, hour + HOUR_MS)
                    apps.getOrPut(hour to app) { AppUse() }.ms += end - from
                    from = end
                }
                front = null
            }

            for (e in events) when (e.kind) {
                UseEvent.Kind.OPENED -> if (e.app != null) {
                    close(e.time)
                    front = e.app
                    since = e.time
                    if (before != e.app && e.time >= floor(e.app)) apps.getOrPut(hourOf(e.time) to e.app) { AppUse() }.opens++
                    before = e.app
                }
                UseEvent.Kind.LEFT -> if (e.app == front) close(e.time)
                UseEvent.Kind.SCREEN_OFF -> close(e.time)
                UseEvent.Kind.UNLOCKED -> if (e.time >= floor(null)) unlocks.merge(hourOf(e.time), 1, Int::plus)
            }
            close(until)
            return Use(apps, unlocks)
        }
    }
}
