package app.stronger.watch

import android.content.Context
import android.net.Uri
import app.stronger.container
import app.stronger.data.ActiveWorkout
import app.stronger.data.Repository
import app.stronger.data.SettingsStore
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchPaths
import app.stronger.wearlink.WatchWorkout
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
 * Google Play services carries to the watch when it is in reach, and deletes when the workout ends. The
 * watch app must be the same application id signed with the same key, or nothing arrives.
 */
class WatchLink(private val context: Context, private val active: ActiveWorkout, private val repo: Repository, private val settings: SettingsStore) {
    /**
     * True on a phone without Google Play services, where there is nobody to carry anything to a watch, and
     * set once Play services says this phone has no Wear OS support, so it isn't asked again on every change.
     */
    private var unavailable = GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(
                active.session, active.previous, repo.exerciseIndex,
                settings.settings.map { it.unit to it.distanceUnit }.distinctUntilChanged(),
            ) { session, previous, exercises, (unit, distance) ->
                session?.let { watchSnapshot(it, previous, exercises::get, unit, distance) }
            }.distinctUntilChanged().collect(::publish)
        }
    }

    private fun publish(workout: WatchWorkout?) = play {
        val data = Wearable.getDataClient(context)
        if (workout == null) data.deleteDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchPaths.WORKOUT).build())
        else data.putDataItem(PutDataRequest.create(WatchPaths.WORKOUT).setData(workout.encode()).setUrgent())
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

/** Receives what was tapped on the watch. Play services starts it, with the app if need be. */
class WatchListenerService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WatchPaths.COMMAND) return
        val cmd = WatchCommand.decode(event.data) ?: return
        val c = container
        // The workout is only touched on the main thread; this one is Play services' own.
        c.scope.launch { c.active.handle(cmd, c.settings.current().unit) }
    }
}
