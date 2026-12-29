package io.github.stephenjoy98.pulse.ui

import android.content.Context
import android.os.Build
import io.github.stephenjoy98.pulse.BuildConfig
import io.github.stephenjoy98.pulse.Connection
import io.github.stephenjoy98.pulse.basic.Basic
import io.github.stephenjoy98.pulse.touch.TouchReader
import java.util.Locale

/** Shevery, then Shizuku: whichever is installed is opened from the first step. */
val SERVERS = listOf("com.hamondev.shevery", "moe.shizuku.privileged.api")

/** What's needed to find out why something doesn't work on a phone. No places and no app names. */
fun report(context: Context, state: Connection.State): String = buildString {
    appendLine("Pulse ${BuildConfig.VERSION_NAME}")
    appendLine("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    val installed = SERVERS.mapNotNull { p -> runCatching { "$p ${context.packageManager.getPackageInfo(p, 0).versionName}" }.getOrNull() }
    appendLine("Server: ${installed.joinToString().ifEmpty { "none installed" }}; ${Connection.serverInfo()}")
    appendLine("Step: ${state.step}; error: ${state.error ?: "none"}")
    state.startLog?.let { appendLine("Shevery's log of the start:\n$it") }
    appendLine(Basic.report())
    val s = state.status ?: return@buildString
    fun int(key: String) = s.getInt(key)
    appendLine("Reader: uid ${int(TouchReader.UID)}, running ${s.getBoolean(TouchReader.RUNNING)}, ${int(TouchReader.WAITING)} totals waiting")
    s.getStringArray(TouchReader.SCREENS)?.forEach { appendLine("Screen: $it") }
    appendLine("Taps ${int(TouchReader.TAPS)}, long presses ${int(TouchReader.LONG_PRESSES)}, swipes ${int(TouchReader.SWIPES)}, most fingers ${int(TouchReader.MOST_FINGERS)}")
    appendLine(String.format(Locale.ROOT, "Travelled %.2f m, finger down %d ms, %d position reports",
        s.getDouble(TouchReader.METRES), s.getLong(TouchReader.HELD_MS), s.getLong(TouchReader.REPORTS)))
    appendLine("Left out: lock screen ${int(TouchReader.LOCKED_OUT)}, passwords ${int(TouchReader.PASSWORDS_OUT)}")
    appendLine("Android didn't say: locked ${int(TouchReader.LOCK_UNKNOWN)}, password ${int(TouchReader.PASSWORD_UNKNOWN)}, app ${int(TouchReader.APP_UNKNOWN)}")
    val lookups = int(TouchReader.LOOKUPS)
    if (lookups > 0) appendLine("Password lookups: $lookups, ${s.getLong(TouchReader.LOOKUP_MS) / lookups} ms each")
    appendLine("Letters ${int(TouchReader.LETTERS)}, keyboard asked ${int(TouchReader.KEY_READS)} times in ${s.getLong(TouchReader.KEY_READ_MS)} ms, no letters told ${int(TouchReader.KEYS_SILENT)} times")
    appendLine("Charger: ${if (s.containsKey(TouchReader.CHARGER)) (if (s.getBoolean(TouchReader.CHARGER)) "on" else "off") else "not known"}; battery ${if (s.containsKey(TouchReader.BATTERY)) "${int(TouchReader.BATTERY)}%" else "not known"}")
    appendLine("Queue overflows ${int(TouchReader.OVERFLOWS)}")
}
