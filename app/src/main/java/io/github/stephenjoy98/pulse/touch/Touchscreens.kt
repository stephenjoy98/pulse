package io.github.stephenjoy98.pulse.touch

/** A touchscreen as `getevent -p` lists it. */
data class Touchscreen(val path: String, val name: String, val range: TouchRange)

/** Finds the touchscreens in `getevent -p`'s output. Plain Kotlin, so it's unit-tested. */
object Touchscreens {
    private val device = Regex("""^add device \d+: (\S+)""")
    private val named = Regex("""^\s+name:\s+"(.*)"""")
    private val axis = Regex("""\b([0-9a-f]{4})\s+: value -?\d+, min (-?\d+), max (-?\d+)""")

    /**
     * Every device with multi-touch positions that says it's "direct" (you touch what you see). Foldables have two.
     * Some touchscreens don't say (the emulator's, for one; Android then goes by its own config files), so if none
     * does, any that isn't a "pointer" (a touchpad) will do.
     */
    fun parse(output: String): List<Touchscreen> {
        val found = mutableListOf<Touchscreen>()
        val unlabelled = mutableListOf<Touchscreen>()
        var path = ""
        var name = ""
        var x: Pair<Int, Int>? = null
        var y: Pair<Int, Int>? = null
        var direct = false
        var pointer = false
        fun finish() {
            val rx = x
            val ry = y
            if (!pointer && rx != null && ry != null) {
                (if (direct) found else unlabelled) += Touchscreen(path, name, TouchRange(rx.first, rx.second, ry.first, ry.second))
            }
        }
        for (line in output.lineSequence()) {
            val start = device.find(line)
            if (start != null) {
                finish()
                path = start.groupValues[1]
                name = ""
                x = null
                y = null
                direct = false
                pointer = false
                continue
            }
            named.find(line)?.let { name = it.groupValues[1] }
            if ("INPUT_PROP_DIRECT" in line) direct = true
            if ("INPUT_PROP_POINTER" in line) pointer = true
            axis.find(line)?.let { m ->
                val limits = m.groupValues[2].toInt() to m.groupValues[3].toInt()
                when (m.groupValues[1].toInt(16)) {
                    TouchParser.ABS_MT_POSITION_X -> x = limits
                    TouchParser.ABS_MT_POSITION_Y -> y = limits
                }
            }
        }
        finish()
        return found.ifEmpty { unlabelled }
    }
}
