package app.stronger.wear

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import app.stronger.wearlink.ApkFacts
import app.stronger.wearlink.WatchInfo
import app.stronger.wearlink.WatchPaths
import app.stronger.wearlink.WatchUpdateStep
import app.stronger.wearlink.updateRefusal
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the watch shows while it updates itself; [message] is why, for [WatchUpdateStep.FAILED]. */
data class UpdateScreen(val step: WatchUpdateStep, val message: String = "")

/** The watch app updating itself, as its screens see it. */
interface SelfUpdate {
    /** Null when no update is under way. */
    val screen: StateFlow<UpdateScreen?>
    /** Opens the setting that lets this app install its update. */
    fun allow()
    /** Shows Android's own "update this app?" again. */
    fun confirm()
    /** Closes a failure. */
    fun dismiss()
}

/** No updates, for the screens' tests. */
class NoSelfUpdate(screen: UpdateScreen? = null) : SelfUpdate {
    override val screen = MutableStateFlow(screen)
    val asked = mutableListOf<String>()
    override fun allow() { asked += "allow" }
    override fun confirm() { asked += "confirm" }
    override fun dismiss() { screen.value = null }
}

/**
 * Takes a newer watch app from the phone and installs it over this one. A phone can't install onto a
 * watch, and there is no store between them, so the phone sends the file (a channel at
 * [WatchPaths.UPDATE]) and this app is its own installer. Before Android is asked, the file has to pass
 * [updateRefusal]: this app, newer, signed with this app's key.
 *
 * Android installs it without asking when the lifter has, once, allowed this app to "install unknown
 * apps": an app updating itself that declares UPDATE_PACKAGES_WITHOUT_USER_ACTION and asks for
 * USER_ACTION_NOT_REQUIRED needs no confirmation (PackageInstaller.SessionParams.setRequireUserAction).
 * Android may still ask (STATUS_PENDING_USER_ACTION), and then its prompt is shown.
 */
class WatchSelfUpdate private constructor(private val app: Context) : SelfUpdate {
    override val screen = MutableStateFlow<UpdateScreen?>(null)
    private val work = Executors.newSingleThreadExecutor()
    private val dir get() = File(app.cacheDir, "update")
    /** The whole file, checked or about to be; it arrives under another name. */
    private val file get() = File(dir, "stronger-wear.apk")
    private val arriving get() = File(dir, "stronger-wear.part")
    private var confirmIntent: Intent? = null

    private fun installed(flags: Int): PackageInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))

    /** Tells the phone which version this is and how an update is going. */
    fun publish(step: WatchUpdateStep? = screen.value?.step, message: String = "") {
        runCatching {
            val me = installed(0)
            val info = WatchInfo(me.longVersionCode, me.versionName.orEmpty(), canUpdate = true, step = step?.name, message = message, at = System.currentTimeMillis())
            Wearable.getDataClient(app).putDataItem(PutDataRequest.create(WatchPaths.WATCH).setData(info.encode()).setUrgent())
        }.onFailure { Log.w(TAG, "Couldn't tell the phone", it) }
    }

    private fun show(step: WatchUpdateStep, message: String = "") {
        screen.value = UpdateScreen(step, message)
        publish(step, message)
    }

    private fun fail(why: String) {
        dir.deleteRecursively()
        confirmIntent = null
        show(WatchUpdateStep.FAILED, why)
    }

    /** Where the file from the phone goes. */
    fun receiving(): File {
        dir.deleteRecursively()
        dir.mkdirs()
        show(WatchUpdateStep.RECEIVING)
        return arriving
    }

    /** The phone closed the channel; [whole] unless the connection dropped first. */
    fun received(whole: Boolean) {
        if (!whole || !arriving.renameTo(file)) return fail("The watch lost the phone before the whole file arrived.")
        proceed()
    }

    /**
     * Checks the file and installs it, or says what is in the way. Also run when the app comes on screen:
     * after the lifter comes back from allowing installs, and after a restart with a file still waiting.
     */
    fun proceed() {
        val step = screen.value?.step
        if (!file.exists() || step == WatchUpdateStep.INSTALLING || step == WatchUpdateStep.NEEDS_CONFIRM) return
        work.execute {
            val refusal = updateRefusal(apkFacts(file), installedFacts())
            when {
                refusal != null -> fail(refusal)
                !app.packageManager.canRequestPackageInstalls() -> show(WatchUpdateStep.NEEDS_PERMISSION)
                else -> install()
            }
        }
    }

    private fun apkFacts(file: File): ApkFacts? = runCatching {
        app.packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
            ?.let { ApkFacts(it.packageName, it.longVersionCode, signers(it)) }
    }.getOrNull()

    private fun installedFacts() = installed(PackageManager.GET_SIGNING_CERTIFICATES).let { ApkFacts(it.packageName, it.longVersionCode, signers(it)) }

    private fun install() {
        show(WatchUpdateStep.INSTALLING)
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(file.length())
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        try {
            val id = installer.createSession(params)
            try {
                installer.openSession(id).use { session ->
                    session.openWrite("stronger-wear.apk", 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val callback = PendingIntent.getBroadcast(
                        app, id, Intent(app, InstallReceiver::class.java),
                        // Mutable: the installer adds the status extras.
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    )
                    session.commit(callback.intentSender)
                }
            } catch (e: Exception) {
                runCatching { installer.abandonSession(id) }
                throw e
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start the install", e)
            fail("The watch couldn't start the install: ${e.message ?: "unknown error"}")
        }
    }

    /** Android's answer about the install. On success there is rarely anyone left to hear it: see [ReplacedReceiver]. */
    internal fun onInstallStatus(status: Int, message: String?, confirm: Intent?) {
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                confirmIntent = confirm
                show(WatchUpdateStep.NEEDS_CONFIRM)
                // Works while Stronger is on screen; otherwise its screen has a button for it.
                confirm()
            }
            PackageInstaller.STATUS_SUCCESS -> updated()
            PackageInstaller.STATUS_FAILURE_ABORTED -> fail("The update was cancelled on the watch.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> fail("The watch doesn't have room for the update.")
            else -> fail("The watch couldn't install the update${message?.let { ": $it" } ?: "."}")
        }
    }

    /** The new version is in: nothing left to keep or show. */
    fun updated() {
        dir.deleteRecursively()
        confirmIntent = null
        screen.value = null
        publish(null)
    }

    override fun allow() {
        val mine = Uri.parse("package:${app.packageName}")
        val ways = listOf(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, mine), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, mine))
        if (ways.none { way -> runCatching { app.startActivity(way.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }) {
            fail("This watch has no setting that lets an app install its own update.")
        }
    }

    override fun confirm() {
        val intent = confirmIntent ?: return
        runCatching { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    override fun dismiss() {
        screen.value = null
    }

    companion object {
        private const val TAG = "WatchSelfUpdate"
        @Volatile private var instance: WatchSelfUpdate? = null
        /** One for the process: the service that takes the file and the screens share it. */
        fun of(context: Context): WatchSelfUpdate =
            instance ?: synchronized(this) { instance ?: WatchSelfUpdate(context.applicationContext).also { instance = it } }
    }
}

/** The SHA-256 of each certificate the package is signed with. */
private fun signers(info: PackageInfo): Set<String> = info.signingInfo?.apkContentsSigners.orEmpty()
    .map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()

/** Takes the update file the phone sends; Play services starts it, with the app if need be. */
class UpdateChannelService : WearableListenerService() {
    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path != WatchPaths.UPDATE) return
        val update = WatchSelfUpdate.of(this)
        Wearable.getChannelClient(this).receiveFile(channel, Uri.fromFile(update.receiving()), false)
            .addOnFailureListener { update.received(false) }
    }

    override fun onInputClosed(channel: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
        if (channel.path != WatchPaths.UPDATE) return
        runCatching { Wearable.getChannelClient(this).close(channel) }
        WatchSelfUpdate.of(this).received(closeReason != ChannelClient.ChannelCallback.CLOSE_REASON_DISCONNECTED)
    }
}

/** Receives the package installer's status for the update. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WatchSelfUpdate.of(context).onInstallStatus(
            intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE),
            intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java),
        )
    }
}

/** Android starts the new version for this once it has replaced the old one: the phone hears the update worked. */
class ReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) WatchSelfUpdate.of(context).updated()
    }
}
