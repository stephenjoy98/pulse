package io.github.stephenjoy98.pulse.touch

import kotlin.system.exitProcess

/**
 * Runs [TouchReader] from an ADB shell, without Shevery, so the emulator test can check it against a real kernel:
 *
 *     CLASSPATH=<path of the installed APK> app_process /system/bin io.github.stephenjoy98.pulse.touch.ReaderMain 1080 2400 20
 *
 * (width, height, seconds). Debug builds only.
 */
object ReaderMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val (width, height, seconds) = args.map { it.toInt() }
        val reader = TouchReader { false }
        val error = reader.start(width, height, 2.625f, 420f)
        println(if (error == null) "reading" else "ERROR $error")
        if (error != null) exitProcess(1)
        Thread.sleep(seconds * 1000L)
        reader.stop()
        val s = reader.snapshot()
        for (key in s.keySet().sorted()) {
            @Suppress("DEPRECATION")
            when (val value = s.get(key)) {
                is IntArray -> println("$key: ${value.withIndex().filter { it.value > 0 }
                    .joinToString { "(${it.index % HeatGrid.COLUMNS},${it.index / HeatGrid.COLUMNS})=${it.value}" }}")
                is Array<*> -> println("$key: ${value.size} ${value.firstOrNull()}")
                else -> println("$key: $value")
            }
        }
        exitProcess(0)
    }
}
