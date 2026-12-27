package app.stronger.service

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the floating rest timer says. With SHOT_DIR set, saves a picture of it resting, past zero, and held over the X. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h914dp-420dpi")
class RestBubbleLookTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val d = context.resources.displayMetrics.density

    @Test fun countsDownThenPastZeroWithAMinus() {
        val now = System.currentTimeMillis()
        val resting = draw(CircleView(context, BubbleRest(now + 70_500, 120)), 76)
        assertEquals("Rest timer 1:10", resting.first.contentDescription)
        val over = draw(CircleView(context, BubbleRest(now - 12_500, 120)), 76)
        assertEquals("Rest timer −0:12", over.first.contentDescription)
        val held = draw(CircleView(context, BubbleRest(now + 70_500, 120)).apply { held = true }, 76)
        val x = draw(TargetView(context).apply { armed = true }, 64)
        System.getenv("SHOT_DIR")?.let { dir ->
            val gap = (16 * d).toInt()
            val all = listOf(resting, over, held, x).map { it.second }
            val sheet = Bitmap.createBitmap(all.sumOf { it.width + gap } + gap, all.maxOf { it.height } + 2 * gap, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(0xFF6E7B8B.toInt())
            var left = gap
            for (b in all) { canvas.drawBitmap(b, left.toFloat(), gap + (sheet.height - 2 * gap - b.height) / 2f, null); left += b.width + gap }
            File(dir, "rest-bubble.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun <V : View> draw(view: V, dp: Int): Pair<V, Bitmap> {
        val side = (dp * d).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(side, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, side, side)
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return view to bitmap
    }
}
