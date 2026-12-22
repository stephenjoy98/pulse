package io.github.stephenjoy98.pulse.touch

/** Reads what `dumpsys battery` prints. Plain Kotlin, unit-tested. */
object Power {
    // "AC powered: false", and the same for USB, Wireless and (from Android 13) Dock.
    private val LINE = Regex("""^\s*\w+ powered: (true|false)\s*$""", RegexOption.MULTILINE)

    /** Whether any kind of charger is connected, null if [dump] doesn't say. */
    fun isOn(dump: String): Boolean? = LINE.findAll(dump).map { it.groupValues[1] == "true" }.toList().ifEmpty { null }?.any { it }
}
