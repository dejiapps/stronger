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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The live workout's pages: one exercise each, turning by themselves as sets are ticked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class WorkoutPagesUiTest : AppUi() {
    private val bench = "Bench Press (Barbell)"
    private val squat = "Squat (Barbell)"
    private val curl = "Bicep Curl (Dumbbell)"

    private fun shown(text: String) = compose.onAllNodes(hasText(text) or hasContentDescription(text)).fetchSemanticsNodes().size

    /** Whose page is up: the exercise whose first set can be ticked or unticked. */
    private fun onPage(name: String) = shown("Complete $name set 1") + shown("Mark $name set 1 not done") > 0

    /** A live workout of Bench and Squat as a superset of two sets each, then Curl with one, opened. */
    private fun workout(autoAdvance: Boolean = true, effort: Boolean = false): AppContainer {
        offline()
        compose.mainClock.autoAdvance = false
        val c = ApplicationProvider.getApplicationContext<StrongerApp>().container
        settle()
        val ids = await {
            c.settings.update { it.copy(autoAdvance = autoAdvance, trackEffort = effort) }
            if (c.db.exercises().all().isEmpty()) { c.settings.setSeedVersion(0); c.repo.seedIfNeeded() }
            c.db.exercises().all()
        }.associate { it.name to it.id }
        fun ex(key: Long, name: String, sets: Int, superset: Int? = null) = SessionExercise(
            key = key, exerciseId = ids.getValue(name), supersetId = superset,
            sets = List(sets) { SessionSet(key = key * 100 + it, weightKg = 20.0, reps = 8) },
        )
        c.active.start(Session(name = "Pages", startedAt = System.currentTimeMillis(), exercises = listOf(ex(1, bench, 2, 1), ex(2, squat, 2, 1), ex(3, curl, 1))))
        ActivityScenario.launch(MainActivity::class.java)
        load()
        tap("Pages")
        return c
    }

    private fun tick(name: String, set: Int) {
        tap("Complete $name set $set")
        settle(40)
    }

    @Test fun aSupersetGoesBackAndForthThenOnToTheNextExercise() {
        val c = workout()
        assertEquals("opens on the first exercise", true, onPage(bench))
        assertEquals("one exercise a page", false, onPage(squat))
        tick(bench, 1)
        assertEquals("on to the superset's other exercise", true, onPage(squat))
        assertEquals("with no rest yet", null, c.active.session.value!!.restEndsAt)
        tick(squat, 1)
        assertEquals("back for the second round", true, onPage(bench))
        assertEquals("and the round's rest has started", true, c.active.session.value!!.restEndsAt != null)
        tick(bench, 2)
        tick(squat, 2)
        assertEquals("the superset's done: the next exercise", true, onPage(curl))
        tick(curl, 1)
        assertEquals("nothing left, so it stays", true, onPage(curl))
    }

    @Test fun theOverviewListsEveryExerciseAndGoesToTheOneTapped() {
        workout(autoAdvance = false)
        tick(bench, 1)
        assertEquals("the setting keeps it where it is", true, onPage(bench))
        tap("Overview")
        assertEquals(1, shown("Pages"))
        assertEquals(1, shown("$bench, 1 of 2 sets done"))
        assertEquals(1, shown("$curl, 0 of 1 set done"))
        tap("$curl, 0 of 1 set done")
        settle(120)
        assertEquals(labels().toString(), true, onPage(curl))
    }

    @Test fun theBarAtTheBottomEntersAndCompletesTheNextSet() {
        val c = workout()
        fun set(ex: Int, n: Int) = c.active.session.value!!.exercises[ex].sets[n]
        assertEquals(1, shown("$bench · set 1 of 2"))
        tap("More weight")
        tap("Fewer reps")
        settle(5)
        assertEquals("plus adds the usual step", 22.5, set(0, 0).weightKg!!, 0.001)
        assertEquals("minus takes a rep off", 7, set(0, 0).reps)
        tap("Complete")
        settle(40)
        assertEquals("the first set is ticked", true, set(0, 0).done)
        assertEquals("and it has moved on, the bar with it", 1, shown("$squat · set 1 of 2"))
        tap("Complete")
        settle(40)
        assertEquals("back on the first exercise, at its second set", 1, shown("$bench · set 2 of 2"))
        assertEquals(false, set(0, 1).done)
        tap("Comment")
        settle(5)
        assertEquals(1, shown("Comment on $bench"))
        tap("Cancel")
        settle(5)
        tap("Overview")
        settle(40)
        assertEquals("no bar on the overview", 0, shown("Complete"))
    }

    @Test fun theBarAsksForRepsLeftAndLetsItBeChanged() {
        val c = workout(autoAdvance = false, effort = true)
        fun rir() = c.active.session.value!!.exercises[0].sets[0].rir
        assertEquals("nothing to ask before a set is ticked", 0, shown("2 reps in reserve"))
        tap("Complete")
        settle(40)
        assertEquals("asked under the set and in the bar", 2, shown("2 reps in reserve"))
        tap("2 reps in reserve")
        settle(20)
        assertEquals(2, rir())
        assertEquals("answered, so both fold away", 0, shown("3 reps in reserve"))
        tap("Set 1 · 2 left")
        settle(20)
        assertEquals("the bar's top line opens it again", 2, shown("3 reps in reserve"))
        tap("3 reps in reserve")
        settle(20)
        assertEquals(3, rir())
        assertEquals(1, shown("Set 1 · 3 left"))
    }
}
