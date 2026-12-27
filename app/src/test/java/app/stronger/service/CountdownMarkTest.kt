package app.stronger.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When the rest timer's short buzzes at 3, 2 and 1 seconds left are due. */
class CountdownMarkTest {
    private val end = 100_000L

    @Test fun threeTwoOneInTurn() {
        assertEquals(end - 3000, nextCountdownMark(end, now = end - 60_000, lastBuzzed = 0))
        assertEquals(end - 3000, nextCountdownMark(end, now = end - 3000, lastBuzzed = 0))
        assertEquals(end - 2000, nextCountdownMark(end, now = end - 2990, lastBuzzed = end - 3000))
        assertEquals(end - 1000, nextCountdownMark(end, now = end - 1995, lastBuzzed = end - 2000))
        assertNull(nextCountdownMark(end, now = end - 990, lastBuzzed = end - 1000))
    }

    @Test fun aRestCutShortSkipsWhatItAlreadyPassed() {
        // −15 left 2.4 seconds: no buzz for the 3.
        assertEquals(end - 2000, nextCountdownMark(end, now = end - 2400, lastBuzzed = 0))
        assertNull(nextCountdownMark(end, now = end - 500, lastBuzzed = 0))
    }

    @Test fun aLongerRestBuzzesAgainAtItsNewEnd() {
        // +15 after the 3 was buzzed: the new end has its own 3, 2, 1.
        assertEquals(end + 12_000, nextCountdownMark(end + 15_000, now = end - 2500, lastBuzzed = end - 3000))
    }
}
