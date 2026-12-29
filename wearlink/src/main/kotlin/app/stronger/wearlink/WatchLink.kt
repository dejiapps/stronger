package app.stronger.wearlink

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * What the phone and the watch say to each other over the Wearable Data Layer. The phone runs the workout
 * and is the only place it is kept: it publishes a [WatchWorkout] at [WatchPaths.WORKOUT] whenever the live
 * workout changes (and deletes it when there is none), and the watch answers with [WatchCommand]s.
 *
 * Both sides read with [WatchJson], which skips what it doesn't know, so a phone and a watch a version
 * apart still understand each other.
 */
object WatchPaths {
    /** The data item holding the workout in progress, as [WatchWorkout.encode]. */
    const val WORKOUT = "/stronger/workout"
    /** A message from the watch: a [WatchCommand]. */
    const val COMMAND = "/stronger/command"
    /** A message from the phone when a rest ran out by itself, for the watch to buzz. */
    const val REST_OVER = "/stronger/rest-over"
    /** The data item holding what can be started while no workout is running, as [WatchStartList.encode]. */
    const val STARTS = "/stronger/starts"
    /** The data item holding the workout finished last, as [WatchSummary.encode]; deleted when the next one starts. */
    const val SUMMARY = "/stronger/summary"
    /** What every data item above begins with. */
    const val ALL = "/stronger"
    /** The data item the watch writes with the heart rate it measured during a workout, as [WatchHeart.encode]. */
    const val HEART = "/stronger/heart"
    /** The data item the watch writes about itself, as [WatchInfo.encode]. */
    const val WATCH = "/stronger/watch"
    /** A channel from the phone carrying a newer watch app's APK. */
    const val UPDATE = "/stronger/update"
}

val WatchJson = Json { ignoreUnknownKeys = true; coerceInputValues = true }

/** What a set of an exercise records; the phone's TrackingType. */
enum class WatchTracking { WEIGHT_REPS, REPS, DURATION, DISTANCE_DURATION }

/** A set's numbers as the phone shows them: the weight in the lifter's unit (or plates), the distance in theirs. */
@Serializable
data class WatchValues(val weight: Double? = null, val reps: Int? = null, val seconds: Int? = null, val distance: Double? = null) {
    val isBlank get() = weight == null && reps == null && seconds == null && distance == null

    /** These numbers, with [other]'s where one is missing. */
    fun or(other: WatchValues?) = if (other == null) this else WatchValues(weight ?: other.weight, reps ?: other.reps, seconds ?: other.seconds, distance ?: other.distance)
}

@Serializable
data class WatchSet(
    val key: Long,
    val done: Boolean = false,
    /** "" for a normal set, else the phone's letter for it: W, D or F. */
    val type: String = "",
    /** What is entered in the set so far. */
    val values: WatchValues = WatchValues(),
    /** What the phone would fill the blanks with when the set is ticked: its target, else last time's numbers. */
    val hint: WatchValues? = null,
) {
    /** What ticking the set as it stands would log. Blank when the phone has nothing to fill it with. */
    val filled get() = values.or(hint)
}

@Serializable
data class WatchExercise(
    val key: Long,
    val name: String,
    val tracking: WatchTracking = WatchTracking.WEIGHT_REPS,
    /** What [WatchValues.weight] is in: "kg", "lbs" or "plates". */
    val unit: String = "kg",
    /** How much one step of the weight is, in [unit]. */
    val step: Double = 2.5,
    val sets: List<WatchSet> = emptyList(),
) {
    /** The first set still to do. */
    val nextSet get() = sets.firstOrNull { !it.done }
}

/** The phone's stopwatch on a timed set. Times are the phone's clock, in milliseconds. */
@Serializable
data class WatchSetTimer(val exKey: Long, val setKey: Long, val startedAt: Long, val pausedAt: Long? = null, val targetSeconds: Int? = null)

@Serializable
data class WatchWorkout(
    val name: String,
    val paused: Boolean = false,
    /** "km" or "mi", for [WatchValues.distance]. */
    val distanceUnit: String = "km",
    val exercises: List<WatchExercise> = emptyList(),
    /** The exercise to do next, where the phone would turn to; null once every set is done. */
    val nextExKey: Long? = null,
    /** When the rest ends, on the phone's clock; null when not resting. */
    val restEndsAt: Long? = null,
    val restTotalSeconds: Int = 0,
    val setTimer: WatchSetTimer? = null,
    /**
     * True from a phone that takes [WatchAction.FINISH], [WatchAction.DISCARD], [WatchAction.PAUSE] and
     * [WatchAction.RESUME]. An older phone leaves it out, and the watch then offers none of them.
     */
    val canFinish: Boolean = false,
    /** When the workout began, on the phone's clock; 0 from an older phone. */
    val startedAt: Long = 0,
    /** Milliseconds paused so far, without the pause that is running. */
    val pausedMs: Long = 0,
    /** When the running pause began; null while not paused. */
    val pausedSince: Long? = null,
    /** Ticked sets the phone would ask about before saving, as likely typos: finishing is then left to the phone. */
    val suspects: Int = 0,
    /**
     * True from a phone that saves the heart rate the watch measures ([WatchHeart]). An older phone leaves it
     * out, and the watch then measures nothing: there would be nobody to give it to.
     */
    val heart: Boolean = false,
) {
    val nextExercise get() = exercises.firstOrNull { it.key == nextExKey }
    val doneSets get() = exercises.sumOf { e -> e.sets.count { it.done } }
    val openSets get() = exercises.sumOf { e -> e.sets.count { !it.done } }

    /** How long the workout has run, without its pauses; null when the phone didn't say when it began. */
    fun elapsedSeconds(now: Long): Long? = if (startedAt <= 0) null else (((pausedSince ?: now) - startedAt - pausedMs) / 1000).coerceAtLeast(0)

    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        /** Null for bytes that aren't a workout. */
        fun decode(bytes: ByteArray?): WatchWorkout? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

/** Something that can be started from the watch: a template, the program's next day, or an empty workout. */
@Serializable
data class WatchStart(
    /** The phone's own name for it, sent back with [WatchAction.START]. */
    val key: String,
    val name: String,
    /** A line under the name: "5 exercises", "Week 2 of 4". */
    val detail: String = "",
    /** The one the phone marks as up next. */
    val upNext: Boolean = false,
)

/** What the phone's Workout tab offers to start, in its order. */
@Serializable
data class WatchStartList(val items: List<WatchStart> = emptyList()) {
    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        /** [WatchStart.key] of a workout with no exercises yet. */
        const val EMPTY = "empty"

        fun decode(bytes: ByteArray?): WatchStartList? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

/** A workout that was just saved, in the words the phone's own summary uses. */
@Serializable
data class WatchSummary(
    val name: String,
    /** When it was saved, on the phone's clock. */
    val finishedAt: Long,
    val durationSeconds: Long = 0,
    val sets: Int = 0,
    /** Weight lifted, in [unit]; null when none of it counts (bodyweight, timed, cardio). */
    val volume: Double? = null,
    val unit: String = "kg",
    val records: Int = 0,
) {
    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        fun decode(bytes: ByteArray?): WatchSummary? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

/** How long after a workout was saved the watch still opens on its summary. */
const val SUMMARY_SHOWN_MS = 10 * 60_000L

/**
 * What the watch can ask for. New ones go at the end and are only sent to a phone that said it takes them
 * ([WatchWorkout.canFinish], or a [WatchStartList] being there at all): an older phone can't read a command
 * with an action it doesn't know, and does nothing.
 */
enum class WatchAction { TICK, UNTICK, ADD_SET, REST_ADD, REST_SUB, REST_SKIP, START, FINISH, DISCARD, PAUSE, RESUME }

/**
 * Something done on the watch. [weight] and [reps] go with [WatchAction.TICK] and are set only when the
 * lifter changed that number on the watch: a number left alone is filled in by the phone, exactly as when
 * the set is ticked there. [weight] is in the exercise's [WatchExercise.unit].
 */
@Serializable
data class WatchCommand(
    val action: WatchAction, val exKey: Long = 0, val setKey: Long = 0, val weight: Double? = null, val reps: Int? = null,
    /** With [WatchAction.START]: the [WatchStart.key] to start. */
    val key: String? = null,
) {
    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        /** Null for bytes that aren't a command this version knows. */
        fun decode(bytes: ByteArray?): WatchCommand? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

/** Seconds by which the watch's rest buttons move the rest. */
const val REST_STEP_SECONDS = 15

// ---- What the watch shows ----

/** A number without needless decimals: 60, 62.5, 137.28. */
fun watchNumber(v: Double): String {
    val r = (v * 100).roundToLong() / 100.0
    if (abs(r - r.roundToLong()) < 1e-6) return r.roundToLong().toString()
    return "%.2f".format(Locale.US, r).trimEnd('0').trimEnd('.')
}

/** [value] moved by [steps] of [step], never below zero, kept to two decimals. */
fun stepped(value: Double, step: Double, steps: Int): Double = (((value + step * steps).coerceAtLeast(0.0)) * 100).roundToLong() / 100.0

/** "1:45"; "1:02:03" from an hour up. */
fun watchClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.US, h, m, sec) else "%d:%02d".format(Locale.US, m, sec)
}

/** "plate" for one plate, else the unit as it is. */
fun unitFor(weight: Double, unit: String) = if (unit == "plates" && weight == 1.0) "plate" else unit

/** A set's numbers in a line: "62.5 kg × 8", "12 reps", "0:45", "5 km · 25:00". Empty for a blank set. */
fun WatchExercise.describe(v: WatchValues, distanceUnit: String): String = when (tracking) {
    WatchTracking.WEIGHT_REPS -> listOfNotNull(v.weight?.let { "${watchNumber(it)} ${unitFor(it, unit)}" }, v.reps?.toString()).joinToString(" × ")
    WatchTracking.REPS -> v.reps?.let { if (it == 1) "1 rep" else "$it reps" }.orEmpty()
    WatchTracking.DURATION -> v.seconds?.let { watchClock(it.toLong()) }.orEmpty()
    WatchTracking.DISTANCE_DURATION -> listOfNotNull(v.distance?.let { "${watchNumber(it)} $distanceUnit" }, v.seconds?.let { watchClock(it.toLong()) }).joinToString(" · ")
}

/** A summary's numbers on two lines: "42:10 · 12 sets" and "5,240 kg · 2 records" (the second empty with neither). */
fun WatchSummary.lines(): Pair<String, String> {
    val first = "${watchClock(durationSeconds)} · $sets ${if (sets == 1) "set" else "sets"}"
    val lifted = volume?.takeIf { it > 0 }?.let { "%,d %s".format(Locale.US, it.roundToLong(), unit) }
    val best = records.takeIf { it > 0 }?.let { "$it ${if (it == 1) "record" else "records"}" }
    return first to listOfNotNull(lifted, best).joinToString(" · ")
}

// ---- Updating the watch app from the phone ----

/** Where the watch app's update is up to, as the watch tells the phone. */
enum class WatchUpdateStep {
    /** The file is arriving. */
    RECEIVING,
    /** It checked out and Android is installing it; the watch app restarts when that's done. */
    INSTALLING,
    /** The watch hasn't been told it may install its own updates: the lifter has to allow it there. */
    NEEDS_PERMISSION,
    /** Android is asking on the watch whether to install it. */
    NEEDS_CONFIRM,
    /** Refused or failed; [WatchInfo.message] says why. */
    FAILED,
}

/**
 * The watch app about itself, as a data item at [WatchPaths.WATCH]: which version it is and, while the phone
 * is updating it, how that is going. Stronger 1.0.28 and older publish none, which is how the phone knows a
 * watch app it can't update.
 */
@Serializable
data class WatchInfo(
    val versionCode: Long,
    val versionName: String = "",
    /** True from a watch app that takes its own update over [WatchPaths.UPDATE]. */
    val canUpdate: Boolean = false,
    /** A [WatchUpdateStep]'s name; null when no update is under way. Text, so a step from a newer watch still reads. */
    val step: String? = null,
    /** With [WatchUpdateStep.FAILED]: why, in words for the phone to show. */
    val message: String = "",
    /** When this was written, on the watch's clock: makes two identical reports two changes. */
    val at: Long = 0,
) {
    /** Null for no update under way, and for a step this version doesn't know. */
    val updateStep get() = WatchUpdateStep.entries.firstOrNull { it.name == step }

    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        fun decode(bytes: ByteArray?): WatchInfo? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

/** What an APK file says it is: enough to tell whether it may go over an installed app. */
data class ApkFacts(val packageName: String, val versionCode: Long, val signers: Set<String>)

/**
 * Why [candidate] must not be installed over [installed], in words for the lifter; null when it may. It has
 * to be the same app, newer, and signed with exactly the same key: what Android itself insists on, checked
 * first so a wrong file is turned away with a reason and never reaches the installer.
 */
fun updateRefusal(candidate: ApkFacts?, installed: ApkFacts): String? = when {
    candidate == null -> "The file isn't a valid app."
    candidate.packageName != installed.packageName -> "The file isn't this app (${candidate.packageName})."
    candidate.versionCode <= installed.versionCode -> "The file isn't newer than the watch app."
    installed.signers.isEmpty() || candidate.signers != installed.signers -> "The file is signed with a different key than the watch app."
    else -> null
}

// ---- Heart rate, measured on the watch ----

/**
 * The heart rate the watch measured during one workout, so far or in all: a data item at [WatchPaths.HEART],
 * rewritten every half minute while the workout runs and once more when it ends. A data item and not
 * messages, so the figures still arrive when the watch was out of reach at the end.
 */
@Serializable
data class WatchHeart(
    /** [WatchWorkout.startedAt] of the workout it belongs to: how the phone knows which one. */
    val startedAt: Long,
    val min: Int,
    val avg: Int,
    val max: Int,
    /** How many readings these are of. */
    val count: Int,
    /** When the last reading was taken, on the watch's clock. */
    val at: Long = 0,
) {
    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        fun decode(bytes: ByteArray?): WatchHeart? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
                ?.takeIf { it.count > 0 && it.min in PLAUSIBLE_BPM && it.max in PLAUSIBLE_BPM && it.min <= it.avg && it.avg <= it.max }
    }
}

/** What a heart can do; a sensor's zero while it finds the pulse, or a spike off the wrist, is no reading. */
val PLAUSIBLE_BPM = 30..230

/** The lowest, highest and mean of the readings of one workout, kept without keeping the readings. */
data class HeartStats(val startedAt: Long, val count: Int = 0, val sum: Long = 0, val min: Int = 0, val max: Int = 0) {
    /** With one more reading; unchanged for one that isn't [PLAUSIBLE_BPM]. */
    fun plus(bpm: Double): HeartStats {
        val b = Math.round(bpm).toInt()
        if (bpm.isNaN() || b !in PLAUSIBLE_BPM) return this
        return copy(count = count + 1, sum = sum + b, min = if (count == 0) b else minOf(min, b), max = maxOf(max, b))
    }

    /** Null before the first reading. */
    fun report(at: Long): WatchHeart? =
        if (count == 0) null else WatchHeart(startedAt, min, Math.round(sum.toDouble() / count).toInt(), max, count, at)
}
