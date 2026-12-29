package app.stronger.wearlink

import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertNull("an action from a newer watch", WatchCommand.decode("""{"action":"HEART_RATE"}""".toByteArray()))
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

    @Test fun whatCanBeStartedAndTheSummaryComeBackAsTheyWent() {
        val starts = WatchStartList(listOf(WatchStart("p:1:2:3", "Pull", "Week 2 of 4", upNext = true), WatchStart("t:3", "Pull", "6 exercises"), WatchStart(WatchStartList.EMPTY, "Empty workout")))
        assertEquals(starts, WatchStartList.decode(starts.encode()))
        val summary = WatchSummary(name = "Push", finishedAt = 1_700_000_000_000, durationSeconds = 2412, sets = 12, volume = 5240.0, unit = "kg", records = 2)
        assertEquals(summary, WatchSummary.decode(summary.encode()))
        assertNull(WatchStartList.decode("[]".toByteArray()))
        assertNull(WatchSummary.decode("{}".toByteArray()))
        val start = WatchCommand(WatchAction.START, key = "t:3")
        assertEquals(start, WatchCommand.decode(start.encode()))
    }

    @Test fun aSummaryReadsAsOnThePhone() {
        val s = WatchSummary(name = "Push", finishedAt = 0, durationSeconds = 2412, sets = 12, volume = 5240.4, unit = "kg", records = 2)
        assertEquals("40:12 · 12 sets" to "5,240 kg · 2 records", s.lines())
        assertEquals("1:02:03 · 1 set" to "1 record", s.copy(durationSeconds = 3723, sets = 1, volume = null, records = 1).lines())
        assertEquals("0:30 · 3 sets" to "", s.copy(durationSeconds = 30, sets = 3, volume = null, records = 0).lines())
    }

    @Test fun theTimeAWorkoutHasRunLeavesItsPausesOut() {
        val w = WatchWorkout(name = "Push", startedAt = 1_000_000, pausedMs = 60_000)
        assertEquals(540L, w.elapsedSeconds(1_600_000))
        assertEquals("stands still while paused", 240L, w.copy(pausedSince = 1_300_000).elapsedSeconds(1_600_000))
        assertNull("an older phone doesn't say when it began", WatchWorkout(name = "Push").elapsedSeconds(1_600_000))
        assertEquals(2, workout.copy(exercises = listOf(bench)).openSets)
        assertEquals(1, workout.doneSets)
    }

    // ---- A phone and a watch a version apart ----
    // The words as Stronger 1.0.27 has them, the first release with a watch app: copied here, since that
    // version is what stays on a wrist or in a pocket when only the other side is updated.

    @Serializable private data class Set27(val key: Long, val done: Boolean = false, val type: String = "", val values: WatchValues = WatchValues(), val hint: WatchValues? = null)
    @Serializable private data class Exercise27(val key: Long, val name: String, val tracking: WatchTracking = WatchTracking.WEIGHT_REPS, val unit: String = "kg", val step: Double = 2.5, val sets: List<Set27> = emptyList())
    @Serializable private data class Workout27(
        val name: String, val paused: Boolean = false, val distanceUnit: String = "km", val exercises: List<Exercise27> = emptyList(), val nextExKey: Long? = null,
        val restEndsAt: Long? = null, val restTotalSeconds: Int = 0, val setTimer: WatchSetTimer? = null,
    )
    private enum class Action27 { TICK, UNTICK, ADD_SET, REST_ADD, REST_SUB, REST_SKIP }
    @Serializable private data class Command27(val action: Action27, val exKey: Long = 0, val setKey: Long = 0, val weight: Double? = null, val reps: Int? = null)

    private fun Workout27.asNow() = WatchWorkout(name, paused, distanceUnit, exercises.map { e -> WatchExercise(e.key, e.name, e.tracking, e.unit, e.step, e.sets.map { WatchSet(it.key, it.done, it.type, it.values, it.hint) }) }, nextExKey, restEndsAt, restTotalSeconds, setTimer)

    @Test fun anOlderWatchStillReadsANewerPhonesWorkout() {
        val newer = workout.copy(canFinish = true, startedAt = 1_699_999_000_000, pausedMs = 30_000, pausedSince = 1_700_000_000_000, suspects = 1, paused = true)
        val read = WatchJson.decodeFromString(Workout27.serializer(), newer.encode().decodeToString())
        // Everything it knew of is as it was; what is new, it leaves out.
        assertEquals(workout.copy(paused = true), read.asNow())
    }

    @Test fun aNewerWatchReadsAnOlderPhonesWorkoutAndOffersNothingItCantDo() {
        val older = WatchJson.decodeFromString(Workout27.serializer(), workout.encode().decodeToString())
        val read = WatchWorkout.decode(WatchJson.encodeToString(Workout27.serializer(), older).toByteArray())!!
        assertEquals(workout, read)
        assertEquals(false, read.canFinish)
        assertNull(read.elapsedSeconds(1_700_000_000_000))
    }

    @Test fun anOlderWatchsTapsStillWorkOnANewerPhone() {
        for (old in listOf(Command27(Action27.TICK, 1, 11, weight = 62.5, reps = 9), Command27(Action27.UNTICK, 1, 10), Command27(Action27.ADD_SET, 1), Command27(Action27.REST_SKIP))) {
            val read = WatchCommand.decode(WatchJson.encodeToString(Command27.serializer(), old).toByteArray())!!
            assertEquals(old.action.name, read.action.name)
            assertEquals(listOf(old.exKey, old.setKey, old.weight, old.reps, null), listOf(read.exKey, read.setKey, read.weight, read.reps, read.key))
        }
    }

    @Test fun anOlderPhoneDoesNothingWithWhatOnlyANewerWatchCanAsk() {
        // 1.0.27 reads a command inside runCatching and drops one it can't read.
        fun old(c: WatchCommand) = runCatching { WatchJson.decodeFromString(Command27.serializer(), c.encode().decodeToString()) }.getOrNull()
        for (action in listOf(WatchAction.START, WatchAction.FINISH, WatchAction.DISCARD, WatchAction.PAUSE, WatchAction.RESUME)) assertNull(old(WatchCommand(action, key = "t:3")))
        // And still takes the ones it knows, sent by a newer watch.
        assertEquals(Command27(Action27.TICK, 1, 11, reps = 9), old(WatchCommand(WatchAction.TICK, 1, 11, reps = 9)))
        // The actions it knows keep their names and their order.
        assertEquals(Action27.entries.map { it.name }, WatchAction.entries.take(Action27.entries.size).map { it.name })
    }

    // ---- Updating the watch app from the phone ----

    @Test fun theWatchSaysWhichVersionItIsAndHowItsUpdateGoes() {
        val info = WatchInfo(29, "1.0.29", canUpdate = true, step = WatchUpdateStep.FAILED.name, message = "The file isn't newer than the watch app.", at = 5)
        assertEquals(info, WatchInfo.decode(info.encode()))
        assertEquals(WatchUpdateStep.FAILED, info.updateStep)
        assertNull(WatchInfo(29).updateStep)
        assertNull(WatchInfo.decode(null))
        assertNull(WatchInfo.decode("not json".toByteArray()))
    }

    @Test fun aNewerWatchsReportStillReadsOnThisPhone() {
        // More fields, and a step this phone has no name for: the version still reads, the step is none.
        val read = WatchInfo.decode("""{"versionCode":40,"versionName":"1.0.40","canUpdate":true,"step":"VERIFYING","battery":80}""".toByteArray())!!
        assertEquals(listOf(40L, "1.0.40", true, "VERIFYING"), listOf(read.versionCode, read.versionName, read.canUpdate, read.step))
        assertNull(read.updateStep)
        // Fewer fields: an app that only ever said its number can't be sent an update.
        assertEquals(WatchInfo(30), WatchInfo.decode("""{"versionCode":30}""".toByteArray()))
        assertEquals(false, WatchInfo.decode("""{"versionCode":30}""".toByteArray())!!.canUpdate)
    }

    @Test fun olderAppsNeverMeetTheUpdateWords() {
        // 1.0.27 and 1.0.28 read the paths they know by name; the new ones are other paths, so nothing
        // of theirs is read differently. (Both watch apps list items under "/stronger" and pick by path.)
        val old = listOf(WatchPaths.WORKOUT, WatchPaths.STARTS, WatchPaths.SUMMARY, WatchPaths.COMMAND, WatchPaths.REST_OVER)
        assertEquals(listOf("/stronger/workout", "/stronger/starts", "/stronger/summary", "/stronger/command", "/stronger/rest-over"), old)
        for (new in listOf(WatchPaths.WATCH, WatchPaths.UPDATE)) {
            assertTrue(new, new.startsWith(WatchPaths.ALL + "/"))
            assertTrue(new, old.none { it == new || it.startsWith(new) || new.startsWith(it) })
        }
        // And the watch's report is not a workout, a start list or a summary to anyone who reads it as one by mistake.
        val bytes = WatchInfo(29, "1.0.29", canUpdate = true).encode()
        assertNull(WatchWorkout.decode(bytes))
        assertNull(WatchSummary.decode(bytes))
    }

    private val installed = ApkFacts("com.dejiapps.stronger", 28, setOf("c1fb"))

    @Test fun onlyANewerCopyOfThisAppWithTheSameKeyIsInstalled() {
        assertNull(updateRefusal(installed.copy(versionCode = 29), installed))
        assertEquals("The file isn't a valid app.", updateRefusal(null, installed))
        assertEquals("The file isn't this app (com.dejiapps.stronger.debug).", updateRefusal(ApkFacts("com.dejiapps.stronger.debug", 29, setOf("c1fb")), installed))
        assertEquals("The file isn't newer than the watch app.", updateRefusal(installed, installed))
        assertEquals("The file isn't newer than the watch app.", updateRefusal(installed.copy(versionCode = 27), installed))
        val otherKey = "The file is signed with a different key than the watch app."
        assertEquals(otherKey, updateRefusal(ApkFacts("com.dejiapps.stronger", 29, setOf("beef")), installed))
        // One more signer, one fewer, or none on either side: not the same key.
        assertEquals(otherKey, updateRefusal(ApkFacts("com.dejiapps.stronger", 29, setOf("c1fb", "beef")), installed))
        assertEquals(otherKey, updateRefusal(ApkFacts("com.dejiapps.stronger", 29, emptySet()), installed))
        assertEquals(otherKey, updateRefusal(ApkFacts("com.dejiapps.stronger", 29, emptySet()), installed.copy(signers = emptySet())))
    }

    // ---- Heart rate, measured on the watch ----

    @Test fun theReadingsOfAWorkoutAreKeptAsLowestMeanAndHighest() {
        var s = HeartStats(startedAt = 500)
        assertNull("nothing yet", s.report(1))
        for (bpm in listOf(98.0, 131.4, 152.6, 120.0)) s = s.plus(bpm)
        assertEquals(WatchHeart(500, min = 98, avg = 126, max = 153, count = 4, at = 9), s.report(9))
        // The sensor's zero while it looks for a pulse, a spike off the wrist and a broken number are no readings.
        for (bpm in listOf(0.0, 12.0, 255.0, Double.NaN, -1.0)) assertEquals(s, s.plus(bpm))
    }

    @Test fun theWatchsHeartRateReadsOnThePhone() {
        val h = WatchHeart(500, 98, 126, 153, 4, at = 9)
        assertEquals(h, WatchHeart.decode(h.encode()))
        assertNull(WatchHeart.decode(null))
        assertNull(WatchHeart.decode("nonsense".toByteArray()))
        // Figures no heart produced are not saved with a workout.
        for (bad in listOf(h.copy(count = 0), h.copy(min = 0), h.copy(max = 400), h.copy(avg = 90), h.copy(avg = 160))) assertNull("$bad", WatchHeart.decode(bad.encode()))
        // A newer watch may say more.
        assertEquals(h.copy(at = 0), WatchHeart.decode("""{"startedAt":500,"min":98,"avg":126,"max":153,"count":4,"zones":[1,2]}""".toByteArray()))
    }

    @Test fun onlyAPhoneThatSavesHeartRateIsMeasuredFor() {
        // 1.0.27 to 1.0.29 on the phone never say they want it: the watch measures nothing for them.
        val old = WatchJson.encodeToString(Workout27.serializer(), Workout27("Push")).toByteArray()
        assertEquals(false, WatchWorkout.decode(old)!!.heart)
        // And an older watch reads a newer phone's workout as before, without the word it doesn't know.
        val newer = WatchWorkout("Push", heart = true, startedAt = 500)
        assertEquals(Workout27("Push"), WatchJson.decodeFromString(Workout27.serializer(), newer.encode().decodeToString()))
        // The watch's figures travel on a path of their own, which no older phone listens to.
        val known = listOf(WatchPaths.WORKOUT, WatchPaths.STARTS, WatchPaths.SUMMARY, WatchPaths.COMMAND, WatchPaths.REST_OVER, WatchPaths.WATCH, WatchPaths.UPDATE)
        assertTrue(WatchPaths.HEART.startsWith(WatchPaths.ALL + "/") && known.none { it == WatchPaths.HEART || it.startsWith(WatchPaths.HEART) || WatchPaths.HEART.startsWith(it) })
    }
}
