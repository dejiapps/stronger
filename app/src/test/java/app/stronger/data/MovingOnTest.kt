package app.stronger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which exercise the live workout shows after a set is ticked, and when a superset's rest starts. */
class MovingOnTest {
    /** An exercise with [sets] sets, the first [done] of them ticked. */
    private fun ex(key: Long, sets: Int, done: Int, superset: Int? = null) = SessionExercise(
        key = key, exerciseId = key, supersetId = superset,
        sets = List(sets) { SessionSet(key = key * 100 + it, reps = 8, done = it < done) },
    )

    private fun session(vararg exercises: SessionExercise) = Session(name = "T", exercises = exercises.toList())

    @Test fun staysUntilTheLastSetThenGoesToTheNextExercise() {
        assertNull(session(ex(1, 3, 2), ex(2, 3, 0)).exerciseAfter(1))
        assertEquals(2L, session(ex(1, 3, 3), ex(2, 3, 0)).exerciseAfter(1))
    }

    @Test fun skipsFinishedExercisesAndGoesBackForSkippedOnes() {
        assertEquals(3L, session(ex(1, 3, 3), ex(2, 2, 2), ex(3, 3, 0)).exerciseAfter(1))
        assertEquals(1L, session(ex(1, 3, 1), ex(2, 2, 2), ex(3, 3, 3)).exerciseAfter(3))
        assertNull("everything's done", session(ex(1, 3, 3), ex(2, 2, 2)).exerciseAfter(2))
    }

    @Test fun aSupersetGoesRoundItsExercises() {
        // A1 ticked: on to B, and no rest yet.
        val afterA = session(ex(1, 3, 1, superset = 1), ex(2, 3, 0, superset = 1), ex(3, 3, 0))
        assertEquals(2L, afterA.exerciseAfter(1))
        assertFalse(afterA.restsAfter(1))
        // B1 ticked: back to A, and the round's rest starts.
        val afterB = session(ex(1, 3, 1, superset = 1), ex(2, 3, 1, superset = 1), ex(3, 3, 0))
        assertEquals(1L, afterB.exerciseAfter(2))
        assertTrue(afterB.restsAfter(2))
        // The last round done: on to the exercise after the superset.
        val finished = session(ex(1, 3, 3, superset = 1), ex(2, 3, 3, superset = 1), ex(3, 3, 0))
        assertEquals(3L, finished.exerciseAfter(2))
        assertTrue(finished.restsAfter(2))
    }

    @Test fun aSupersetWithUnevenSetsRestsAfterWhoeverEndsTheRound() {
        // B has run out of sets: A's third set ends the round by itself, so it rests and stays on A.
        val s = session(ex(1, 4, 3, superset = 1), ex(2, 2, 2, superset = 1), ex(3, 3, 0))
        assertTrue(s.restsAfter(1))
        assertNull(s.exerciseAfter(1))
        // A has run out: B carries on alone.
        val b = session(ex(1, 2, 2, superset = 1), ex(2, 4, 3, superset = 1))
        assertTrue(b.restsAfter(2))
        assertNull(b.exerciseAfter(2))
    }

    @Test fun outsideASupersetEverySetRests() {
        assertTrue(session(ex(1, 3, 1), ex(2, 3, 0)).restsAfter(1))
    }
}
