package io.github.stephenjoy98.pulse.touch

import android.os.Bundle
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * The part of Pulse that runs outside the app, in a process Shevery or Shizuku starts with ADB's rights (the shell
 * user). It isn't an Android service and isn't in the manifest: the class is created by name. It goes on when the app
 * is closed, until it's stopped, Pulse is updated or Shevery stops.
 */
@Keep
class TouchService : ITouchReader.Stub() {
    private val surroundings = Surroundings()
    private val reader = TouchReader(surroundings::look, surroundings::power, KeyboardWindow()::read)

    override fun destroy() {
        reader.stop()
        exitProcess(0)
    }

    override fun start(widthPx: Int, heightPx: Int, density: Float, dpi: Float): String? =
        reader.start(widthPx, heightPx, density, dpi)

    override fun stop() = reader.stop()

    override fun status(): Bundle = reader.status().apply {
        putInt(TouchReader.LOOKUPS, surroundings.lookups)
        putLong(TouchReader.LOOKUP_MS, surroundings.lookupMs)
    }

    override fun take(): ByteArray? = reader.take()

    override fun taken(id: Long) {
        reader.taken(id)
    }

    override fun letters(count: Boolean, leaveOut: Array<String>) = reader.letters(count, leaveOut.toSet())

    /** What "Allow usage access" does in Android's settings, asked for by a tap in Pulse. */
    override fun allowUsageAccess(packageName: String) {
        run("cmd", "appops", "set", packageName, "GET_USAGE_STATS", "allow")
    }

    /** What switching it on in Android's accessibility settings does, asked for by a tap in Pulse. */
    override fun allowAccessibility(component: String) {
        val on = run("settings", "get", "secure", ENABLED).trim()
        // If that isn't a list of services, writing it back would switch off other people's screen readers.
        check(on.isEmpty() || on == "null" || on.split(':').all { '/' in it && ' ' !in it }) { "Android didn't list its accessibility services: ${on.take(200)}" }
        run("settings", "put", "secure", ENABLED, AccessibilityList.with(on, component))
        run("settings", "put", "secure", "accessibility_enabled", "1")
    }

    private fun run(vararg command: String): String =
        ProcessBuilder(*command).redirectErrorStream(true).start().run { inputStream.readBytes().decodeToString().also { waitFor() } }

    private companion object {
        const val ENABLED = "enabled_accessibility_services"
    }
}
