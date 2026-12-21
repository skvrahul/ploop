package app.ploop.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ElapsedTest {
    @Test
    fun secondsAreExactRatherThanJustNow() {
        assertEquals("0s ago", Elapsed.label(0))
        assertEquals("9s ago", Elapsed.label(9))
        assertEquals("59s ago", Elapsed.label(59))
    }

    @Test
    fun minutesTakeOverAtOneMinute() {
        assertEquals("1m ago", Elapsed.label(60))
        assertEquals("7m ago", Elapsed.label(7 * 60 + 29))
        assertEquals("59m ago", Elapsed.label(59 * 60 + 59))
    }

    @Test
    fun hoursKeepTheRemainingMinutes() {
        assertEquals("1h ago", Elapsed.label(3600))
        assertEquals("3h 20m ago", Elapsed.label(3600 * 3 + 60 * 20))
        assertEquals("23h 59m ago", Elapsed.label(3600 * 23 + 60 * 59))
    }

    @Test
    fun daysKeepTheRemainingHours() {
        assertEquals("1d ago", Elapsed.label(86_400))
        assertEquals("2d 5h ago", Elapsed.label(86_400 * 2 + 3600 * 5))
    }

    @Test
    fun negativeClockSkewReadsAsZero() {
        assertEquals("0s ago", Elapsed.label(-120))
    }

    @Test
    fun stalenessStartsAt36Hours() {
        assertFalse(Elapsed.stale(3600 * 35))
        assertTrue(Elapsed.stale(3600 * 36))
    }
}
