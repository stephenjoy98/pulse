package io.github.stephenjoy98.pulse.touch

import android.annotation.SuppressLint
import android.content.ComponentName
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd

/**
 * What was going on when a finger touched. Null means Android didn't say.
 *
 * @param rotation Surface.ROTATION_*: which way the picture was turned
 * @param field which text box a keyboard is open for, only to notice when it changes; null if none is open
 * @param password a password or PIN box was open; not looked up for touches above the keyboard
 */
class Scene(val locked: Boolean?, val app: String?, val rotation: Int, val password: Boolean?, val field: String? = null)

/**
 * Looks up the [Scene] from inside the reader's process.
 *
 * That process isn't a normal app's, and on Android 17 some of Android's managers can't be made there (KeyguardManager
 * throws "ApplicationSharedMemory not initialized": only processes Android starts itself get that memory). So this asks
 * the system services directly, with the calls the managers pass on. They're hidden from apps but open to processes
 * started from the shell. Everything is looked up on first use: an exception while the reader is being made would end
 * the process without the app hearing of it.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
class Surroundings {
    private val windows = Service("window", "android.view.IWindowManager")
    private val activities =
        if (Build.VERSION.SDK_INT >= 29) Service("activity_task", "android.app.IActivityTaskManager")
        else Service("activity", "android.app.IActivityManager")

    /** How many password lookups there were and how long they took, for the report. */
    var lookups = 0
        private set
    var lookupMs = 0L
        private set

    /** The scene now. [keyboardArea]: the touch is low enough to be on a keyboard. */
    fun look(keyboardArea: Boolean): Scene {
        val locked = runCatching { windows.call("isKeyguardLocked") as Boolean }.getOrNull()
        // Together, so the box and whether it's for a password are of the same moment.
        val (password, field) = if (locked == false && keyboardArea) runCatching { textBox() }.getOrDefault(null to null) else false to null
        return Scene(
            locked,
            if (locked == false) runCatching { appInFront() }.getOrNull() else null,
            runCatching { windows.call("getDefaultDisplayRotation") as Int }.getOrDefault(0),
            password, field,
        )
    }

    private fun appInFront(): String? {
        val task = activities.call(if (Build.VERSION.SDK_INT >= 31) "getFocusedRootTaskInfo" else "getFocusedStackInfo") ?: return null
        return (task.javaClass.getField("topActivity").get(task) as ComponentName?)?.packageName
    }

    /** Whether a password box is open, and which box a keyboard is open for. */
    private fun textBox(): Pair<Boolean?, String?> {
        val from = SystemClock.elapsedRealtime()
        // The service's short form is enough from Android 14; before, only the whole dump names the box.
        var dump = dump("input_method", "--dump-priority", "CRITICAL")
        val open = PasswordBox.isOpen(dump) ?: run { dump = dump("input_method"); PasswordBox.isOpen(dump) }
        lookups++
        lookupMs += SystemClock.elapsedRealtime() - from
        return open to PasswordBox.field(dump)
    }

    /** Whether the phone is on a charger of any kind, null if Android doesn't say. */
    fun charger(): Boolean? = Power.isOn(dump("battery"))

    /** What `dumpsys [service] [args]` prints, without starting a process for it. */
    private fun dump(service: String, vararg args: String): String {
        val (read, write) = ParcelFileDescriptor.createPipe()
        read.use {
            write.use { getService(service).dumpAsync(it.fileDescriptor, args) }
            val text = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            val wait = arrayOf(StructPollfd().apply { fd = read.fileDescriptor; events = OsConstants.POLLIN.toShort() })
            val end = SystemClock.elapsedRealtime() + DUMP_TIMEOUT_MS
            while (true) {
                val left = end - SystemClock.elapsedRealtime()
                check(left > 0 && Os.poll(wait, left.toInt()) > 0) { "$service didn't answer" }
                val n = Os.read(read.fileDescriptor, buffer, 0, buffer.size)
                if (n <= 0) return text.toString()
                text.write(buffer, 0, n)
            }
        }
    }

    /** One of Android's services by its hidden interface; found again after a failure. */
    private class Service(private val name: String, private val type: String) {
        private var proxy: Any? = null

        fun call(method: String): Any? {
            val p = proxy ?: Class.forName("$type\$Stub").getMethod("asInterface", IBinder::class.java)
                .invoke(null, getService(name))!!.also { proxy = it }
            return try {
                Class.forName(type).getMethod(method).invoke(p)
            } catch (e: Exception) {
                proxy = null
                throw e
            }
        }
    }

    private companion object {
        const val DUMP_TIMEOUT_MS = 1500L

        fun getService(name: String): IBinder =
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as IBinder
    }
}
