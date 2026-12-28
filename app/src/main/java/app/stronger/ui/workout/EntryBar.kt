package app.stronger.ui.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import app.stronger.data.Equipment
import app.stronger.data.RIR_MAX
import app.stronger.data.SetType
import app.stronger.data.tracksEffort
import app.stronger.data.ExerciseEntity
import app.stronger.data.SessionExercise
import app.stronger.data.SessionSet
import app.stronger.data.SessionStore
import app.stronger.data.SetEntity
import app.stronger.data.TrackingType
import app.stronger.data.WeightUnit
import app.stronger.data.addSet
import app.stronger.data.defaultIncrementKg
import app.stronger.data.repTarget
import app.stronger.data.suggestionFor
import app.stronger.data.updateExercise
import app.stronger.data.updateSet
import app.stronger.data.withStraightReps
import app.stronger.ui.clean
import app.stronger.ui.digitsToSeconds
import app.stronger.ui.distanceUnit
import app.stronger.ui.formatClock
import app.stronger.ui.formatDistanceNumber
import app.stronger.ui.formatWeight
import app.stronger.ui.secondsToDigits
import app.stronger.ui.toKg

/** One of the numbers the bar edits on the next set. */
private class BarField(
    val title: String,
    /** What screen readers and the tests call the box. */
    val label: String,
    val value: String,
    val hint: String,
    val decimal: Boolean,
    val less: String,
    val more: String,
    val transformation: VisualTransformation = VisualTransformation.None,
    val same: (String, String) -> Boolean = { a, b -> a.toDoubleOrNull() == b.toDoubleOrNull() },
    val typed: (SessionSet, String) -> SessionSet,
    /** The set after a press of minus (-1) or plus (1). A blank number starts from what it suggests. */
    val stepped: (SessionSet, Int) -> SessionSet,
)

private fun barFields(set: SessionSet, hint: SessionSet?, info: ExerciseEntity?, tracking: TrackingType, unit: WeightUnit): List<BarField> {
    val reps = BarField(
        "Repetitions", "Next set reps", set.straightReps?.toString() ?: "", hint?.reps?.toString() ?: "", false, "Fewer reps", "More reps",
        typed = { s, t -> s.withStraightReps(t.toIntOrNull()) },
        stepped = { s, by -> s.withStraightReps(((s.straightReps ?: hint?.reps ?: 0) + by).coerceAtLeast(0)) },
    )
    return when (tracking) {
        TrackingType.WEIGHT_REPS -> {
            val inPlates = unit == WeightUnit.PLATES
            val step = info?.repTarget(unit)?.incrementKg ?: defaultIncrementKg(info?.equipment ?: Equipment.BARBELL, unit)
            val sign = when (info?.equipment) {
                Equipment.ASSISTED_BODYWEIGHT -> "−"
                Equipment.WEIGHTED_BODYWEIGHT -> "+"
                else -> ""
            }
            listOf(
                BarField(
                    if (inPlates) "Plates" else "Weight ($sign${unit.label})", if (inPlates) "Next set plates" else "Next set weight",
                    formatWeight(set.load, unit), formatWeight(hint?.load, unit), true, "Less weight", "More weight",
                    typed = { s, t ->
                        val n = t.toDoubleOrNull()
                        if (inPlates) s.copy(plates = n) else s.copy(weightKg = n?.let(unit::toKg))
                    },
                    stepped = { s, by ->
                        val n = ((s.load ?: hint?.load ?: 0.0) + by * step).coerceAtLeast(0.0)
                        if (inPlates) s.copy(plates = n) else s.copy(weightKg = n)
                    },
                ),
                reps,
            )
        }
        TrackingType.REPS -> listOf(reps)
        TrackingType.DURATION -> listOf(
            BarField(
                "Time", "Next set time", secondsToDigits(set.seconds), hint?.seconds?.let { formatClock(it.toLong()) } ?: "", false, "Less time", "More time",
                transformation = MinSecTransformation, same = { a, b -> digitsToSeconds(a) == digitsToSeconds(b) },
                typed = { s, t -> s.copy(seconds = digitsToSeconds(t)) },
                stepped = { s, by -> s.copy(seconds = ((s.seconds ?: hint?.seconds ?: 0) + by * 5).coerceAtLeast(0)) },
            )
        )
        TrackingType.DISTANCE_DURATION -> listOf(
            BarField(
                "Distance (${distanceUnit.label})", "Next set distance",
                set.distanceKm?.let { formatDistanceNumber(it) } ?: "", hint?.distanceKm?.let { formatDistanceNumber(it) } ?: "", true, "Less distance", "More distance",
                typed = { s, t -> s.copy(distanceKm = t.toDoubleOrNull()?.let(distanceUnit::toKm)) },
                stepped = { s, by ->
                    val shown = distanceUnit.fromKm(s.distanceKm ?: hint?.distanceKm ?: 0.0)
                    s.copy(distanceKm = distanceUnit.toKm((Math.round(shown * 10) + by).coerceAtLeast(0) / 10.0))
                },
            ),
            BarField(
                "Minutes", "Next set minutes",
                set.seconds?.let { (it / 60.0).clean() } ?: "", hint?.seconds?.let { (it / 60.0).clean() } ?: "", true, "Less time", "More time",
                same = { a, b -> minutesToSeconds(a) == minutesToSeconds(b) },
                typed = { s, t -> s.copy(seconds = minutesToSeconds(t)) },
                stepped = { s, by -> s.copy(seconds = ((s.seconds ?: hint?.seconds ?: 0) + by * 60).coerceAtLeast(0)) },
            ),
        )
    }
}

/**
 * The bar fixed under a live workout's exercise page: the next set's numbers, big enough for a
 * thumb, with a comment and Complete. It always acts on the exercise's first set that isn't ticked.
 * "Reps left?" for a ticked set is asked here as well as under its row, and the last working set's
 * answer can be changed from the bar's top line.
 */
@Composable
fun EntryBar(
    ex: SessionExercise,
    info: ExerciseEntity?,
    previous: List<SetEntity>?,
    unit: WeightUnit,
    store: SessionStore,
    onComplete: (setKey: Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Whether effort is asked in this workout at all. */
    asksEffort: Boolean = false,
    effortKey: Long? = null,
    onEffortKey: (Long?) -> Unit = {},
    estimate: (SessionSet) -> Int? = { null },
) {
    val name = info?.name ?: "Exercise"
    val tracking = info?.tracking ?: TrackingType.WEIGHT_REPS
    val index = ex.sets.indexOfFirst { !it.done }
    val set = ex.sets.getOrNull(index)
    val haptics = LocalHapticFeedback.current
    val effort = asksEffort && tracksEffort(info)
    // The set being asked about, and the one the top line offers to change: the last working set ticked.
    val asked = ex.sets.firstOrNull { effort && it.done && it.key == effortKey }
    val lastWorked = if (effort) ex.sets.lastOrNull { it.done && it.type != SetType.WARMUP } else null
    var commenting by rememberSaveable(ex.key) { mutableStateOf(false) }
    // A phone on its side has no height to spare: everything goes on one line.
    val short = LocalConfiguration.current.screenHeightDp < 480
    val numbers: @Composable RowScope.() -> Unit = {
        if (set == null) Text(
            if (ex.sets.isEmpty()) "No sets yet" else "All ${ex.sets.size} sets done",
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.weight(2f).heightIn(min = 74.dp).wrapContentHeight(),
        )
        else key(set.key) {
            val hint = suggestionFor(ex, index, previous, info, unit)
            barFields(set, hint, info, tracking, unit).forEach { f ->
                StepField(f, Modifier.weight(1.3f)) { change -> store.update { it.updateSet(ex.key, set.key, change) } }
            }
        }
    }
    val buttons: @Composable RowScope.() -> Unit = {
        OutlinedButton(
            onClick = { commenting = true }, modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.MediumContentPadding, shapes = ButtonDefaults.shapes(),
        ) { Text("Comment", style = MaterialTheme.typography.titleMedium, maxLines = 1) }
        if (set == null) FilledTonalButton(
            onClick = { store.update { it.addSet(ex.key) } }, modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.MediumContentPadding, shapes = ButtonDefaults.shapes(),
        ) { Text("Add a set", style = MaterialTheme.typography.titleMedium, maxLines = 1) }
        else Button(
            onClick = { haptics.performHapticFeedback(HapticFeedbackType.Confirm); onComplete(set.key) }, modifier = Modifier.weight(1f),
            contentPadding = ButtonDefaults.MediumContentPadding, shapes = ButtonDefaults.shapes(),
        ) { Text("Complete", style = MaterialTheme.typography.titleMedium, maxLines = 1) }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (set == null) name else "$name · set ${index + 1} of ${ex.sets.size}",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                )
                if (lastWorked != null && asked == null) {
                    val n = ex.sets.indexOf(lastWorked) + 1
                    val left = lastWorked.rir?.let { if (it >= RIR_MAX) "$RIR_MAX+ left" else "$it left" } ?: "reps left?"
                    Text(
                        "Set $n · $left",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = "Change reps left", role = Role.Button) { onEffortKey(lastWorked.key) }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            AnimatedVisibility(asked != null) {
                // Kept while it folds away.
                var shown by remember { mutableStateOf(asked) }
                asked?.let { shown = it }
                (asked ?: shown)?.let { a ->
                    EffortPicker(
                        selected = a.rir,
                        estimate = estimate(a),
                        onPick = { r ->
                            store.update { it.updateSet(ex.key, a.key) { x -> x.copy(rir = r) } }
                            onEffortKey(null)
                        },
                        onDismiss = { onEffortKey(null) },
                        modifier = Modifier.padding(start = 4.dp),
                        container = MaterialTheme.colorScheme.surfaceContainerHighest,
                    )
                }
            }
            if (short) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { numbers(); buttons() }
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { numbers() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
            }
        }
    }

    if (commenting) {
        var text by remember { mutableStateOf(ex.note) }
        AlertDialog(
            onDismissRequest = { commenting = false },
            title = { Text("Comment on $name") },
            text = {
                OutlinedTextField(
                    text, { text = it }, placeholder = { Text("How it went, what to change") }, minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    store.update { it.updateExercise(ex.key) { e -> e.copy(note = text.trim()) } }
                    commenting = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { commenting = false }) { Text("Cancel") } },
        )
    }
}

/** A number with its name above it and minus and plus either side. */
@Composable
private fun StepField(f: BarField, modifier: Modifier, onChange: ((SessionSet) -> SessionSet) -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier) {
        Column(Modifier.padding(top = 6.dp, bottom = 2.dp)) {
            Text(
                f.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onChange { f.stepped(it, -1) } }) { Icon(Icons.Filled.Remove, f.less, Modifier.size(22.dp)) }
                NumberCell(
                    f.value, f.hint, f.decimal, done = false, targeted = false, modifier = Modifier.weight(1f), label = f.label,
                    transformation = f.transformation, same = f.same, plain = true,
                ) { t -> onChange { f.typed(it, t) } }
                IconButton(onClick = { onChange { f.stepped(it, 1) } }) { Icon(Icons.Filled.Add, f.more, Modifier.size(22.dp)) }
            }
        }
    }
}
