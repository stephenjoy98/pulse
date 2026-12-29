package io.github.stephenjoy98.pulse.data

import io.github.stephenjoy98.pulse.touch.Bucket
import io.github.stephenjoy98.pulse.touch.BucketKey
import io.github.stephenjoy98.pulse.touch.HeatGrid
import io.github.stephenjoy98.pulse.touch.LetterKey
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/**
 * The counts of one day of UTC, as they're backed up: JSON, compressed (most of it is squares of the heatmap, which
 * shrink to about a tenth). Each part says what it is, so a device without a touchscreen can leave out `touches` and
 * bring parts of its own, which this version skips:
 *
 *     {"grid": [72, 156],
 *      "touches": [{"h": hour, "app": …, "turned": true, "taps": n, "long": n, "swipes": n, "m": metres, "held": ms,
 *                   "tapCells": [square, n, square, n, …], "swipeCells": […]}],
 *      "basic": [as in touches, counted by Basic mode, so with approximate places],
 *      "use": [{"h": hour, "app": …, "ms": n, "opens": n}], "unlocks": [{"h": hour, "n": n}], "names": {app: name},
 *      "letters": [{"d": when the day began there, "n": {letter: n}}],  (this and "times" only if the person wants them in the backup)
 *      "times": {"screen": [from, to, 1 for on or 0 for off, from, to, …], "charger": […],
 *                "apps": [{"app": …, "t": [from, to, …]}], "battery": [when it changed, percent, …]}}
 *
 * Hours are when they began, in ms since 1970. Plain Kotlin, unit-tested.
 */
class DayCounts(
    val touches: Map<BucketKey, Bucket>, val use: Map<Pair<Long, String>, AppUse>, val unlocks: Map<Long, Int>,
    /** What the apps are called on their device. */
    val names: Map<String, String> = emptyMap(),
    val letters: Map<LetterKey, Int> = emptyMap(),
    /** When the screen and the charger were on and off. */
    val stretches: Map<Switched, List<Stretch>> = emptyMap(),
    /** When which app was in front. */
    val appTimes: List<AppTime> = emptyList(),
    /** The battery, each time its level changed. */
    val battery: List<Level> = emptyList(),
) {
    val isEmpty get() = touches.isEmpty() && use.isEmpty() && unlocks.isEmpty() && letters.isEmpty() && stretches.isEmpty() && appTimes.isEmpty() && battery.isEmpty()
    val apps: Set<String> get() = touches.keys.mapTo(HashSet()) { it.app } + use.keys.map { it.second } + appTimes.map { it.app }

    fun withNames(names: Map<String, String>) = DayCounts(touches, use, unlocks, names, letters, stretches, appTimes, battery)

    fun toBytes(): ByteArray {
        val json = JSONObject()
        json.put("grid", JSONArray(listOf(HeatGrid.COLUMNS, HeatGrid.ROWS)))
        // Apart from the exact ones: versions before 0.15 would put both in the same row and lose one of them.
        fun list(touches: Map<BucketKey, Bucket>) = JSONArray(touches.map { (key, b) ->
            JSONObject().put("h", key.hour).put("app", key.app).put("turned", key.turned).put("taps", b.taps).put("long", b.longPresses)
                .put("swipes", b.swipes).put("m", b.metres).put("held", b.heldMs).put("tapCells", cells(b.tapCells)).put("swipeCells", cells(b.swipeCells))
        })
        json.put("touches", list(touches.filterKeys { !it.basic }))
        touches.filterKeys { it.basic }.let { if (it.isNotEmpty()) json.put("basic", list(it)) }
        json.put("use", JSONArray(use.map { (key, v) -> JSONObject().put("h", key.first).put("app", key.second).put("ms", v.ms).put("opens", v.opens) }))
        json.put("unlocks", JSONArray(unlocks.map { (hour, n) -> JSONObject().put("h", hour).put("n", n) }))
        json.put("names", JSONObject(names))
        if (letters.isNotEmpty()) json.put("letters", JSONArray(letters.entries.groupBy { it.key.day }.toSortedMap().map { (day, of) ->
            JSONObject().put("d", day).put("n", JSONObject(of.sortedBy { it.key.letter }.associate { it.key.letter to it.value }))
        }))
        if (stretches.isNotEmpty() || appTimes.isNotEmpty() || battery.isNotEmpty()) json.put("times", JSONObject().also { o ->
            for ((kind, list) in stretches) o.put(kind.key, JSONArray(list.flatMap { listOf(it.from, it.to, if (it.on) 1 else 0) }))
            if (appTimes.isNotEmpty()) o.put("apps", JSONArray(appTimes.groupBy { it.app }.map { (app, list) ->
                JSONObject().put("app", app).put("t", JSONArray(list.flatMap { listOf(it.from, it.to) }))
            }))
            if (battery.isNotEmpty()) o.put("battery", JSONArray(battery.flatMap { listOf(it.time, it.percent) }))
        })
        return ByteArrayOutputStream().also { out -> DeflaterOutputStream(out).use { it.write(json.toString().toByteArray()) } }.toByteArray()
    }

    companion object {
        const val DAY_MS = 86_400_000L

        /** The day of UTC, counted from 1970. */
        fun dayOf(time: Long): Long = Math.floorDiv(time, DAY_MS)

        fun fromBytes(bytes: ByteArray): DayCounts {
            val json = JSONObject(InflaterInputStream(bytes.inputStream()).use { String(it.readBytes()) })
            fun list(name: String) = json.optJSONArray(name)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            val size = json.optJSONArray("grid")?.let { it.optInt(0) to it.optInt(1) }
            val sameGrid = size == HeatGrid.COLUMNS to HeatGrid.ROWS
            val oldGrid = size == HeatGrid.OLD_COLUMNS to HeatGrid.OLD_ROWS
            // Any other grid can't be put on this one square by square; its totals still count.
            fun grid(from: JSONArray?, to: IntArray, passes: Int) {
                if (sameGrid) read(from, to)
                else if (oldGrid) HeatGrid.finer(IntArray(HeatGrid.OLD_COLUMNS * HeatGrid.OLD_ROWS).also { read(from, it) }, passes).copyInto(to)
            }
            val times = json.optJSONObject("times")
            fun touches(name: String, basic: Boolean) = list(name).associate { o ->
                BucketKey(o.getLong("h"), o.getString("app"), o.optBoolean("turned"), basic) to Bucket().apply {
                    taps = o.optInt("taps"); longPresses = o.optInt("long"); swipes = o.optInt("swipes")
                    metres = o.optDouble("m", 0.0); heldMs = o.optLong("held")
                    grid(o.optJSONArray("tapCells"), tapCells, 1); grid(o.optJSONArray("swipeCells"), swipeCells, 2)
                }
            }
            return DayCounts(
                touches("touches", basic = false) + touches("basic", basic = true),
                list("use").associate { o -> (o.getLong("h") to o.getString("app")) to AppUse(o.optLong("ms"), o.optInt("opens")) },
                list("unlocks").associate { o -> o.getLong("h") to o.optInt("n") },
                json.optJSONObject("names")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } }.orEmpty(),
                list("letters").flatMap { o ->
                    o.getJSONObject("n").let { n -> n.keys().asSequence().map { LetterKey(o.getLong("d"), it) to n.getInt(it) }.toList() }
                }.toMap(),
                times?.let { o ->
                    Switched.entries.associateWith { kind ->
                        o.optJSONArray(kind.key)?.let { a -> List(a.length() / 3) { Stretch(a.getLong(3 * it), a.getLong(3 * it + 1), a.getInt(3 * it + 2) != 0) } }.orEmpty()
                    }.filterValues { it.isNotEmpty() }
                }.orEmpty(),
                times?.optJSONArray("apps")?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty().flatMap { o ->
                    o.getJSONArray("t").let { t -> List(t.length() / 2) { AppTime(o.getString("app"), t.getLong(2 * it), t.getLong(2 * it + 1)) } }
                }.sortedBy { it.from },
                times?.optJSONArray("battery")?.let { a -> List(a.length() / 2) { Level(a.getLong(2 * it), a.getInt(2 * it + 1)) } }.orEmpty(),
            )
        }

        private fun cells(grid: IntArray) = JSONArray().also { a -> grid.forEachIndexed { i, n -> if (n != 0) a.put(i).put(n) } }

        private fun read(from: JSONArray?, grid: IntArray) {
            if (from == null) return
            for (i in 0 until from.length() - 1 step 2) from.getInt(i).let { if (it in grid.indices) grid[it] = from.getInt(i + 1) }
        }
    }
}
