package app.stronger

import app.stronger.data.SyncResult
import app.stronger.ui.components.Toast
import app.stronger.ui.components.enqueue
import org.junit.Assert.assertEquals
import org.junit.Test

class ToastTest {
    @Test fun onlyAFailedSyncIsAnnounced() {
        assertEquals(null, SyncResult.Done(sent = 3, received = 2).toast())
        assertEquals(null, SyncResult.Done(sent = 0).toast())
        assertEquals("Cloud sync failed: No connection", SyncResult.Failed("No connection").toast()?.message)
    }

    @Test fun unkeyedToastsQueueInOrder() {
        val q = emptyList<Toast>().enqueue(Toast("a")).enqueue(Toast("b"))
        assertEquals(listOf("a", "b"), q.map { it.message })
    }

    @Test fun sameKeyReplacesInPlace() {
        val q = emptyList<Toast>()
            .enqueue(Toast("sync 1", key = "sync"))
            .enqueue(Toast("other"))
            .enqueue(Toast("sync 2", key = "sync"))
        assertEquals(listOf("sync 2", "other"), q.map { it.message })
    }

    @Test fun everyToastGetsItsOwnId() {
        assertEquals(2, setOf(Toast("x").id, Toast("x").id).size)
    }
}
