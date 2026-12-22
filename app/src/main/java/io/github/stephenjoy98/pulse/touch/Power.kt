package io.github.stephenjoy98.pulse.touch

/** One look at the battery: whether the phone is [on] a charger, and how full it is in [percent]. Null: Android doesn't say. */
class PowerLook(val on: Boolean?, val percent: Int?)

/** Reads what `dumpsys battery` prints. Plain Kotlin, unit-tested. */
object Power {
    // "AC powered: false", and the same for USB, Wireless and (from Android 13) Dock.
    private val LINE = Regex("""^\s*\w+ powered: (true|false)\s*$""", RegexOption.MULTILINE)

    /** Whether any kind of charger is connected, null if [dump] doesn't say. */
    fun isOn(dump: String): Boolean? = LINE.findAll(dump).map { it.groupValues[1] == "true" }.toList().ifEmpty { null }?.any { it }

    private fun number(dump: String, name: String) = Regex("""^\s*$name: (\d+)\s*$""", RegexOption.MULTILINE).find(dump)?.groupValues?.get(1)?.toIntOrNull()

    /** How full the battery is, 0 to 100, null if [dump] doesn't say. */
    fun percent(dump: String): Int? {
        val level = number(dump, "level") ?: return null
        val scale = number(dump, "scale")?.takeIf { it > 0 } ?: 100
        return (level * 100 / scale).coerceIn(0, 100)
    }

    fun look(dump: String) = PowerLook(isOn(dump), percent(dump))
}
