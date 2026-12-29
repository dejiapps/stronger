package app.stronger.watch

import android.content.Context
import android.net.Uri
import app.stronger.container
import app.stronger.data.ActiveWorkout
import app.stronger.data.Repository
import app.stronger.data.SettingsStore
import app.stronger.service.WorkoutService
import app.stronger.data.suspiciousSets
import kotlinx.coroutines.flow.first
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchHeart
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import app.stronger.wearlink.WatchPaths
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the watch app's copy of the live workout up to date: a data item on the Wearable Data Layer, which
 * Google Play services carries to the watch when it is in reach, and deletes when the workout ends. Two
 * more items say what can be started while there is none, and how the last workout went. The
 * watch app must be the same application id signed with the same key, or nothing arrives.
 */
class WatchLink(private val context: Context, private val active: ActiveWorkout, private val repo: Repository, private val settings: SettingsStore) {
    /**
     * True on a phone without Google Play services, where there is nobody to carry anything to a watch, and
     * set once Play services says this phone has no Wear OS support, so it isn't asked again on every change.
     */
    private var unavailable = GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS

    private var scope: CoroutineScope? = null

    fun start(scope: CoroutineScope) {
        this.scope = scope
        scope.launch {
            combine(
                active.session, active.previous, repo.exerciseIndex,
                settings.settings.map { it.unit to it.distanceUnit }.distinctUntilChanged(),
                active.bests,
            ) { session, previous, exercises, (unit, distance), bests ->
                session?.let { watchSnapshot(it, previous, exercises::get, unit, distance, suspects = suspiciousSets(it, bests, exercises::get).size) }
            }.distinctUntilChanged().collect { workout ->
                // The last workout's summary is for until the next one starts.
                if (workout != null && !hadWorkout) put(WatchPaths.SUMMARY, null)
                hadWorkout = workout != null
                put(WatchPaths.WORKOUT, workout?.encode())
            }
        }
        scope.launch {
            combine(repo.templates, repo.programs, repo.workouts) { templates, programs, workouts ->
                watchStarts(templates, programs, workouts, exerciseCount = { repo.templateExercises(it).size })
            }.distinctUntilChanged().collect { put(WatchPaths.STARTS, it.encode()) }
        }
        scope.launch {
            active.finished.collect { done ->
                val workout = repo.workout(done.id).first() ?: return@collect
                val exercises = repo.exerciseIndex.first()
                put(WatchPaths.SUMMARY, watchSummary(workout, repo.workoutSets(done.id).first(), exercises::get, settings.current().unit).encode())
                saveHeartRate()
            }
        }
    }

    private var hadWorkout = false

    /**
     * Saves what the watch measured with the workout just finished, from the watch or from here. The
     * watch's last word may come later still, and is then saved by [WatchListenerService].
     */
    private fun saveHeartRate() = play {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchPaths.HEART).build()
        Wearable.getDataClient(context).getDataItems(uri, DataClient.FILTER_LITERAL).addOnSuccessListener { items ->
            val reports = items.mapNotNull { WatchHeart.decode(it.data) }
            items.release()
            scope?.launch { reports.forEach { repo.saveWatchHeart(it) } }
        }
    }

    /** Sets the data item at [path], or deletes it for null. */
    private fun put(path: String, bytes: ByteArray?) = play {
        val data = Wearable.getDataClient(context)
        if (bytes == null) data.deleteDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(path).build())
        else data.putDataItem(PutDataRequest.create(path).setData(bytes).setUrgent())
    }

    /** Tells the watch a rest ran out by itself, so it buzzes on the wrist too. */
    fun restOver() = play {
        Wearable.getNodeClient(context).connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { Wearable.getMessageClient(context).sendMessage(it.id, WatchPaths.REST_OVER, ByteArray(0)) }
        }
    }

    /** A call to Play services that may fail, as it does on a phone without it or without Wear OS support. */
    private fun play(call: () -> com.google.android.gms.tasks.Task<*>) {
        if (unavailable) return
        runCatching {
            call().addOnFailureListener { if ((it as? ApiException)?.statusCode in NO_WEAR) unavailable = true }
        }.onFailure { unavailable = true }
    }
}

/** Play services' answers on a phone that can't have a watch: no Wearable API (16), or not connected to it (17). */
private val NO_WEAR = setOf(ConnectionResult.API_UNAVAILABLE, CommonStatusCodes.API_NOT_CONNECTED)

/**
 * Receives what was tapped on the watch. Play services starts it, with the app if need be: a workout can
 * be started from the watch while the phone is in a pocket with Stronger closed.
 */
class WatchListenerService : WearableListenerService() {
    /** The heart rate the watch measured: its last figures can arrive after the workout was saved, even with Stronger closed. */
    override fun onDataChanged(events: DataEventBuffer) {
        val reports = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchPaths.HEART }.mapNotNull { WatchHeart.decode(it.dataItem.data) }
        if (reports.isEmpty()) return
        val c = container
        c.scope.launch { reports.forEach { c.repo.saveWatchHeart(it) } }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WatchPaths.COMMAND) return
        val cmd = WatchCommand.decode(event.data) ?: return
        val c = container
        // The workout is only touched on the main thread; this one is Play services' own.
        c.scope.launch {
            c.active.handleWatch(cmd, c.repo, c.settings.current().unit)
            // With Stronger closed, the service may have been refused before (see WorkoutService.start): a tap is another chance.
            if (c.active.isActive) WorkoutService.start(applicationContext)
        }
    }
}
