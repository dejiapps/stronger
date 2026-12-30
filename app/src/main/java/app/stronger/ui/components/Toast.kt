package app.stronger.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * An in-app message that slides up above the bottom bar for a moment. Not an OS notification.
 *
 * Toasts with the same [key] replace each other (queued or on screen) instead of piling up, so
 * a burst of the same event shows once, with its latest text.
 */
data class Toast(
    val message: String,
    val icon: ImageVector? = null,
    val tone: ToastTone = ToastTone.Neutral,
    val key: String? = null,
    val durationMs: Long = 2_500,
    val id: Long = nextToastId.incrementAndGet(),
)

enum class ToastTone { Neutral, Error }

private val nextToastId = AtomicLong()

/**
 * Where any part of the app posts toasts (`container.toaster.show(...)`). Toasts posted while no
 * screen is visible (a background sync, say) are dropped rather than replayed on return.
 */
class Toaster {
    private val _toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val toasts: SharedFlow<Toast> = _toasts.asSharedFlow()

    fun show(toast: Toast) { _toasts.tryEmit(toast) }
    fun show(message: String, icon: ImageVector? = null, tone: ToastTone = ToastTone.Neutral, key: String? = null) =
        show(Toast(message, icon, tone, key))
}

/** [toast] added to the queue: it replaces one with the same key, else goes to the back. */
fun List<Toast>.enqueue(toast: Toast): List<Toast> {
    val i = if (toast.key == null) -1 else indexOfFirst { it.key == toast.key }
    return if (i >= 0) toMutableList().also { it[i] = toast } else this + toast
}

/** Shows [toaster]'s toasts one at a time. Place it at the bottom of the screen (Scaffold's snackbarHost). */
@Composable
fun ToastHost(toaster: Toaster, modifier: Modifier = Modifier) {
    val queue = remember { mutableStateListOf<Toast>() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(toaster, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            toaster.toasts.collect { t ->
                val next = queue.toList().enqueue(t)
                queue.clear(); queue.addAll(next)
            }
        }
    }
    val current = queue.firstOrNull()
    // Keyed on the toast itself, so a same-key replacement restarts the clock.
    LaunchedEffect(current) {
        if (current != null) { delay(current.durationMs); queue.remove(current) }
    }

    SlideUp(current, key = { it.key ?: it.id }, modifier) { toast ->
        val error = toast.tone == ToastTone.Error
        MessagePill(toast.message, icon = toast.icon, error = error, onDismiss = { queue.remove(toast) }, dismissOnTap = true)
    }
}

/**
 * Shows [state]'s snackbars as the same pill as the toasts, with the action ("Undo") as a button
 * inside it. Stays as long as Material's own host would: longer with an action, and longer still
 * for TalkBack or the system's "time to take action" setting.
 */
@Composable
fun PillSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val current = state.currentSnackbarData
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(current) {
        val visuals = current?.visuals ?: return@LaunchedEffect
        val ms = when (visuals.duration) {
            SnackbarDuration.Indefinite -> return@LaunchedEffect
            SnackbarDuration.Long -> 10_000L
            SnackbarDuration.Short -> 4_000L
        }
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(ms, containsIcons = false, containsText = true, containsControls = visuals.actionLabel != null)
                ?: ms,
        )
        current.dismiss()
    }
    SlideUp(current, key = { it }, modifier) { data ->
        MessagePill(
            data.visuals.message,
            action = data.visuals.actionLabel, onAction = { data.performAction() },
            onDismiss = { data.dismiss() },
        )
    }
}

/** Slides whatever [target] is up from the bottom edge, and back down when it goes. */
@Composable
private fun <T : Any> SlideUp(target: T?, key: (T) -> Any, modifier: Modifier, content: @Composable (T) -> Unit) {
    val slideIn = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    AnimatedContent(
        targetState = target,
        // A replacement with the same key swaps its text in place rather than sliding out and back in.
        contentKey = { it?.let(key) },
        transitionSpec = {
            (slideInVertically(slideIn) { it } + fadeIn() + scaleIn(initialScale = 0.9f))
                .togetherWith(slideOutVertically { it } + fadeOut())
                .using(SizeTransform(clip = false))
        },
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier.fillMaxWidth(),
        label = "message",
    ) { shown ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (shown != null) content(shown)
        }
    }
}

/**
 * The pill every in-app message comes in, after 4.Do's: dark on a light theme and light on a dark
 * one, with its action as a filled pill at the end. Swipe it down to send it away.
 */
@Composable
private fun MessagePill(
    message: String,
    icon: ImageVector? = null,
    error: Boolean = false,
    action: String? = null,
    onAction: () -> Unit = {},
    dismissOnTap: Boolean = false,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    // Follows the finger downwards only. Let go past the threshold, or with a flick, and it's
    // dismissed from where it is; otherwise it springs back.
    var dragPx by remember { mutableFloatStateOf(0f) }
    val dragState = rememberDraggableState { dragPx = (dragPx + it).coerceAtLeast(0f) }
    val shape = CircleShape
    val color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.inverseSurface
    val content = if (error) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.inverseOnSurface
    Surface(
        shape = shape,
        color = color,
        contentColor = content,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .offset { IntOffset(0, dragPx.roundToInt()) }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (dragPx > with(density) { 24.dp.toPx() } || velocity > with(density) { 500.dp.toPx() }) onDismiss()
                    else animate(dragPx, 0f, velocity) { value, _ -> dragPx = value.coerceAtLeast(0f) }
                },
            )
            .widthIn(max = 480.dp)
            .clip(shape)
            .then(if (dismissOnTap) Modifier.clickable(onClick = onDismiss) else Modifier)
            .semantics {
                liveRegion = if (error) LiveRegionMode.Assertive else LiveRegionMode.Polite
                dismiss { onDismiss(); true }
            },
    ) {
        Row(
            // With a button at the end, the gap after it matches the gap above and below it.
            Modifier.heightIn(min = 48.dp).padding(start = if (icon != null) 14.dp else 20.dp, end = if (action != null) 4.dp else 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp), tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.inversePrimary)
                HSpace(8.dp)
            }
            Text(
                message,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                // Gives way to the button, never the other way round.
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 8.dp),
            )
            if (action != null) {
                // A pill inside the pill: filled, in the outer pill's colours turned around, so it reads as a button.
                Button(
                    onClick = onAction,
                    shape = shape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.inversePrimary,
                        contentColor = MaterialTheme.colorScheme.inverseSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.padding(start = 10.dp),
                ) { Text(action, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
            }
        }
    }
}
