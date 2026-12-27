package app.stronger.ui

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.stronger.AppUi
import app.stronger.MainActivity
import app.stronger.StrongerApp
import app.stronger.data.DistanceUnit
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Cardio in miles in the real app: what was saved in km shows in miles, and miles typed are saved as km.
 * With SHOT_DIR set, saves a picture of the workout in each unit.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class MilesUiTest : AppUi() {
    private fun shown(text: String) = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().size

    private fun shot(name: String) = System.getenv("SHOT_DIR")?.let {
        captureScreenRoboImage(File(it, "$name.png"), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun distancesShowAndAreTypedInMiles() {
        offline()
        compose.mainClock.autoAdvance = false
        val c = ApplicationProvider.getApplicationContext<StrongerApp>().container.also { settle() }
        val run = await {
            if (c.db.exercises().all().isEmpty()) { c.settings.setSeedVersion(0); c.repo.seedIfNeeded() }
            c.db.exercises().all().first { it.name == "Running" }.id
        }
        fun session(day: Long, set: SessionSet) = Session(
            name = "Cardio", startedAt = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(day), exercises = listOf(SessionExercise(key = 1, exerciseId = run, sets = listOf(set))),
        )
        try {
            await { session(3, SessionSet(key = 2, distanceKm = 5.0, seconds = 1800, done = true)).let { c.repo.finishWorkout(it, it.startedAt + 1_800_000) } }
            c.active.start(session(0, SessionSet(key = 2)))
            ActivityScenario.launch(MainActivity::class.java)
            load()
            tap("Cardio")
            shot("km")
            assertEquals("last time, the best and the history underneath, in km", 3, shown("5 km"))

            await { c.settings.update { it.copy(distanceUnit = DistanceUnit.MI) } }
            settle()
            assertEquals("all in miles", 3, shown("3.11 mi"))
            assertEquals(0, shown("5 km"))

            compose.onAllNodes(hasSetTextAction() and hasContentDescription("distance", substring = true))[0].performTextReplacement("2")
            settle()
            assertEquals("two miles are saved as km", 3.218688, c.active.session.value!!.exercises.single().sets.single().distanceKm!!, 1e-6)
            assertEquals("and still read 2, in the row and in the bar at the bottom", 2, compose.onAllNodes(hasSetTextAction() and hasText("2")).fetchSemanticsNodes().size)
            shot("mi")
        } finally {
            await { c.settings.update { it.copy(distanceUnit = DistanceUnit.KM) } }
            distanceUnit = DistanceUnit.KM
        }
    }
}
