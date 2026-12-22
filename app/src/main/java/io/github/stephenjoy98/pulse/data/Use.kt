package io.github.stephenjoy98.pulse.data

/** Something Android's usage history says happened. */
data class UseEvent(val kind: Kind, val app: String?, val time: Long) {
    enum class Kind { OPENED, LEFT, SCREEN_OFF, UNLOCKED }
}

/** Time in front and opens of one app in one hour. */
data class AppUse(var ms: Long = 0, var opens: Int = 0)

/** [app] was in front from [from] to [to] (ms, whole minutes). */
data class AppTime(val app: String, val from: Long, val to: Long)

/** Lists of [AppTime]s that don't overlap. Plain Kotlin, unit-tested. */
object AppTimes {
    /** In order, without empty ones, and with those of the same app that go on where the last one ended joined to it. */
    fun tidy(list: List<AppTime>): List<AppTime> {
        val out = ArrayList<AppTime>()
        for (t in list.sortedBy { it.from }) {
            val last = out.lastOrNull()
            when {
                t.to <= t.from -> {}
                last != null && last.app == t.app && last.to >= t.from -> out[out.lastIndex] = last.copy(to = maxOf(last.to, t.to))
                else -> out += t
            }
        }
        return out
    }

    /** Only what lies between [from] and [to]. */
    fun cut(list: List<AppTime>, from: Long, to: Long): List<AppTime> =
        list.mapNotNull { t -> AppTime(t.app, maxOf(t.from, from), minOf(t.to, to)).takeIf { it.to > it.from } }

    /** What of [more] lies where [here] has nothing. */
    fun missing(here: List<AppTime>, more: List<AppTime>): List<AppTime> {
        var at = Long.MIN_VALUE
        val gaps = tidy(here).map { t -> (at to t.from).also { at = t.to } } + (at to Long.MAX_VALUE)
        return gaps.flatMap { (from, to) -> cut(more, from, to) }
    }
}

/** App use and unlocks per hour, and when which app was in front ([times]). The key is (start of the hour, app). Plain Kotlin, unit-tested. */
class Use(val apps: Map<Pair<Long, String>, AppUse>, val unlocks: Map<Long, Int>, val times: List<AppTime> = emptyList()) {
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
            val times = ArrayList<AppTime>()
            var front: String? = null
            var since = 0L
            var before: String? = null

            fun close(at: Long) {
                val app = front ?: return
                var from = maxOf(since, floor(app))
                if (at > from) times += AppTime(app, Stretches.minute(from), Stretches.minute(at))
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
            return Use(apps, unlocks, AppTimes.tidy(times))
        }
    }
}
