package app.stronger

import android.app.Activity
import android.app.Application
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.Context
import app.stronger.data.ActiveWorkout
import app.stronger.data.AppDatabase
import app.stronger.data.CloudSync
import app.stronger.data.Repository
import app.stronger.data.SettingsStore
import app.stronger.data.SyncResult
import app.stronger.ui.components.Toast
import app.stronger.ui.components.ToastTone
import app.stronger.ui.components.Toaster
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import app.stronger.health.HealthSync
import app.stronger.service.GoalReminder
import app.stronger.service.WorkoutService
import app.stronger.ui.distanceUnit
import app.stronger.update.Updater
import app.stronger.watch.WatchLink
import app.stronger.watch.WatchUpdater
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class StrongerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        WorkoutService.createChannels(this)
        Updater.createChannel(this)
        container = AppContainer(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var started = 0
            override fun onActivityStarted(activity: Activity) { started++; container.appVisible.value = true }
            override fun onActivityStopped(activity: Activity) { started = (started - 1).coerceAtLeast(0); container.appVisible.value = started > 0 }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}

class AppContainer(private val app: Application) {
    val scope = MainScope()
    /** Whether any of the app's screens is showing; the floating rest timer is for when none is. */
    val appVisible = MutableStateFlow(false)
    val db = AppDatabase.create(app)
    val settings = SettingsStore(app)
    val health = HealthSync(app, db, settings, scope)
    val repo = Repository(db, settings, health, scope)
    val active = ActiveWorkout(app, repo, scope)
    val cloud = CloudSync(app, db, settings, onPulled = { repo.afterCloudChanges(it) })
    val toaster = Toaster()
    val updater = Updater(app, scope, toaster)
    val watch = WatchLink(app, active, repo, settings)
    val watchUpdater = WatchUpdater(app, scope, updater, toaster)

    init {
        scope.launch { repo.seedIfNeeded(); repo.migrateRecords() }
        scope.launch { GoalReminder.schedule(app) }
        scope.launch { settings.settings.map { it.distanceUnit }.distinctUntilChanged().collect { distanceUnit = it } }
        cloud.start(scope)
        watch.start(scope)
        scope.launch { cloud.results.collect { r -> r.toast()?.let { toaster.show(it) } } }
        scope.launch {
            active.session.map { it != null }.distinctUntilChanged().collect { running ->
                if (running) WorkoutService.start(app) else WorkoutService.stop(app)
            }
        }
    }
}

/** What to tell the user when a sync ends: only a failure, since a sync that worked needs no notice (Settings > Cloud sync shows when the last one was). */
internal fun SyncResult.toast(): Toast? = when (this) {
    is SyncResult.Done -> null
    is SyncResult.Failed -> Toast("Cloud sync failed: ${message ?: "unknown error"}", Icons.Filled.CloudOff, ToastTone.Error, key = "cloud-sync", durationMs = 4_000)
}

val Context.container: AppContainer get() = (applicationContext as StrongerApp).container
