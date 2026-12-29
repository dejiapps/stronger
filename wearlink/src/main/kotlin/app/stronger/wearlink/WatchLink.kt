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
) {
    val nextExercise get() = exercises.firstOrNull { it.key == nextExKey }

    fun encode(): ByteArray = WatchJson.encodeToString(serializer(), this).toByteArray()

    companion object {
        /** Null for bytes that aren't a workout. */
        fun decode(bytes: ByteArray?): WatchWorkout? =
            bytes?.let { runCatching { WatchJson.decodeFromString(serializer(), it.decodeToString()) }.getOrNull() }
    }
}

enum class WatchAction { TICK, UNTICK, ADD_SET, REST_ADD, REST_SUB, REST_SKIP }

/**
 * Something done on the watch. [weight] and [reps] go with [WatchAction.TICK] and are set only when the
 * lifter changed that number on the watch: a number left alone is filled in by the phone, exactly as when
 * the set is ticked there. [weight] is in the exercise's [WatchExercise.unit].
 */
@Serializable
data class WatchCommand(val action: WatchAction, val exKey: Long = 0, val setKey: Long = 0, val weight: Double? = null, val reps: Int? = null) {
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
