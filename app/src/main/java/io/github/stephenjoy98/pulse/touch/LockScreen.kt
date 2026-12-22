package io.github.stephenjoy98.pulse.touch

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.os.IBinder

/**
 * Tells the reader's process whether the lock screen is up.
 *
 * That process isn't a normal app's, and on Android 17 making a [KeyguardManager] there throws
 * "ApplicationSharedMemory not initialized" (only processes Android starts itself get that memory). So this asks the
 * window service directly, the same question KeyguardManager passes on, and uses KeyguardManager only if that fails.
 * Nothing is looked up while the object is made: an exception then would end the process without the app hearing of it.
 */
class LockScreen(private val context: Context) {
    private var windowManager: Any? = null

    /** Whether the lock screen is up, or null when neither way can tell. */
    fun isUp(): Boolean? =
        runCatching { askWindowService() }.getOrNull()
            ?: runCatching { context.getSystemService(KeyguardManager::class.java).isKeyguardLocked }.getOrNull()

    // Hidden classes, open to processes started from the shell.
    @SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun askWindowService(): Boolean {
        val wm = windowManager ?: run {
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "window")
            Class.forName("android.view.IWindowManager\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        }.also { windowManager = it }
        return try {
            Class.forName("android.view.IWindowManager").getMethod("isKeyguardLocked").invoke(wm) as Boolean
        } catch (e: Exception) {
            windowManager = null // looked up again next time
            throw e
        }
    }
}
