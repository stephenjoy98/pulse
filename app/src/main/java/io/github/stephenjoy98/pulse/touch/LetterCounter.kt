package io.github.stephenjoy98.pulse.touch

import java.util.concurrent.ConcurrentLinkedQueue

/** A key on the screen and what the keyboard calls it. */
data class Key(val label: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** The letter this key types, small, or null for any other key. */
    val letter: String? get() = label.trim().takeIf { it.isNotEmpty() && it.codePointCount(0, it.length) == 1 && Character.isLetter(it.codePointAt(0)) }?.lowercase()

    fun has(x: Int, y: Int) = x in left until right && y in top until bottom
    val area get() = (right - left).toLong() * (bottom - top)
}

/** What a keyboard shows at one time: its letters, or its digits, or its emoji. */
class KeyPage(all: List<Key>) {
    private val keys: List<Key>

    init {
        // A suggested word can also be one letter ("I", "a"). Suggestions are much wider than keys, and come and go.
        val widths = all.filter { it.letter != null }.map { it.right - it.left }.sorted()
        val widest = if (widths.isEmpty()) 0 else widths[widths.size / 2] * 2
        keys = all.map { if (it.letter != null && it.right - it.left > widest) it.copy(label = "") else it }
    }

    /** Its letters and their places, the same whether they're shown as capitals or not. */
    val letters: Map<String, List<Int>> = keys.mapNotNull { k -> k.letter?.let { it to listOf(k.left, k.top, k.right, k.bottom) } }.toMap()

    /** A few single letters can also be symbols (µ, π); a page of letters has more. */
    val hasLetters get() = letters.size >= 10

    /** The key at a point. Rows and the keyboard itself can have names too, so the smallest one counts. */
    fun at(x: Int, y: Int): Key? = keys.filter { it.has(x, y) }.minByOrNull { it.area }
}

/** A press on the screen while a keyboard was open. [field]: which text box it was for, only to notice when it changes. */
class Press(val x: Int, val y: Int, val tap: Boolean, val field: String)

/**
 * Finds out which letters were pressed. The keyboard is only asked for its keys when they may have changed: for another
 * text box, or after a key that isn't a letter, like "?123". Such a key that turns out to change nothing (space, comma)
 * is remembered, so ordinary typing hardly asks at all.
 *
 * When in doubt a press isn't counted. Presses are held for as long as it takes to look at them, never longer.
 *
 * Not thread-safe except for [put]: call [next] from one thread, once for each [put].
 *
 * @param read asks the keyboard for its keys; null if it doesn't tell
 * @param add adds one to a letter
 */
class LetterCounter(private val now: () -> Long, private val read: () -> List<Key>?, private val add: (String) -> Unit) {
    private val waiting = ConcurrentLinkedQueue<Press>()
    private var page: KeyPage? = null
    private var field = ""
    private var readAt = 0L
    /** A key pressed since the page was read that may have changed it. */
    private var doubt: Key? = null
    /** Keys that changed nothing, by the letters of the page they were on. */
    private val harmless = HashMap<Map<String, List<Int>>, HashSet<Key>>()
    /** Readings in a row without letters: a keyboard that doesn't tell isn't asked at every tap. */
    private var fruitless = 0
    private var notBefore = 0L

    /** How often the keyboard was asked, how long that took, and how often it told no letters, for the report. */
    @Volatile var reads = 0; private set
    @Volatile var readMs = 0L; private set
    @Volatile var silent = 0; private set

    fun put(press: Press) { waiting.add(press) }

    fun next() {
        val press = waiting.poll() ?: return
        val known = page?.takeIf { doubt == null && field == press.field && now() - readAt < KEEP_MS }
        val current = known ?: ask(press.field) ?: return
        val key = current.at(press.x, press.y) ?: return
        val letter = key.letter?.takeIf { current.hasLetters }
        if (letter == null) {
            if (key !in harmless[current.letters].orEmpty()) doubt = key
            return
        }
        // Read just now, but another key was pressed meanwhile that may have changed the page: then this press was
        // perhaps on the page before.
        if (known == null && waiting.any { later -> current.at(later.x, later.y).let { it == null || it.letter == null } }) return
        if (known == null) learn(current)
        if (press.tap) add(letter)
    }

    private var before: KeyPage? = null
    private var pressed: Key? = null

    private fun ask(forField: String): KeyPage? {
        val from = now()
        if (from < notBefore) return null
        before = page.takeIf { field == forField }
        pressed = doubt
        val keys = runCatching(read).getOrNull()
        val next = keys?.let(::KeyPage)
        reads++
        readAt = now()
        readMs += readAt - from
        if (next?.hasLetters == true) fruitless = 0 else {
            silent++
            if (++fruitless >= MOST_FRUITLESS) { notBefore = readAt + PAUSE_MS; fruitless = 0 }
        }
        page = next
        field = forField
        doubt = null
        return next
    }

    /** The key pressed before [current] was read left the letters as they were. */
    private fun learn(current: KeyPage) {
        val key = pressed ?: return
        if (before?.letters == current.letters) harmless.getOrPut(current.letters) { HashSet() }.add(key)
        pressed = null
    }

    private companion object {
        /** A keyboard can also change by itself, or from its settings. */
        const val KEEP_MS = 600_000L
        const val MOST_FRUITLESS = 6
        const val PAUSE_MS = 60_000L
    }
}
