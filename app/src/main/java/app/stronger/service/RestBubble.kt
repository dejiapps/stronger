package app.stronger.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import app.stronger.MainActivity
import app.stronger.data.Session
import app.stronger.data.isPaused
import app.stronger.ui.formatClock
import kotlin.math.abs
import kotlin.math.hypot

/** The rest a [RestBubble] shows: when it ends (or ended) and how long it was. */
data class BubbleRest(val endsAt: Long, val totalSeconds: Int)

/**
 * Decides whether the floating circle shows, and for which rest. It shows only while resting with
 * the app out of sight, and a rest that runs out keeps its circle, counting past zero, until the app
 * is opened again. Skipping the rest, pausing, a timed set or dragging it to the X take it away.
 */
class BubbleLogic {
    private var rest: BubbleRest? = null
    private var dismissed = false
    private var wasResting = false

    /** Dragged to the X: gone until the next rest starts. */
    fun dismiss() { dismissed = true }

    fun step(session: Session?, appVisible: Boolean, enabled: Boolean, now: Long): BubbleRest? {
        val ends = session?.restEndsAt
        if (ends != null && !wasResting) dismissed = false
        wasResting = ends != null
        if (!enabled || appVisible || session == null || session.isPaused || session.setTimer != null) {
            rest = null
            return null
        }
        if (ends != null) rest = BubbleRest(ends, session.restTotalSeconds.coerceAtLeast(1))
        // Cleared well before its end means skipped; at its end, the service cleared it as over.
        else rest?.let { if (now < it.endsAt - RAN_OUT_SLACK_MS) rest = null }
        return rest.takeUnless { dismissed }
    }

    private companion object { const val RAN_OUT_SLACK_MS = 1_500L }
}

/**
 * A small circle with the rest time, drawn over other apps while Stronger is minimized (needs
 * "Display over other apps"). Drag it anywhere; drag it to the X at the bottom to get rid of it; tap
 * it to open the workout. It comes back where it was left.
 */
class RestBubble(service: Context) {
    private val context = service.createWindowContext(
        service.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY),
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null,
    )
    private val wm = context.getSystemService(WindowManager::class.java)
    private val prefs = service.getSharedPreferences("rest_bubble", Context.MODE_PRIVATE)
    private val density = context.resources.displayMetrics.density
    private val size = (WINDOW_DP * density).toInt()
    private val logic = BubbleLogic()
    private var circle: CircleView? = null
    private var target: TargetView? = null
    private val params = WindowManager.LayoutParams(
        size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private var last: Triple<Session?, Boolean, Boolean> = Triple(null, true, false)

    fun update(session: Session?, appVisible: Boolean, enabled: Boolean) {
        last = Triple(session, appVisible, enabled)
        val rest = logic.step(session, appVisible, enabled && Settings.canDrawOverlays(context), System.currentTimeMillis())
        if (rest == null) hide() else show(rest)
    }

    fun hide() {
        circle?.let { runCatching { wm.removeView(it) } }
        circle = null
        hideTarget()
    }

    private fun show(rest: BubbleRest) {
        circle?.let { it.rest = rest; it.invalidate(); return }
        val (w, h) = screen()
        params.x = prefs.getInt("x", w - size - (12 * density).toInt()).coerceIn(0, (w - size).coerceAtLeast(0))
        params.y = prefs.getInt("y", h / 3).coerceIn(0, (h - size).coerceAtLeast(0))
        val view = CircleView(context, rest)
        view.setOnTouchListener(Drag(view))
        if (runCatching { wm.addView(view, params) }.isSuccess) circle = view
    }

    private fun screen() = wm.currentWindowMetrics.bounds.let { it.width() to it.height() }

    private fun showTarget() {
        if (target != null) return
        val t = TargetView(context)
        val side = (TARGET_DP * density).toInt()
        val p = WindowManager.LayoutParams(
            side, side, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (TARGET_BOTTOM_DP * density).toInt()
        }
        if (runCatching { wm.addView(t, p) }.isSuccess) target = t
    }

    private fun hideTarget() {
        target?.let { runCatching { wm.removeView(it) } }
        target = null
    }

    /** Whether the circle's middle is on the X. Measured on screen: a window's x and y start below the status bar. */
    private fun overTarget(): Boolean {
        val c = circle ?: return false
        val t = target ?: return false
        val a = IntArray(2).also(c::getLocationOnScreen)
        val b = IntArray(2).also(t::getLocationOnScreen)
        return hypot(a[0] + c.width / 2f - (b[0] + t.width / 2f), a[1] + c.height / 2f - (b[1] + t.height / 2f)) < t.width * 0.75f
    }

    private fun open() {
        context.startActivity(
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_WORKOUT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    private inner class Drag(private val view: CircleView) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f; private var downY = 0f
        private var startX = 0; private var startY = 0
        private var dragging = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y
                    dragging = false
                    view.held = true; view.invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && (abs(dx) > slop || abs(dy) > slop)) { dragging = true; showTarget() }
                    if (dragging) {
                        params.x = (startX + dx).toInt()
                        params.y = (startY + dy).toInt()
                        runCatching { wm.updateViewLayout(view, params) }
                        target?.let { val over = overTarget(); if (it.armed != over) { it.armed = over; it.invalidate() } }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.held = false; view.invalidate()
                    val drop = dragging && e.actionMasked == MotionEvent.ACTION_UP && overTarget()
                    hideTarget()
                    when {
                        drop -> { logic.dismiss(); params.x = startX; params.y = startY; update(last.first, last.second, last.third) }
                        dragging -> {
                            // The system keeps the window on screen; remember where it really ended up.
                            val (w, h) = screen()
                            params.x = params.x.coerceIn(0, (w - size).coerceAtLeast(0))
                            params.y = params.y.coerceIn(0, (h - size).coerceAtLeast(0))
                            runCatching { wm.updateViewLayout(view, params) }
                            prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                        }
                        e.actionMasked == MotionEvent.ACTION_UP -> open()
                    }
                }
            }
            return true
        }
    }

    private companion object {
        const val WINDOW_DP = 76f
        const val TARGET_DP = 64f
        const val TARGET_BOTTOM_DP = 96f
    }
}

/** The circle: time left in the middle and a ring that empties; past zero the ring fills in red and the time counts up with a minus. */
internal class CircleView(context: Context, var rest: BubbleRest) : View(context) {
    var held = false
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF21C1B1F.toInt() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d; color = 0x33FFFFFF }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 3 * d; strokeCap = Paint.Cap.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt(); textAlign = Paint.Align.CENTER; textSize = 16 * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); fontFeatureSettings = "tnum"
    }
    private val accent = context.getColor(android.R.color.system_accent1_200)
    private val over = 0xFFFFB4AB.toInt()
    private val arc = RectF()
    private var shown = ""
    private val tick = object : Runnable {
        override fun run() { invalidate(); postDelayed(this, 250) }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
    override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        val cx = width / 2f; val cy = height / 2f
        val r = (if (held) 36 else 32) * d
        canvas.drawCircle(cx, cy, r, fill)
        val rr = r - 2.5f * d
        arc.set(cx - rr, cy - rr, cx + rr, cy + rr)
        canvas.drawCircle(cx, cy, rr, track)
        val leftMs = rest.endsAt - now
        val label: String
        if (leftMs > 0) {
            ring.color = accent
            canvas.drawArc(arc, -90f, 360f * (leftMs / (rest.totalSeconds * 1000f)).coerceIn(0f, 1f), false, ring)
            label = formatClock(leftMs / 1000)
        } else {
            ring.color = over
            canvas.drawCircle(cx, cy, rr, ring)
            label = "−" + formatClock(-leftMs / 1000)
        }
        if (label != shown) { shown = label; contentDescription = "Rest timer $label" }
        canvas.drawText(label, cx, cy - (text.descent() + text.ascent()) / 2, text)
    }
}

/** Where to drop the circle to get rid of it; grows and reddens with the circle over it. */
internal class TargetView(context: Context) : View(context) {
    var armed = false
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); strokeWidth = 2.5f * d; strokeCap = Paint.Cap.ROUND }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        fill.color = if (armed) 0xFFB3261E.toInt() else 0xCC1C1B1F.toInt()
        canvas.drawCircle(cx, cy, (if (armed) 30 else 24) * d, fill)
        val a = 8 * d
        canvas.drawLine(cx - a, cy - a, cx + a, cy + a, cross)
        canvas.drawLine(cx - a, cy + a, cx + a, cy - a, cross)
    }
}
