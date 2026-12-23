package io.github.stephenjoy98.pulse.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LetterCounterTest {
    private val space = Key("Space", 200, 300, 700, 400)
    private val symbols = Key("Symbol keyboard", 0, 300, 100, 400)
    private fun row(labels: String, top: Int) = labels.mapIndexed { i, c -> Key("$c", i * 100, top, i * 100 + 100, top + 100) }
    private val frame = Key("Keyboard", 0, 0, 1000, 400)
    private val letters = row("qwertyuiop", 0) + row("asdfghjkl", 100) + row("zxcvbnm", 200) + space + symbols + frame
    private val digits = row("1234567890", 0) + row("@#\$_&-+()", 100) + space + Key("Letter keyboard", 0, 300, 100, 400) + frame

    private var shown: List<Key>? = letters
    private var time = 0L
    private var asked = 0
    private val counted = HashMap<String, Int>()
    private var whileReading: (() -> Unit)? = null
    private val counter: LetterCounter = LetterCounter({ time }, { asked++; whileReading?.also { whileReading = null }?.invoke(); shown }, { counted.merge(it, 1, Int::plus) })

    private fun press(x: Int, y: Int, tap: Boolean = true, field: String = "a") { counter.put(Press(x, y, tap, field)); counter.next() }
    private fun type(text: String) = text.forEach { c ->
        val key = letters.first { it.label == if (c == ' ') "Space" else "$c" }
        press(key.left + 50, key.top + 50)
    }

    @Test
    fun countsLettersAndAsksOnce() {
        type("hello")
        assertEquals(mapOf("h" to 1, "e" to 1, "l" to 2, "o" to 1), counted)
        assertEquals(1, asked)
    }

    @Test
    fun learnsThatSpaceChangesNothing() {
        type("a b c d e")
        assertEquals(mapOf("a" to 1, "b" to 1, "c" to 1, "d" to 1, "e" to 1, "space" to 4), counted)
        assertEquals("once at first, once after the first space", 2, asked)
    }

    @Test
    fun capitalsAreTheSameLetters() {
        type("a")
        shown = letters.map { if (it.letter != null) it.copy(label = it.label.uppercase()) else it }
        press(250, 350); type("a")
        assertEquals(mapOf("a" to 2, "space" to 1), counted)
        assertEquals("É".lowercase(), Key("É", 0, 0, 1, 1).letter)
        assertNull(Key("ab", 0, 0, 1, 1).letter); assertNull(Key("1", 0, 0, 1, 1).letter); assertNull(Key("", 0, 0, 1, 1).letter)
    }

    /** The same places are letters on one page and digits on the other. */
    @Test
    fun digitsAreNotLetters() {
        type("q")
        press(50, 350); shown = digits
        press(50, 50); press(150, 50)
        press(50, 350); shown = letters
        type("w")
        assertEquals(mapOf("q" to 1, "w" to 1, "1" to 1, "2" to 1), counted)
        // And "?123" was never taken for harmless.
        press(50, 350); shown = digits
        press(50, 50)
        assertEquals(mapOf("q" to 1, "w" to 1, "1" to 2, "2" to 1), counted)
    }

    /** A keyboard can go back to its letters by itself after a space, or stay. */
    @Test
    fun spaceAmongDigitsIsNeverHarmless() {
        shown = digits
        press(50, 50); press(250, 350); press(50, 50); press(250, 350); shown = letters
        press(50, 50)
        assertEquals(mapOf("1" to 2, "space" to 2, "q" to 1), counted)
    }

    @Test
    fun aRowOfDigitsAboveTheLettersCounts() {
        val down = letters.map { it.copy(top = it.top + 100, bottom = it.bottom + 100) }
        shown = down + row("1234567890", 0)
        press(50, 50); press(950, 50); press(50, 150)
        assertEquals(mapOf("1" to 1, "0" to 1, "q" to 1), counted)
        assertEquals(1, asked)
    }

    /** Where PINs, codes and card numbers are typed. */
    @Test
    fun aNumberPadIsLeftOut() {
        shown = row("123", 0) + row("456", 100) + row("789", 200) + Key("0", 100, 300, 200, 400) + Key("Delete", 300, 0, 400, 100) + Key("Done", 300, 300, 400, 400)
        press(50, 50); press(150, 350); press(350, 50); press(350, 350)
        assertEquals(emptyMap<String, Int>(), counted)
    }

    @Test
    fun otherKeysAsGboardCallsThem() {
        shown = letters + listOf(Key("Shift", 0, 200, 0, 300), Key("Delete", 900, 200, 1000, 300), Key(",", 100, 300, 200, 400), Key("Period", 700, 300, 800, 400), Key("Search", 800, 300, 1000, 400))
        press(950, 250); press(150, 350); press(750, 350); press(850, 350)
        assertEquals(mapOf("backspace" to 1, "," to 1, "." to 1, "enter" to 1), counted)
        for ((name, key) in mapOf("Shift enabled" to "shift", "SPACE" to "space", "Done" to "enter", "Symbol keyboard" to null, "Emoji button" to null, "!" to null)) assertEquals(name, key, Keys.of(name))
    }

    /** As Gboard on Android 17 has them: a second Q and a small 1 inside the Q, and an empty text inside the space bar. */
    @Test
    fun whatsInsideAKeyBelongsToIt() {
        val hints = "1234567890".mapIndexed { i, c -> Key("$c", i * 100 + 80, 0, i * 100 + 98, 30) }
        shown = letters + letters.filter { it.letter != null }.map { it.copy(left = it.left + 7, right = it.right - 7, bottom = it.bottom - 20) } +
            hints + Key("", 207, 300, 693, 380)
        press(50, 50); press(90, 10); press(250, 350); press(990, 10)
        assertEquals(mapOf("q" to 2, "space" to 1, "p" to 1), counted)
        assertEquals(listOf(0, 0, 100, 100), KeyPage(shown!!).letters["q"])
    }

    /** The strip above the keys also suggests words like "done" and "space". */
    @Test
    fun aSuggestedWordIsNoKey() {
        shown = letters + Key("done", 0, -100, 330, 0) + Key("Space", 330, -100, 660, 0) + Key("7", 660, -100, 1000, 0)
        press(100, -50); press(400, -50); press(800, -50); type("a")
        assertEquals(mapOf("a" to 1), counted)
    }

    /** "1" and then back to the letters, both before the keyboard answered: it must not become a Q. */
    @Test
    fun aPageLeftMeanwhileIsNotGuessed() {
        type("a")
        press(50, 350); shown = digits
        whileReading = { counter.put(Press(50, 350, true, "a")); shown = letters }
        press(50, 50); counter.next()
        type("s")
        assertEquals(mapOf("a" to 1, "s" to 1), counted)
    }

    /** The keyboard changed while it was read, so its lower rows, and with them "?123", are missing. */
    @Test
    fun halfAPageIsNotTrustedForLong() {
        shown = row("qwertyuiop", 0) + row("asdfghjkl", 100)
        type("a"); press(50, 350); shown = digits
        press(50, 50)
        assertEquals(mapOf("a" to 1, "1" to 1), counted)
    }

    @Test
    fun aSuggestedLetterIsNoKey() {
        shown = letters + Key("i", 0, -100, 330, 0) + Key("", 330, -100, 660, 0)
        type("i"); press(100, -50); type("i"); press(400, -50)
        assertEquals(mapOf("i" to 2), counted)
        assertEquals(listOf(700, 0, 800, 100), KeyPage(shown!!).letters["i"])
    }

    @Test
    fun onlyTapsCount() {
        press(50, 50, tap = false)
        press(5000, 50)
        assertEquals(emptyMap<String, Int>(), counted)
    }

    @Test
    fun asksAgainForAnotherBoxOrLater() {
        type("a"); press(50, 150, field = "b")
        assertEquals(2, asked)
        time += 600_001; press(50, 150, field = "b")
        assertEquals(3, asked)
        assertEquals(mapOf("a" to 3), counted)
    }

    @Test
    fun aSilentKeyboardIsLeftInPeace() {
        shown = null
        repeat(100) { press(50, 50) }
        assertEquals(6, asked)
        shown = letters; time += 60_001; type("q")
        assertEquals(mapOf("q" to 1), counted)
        // The same for one that only has a name.
        shown = listOf(frame); press(50, 350)
        repeat(100) { press(50, 50) }
        assertEquals(13, asked)
    }
}
