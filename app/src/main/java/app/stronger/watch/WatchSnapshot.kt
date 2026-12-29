package app.stronger.watch

import app.stronger.data.ActiveWorkout
import app.stronger.data.DEFAULT_POOL_DRAW
import app.stronger.data.ProgramEntity
import app.stronger.data.Repository
import app.stronger.data.TemplateEntity
import app.stronger.data.WorkoutEntity
import app.stronger.data.countsVolume
import app.stronger.data.doneSetCount
import app.stronger.data.nextTemplate
import app.stronger.data.pausedSince
import app.stronger.data.upNext
import app.stronger.data.volumeLiftedKg
import app.stronger.data.weeks
import app.stronger.ui.plural
import app.stronger.ui.workout.defaultWorkoutName
import app.stronger.wearlink.WatchStart
import app.stronger.wearlink.WatchStartList
import app.stronger.wearlink.WatchSummary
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
import kotlinx.coroutines.flow.first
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
fun watchSnapshot(s: Session, previous: Map<Long, List<SetEntity>>, info: (Long) -> ExerciseEntity?, unit: WeightUnit, distance: DistanceUnit, suspects: Int = 0): WatchWorkout {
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
        heart = true,
        canFinish = true,
        startedAt = s.startedAt,
        pausedMs = s.pauses.sumOf { p -> p.to?.let { (it - p.from.coerceAtLeast(s.startedAt)).coerceAtLeast(0) } ?: 0L },
        pausedSince = s.pausedSince,
        suspects = suspects,
    )
}

// ---- Starting a workout ----

/** Templates past this many are left off the watch's list: it is for the few done week to week. */
const val WATCH_START_LIMIT = 20
private const val WATCH_NAME_LENGTH = 40

private fun programKey(programId: Long, dayKey: Long, templateId: Long) = "p:$programId:$dayKey:$templateId"
private fun templateKey(id: Long) = "t:$id"

/**
 * What the Workout tab offers to start, in its order: the current program's next day first, or else the
 * template the rotation says is up next ([nextTemplate]); then the templates; an empty workout last.
 * [exerciseCount] is how many exercises a template has.
 */
fun watchStarts(
    templates: List<TemplateEntity>, programs: List<ProgramEntity>, workouts: List<WorkoutEntity>,
    exerciseCount: (TemplateEntity) -> Int, now: Long = System.currentTimeMillis(),
): WatchStartList {
    val byId = templates.associateBy { it.id }
    val current = programs.firstOrNull { it.isCurrent }
    val weeks = current?.weeks().orEmpty()
    val day = weeks.upNext(current?.nextDayKey) { it in byId }
    val upNext = if (current == null) nextTemplate(templates, workouts, now) else null
    fun name(t: TemplateEntity) = t.name.ifBlank { "Workout" }.take(WATCH_NAME_LENGTH)
    val programDay = if (current != null && day != null) byId[day.templateId]?.let { t ->
        WatchStart(programKey(current.id, day.key, t.id), name(t), "Week ${day.week + 1} of ${weeks.size}", upNext = true)
    } else null
    val listed = templates.sortedByDescending { it.id == upNext }.take(WATCH_START_LIMIT).map { t ->
        val n = exerciseCount(t)
        WatchStart(templateKey(t.id), name(t), if (t.isPool) "Pool · draws ${minOf(t.poolDraw ?: DEFAULT_POOL_DRAW, n)} of $n" else plural(n, "exercise"), upNext = t.id == upNext)
    }
    return WatchStartList(listOfNotNull(programDay) + listed + WatchStart(WatchStartList.EMPTY, "Empty workout"))
}

/**
 * The workout a [WatchStart.key] names, built as the Workout tab builds it; null when it is gone by now
 * (the template or the program deleted since the list was sent). A pool draws as many as its preview
 * would offer.
 */
suspend fun Repository.sessionForWatch(key: String): Session? {
    suspend fun fromTemplate(id: Long): Session? {
        val t = template(id) ?: return null
        if (!t.isPool) return sessionFromTemplate(t)
        val size = templateExercises(t).size
        return if (size == 0) null else sessionFromPool(t, minOf(t.poolDraw ?: DEFAULT_POOL_DRAW, size))
    }
    val parts = key.split(':')
    return when {
        key == WatchStartList.EMPTY -> Session(name = defaultWorkoutName())
        parts.size == 2 && parts[0] == "t" -> parts[1].toLongOrNull()?.let { fromTemplate(it) }
        parts.size == 4 && parts[0] == "p" -> {
            val (programId, dayKey, templateId) = parts.drop(1).map { it.toLongOrNull() ?: return null }
            // The day may have been pointed at another template since: then the list is stale, and nothing starts.
            val day = programs.first().firstOrNull { it.id == programId }?.weeks()?.flatMap { it.days }?.firstOrNull { it.key == dayKey && it.templateId == templateId } ?: return null
            fromTemplate(day.templateId)?.copy(programId = programId, programDayKey = dayKey)
        }
        else -> null
    }
}

/** A saved workout in the numbers its summary shows on the phone. */
fun watchSummary(w: WorkoutEntity, sets: List<SetEntity>, info: (Long) -> ExerciseEntity?, unit: WeightUnit) = WatchSummary(
    name = w.name,
    finishedAt = w.endedAt,
    durationSeconds = w.durationMillis / 1000,
    sets = sets.size,
    volume = volumeLiftedKg(sets) { countsVolume(info(it)) }.takeIf { it > 0 }?.let { round2(unit.fromKg(it)) },
    unit = unit.label,
    records = sets.count { it.prMask != 0 },
)

/**
 * Everything the watch can ask for. Starting, finishing and discarding go through what the phone's own
 * buttons call; the rest is [handle].
 *
 * A workout already running is never replaced from the watch, and one isn't saved from there when the
 * phone would ask something first that the watch can't show: with nothing ticked (the phone refuses too),
 * or with a set that looks like a typo ([ActiveWorkout.suspects]). The watch knows both and says so.
 */
suspend fun ActiveWorkout.handleWatch(cmd: WatchCommand, repo: Repository, unit: WeightUnit) {
    when (cmd.action) {
        WatchAction.START -> {
            if (isActive) return
            val session = cmd.key?.let { repo.sessionForWatch(it) } ?: return
            // Asked again, as building it took a moment: two taps must not start two.
            if (!isActive) start(session)
        }
        WatchAction.FINISH -> {
            val s = session.value ?: return
            if (s.doneSetCount == 0 || suspects().isNotEmpty()) return
            finish()
        }
        WatchAction.DISCARD -> discard()
        WatchAction.PAUSE -> pause()
        WatchAction.RESUME -> resume()
        else -> handle(cmd, unit)
    }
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

/** Stores what the watch measured with the workout it belongs to, if that one is saved (see [Repository.saveWatchHeart]). */
suspend fun Repository.saveWatchHeart(h: app.stronger.wearlink.WatchHeart): Boolean = saveWatchHeart(h.startedAt, h.min, h.avg, h.max)
