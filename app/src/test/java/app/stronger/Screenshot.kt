package app.stronger

import androidx.activity.BackEventCompat
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.stronger.data.ExerciseEntity
import app.stronger.data.MeasureKind
import app.stronger.data.ProgramWeek
import app.stronger.data.addDay
import app.stronger.data.weeks
import kotlinx.coroutines.flow.first
import app.stronger.data.MeasurementEntity
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import app.stronger.ui.theme.phoneDarkScheme
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import android.os.Looper
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opens the real app on made-up workouts, taps through it and saves a PNG, with no phone or emulator.
 * Not a real test: skipped unless SHOT_OUT is set. Use scripts/screenshot.sh.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-420dpi")
class Screenshot : AppUi() {
    @Test fun save() {
        val out = System.getenv("SHOT_OUT")
        assumeTrue("only for scripts/screenshot.sh", !out.isNullOrEmpty())
        offline()
        if (System.getenv("SHOT_DARK") == "1") {
            RuntimeEnvironment.setQualifiers("+night")
            val palette = System.getenv("SHOT_PALETTE").orEmpty().ifEmpty { "purple" }
            phoneDarkScheme = { phonePalettes[palette] ?: error("no palette \"$palette\", only ${phonePalettes.keys}") }
        }
        compose.mainClock.autoAdvance = false

        val container = ApplicationProvider.getApplicationContext<StrongerApp>().container
        settle()
        var seeded = false
        CoroutineScope(Dispatchers.Main).launch {
            sampleWorkouts(container)
            // The newest workout as if the watch had measured it.
            if (System.getenv("SHOT_HEART") == "1") container.repo.workouts.first().maxByOrNull { it.startedAt }?.let { container.repo.saveWatchHeart(it.startedAt, 92, 124, 158) }
            seeded = true
        }
        while (!seeded) settle(1)
        if (System.getenv("SHOT_UPDATE") == "1") saveNewerRelease(container)
        System.getenv("SHOT_WATCH")?.takeIf { it.isNotEmpty() }?.let { pairWatch(container, it) }

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        load()
        val taps = System.getenv("SHOT_TAPS").orEmpty().split('\n').filter { it.isNotBlank() }
        val arrive = System.getenv("SHOT_ARRIVE")?.toLongOrNull()
        taps.forEachIndexed { i, label -> tap(label, settle = arrive == null || i < taps.lastIndex) }
        // The last tap's screen, caught this far into arriving.
        arrive?.let { ms ->
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(ms)
        }
        // Scrolls down to a row and a little past it, so it is whole.
        System.getenv("SHOT_SHOW")?.takeIf { it.isNotEmpty() }?.let { text ->
            val lists = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollBy))
            fun down() { for (i in lists.fetchSemanticsNodes().indices) lists[i].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 600f) }; load() }
            var pages = 0
            while (compose.onAllNodes(androidx.compose.ui.test.hasText(text, substring = true)).fetchSemanticsNodes().isEmpty()) { check(pages++ < 30) { "nothing says \"$text\"" }; down() }
            down()
        }
        System.getenv("SHOT_HOLD")?.takeIf { it.isNotEmpty() }?.let { hold(it, System.getenv("SHOT_DRAG")?.toFloatOrNull() ?: 0f, System.getenv("SHOT_SWIPE")?.toFloatOrNull() ?: 0f) }
        System.getenv("SHOT_BACK")?.toLongOrNull()?.let { ms ->
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            shadowOf(Looper.getMainLooper()).idle()
            // One frame to start the animation, then the rest.
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(ms)
        }
        // The back gesture, held with the finger this far across (0 to 100).
        System.getenv("SHOT_BACK_SWIPE")?.toFloatOrNull()?.let { percent ->
            fun event(progress: Float) = BackEventCompat(0f, 900f, progress, BackEventCompat.EDGE_LEFT)
            scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackStarted(event(0f)) }
            repeat(10) { step ->
                scenario.onActivity { it.onBackPressedDispatcher.dispatchOnBackProgressed(event(percent / 100 * (step + 1) / 10)) }
                shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(50)
            }
        }
        // What the app says when a cloud sync ends, a moment after it has.
        System.getenv("SHOT_SYNC")?.takeIf { it.isNotEmpty() }?.let { how ->
            val result = if (how == "failed") app.stronger.data.SyncResult.Failed("No connection") else app.stronger.data.SyncResult.Done(sent = 3)
            result.toast()?.let { container.toaster.show(it) }
            shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(600)
        }
        captureScreenRoboImage(File(out!!), RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private suspend fun sampleWorkouts(c: AppContainer) {
        val byName = c.db.exercises().all().associateBy { it.name }
        val plans = listOf(
            "Push" to listOf("Bench Press (Barbell)" to 60.0, "Incline Bench Press (Dumbbell)" to 22.5, "Push Up" to null),
            "Pull" to listOf("Deadlift (Barbell)" to 100.0, "Pull Up" to null, "Bicep Curl (Dumbbell)" to 12.5),
            "Legs" to listOf("Squat (Barbell)" to 80.0, "Leg Press" to 140.0, "Leg Extension (Machine)" to 45.0),
        )
        // One machine with nothing written on its plates: the first time in kg, then counted in plates.
        val unmarked = byName.getValue("Leg Extension (Machine)").id
        val machine = c.repo.addMachine("Black machine")
        val day = 24 * 60 * 60_000L
        val now = System.currentTimeMillis()
        for (n in 11 downTo 0) {
            val (name, lifts) = plans[n % plans.size]
            val start = now - n * 2 * day - 3 * 60 * 60_000L
            var key = 1L
            val session = Session(name = name, startedAt = start, exercises = lifts.mapNotNull { (lift, kg) ->
                val e = byName[lift] ?: return@mapNotNull null
                val onMachine = e.id == unmarked && n < 9
                SessionExercise(key = key++, exerciseId = e.id, machineId = machine.takeIf { onMachine }, sets = List(3) { i ->
                    if (onMachine) SessionSet(key = key++, plates = 8.0 - n / 3, reps = 10 - i, done = true)
                    else SessionSet(key = key++, weightKg = kg?.plus((11 - n) * 1.25), reps = 10 - i, done = true)
                })
            })
            c.repo.finishWorkout(session, endedAt = start + (48 + n) * 60_000L)
        }
        c.repo.setCurrentMachine(unmarked, machine)
        val long = listOf(
            "Bench Press (Barbell)", "Squat (Barbell)", "Deadlift (Barbell)", "Pull Up", "Incline Bench Press (Dumbbell)",
            "Leg Press", "Bicep Curl (Dumbbell)", "Leg Extension (Machine)", "Push Up",
        )
        var key = 1L
        c.repo.saveTemplate(null, Session(name = "Full Body", exercises = long.mapNotNull { byName[it] }.map { e ->
            SessionExercise(key = key++, exerciseId = e.id, sets = List(3) { SessionSet(key = key++, reps = 8) })
        }))
        if (System.getenv("SHOT_PROGRAM") == "1") sampleProgram(c, byName)
        for (n in 6 downTo 0) c.repo.saveMeasurement(MeasurementEntity(kind = MeasureKind.WEIGHT, takenAt = now - n * 7 * day, value = 78.0 - (6 - n) * 0.4))
    }

    /** A current program of four weeks of Upper, Lower and Cardio, two workouts into its second week. */
    private suspend fun sampleProgram(c: AppContainer, byName: Map<String, ExerciseEntity>) {
        var key = 1000L
        suspend fun template(name: String, lifts: List<String>) = c.repo.saveTemplate(null, Session(name = name, exercises = lifts.mapNotNull { byName[it] }.map { e ->
            SessionExercise(key = key++, exerciseId = e.id, sets = List(3) { SessionSet(key = key++, reps = 8) })
        }))
        val days = listOf(
            template("Workout A · Upper", listOf("Bench Press (Barbell)", "Pull Up", "Incline Bench Press (Dumbbell)", "Bicep Curl (Dumbbell)")),
            template("Workout B · Lower", listOf("Squat (Barbell)", "Deadlift (Barbell)", "Leg Press", "Leg Extension (Machine)")),
            template("Workout C · Cardio", listOf("Running", "Cycling")),
        )
        val id = c.repo.createProgram("December")
        c.repo.updateProgram(id) { it.copy(notes = "Upper, lower and cardio, three days a week.") }
        c.repo.editProgramWeeks(id) { List(4) { ProgramWeek() }.let { weeks -> (0..3).fold(weeks) { w, i -> days.fold(w) { acc, t -> acc.addDay(i, t) } } } }
        c.repo.setCurrentProgram(id)
        // Week 2's Workout A was the last one done: B is up next.
        c.repo.program(id).first()!!.weeks()[1].days[1].let { c.repo.setNextProgramDay(id, it.key) }
    }
}

/** A made-up watch, for the "Watch app" row in settings: one version behind this build unless [state] says otherwise. */
private fun pairWatch(container: AppContainer, state: String) {
    val u = container.watchUpdater
    fun known(code: Long) = app.stronger.watch.WatchAppState.Known(app.stronger.wearlink.WatchInfo(code, if (code == u.phoneCode) u.phoneVersion else "1.0.27", canUpdate = true), "watch")
    u.watch.value = when (state) {
        "old" -> app.stronger.watch.WatchAppState.Silent
        "behind", "sending" -> known(u.phoneCode - 1)
        "current" -> known(u.phoneCode)
        else -> error("no watch state \"$state\"")
    }
    if (state == "sending") u.state.value = app.stronger.watch.WatchUpdateState.Sending(0.42f)
}
