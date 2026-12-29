package app.stronger.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.content.pm.PackageManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val link by lazy { PlayPhoneLink(this) }
    private val update by lazy { WatchSelfUpdate.of(this) }
    private val heart by lazy { WatchHeartRate.of(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        heart.request = { requestPermissions(arrayOf(HEART_PERMISSION), ASK_HEART) }
        // Measuring starts here, with the workout on screen, and then carries on by itself.
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { link.workout.collect { heart.workout(it) } } }
        setContent { WatchApp(link, update = update, heart = heart) }
    }

    override fun onStart() {
        super.onStart()
        link.start()
        // Which version this is, for the phone; and on with an update that was waiting for the lifter.
        update.publish()
        update.proceed()
    }

    override fun onStop() {
        link.stop()
        super.onStop()
    }

    /** Android's answer about the heart rate sensor: on with measuring, or never asked again. */
    @Deprecated("The activity result API it gave way to needs a newer Fragment library than Play services brings along")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != ASK_HEART || grantResults.isEmpty()) return
        heart.answered(grantResults[0] == PackageManager.PERMISSION_GRANTED)
        heart.workout(link.workout.value)
    }

    override fun onDestroy() {
        heart.request = null
        super.onDestroy()
    }

    private companion object {
        const val ASK_HEART = 1
    }
}
