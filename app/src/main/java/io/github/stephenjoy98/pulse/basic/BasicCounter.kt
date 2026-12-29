package io.github.stephenjoy98.pulse.basic

import io.github.stephenjoy98.pulse.touch.GestureKind

/** What an app told about a touch: that something was pressed, held, or scrolled. */
enum class Told(val gesture: GestureKind) { PRESSED(GestureKind.TAP), HELD(GestureKind.LONG_PRESS), SCROLLED(GestureKind.SWIPE) }

/** What was going on when a finger landed. [mayPlace]: false when it could have been typing a password. */
data class BasicScene(val app: String, val turned: Boolean, val mayPlace: Boolean)

/**
 * Puts together what Basic mode gets to know in two halves: Android says *that* a finger landed, but not where; the app
 * then tells what was pressed, held or scrolled, if it tells anything. Without that a touch is a tap in an unknown place.
 *
 * What's told belongs to the last finger that landed before it, as these messages can arrive after the next touch.
 * All times are SystemClock.uptimeMillis, which both halves use. Plain Kotlin, unit-tested; call it from one thread.
 *
 * @param count gets each touch once it's settled; the square is -1 when it isn't known
 */
class BasicCounter(private val count: (BasicScene, GestureKind, cell: Int) -> Unit) {
    private class Open(val at: Long, val scene: BasicScene) {
        var told: Told? = null
        var cell = -1
    }

    private val open = ArrayDeque<Open>()

    fun touched(at: Long, scene: BasicScene) {
        settle(at)
        open += Open(at, scene)
    }

    /** Whether [told] at [at] says anything new, so where it was is worth looking up. */
    fun wants(at: Long, told: Told, app: String?): Boolean = find(at, told, app) != null

    fun told(at: Long, told: Told, app: String?, cell: Int) {
        val touch = find(at, told, app) ?: return
        touch.told = told
        touch.cell = if (touch.scene.mayPlace) cell else -1
    }

    private fun find(at: Long, told: Told, app: String?): Open? {
        val touch = open.lastOrNull { it.at <= at } ?: return null
        if (at - touch.at > WAIT_MS) return null
        // Pages also scroll without a finger; at least it has to be the app that was touched.
        if (told == Told.SCROLLED && app != touch.scene.app) return null
        // A button that scrolls the page was still pressed, and one that was held may be told as pressed as well.
        val before = touch.told ?: return touch
        return touch.takeIf { before == Told.SCROLLED && told != Told.SCROLLED || before == Told.PRESSED && told == Told.HELD }
    }

    /** Counts the touches nothing more will be told about; [all] of them when Basic mode stops. */
    fun settle(now: Long, all: Boolean = false) {
        while (open.isNotEmpty() && (all || now - open.first().at > WAIT_MS + LATE_MS)) {
            val t = open.removeFirst()
            count(t.scene, (t.told ?: Told.PRESSED).gesture, t.cell)
        }
    }

    companion object {
        /** How long after it landed a finger can still press, hold or scroll something. */
        const val WAIT_MS = 3000L
        /** How late a message may arrive. */
        const val LATE_MS = 1000L
    }
}
