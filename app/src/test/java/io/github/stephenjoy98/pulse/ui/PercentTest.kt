package io.github.stephenjoy98.pulse.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class PercentTest {
    @Test
    fun oneDecimalAndNeverNothingForSomething() {
        assertEquals("12.2%", percent(500, 4107, Locale.US))
        assertEquals("100.0%", percent(3, 3, Locale.US))
        assertEquals("0.1%", percent(5, 10_000, Locale.US))
        assertEquals("<0.1%", percent(1, 4107, Locale.US))
        assertEquals("0%", percent(0, 4107, Locale.US))
        assertEquals("0%", percent(0, 0, Locale.US))
        assertEquals("12,2%", percent(500, 4107, Locale.GERMANY))
    }
}
