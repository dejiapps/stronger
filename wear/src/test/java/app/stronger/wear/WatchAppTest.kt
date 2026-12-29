package app.stronger.wear

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.stronger.wearlink.WatchAction
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchSet
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchUpdateStep
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Taps on the watch screens, against a made-up phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w192dp-h192dp-small-notlong-round-watch-xhdpi-keyshidden-nonav")
class WatchAppTest {
    @get:Rule(order = 0) val plainActivity = PlainActivity()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<ComponentActivity>()

    @Before fun holdTheClock() { compose.mainClock.autoAdvance = false }

    private fun show(phone: FakePhone) {
        compose.setContent { WatchApp(phone, clock = { NOW }) }
        settle()
    }

    /** A tap's changes reach the screen on the frame after they are heard of, and the clock only moves when told to. */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun tap(text: String) { compose.onNodeWithText(text, substring = true).performClick(); settle() }
    private fun press(label: String) { compose.onNodeWithContentDescription(label).performClick(); settle() }

    @Test fun withNoWorkoutItSaysWhereToStartOne() {
        show(FakePhone(null))
        compose.onNodeWithText("No workout running").assertExists()
        compose.onNodeWithText("Start one on your phone").assertExists()
    }

    @Test fun doneSendsOnlyTheNumbersThatWereChanged() {
        val phone = FakePhone(sampleWorkout())
        show(phone)
        compose.onNodeWithText("Set 3 of 4", substring = true).assertExists()
        tap("Done")
        assertEquals("left alone, both are the phone's to fill in", listOf(WatchCommand(WatchAction.TICK, 1, 12)), phone.sent)
    }

    @Test fun plusAndMinusChangeTheNumberThatIsPickedOut() {
        val phone = FakePhone(sampleWorkout())
        show(phone)
        // Reps are picked out to begin with.
        press("More"); press("More"); press("Less")
        compose.onNodeWithText("9").assertExists()
        tap("62.5")
        press("More")
        compose.onNodeWithText("65").assertExists()
        tap("Done")
        assertEquals(listOf(WatchCommand(WatchAction.TICK, 1, 12, weight = 65.0, reps = 9)), phone.sent)
        // Until the phone answers, a second tap does nothing.
        compose.onNodeWithText("Done").assertIsNotEnabled()
    }

    @Test fun aSetWithNothingToLogCantBeTicked() {
        val w = sampleWorkout()
        val blank = w.copy(exercises = w.exercises.map { e -> e.copy(sets = e.sets.map { WatchSet(key = it.key) }) })
        show(FakePhone(blank))
        compose.onNodeWithText("Done").assertIsNotEnabled()
        press("More")
        compose.onNodeWithText("Done").assertIsEnabled()
    }

    @Test fun theRestScreenMovesAndSkipsTheRest() {
        val phone = FakePhone(sampleWorkout().copy(restEndsAt = NOW + 105_000, restTotalSeconds = 150))
        show(phone)
        compose.onNodeWithText("1:45").assertExists()
        press("15 seconds more"); press("15 seconds less"); tap("Skip")
        assertEquals(listOf(WatchAction.REST_ADD, WatchAction.REST_SUB, WatchAction.REST_SKIP), phone.sent.map { it.action })
    }

    @Test fun aRestThatIsOverGivesWayToTheNextSet() {
        show(FakePhone(sampleWorkout().copy(restEndsAt = NOW - 1, restTotalSeconds = 150)))
        compose.onNodeWithText("Done").assertExists()
    }

    @Test fun theListOfSetsUnticksAndAdds() {
        val phone = FakePhone(sampleWorkout())
        show(phone)
        tap("Set 3 of 4")
        tap("2 · 62.5 kg × 8")
        // The button for adding a set comes up from the bottom edge at the end of the list.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(4)
        settle()
        tap("Add set")
        assertEquals(listOf(WatchCommand(WatchAction.UNTICK, 1, 11), WatchCommand(WatchAction.ADD_SET, 1)), phone.sent)
    }

    @Test fun itSaysWhenThePhoneIsOutOfReach() {
        show(FakePhone(sampleWorkout(), reachable = false))
        tap("Done")
        compose.onNodeWithText("Can't reach the phone", substring = true).assertExists()
    }

    // ---- Starting and finishing ----

    private fun tapExactly(text: String) { compose.onNodeWithText(text).performClick(); settle() }
    private fun scrollToTheEnd(items: Int) { compose.onNode(hasScrollToIndexAction()).performScrollToIndex(items); settle() }

    @Test fun aWorkoutIsStartedFromTheList() {
        val phone = FakePhone(null, starts = sampleStarts)
        show(phone)
        compose.onNodeWithText("Start a workout").assertExists()
        compose.onNodeWithText("Up next · Week 2 of 4").assertExists()
        tapExactly("Push")
        assertEquals(listOf(WatchCommand(WatchAction.START, key = "t:10")), phone.sent)
        compose.onNodeWithText("Starting…").assertExists()
        // The phone's answer is the workout itself.
        phone.workout.value = finishableWorkout()
        settle()
        compose.onNodeWithText("Set 3 of 4", substring = true).assertExists()
    }

    @Test fun anEmptyWorkoutIsStartedFromTheBottomEdge() {
        val phone = FakePhone(null, starts = sampleStarts)
        show(phone)
        scrollToTheEnd(sampleStarts.items.size - 1)
        tapExactly("Empty")
        assertEquals(listOf(WatchCommand(WatchAction.START, key = WatchStartList.EMPTY)), phone.sent)
    }

    @Test fun aStartThatDoesNotReachThePhoneSaysSo() {
        show(FakePhone(null, reachable = false, starts = sampleStarts))
        tapExactly("Push")
        compose.onNodeWithText("Can't reach the phone").assertExists()
        compose.onNodeWithText("Push").assertExists()
    }

    @Test fun anOlderPhoneIsNotAskedToFinish() {
        // As Stronger 1.0.27 sends it: nothing says it can finish, so nothing here offers to.
        show(FakePhone(sampleWorkout().copy(nextExKey = null)))
        compose.onNodeWithContentDescription("Page 1 of 4").assertExists()
        compose.onNodeWithText("Finish").assertDoesNotExist()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
    }

    @Test fun finishingAsksFirstAndShowsHowItWent() {
        val phone = FakePhone(finishableWorkout().copy(nextExKey = null), starts = sampleStarts)
        show(phone)
        compose.onNodeWithContentDescription("Page 5 of 5").assertExists()
        compose.onNodeWithText("40:00 · 2 of 12 sets").assertExists()
        tapExactly("Finish")
        compose.onNodeWithText("Finish workout?").assertExists()
        compose.onNodeWithText("10 unfinished sets will be left out.").assertExists()
        tapExactly("Keep going")
        assertEquals(emptyList<WatchCommand>(), phone.sent)
        tapExactly("Finish")
        tapExactly("Finish")
        assertEquals(listOf(WatchCommand(WatchAction.FINISH)), phone.sent)
        // The phone saves it: the workout goes, and its summary comes.
        phone.workout.value = null
        settle()
        compose.onNodeWithText("Saving…").assertExists()
        phone.summary.value = sampleSummary
        settle()
        compose.onNodeWithText("Workout saved").assertExists()
        compose.onNodeWithText("40:12 · 12 sets").assertExists()
        compose.onNodeWithText("5,240 kg · 2 records").assertExists()
        tapExactly("Done")
        compose.onNodeWithText("Start a workout").assertExists()
    }

    @Test fun withEverySetDoneItSaysSo() {
        show(FakePhone(allDone()))
        tapExactly("Finish")
        compose.onNodeWithText("Everything's ticked off.").assertExists()
    }

    @Test fun withNothingTickedThereIsNothingToFinish() {
        val w = finishableWorkout()
        show(FakePhone(w.copy(exercises = w.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = false) }) }, nextExKey = null)))
        compose.onNodeWithText("Finish").assertIsNotEnabled()
    }

    @Test fun aSetThePhoneWouldAskAboutIsLeftToThePhone() {
        val phone = FakePhone(allDone().copy(suspects = 1))
        show(phone)
        tapExactly("Finish")
        compose.onNodeWithText("Finish on your phone").assertExists()
        tapExactly("OK")
        assertEquals(emptyList<WatchCommand>(), phone.sent)
        compose.onNodeWithText("Finish").assertExists()
    }

    @Test fun cancellingAsksFirst() {
        val phone = FakePhone(allDone())
        show(phone)
        tapExactly("Cancel")
        compose.onNodeWithText("Cancel workout?").assertExists()
        tapExactly("Keep it")
        assertEquals(emptyList<WatchCommand>(), phone.sent)
        tapExactly("Cancel")
        tapExactly("Cancel it")
        assertEquals(listOf(WatchCommand(WatchAction.DISCARD)), phone.sent)
    }

    @Test fun theWorkoutIsPausedAndResumed() {
        val phone = FakePhone(allDone())
        show(phone)
        tapExactly("Pause")
        phone.workout.value = allDone().copy(paused = true, pausedSince = NOW)
        settle()
        tapExactly("Resume")
        assertEquals(listOf(WatchAction.PAUSE, WatchAction.RESUME), phone.sent.map { it.action })
    }

    @Test fun anEmptyWorkoutCanBeCancelled() {
        val phone = FakePhone(finishableWorkout().copy(name = "Evening Workout", exercises = emptyList(), nextExKey = null))
        show(phone)
        compose.onNodeWithText("Add exercises on your phone").assertExists()
        compose.onNodeWithText("Finish").assertIsNotEnabled()
        tapExactly("Cancel")
        tapExactly("Cancel it")
        assertEquals(listOf(WatchCommand(WatchAction.DISCARD)), phone.sent)
    }

    @Test fun anOldSummaryGivesWayToTheList() {
        show(FakePhone(null, starts = sampleStarts, summary = sampleSummary.copy(finishedAt = NOW - 11 * 60_000L)))
        compose.onNodeWithText("Workout saved").assertDoesNotExist()
        compose.onNodeWithText("Start a workout").assertExists()
    }

    private fun showUpdate(update: NoSelfUpdate, phone: FakePhone = FakePhone(null, starts = sampleStarts)) {
        compose.setContent { WatchApp(phone, clock = { NOW }, update = update) }
        settle()
    }

    @Test fun anUpdateWaitingForLeaveSendsTheLifterToTheSetting() {
        val update = NoSelfUpdate(UpdateScreen(WatchUpdateStep.NEEDS_PERMISSION))
        showUpdate(update)
        compose.onNodeWithText("Allow updates").assertExists()
        tapExactly("Settings")
        assertEquals(listOf("allow"), update.asked)
    }

    @Test fun androidsQuestionCanBeBroughtBack() {
        val update = NoSelfUpdate(UpdateScreen(WatchUpdateStep.NEEDS_CONFIRM))
        showUpdate(update)
        tapExactly("Continue")
        assertEquals(listOf("confirm"), update.asked)
    }

    @Test fun aRefusedUpdateSaysWhyAndGivesWayToTheApp() {
        val update = NoSelfUpdate(UpdateScreen(WatchUpdateStep.FAILED, "The file is signed with a different key than the watch app."))
        showUpdate(update)
        compose.onNodeWithText("Not updated").assertExists()
        compose.onNodeWithText("The file is signed with a different key than the watch app.").assertExists()
        tapExactly("OK")
        compose.onNodeWithText("Start a workout").assertExists()
    }

    @Test fun aWorkoutIsNotCoveredByAnUpdate() {
        showUpdate(NoSelfUpdate(UpdateScreen(WatchUpdateStep.INSTALLING)), FakePhone(sampleWorkout()))
        compose.onNodeWithText("Updating").assertDoesNotExist()
    }

    private fun showHeart(heart: NoHeartRate, phone: FakePhone = FakePhone(sampleWorkout().copy(heart = true, startedAt = NOW - 60_000))) {
        compose.setContent { WatchApp(phone, clock = { NOW }, heart = heart) }
        settle()
    }

    @Test fun theHeartRateShowsBesideTheTime() {
        val heart = NoHeartRate(bpm = 128)
        showHeart(heart)
        compose.onNodeWithContentDescription("Heart rate 128").assertExists()
        compose.onNodeWithText("Done").assertExists()
        heart.bpm.value = null
        settle()
        compose.onNodeWithContentDescription("Heart rate", substring = true).assertDoesNotExist()
    }

    @Test fun measuringIsAskedAboutOnceAndANoIsTaken() {
        val heart = NoHeartRate(asking = true)
        showHeart(heart)
        compose.onNodeWithText("Heart rate").assertExists()
        tapExactly("Not now")
        assertEquals(listOf("decline"), heart.answers)
        // The workout is there as ever.
        compose.onNodeWithText("Done").assertExists()
        compose.onNodeWithText("Heart rate").assertDoesNotExist()
    }

    @Test fun aYesGoesOnToAndroidsQuestion() {
        val heart = NoHeartRate(asking = true)
        showHeart(heart)
        tapExactly("Allow")
        assertEquals(listOf("allow"), heart.answers)
    }

    @Test fun nothingIsAskedWithoutAWorkout() {
        showHeart(NoHeartRate(asking = true), FakePhone(null, starts = sampleStarts))
        compose.onNodeWithText("Heart rate").assertDoesNotExist()
        compose.onNodeWithText("Start a workout").assertExists()
    }
}
