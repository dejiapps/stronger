package app.stronger.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.stronger.container
import app.stronger.data.AppSettings
import app.stronger.data.ExerciseEntity
import app.stronger.data.Repository
import app.stronger.data.Session
import app.stronger.data.SessionExercise
import app.stronger.data.TrackingType
import app.stronger.ui.components.HSpace
import app.stronger.ui.components.SetLabels
import app.stronger.ui.components.SetSummaryRow
import app.stronger.ui.components.VSpace
import app.stronger.ui.formatDate
import app.stronger.ui.formatSet
import app.stronger.ui.relativeDay
import app.stronger.ui.theme.card
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How many past workouts show under an exercise; the rest are on the exercise's own page. */
private const val PAST_SHOWN = 5

/** The page a live workout opens on: the first exercise with a set left, or the overview when there's none (or a pool's draw can still be reshuffled). */
fun startPage(session: Session): Int {
    if (session.pool != null && session.exercises.none { ex -> ex.sets.any { it.done } }) return 0
    return session.exercises.indexOfFirst { ex -> ex.sets.any { !it.done } } + 1
}

/**
 * The live workout as pages to swipe through: an overview of the whole workout first, then one
 * exercise a page, each with its past workouts underneath.
 *
 * @param overviewTop the workout's name, notes and the like, at the top of the overview
 * @param card the exercise's sets, as in the list a template shows
 * @param reorder what holding and dragging an exercise's row in the overview calls; it's told the finger's height on the screen
 */
@Composable
fun WorkoutPager(
    session: Session,
    pager: PagerState,
    exercises: Map<Long, ExerciseEntity>,
    settings: AppSettings,
    overviewTop: @Composable () -> Unit,
    card: @Composable (SessionExercise) -> Unit,
    reorder: (SessionExercise) -> Reorder,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onOpenExercise: (Long) -> Unit,
) {
    val scope = rememberCoroutineScope()
    HorizontalPager(
        state = pager,
        pageSpacing = 12.dp,
        key = { page -> session.exercises.getOrNull(page - 1)?.key ?: "overview" },
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val ex = session.exercises.getOrNull(page - 1)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 160.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (ex == null) {
                overviewTop()
                sectionRows(session, showEmpty = false).forEach { row ->
                    when (row) {
                        is SectionRow.Header -> SectionHeader(row.section, session, live = true, editable = false, onAction = {})
                        is SectionRow.Exercise -> OverviewRow(
                            row.ex, exercises[row.ex.exerciseId]?.name ?: "Exercise", reorder(row.ex),
                            onClick = { scope.launch { pager.animateScrollToPage(session.exercises.indexOf(row.ex) + 1) } },
                        )
                        is SectionRow.Empty -> Unit
                    }
                }
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    FilledTonalButton(
                        onClick = onAdd,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        contentPadding = ButtonDefaults.MediumContentPadding,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Filled.Add, null)
                        Text("  Add exercises", style = MaterialTheme.typography.titleMedium)
                    }
                    VSpace(8.dp)
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = onCancel) { Text("Cancel workout", color = MaterialTheme.colorScheme.error) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(shapes = ButtonDefaults.shapes(), onClick = { scope.launch { pager.animateScrollToPage(0) } }) {
                        Icon(Icons.AutoMirrored.Filled.FormatListBulleted, null, Modifier.size(18.dp))
                        // A gap, not spaces in the label: the end-to-end flows find the button by its exact text.
                        HSpace(8.dp)
                        Text("Overview")
                    }
                    val section = session.sections.firstOrNull { it.key == ex.sectionKey }?.name
                    Text(
                        (section?.let { "$it · " } ?: "") + "$page of ${session.exercises.size}",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                    )
                    IconButton(shapes = IconButtonDefaults.shapes(), onClick = onAdd) { Icon(Icons.Filled.Add, "Add exercises") }
                }
                card(ex)
                PastSessions(ex, exercises[ex.exerciseId], session.startedAt, settings, onAll = { onOpenExercise(ex.exerciseId) })
            }
        }
    }
}

/** An exercise in the overview: tap to go to its page, hold and drag to move it. */
@Composable
private fun OverviewRow(ex: SessionExercise, name: String, reorder: Reorder, onClick: () -> Unit) {
    val scope = rememberCoroutineScope()
    // Where the row is on the screen, for the drag's start.
    var top by remember { mutableFloatStateOf(0f) }
    // A long press that turned into a drag shouldn't also open the exercise when the finger lifts.
    var justDragged by remember { mutableStateOf(false) }
    val currentReorder by rememberUpdatedState(reorder)
    val release = { scope.launch { delay(300); justDragged = false }; Unit }
    val done = ex.sets.count { it.done }
    val finished = ex.sets.isNotEmpty() && done == ex.sets.size
    val progress = "$done of ${ex.sets.size} ${if (ex.sets.size == 1) "set" else "sets"} done"
    val shape = RoundedCornerShape(16.dp)
    Surface(shape = shape, color = MaterialTheme.colorScheme.card, modifier = Modifier.fillMaxWidth().onGloballyPositioned { top = it.positionInRoot().y }) {
        Row(
            Modifier.clip(shape)
                .clickable { if (justDragged) justDragged = false else onClick() }
                // One line for screen readers (and the end-to-end flows): which exercise, and how far along.
                .semantics { contentDescription = "$name, $progress" }
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at -> justDragged = true; currentReorder.onStart(top + at.y) },
                        onDrag = { change, delta -> change.consume(); currentReorder.onDrag(delta.y) },
                        onDragEnd = { currentReorder.onEnd(); release() },
                        onDragCancel = { currentReorder.onEnd(); release() },
                    )
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (ex.supersetId != null) Text("Superset", style = MaterialTheme.typography.labelMediumEmphasized, color = MaterialTheme.colorScheme.tertiary)
                Text(name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    progress,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (finished) Icon(Icons.Filled.CheckCircle, "Finished", tint = MaterialTheme.colorScheme.primary)
            else Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The exercise's last few workouts before this one, newest first, with the note written in each. */
@Composable
private fun PastSessions(ex: SessionExercise, info: ExerciseEntity?, before: Long, settings: AppSettings, onAll: () -> Unit) {
    val repo = LocalContext.current.container.repo
    // One more than shown, to know whether there's more to see.
    val loaded by produceState<List<Repository.PastSession>?>(null, ex.exerciseId, before) {
        value = repo.pastSessions(ex.exerciseId, before, PAST_SHOWN + 1)
    }
    val past = loaded ?: return
    val tracking = info?.tracking ?: TrackingType.WEIGHT_REPS
    Text(
        if (past.isEmpty()) "No history yet: this is your first time." else "History",
        style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = 4.dp),
    )
    past.take(PAST_SHOWN).forEach { s ->
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.card, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.startedAt.formatDate("EEE, MMM d"), style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                    Text(s.startedAt.relativeDay(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                s.sets.first().exerciseNote.takeIf { it.isNotBlank() }?.let { note ->
                    VSpace(8.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.tertiaryContainer)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.StickyNote2, null, Modifier.padding(end = 8.dp).size(18.dp), tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                }
                VSpace(8.dp)
                val labels = SetLabels()
                s.sets.forEach { set ->
                    SetSummaryRow(
                        label = labels.next(set.type),
                        text = formatSet(set, tracking, settings.unit),
                        oneRm = null,
                        record = if (set.prMask != 0) "Record" else null,
                        verticalPadding = 2.dp,
                        labelModifier = Modifier.padding(end = 12.dp).size(width = 20.dp, height = 20.dp),
                    )
                }
            }
        }
    }
    if (past.size > PAST_SHOWN) TextButton(shapes = ButtonDefaults.shapes(), onClick = onAll, modifier = Modifier.padding(start = 4.dp)) { Text("All history") }
}
