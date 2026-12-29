package app.stronger.watch

import app.stronger.wearlink.WatchInfo
import app.stronger.wearlink.WatchUpdateStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Settings says about the watch app, and when it offers to update it. */
class WatchRowTest {
    private fun known(code: Long, name: String, canUpdate: Boolean = true) = WatchAppState.Known(WatchInfo(code, name, canUpdate), "watch")
    private fun row(watch: WatchAppState, state: WatchUpdateState = WatchUpdateState.Idle) = watchRow(watch, state, "1.0.30", 30)

    @Test fun aPhoneWithNoWatchHasNoRow() {
        assertNull(row(WatchAppState.None))
    }

    @Test fun anOlderWatchAppIsOfferedThisPhonesVersion() {
        val r = row(known(29, "1.0.29"))!!
        assertEquals("Your watch has version 1.0.29. Tap to update it to 1.0.30.", r.text)
        assertTrue(r.canTap)
    }

    @Test fun nothingIsOfferedToAWatchThatIsUpToDateOrNewer() {
        for (w in listOf(known(30, "1.0.30"), known(31, "1.0.31"))) {
            val r = row(w)!!
            assertFalse(r.text, r.canTap)
            assertTrue(r.text, r.text.endsWith("up to date with this phone."))
        }
    }

    @Test fun aWatchAppTooOldToUpdateItselfIsToldSoPlainly() {
        // 1.0.28 and older say nothing about themselves.
        val silent = row(WatchAppState.Silent)!!
        assertFalse(silent.canTap)
        assertTrue(silent.text, silent.text.contains("1.0.28 or older") && silent.text.contains("once from a computer"))
        // One that says its version but not that it takes updates.
        val cannot = row(known(29, "1.0.29", canUpdate = false))!!
        assertFalse(cannot.canTap)
        assertEquals("Your watch has version 1.0.29, which can't be updated from here. Install 1.0.30 on it once from a computer.", cannot.text)
    }

    @Test fun theRowFollowsTheUpdate() {
        val w = known(29, "1.0.29")
        assertEquals("Downloading the watch app…", row(w, WatchUpdateState.Downloading(null))!!.text)
        assertEquals("Downloading the watch app · 40%.", row(w, WatchUpdateState.Downloading(0.4f))!!.text)
        val sending = row(w, WatchUpdateState.Sending(0.25f))!!
        assertEquals("Sending it to your watch · 25%. Keep the watch close.", sending.text)
        assertTrue(sending.busy && !sending.canTap)
        assertEquals("Installing on your watch…", row(w, WatchUpdateState.OnWatch(WatchUpdateStep.INSTALLING))!!.text)
        assertTrue(row(w, WatchUpdateState.OnWatch(WatchUpdateStep.NEEDS_PERMISSION))!!.text.startsWith("Waiting for you on the watch"))
        assertTrue(row(w, WatchUpdateState.OnWatch(WatchUpdateStep.NEEDS_CONFIRM))!!.text.startsWith("Waiting for you on the watch"))
        assertEquals("Your watch now has version 1.0.30.", row(known(30, "1.0.30"), WatchUpdateState.Done("1.0.30"))!!.text)
        val failed = row(w, WatchUpdateState.Failed("The file isn't newer than the watch app."))!!
        assertEquals("The file isn't newer than the watch app. Tap to try again.", failed.text)
        assertTrue(failed.isError && failed.canTap)
    }
}
