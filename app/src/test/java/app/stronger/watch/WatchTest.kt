package app.stronger.watch

import app.stronger.data.ActiveWorkout
import app.stronger.data.BodyPart
import app.stronger.data.DbTestEnv
import app.stronger.data.DistanceUnit
import app.stronger.data.Equipment
import app.stronger.data.ExerciseEntity
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import app.stronger.data.SetEntity
import app.stronger.data.SetType
import app.stronger.data.WeightUnit
import app.stronger.wearlink.WatchAction
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchHeart
import app.stronger.wearlink.WatchStart
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchSummary
import app.stronger.data.WorkoutPause
import app.stronger.data.addDay
import app.stronger.data.addWeek
import app.stronger.data.elapsedMillis
import app.stronger.data.weeks
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import app.stronger.wearlink.WatchTracking
import app.stronger.wearlink.WatchValues
import app.stronger.wearlink.WatchWorkout
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchTest {
    private lateinit var env: DbTestEnv
    private lateinit var active: ActiveWorkout
    private var bench = 0L
    private var pullUp = 0L
    private var plank = 0L
    private var press = 0L
    private var machine = 0L
    private val info = mutableMapOf<Long, ExerciseEntity>()

    @Before fun setUp() = runBlocking {
        env = DbTestEnv()
        suspend fun add(name: String, equipment: Equipment) = env.repo.insertExercise(ExerciseEntity(name = name, bodyPart = BodyPart.CHEST, equipment = equipment))
            .also { info[it] = env.repo.getExercise(it)!! }
        bench = add("Bench Press (Barbell)", Equipment.BARBELL)
        pullUp = add("Pull Up", Equipment.REPS_ONLY)
        plank = add("Plank", Equipment.DURATION)
        // Counted in plates on a machine: a workout puts an exercise on the machine it's set to.
        press = add("Chest Press (Machine)", Equipment.MACHINE)
        machine = env.repo.addMachine("Blue machine")
        env.repo.setCurrentMachine(press, machine)
        active = ActiveWorkout(env.context, env.repo, env.scope)
    }

    @After fun tearDown() = env.close()

    private fun lift(key: Long, exerciseId: Long, vararg sets: SessionSet, supersetId: Int? = null) =
        SessionExercise(key = key, exerciseId = exerciseId, sets = sets.toList(), supersetId = supersetId)

    private fun todo(key: Long, kg: Double? = 60.0, reps: Int? = 8) = SessionSet(key = key, weightKg = kg, reps = reps)
    private fun done(key: Long, at: Long) = SessionSet(key = key, weightKg = 60.0, reps = 8, done = true, doneAt = at)

    private fun snapshot(s: Session, previous: Map<Long, List<SetEntity>> = emptyMap(), unit: WeightUnit = WeightUnit.KG) =
        watchSnapshot(s, previous, info::get, unit, DistanceUnit.KM)

    private fun start(vararg exercises: SessionExercise) {
        active.start(Session(name = "Push", exercises = exercises.toList()))
        // Loading history asks the database: wait for the exercises to be known.
        repeat(100) { if (exercises.any { active.exerciseInfo(it.exerciseId) == null }) Thread.sleep(20) }
    }

    private fun set(exKey: Long, setKey: Long) = active.session.value!!.exercises.first { it.key == exKey }.sets.first { it.key == setKey }

    // ---- What the watch is shown ----

    @Test fun theWatchSeesWhatThePhoneShows() {
        val s = Session(name = "Push", exercises = listOf(
            lift(1, bench, done(10, 1_000), SessionSet(key = 11), SessionSet(key = 12, type = SetType.WARMUP, weightKg = 20.0)),
            lift(2, pullUp, SessionSet(key = 20, reps = 12)),
            lift(3, plank, SessionSet(key = 30, seconds = 45)),
        ), restEndsAt = 99_000, restTotalSeconds = 90)
        val last = mapOf(bench to listOf(SetEntity(workoutId = 1, exerciseId = bench, exerciseIndex = 0, setIndex = 0, weightKg = 57.5, reps = 9), SetEntity(workoutId = 1, exerciseId = bench, exerciseIndex = 0, setIndex = 1, weightKg = 55.0, reps = 7)))
        val w = snapshot(s, last)
        assertEquals("Push", w.name)
        assertEquals(listOf("Bench Press (Barbell)", "Pull Up", "Plank"), w.exercises.map { it.name })
        assertEquals(listOf(WatchTracking.WEIGHT_REPS, WatchTracking.REPS, WatchTracking.DURATION), w.exercises.map { it.tracking })
        assertEquals(99_000L, w.restEndsAt)
        assertEquals(90, w.restTotalSeconds)
        val (first, blank, warm) = w.exercises[0].sets
        assertTrue(first.done)
        assertEquals(WatchValues(weight = 60.0, reps = 8), first.values)
        assertNull("a ticked set has nothing left to fill", first.hint)
        assertEquals("the blank set is offered last time's second set", WatchValues(weight = 55.0, reps = 7), blank.hint)
        assertEquals(WatchValues(), blank.values)
        assertEquals("W", warm.type)
        assertEquals("kg", w.exercises[0].unit)
        assertEquals(2.5, w.exercises[0].step, 0.0)
        assertEquals(WatchValues(seconds = 45), w.exercises[2].sets.single().values)
        assertEquals("it survives the trip", w, WatchWorkout.decode(w.encode()))
    }

    @Test fun weightsGoOutInTheLiftersUnit() {
        val s = Session(name = "Push", exercises = listOf(lift(1, bench, todo(10, kg = 60.0)), lift(2, bench, SessionSet(key = 20, plates = 7.0, reps = 10)).copy(machineId = 5)))
        val w = snapshot(s, unit = WeightUnit.LB)
        assertEquals("lbs", w.exercises[0].unit)
        assertEquals(132.28, w.exercises[0].sets.single().values.weight!!, 0.0)
        assertEquals(5.0, w.exercises[0].step, 0.0)
        assertEquals("plates", w.exercises[1].unit)
        assertEquals(7.0, w.exercises[1].sets.single().values.weight!!, 0.0)
        assertEquals(1.0, w.exercises[1].step, 0.0)
    }

    @Test fun nextIsTheFirstExerciseWithASetToDo() {
        val s = Session(name = "Push", exercises = listOf(lift(1, bench, done(10, 1_000)), lift(2, pullUp, todo(20)), lift(3, plank, todo(30))))
        assertEquals(2L, s.nextExerciseKey())
        assertNull(Session(name = "Push", exercises = listOf(lift(1, bench, done(10, 1_000)))).nextExerciseKey())
        assertNull(Session(name = "Empty").nextExerciseKey())
    }

    @Test fun anExerciseStartedOutOfOrderIsFinishedFirst() {
        val s = Session(name = "Push", exercises = listOf(lift(1, bench, todo(10)), lift(2, pullUp, done(20, 5_000), todo(21)), lift(3, plank, todo(30))))
        assertEquals(2L, s.nextExerciseKey())
        // Once it's done, the next one down, before going back up for what was skipped.
        val finished = s.copy(exercises = s.exercises.map { e -> if (e.key == 2L) e.copy(sets = listOf(done(20, 5_000), done(21, 6_000))) else e })
        assertEquals(3L, finished.nextExerciseKey())
    }

    @Test fun aSupersetAlternates() {
        val s = Session(name = "Push", exercises = listOf(
            lift(1, bench, done(10, 5_000), todo(11), supersetId = 1),
            lift(2, pullUp, todo(20), todo(21), supersetId = 1),
        ))
        assertEquals(2L, s.nextExerciseKey())
    }

    // ---- What its taps do ----

    @Test fun tickingFromTheWatchFillsTheBlanksAndStartsTheRest() {
        start(lift(1, bench, todo(10), SessionSet(key = 11)))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        assertTrue(set(1, 10).done)
        assertNotNull(set(1, 10).doneAt)
        repeat(100) { if (active.session.value!!.restEndsAt == null) Thread.sleep(20) }
        assertNotNull("the rest started", active.session.value!!.restEndsAt)
        // The blank second set takes the numbers of the one above, as it does on the phone.
        active.handle(WatchCommand(WatchAction.TICK, 1, 11), WeightUnit.KG)
        assertEquals(60.0, set(1, 11).weightKg!!, 0.0)
        assertEquals(8, set(1, 11).reps)
        assertTrue(set(1, 11).done)
    }

    @Test fun numbersChangedOnTheWatchAreLogged() {
        start(lift(1, bench, todo(10), todo(11)), lift(2, press, SessionSet(key = 20, plates = 7.0, reps = 10)).copy(machineId = machine), lift(3, plank, SessionSet(key = 30, seconds = 45)))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10, weight = 62.5, reps = 6), WeightUnit.KG)
        assertEquals(62.5, set(1, 10).weightKg!!, 0.0)
        assertEquals(6, set(1, 10).reps)
        // In pounds on the watch, kilograms in the workout; the reps left alone stay as they were.
        active.handle(WatchCommand(WatchAction.TICK, 1, 11, weight = 135.0), WeightUnit.LB)
        assertEquals(61.235, set(1, 11).weightKg!!, 0.001)
        assertEquals(8, set(1, 11).reps)
        active.handle(WatchCommand(WatchAction.TICK, 2, 20, weight = 8.0), WeightUnit.LB)
        assertEquals(8.0, set(2, 20).plates!!, 0.0)
        assertNull(set(2, 20).weightKg)
        // A timed set has no numbers to change from the watch: it's ticked as it stands.
        active.handle(WatchCommand(WatchAction.TICK, 3, 30, weight = 10.0, reps = 3), WeightUnit.KG)
        assertTrue(set(3, 30).done)
        assertNull(set(3, 30).weightKg)
        assertNull(set(3, 30).reps)
        assertEquals(45, set(3, 30).seconds)
    }

    @Test fun aSetThatIsGoneIsLeftAlone() {
        start(lift(1, bench, todo(10)))
        val before = active.session.value
        active.handle(WatchCommand(WatchAction.TICK, 1, 99, weight = 100.0), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.TICK, 9, 10), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.UNTICK, 1, 99), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.ADD_SET, 9), WeightUnit.KG)
        assertEquals(before, active.session.value)
        // And with no workout at all.
        active.discard()
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.REST_SKIP), WeightUnit.KG)
        assertNull(active.session.value)
    }

    @Test fun aTickThatArrivesTwiceCountsOnce() {
        start(lift(1, bench, todo(10)))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10, reps = 5), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.TICK, 1, 10, reps = 9), WeightUnit.KG)
        assertTrue(set(1, 10).done)
        assertEquals(5, set(1, 10).reps)
        active.handle(WatchCommand(WatchAction.UNTICK, 1, 10), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.UNTICK, 1, 10), WeightUnit.KG)
        assertFalse(set(1, 10).done)
    }

    @Test fun addingASetAndMovingTheRest() {
        start(lift(1, bench, todo(10)))
        active.handle(WatchCommand(WatchAction.ADD_SET, 1), WeightUnit.KG)
        assertEquals(2, active.session.value!!.exercises.single().sets.size)
        active.startRest(60)
        val ends = active.session.value!!.restEndsAt!!
        active.handle(WatchCommand(WatchAction.REST_ADD), WeightUnit.KG)
        assertEquals(ends + 15_000, active.session.value!!.restEndsAt)
        active.handle(WatchCommand(WatchAction.REST_SUB), WeightUnit.KG)
        active.handle(WatchCommand(WatchAction.REST_SUB), WeightUnit.KG)
        assertEquals(ends - 15_000, active.session.value!!.restEndsAt)
        active.handle(WatchCommand(WatchAction.REST_SKIP), WeightUnit.KG)
        assertNull(active.session.value!!.restEndsAt)
    }

    // ---- Starting and finishing from the watch ----

    private fun send(action: WatchAction, key: String? = null) = runBlocking { active.handleWatch(WatchCommand(action, key = key), env.repo, WeightUnit.KG) }

    /**
     * Saves a template. The phone lists templates newest first, by the millisecond they were made in, so
     * each is made in a later one than the last: two made in the same millisecond come in either order.
     */
    private fun template(name: String, vararg exerciseIds: Long): Long = runBlocking {
        val after = System.currentTimeMillis()
        while (System.currentTimeMillis() <= after) Thread.sleep(1)
        env.repo.saveTemplate(null, Session(name = name, exercises = exerciseIds.mapIndexed { i, id -> lift(100L + i, id, todo(1000L + i)) }))
    }

    private fun starts() = runBlocking {
        watchStarts(env.repo.templates.first(), env.repo.programs.first(), env.repo.workouts.first(), exerciseCount = { env.repo.templateExercises(it).size })
    }

    /** Waits for what a start loads from the database: the exercises' details. */
    private fun loaded() = repeat(100) { if (active.session.value?.exercises.orEmpty().any { active.exerciseInfo(it.exerciseId) == null }) Thread.sleep(20) }

    @Test fun theWatchIsOfferedWhatTheWorkoutTabOffers() {
        assertEquals("with no templates, an empty workout", listOf(WatchStartList.EMPTY), starts().items.map { it.key })
        val push = template("Push", bench, press)
        val pull = template("Pull", pullUp)
        val offered = starts().items
        // In the Workout tab's order, which is newest first.
        assertEquals(listOf("Pull", "Push", "Empty workout"), offered.map { it.name })
        assertEquals(listOf("t:$pull", "t:$push", WatchStartList.EMPTY), offered.map { it.key })
        assertEquals(listOf("1 exercise", "2 exercises", ""), offered.map { it.detail })
        assertEquals("the same order as the phone's own list", runBlocking { env.repo.templates.first() }.map { it.name }, offered.dropLast(1).map { it.name })
        assertTrue("no rotation yet, so nothing is up next", offered.none { it.upNext })
    }

    @Test fun theProgramsNextDayComesFirst() = runBlocking {
        val push = template("Push", bench)
        val pull = template("Pull", pullUp)
        val program = env.repo.createProgram("Strength")
        env.repo.editProgramWeeks(program) { it.addDay(0, push).addDay(0, pull).addWeek() }
        val days = env.repo.programs.first().single().weeks().single { it.days.isNotEmpty() }.days
        env.repo.setNextProgramDay(program, days[1].key)
        val first = starts().items.first()
        assertEquals(WatchStart("p:$program:${days[1].key}:$pull", "Pull", "Week 1 of 2", upNext = true), first)
        assertEquals("the day, then the templates newest first", listOf("Pull", "Pull", "Push", "Empty workout"), starts().items.map { it.name })

        // Started from the watch, it is that day of the program, so finishing it moves the program on.
        send(WatchAction.START, first.key)
        val s = active.session.value!!
        assertEquals("Pull", s.name)
        assertEquals(pull, s.templateId)
        assertEquals(program, s.programId)
        assertEquals(days[1].key, s.programDayKey)
    }

    @Test fun onlyTheFirstTemplatesAreSent() {
        repeat(WATCH_START_LIMIT + 5) { template("Template $it", bench) }
        val offered = starts().items
        assertEquals(WATCH_START_LIMIT + 1, offered.size)
        assertEquals(WatchStartList.EMPTY, offered.last().key)
    }

    @Test fun aTemplateStartsFromTheWatchAsItDoesOnThePhone() {
        val push = template("Push", bench, press)
        send(WatchAction.START, "t:$push")
        loaded()
        val s = active.session.value!!
        assertEquals("Push", s.name)
        assertEquals(push, s.templateId)
        assertEquals(listOf(bench, press), s.exercises.map { it.exerciseId })
        // The phone's own start put the machine exercise on its machine.
        repeat(100) { if (active.session.value!!.exercises[1].machineId == null) Thread.sleep(20) }
        assertEquals(machine, active.session.value!!.exercises[1].machineId)
        val w = snapshot(active.session.value!!)
        assertTrue(w.canFinish)
        assertEquals(s.startedAt, w.startedAt)
    }

    @Test fun anEmptyWorkoutStartsFromTheWatch() {
        send(WatchAction.START, WatchStartList.EMPTY)
        assertEquals(emptyList<SessionExercise>(), active.session.value!!.exercises)
        assertNull(active.session.value!!.templateId)
    }

    @Test fun aWorkoutThatIsRunningIsNeverReplacedFromTheWatch() {
        val push = template("Push", bench)
        start(lift(1, pullUp, SessionSet(key = 10, reps = 5)))
        val before = active.session.value
        send(WatchAction.START, "t:$push")
        send(WatchAction.START, WatchStartList.EMPTY)
        assertEquals(before, active.session.value)
    }

    @Test fun whatIsGoneByNowDoesNotStart() = runBlocking {
        val push = template("Push", bench)
        env.repo.deleteTemplate(push)
        for (key in listOf("t:$push", "t:999", "p:9:1:$push", "p:x:1:2", "t:", "nonsense", "")) send(WatchAction.START, key)
        send(WatchAction.START, null)
        assertNull(active.session.value)
    }

    @Test fun finishingFromTheWatchSavesTheWorkout() = runBlocking {
        start(lift(1, bench, todo(10), todo(11)))
        send(WatchAction.FINISH)
        assertNotNull("nothing ticked: nothing to save, as on the phone", active.session.value)
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        val saved = async(start = CoroutineStart.UNDISPATCHED) { active.finished.first() }
        send(WatchAction.FINISH)
        assertNull(active.session.value)
        val workout = env.repo.workout(saved.await().id).first()!!
        val sets = env.repo.workoutSets(workout.id).first()
        assertEquals("the unticked set is left out", 1, sets.size)
        val summary = watchSummary(workout, sets, info::get, WeightUnit.KG)
        assertEquals(WatchSummary(name = workout.name, finishedAt = workout.endedAt, durationSeconds = workout.durationMillis / 1000, sets = 1, volume = 480.0, unit = "kg", records = sets.count { it.prMask != 0 }), summary)
        assertEquals(1058.22, watchSummary(workout, sets, info::get, WeightUnit.LB).volume!!, 0.01)
        // A second Finish, arriving late, finds nothing to do.
        send(WatchAction.FINISH)
        assertEquals(1, env.repo.workoutCount())
    }

    @Test fun theWatchsHeartRateIsSavedWithTheWorkout() = runBlocking {
        start(lift(1, bench, todo(10)))
        val startedAt = active.session.value!!.startedAt
        assertTrue("the phone asks the watch to measure", snapshot(active.session.value!!).heart)
        val measured = WatchHeart(startedAt, min = 92, avg = 124, max = 158, count = 600)
        assertFalse("not while the workout is still running: there is nothing to save it with", env.repo.saveWatchHeart(measured))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        val id = active.finish()!!.id
        assertNull(env.repo.workout(id).first()!!.heartRateAvg)
        assertTrue(env.repo.saveWatchHeart(measured))
        val saved = env.repo.workout(id).first()!!
        assertEquals(listOf(92L, 124L, 158L), listOf(saved.heartRateMin, saved.heartRateAvg, saved.heartRateMax))
        assertFalse("the same figures again change nothing", env.repo.saveWatchHeart(measured))
        // The watch's last word, a few readings later.
        assertTrue(env.repo.saveWatchHeart(measured.copy(avg = 125, max = 160, count = 620)))
        assertEquals(160L, env.repo.workout(id).first()!!.heartRateMax)
        assertFalse("another workout's figures", env.repo.saveWatchHeart(measured.copy(startedAt = startedAt + 1)))
    }

    @Test fun aSetThatLooksLikeATypoIsLeftForThePhoneToAskAbout() {
        start(lift(1, bench, SessionSet(key = 10, weightKg = 6000.0, reps = 8)))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        assertEquals(1, active.suspects().size)
        send(WatchAction.FINISH)
        assertNotNull(active.session.value)
        assertEquals(0, runBlocking { env.repo.workoutCount() })
    }

    @Test fun cancellingFromTheWatchThrowsTheWorkoutAway() {
        start(lift(1, bench, todo(10)))
        active.handle(WatchCommand(WatchAction.TICK, 1, 10), WeightUnit.KG)
        send(WatchAction.DISCARD)
        assertNull(active.session.value)
        assertEquals(0, runBlocking { env.repo.workoutCount() })
        send(WatchAction.DISCARD)
    }

    @Test fun pausingFromTheWatch() {
        start(lift(1, bench, todo(10)))
        send(WatchAction.PAUSE)
        val paused = snapshot(active.session.value!!)
        assertTrue(paused.paused)
        assertNotNull(paused.pausedSince)
        send(WatchAction.RESUME)
        val resumed = snapshot(active.session.value!!)
        assertFalse(resumed.paused)
        assertNull(resumed.pausedSince)
        // What the watch counts the time from: the start, less the pauses that are over.
        val s = Session(name = "Push", startedAt = 1_000, pauses = listOf(WorkoutPause(61_000, 121_000), WorkoutPause(200_000)))
        val w = snapshot(s)
        assertEquals(60_000, w.pausedMs)
        assertEquals(200_000L, w.pausedSince)
        assertEquals(139L, w.elapsedSeconds(now = 500_000))
        assertEquals(s.elapsedMillis(500_000) / 1000, w.elapsedSeconds(now = 500_000))
    }
}
