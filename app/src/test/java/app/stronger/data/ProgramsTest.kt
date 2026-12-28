package app.stronger.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Programs: which day is up next, how finishing a workout moves it on, and what editing does to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProgramsTest {
    private lateinit var env: DbTestEnv
    private val repo get() = env.repo

    @Before fun setUp() { env = DbTestEnv() }
    @After fun tearDown() = env.close()

    /** Two weeks of A, B, C. Day keys run 1..6. */
    private val weeks = listOf(ProgramWeek(), ProgramWeek()).addDay(0, 10).addDay(0, 20).addDay(0, 30).addDay(1, 10).addDay(1, 20).addDay(1, 30)

    @Test fun theFirstDayIsUpNextUntilOneIsNamed() {
        assertEquals(1L, weeks.upNext(null)!!.key)
        assertEquals(DayRef(week = 1, day = 1, key = 5, templateId = 20), weeks.upNext(5))
        assertEquals("a day that was removed", 1L, weeks.upNext(99)!!.key)
        assertNull(listOf(ProgramWeek()).upNext(null))
    }

    @Test fun afterTheLastDayOfTheLastWeekItStartsOver() {
        assertEquals(2L, weeks.keyAfter(1))
        assertEquals("on to the next week", 4L, weeks.keyAfter(3))
        assertEquals("and round again", 1L, weeks.keyAfter(6))
        assertNull("a day no longer in the program moves nothing", weeks.keyAfter(99))
    }

    @Test fun daysWhoseTemplateIsGoneAreSkipped() {
        val exists = { id: Long -> id != 20L }
        assertEquals(listOf(1L, 3L, 4L, 6L), weeks.dayRefs(exists).map { it.key })
        assertEquals(3L, weeks.keyAfter(1, exists))
        assertEquals("up next was a day that can't be started", 1L, weeks.upNext(2, exists)!!.key)
    }

    @Test fun emptyWeeksAreSteppedOver() {
        val gap = listOf(ProgramWeek(), ProgramWeek(), ProgramWeek()).addDay(0, 10).addDay(2, 20)
        assertEquals(2L, gap.keyAfter(1))
        assertEquals(1L, gap.keyAfter(2))
        assertEquals(2, gap.upNext(2)!!.week)
    }

    @Test fun editingKeepsEveryDaysKey() {
        assertEquals(listOf(2L, 1L, 3L), weeks.moveDay(2, -1)[0].days.map { it.key })
        assertEquals("the first day can't move up", weeks, weeks.moveDay(1, -1))
        assertEquals(listOf(1L, 3L), weeks.removeDay(2)[0].days.map { it.key })
        assertEquals(99L, weeks.setDayTemplate(2, 99)[0].days[1].templateId)
        val copied = weeks.duplicateWeek(0)
        assertEquals(3, copied.size)
        assertEquals("the copy has the same templates under new keys", listOf(10L to 7L, 20L to 8L, 30L to 9L), copied[1].days.map { it.templateId to it.key })
        assertEquals("and the week after it is untouched", weeks[1], copied[2])
        assertEquals(listOf(weeks[1]), weeks.removeWeek(0))
    }

    @Test fun newWorkoutsAreNamedByLetter() {
        assertEquals("Workout A", nextWorkoutName(emptyList()))
        assertEquals("Workout C", nextWorkoutName(listOf("Workout A", "workout b ", "Legs")))
        assertEquals("Workout AA", nextWorkoutName(('A'..'Z').map { "Workout $it" }))
    }

    private suspend fun template(name: String) = repo.saveTemplate(null, Session(name = name))

    /** A current program of one week of A, B, C; returns its id and the templates'. */
    private suspend fun abc(): Pair<Long, List<Long>> {
        val templates = listOf(template("A"), template("B"), template("C"))
        val id = repo.createProgram("December")
        repo.editProgramWeeks(id) { templates.fold(it) { w, t -> w.addDay(0, t) } }
        return id to templates
    }

    private suspend fun next(id: Long) = repo.program(id).first()!!.let { p -> p.weeks().upNext(p.nextDayKey) }!!

    /** Does [dayKey]'s workout from start to finish. */
    private suspend fun finishDay(programId: Long, dayKey: Long, startedAt: Long) {
        val p = repo.program(programId).first()!!
        val t = repo.template(p.weeks().dayRefs().first { it.key == dayKey }.templateId)!!
        repo.finishWorkout(repo.sessionFromTemplate(t).copy(startedAt = startedAt, programId = programId, programDayKey = dayKey), endedAt = startedAt + 1000)
    }

    @Test fun finishingADayMakesTheOneAfterItUpNext() = runBlocking {
        val (id, templates) = abc()
        assertEquals(templates[0], next(id).templateId)
        finishDay(id, next(id).key, 1000)
        assertEquals(templates[1], next(id).templateId)
        finishDay(id, next(id).key, 2000)
        finishDay(id, next(id).key, 3000)
        assertEquals("after C it's A again", templates[0], next(id).templateId)
    }

    @Test fun doingADifferentDayCarriesOnFromIt() = runBlocking {
        val (id, templates) = abc()
        val c = repo.program(id).first()!!.weeks().dayRefs().last()
        finishDay(id, c.key, 1000)
        assertEquals("C was done while A was next: A, the day after C, comes next", templates[0], next(id).templateId)
        val b = repo.program(id).first()!!.weeks().dayRefs()[1]
        finishDay(id, b.key, 2000)
        assertEquals(templates[2], next(id).templateId)
    }

    @Test fun workoutsOutsideTheProgramDontMoveIt() = runBlocking {
        val (id, templates) = abc()
        // The same template, started on its own.
        repo.finishWorkout(repo.sessionFromTemplate(repo.template(templates[0])!!).copy(startedAt = 1000), endedAt = 2000)
        repo.finishWorkout(Session(name = "Evening Workout", startedAt = 3000), endedAt = 4000)
        assertEquals(templates[0], next(id).templateId)
    }

    @Test fun savingAFinishedWorkoutTwiceMovesItOnce() = runBlocking {
        val (id, templates) = abc()
        val a = next(id).key
        finishDay(id, a, 1000)
        finishDay(id, a, 1000)
        assertEquals(templates[1], next(id).templateId)
    }

    @Test fun onlyOneProgramIsCurrent() = runBlocking {
        val first = repo.createProgram("December")
        val second = repo.createProgram("January")
        suspend fun current() = repo.programs.first().filter { it.isCurrent }.map { it.id }
        assertEquals("the first one made is current, a later one isn't", listOf(first), current())
        repo.setCurrentProgram(second)
        assertEquals(listOf(second), current())
        assertEquals("the current one is listed first", second, repo.programs.first().first().id)
        repo.setCurrentProgram(null)
        assertEquals(emptyList<Long>(), current())
    }

    @Test fun aProgramComesBackWhereItWasLeft() = runBlocking {
        val (id, templates) = abc()
        finishDay(id, next(id).key, 1000)
        val other = repo.createProgram("January")
        repo.setCurrentProgram(other)
        repo.setCurrentProgram(id)
        assertEquals(templates[1], next(id).templateId)
    }

    @Test fun deletingATemplateTakesItsDaysOutOfEveryProgram() = runBlocking {
        val (id, templates) = abc()
        assertEquals(1, repo.programsUsing(templates[1]))
        repo.deleteTemplate(templates[1])
        assertEquals(listOf(templates[0], templates[2]), repo.program(id).first()!!.weeks().dayRefs().map { it.templateId })
        assertEquals(0, repo.programsUsing(templates[1]))
    }

    @Test fun aDayGivenItsOwnCopyNoLongerChangesWithTheOthers() = runBlocking {
        val (id, templates) = abc()
        repo.editProgramWeeks(id) { it.duplicateWeek(0) }
        val secondA = repo.program(id).first()!!.weeks()[1].days[0]
        assertEquals("both weeks use the same template until then", templates[0], secondA.templateId)
        val copy = repo.duplicateTemplate(templates[0])!!
        repo.editProgramWeeks(id) { it.setDayTemplate(secondA.key, copy) }
        val weeks = repo.program(id).first()!!.weeks()
        assertEquals(templates[0], weeks[0].days[0].templateId)
        assertEquals(copy, weeks[1].days[0].templateId)
        assertEquals("A (copy)", repo.template(copy)!!.name)
    }

    @Test fun aTemplateLeftUnnamedIsNamedByItsMuscleGroups() = runBlocking {
        val chest = repo.insertExercise(ExerciseEntity(name = "Bench", bodyPart = BodyPart.CHEST, equipment = Equipment.BARBELL))
        val arms = repo.insertExercise(ExerciseEntity(name = "Curl", bodyPart = BodyPart.ARMS, equipment = Equipment.DUMBBELL))
        val id = repo.saveTemplate(null, Session(name = " ", exercises = listOf(
            SessionExercise(exerciseId = chest, sets = List(3) { SessionSet() }), SessionExercise(exerciseId = arms, sets = List(2) { SessionSet() }),
        )))
        assertEquals("Chest & Arms", repo.template(id)!!.name)
        assertEquals("nothing to go by", "New template", repo.template(repo.saveTemplate(null, Session(name = "")))!!.name)
        assertEquals("a typed name is kept", "Workout A", repo.template(repo.saveTemplate(null, Session(name = "Workout A")))!!.name)
    }

    @Test fun programsSurviveABackupAndTheCloud() = runBlocking {
        val (id, _) = abc()
        finishDay(id, next(id).key, 1000)
        val before = repo.program(id).first()!!
        assertEquals("through the cloud's row", before, programFromCloud(before.cloudRow()))

        val manager = BackupManager(repo)
        val backup = manager.export()
        repo.deleteProgram(id)
        manager.restore(backup)
        assertEquals(before, repo.program(id).first())
        // A backup from before programs has none, and restores as before.
        val old = AppJson.encodeToString(AppJson.decodeFromString<Backup>(backup).copy(version = 5, programs = emptyList()))
        manager.restore(old)
        assertEquals(emptyList<ProgramEntity>(), repo.programs.first())
    }

    @Test fun replacingForGoodChangesTheTemplateAndSoEveryDayThatIsIt() = runBlocking {
        fun planned(id: Long, kg: Double) = SessionExercise(exerciseId = id, restSeconds = 90, sets = List(3) { SessionSet(weightKg = kg, reps = 8) })
        val upper = repo.saveTemplate(null, Session(name = "Upper", exercises = listOf(planned(1, 60.0), planned(2, 40.0))))
        val live = repo.sessionFromTemplate(repo.template(upper)!!)
        val bench = live.exercises[0].key

        // For this session only: the template keeps the bench press.
        val today = live.replaceExercise(bench, 7)
        assertEquals(listOf(7L, 2L), today.exercises.map { it.exerciseId })
        assertEquals(listOf(1L, 2L), repo.templateExercises(repo.template(upper)!!).map { it.exerciseId })

        // Then for good, on top of today's swap: it still finds the bench press's place.
        val (was, nth) = today.templateSlot(bench)!!
        assertEquals(1L to 0, was to nth)
        assertEquals(true, repo.templateHasExercise(upper, was))
        repo.swapTemplateExercise(upper, was, nth, 9)
        val kept = today.replaceExerciseForGood(bench, 9)
        assertNull(kept.exercises[0].swappedFrom)
        val saved = repo.templateExercises(repo.template(upper)!!)
        assertEquals(listOf(9L, 2L), saved.map { it.exerciseId })
        assertEquals("the plan stays, without the old exercise's weights", listOf(8, 8, 8), saved[0].sets.map { it.reps })
        assertEquals(listOf<Double?>(null, null, null), saved[0].sets.map { it.weightKg })
        assertEquals(90, saved[0].restSeconds)
        assertEquals("the other exercise is untouched", listOf(40.0, 40.0, 40.0), saved[1].sets.map { it.weightKg })

        // An exercise added during the workout has no place in the template to change.
        assertEquals(false, repo.templateHasExercise(upper, 55))
        // Picking the planned exercise again undoes today's swap.
        assertNull(today.replaceExercise(bench, 1).exercises[0].swappedFrom)
    }

    @Test fun theSameExerciseTwiceInATemplateSwapsTheOneReplaced() {
        val template = listOf(SessionExercise(key = 1, exerciseId = 5), SessionExercise(key = 2, exerciseId = 6), SessionExercise(key = 3, exerciseId = 5))
        val live = Session(name = "A", exercises = template)
        val (was, nth) = live.templateSlot(3)!!
        assertEquals(listOf(5L, 6L, 8L), template.withExerciseSwapped(was, nth, 8)!!.map { it.exerciseId })
        assertNull(template.withExerciseSwapped(99, 0, 8))
    }
}
