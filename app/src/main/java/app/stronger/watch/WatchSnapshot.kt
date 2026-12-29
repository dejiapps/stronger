package app.stronger.watch

import app.stronger.data.ActiveWorkout
import app.stronger.data.DistanceUnit
import app.stronger.data.Equipment
import app.stronger.data.ExerciseEntity
import app.stronger.data.Session
import app.stronger.data.SessionSet
import app.stronger.data.SetEntity
import app.stronger.data.TrackingType
import app.stronger.data.WeightUnit
import app.stronger.data.addSet
import app.stronger.data.defaultIncrementKg
import app.stronger.data.exerciseAfter
import app.stronger.data.isPaused
import app.stronger.data.loadUnit
import app.stronger.data.of
import app.stronger.data.suggestionFor
import app.stronger.data.updateSet
import app.stronger.ui.fromKg
import app.stronger.ui.toKg
import app.stronger.wearlink.REST_STEP_SECONDS
import app.stronger.wearlink.WatchAction
import app.stronger.wearlink.WatchCommand
import app.stronger.wearlink.WatchExercise
import app.stronger.wearlink.WatchSet
import app.stronger.wearlink.WatchSetTimer
import app.stronger.wearlink.WatchTracking
import app.stronger.wearlink.WatchValues
import app.stronger.wearlink.WatchWorkout

/**
 * The watch is a remote for the workout running here: this file is what it is shown ([watchSnapshot]) and
 * what its taps do ([handle]). Nothing is kept on the watch.
 */

private fun round2(v: Double) = Math.round(v * 100) / 100.0

/**
 * The exercise to do next: where the phone turns to after the last set ticked ([exerciseAfter]), so a
 * superset alternates and an exercise started out of order is finished first. Before any set is ticked,
 * or once that exercise has nothing left, it's the first one down the workout with a set to do.
 */
fun Session.nextExerciseKey(): Long? {
    val open = exercises.filter { e -> e.sets.any { !it.done } }
    val last = exercises
        .mapNotNull { e -> e.sets.filter { it.done }.mapNotNull { it.doneAt }.maxOrNull()?.let { e.key to it } }
        .maxByOrNull { it.second }?.first
    val turnTo = last?.let { exerciseAfter(it) ?: it }
    return (open.firstOrNull { it.key == turnTo } ?: open.firstOrNull())?.key
}

/**
 * The live workout as the watch shows it. Weights are in the unit the phone shows them in ([unit], or
 * plates on a machine) and each set carries the numbers the phone would fill its blanks with, from the
 * same [suggestionFor] ticking a set uses.
 */
fun watchSnapshot(s: Session, previous: Map<Long, List<SetEntity>>, info: (Long) -> ExerciseEntity?, unit: WeightUnit, distance: DistanceUnit): WatchWorkout {
    fun values(set: SessionSet, loadUnit: WeightUnit) = WatchValues(
        weight = set.load?.let { round2(loadUnit.fromKg(it)) },
        reps = set.reps,
        seconds = set.seconds,
        distance = set.distanceKm?.let { round2(distance.fromKm(it)) },
    )
    return WatchWorkout(
        name = s.name,
        paused = s.isPaused,
        distanceUnit = distance.label,
        exercises = s.exercises.map { ex ->
            val e = info(ex.exerciseId)
            val loadUnit = ex.loadUnit(unit)
            val last = previous.of(ex)
            WatchExercise(
                key = ex.key,
                name = e?.name ?: "Exercise",
                tracking = WatchTracking.valueOf((e?.tracking ?: TrackingType.WEIGHT_REPS).name),
                unit = loadUnit.label,
                step = if (loadUnit == WeightUnit.PLATES) 1.0 else round2(unit.fromKg(e?.incrementKg ?: defaultIncrementKg(e?.equipment ?: Equipment.OTHER, unit))),
                sets = ex.sets.mapIndexed { i, set ->
                    WatchSet(
                        key = set.key,
                        done = set.done,
                        type = set.type.short,
                        values = values(set, loadUnit),
                        hint = if (set.done) null else suggestionFor(ex, i, last, e, loadUnit)?.let { values(it, loadUnit) }?.takeUnless { it.isBlank },
                    )
                },
            )
        },
        nextExKey = s.nextExerciseKey(),
        restEndsAt = s.restEndsAt,
        restTotalSeconds = s.restTotalSeconds,
        setTimer = s.setTimer?.let { WatchSetTimer(it.exKey, it.setKey, it.startedAt, it.pausedAt, it.targetSeconds) },
    )
}

/**
 * Does what was tapped on the watch, through the same calls the workout screen and the notification make,
 * so blanks are filled, records marked and the rest started as they are here. A command for a set or an
 * exercise that is gone by now (deleted here in the meantime) does nothing, and so does ticking a set
 * that's already ticked: a message may arrive late or twice.
 */
fun ActiveWorkout.handle(cmd: WatchCommand, unit: WeightUnit) {
    when (cmd.action) {
        WatchAction.REST_ADD -> return adjustRest(REST_STEP_SECONDS)
        WatchAction.REST_SUB -> return adjustRest(-REST_STEP_SECONDS)
        WatchAction.REST_SKIP -> return skipRest()
        else -> {}
    }
    val ex = session.value?.exercises?.firstOrNull { it.key == cmd.exKey } ?: return
    if (cmd.action == WatchAction.ADD_SET) return update { it.addSet(ex.key) }
    val set = ex.sets.firstOrNull { it.key == cmd.setKey } ?: return
    when (cmd.action) {
        WatchAction.UNTICK -> if (set.done) toggleSet(ex.key, set.key)
        WatchAction.TICK -> {
            if (set.done) return
            // Numbers changed on the watch, typed in as they would be here. Only lifts have any to change.
            val tracking = exerciseInfo(ex.exerciseId)?.tracking ?: TrackingType.WEIGHT_REPS
            val weight = cmd.weight?.takeIf { tracking == TrackingType.WEIGHT_REPS && it >= 0 }
            val reps = cmd.reps?.takeIf { (tracking == TrackingType.WEIGHT_REPS || tracking == TrackingType.REPS) && it >= 0 }
            if (weight != null || reps != null) update { s ->
                s.updateSet(ex.key, set.key) { x ->
                    val weighed = when {
                        weight == null -> x
                        ex.machineId != null -> x.copy(plates = weight, weightKg = null)
                        else -> x.copy(weightKg = unit.toKg(weight), plates = null)
                    }
                    if (reps == null) weighed else weighed.copy(reps = reps, pauseReps = emptyList())
                }
            }
            toggleSet(ex.key, set.key)
        }
        else -> {}
    }
}
