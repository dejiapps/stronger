package app.stronger.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.stronger.AppContainer
import app.stronger.AppUi
import app.stronger.MainActivity
import app.stronger.StrongerApp
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import app.stronger.data.dayRefs
import app.stronger.data.weeks
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app, touched: building a program from the Workout tab and following it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class ProgramUiTest : AppUi() {
    private fun shown(text: String) = compose.onAllNodes(hasText(text) or hasContentDescription(text)).fetchSemanticsNodes().size

    /** The app open on the Workout tab, with templates Upper and Lower of one exercise each. */
    private fun start(): AppContainer {
        offline()
        compose.mainClock.autoAdvance = false
        val c = ApplicationProvider.getApplicationContext<StrongerApp>().container.also { settle() }
        await {
            if (c.db.exercises().all().isEmpty()) { c.settings.setSeedVersion(0); c.repo.seedIfNeeded() }
            val ids = c.db.exercises().all().associate { it.name to it.id }
            var key = 1L
            for ((name, lift) in listOf("Upper" to "Bench Press (Barbell)", "Lower" to "Squat (Barbell)")) {
                c.repo.saveTemplate(null, Session(name = name, exercises = listOf(
                    SessionExercise(key = key++, exerciseId = ids.getValue(lift), sets = List(2) { SessionSet(key = key++, weightKg = 50.0, reps = 5) }),
                )))
            }
        }
        ActivityScenario.launch(MainActivity::class.java)
        load()
        return c
    }

    @Test fun aProgramTakesTheTemplatesPlaceAndFollowsWhatYouFinish() {
        val c = start()
        // Without a program the tab is as it was: the templates, and a way to programs.
        assertEquals(1, shown("Templates"))
        assertEquals(1, shown("Upper"))
        tap("Programs")
        assertEquals(1, shown("No programs yet"))

        tap("Create a program")
        assertEquals(1, shown("Week 1"))
        tap("Add day to week 1"); tap("Upper")
        tap("Add day to week 1"); tap("Lower")
        val program = await { c.repo.programs.first().single() }
        assertEquals("the first program is the one you're doing", true, program.isCurrent)
        assertEquals(2, await { c.repo.program(program.id).first()!!.weeks().dayRefs().size })

        tap("Back"); tap("Back")
        assertEquals("the program has the templates' place", 1, shown("Program"))
        assertEquals(1, shown("Next up · Day 1"))
        assertEquals("the templates are a tap away", 1, shown("Templates"))

        // Finishing day 1 makes day 2 next.
        tap("Start workout")
        val live = c.active.session.value!!
        assertEquals("Upper", live.name)
        assertEquals(program.id, live.programId)
        await {
            c.active.update { s -> s.copy(exercises = s.exercises.map { ex -> ex.copy(sets = ex.sets.map { it.copy(done = true) }) }) }
            c.active.finish()
        }
        settle()
        tap("Done")
        assertEquals(1, shown("Next up · Day 2"))
        assertEquals("day 1 is ticked off", 1, shown("Done"))

        // The program's name opens every week, to do a different day: day 1 again, though day 2 is next.
        tap("Unnamed program")
        assertEquals(1, shown("Week 1 · This week"))
        assertEquals(1, shown("Day 2 · Next up"))
        tap("Start week 1, day 1")
        val again = c.active.session.value!!
        assertEquals("Upper", again.name)
        assertEquals(program.id, again.programId)
    }

    @Test fun replacingAnExerciseInAProgramWorkoutAsksForHowLong() {
        val c = start()
        val ids = await { c.db.exercises().all().associate { it.name to it.id } }
        val upper = await { c.repo.templates.first().first { it.name == "Upper" } }
        fun saved() = await { c.repo.templateExercises(c.repo.template(upper.id)!!).map { it.exerciseId } }
        tap("Programs"); tap("Create a program")
        tap("Add day to week 1"); tap("Upper")
        tap("Back"); tap("Back")
        tap("Start workout")

        // Just this session: the workout changes, the program's workout doesn't.
        tap("Bench Press (Barbell) options"); tap("Replace exercise"); tap("Bench Press (Dumbbell)")
        assertEquals(1, shown("Replace for how long?"))
        tap("Just this session")
        settle()
        assertEquals(listOf(ids.getValue("Bench Press (Dumbbell)")), c.active.session.value!!.exercises.map { it.exerciseId })
        assertEquals(listOf(ids.getValue("Bench Press (Barbell)")), saved())

        // Every time: both do, from the exercise the program had there.
        tap("Bench Press (Dumbbell) options"); tap("Replace exercise"); tap("Incline Bench Press (Barbell)")
        tap("Every time")
        settle()
        assertEquals(listOf(ids.getValue("Incline Bench Press (Barbell)")), c.active.session.value!!.exercises.map { it.exerciseId })
        assertEquals(listOf(ids.getValue("Incline Bench Press (Barbell)")), saved())
    }

    @Test fun replacingAnExerciseInATemplateWorkoutAsksToo() {
        val c = start()
        val ids = await { c.db.exercises().all().associate { it.name to it.id } }
        val upper = await { c.repo.templates.first().first { it.name == "Upper" } }
        tap("Upper"); tap("Start workout")
        assertEquals(null, c.active.session.value!!.programId)
        tap("Bench Press (Barbell) options"); tap("Replace exercise"); tap("Bench Press (Dumbbell)")
        assertEquals(1, shown("Replace for how long?"))
        tap("Every time")
        settle()
        assertEquals(listOf(ids.getValue("Bench Press (Dumbbell)")), await { c.repo.templateExercises(c.repo.template(upper.id)!!).map { it.exerciseId } })
    }
}
