package app.stronger.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import app.stronger.wearlink.HeartStats
import app.stronger.wearlink.WatchPaths
import app.stronger.wearlink.WatchWorkout
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Heart rate during a workout, as the watch's screens see it. */
interface HeartRate {
    /** The last reading; null while there is none (not measuring, or the sensor has lost the pulse). */
    val bpm: StateFlow<Int?>
    /** True while the lifter should be asked whether to measure at all: not allowed yet, and not refused before. */
    val asking: StateFlow<Boolean>
    /** Goes on to Android's own question. */
    fun allow()
    /** Never asks again; everything else works as before. */
    fun decline()
}

/** No sensor, for the screens' tests and pictures. */
class NoHeartRate(bpm: Int? = null, asking: Boolean = false) : HeartRate {
    override val bpm = MutableStateFlow(bpm)
    override val asking = MutableStateFlow(asking)
    val answers = mutableListOf<String>()
    override fun allow() { answers += "allow"; asking.value = false }
    override fun decline() { answers += "decline"; asking.value = false }
}

/** Android 16's permission for the heart rate sensor, which took over from BODY_SENSORS. */
const val HEART_PERMISSION = "android.permission.health.READ_HEART_RATE"

/**
 * The watch's heart rate sensor, for the length of a workout. [WatchApp] shows [bpm]; the phone saves
 * the lowest, mean and highest with the workout ([app.stronger.wearlink.WatchHeart]).
 *
 * Measuring is [HeartService]'s job. It starts when the app is on screen with a workout running: a
 * health foreground service can't be started from the background, and starting it while the app shows
 * needs no permission to read health data in the background. From then on it runs with the screen off.
 */
class WatchHeartRate private constructor(private val app: Context) : HeartRate {
    override val bpm = MutableStateFlow<Int?>(null)
    override val asking = MutableStateFlow(false)
    private val prefs = app.getSharedPreferences("heart", Context.MODE_PRIVATE)
    /** Set by the activity: shows Android's permission question. */
    var request: (() -> Unit)? = null

    val allowed get() = app.checkSelfPermission(HEART_PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** Called with the workout on screen, each time it changes: measures while there is one the phone wants measured. */
    fun workout(w: WatchWorkout?) {
        val wanted = w != null && w.heart && w.startedAt > 0 && app.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HEART_RATE)
        asking.value = wanted && !allowed && !prefs.getBoolean(DECLINED, false)
        if (wanted && allowed) HeartService.start(app, w!!.startedAt)
    }

    override fun allow() {
        asking.value = false
        request?.invoke()
    }

    override fun decline() {
        asking.value = false
        prefs.edit().putBoolean(DECLINED, true).apply()
    }

    /** Android's answer. A no there is a no for good, as Android itself treats a second one. */
    fun answered(granted: Boolean) {
        if (!granted) prefs.edit().putBoolean(DECLINED, true).apply()
    }

    /** The readings of the workout that began at [startedAt], as far as they were saved: a restarted service goes on from them. */
    internal fun stats(startedAt: Long): HeartStats =
        if (prefs.getLong(K_STARTED, 0) != startedAt) HeartStats(startedAt)
        else HeartStats(startedAt, prefs.getInt(K_COUNT, 0), prefs.getLong(K_SUM, 0), prefs.getInt(K_MIN, 0), prefs.getInt(K_MAX, 0))

    internal fun keep(s: HeartStats) = prefs.edit()
        .putLong(K_STARTED, s.startedAt).putInt(K_COUNT, s.count).putLong(K_SUM, s.sum).putInt(K_MIN, s.min).putInt(K_MAX, s.max).apply()

    companion object {
        private const val DECLINED = "declined"
        private const val K_STARTED = "started"
        private const val K_COUNT = "count"
        private const val K_SUM = "sum"
        private const val K_MIN = "min"
        private const val K_MAX = "max"
        @Volatile private var instance: WatchHeartRate? = null
        fun of(context: Context): WatchHeartRate =
            instance ?: synchronized(this) { instance ?: WatchHeartRate(context.applicationContext).also { instance = it } }
    }
}

/**
 * Measures heart rate while a workout runs on the phone, screen on or off: a foreground service of the
 * health type holding a Health Services exercise, which is the API for measuring through a workout (its
 * MeasureClient is for a screen that is being looked at). Health Services batches the readings while the
 * watch sleeps, so the processor isn't woken for each one.
 *
 * It must never outlive the workout, or the sensor would drain the battery for nothing. It stops when the
 * phone's workout item goes away or becomes another workout, when another app starts an exercise (there is
 * one at a time on a watch), when the exercise ends for any other reason, and at the latest [MAX_MS] after
 * it began, for a watch that lost its phone. After a reboot it isn't running, and starts again only if the
 * app is opened with the workout still going.
 */
class HeartService : Service(), DataClient.OnDataChangedListener {
    private val heart by lazy { WatchHeartRate.of(this) }
    private val exercise by lazy { HealthServices.getClient(this).exerciseClient }
    private val main = Handler(Looper.getMainLooper())
    private var stats: HeartStats? = null
    private var publishedAt = 0L
    private var owns = false
    private var stopping = false

    private val updates = object : ExerciseUpdateCallback {
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) { Log.w(TAG, "No updates", throwable); finish() }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}

        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            // Ended by the system or taken over by another app's exercise.
            if (owns && update.exerciseStateInfo.state.isEnded) { owns = false; finish(); return }
            val readings = update.latestMetrics.getData(DataType.HEART_RATE_BPM)
            if (readings.isEmpty()) return
            var s = stats ?: return
            for (r in readings) s = s.plus(r.value)
            stats = s
            val last = Math.round(readings.last().value).toInt()
            heart.bpm.value = last.takeIf { it in app.stronger.wearlink.PLAUSIBLE_BPM }
            if (System.currentTimeMillis() - publishedAt >= PUBLISH_MS) publish()
        }

        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
            if (dataType == DataType.HEART_RATE_BPM && availability != DataTypeAvailability.AVAILABLE) heart.bpm.value = null
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedAt = intent?.getLongExtra(STARTED_AT, 0) ?: 0
        // Restarted by the system with nothing to go on, or for the workout already being measured.
        if (startedAt == 0L) { if (stats == null) stopSelf(); return START_NOT_STICKY }
        if (stats?.startedAt == startedAt) return START_NOT_STICKY
        try {
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        } catch (e: Exception) {
            // Refused: the app left the screen meanwhile, or the permission went.
            Log.w(TAG, "Couldn't start measuring", e)
            stopSelf()
            return START_NOT_STICKY
        }
        val resuming = stats != null
        stats = heart.stats(startedAt)
        if (!resuming) begin()
        return START_NOT_STICKY
    }

    private fun begin() {
        Wearable.getDataClient(this).addListener(this, workoutItem, DataClient.FILTER_LITERAL)
        main.postDelayed(::finish, MAX_MS)
        exercise.setUpdateCallback(updates)
        exercise.getCurrentExerciseInfoAsync().then { info ->
            when (info?.exerciseTrackedStatus) {
                // Another app is recording a workout: starting ours would end theirs.
                ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS -> finish()
                ExerciseTrackedStatus.OWNED_EXERCISE_IN_PROGRESS -> owns = true
                else -> exercise.getCapabilitiesAsync().then { caps ->
                    val type = listOf(ExerciseType.STRENGTH_TRAINING, ExerciseType.WORKOUT).firstOrNull { t ->
                        caps != null && t in caps.supportedExerciseTypes && DataType.HEART_RATE_BPM in caps.getExerciseTypeCapabilities(t).supportedDataTypes
                    }
                    if (type == null || stopping) finish()
                    else {
                        val config = ExerciseConfig.builder(type).setDataTypes(setOf(DataType.HEART_RATE_BPM))
                            .setIsAutoPauseAndResumeEnabled(false).setIsGpsEnabled(false).build()
                        exercise.startExerciseAsync(config).then(failed = ::finish) { owns = true; if (stopping) end() }
                    }
                }
            }
        }
        // The workout may have ended between the app asking for this and now.
        Wearable.getDataClient(this).getDataItems(workoutItem, DataClient.FILTER_LITERAL).addOnSuccessListener { items ->
            val now = items.mapNotNull { WatchWorkout.decode(it.data) }.lastOrNull()
            items.release()
            check(now)
        }
    }

    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.dataItem.uri.path != WatchPaths.WORKOUT) continue
            check(WatchWorkout.decode(event.dataItem.data.takeIf { event.type != DataEvent.TYPE_DELETED }))
        }
    }

    /** Stops unless [now] is still the workout being measured. */
    private fun check(now: WatchWorkout?) {
        if (now == null || !now.heart || now.startedAt != stats?.startedAt) finish()
    }

    /** Hands the phone the figures so far. */
    private fun publish() {
        val s = stats ?: return
        publishedAt = System.currentTimeMillis()
        heart.keep(s)
        val report = s.report(publishedAt) ?: return
        runCatching { Wearable.getDataClient(this).putDataItem(PutDataRequest.create(WatchPaths.HEART).setData(report.encode()).setUrgent()) }
    }

    /** The last figures to the phone, the sensor off, and gone. */
    private fun finish() {
        if (stopping) return
        stopping = true
        publish()
        end()
        stopSelf()
    }

    private fun end() {
        if (!owns) return
        owns = false
        runCatching { exercise.endExerciseAsync() }
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        runCatching { Wearable.getDataClient(this).removeListener(this) }
        // However it came to this: nothing is left measuring.
        if (!stopping) { publish(); end() }
        runCatching { exercise.clearUpdateCallbackAsync(updates) }
        heart.bpm.value = null
        stats = null
        super.onDestroy()
    }

    private val workoutItem: Uri get() = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchPaths.WORKOUT).build()

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Heart rate", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Stronger")
            .setContentText("Measuring heart rate for your workout")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    /** Runs [done] with the result on the main thread, or [failed] (and [done] with null where it takes one) if it failed. */
    private fun <T> ListenableFuture<T>.then(failed: (() -> Unit)? = null, done: (T?) -> Unit) = addListener({
        val result = runCatching { get() }
        if (result.isFailure) Log.w(TAG, "Health Services said no", result.exceptionOrNull())
        if (result.isFailure && failed != null) failed() else done(result.getOrNull())
    }, mainExecutor)

    companion object {
        private const val TAG = "HeartService"
        private const val STARTED_AT = "startedAt"
        private const val CHANNEL = "heart"
        private const val NOTIFICATION = 7
        /** How often the phone hears the figures so far. */
        private const val PUBLISH_MS = 30_000L
        /** No workout is this long: a watch that never hears its workout ended stops measuring by itself. */
        private const val MAX_MS = 5 * 60 * 60_000L

        /** Only from a screen that is showing: see [WatchHeartRate]. Refused quietly otherwise. */
        fun start(context: Context, startedAt: Long) {
            runCatching { context.startForegroundService(Intent(context, HeartService::class.java).putExtra(STARTED_AT, startedAt)) }
                .onFailure { Log.w(TAG, "Couldn't start measuring", it) }
        }
    }
}
