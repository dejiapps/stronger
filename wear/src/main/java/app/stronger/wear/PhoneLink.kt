package app.stronger.wear

import android.content.Context
import android.net.Uri
import android.os.VibrationEffect
import android.os.VibratorManager
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchPaths
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchSummary
import app.stronger.wearlink.WatchWorkout
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** The phone, as the watch sees it: the workout running there and a way to say what was tapped here. */
interface PhoneLink {
    /** The workout in progress on the phone; null when there is none. */
    val workout: StateFlow<WatchWorkout?>
    /** False until the first answer about [workout] is in, so "no workout" isn't shown while still asking. */
    val loaded: StateFlow<Boolean>
    /** What the phone offers to start; null from a phone too old to start workouts from here. */
    val starts: StateFlow<WatchStartList?>
    /** The workout saved last, until the next one starts. */
    val summary: StateFlow<WatchSummary?>
    /** Whether the phone got it. The result shows by itself, as a changed [workout]. */
    suspend fun send(command: WatchCommand): Boolean
}

/** Over the Wearable Data Layer: Google Play services carries both ways while the phone is in reach. */
class PlayPhoneLink(context: Context) : PhoneLink, DataClient.OnDataChangedListener {
    private val context = context.applicationContext
    private val data get() = Wearable.getDataClient(context)
    override val workout = MutableStateFlow<WatchWorkout?>(null)
    override val loaded = MutableStateFlow(false)
    override val starts = MutableStateFlow<WatchStartList?>(null)
    override val summary = MutableStateFlow<WatchSummary?>(null)

    /** While the app is on screen: hears of every change, after reading what is there now. */
    fun start() {
        data.addListener(this)
        data.getDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchPaths.ALL).build(), DataClient.FILTER_PREFIX)
            .addOnSuccessListener { items ->
                // One phone, so one item of each; the newest if a watch was ever paired with two.
                fun <T : Any> newest(path: String, decode: (ByteArray?) -> T?) = items.filter { it.uri.path == path }.mapNotNull { decode(it.data) }.lastOrNull()
                workout.value = newest(WatchPaths.WORKOUT, WatchWorkout::decode)
                starts.value = newest(WatchPaths.STARTS, WatchStartList::decode)
                summary.value = newest(WatchPaths.SUMMARY, WatchSummary::decode)
                items.release()
            }
            .addOnCompleteListener { loaded.value = true }
    }

    fun stop() {
        data.removeListener(this)
    }

    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            val bytes = event.dataItem.data.takeIf { event.type != DataEvent.TYPE_DELETED }
            when (event.dataItem.uri.path) {
                WatchPaths.WORKOUT -> { workout.value = WatchWorkout.decode(bytes); loaded.value = true }
                WatchPaths.STARTS -> starts.value = WatchStartList.decode(bytes)
                WatchPaths.SUMMARY -> summary.value = WatchSummary.decode(bytes)
            }
        }
    }

    override suspend fun send(command: WatchCommand): Boolean {
        val nodes = Wearable.getNodeClient(context).connectedNodes.await() ?: return false
        val bytes = command.encode()
        // Only the phone app listens on this path; a second watch on the same phone would ignore it.
        return nodes.map { Wearable.getMessageClient(context).sendMessage(it.id, WatchPaths.COMMAND, bytes).await() != null }.any { it }
    }
}

/** The task's result, or null if it failed. */
private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { c ->
    addOnCompleteListener { c.resume(if (it.isSuccessful) it.result else null) }
}

/** Buzzes when the phone says a rest ran out, whether or not the app is on screen. */
class RestOverService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WatchPaths.REST_OVER) return
        getSystemService(VibratorManager::class.java)?.defaultVibrator
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250, 120, 450), -1))
    }
}
