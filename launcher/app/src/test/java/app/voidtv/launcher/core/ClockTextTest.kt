package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockTextTest {
    @Test fun twentyFourHour() {
        assertEquals("20:45", ClockText.time(20, 45, true))
        assertEquals("00:05", ClockText.time(0, 5, true))
        assertEquals("09:00", ClockText.time(9, 0, true))
    }

    @Test fun twelveHour() {
        assertEquals("8:45", ClockText.time(20, 45, false))
        assertEquals("12:05", ClockText.time(0, 5, false))
        assertEquals("12:30", ClockText.time(12, 30, false))
        assertTrue(ClockText.isPm(12)); assertFalse(ClockText.isPm(0))
    }

    @Test fun formatFollowsSystemUnlessOverridden() {
        assertTrue(ClockText.use24Hour(ClockFormat.SYSTEM, true))
        assertFalse(ClockText.use24Hour(ClockFormat.SYSTEM, false))
        assertTrue(ClockText.use24Hour(ClockFormat.H24, false))
        assertFalse(ClockText.use24Hour(ClockFormat.H12, true))
    }

    @Test fun everyClockCharacterHasAGlyph() {
        for (h in 0..23) for (m in 0..59) for (f in listOf(true, false)) {
            assertTrue(ClockText.time(h, m, f).all { DotMatrixFont.supports(it) })
        }
    }
}
