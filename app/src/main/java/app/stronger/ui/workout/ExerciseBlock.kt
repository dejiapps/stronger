package app.stronger.ui.workout

import app.stronger.ui.components.Menu
import app.stronger.ui.theme.dialog
import app.stronger.data.isWorking
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import app.stronger.ui.components.ReadyBadge
import app.stronger.data.readyNextTime
import app.stronger.data.isAssisted
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material3.InputChip
import app.stronger.data.addPause
import app.stronger.data.canRestPause
import app.stronger.data.pauseFreeWins
import app.stronger.data.pauseGoal
import app.stronger.data.offersPause
import app.stronger.data.setPause
import app.stronger.data.withStraightReps
import app.stronger.ui.formatReps
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import app.stronger.ui.digitsToSeconds
import app.stronger.ui.secondsToDigits
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButtonShapes
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.stronger.data.AppSettings
import app.stronger.data.Equipment
import app.stronger.data.ExerciseEntity
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import app.stronger.data.SessionStore
import app.stronger.data.SetEntity
import app.stronger.data.SetType
import app.stronger.data.TrackingType
import app.stronger.data.addSet
import app.stronger.data.hintFor
import app.stronger.data.Bests
import app.stronger.data.RIR_MAX
import app.stronger.ui.components.SetLabels
import app.stronger.data.estimateRir
import app.stronger.data.tracksEffort
import app.stronger.data.readyToProgress
import app.stronger.data.focus
import app.stronger.data.focusReadings
import app.stronger.data.metricSet
import app.stronger.ui.components.FocusChips
import app.stronger.ui.components.FocusPickerSheet
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.ViewAgenda
import app.stronger.data.moveToSection
import app.stronger.data.poolLeft
import app.stronger.data.swapFromPool
import app.stronger.data.repTarget
import app.stronger.data.targetFor
import app.stronger.data.RecordChance
import app.stronger.data.recordChance
import app.stronger.container
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import app.stronger.data.previousFor
import app.stronger.data.moveExercise
import app.stronger.data.removeExercise
import app.stronger.data.removeFromSuperset
import app.stronger.data.removeSet
import app.stronger.data.restoreSet
import app.stronger.data.superset
import app.stronger.data.updateExercise
import app.stronger.data.updateSet
import app.stronger.ui.clean
import app.stronger.ui.formatClock
import app.stronger.ui.distanceUnit
import app.stronger.ui.formatDistance
import app.stronger.ui.formatDistanceNumber
import app.stronger.ui.formatSeconds
import app.stronger.ui.formatWeight
import app.stronger.ui.formatWeightWithUnit
import app.stronger.data.WeightUnit
import app.stronger.data.canCountPlates
import app.stronger.data.loadUnit
import app.stronger.data.numbers
import app.stronger.data.relabelledTo
import app.stronger.ui.toKg
import kotlin.math.roundToInt
import androidx.compose.runtime.collectAsState
import app.stronger.ui.theme.card

private fun joinNotes(a: String, b: String) = listOf(a, b).filter { it.isNotBlank() }.joinToString("\n")

/**
 * A note under the exercise name; swipe left to delete. The pin moves it between this workout
 * only and sticky (on the exercise, so it shows every time); null [onTogglePin] hides the pin.
 */
@Composable
private fun NoteField(text: String, sticky: Boolean, onChange: (String) -> Unit, onDelete: () -> Unit, onTogglePin: (() -> Unit)?) {
    // Leaves composition on dismiss, so a re-added note gets a fresh swipe state.
    val dismiss = rememberSwipeToDismissBoxState()
    val container = if (sticky) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (sticky) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer
    // Typed locally so a slow echo from the store can't revert fast typing; outside changes (e.g. merging a pinned note) are
    // taken in once typing has paused.
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    var lastTyped by remember { mutableStateOf(0L) }
    LaunchedEffect(text) {
        if (text != field.text && System.currentTimeMillis() - lastTyped > 500) field = TextFieldValue(text, TextRange(text.length))
    }
    // Never put this inside a Modifier.height(IntrinsicSize.Min) parent (layout loops forever -> ANR).
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        backgroundContent = {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, "Delete note", tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(container),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = field,
                onValueChange = {
                    val changed = it.text != field.text
                    field = it
                    if (changed) { lastTyped = System.currentTimeMillis(); onChange(it.text) }
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = content),
                cursorBrush = SolidColor(if (sticky) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().padding(start = 12.dp, end = if (onTogglePin == null) 12.dp else 0.dp, top = 8.dp, bottom = 8.dp)) {
                        if (field.text.isEmpty()) Text(
                            if (sticky) "Sticky note, shown every time" else "Note for this workout",
                            style = MaterialTheme.typography.bodyMedium, color = content.copy(alpha = 0.6f),
                        )
                        inner()
                    }
                },
            )
            if (onTogglePin != null) {
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = onTogglePin, modifier = Modifier.size(40.dp)) {
                    Icon(
                        if (sticky) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        if (sticky) "Make this note for this workout only" else "Make this note sticky",
                        Modifier.size(18.dp), tint = content.copy(alpha = if (sticky) 1f else 0.6f),
                    )
                }
            }
        }
    }
}

/** What an exercise card calls while its name is held and dragged: the finger's height in the card at the start, each move in pixels, and the release. */
class Reorder(val onStart: (grabY: Float) -> Unit, val onDrag: (dy: Float) -> Unit, val onEnd: () -> Unit)

@Composable
fun ExerciseBlock(
    ex: SessionExercise,
    index: Int,
    session: Session,
    info: ExerciseEntity?,
    previous: List<SetEntity>?,
    bests: Bests?,
    effortKey: Long?,
    onEffortKey: (Long?) -> Unit,
    settings: AppSettings,
    mode: EditorMode,
    store: SessionStore,
    exerciseNames: Map<Long, ExerciseEntity>,
    onReplace: () -> Unit,
    onOpenExercise: () -> Unit,
    onToggleSet: (exKey: Long, setKey: Long) -> Unit,
    modifier: Modifier = Modifier,
    onTimeSet: (exKey: Long, setKey: Long) -> Unit,
    /** Saves the exercise's sticky note, which shows in every workout; null where there is none (templates). */
    onStickyNote: ((String) -> Unit)? = null,
    /** Called after a note is swiped away, with a message and a way to bring it back. */
    onDeleted: (message: String, undo: () -> Unit) -> Unit,
    /** Adds a rest-pause aiming for [goal] reps; live workouts also restart the rest from it. */
    onAddPause: (exKey: Long, setKey: Long, goal: Int?) -> Unit,
    /** Holding the name and dragging reorders the exercise; null where it can't be. */
    reorder: Reorder? = null,
) {
    val live = mode == EditorMode.Live
    val tracking = info?.tracking ?: TrackingType.WEIGHT_REPS
    val exerciseName = info?.name ?: "Exercise"
    var menu by remember { mutableStateOf(false) }
    var editingNote by rememberSaveable { mutableStateOf(false) }
    var editingSticky by rememberSaveable { mutableStateOf(false) }
    // Typed locally and saved shortly after typing stops, so neither the database echo nor a write per keystroke gets in the way.
    var sticky by remember(info?.id) { mutableStateOf(info?.notes.orEmpty()) }
    var savedSticky by remember(info?.id) { mutableStateOf(sticky) }
    val saveSticky = { v: String -> savedSticky = v; onStickyNote?.invoke(v); Unit }
    LaunchedEffect(sticky) {
        if (onStickyNote != null && sticky != savedSticky) {
            // While a past workout is edited it's only kept with the draft, so it can go there at once.
            if (mode !is EditorMode.History) delay(500)
            saveSticky(sticky)
        }
    }
    // Changed somewhere else, like the same exercise's other block, while nothing is being typed here.
    LaunchedEffect(info?.notes) {
        val notes = info?.notes.orEmpty()
        if (sticky == savedSticky && notes != sticky.trim()) { sticky = notes; savedSticky = notes }
    }
    // Typing that's still waiting out the delay is saved when the exercise leaves the screen.
    val flushSticky by rememberUpdatedState { if (onStickyNote != null && sticky != savedSticky) saveSticky(sticky) }
    DisposableEffect(Unit) { onDispose { flushSticky() } }
    var dialog by rememberSaveable { mutableStateOf<ExerciseDialog?>(null) }
    // Plates on a machine, else the unit from settings.
    val unit = ex.loadUnit(settings.unit)
    val repTarget = info?.repTarget(unit)
    val canTarget = info != null && mode !is EditorMode.History && (tracking == TrackingType.WEIGHT_REPS || tracking == TrackingType.REPS)
    val superset = ex.supersetId != null
    val restSeconds = ex.restSeconds ?: info?.restSeconds ?: settings.defaultRestSeconds
    val app = LocalContext.current.container
    val stepScope = rememberCoroutineScope()
    // A long press that turned into a drag shouldn't also open the exercise when the finger lifts.
    var justDragged by remember { mutableStateOf(false) }
    // The gesture outlives recompositions, so it must not hold on to the first one's callbacks.
    val currentReorder by rememberUpdatedState(reorder)
    val releaseClick = { stepScope.launch { delay(300); justDragged = false }; Unit }
    val allSteps by app.repo.progressions.collectAsState(initial = emptyList())
    val steps = allSteps.filter { it.exerciseId == ex.exerciseId }
    val machines by app.repo.machineIndex.collectAsState(initial = emptyMap())

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.card,
        modifier = modifier.fillMaxWidth(),
    ) {
        val stripe = MaterialTheme.colorScheme.tertiary
        Column(
            Modifier
                .drawBehind {
                    if (superset) {
                        val w = 4.dp.toPx()
                        drawRoundRect(
                            stripe, topLeft = Offset(6.dp.toPx(), 16.dp.toPx()),
                            size = androidx.compose.ui.geometry.Size(w, size.height - 32.dp.toPx()),
                            cornerRadius = CornerRadius(w / 2),
                        )
                    }
                }
                .padding(start = if (superset) 10.dp else 0.dp)
        ) {
            Column(Modifier.padding(8.dp).padding(vertical = 4.dp)
                .animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .clickable { if (justDragged) justDragged = false else onOpenExercise() }
                            .then(
                                if (reorder == null) Modifier else Modifier.pointerInput(Unit) {
                                    // The grab point is the card's padding plus where the finger is in the name.
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { at -> justDragged = true; currentReorder?.onStart(at.y + 8.dp.toPx()) },
                                        onDrag = { change, delta -> change.consume(); currentReorder?.onDrag(delta.y) },
                                        onDragEnd = { currentReorder?.onEnd(); releaseClick() },
                                        onDragCancel = { currentReorder?.onEnd(); releaseClick() },
                                    )
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        if (superset) {
                            Text("Superset", style = MaterialTheme.typography.labelMediumEmphasized, color = MaterialTheme.colorScheme.tertiary)
                        }
                        Text(
                            exerciseName,
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        StepRow(
                            ex = ex, steps = steps, currentId = info?.currentProgressionId, tracking = tracking, live = live, previous = previous,
                            onPick = when (mode) {
                                EditorMode.Live -> ({ id -> app.active.setStep(ex.key, id) })
                                is EditorMode.History -> ({ id -> store.update { it.updateExercise(ex.key) { e -> e.copy(progressionId = id) } } })
                                else -> null
                            },
                            onMoveUpNextTime = { id -> stepScope.launch { app.repo.setCurrentProgression(ex.exerciseId, id) } },
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        if (ex.machineId != null) MachineRow(
                            machines[ex.machineId]?.name ?: "a machine",
                            onClick = if (mode is EditorMode.Template) null else ({ dialog = ExerciseDialog.MACHINE }),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        if (repTarget != null && mode !is EditorMode.History) {
                            Row(
                                Modifier.padding(top = 2.dp).clip(RoundedCornerShape(8.dp)).clickable { dialog = ExerciseDialog.TARGETS },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.TrackChanges, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    " ${repTarget.min}–${repTarget.max} reps",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (live) {
                            // Today's sets decide once they're all ticked; until then it's last time's.
                            val finished = ex.sets.filter { it.type.isWorking() }.let { w -> w.isNotEmpty() && w.all { it.done } }
                            val detail = when {
                                finished -> "next time".takeIf { readyNextTime(ex, info, unit) }
                                !readyToProgress(previous, info, unit, planned = ex.sets) -> null
                                tracking == TrackingType.DURATION -> "go longer or harder"
                                tracking == TrackingType.REPS -> "add reps or load"
                                info?.equipment == Equipment.ASSISTED_BODYWEIGHT -> "less assistance"
                                repTarget != null -> "+${formatWeightWithUnit(repTarget.incrementKg, unit)}"
                                ex.machineId != null -> "add a plate"
                                else -> "add weight"
                            }
                            if (detail != null) ReadyBadge(detail, Modifier.padding(top = 4.dp))
                        }
                        if (info != null && mode !is EditorMode.Template) {
                            val now = ex.sets.filter { !live || it.done }.map { it.metricSet() }
                            FocusChips(
                                focusReadings(info.focus, now, previous?.map { it.metricSet() }), unit,
                                Modifier.padding(top = 6.dp), onClick = { dialog = ExerciseDialog.FOCUS },
                            )
                        }
                    }
                    if (mode !is EditorMode.History) {
                        val restLabel = if (restSeconds > 0) formatClock(restSeconds.toLong()) else "Off"
                        TextButton(
                            shapes = ButtonDefaults.shapes(),
                            onClick = { dialog = ExerciseDialog.REST },
                            modifier = Modifier.semantics { contentDescription = "Rest after $exerciseName, $restLabel" },
                        ) {
                            Icon(Icons.Outlined.Timer, null, Modifier.size(18.dp))
                            Text(if (restSeconds > 0) " ${formatClock(restSeconds.toLong())}" else " Off", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Box {
                        IconButton(shapes = IconButtonDefaults.shapes(), onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "$exerciseName options") }
                        ExerciseMenu(
                            expanded = menu, onDismiss = { menu = false },
                            ex = ex, index = index, session = session, info = info, store = store,
                            live = live, canTarget = canTarget,
                            canPickMachine = mode !is EditorMode.Template && (canCountPlates(info) || ex.machineId != null),
                            hasSticky = sticky.isNotEmpty(), canSticky = onStickyNote != null,
                            onEditNote = { editingNote = true }, onEditSticky = { editingSticky = true },
                            onDialog = { dialog = it }, onReplace = onReplace, onOpenExercise = onOpenExercise,
                        )
                    }
                }
                if (onStickyNote != null && (sticky.isNotEmpty() || editingSticky)) {
                    NoteField(
                        text = sticky, sticky = true,
                        onChange = { v -> sticky = v },
                        onDelete = {
                            val was = sticky
                            editingSticky = false; sticky = ""; saveSticky("")
                            if (was.isNotBlank()) onDeleted("Sticky note deleted") { sticky = was; saveSticky(was) }
                        },
                        onTogglePin = {
                            store.update { it.updateExercise(ex.key) { e -> e.copy(note = joinNotes(e.note, sticky)) } }
                            sticky = ""; saveSticky("")
                            editingSticky = false; editingNote = true
                        },
                    )
                }
                if (ex.note.isNotEmpty() || editingNote) {
                    NoteField(
                        text = ex.note, sticky = false,
                        onChange = { v -> store.update { it.updateExercise(ex.key) { e -> e.copy(note = v) } } },
                        onDelete = {
                            val was = ex.note
                            editingNote = false
                            store.update { it.updateExercise(ex.key) { e -> e.copy(note = "") } }
                            if (was.isNotBlank()) onDeleted("Note deleted") {
                                store.update { it.updateExercise(ex.key) { e -> e.copy(note = joinNotes(was, e.note)) } }
                            }
                        },
                        onTogglePin = if (onStickyNote == null) null else ({
                            sticky = joinNotes(sticky, ex.note); saveSticky(sticky)
                            store.update { it.updateExercise(ex.key) { e -> e.copy(note = "") } }
                            editingNote = false; editingSticky = true
                        }),
                    )
                }
                ColumnHeaders(tracking, info?.equipment, unit.label, live)
                val labels = SetLabels()
                val pauseFree = if (live) pauseFreeWins(ex, previous).map { it.key }.toSet() else emptySet()
                val goal = pauseGoal(ex, previous) { i -> (if (live) targetFor(ex, i, previous, info, unit) else null) ?: hintFor(ex, i, previous) }
                ex.sets.forEachIndexed { i, set ->
                    val label = labels.next(set.type)
                    key(set.key) {
                        val target = if (live) targetFor(ex, i, previous, info, unit) else null
                        val hint = target ?: hintFor(ex, i, previous)
                        val pausable = mode !is EditorMode.Template && canRestPause(set, tracking)
                        SetRow(
                            set = set, label = label, number = i + 1, exerciseName = exerciseName,
                            tracking = tracking, unit = unit, mode = mode,
                            previous = previousFor(ex, i, previous),
                            hint = hint,
                            targeted = target != null,
                            chance = if (live) recordChance(ex, i, hint, tracking, bests, info?.isAssisted == true) else null,
                            onChange = { f -> store.update { it.updateSet(ex.key, set.key, f) } },
                            onToggle = { onToggleSet(ex.key, set.key) },
                            onDelete = {
                                store.update { it.removeSet(ex.key, set.key) }
                                onDeleted("Set $label deleted") { store.update { it.restoreSet(ex.key, i, set) } }
                            },
                            onEffort = if (set.done && set.type != SetType.WARMUP && mode !is EditorMode.Template && tracksEffort(info)) ({ onEffortKey(set.key) }) else null,
                            timing = session.setTimer?.setKey == set.key,
                            onTime = if (live && !set.done) ({ onTimeSet(ex.key, set.key) }) else null,
                            onRestPause = if (pausable) ({ onAddPause(ex.key, set.key, goal) }) else null,
                        )
                        AnimatedVisibility(set.done && set.key == effortKey) {
                            EffortPicker(
                                selected = set.rir,
                                estimate = if (live) estimateRir(set, info, bests) else null,
                                onPick = { r ->
                                    store.update { it.updateSet(ex.key, set.key) { x -> x.copy(rir = r) } }
                                    onEffortKey(null)
                                },
                                onDismiss = { onEffortKey(null) },
                            )
                        }
                        // Offer to finish a set that fell short of its reps with a rest-pause.
                        AnimatedVisibility(pausable && (set.pauseReps.isNotEmpty() || (live && offersPause(set, goal)))) {
                            RestPauseRow(
                                set, goal,
                                onAdd = { onAddPause(ex.key, set.key, goal) },
                                onChange = { f -> store.update { it.updateSet(ex.key, set.key, f) } },
                            )
                        }
                        AnimatedVisibility(set.key in pauseFree) {
                            Row(
                                Modifier.fillMaxWidth().padding(start = 46.dp, top = 2.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.EmojiEvents, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
                                Text(
                                    "${set.reps} straight, no rest-pause this time",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                        }
                    }
                }
                TextButton(
                    shapes = ButtonDefaults.shapes(),
                    onClick = { store.update { it.addSet(ex.key) } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                    Text(" Add set")
                }
            }
        }
    }

    ExerciseDialogs(
        dialog = dialog, onDismiss = { dialog = null },
        ex = ex, session = session, info = info, previous = previous, settings = settings, store = store, mode = mode, exerciseNames = exerciseNames,
    )
}

/** Which of an exercise's sheets or dialogs is open. */
private enum class ExerciseDialog { REST, TARGETS, FOCUS, PLATES, MACHINE, SUPERSET, SECTION }

/** The overflow menu on an exercise's header. */
@Composable
private fun ExerciseMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    ex: SessionExercise,
    index: Int,
    session: Session,
    info: ExerciseEntity?,
    store: SessionStore,
    live: Boolean,
    canTarget: Boolean,
    canPickMachine: Boolean,
    hasSticky: Boolean,
    canSticky: Boolean,
    onEditNote: () -> Unit,
    onEditSticky: () -> Unit,
    onDialog: (ExerciseDialog) -> Unit,
    onReplace: () -> Unit,
    onOpenExercise: () -> Unit,
) {
    val superset = ex.supersetId != null
    Menu(expanded = expanded, onDismissRequest = onDismiss) {
        item(if (ex.note.isEmpty()) "Add note" else "Edit note", Icons.Outlined.StickyNote2) { onDismiss(); onEditNote() }
        if (canSticky) item(if (!hasSticky) "Add sticky note" else "Edit sticky note", Icons.Outlined.PushPin) { onDismiss(); onEditSticky() }
        if (session.exercises.size > 1) {
            if (superset) {
                item("Remove from superset", Icons.Filled.LinkOff) { onDismiss(); store.update { it.removeFromSuperset(ex.key) } }
            }
            item(if (superset) "Add to superset…" else "Superset with…", Icons.Filled.Link) { onDismiss(); onDialog(ExerciseDialog.SUPERSET) }
        }
        if (index > 0) item("Move up", Icons.Filled.ArrowUpward) { onDismiss(); store.update { it.moveExercise(ex.key, -1) } }
        if (index < session.exercises.lastIndex) item("Move down", Icons.Filled.ArrowDownward) { onDismiss(); store.update { it.moveExercise(ex.key, 1) } }
        if (session.sections.isNotEmpty()) item("Move to section…", Icons.Filled.ViewAgenda) { onDismiss(); onDialog(ExerciseDialog.SECTION) }
        item("Replace exercise", Icons.Filled.SwapHoriz) { onDismiss(); onReplace() }
        if (info?.equipment == Equipment.BARBELL) item("Plate calculator", Icons.Filled.Calculate) { onDismiss(); onDialog(ExerciseDialog.PLATES) }
        if (canPickMachine) item("Count plates", Icons.Filled.FitnessCenter) { onDismiss(); onDialog(ExerciseDialog.MACHINE) }
        if (canTarget) item("Rep targets", Icons.Filled.TrackChanges) { onDismiss(); onDialog(ExerciseDialog.TARGETS) }
        if (live && session.pool != null) item("Swap for another from pool", Icons.Filled.Shuffle, enabled = session.poolLeft.isNotEmpty()) { onDismiss(); store.update { it.swapFromPool(ex.key) } }
        if (info != null) item("Focus metrics", Icons.Filled.Insights) { onDismiss(); onDialog(ExerciseDialog.FOCUS) }
        item("Exercise details", Icons.Filled.Info) { onDismiss(); onOpenExercise() }
        group()
        item("Remove exercise", Icons.Filled.Delete, danger = true) { onDismiss(); store.update { it.removeExercise(ex.key) } }
    }
}

/** The sheets and dialogs an exercise opens from its menu; [dialog] says which one is showing. */
@Composable
private fun ExerciseDialogs(
    dialog: ExerciseDialog?,
    onDismiss: () -> Unit,
    ex: SessionExercise,
    session: Session,
    info: ExerciseEntity?,
    previous: List<SetEntity>?,
    settings: AppSettings,
    store: SessionStore,
    mode: EditorMode,
    exerciseNames: Map<Long, ExerciseEntity>,
) {
    // Out here, so a save isn't cancelled when its sheet closes.
    val scope = rememberCoroutineScope()
    when (dialog) {
        null -> Unit
        ExerciseDialog.REST -> RestPickerSheet(
            title = "Rest after ${info?.name ?: "this exercise"}",
            current = ex.restSeconds, allowDefault = true, defaultSeconds = info?.restSeconds ?: settings.defaultRestSeconds,
            onPick = { v -> onDismiss(); store.update { it.updateExercise(ex.key) { e -> e.copy(restSeconds = v) } } },
            onDismiss = onDismiss,
        )
        ExerciseDialog.TARGETS -> if (info != null) {
            val c = LocalContext.current.container
            TargetsSheet(
                info, ex.loadUnit(settings.unit),
                onSave = { updated -> onDismiss(); scope.launch { c.repo.updateExercise(updated) } },
                onDismiss = onDismiss,
            )
        }
        ExerciseDialog.FOCUS -> if (info != null) {
            val c = LocalContext.current.container
            FocusPickerSheet(
                info,
                onSave = { v -> scope.launch { c.repo.getExercise(info.id)?.let { c.repo.updateExercise(it.copy(focusMetrics = v)) } } },
                onDismiss = onDismiss,
            )
        }
        ExerciseDialog.PLATES -> {
            val lastWeight = ex.sets.lastOrNull { it.weightKg != null }?.weightKg ?: previous?.lastOrNull()?.weightKg
            PlateCalculatorSheet(lastWeight, settings, onDismiss)
        }
        ExerciseDialog.MACHINE -> {
            val c = LocalContext.current.container
            MachineSheet(
                info?.name ?: "This exercise", ex.machineId, settings.unit,
                note = when {
                    mode is EditorMode.History -> "The numbers stay as they are: 7 ${settings.unit.label} becomes 7 plates."
                    ex.sets.any { it.done } -> "Sets you've ticked stay as they are. The rest move to the one you pick."
                    else -> "Next time, this exercise starts on the one you pick."
                },
                onPick = { id ->
                    if (mode == EditorMode.Live) c.active.setMachine(ex.key, id)
                    else store.update { it.updateExercise(ex.key) { e -> e.relabelledTo(id, settings.unit) } }
                },
                onDismiss = onDismiss,
            )
        }
        ExerciseDialog.SECTION -> MoveToSectionDialog(
            session, ex.sectionKey, onDismiss = onDismiss,
            onPick = { key -> onDismiss(); store.update { it.moveToSection(ex.key, key) } },
        )
        ExerciseDialog.SUPERSET -> {
            val others = session.exercises.filter { it.key != ex.key && (ex.supersetId == null || it.supersetId != ex.supersetId) }
            AlertDialog(
                containerColor = MaterialTheme.colorScheme.dialog,
                onDismissRequest = onDismiss,
                title = { Text("Superset with") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        others.forEach { o ->
                            ListItem(
                                onClick = { onDismiss(); store.update { it.superset(ex.key, o.key) } },
                            ) { Text(exerciseNames[o.exerciseId]?.name ?: "Exercise") }
                        }
                    }
                },
                confirmButton = { TextButton(shapes = ButtonDefaults.shapes(), onClick = onDismiss) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun ColumnHeaders(tracking: TrackingType, equipment: Equipment?, unit: String, live: Boolean) {
    val weightLabel = when (equipment) {
        Equipment.ASSISTED_BODYWEIGHT -> "−$unit"
        Equipment.WEIGHTED_BODYWEIGHT -> "+$unit"
        else -> unit
    }
    val fields = when (tracking) {
        TrackingType.WEIGHT_REPS -> listOf(weightLabel, "reps")
        TrackingType.REPS -> listOf("reps")
        TrackingType.DURATION -> listOf("time")
        TrackingType.DISTANCE_DURATION -> listOf(distanceUnit.label, "min")
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text("SET", Modifier.width(36.dp), style = style, color = color, textAlign = TextAlign.Center)
        if (live) Text("PREVIOUS", Modifier.weight(1.3f), style = style, color = color, textAlign = TextAlign.Center)
        fields.forEach { Text(it.uppercase(), Modifier.weight(1f), style = style, color = color, textAlign = TextAlign.Center) }
        if (live && tracking == TrackingType.DURATION) Spacer(Modifier.width(36.dp))
        if (live) Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = color)
        }
    }
}

@Composable
private fun SetRow(
    set: SessionSet,
    label: String,
    /** The set's 1-based position in the exercise, which the labels use (the visible [label] can be a letter). */
    number: Int,
    exerciseName: String,
    tracking: TrackingType,
    unit: WeightUnit,
    mode: EditorMode,
    previous: SetEntity?,
    hint: SessionSet?,
    targeted: Boolean,
    chance: RecordChance?,
    onChange: ((SessionSet) -> SessionSet) -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onEffort: (() -> Unit)?,
    timing: Boolean,
    onTime: (() -> Unit)?,
    onRestPause: (() -> Unit)?,
) {
    val live = mode == EditorMode.Live
    val inPlates = unit == WeightUnit.PLATES
    // Read out by screen readers and found by the e2e tests; set numbers repeat between exercises, so the name is in it.
    val spoken = "$exerciseName set $number"
    val haptics = LocalHapticFeedback.current
    val dismiss = rememberSwipeToDismissBoxState()
    var typeMenu by remember { mutableStateOf(false) }
    val rowColor by animateColorAsState(
        if (set.done && live) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "row",
    )

    // Never put this inside a Modifier.height(IntrinsicSize.Min) parent (layout loops forever -> ANR).
    SwipeToDismissBox(
        state = dismiss,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
        backgroundContent = {
            Box(
                Modifier.fillMaxWidth().fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, "Delete set", tint = MaterialTheme.colorScheme.onErrorContainer) }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.card)
                .background(rowColor).padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(36.dp)) {
                val badgeColor = when (set.type) {
                    SetType.WARMUP -> MaterialTheme.colorScheme.tertiary
                    SetType.DROP -> MaterialTheme.colorScheme.secondary
                    SetType.FAILURE -> MaterialTheme.colorScheme.error
                    SetType.NORMAL -> MaterialTheme.colorScheme.onSurface
                }
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable { typeMenu = true }
                        .semantics { contentDescription = "$spoken type, ${set.type.label}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, style = MaterialTheme.typography.titleSmallEmphasized, color = badgeColor)
                        if (set.done && set.rir != null) {
                            Text(
                                "${if (set.rir >= RIR_MAX) "$RIR_MAX+" else set.rir} left",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false,
                            )
                        }
                        if (chance == RecordChance.ONE_MORE_REP) {
                            Text(
                                "+1 rep",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 11.sp),
                                color = MaterialTheme.colorScheme.tertiary, maxLines = 1, softWrap = false,
                            )
                        }
                    }
                }
                if (set.prMask != 0 && set.done) {
                    Icon(
                        Icons.Filled.EmojiEvents, "Personal record",
                        Modifier.size(14.dp).align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                } else if (chance != null) {
                    Icon(
                        Icons.Outlined.EmojiEvents,
                        if (chance == RecordChance.NOW) "A record at these numbers" else "One more rep sets a record",
                        Modifier.size(14.dp).align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Menu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                    SetType.entries.forEach { t ->
                        item(
                            t.label, selected = t == set.type,
                            leading = { Text(t.short.ifEmpty { "1" }, style = MaterialTheme.typography.titleSmallEmphasized) },
                        ) { typeMenu = false; onChange { it.copy(type = t) } }
                    }
                    if (onEffort != null || onRestPause != null) group()
                    if (onEffort != null) item(
                        "Reps in reserve", Icons.Filled.Speed,
                        trailing = set.rir?.let { { Text(if (it >= RIR_MAX) "$RIR_MAX+" else "$it") } },
                    ) { typeMenu = false; onEffort() }
                    if (onRestPause != null) item("Add rest-pause", Icons.Filled.Pause) { typeMenu = false; onRestPause() }
                    group()
                    item("Delete set", Icons.Filled.Delete, danger = true) { typeMenu = false; onDelete() }
                }
            }
            if (live) {
                Text(
                    previous?.let { previousText(it, tracking, unit) } ?: "—",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1.3f).clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = previous != null && !set.done) {
                            previous?.numbers()?.let { p -> onChange { it.copy(weightKg = p.weightKg, plates = p.plates, reps = p.reps, seconds = p.seconds, distanceKm = p.distanceKm, pauseReps = emptyList()) } }
                        }
                        .padding(vertical = 8.dp),
                )
            }
            when (tracking) {
                TrackingType.WEIGHT_REPS -> {
                    NumberCell(formatWeight(set.load, unit), formatWeight(hint?.load, unit), true, set.done && live, targeted, Modifier.weight(1f), label = if (inPlates) "$spoken plates" else "$spoken weight") { t ->
                        val typed = t.toDoubleOrNull()
                        onChange { if (inPlates) it.copy(plates = typed) else it.copy(weightKg = typed?.let(unit::toKg)) }
                    }
                    NumberCell(set.straightReps?.toString() ?: "", hint?.reps?.toString() ?: "", false, set.done && live, targeted, Modifier.weight(1f), label = "$spoken reps") { t ->
                        onChange { it.withStraightReps(t.toIntOrNull()) }
                    }
                }
                TrackingType.REPS -> NumberCell(set.straightReps?.toString() ?: "", hint?.reps?.toString() ?: "", false, set.done && live, targeted, Modifier.weight(1f), label = "$spoken reps") { t ->
                    onChange { it.withStraightReps(t.toIntOrNull()) }
                }
                TrackingType.DURATION -> {
                    NumberCell(
                        secondsToDigits(set.seconds), hint?.seconds?.let { formatClock(it.toLong()) } ?: "", false, set.done && live, targeted,
                        Modifier.weight(1f), label = "$spoken time", transformation = MinSecTransformation, same = { a, b -> digitsToSeconds(a) == digitsToSeconds(b) },
                    ) { t -> onChange { it.copy(seconds = digitsToSeconds(t)) } }
                    if (live) Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                        if (onTime != null) IconButton(shapes = IconButtonDefaults.shapes(), onClick = onTime, modifier = Modifier.size(36.dp)) {
                            Icon(
                                if (timing) Icons.Filled.Timer else Icons.Outlined.Timer, "$spoken timer",
                                tint = if (timing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                TrackingType.DISTANCE_DURATION -> {
                    NumberCell(set.distanceKm?.let { formatDistanceNumber(it) } ?: "", hint?.distanceKm?.let { formatDistanceNumber(it) } ?: "", true, set.done && live, targeted, Modifier.weight(1f), label = "$spoken distance") { t ->
                        onChange { it.copy(distanceKm = t.toDoubleOrNull()?.let(distanceUnit::toKm)) }
                    }
                    NumberCell(set.seconds?.let { (it / 60.0).clean() } ?: "", hint?.seconds?.let { (it / 60.0).clean() } ?: "", true, set.done && live, targeted, Modifier.weight(1f), label = "$spoken time",
                        // Stored in whole seconds, so 1.01 is 61 s, which reads back as 1.02: compare the seconds, not the text.
                        same = { a, b -> minutesToSeconds(a) == minutesToSeconds(b) }) { t ->
                        onChange { it.copy(seconds = minutesToSeconds(t)) }
                    }
                }
            }
            if (live) {
                FilledIconToggleButton(
                    checked = set.done,
                    onCheckedChange = {
                        haptics.performHapticFeedback(if (it) HapticFeedbackType.Confirm else HapticFeedbackType.ToggleOff)
                        onToggle()
                    },
                    shapes = IconToggleButtonShapes(
                        shape = RoundedCornerShape(10.dp),
                        pressedShape = RoundedCornerShape(6.dp),
                        checkedShape = CircleShape,
                    ),
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.size(44.dp, 36.dp),
                ) { Icon(Icons.Filled.Check, if (set.done) "Mark $spoken not done" else "Complete $spoken") }
            }
        }
    }
}

/** "How many more could you have done?" asked under a set right after it's ticked. */
@Composable
private fun EffortPicker(selected: Int?, estimate: Int?, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Reps left?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            (0..RIR_MAX).forEach { n ->
                val text = if (n == RIR_MAX) "$RIR_MAX+" else "$n"
                ToggleButton(
                    checked = selected == n,
                    onCheckedChange = { onPick(n) },
                    shapes = when (n) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        RIR_MAX -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier.weight(1f).height(36.dp).semantics {
                        contentDescription = (if (n == 1) "1 rep in reserve" else "$text reps in reserve") + if (estimate == n && selected == null) ", estimated" else ""
                    },
                ) {
                    // The guess is marked, not chosen: only what you tap is recorded.
                    Text(if (estimate == n && selected == null) "~$text" else text, maxLines = 1)
                }
            }
        }
        IconButton(shapes = IconButtonDefaults.shapes(), onClick = onDismiss, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Close, "Skip", Modifier.size(18.dp)) }
    }
}

/**
 * The rest-pauses under a set, each a chip to change or remove, then one to add another and the
 * set's total. A ticked set that fell short of [goal] with none yet gets a single chip offering to
 * finish it with one.
 */
@Composable
private fun RestPauseRow(set: SessionSet, goal: Int?, onAdd: () -> Unit, onChange: ((SessionSet) -> SessionSet) -> Unit) {
    val total = set.reps ?: 0
    val toGo = goal?.let { it - total }?.takeIf { it > 0 }
    Row(
        Modifier.fillMaxWidth().padding(start = 46.dp, end = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (set.pauseReps.isEmpty()) {
            AssistChip(
                onClick = onAdd,
                label = { Text(toGo?.let { "Rest-pause · $it to go" } ?: "Rest-pause") },
                leadingIcon = { Icon(Icons.Filled.Pause, null, Modifier.size(18.dp)) },
            )
            return@Row
        }
        Icon(Icons.Filled.Pause, "Rest-paused", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            set.pauseReps.forEachIndexed { i, reps -> PauseChip(reps) { v -> onChange { it.setPause(i, v) } } }
            if (toGo != null) AssistChip(
                onClick = onAdd,
                label = { Text("$toGo to go") },
                leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
            )
            else IconButton(shapes = IconButtonDefaults.shapes(), onClick = onAdd, modifier = Modifier.size(32.dp).align(Alignment.CenterVertically)) {
                Icon(Icons.Filled.Add, "Add rest-pause", Modifier.size(18.dp))
            }
        }
        Text("$total total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One rest-pause's reps; tapping opens a stepper and a way to remove it. */
@Composable
private fun PauseChip(reps: Int, onSet: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        InputChip(selected = open, onClick = { open = true }, label = { Text("+$reps") })
        Menu(expanded = open, onDismissRequest = { open = false }) {
            custom {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { onSet(reps - 1) }, enabled = reps > 1) { Icon(Icons.Filled.Remove, "One rep fewer") }
                    Text(
                        if (reps == 1) "1 rep" else "$reps reps", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { onSet(reps + 1) }) { Icon(Icons.Filled.Add, "One rep more") }
                }
            }
            group()
            item("Remove rest-pause", Icons.Filled.Delete, danger = true) { open = false; onSet(0) }
        }
    }
}

private fun previousText(p: SetEntity, tracking: TrackingType, unit: WeightUnit): String = when (tracking) {
    TrackingType.WEIGHT_REPS -> "${formatWeight(p.load ?: 0.0, unit)} × ${formatReps(p.reps, p.pauseReps)}"
    TrackingType.REPS -> "× ${formatReps(p.reps, p.pauseReps)}"
    TrackingType.DURATION -> formatSeconds(p.seconds ?: 0)
    TrackingType.DISTANCE_DURATION -> formatDistance(p.distanceKm ?: 0.0)
}

/** Typed minutes, like 1.5, as whole seconds. */
internal fun minutesToSeconds(text: String): Int? = text.toDoubleOrNull()?.let { (it * 60).roundToInt() }

@Composable
private fun NumberCell(
    value: String,
    hint: String,
    decimal: Boolean,
    done: Boolean,
    targeted: Boolean,
    modifier: Modifier = Modifier,
    /** What this box holds, such as "Bench Press set 2 weight"; read out by screen readers and found by the e2e tests. */
    label: String,
    transformation: VisualTransformation = VisualTransformation.None,
    /** Whether the typed text already means [value], so it's left alone while typing. */
    same: (String, String) -> Boolean = { a, b -> a.toDoubleOrNull() == b.toDoubleOrNull() },
    onChange: (String) -> Unit,
) {
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val text = field.text
    LaunchedEffect(value) {
        if (!same(text, value)) field = TextFieldValue(value, TextRange(value.length))
    }
    // Focusing selects the whole value so typing replaces it. The tap that focuses the field
    // then tries to place a caret; swallow that one selection-only change.
    var selectingAll by remember { mutableStateOf(false) }
    LaunchedEffect(selectingAll) { if (selectingAll) { delay(500); selectingAll = false } }
    val pattern = if (decimal) Regex("""^\d{0,5}([.]\d{0,2})?$""") else Regex("""^\d{0,5}$""")
    BasicTextField(
        value = field,
        onValueChange = { raw ->
            val t = raw.text.replace(',', '.')
            if (t == field.text) {
                if (!selectingAll) field = raw.copy(text = t)
                selectingAll = false
            } else if (pattern.matches(t)) {
                selectingAll = false
                field = raw.copy(text = t)
                onChange(t)
            }
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMediumEmphasized.copy(
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface, fontFeatureSettings = "tnum",
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        visualTransformation = transformation,
        modifier = modifier.semantics { contentDescription = label }.onFocusChanged { f ->
            // Leaving tidies what was typed into its usual form, like 90 into 1:30.
            if (!f.isFocused && field.text != value && same(field.text, value)) field = TextFieldValue(value, TextRange(value.length))
            if (f.isFocused && !selectingAll && field.text.isNotEmpty()) {
                field = field.copy(selection = TextRange(0, field.text.length))
                selectingAll = true
            }
        },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (done) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (text.isEmpty()) {
                    Text(
                        hint, style = MaterialTheme.typography.titleMedium,
                        // Targets read as a goal to hit; plain hints as a faint reminder of last time.
                        color = if (targeted) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        textAlign = TextAlign.Center,
                    )
                }
                inner()
            }
        },
    )
}

/** Shows a duration cell's digits as M:SS, filling from the right like a microwave: 5 → 0:05, 130 → 1:30. */
private object MinSecTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val n = raw.length
        if (n == 0) return TransformedText(text, OffsetMapping.Identity)
        val shown = if (n <= 2) "0:" + raw.padStart(2, '0') else raw.dropLast(2) + ":" + raw.takeLast(2)
        val pad = shown.length - n // the "0:" and zero padding in front of one or two digits
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                if (n <= 2) offset + pad else if (offset <= n - 2) offset else offset + 1
            override fun transformedToOriginal(offset: Int): Int =
                if (n <= 2) (offset - pad).coerceIn(0, n) else if (offset <= n - 2) offset else (offset - 1).coerceIn(0, n)
        }
        return TransformedText(AnnotatedString(shown), mapping)
    }
}
