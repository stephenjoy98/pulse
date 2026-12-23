package io.github.stephenjoy98.pulse.touch

import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue

/** A key on the screen and what the keyboard calls it. */
data class Key(val label: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** The letter this key types, small, or null for any other key. */
    val letter: String? get() = label.trim().takeIf { it.isNotEmpty() && it.codePointCount(0, it.length) == 1 && Character.isLetter(it.codePointAt(0)) }?.lowercase()

    /** The digit this key types, or null. */
    val digit: String? get() = label.trim().takeIf { it.length == 1 && it[0] in '0'..'9' }

    /** Whether it types a letter or a digit. */
    val types get() = letter != null || digit != null

    /** What a press of it is counted as: a letter, a digit or one of [Keys]; null for a key that isn't counted. */
    val counted: String? get() = letter ?: digit ?: Keys.of(label)

    fun has(x: Int, y: Int) = x in left until right && y in top until bottom

    /** Whether [part] is inside this key. */
    fun holds(part: Key) = part.area < area && part.left >= left && part.top >= top && part.right <= right && part.bottom <= bottom

    val area get() = (right - left).toLong() * (bottom - top)
}

/** The keys counted besides letters and digits, as they're stored, and what keyboards call them (Gboard's names first). */
object Keys {
    const val SPACE = "space"
    const val BACKSPACE = "backspace"
    const val SHIFT = "shift"
    const val ENTER = "enter"
    const val COMMA = ","
    const val FULL_STOP = "."

    private val NAMES = mapOf(
        SPACE to listOf("space", "space bar", "spacebar"),
        BACKSPACE to listOf("delete", "backspace"),
        SHIFT to listOf("shift", "shift enabled", "caps lock enabled", "caps lock"),
        // It's called after what it does in the box being typed in.
        ENTER to listOf("enter", "return", "new line", "done", "go", "next", "search", "send"),
        COMMA to listOf(",", "comma"),
        FULL_STOP to listOf(".", "period", "full stop"),
    ).flatMap { (key, names) -> names.map { it to key } }.toMap()

    /** The one a keyboard means by [label]; null for any other key. */
    fun of(label: String): String? = NAMES[label.trim().lowercase(Locale.ROOT)]
}

/** What a keyboard shows at one time: its letters, or its digits, or its emoji. */
class KeyPage(shown: List<Key>) {
    private val keys: List<Key>

    init {
        // Keys can have parts with names of their own: Gboard's Q has a small 1 in its corner, and its space bar an empty text.
        val named = shown.filter { it.counted != null }
        val all = shown.filter { part -> named.none { it.holds(part) } }
        // A suggested word can also be one letter ("I", "a") or digit. Suggestions are much wider than keys, and come and go.
        val widths = all.filter { it.types }.map { it.right - it.left }.sorted()
        val widest = if (widths.isEmpty()) 0 else widths[widths.size / 2] * 2
        val real = all.map { if (it.types && it.right - it.left > widest) it.copy(label = "") else it }
        // Only the ten in one row. On a number pad they're in a block, and what's typed there is often a PIN, a code or a card number.
        val digits = real.filter { it.digit != null }
        val row = digits.map { it.digit }.toSet().size == 10 && digits.map { it.top }.toSet().size == 1
        // Words like "done" are suggested too, in the strip above the keys.
        val top = real.filter { it.letter != null || row && it.digit != null }.minOfOrNull { it.top } ?: Int.MAX_VALUE
        keys = real.map { if (it.digit != null && !row || !it.types && it.counted != null && it.top < top) it.copy(label = "") else it }
    }

    /** Its letters and their places, the same whether they're shown as capitals or not. */
    val letters: Map<String, List<Int>> = keys.mapNotNull { k -> k.letter?.let { it to listOf(k.left, k.top, k.right, k.bottom) } }.toMap()

    /** A few single letters can also be symbols (µ, π); a page of letters has more. */
    val hasLetters get() = letters.size >= 10

    /** Whether its keys are counted: letters, or the page with the digits in a row. */
    val counts get() = hasLetters || keys.any { it.digit != null }

    /** The key at a point. Rows and the keyboard itself can have names too, so the smallest one counts. */
    fun at(x: Int, y: Int): Key? = keys.filter { it.has(x, y) }.minByOrNull { it.area }
}

/** A press on the screen while a keyboard was open. [field]: which text box it was for, only to notice when it changes. */
class Press(val x: Int, val y: Int, val tap: Boolean, val field: String)

/**
 * Finds out which letters and other [Key.counted] keys were pressed. The keyboard is only asked for its keys when they may have changed: for another
 * text box, or after a key that isn't a letter, like "?123". Such a key that turns out to change nothing (space, comma)
 * is remembered, so ordinary typing hardly asks at all.
 *
 * When in doubt a press isn't counted. Presses are held for as long as it takes to look at them, never longer.
 *
 * Not thread-safe except for [put]: call [next] from one thread, once for each [put].
 *
 * @param read asks the keyboard for its keys; null if it doesn't tell
 * @param add adds one to a key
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
        val key = current.at(press.x, press.y)
        if (key == null) {
            // Perhaps a key the keyboard didn't tell, as when it changed while it was being read: ask again next time.
            doubt = UNKNOWN
            return
        }
        // Letters and digits never change the page; any other key may. Space does on the page with the digits, but not always.
        val types = current.counts && key.types
        if (!types && !(current.hasLetters && key in harmless[current.letters].orEmpty())) doubt = key
        val counted = key.counted?.takeIf { current.counts } ?: return
        // Read just now, but another key was pressed meanwhile that may have changed the page: then this press was
        // perhaps on the page before.
        if (known == null && waiting.any { later -> current.at(later.x, later.y)?.types != true }) return
        if (known == null && types) learn(current)
        if (press.tap) add(counted)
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
        if (next?.counts == true) fruitless = 0 else {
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
        val key = pressed?.takeIf { it != UNKNOWN } ?: return
        if (current.hasLetters && before?.letters == current.letters) harmless.getOrPut(current.letters) { HashSet() }.add(key)
        pressed = null
    }

    private companion object {
        val UNKNOWN = Key("", 0, 0, 0, 0)
        /** A keyboard can also change by itself, or from its settings. */
        const val KEEP_MS = 600_000L
        const val MOST_FRUITLESS = 6
        const val PAUSE_MS = 60_000L
    }
}
