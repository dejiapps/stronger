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
}
