package app.stronger.service

import app.stronger.data.Session
import app.stronger.data.SetTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** When the floating rest timer shows, and for which rest. */
class BubbleLogicTest {
    private val t0 = 1_000_000L
    private val resting = Session(name = "Push", startedAt = t0, restEndsAt = t0 + 90_000, restTotalSeconds = 90)
    private val notResting = resting.copy(restEndsAt = null)
    private val rest = BubbleRest(t0 + 90_000, 90)

    @Test fun showsOnlyWhileRestingWithTheAppOutOfSight() {
        val logic = BubbleLogic()
        assertNull(logic.step(resting, appVisible = true, enabled = true, now = t0))
        assertEquals(rest, logic.step(resting, appVisible = false, enabled = true, now = t0 + 1_000))
        assertNull(BubbleLogic().step(notResting, appVisible = false, enabled = true, now = t0))
        assertNull(BubbleLogic().step(resting, appVisible = false, enabled = false, now = t0))
        assertNull(BubbleLogic().step(null, appVisible = false, enabled = true, now = t0))
    }

    @Test fun aRestThatRunsOutStaysUntilTheAppIsOpened() {
        val logic = BubbleLogic()
        logic.step(resting, appVisible = false, enabled = true, now = t0)
        // The service clears the rest at its end; the circle keeps it and counts past zero.
        assertEquals(rest, logic.step(notResting, appVisible = false, enabled = true, now = t0 + 90_000))
        assertEquals(rest, logic.step(notResting, appVisible = false, enabled = true, now = t0 + 300_000))
        assertNull(logic.step(notResting, appVisible = true, enabled = true, now = t0 + 301_000))
        assertNull(logic.step(notResting, appVisible = false, enabled = true, now = t0 + 302_000))
    }

    @Test fun skippingTheRestTakesItAway() {
        val logic = BubbleLogic()
        logic.step(resting, appVisible = false, enabled = true, now = t0)
        assertNull(logic.step(notResting, appVisible = false, enabled = true, now = t0 + 30_000))
    }

    @Test fun changingTheRestMovesItsEnd() {
        val logic = BubbleLogic()
        logic.step(resting, appVisible = false, enabled = true, now = t0)
        val longer = resting.copy(restEndsAt = t0 + 105_000, restTotalSeconds = 105)
        assertEquals(BubbleRest(t0 + 105_000, 105), logic.step(longer, appVisible = false, enabled = true, now = t0 + 5_000))
    }

    @Test fun draggedToTheXItStaysAwayUntilTheNextRest() {
        val logic = BubbleLogic()
        logic.step(resting, appVisible = false, enabled = true, now = t0)
        logic.dismiss()
        assertNull(logic.step(resting, appVisible = false, enabled = true, now = t0 + 1_000))
        assertNull(logic.step(notResting, appVisible = false, enabled = true, now = t0 + 90_000))
        val next = resting.copy(restEndsAt = t0 + 400_000)
        assertEquals(BubbleRest(t0 + 400_000, 90), logic.step(next, appVisible = false, enabled = true, now = t0 + 310_000))
    }

    @Test fun aPausedWorkoutOrATimedSetHidesIt() {
        val logic = BubbleLogic()
        logic.step(resting, appVisible = false, enabled = true, now = t0)
        val timing = notResting.copy(setTimer = SetTimer(exKey = 1, setKey = 2, startedAt = t0))
        assertNull(logic.step(timing, appVisible = false, enabled = true, now = t0 + 10_000))
    }
}
