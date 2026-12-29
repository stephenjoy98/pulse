package io.github.stephenjoy98.pulse.basic

import io.github.stephenjoy98.pulse.touch.AccessibilityList
import io.github.stephenjoy98.pulse.touch.GestureKind
import io.github.stephenjoy98.pulse.touch.HeatGrid
import org.junit.Assert.assertEquals
import org.junit.Test

class BasicCounterTest {
    private val counted = mutableListOf<Pair<GestureKind, Int>>()
    private val counter = BasicCounter { _, gesture, cell -> counted += gesture to cell }
    private val scene = BasicScene("a", turned = false, mayPlace = true)

    @Test fun aTouchNobodySaysAnythingAboutIsATapWithoutAPlace() {
        counter.touched(1000, scene)
        counter.settle(2000)
        assertEquals("still open", 0, counted.size)
        counter.settle(6000)
        assertEquals(listOf(GestureKind.TAP to -1), counted)
    }

    @Test fun whatIsToldLateBelongsToTheTouchBeforeIt() {
        counter.touched(1000, scene)
        counter.touched(1150, scene)
        counter.told(1100, Told.PRESSED, "a", 7)
        counter.told(1250, Told.PRESSED, "a", 9)
        counter.settle(1300, all = true)
        assertEquals(listOf(GestureKind.TAP to 7, GestureKind.TAP to 9), counted)
    }

    @Test fun aButtonThatScrollsIsStillPressed() {
        counter.touched(1000, scene)
        counter.told(1080, Told.SCROLLED, "a", 5)
        counter.told(1090, Told.PRESSED, "a", 7)
        counter.told(1120, Told.SCROLLED, "a", 5)
        counter.settle(9000)
        assertEquals(listOf(GestureKind.TAP to 7), counted)
    }

    @Test fun heldAndScrolled() {
        counter.touched(1000, scene)
        counter.told(1500, Told.HELD, "a", 3)
        counter.told(1600, Told.PRESSED, "a", 4)
        counter.touched(2000, scene)
        counter.told(2050, Told.SCROLLED, "a", 5)
        counter.settle(9000)
        assertEquals(listOf(GestureKind.LONG_PRESS to 3, GestureKind.SWIPE to 5), counted)
    }

    @Test fun whatMovesWithoutAFingerIsLeftOut() {
        counter.told(500, Told.PRESSED, "a", 1)
        counter.touched(1000, scene)
        counter.told(1100, Told.SCROLLED, "another app", 5)
        counter.told(1000 + BasicCounter.WAIT_MS + 1, Told.SCROLLED, "a", 5)
        counter.settle(9000)
        assertEquals(listOf(GestureKind.TAP to -1), counted)
    }

    @Test fun noPlaceWhereAPasswordMayHaveBeenTyped() {
        counter.touched(1000, scene.copy(mayPlace = false))
        counter.told(1100, Told.PRESSED, "a", 5)
        counter.settle(9000)
        assertEquals(listOf(GestureKind.TAP to -1), counted)
    }

    @Test fun squaresOfThePictureAsItIsShown() {
        assertEquals(0, HeatGrid.cellOnScreen(0f, 0f, 1080, 2400))
        assertEquals(HeatGrid.CELLS - 1, HeatGrid.cellOnScreen(1080f, 2400f, 1080, 2400))
        // Sideways, and drawn sideways again, it has to be where it was: near the left, close to the bottom.
        val cell = HeatGrid.cellOnScreen(100f, 1000f, 2400, 1080)
        val shown = HeatGrid.sideways(FloatArray(HeatGrid.CELLS).also { it[cell] = 1f }).indexOfFirst { it == 1f }
        assertEquals((100f / 2400 * HeatGrid.ROWS).toInt(), shown % HeatGrid.ROWS)
        assertEquals((1000f / 1080 * HeatGrid.COLUMNS).toInt(), shown / HeatGrid.ROWS)
    }

    @Test fun otherAccessibilityServicesStay() {
        val pulse = "io.p/io.p.basic.S"
        assertEquals(pulse, AccessibilityList.with("null", pulse))
        assertEquals(pulse, AccessibilityList.with("", pulse))
        assertEquals("x.y/x.y.Reader:$pulse", AccessibilityList.with("x.y/x.y.Reader\n", pulse))
        assertEquals("$pulse:x.y/.R", AccessibilityList.with("$pulse:x.y/.R", pulse))
        assertEquals("io.p/.basic.S", AccessibilityList.with("io.p/.basic.S", pulse))
    }
}
