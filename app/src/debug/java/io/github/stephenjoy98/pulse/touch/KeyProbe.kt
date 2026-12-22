package io.github.stephenjoy98.pulse.touch

import kotlin.system.exitProcess

/** Prints the keys of the keyboard that's open, for the emulator test. Run with app_process as the shell. */
object KeyProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        @Suppress("DEPRECATION") android.os.Looper.prepareMainLooper()
        val window = KeyboardWindow()
        repeat(3) { i ->
            val from = System.nanoTime()
            val keys = runCatching { window.read() }.onFailure { it.printStackTrace(System.out) }.getOrNull()
            println("read $i: ${keys?.size} keys in ${(System.nanoTime() - from) / 1_000_000} ms")
            if (i == 0) keys?.forEach { println("  [${it.label}] ${it.left},${it.top} ${it.right},${it.bottom}") }
        }
        exitProcess(0)
    }
}
