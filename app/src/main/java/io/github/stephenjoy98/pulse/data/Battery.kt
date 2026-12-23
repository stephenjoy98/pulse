package io.github.stephenjoy98.pulse.data

/** At [time] (ms, a whole minute) the battery reached [percent]. It's kept when it changes, so it holds until the next one. */
data class Level(val time: Long, val percent: Int)

/** Lines out of [Level]s. Plain Kotlin, unit-tested. */
object Battery {
    /**
     * [levels] (by time) as unbroken lines. The level is looked at together with the charger, so where nothing is
     * [known] of that, nobody looked and the line has a hole. Before the first level it doesn't go back: versions before
     * 0.9.0 looked at the charger only.
     */
    fun lines(levels: List<Level>, known: List<Stretch>): List<List<Level>> {
        val spans = Stretches.tidy(known.map { it.copy(on = true) })
        return spans.mapNotNull { s ->
            val inside = levels.filter { it.time in s.from..s.to }
            if (inside.isEmpty()) null
            else buildList {
                addAll(inside)
                if (inside.last().time < s.to) add(Level(s.to, inside.last().percent))
            }
        }
    }

    /** How many percent were used between [from] and [to]: every fall added up, whatever was charged in between. */
    fun used(lines: List<List<Level>>, from: Long, to: Long): Double = lines.sumOf { line ->
        val a = maxOf(from, line.first().time)
        val b = minOf(to, line.last().time)
        if (b <= a) 0.0
        else {
            val one = listOf(line)
            val points = listOf(at(one, a)!!) + line.filter { it.time > a && it.time < b }.map { it.percent.toDouble() } + at(one, b)!!
            points.zipWithNext { x, y -> maxOf(x - y, 0.0) }.sum()
        }
    }

    /** The lowest and the highest level between [from] and [to], or null if none is known. */
    fun range(lines: List<List<Level>>, from: Long, to: Long): Pair<Double, Double>? {
        val inside = lines.filter { it.last().time > from && it.first().time < to }.flatMap { line ->
            val one = listOf(line)
            val edges = listOfNotNull(at(one, maxOf(from, line.first().time)), at(one, minOf(to, line.last().time)))
            edges + line.filter { it.time > from && it.time < to }.map { it.percent.toDouble() }
        }
        return if (inside.isEmpty()) null else inside.min() to inside.max()
    }

    /** The level in each hour of the day from [start] to [end], in its middle if that's known; null where nothing is. */
    fun hours(lines: List<List<Level>>, start: Long, end: Long): List<Double?> = List(24) { i ->
        val from = start + (end - start) * i / 24
        val to = start + (end - start) * (i + 1) / 24
        at(lines, (from + to) / 2) ?: lines.firstOrNull { it.last().time > from && it.first().time < to }?.let { at(lines, it.first().time.coerceIn(from, to)) }
    }

    /** The level at [time], in between two as if it changed evenly (the phone may have slept); null if it isn't known. */
    fun at(lines: List<List<Level>>, time: Long): Double? {
        val line = lines.firstOrNull { time >= it.first().time && time <= it.last().time } ?: return null
        val next = line.indexOfFirst { it.time >= time }
        if (next == 0) return line[0].percent.toDouble()
        val (a, b) = line[next - 1] to line[next]
        return a.percent + (b.percent - a.percent) * ((time - a.time).toDouble() / (b.time - a.time))
    }
}
