package io.github.stephenjoy98.pulse.touch

import android.os.Looper
import java.io.File
import kotlin.system.exitProcess

/**
 * Runs [TouchReader] from an ADB shell, without Shevery, so the emulator test can check it against a real kernel:
 *
 *     CLASSPATH=<path of the installed APK> app_process /system/bin io.github.stephenjoy98.pulse.touch.ReaderMain 1080 2400 200
 *
 * (width, height, most seconds; it ends sooner once the file [STOP] exists). Debug builds only.
 */
object ReaderMain {
    private const val STOP = "/data/local/tmp/pulse-stop"

    @JvmStatic
    fun main(args: Array<String>) {
        // Shevery's processes have one too, and asking the keyboard needs it.
        @Suppress("DEPRECATION") Looper.prepareMainLooper()
        val (width, height, seconds) = args.map { it.toInt() }
        val surroundings = Surroundings()
        val reader = TouchReader(surroundings::look, surroundings::power, KeyboardWindow()::read).apply { letters(true, emptySet()) }
        val error = reader.start(width, height, 2.625f, 420f)
        println(if (error == null) "reading" else "ERROR $error")
        if (error != null) exitProcess(1)
        for (i in 1..seconds) if (File(STOP).exists()) break else Thread.sleep(1000)
        reader.stop()
        Thread.sleep(500) // the last touch is counted a moment later
        val s = reader.status()
        for (key in s.keySet().sorted()) {
            @Suppress("DEPRECATION")
            when (val value = s.get(key)) {
                is Array<*> -> println("$key: ${value.size} ${value.firstOrNull()}")
                else -> println("$key: $value")
            }
        }
        println("lookups: ${surroundings.lookups} in ${surroundings.lookupMs} ms")
        println("letters: " + reader.waitingLetters().entries.sortedBy { it.key.letter }.joinToString(" ") { "${it.key.letter}=${it.value}" })
        println("charger: " + reader.waitingCharger().joinToString(" ") { "${if (it.on) "on" else "off"}=${it.ms / 60_000}" })
        println("battery: " + reader.waitingBattery().joinToString(" ") { "${it.percent}%" })
        for ((key, b) in reader.waiting()) {
            println("app: ${key.app} sideways ${key.turned} taps ${b.taps} swipes ${b.swipes}")
            println("tap squares: " + b.tapCells.withIndex().filter { it.value > 0 }
                .joinToString { "(${it.index % HeatGrid.COLUMNS},${it.index / HeatGrid.COLUMNS})=${it.value}" })
        }
        exitProcess(0)
    }
}
