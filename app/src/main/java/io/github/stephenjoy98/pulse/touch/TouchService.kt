package io.github.stephenjoy98.pulse.touch

import android.app.KeyguardManager
import android.content.Context
import android.os.Bundle
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * The part of Pulse that runs outside the app, in a process Shevery or Shizuku starts with ADB's rights (the shell
 * user). It isn't an Android service and isn't in the manifest: the class is created by name. It goes on when the app
 * is closed, until it's stopped, Pulse is updated or Shevery stops.
 */
@Keep
class TouchService(context: Context) : ITouchReader.Stub() {
    // Looked up on first use, never while the object is made: an exception in here would end the process before the app
    // hears from it, and Shevery doesn't report that. The context isn't a normal app's, so such lookups can fail.
    private val keyguard by lazy { runCatching { context.getSystemService(KeyguardManager::class.java) }.getOrNull() }
    private val reader = TouchReader { runCatching { keyguard?.isKeyguardLocked }.getOrNull() }

    override fun destroy() {
        reader.stop()
        exitProcess(0)
    }

    override fun start(widthPx: Int, heightPx: Int, density: Float, dpi: Float): String? =
        reader.start(widthPx, heightPx, density, dpi)

    override fun stop() = reader.stop()

    override fun snapshot(): Bundle = reader.snapshot()
}
