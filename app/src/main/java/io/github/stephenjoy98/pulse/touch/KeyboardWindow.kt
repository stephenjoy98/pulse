package io.github.stephenjoy98.pulse.touch

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.UiAutomation
import android.graphics.Rect
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

/**
 * Asks the keyboard on the screen what its keys are called and where they are, as a screen reader would. Only the
 * keyboard's own window is looked at, never the app's behind it.
 *
 * It uses the connection meant for UI tests, which the shell may open; the constructor and connect() are hidden from
 * apps. It's open only while reading, and leaves the person's own accessibility services running.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi")
class KeyboardWindow {
    private val looper: Looper by lazy {
        keepGoing()
        HandlerThread(THREAD).apply { start() }.looper
    }

    /** Set when Android's side of this failed, which it would again; letters then aren't counted, everything else is. */
    @Volatile private var broken = false

    /** An error on a thread of the connection would end the whole process, and counting touches with it. */
    private fun keepGoing() {
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            if (thread.name == THREAD || thread.name == "UiAutomation") {
                broken = true
                Log.w("Pulse", "Can't read the keyboard's keys", e)
            } else usual?.uncaughtException(thread, e)
        }
    }

    /** The keys in screen coordinates as the picture is turned now; null if no keyboard is open or it doesn't say. */
    fun read(): List<Key>? {
        if (broken) return null
        val looper = looper
        val connection = Class.forName("android.app.UiAutomationConnection").getDeclaredConstructor().newInstance()
        val automation = UiAutomation::class.java.getDeclaredConstructor(Looper::class.java, Class.forName("android.app.IUiAutomationConnection"))
            .apply { isAccessible = true }.newInstance(looper, connection)
        UiAutomation::class.java.getDeclaredMethod("connect", Int::class.javaPrimitiveType).apply { isAccessible = true }
            .invoke(automation, UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        try {
            automation.serviceInfo = automation.serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS }
            // Android only starts to keep the list of windows once someone asks for it.
            val end = SystemClock.elapsedRealtime() + WAIT_MS
            while (true) {
                val root = automation.windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.root
                if (root != null) return ArrayList<Key>().also { collect(root, it, 0) }
                if (SystemClock.elapsedRealtime() > end) return null
                Thread.sleep(20)
            }
        } finally {
            UiAutomation::class.java.getDeclaredMethod("disconnect").apply { isAccessible = true }.invoke(automation)
        }
    }

    private fun collect(node: AccessibilityNodeInfo, into: MutableList<Key>, depth: Int) {
        if (depth > MAX_DEPTH || into.size > MAX_KEYS) return
        val label = (node.contentDescription ?: node.text)?.toString()
        if (label != null && node.isVisibleToUser) {
            val r = Rect().also(node::getBoundsInScreen)
            // The strip above the keys suggests words that tell what's being typed, so only single characters are kept, and
            // names like "Space". KeyPage drops those that are suggestions.
            into += Key(if (label.codePointCount(0, label.length) == 1 || Keys.of(label) != null) label else "", r.left, r.top, r.right, r.bottom)
        }
        for (i in 0 until node.childCount) node.getChild(i)?.let { collect(it, into, depth + 1) }
    }

    private companion object {
        const val THREAD = "keyboard"
        const val WAIT_MS = 1000L
        const val MAX_DEPTH = 30
        const val MAX_KEYS = 200
    }
}
