package app.stronger.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SurfaceTransformation
import androidx.wear.compose.material3.SwipeToDismissBox
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.TimeTextDefaults
import androidx.wear.compose.material3.timeTextCurvedText
import androidx.wear.compose.material3.timeTextSeparator
import androidx.wear.compose.material3.curvedText
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import app.stronger.wearlink.WatchAction
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchUpdateStep
import app.stronger.wearlink.WatchExercise
import app.stronger.wearlink.SUMMARY_SHOWN_MS
import app.stronger.wearlink.WatchSet
import app.stronger.wearlink.WatchStart
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchSummary
import app.stronger.wearlink.lines
import app.stronger.wearlink.WatchTracking
import app.stronger.wearlink.WatchWorkout
import app.stronger.wearlink.describe
import app.stronger.wearlink.stepped
import app.stronger.wearlink.unitFor
import app.stronger.wearlink.watchClock
import app.stronger.wearlink.watchNumber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil

/** How long "Can't reach the phone" stays up, and how long a tap waits for the phone's answer before it can be tapped again. */
private const val NOTICE_MS = 4_000L

/** How far the crown or bezel turns for one step of a number, in the pixels its events count in. */
private const val ROTARY_STEP_PX = 48f

/**
 * The whole watch app: a remote for the workout running on the phone. Every screen fits a round screen from
 * 192 dp up without scrolling (bar the list of sets), and everything can be done by touch; turning the
 * crown or bezel, where a watch has one, changes the number that is picked out.
 *
 * [clock] is the time rests are counted against; tests hold it still.
 */
@Composable
fun WatchApp(link: PhoneLink, clock: () -> Long = System::currentTimeMillis, update: SelfUpdate = NoSelfUpdate(), heart: HeartRate = NoHeartRate()) {
    StrongerWatchTheme {
        val bpm by heart.bpm.collectAsStateWithLifecycle()
        val asking by heart.asking.collectAsStateWithLifecycle()
        AppScaffold(timeText = { HeartAndTime(bpm) }) {
            val loaded by link.loaded.collectAsStateWithLifecycle()
            val workout by link.workout.collectAsStateWithLifecycle()
            val starts by link.starts.collectAsStateWithLifecycle()
            val summary by link.summary.collectAsStateWithLifecycle()
            val w = workout
            val updating by update.screen.collectAsStateWithLifecycle()

            val scope = rememberCoroutineScope()
            var failedAt by remember { mutableLongStateOf(0L) }
            LaunchedEffect(failedAt) { if (failedAt != 0L) { delay(NOTICE_MS); failedAt = 0L } }
            val sender = Sender(send = { c -> scope.launch { if (!link.send(c)) failedAt = System.nanoTime() } }, failed = failedAt != 0L)

            // Between asking the phone and its answer, which is the workout appearing or its summary.
            var starting by remember { mutableStateOf(false) }
            var saving by remember { mutableStateOf(false) }
            LaunchedEffect(starting, w != null, sender.failed) { if (starting) { if (w != null || sender.failed) starting = false else { delay(NOTICE_MS); starting = false } } }
            LaunchedEffect(saving, summary?.finishedAt, sender.failed) { if (saving) { if (sender.failed) saving = false else { delay(NOTICE_MS); saving = false } } }
            var saved by remember { mutableStateOf(summary?.finishedAt) }
            if (saved != summary?.finishedAt) { saved = summary?.finishedAt; saving = false }

            /** The summary that was closed, so it stays closed. */
            var closed by rememberSaveable { mutableLongStateOf(0L) }
            val shown = summary?.takeIf { it.finishedAt != closed && clock() - it.finishedAt < SUMMARY_SHOWN_MS }
            val offered = starts?.items.orEmpty()
            val u = updating
            when {
                // A workout comes first: the update waits, or carries on behind it.
                u != null && w == null -> Updating(u, update)
                // Once, the first time a workout shows: whether to measure heart rate at all.
                w != null && asking -> HeartAsk(heart)
                w != null -> Workout(w, sender, clock, onFinish = { saving = true })
                !loaded -> {}
                saving -> Waiting("Saving…")
                shown != null -> Summary(shown, onClose = { closed = shown.finishedAt })
                starting -> Waiting("Starting…")
                offered.isEmpty() -> NoWorkout()
                else -> StartList(offered, sender, onStart = { starting = true; sender.send(WatchCommand(WatchAction.START, key = it.key)) })
            }
        }
    }
}

/** From a phone that can't start a workout from here (an older Stronger), or before it has said what it offers. */
@Composable
private fun NoWorkout() {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text("No workout running", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text("Start one on your phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** The time at the top of every screen, with the heart rate before it while a workout is being measured. */
@Composable
private fun HeartAndTime(bpm: Int?) {
    if (bpm == null) TimeText()
    else {
        val plain = TimeTextDefaults.timeTextStyle()
        val red = plain.copy(color = MaterialTheme.colorScheme.error)
        TimeText(Modifier.semantics { contentDescription = "Heart rate $bpm" }) { time ->
            curvedText("♥ $bpm", style = red)
            timeTextSeparator(plain)
            timeTextCurvedText(time, plain)
        }
    }
}

/** Asked once, before Android's own question: a no here or there is not asked about again. */
@Composable
private fun HeartAsk(heart: HeartRate) {
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(top = scaled(30.dp), start = scaled(20.dp), end = scaled(20.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Heart rate", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(scaled(2.dp)))
            Text("Measure it during workouts and save it with them on your phone?", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(scaled(2.dp)))
            Pill("Not now", onClick = heart::decline)
        }
        EdgeButton(onClick = heart::allow, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text("Allow") }
    }
}

/** The watch app updating itself from the phone. */
@Composable
private fun Updating(u: UpdateScreen, update: SelfUpdate) {
    val (title, text, button) = when (u.step) {
        WatchUpdateStep.RECEIVING -> Triple("Updating", "Getting the new version from your phone", null)
        WatchUpdateStep.INSTALLING -> Triple("Updating", "Stronger closes when it's done", null)
        WatchUpdateStep.NEEDS_PERMISSION -> Triple("Allow updates", "Turn on \"Install unknown apps\" for Stronger, once", "Settings")
        WatchUpdateStep.NEEDS_CONFIRM -> Triple("Confirm update", "Android asks before it installs", "Continue")
        WatchUpdateStep.FAILED -> Triple("Not updated", u.message, "OK")
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(top = scaled(30.dp), start = scaled(22.dp), end = scaled(22.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (button == null) { Ring(Modifier.size(26.dp)); Spacer(Modifier.height(scaled(6.dp))) }
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (u.step == WatchUpdateStep.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(scaled(4.dp)))
            Text(text, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        if (button != null) {
            val act = when (u.step) { WatchUpdateStep.NEEDS_PERMISSION -> update::allow; WatchUpdateStep.NEEDS_CONFIRM -> update::confirm; else -> update::dismiss }
            EdgeButton(onClick = act, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text(button) }
        }
    }
}

@Composable
private fun Waiting(what: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(Modifier.size(34.dp))
        Spacer(Modifier.height(10.dp))
        Text(what, style = MaterialTheme.typography.titleMedium)
    }
}

/** What the phone's Workout tab would start: the one that's up next first, an empty workout ("Empty": the edge has no room for more) at the bottom edge. */
@Composable
private fun StartList(items: List<WatchStart>, sender: Sender, onStart: (WatchStart) -> Unit) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    val listed = items.filter { it.key != WatchStartList.EMPTY }
    val empty = items.firstOrNull { it.key == WatchStartList.EMPTY }
    ScreenScaffold(
        scrollState = state,
        edgeButton = {
            if (empty != null) EdgeButton(onClick = { onStart(empty) }, buttonSize = EdgeButtonSize.Small, colors = if (listed.isEmpty()) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()) {
                Text("Empty", maxLines = 1)
            }
        },
    ) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(if (sender.failed) "Can't reach the phone" else "Start a workout", textAlign = TextAlign.Center, color = if (sender.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
            items(listed.size, key = { listed[it].key }) { i ->
                val it = listed[i]
                val modifier = Modifier.fillMaxWidth().transformedHeight(this, spec)
                val label: @Composable RowScope.() -> Unit = { Text(it.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                val detail = listOfNotNull("Up next".takeIf { _ -> it.upNext }, it.detail.takeIf { d -> d.isNotEmpty() }).joinToString(" · ")
                val second: (@Composable RowScope.() -> Unit)? = if (detail.isEmpty()) null else { { Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                if (it.upNext) Button(onClick = { onStart(it) }, modifier = modifier, transformation = SurfaceTransformation(spec), label = label, secondaryLabel = second)
                else FilledTonalButton(onClick = { onStart(it) }, modifier = modifier, transformation = SurfaceTransformation(spec), label = label, secondaryLabel = second)
            }
        }
    }
}

/** How the workout just saved went. */
@Composable
private fun Summary(s: WatchSummary, onClose: () -> Unit) {
    val (first, second) = s.lines()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = scaled(34.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Workout saved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(scaled(4.dp)))
            Name(s.name, MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(scaled(6.dp)))
            Text(first, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            if (second.isNotEmpty()) Text(second, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        EdgeButton(onClick = onClose, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text("Done") }
    }
}

/** The app icon's progress ring, three quarters full. */
@Composable
private fun Ring(modifier: Modifier = Modifier) {
    CircularProgressIndicator(progress = { 0.75f }, modifier = modifier, strokeWidth = 5.dp, gapSize = 0.dp)
}

/** What a tap sends, and whether the last one got through. */
private class Sender(val send: (WatchCommand) -> Unit, val failed: Boolean)

private enum class Ask { FINISH, DISCARD }

@Composable
private fun Workout(w: WatchWorkout, sender: Sender, clock: () -> Long, onFinish: () -> Unit) {
    /** The exercise whose list of sets is open, over everything else. */
    var listOf by rememberSaveable { mutableStateOf<Long?>(null) }
    val listed = w.exercises.firstOrNull { it.key == listOf }
    /** What is being asked before it's done, over everything else. */
    var ask by rememberSaveable { mutableStateOf<Ask?>(null) }
    val now by produceState(clock(), w.restEndsAt, w.setTimer) {
        while (w.restEndsAt != null || w.setTimer != null) { value = clock(); delay(200) }
    }
    val restLeft = w.restEndsAt?.let { it - now }?.takeIf { it > 0 }
    val asked = ask.takeIf { w.canFinish }

    if (asked != null) {
        SwipeToDismissBox(onDismissed = { ask = null }) { behind ->
            if (behind) Box(Modifier.fillMaxSize()) else Confirm(asked, w, onNo = { ask = null }) {
                ask = null
                if (asked == Ask.FINISH) onFinish()
                sender.send(WatchCommand(if (asked == Ask.FINISH) WatchAction.FINISH else WatchAction.DISCARD))
            }
        }
    } else if (listed != null) {
        SwipeToDismissBox(onDismissed = { listOf = null }) { behind ->
            if (behind) Box(Modifier.fillMaxSize()) else SetList(listed, w, sender)
        }
    } else if (restLeft != null) {
        Rest(w, restLeft, sender)
    } else if (w.exercises.isEmpty() && !w.canFinish) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(w.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text("Add exercises on your phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    } else {
        Exercises(w, now, sender, clock, onList = { listOf = it }, onAsk = { ask = it })
    }
}

/** Asks before a workout is saved or thrown away, in the phone's words; a set it would query is left to the phone. */
@Composable
private fun Confirm(ask: Ask, w: WatchWorkout, onNo: () -> Unit, onYes: () -> Unit) {
    val open = w.openSets
    val phoneOnly = ask == Ask.FINISH && w.suspects > 0
    val (title, text) = when {
        phoneOnly -> "Finish on your phone" to (if (w.suspects == 1) "A set is far beyond your best. Check it there." else "${w.suspects} sets are far beyond your best. Check them there.")
        ask == Ask.FINISH -> "Finish workout?" to (if (open > 0) "${plural(open, "unfinished set")} will be left out." else "Everything's ticked off.")
        else -> "Cancel workout?" to "Everything you logged will be thrown away."
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = scaled(28.dp), start = scaled(22.dp), end = scaled(22.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, maxLines = 1)
            Spacer(Modifier.height(scaled(2.dp)))
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 3)
            if (!phoneOnly) {
                Spacer(Modifier.height(scaled(4.dp)))
                Pill(if (ask == Ask.FINISH) "Keep going" else "Keep it", onClick = onNo)
            }
        }
        when {
            phoneOnly -> EdgeButton(onClick = onNo, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall, colors = ButtonDefaults.filledTonalButtonColors()) { Text("OK") }
            ask == Ask.FINISH -> EdgeButton(onClick = onYes, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text("Finish") }
            else -> EdgeButton(
                onClick = onYes, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
            ) { Text("Cancel it") }
        }
    }
}

@Composable
private fun Pill(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Box(
        Modifier.height(scaled(32.dp)).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = scaled(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1) }
}

/** The page after the last exercise: how the workout stands, and the ways to end or pause it. */
@Composable
private fun FinishPage(w: WatchWorkout, sender: Sender, clock: () -> Long, onAsk: (Ask) -> Unit) {
    val now by produceState(clock(), w.pausedSince) { while (true) { value = clock(); delay(1_000) } }
    val done = w.doneSets
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(top = scaled(34.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Name(w.name)
            Text(
                when {
                    sender.failed -> "Can't reach the phone"
                    w.exercises.isEmpty() -> "Add exercises on your phone"
                    else -> listOfNotNull(w.elapsedSeconds(now)?.let { watchClock(it) }, "$done of ${plural(done + w.openSets, "set")}").joinToString(" · ")
                },
                Modifier.padding(vertical = scaled(4.dp)), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                color = if (sender.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(scaled(6.dp)))
            Row(horizontalArrangement = Arrangement.spacedBy(scaled(6.dp))) {
                Pill(if (w.paused) "Resume" else "Pause") { sender.send(WatchCommand(if (w.paused) WatchAction.RESUME else WatchAction.PAUSE)) }
                Pill("Cancel", MaterialTheme.colorScheme.error) { onAsk(Ask.DISCARD) }
            }
        }
        // With nothing ticked there is nothing to save, on the phone either.
        EdgeButton(onClick = { onAsk(Ask.FINISH) }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall, enabled = done > 0) { Text("Finish") }
    }
}

/**
 * One page per exercise, opening on the one that's next and turning to it again whenever the phone moves on;
 * then a page for finishing, which is turned to once every set is done.
 */
@Composable
private fun Exercises(w: WatchWorkout, now: Long, sender: Sender, clock: () -> Long, onList: (Long) -> Unit, onAsk: (Ask) -> Unit) {
    val pages = w.exercises.size + if (w.canFinish) 1 else 0
    val nextIndex = w.exercises.indexOfFirst { it.key == w.nextExKey }.let { if (it < 0 && w.canFinish && w.nextExKey == null) w.exercises.size else it }
    val pager = rememberPagerState(initialPage = nextIndex.coerceAtLeast(0)) { pages }
    var followed by rememberSaveable { mutableStateOf(w.nextExKey) }
    LaunchedEffect(w.nextExKey) {
        if (w.nextExKey != followed) {
            followed = w.nextExKey
            if (nextIndex >= 0) pager.animateScrollToPage(nextIndex)
        }
    }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, key = { w.exercises.getOrNull(it)?.key ?: "finish" }) { page ->
            val ex = w.exercises.getOrNull(page)
            if (ex != null) SetPage(ex, w, now, sender, onList = { onList(ex.key) }) else FinishPage(w, sender, clock, onAsk)
        }
        if (pages > 1) Dots(count = pages, at = pager.currentPage, modifier = Modifier.align(Alignment.TopCenter).padding(top = scaled(27.dp)))
    }
}

/** Which exercise this is of how many: the bottom edge, where a pager's dots usually go, belongs to the Done button. */
@Composable
private fun Dots(count: Int, at: Int, modifier: Modifier = Modifier) {
    if (count > 9) return Text("${at + 1} / $count", modifier, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(modifier.semantics { contentDescription = "Page ${at + 1} of $count" }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(count) { i ->
            Box(Modifier.size(4.dp).clip(CircleShape).background(if (i == at) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
        }
    }
}

/** Sizes are drawn for the smallest round watch (192 dp) and grow with the screen. */
@Composable
private fun scaled(dp: Dp): Dp = dp * (LocalConfiguration.current.screenWidthDp / 192f).coerceIn(1f, 1.35f)

/** An exercise's name on one line: a long one is set smaller before it is cut short. */
@Composable
private fun Name(name: String, base: TextStyle = MaterialTheme.typography.titleSmall) {
    val style = base.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
    BasicText(
        name, Modifier.padding(horizontal = scaled(26.dp)), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
    )
}

private enum class Field { WEIGHT, REPS }

/** An exercise's next set: its numbers, ready to change, and Done. Once every set is done, a way to add one. */
@Composable
private fun SetPage(ex: WatchExercise, w: WatchWorkout, now: Long, sender: Sender, onList: () -> Unit) {
    val set = ex.nextSet
    val lifted = ex.tracking == WatchTracking.WEIGHT_REPS || ex.tracking == WatchTracking.REPS
    // A number is only sent once it's been changed here: one left alone is the phone's to fill in.
    var weight by remember(set?.key) { mutableStateOf<Double?>(null) }
    var reps by remember(set?.key) { mutableStateOf<Int?>(null) }
    var field by remember(ex.key) { mutableStateOf(Field.REPS) }
    // Done can't be tapped twice: the set changes when the phone answers, which starts this afresh.
    var sent by remember(set?.key) { mutableStateOf(false) }
    LaunchedEffect(sent, set?.key) { if (sent) { delay(NOTICE_MS); sent = false } }

    val filled = set?.filled
    val shownWeight = weight ?: filled?.weight ?: 0.0
    val shownReps = reps ?: filled?.reps ?: 0
    val picked = if (ex.tracking == WatchTracking.REPS) Field.REPS else field
    val haptics = LocalHapticFeedback.current
    fun step(n: Int) {
        if (picked == Field.WEIGHT) weight = stepped(shownWeight, ex.step, n) else reps = (shownReps + n).coerceIn(0, 999)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }
    var turned by remember { mutableFloatStateOf(0f) }
    val crown = if (set == null || !lifted) Modifier else Modifier
        .requestFocusOnHierarchyActive()
        .onRotaryScrollEvent { e ->
            turned += e.verticalScrollPixels
            while (abs(turned) >= ROTARY_STEP_PX) {
                val way = if (turned > 0) 1 else -1
                step(way)
                turned -= way * ROTARY_STEP_PX
            }
            true
        }
        .focusable()

    Box(Modifier.fillMaxSize().then(crown)) {
        Column(Modifier.fillMaxSize().padding(top = scaled(34.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Name(ex.name)
            val number = set?.let { ex.sets.indexOf(it) + 1 }
            val where = when {
                sender.failed -> "Can't reach the phone"
                number == null -> if (ex.sets.isEmpty()) "No sets" else "All ${plural(ex.sets.size, "set")} done"
                else -> (if (w.paused) "Paused · " else "") + "Set $number of ${ex.sets.size}" + (set.type.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")
            }
            Text(
                "$where ›",
                Modifier.clip(CircleShape).clickable(onClickLabel = "Show all sets", role = Role.Button, onClick = onList).padding(horizontal = 10.dp, vertical = scaled(4.dp)),
                style = MaterialTheme.typography.labelMedium,
                color = if (sender.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(scaled(2.dp)))
            when {
                set == null -> {}
                lifted -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(scaled(4.dp))) {
                    StepButton("−", "Less") { step(-1) }
                    if (ex.tracking == WatchTracking.WEIGHT_REPS) {
                        Tile(watchNumber(shownWeight), unitFor(shownWeight, ex.unit), picked == Field.WEIGHT, scaled(56.dp)) { field = Field.WEIGHT }
                        Tile("$shownReps", if (shownReps == 1) "rep" else "reps", picked == Field.REPS, scaled(48.dp)) { field = Field.REPS }
                    } else {
                        Tile("$shownReps", if (shownReps == 1) "rep" else "reps", true, scaled(72.dp)) {}
                    }
                    StepButton("+", "More") { step(1) }
                }
                else -> Timed(ex, set, w, now)
            }
        }
        val timing = set != null && w.setTimer?.setKey == set.key
        when {
            set == null -> EdgeButton(
                onClick = { sender.send(WatchCommand(WatchAction.ADD_SET, ex.key)) },
                Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall, colors = ButtonDefaults.filledTonalButtonColors(),
            ) { Text("Add set") }
            else -> EdgeButton(
                onClick = {
                    sent = true
                    sender.send(WatchCommand(WatchAction.TICK, ex.key, set.key, weight = weight.takeIf { ex.tracking == WatchTracking.WEIGHT_REPS }, reps = reps.takeIf { lifted }))
                },
                Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall,
                // Nothing to log: no numbers here, and none the phone could fill in.
                enabled = !sent && (timing || if (lifted) shownReps > 0 else filled?.isBlank == false),
            ) { Text("Done") }
        }
    }
}

/** A number that can be picked out for − and + and the crown. */
@Composable
private fun Tile(value: String, unit: String, picked: Boolean, width: Dp, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.width(width).height(scaled(52.dp)).clip(RoundedCornerShape(scaled(16.dp)))
            .background(if (picked) colors.primaryContainer else colors.surfaceContainer)
            .clickable(onClickLabel = "Change", onClick = onPick)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value, maxLines = 1, color = if (picked) colors.onPrimaryContainer else colors.onSurface,
            style = if (value.length > 4) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
        )
        Text(unit, style = MaterialTheme.typography.labelSmall, color = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun StepButton(sign: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.width(scaled(30.dp)).height(scaled(52.dp)).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(sign, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }
}

/** A timed or cardio set: shown as it would be logged, or the phone's stopwatch while it runs. Changed on the phone only. */
@Composable
private fun Timed(ex: WatchExercise, set: WatchSet, w: WatchWorkout, now: Long) {
    val timer = w.setTimer?.takeIf { it.setKey == set.key }
    val goal = ex.describe(set.filled, w.distanceUnit)
    val elapsed = timer?.let { ((it.pausedAt ?: now) - it.startedAt) }
    Spacer(Modifier.height(scaled(4.dp)))
    Text(
        when {
            elapsed == null -> goal.ifEmpty { "—" }
            elapsed < 0 -> "${ceil(-elapsed / 1000.0).toLong()}"
            else -> watchClock(elapsed / 1000)
        },
        style = MaterialTheme.typography.displaySmall, color = if (timer != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1,
    )
    Text(
        when {
            elapsed == null -> if (goal.isEmpty()) "Enter it on your phone" else "Change it on your phone"
            elapsed < 0 -> "Get ready"
            timer.pausedAt != null -> "Paused"
            else -> timer.targetSeconds?.let { "Goal ${watchClock(it.toLong())}" } ?: "Timing"
        },
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
    )
}

/** The rest counting down inside its ring, with what comes after it. */
@Composable
private fun Rest(w: WatchWorkout, leftMs: Long, sender: Sender) {
    val total = w.restTotalSeconds.coerceAtLeast(1) * 1000f
    Box(Modifier.fillMaxSize()) {
        // Open at the top, where the time is.
        CircularProgressIndicator(
            progress = { (leftMs / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize().padding(scaled(4.dp)),
            startAngle = 295f, endAngle = 245f, strokeWidth = scaled(5.dp),
        )
        Column(Modifier.fillMaxSize().padding(top = scaled(34.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (sender.failed) "Can't reach the phone" else "Rest", style = MaterialTheme.typography.labelMedium, color = if (sender.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(scaled(2.dp)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RestButton("−15", "15 seconds less") { sender.send(WatchCommand(WatchAction.REST_SUB)) }
                Text(
                    watchClock(ceil(leftMs / 1000.0).toLong()), Modifier.width(scaled(84.dp)), textAlign = TextAlign.Center, maxLines = 1,
                    style = if (leftMs >= 600_000) MaterialTheme.typography.displaySmall else MaterialTheme.typography.displayMedium,
                )
                RestButton("+15", "15 seconds more") { sender.send(WatchCommand(WatchAction.REST_ADD)) }
            }
            Spacer(Modifier.height(scaled(4.dp)))
            val next = w.nextExercise
            val upNext = next?.nextSet?.let { set -> next.describe(set.filled, w.distanceUnit).ifEmpty { "Set ${next.sets.indexOf(set) + 1} of ${next.sets.size}" } }
            Name(next?.name ?: "All sets done", MaterialTheme.typography.labelMedium)
            if (upNext != null) Text(upNext, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        EdgeButton(onClick = { sender.send(WatchCommand(WatchAction.REST_SKIP)) }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall) { Text("Skip") }
    }
}

@Composable
private fun RestButton(text: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(scaled(40.dp)).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1) }
}

/** Every set of an exercise: tap a ticked one to untick it, and add another at the end. */
@Composable
private fun SetList(ex: WatchExercise, w: WatchWorkout, sender: Sender) {
    val state = rememberTransformingLazyColumnState()
    val spec = rememberTransformationSpec()
    ScreenScaffold(
        scrollState = state,
        edgeButton = {
            EdgeButton(onClick = { sender.send(WatchCommand(WatchAction.ADD_SET, ex.key)) }, buttonSize = EdgeButtonSize.Small, colors = ButtonDefaults.filledTonalButtonColors()) { Text("Add set") }
        },
    ) { padding ->
        TransformingLazyColumn(state = state, contentPadding = padding) {
            item {
                ListHeader(Modifier.transformedHeight(this, spec), transformation = SurfaceTransformation(spec)) {
                    Text(if (sender.failed) "Can't reach the phone" else ex.name, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, color = if (sender.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
            items(ex.sets.size, key = { ex.sets[it].key }) { i ->
                val set = ex.sets[i]
                val numbers = ex.describe(set.filled, w.distanceUnit).ifEmpty { "No numbers yet" }
                val title = "${i + 1}${set.type.takeIf { it.isNotEmpty() }?.let { " $it" }.orEmpty()} · $numbers"
                val modifier = Modifier.fillMaxWidth().transformedHeight(this, spec)
                if (set.done) {
                    FilledTonalButton(
                        onClick = { sender.send(WatchCommand(WatchAction.UNTICK, ex.key, set.key)) }, modifier = modifier, transformation = SurfaceTransformation(spec),
                        label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        secondaryLabel = { Text("Done · tap to undo", maxLines = 1) },
                    )
                } else {
                    Button(
                        onClick = {}, modifier = modifier, enabled = false, transformation = SurfaceTransformation(spec),
                        label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        secondaryLabel = { Text(if (set == ex.nextSet) "Next" else "To do", maxLines = 1) },
                    )
                }
            }
        }
    }
}

private fun plural(n: Int, word: String) = "$n ${if (n == 1) word else word + "s"}"
