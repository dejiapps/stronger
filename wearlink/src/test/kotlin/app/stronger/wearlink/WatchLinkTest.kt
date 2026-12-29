package app.stronger.wearlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchLinkTest {
    private val bench = WatchExercise(
        key = 1, name = "Bench Press (Barbell)", unit = "kg", step = 2.5,
        sets = listOf(
            WatchSet(key = 10, done = true, values = WatchValues(weight = 60.0, reps = 8)),
            WatchSet(key = 11, values = WatchValues(reps = 8), hint = WatchValues(weight = 62.5, reps = 9)),
            WatchSet(key = 12, type = "D"),
        ),
    )
    private val plank = WatchExercise(key = 2, name = "Plank", tracking = WatchTracking.DURATION, sets = listOf(WatchSet(key = 20, hint = WatchValues(seconds = 45))))
    private val workout = WatchWorkout(
        name = "Push", exercises = listOf(bench, plank), nextExKey = 1, restEndsAt = 1_700_000_090_000, restTotalSeconds = 90,
        setTimer = WatchSetTimer(exKey = 2, setKey = 20, startedAt = 1_700_000_000_000, targetSeconds = 45),
    )

    @Test fun aWorkoutComesBackAsItWent() {
        assertEquals(workout, WatchWorkout.decode(workout.encode()))
        assertEquals(WatchWorkout(name = "Empty"), WatchWorkout.decode(WatchWorkout(name = "Empty").encode()))
    }

    @Test fun aCommandComesBackAsItWent() {
        for (c in listOf(WatchCommand(WatchAction.TICK, 1, 11, weight = 62.5, reps = 9), WatchCommand(WatchAction.TICK, 1, 11), WatchCommand(WatchAction.REST_SKIP))) {
            assertEquals(c, WatchCommand.decode(c.encode()))
        }
    }

    @Test fun whatIsNotUnderstoodIsLeftOut() {
        assertNull(WatchWorkout.decode(null))
        assertNull(WatchWorkout.decode("not json".toByteArray()))
        assertNull(WatchCommand.decode("{}".toByteArray()))
        assertNull("an action from a newer watch", WatchCommand.decode("""{"action":"FINISH"}""".toByteArray()))
        // A newer phone may send more: fields this version doesn't know, or a kind of exercise it doesn't.
        val newer = """{"name":"Push","heartRate":140,"exercises":[{"key":1,"name":"Sled","tracking":"SLED","sets":[{"key":5,"effort":3}]}]}"""
        assertEquals(
            WatchWorkout(name = "Push", exercises = listOf(WatchExercise(key = 1, name = "Sled", sets = listOf(WatchSet(key = 5))))),
            WatchWorkout.decode(newer.toByteArray()),
        )
    }

    @Test fun theNextSetIsTheFirstOneNotDone() {
        assertEquals(11L, bench.nextSet?.key)
        assertNull(bench.copy(sets = bench.sets.map { it.copy(done = true) }).nextSet)
        assertEquals(bench, workout.nextExercise)
        assertNull(workout.copy(nextExKey = 99).nextExercise)
    }

    @Test fun blanksAreFilledFromTheHint() {
        assertEquals(WatchValues(weight = 62.5, reps = 8), bench.sets[1].filled)
        assertEquals(true, bench.sets[2].filled.isBlank)
    }

    @Test fun numbersReadAsOnThePhone() {
        assertEquals("60", watchNumber(60.0))
        assertEquals("62.5", watchNumber(62.5))
        assertEquals("137.28", watchNumber(137.279))
        assertEquals("1:45", watchClock(105))
        assertEquals("1:02:03", watchClock(3723))
        assertEquals("0:00", watchClock(-4))
        assertEquals("62.5 kg × 9", bench.describe(WatchValues(62.5, 9), "km"))
        assertEquals("1 plate × 10", bench.copy(unit = "plates").describe(WatchValues(1.0, 10), "km"))
        assertEquals("0:45", plank.describe(WatchValues(seconds = 45), "km"))
        assertEquals("", plank.describe(WatchValues(), "km"))
        assertEquals("5 mi · 25:00", plank.copy(tracking = WatchTracking.DISTANCE_DURATION).describe(WatchValues(seconds = 1500, distance = 5.0), "mi"))
        assertEquals("12 reps", bench.copy(tracking = WatchTracking.REPS).describe(WatchValues(reps = 12), "km"))
    }

    @Test fun stepsStopAtZero() {
        assertEquals(65.0, stepped(62.5, 2.5, 1), 0.0)
        assertEquals(57.5, stepped(62.5, 2.5, -2), 0.0)
        assertEquals(0.0, stepped(2.5, 2.5, -3), 0.0)
        assertEquals(142.28, stepped(137.28, 5.0, 1), 0.0)
    }
}
