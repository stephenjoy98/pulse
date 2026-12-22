package io.github.stephenjoy98.pulse.touch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchTest {
    private val gestures = mutableListOf<Gesture>()
    private val squares = mutableListOf<IntArray>()
    private val paths = HashMap<Int, CellPath>()
    private val parser = TouchParser(TouchRange(0, 4095, 0, 4095), 1000, 2000, 20f, object : TouchParser.Listener {
        override fun onDown(finger: Int, x: Float, y: Float) { paths[finger] = CellPath(1000, 2000).apply { add(x, y) } }
        override fun onMove(finger: Int, x: Float, y: Float) = paths.getValue(finger).add(x, y)
        override fun onGesture(finger: Int, gesture: Gesture) { gestures += gesture; squares += paths.getValue(finger).cells(gesture.kind) }
    })

    private fun abs(code: Int, value: Int) = parser.event(TouchParser.EV_ABS, code, value, 0)
    private fun sync(time: Long) = parser.event(TouchParser.EV_SYN, TouchParser.SYN_REPORT, 0, time)
    private fun slot(n: Int) = abs(TouchParser.ABS_MT_SLOT, n)
    private fun id(n: Int) = abs(TouchParser.ABS_MT_TRACKING_ID, n)
    private fun at(x: Int, y: Int) { abs(TouchParser.ABS_MT_POSITION_X, x); abs(TouchParser.ABS_MT_POSITION_Y, y) }

    @Test fun tapIsScaledToTheScreen() {
        id(1); at(2048, 1024); sync(0); id(-1); sync(80)
        val g = gestures.single()
        assertEquals(GestureKind.TAP, g.kind)
        assertEquals(500f, g.x, 1f)
        assertEquals(500f, g.y, 1f)
        assertEquals(80L, g.durationMs)
    }

    @Test fun secondTapOnTheSameSpotHasNoCoordinates() {
        id(1); at(2048, 1024); sync(0); id(-1); sync(80)
        id(2); sync(200); id(-1); sync(260)
        assertEquals(2, gestures.size)
        assertEquals(gestures[0].x, gestures[1].x)
        assertEquals(squares[0].toList(), squares[1].toList())
        assertEquals(1, squares[1].size)
    }

    @Test fun holdingIsALongPress() {
        id(1); at(100, 100); sync(0); at(104, 100); sync(300); id(-1); sync(700)
        assertEquals(GestureKind.LONG_PRESS, gestures.single().kind)
        assertEquals(0f, gestures.single().distance)
        assertEquals(1, squares.single().size)
    }

    @Test fun swipeMeasuresThePathAndFillsTheSquaresBetween() {
        id(1); at(0, 0); sync(0); at(0, 2048); sync(20); at(0, 0); sync(40); id(-1); sync(50)
        val g = gestures.single()
        assertEquals(GestureKind.SWIPE, g.kind) // ends where it began, but it moved
        assertEquals(2000f, g.distance, 2f)
        assertTrue((0 until HeatGrid.ROWS / 2).all { it * HeatGrid.COLUMNS in squares.single() })
    }

    @Test fun twoFingersAreTwoTouches() {
        slot(0); id(1); at(100, 100); slot(1); id(2); at(3000, 3000); sync(0)
        assertEquals(2, parser.fingersDown)
        slot(0); id(-1); sync(50); slot(1); id(-1); sync(60)
        assertEquals(2, gestures.size)
    }

    @Test fun palmAndLostTouchesDontCount() {
        id(2); at(100, 100); sync(100); abs(TouchParser.ABS_MT_TOOL_TYPE, 2); sync(110); id(-1); sync(150)
        id(3); sync(200); parser.event(TouchParser.EV_SYN, TouchParser.SYN_DROPPED, 0, 210); id(-1); sync(220)
        assertEquals(0, gestures.size)
        assertEquals(1, parser.overflows)
        id(4); abs(TouchParser.ABS_MT_TOOL_TYPE, 0); sync(300); id(-1); sync(350)
        assertEquals(1, gestures.size)
    }

    @Test fun findsTouchscreensOnly() {
        val listing = """
            |add device 1: /dev/input/event2
            |  name:     "gpio-keys"
            |  events:
            |    KEY (0001): 0072  0073  0074
            |  input props:
            |    <none>
            |add device 2: /dev/input/event5
            |  name:     "sec_touchscreen"
            |  events:
            |    KEY (0001): 0145  014a
            |    ABS (0003): 002f  : value 3, min 0, max 9, fuzz 0, flat 0, resolution 0
            |                0035  : value 0, min 0, max 4095, fuzz 0, flat 0, resolution 0
            |                0036  : value 0, min 0, max 4095, fuzz 0, flat 0, resolution 0
            |  input props:
            |    INPUT_PROP_DIRECT
            |add device 3: /dev/input/event6
            |  name:     "touchpad"
            |  events:
            |    ABS (0003): 0035  : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0
            |                0036  : value 0, min 0, max 100, fuzz 0, flat 0, resolution 0
            |  input props:
            |    INPUT_PROP_POINTER
        """.trimMargin()
        assertEquals(listOf(Touchscreen("/dev/input/event5", "sec_touchscreen", TouchRange(0, 4095, 0, 4095))), Touchscreens.parse(listing))
        // without the label, everything but the touchpad
        assertEquals(listOf("sec_touchscreen"), Touchscreens.parse(listing.replace("INPUT_PROP_DIRECT", "<none>")).map { it.name })
    }

    @Test fun smoothingKeepsTheBusiestSquareHottest() {
        val counts = IntArray(HeatGrid.COLUMNS * HeatGrid.ROWS)
        counts[500] = 50; counts[1500] = 5
        val s = HeatGrid.smooth(counts)
        assertEquals(1f, s[500], 0.001f)
        assertTrue(s[1500] in 0.1f..0.9f)
        assertTrue(HeatGrid.smooth(IntArray(counts.size)).all { it == 0f })
    }
}
