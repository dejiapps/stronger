package app.stronger.wear

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchExercise
import app.stronger.wearlink.WatchSet
import app.stronger.wearlink.WatchSetTimer
import app.stronger.wearlink.WatchStart
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchSummary
import app.stronger.wearlink.WatchTracking
import app.stronger.wearlink.WatchValues
import app.stronger.wearlink.WatchWorkout
import app.stronger.wearlink.WatchUpdateStep
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The phone, made up: a workout that never changes, and taps that go nowhere (or fail, to show that). */
class FakePhone(workout: WatchWorkout?, private val reachable: Boolean = true, starts: WatchStartList? = null, summary: WatchSummary? = null) : PhoneLink {
    override val workout = MutableStateFlow(workout)
    override val loaded = MutableStateFlow(true)
    override val starts = MutableStateFlow(starts)
    override val summary = MutableStateFlow(summary)
    val sent = mutableListOf<WatchCommand>()
    override suspend fun send(command: WatchCommand): Boolean = reachable.also { if (it) sent += command }
}

const val NOW = 1_700_000_000_000L

/** A Push workout, two sets into the bench press. */
fun sampleWorkout(unit: String = "kg") = WatchWorkout(
    name = "Push",
    exercises = listOf(
        WatchExercise(
            key = 1, name = "Bench Press (Barbell)", unit = unit, step = if (unit == "kg") 2.5 else 5.0,
            sets = listOf(
                WatchSet(key = 10, done = true, type = "W", values = WatchValues(weight = 40.0, reps = 10)),
                WatchSet(key = 11, done = true, values = WatchValues(weight = 62.5, reps = 8)),
                WatchSet(key = 12, hint = WatchValues(weight = 62.5, reps = 8)),
                WatchSet(key = 13, hint = WatchValues(weight = 62.5, reps = 8)),
            ),
        ),
        WatchExercise(key = 2, name = "Incline Bench Press (Dumbbell)", unit = unit, sets = List(3) { WatchSet(key = 20L + it, hint = WatchValues(weight = 22.5, reps = 10)) }),
        WatchExercise(key = 3, name = "Pull Up", tracking = WatchTracking.REPS, sets = List(3) { WatchSet(key = 30L + it, hint = WatchValues(reps = 9)) }),
        WatchExercise(key = 4, name = "Plank", tracking = WatchTracking.DURATION, sets = List(2) { WatchSet(key = 40L + it, hint = WatchValues(seconds = 45)) }),
    ),
    nextExKey = 1,
)

/** The same workout from a phone that can finish it: 40 minutes in, with a minute's pause behind it. */
fun finishableWorkout(unit: String = "kg") = sampleWorkout(unit).copy(canFinish = true, startedAt = NOW - 41 * 60_000L, pausedMs = 60_000)

/** [finishableWorkout] with every set ticked. */
fun allDone(w: WatchWorkout = finishableWorkout()) = w.copy(exercises = w.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = true, values = it.filled, hint = null) }) }, nextExKey = null)

/** What a phone on a program offers: its next day, the templates, an empty workout. */
val sampleStarts = WatchStartList(listOf(
    WatchStart("p:1:3:11", "Pull", "Week 2 of 4", upNext = true),
    WatchStart("t:10", "Push", "5 exercises"),
    WatchStart("t:11", "Pull", "6 exercises"),
    WatchStart("t:12", "Legs", "5 exercises"),
    WatchStart("t:13", "Conditioning", "Pool · draws 4 of 9"),
    WatchStart(WatchStartList.EMPTY, "Empty workout"),
))

val sampleSummary = WatchSummary(name = "Push", finishedAt = NOW - 5_000, durationSeconds = 40 * 60 + 12, sets = 12, volume = 5240.0, unit = "kg", records = 2)

/** Lets a test draw in a plain activity, which isn't in the app's manifest. */
class PlainActivity : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
    }
}

/**
 * Saves a PNG of a watch screen on a made-up workout, with no watch or emulator. Not a real test: skipped
 * unless SHOT_OUT is set. Use scripts/watch-screenshot.sh.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class WatchScreenshot {
    @get:Rule(order = 0) val plainActivity = PlainActivity()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun save() {
        val out = System.getenv("SHOT_OUT")
        assumeTrue("only for scripts/watch-screenshot.sh", !out.isNullOrEmpty())
        if (System.getenv("SHOT_SIZE") == "large") RuntimeEnvironment.setQualifiers("w225dp-h225dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
        compose.mainClock.autoAdvance = false
        val w = sampleWorkout(System.getenv("SHOT_UNIT").orEmpty().ifEmpty { "kg" })
        val screen = System.getenv("SHOT_SCREEN").orEmpty().ifEmpty { "set" }
        val phone = when (screen) {
            "none", "updating", "update-allow", "update-confirm", "update-failed" -> FakePhone(null)
            "start" -> FakePhone(null, starts = sampleStarts)
            "start-empty" -> FakePhone(null, starts = WatchStartList(listOf(sampleStarts.items.last())))
            "finish" -> FakePhone(allDone(finishableWorkout(w.exercises.first().unit)))
            "finish-early" -> FakePhone(finishableWorkout(w.exercises.first().unit).copy(nextExKey = null))
            "suspect" -> FakePhone(allDone().copy(suspects = 1))
            "summary" -> FakePhone(null, starts = sampleStarts, summary = sampleSummary)
            "set", "sets", "heart", "heart-ask" -> FakePhone(w)
            "rest-heart" -> FakePhone(w.copy(restEndsAt = NOW + 105_000, restTotalSeconds = 150))
            "rest" -> FakePhone(w.copy(restEndsAt = NOW + 105_000, restTotalSeconds = 150))
            "reps" -> FakePhone(w.copy(nextExKey = 3))
            "timed" -> FakePhone(w.copy(nextExKey = 4))
            "timing" -> FakePhone(w.copy(nextExKey = 4, setTimer = WatchSetTimer(4, 40, startedAt = NOW - 32_000, targetSeconds = 45)))
            "done" -> FakePhone(w.copy(exercises = w.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = true, values = it.filled, hint = null) }) }, nextExKey = null))
            "unreachable" -> FakePhone(w, reachable = false)
            else -> error("no screen \"$screen\"")
        }
        val update = NoSelfUpdate(
            when (screen) {
                "updating" -> UpdateScreen(WatchUpdateStep.INSTALLING)
                "update-allow" -> UpdateScreen(WatchUpdateStep.NEEDS_PERMISSION)
                "update-confirm" -> UpdateScreen(WatchUpdateStep.NEEDS_CONFIRM)
                "update-failed" -> UpdateScreen(WatchUpdateStep.FAILED, "The file is signed with a different key than the watch app.")
                else -> null
            },
        )
        val heart = when (screen) {
            "heart", "rest-heart" -> NoHeartRate(bpm = 128)
            "heart-ask" -> NoHeartRate(asking = true)
            else -> NoHeartRate()
        }
        compose.setContent { WatchApp(phone, clock = { NOW }, update = update, heart = heart) }
        settle()
        for (tap in System.getenv("SHOT_TAPS").orEmpty().split('\n').filter { it.isNotBlank() }) {
            compose.onNodeWithText(tap, substring = true).performClick()
            settle()
        }
        captureScreenRoboImage(File(out!!), RoborazziOptions(taskType = RoborazziTaskType.Record, recordOptions = RoborazziOptions.RecordOptions(applyDeviceCrop = true)))
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }
}
