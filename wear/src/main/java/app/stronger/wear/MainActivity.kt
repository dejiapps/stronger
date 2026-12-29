package app.stronger.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    private val link by lazy { PlayPhoneLink(this) }
    private val update by lazy { WatchSelfUpdate.of(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WatchApp(link, update = update) }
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
}
