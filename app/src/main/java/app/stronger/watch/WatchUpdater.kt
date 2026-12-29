package app.stronger.watch

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Watch
import app.stronger.BuildConfig
import app.stronger.data.ReleaseSource
import app.stronger.data.watchApk
import app.stronger.ui.components.Toast
import app.stronger.ui.components.Toaster
import app.stronger.update.UpdateException
import app.stronger.update.Updater
import app.stronger.update.downloadReleaseFile
import app.stronger.wearlink.ApkFacts
import app.stronger.wearlink.WatchInfo
import app.stronger.wearlink.WatchPaths
import app.stronger.wearlink.WatchUpdateStep
import app.stronger.wearlink.updateRefusal
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailabilityLight
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** The watch app, as far as the phone can tell. */
sealed interface WatchAppState {
    /** No watch is paired and in reach, and none ever said which version it has. */
    data object None : WatchAppState
    /**
     * A watch is connected that never said which version its app is: Stronger 1.0.28 or older, which can't
     * take an update from the phone, or no Stronger at all.
     */
    data object Silent : WatchAppState
    /** [node] is the watch that said so. */
    data class Known(val info: WatchInfo, val node: String) : WatchAppState
}

/** Where sending the watch its update is up to. */
sealed interface WatchUpdateState {
    data object Idle : WatchUpdateState
    /** [progress] is 0..1, or null while the size is unknown. */
    data class Downloading(val progress: Float?) : WatchUpdateState
    data class Sending(val progress: Float) : WatchUpdateState
    /** The watch has it; [step] is what it last said. */
    data class OnWatch(val step: WatchUpdateStep) : WatchUpdateState
    data class Done(val version: String) : WatchUpdateState
    data class Failed(val message: String) : WatchUpdateState
}

/** The "Watch app" row in Settings. */
data class WatchRow(val text: String, val canTap: Boolean = false, val isError: Boolean = false, val busy: Boolean = false, val progress: Float? = null)

/** What the settings row says; null for no row, on a phone with no watch. [phoneCode] and [phoneVersion] are this app's. */
fun watchRow(watch: WatchAppState, state: WatchUpdateState, phoneVersion: String, phoneCode: Long): WatchRow? = when (state) {
    is WatchUpdateState.Downloading -> WatchRow("Downloading the watch app${pct(state.progress)}", busy = true, progress = state.progress)
    is WatchUpdateState.Sending -> WatchRow("Sending it to your watch${pct(state.progress)} Keep the watch close.", busy = true, progress = state.progress)
    is WatchUpdateState.OnWatch -> when (state.step) {
        WatchUpdateStep.NEEDS_PERMISSION -> WatchRow("Waiting for you on the watch: open Stronger there and allow it to install its update.")
        WatchUpdateStep.NEEDS_CONFIRM -> WatchRow("Waiting for you on the watch: open Stronger there and confirm the update.")
        else -> WatchRow("Installing on your watch…", busy = true)
    }
    is WatchUpdateState.Done -> WatchRow("Your watch now has version ${state.version}.")
    is WatchUpdateState.Failed -> WatchRow("${state.message} Tap to try again.", canTap = watch is WatchAppState.Known && watch.info.canUpdate, isError = true)
    WatchUpdateState.Idle -> when (watch) {
        WatchAppState.None -> null
        WatchAppState.Silent -> WatchRow(
            "The Stronger on your watch is 1.0.28 or older, or isn't installed. Those can't be updated from here: " +
                "install the newest watch app once from a computer, and later updates come through this row.",
        )
        is WatchAppState.Known -> {
            val has = watch.info.versionName.ifEmpty { "build ${watch.info.versionCode}" }
            when {
                watch.info.versionCode >= phoneCode -> WatchRow("Your watch has version $has, up to date with this phone.")
                !watch.info.canUpdate -> WatchRow("Your watch has version $has, which can't be updated from here. Install $phoneVersion on it once from a computer.")
                else -> WatchRow("Your watch has version $has. Tap to update it to $phoneVersion.", canTap = true)
            }
        }
    }
}

private fun pct(progress: Float?) = progress?.let { " · ${(it * 100).toInt()}%." } ?: "…"

/**
 * Updates the watch app from the phone. A phone can't install anything on a watch, so the watch app does
 * that itself: this downloads the watch app of this phone app's own version from the same GitHub release
 * the phone's updater uses, and sends the file over a Data Layer channel (a data item's asset is meant for
 * a few hundred kilobytes; a channel streams a file of any size). The watch checks it, installs it over
 * itself and says how that went in its [WatchInfo].
 */
class WatchUpdater(private val app: Context, private val scope: CoroutineScope, private val updater: Updater, private val toaster: Toaster) : DataClient.OnDataChangedListener {
    val watch = MutableStateFlow<WatchAppState>(WatchAppState.None)
    val state = MutableStateFlow<WatchUpdateState>(WatchUpdateState.Idle)

    val phoneVersion: String get() = updater.currentVersion
    val phoneCode: Long = runCatching { installed(0).longVersionCode }.getOrDefault(0)

    private val hasPlay = GoogleApiAvailabilityLight.getInstance().isGooglePlayServicesAvailable(app) == ConnectionResult.SUCCESS
    private val prefs = app.getSharedPreferences("watch_update", Context.MODE_PRIVATE)
    private val watchItems = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchPaths.WATCH).build()
    private var listening = false
    private var job: Job? = null
    /** The version the watch should end up with, and the report it had made before this update began. */
    private var targetCode = 0L
    private var staleAt = 0L

    /** A debug build can't use a release (another id): it sends this file instead, if someone put one there. */
    private val localFile get() = File(app.getExternalFilesDir(null), "stronger-wear-update.apk").takeIf { BuildConfig.DEBUG && it.exists() }

    /** Run whenever the app opens: finds the watch and what it says about itself, and mentions an update once per version. */
    fun refresh() {
        if (!hasPlay) return
        scope.launch {
            runCatching {
                if (!listening) { Wearable.getDataClient(app).addListener(this@WatchUpdater, watchItems, DataClient.FILTER_LITERAL); listening = true }
                val nodes = Wearable.getNodeClient(app).connectedNodes.await().orEmpty().map { it.id }.toSet()
                val items = Wearable.getDataClient(app).getDataItems(watchItems, DataClient.FILTER_LITERAL).await()
                val known = items?.mapNotNull { item -> WatchInfo.decode(item.data)?.let { WatchAppState.Known(it, item.uri.host.orEmpty()) } }.orEmpty()
                items?.release()
                // The watch on the wrist, if two ever said something.
                val best = known.filter { it.node in nodes }.maxByOrNull { it.info.at } ?: known.maxByOrNull { it.info.at }
                seen(best ?: if (nodes.isEmpty()) WatchAppState.None else WatchAppState.Silent)
                mention()
            }.onFailure { Log.w("WatchUpdater", "Couldn't ask about the watch", it) }
        }
    }

    override fun onDataChanged(events: com.google.android.gms.wearable.DataEventBuffer) {
        for (event in events) {
            if (event.type == DataEvent.TYPE_DELETED || event.dataItem.uri.path != WatchPaths.WATCH) continue
            val info = WatchInfo.decode(event.dataItem.data) ?: continue
            val node = event.dataItem.uri.host.orEmpty()
            scope.launch { seen(WatchAppState.Known(info, node)) }
        }
    }

    /** Takes what the watch says about itself, which is also how an update under way is followed. */
    internal fun seen(now: WatchAppState) {
        watch.value = now
        val info = (now as? WatchAppState.Known)?.info ?: return
        val s = state.value
        if (s !is WatchUpdateState.Sending && s !is WatchUpdateState.OnWatch) return
        if (info.versionCode >= targetCode && targetCode > 0) {
            job?.cancel()
            state.value = WatchUpdateState.Done(info.versionName.ifEmpty { phoneVersion })
            return
        }
        if (info.at == staleAt) return
        when (val step = info.updateStep) {
            WatchUpdateStep.FAILED -> { job?.cancel(); state.value = WatchUpdateState.Failed(info.message.ifEmpty { "The watch couldn't install it." }) }
            // The channel is still being written to until Sending ends by itself.
            WatchUpdateStep.RECEIVING, null -> {}
            else -> if (s is WatchUpdateState.OnWatch) state.value = WatchUpdateState.OnWatch(step)
        }
    }

    /** Once per phone version, when the watch could take this phone's version and hasn't. */
    private fun mention() {
        val w = watch.value as? WatchAppState.Known ?: return
        if (!w.info.canUpdate || w.info.versionCode >= phoneCode || app.packageName != ReleaseSource.APP_ID) return
        if (prefs.getLong(MENTIONED, 0) == phoneCode) return
        prefs.edit().putLong(MENTIONED, phoneCode).apply()
        toaster.show(Toast("Your watch app is older than this one. Update it in Settings.", Icons.Outlined.Watch, key = "watch-update", durationMs = 5_000))
    }

    /** Downloads this version's watch app and hands it to the watch. Does nothing while one is under way. */
    fun update() {
        val s = state.value
        if (s is WatchUpdateState.Downloading || s is WatchUpdateState.Sending || s is WatchUpdateState.OnWatch) return
        val to = watch.value as? WatchAppState.Known ?: return
        state.value = WatchUpdateState.Downloading(null)
        job = scope.launch {
            try {
                val file = localFile ?: download()
                val facts = withContext(Dispatchers.IO) { apkFacts(file) }
                // The watch checks again; a file it would refuse isn't worth minutes of Bluetooth.
                updateRefusal(facts, ApkFacts(app.packageName, to.info.versionCode, signers(installed(PackageManager.GET_SIGNING_CERTIFICATES))))?.let { throw UpdateException(it) }
                targetCode = facts!!.versionCode
                staleAt = to.info.at
                state.value = WatchUpdateState.Sending(0f)
                withContext(Dispatchers.IO) { send(file, to.node) }
                state.value = WatchUpdateState.OnWatch(WatchUpdateStep.INSTALLING)
                // What the watch said while the last bytes were on their way.
                (watch.value as? WatchAppState.Known)?.let { seen(it) }
                delay(ANSWER_MS)
                if (state.value == WatchUpdateState.OnWatch(WatchUpdateStep.INSTALLING)) {
                    state.value = WatchUpdateState.Failed("The watch hasn't said it finished. Open Stronger on it to see where it is.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("WatchUpdater", "Watch update failed", e)
                state.value = WatchUpdateState.Failed(
                    when (e) {
                        is UpdateException -> e.message!!
                        is IOException -> "Couldn't reach GitHub or the watch. Check both and try again."
                        else -> e.message ?: "Something went wrong."
                    },
                )
            }
        }
    }

    private suspend fun download(): File {
        val asset = watchApk(updater.fetchReleases(), phoneVersion)
            ?: throw UpdateException("Version $phoneVersion on GitHub has no watch app to send.")
        return withContext(Dispatchers.IO) {
            val dir = File(app.cacheDir, "watch-update").apply { deleteRecursively(); mkdirs() }
            File(dir, asset.name).also { file ->
                downloadReleaseFile(asset, file, phoneVersion) { pct -> state.value = WatchUpdateState.Downloading(pct?.div(100f)) }
            }
        }
    }

    /** Streams the file to the watch app, which is started by Play services to take it. */
    private suspend fun send(file: File, node: String) {
        val channels = Wearable.getChannelClient(app)
        val channel = channels.openChannel(node, WatchPaths.UPDATE).await() ?: throw UpdateException("Couldn't reach the watch. Wake it, keep it close and try again.")
        try {
            val out = channels.getOutputStream(channel).await() ?: throw UpdateException("Couldn't start sending to the watch.")
            val total = file.length().coerceAtLeast(1)
            var done = 0L
            var shown = -1
            // Closing the stream is what tells the watch the file is whole.
            out.use { o ->
                file.inputStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        try { o.write(buf, 0, n) } catch (e: IOException) { throw UpdateException("The watch went out of reach while the file was on its way.") }
                        done += n
                        val pct = (done * 100 / total).toInt()
                        if (pct != shown) { shown = pct; state.value = WatchUpdateState.Sending(pct / 100f) }
                    }
                }
            }
        } catch (e: Exception) {
            runCatching { channels.close(channel) }
            throw e
        }
    }

    private fun apkFacts(file: File): ApkFacts? =
        app.packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
            ?.let { ApkFacts(it.packageName, it.longVersionCode, signers(it)) }

    private fun installed(flags: Int): PackageInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))

    private companion object {
        const val MENTIONED = "mentioned_for"
        /** How long the watch gets to install and say so, once it has the whole file. */
        const val ANSWER_MS = 4 * 60_000L
    }
}

/** The SHA-256 of each certificate the package is signed with. */
private fun signers(info: PackageInfo): Set<String> = info.signingInfo?.apkContentsSigners.orEmpty()
    .map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()

/** The task's result, or null if it failed. */
private suspend fun <T> Task<T>.await(): T? = suspendCancellableCoroutine { c ->
    addOnCompleteListener { c.resume(if (it.isSuccessful) it.result else null) }
}
