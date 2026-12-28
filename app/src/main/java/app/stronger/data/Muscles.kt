package app.stronger.data

import app.stronger.data.Muscle.ABS
import app.stronger.data.Muscle.ADDUCTORS
import app.stronger.data.Muscle.BICEPS
import app.stronger.data.Muscle.CALVES
import app.stronger.data.Muscle.CHEST
import app.stronger.data.Muscle.FOREARMS
import app.stronger.data.Muscle.GLUTES
import app.stronger.data.Muscle.HAMSTRINGS
import app.stronger.data.Muscle.LATS
import app.stronger.data.Muscle.LOWER_BACK
import app.stronger.data.Muscle.OBLIQUES
import app.stronger.data.Muscle.QUADS
import app.stronger.data.Muscle.SHOULDERS
import app.stronger.data.Muscle.TRAPS
import app.stronger.data.Muscle.TRICEPS
import app.stronger.data.Muscle.UPPER_BACK

/** A muscle the body map can colour. [LATS] and [UPPER_BACK] share one area of the drawing. */
enum class Muscle(val label: String) {
    CHEST("Chest"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    ABS("Abs"),
    OBLIQUES("Obliques"),
    TRAPS("Traps"),
    LATS("Lats"),
    UPPER_BACK("Upper back"),
    LOWER_BACK("Lower back"),
    GLUTES("Glutes"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    ADDUCTORS("Adductors"),
    CALVES("Calves"),
}

/**
 * The muscles an exercise works: [primary] do most of it, [secondary] help. [estimated] when it was
 * worked out from the name or body part rather than listed for this exercise.
 */
data class MuscleUse(val primary: Set<Muscle>, val secondary: Set<Muscle> = emptySet(), val estimated: Boolean = false) {
    val isEmpty: Boolean get() = primary.isEmpty() && secondary.isEmpty()
}

private fun works(vararg m: Muscle) = MuscleUse(linkedSetOf(*m))
private fun MuscleUse.and(vararg m: Muscle) = copy(secondary = linkedSetOf(*m))

private val Press = works(CHEST).and(SHOULDERS, TRICEPS)
private val Fly = works(CHEST).and(SHOULDERS)
private val Deadlift = works(GLUTES, HAMSTRINGS, LOWER_BACK).and(QUADS, TRAPS, FOREARMS, UPPER_BACK)
private val Row = works(UPPER_BACK, LATS).and(BICEPS, SHOULDERS, FOREARMS)
private val Pulldown = works(LATS).and(BICEPS, UPPER_BACK, FOREARMS)
private val ChinUp = works(LATS, BICEPS).and(UPPER_BACK, FOREARMS)
private val BackExtension = works(LOWER_BACK).and(GLUTES, HAMSTRINGS)
private val Shrug = works(TRAPS).and(FOREARMS)
private val OverheadPress = works(SHOULDERS).and(TRICEPS, TRAPS)
private val LateralRaise = works(SHOULDERS).and(TRAPS)
private val RearDelt = works(SHOULDERS).and(UPPER_BACK, TRAPS)
private val Curl = works(BICEPS).and(FOREARMS)
private val TricepsOnly = works(TRICEPS)
private val Squat = works(QUADS, GLUTES).and(HAMSTRINGS, ADDUCTORS, LOWER_BACK)
private val Lunge = works(QUADS, GLUTES).and(HAMSTRINGS, ADDUCTORS, CALVES)
private val HipHinge = works(HAMSTRINGS, GLUTES).and(LOWER_BACK, FOREARMS)
private val LegCurl = works(HAMSTRINGS).and(CALVES)
private val HipThrust = works(GLUTES).and(HAMSTRINGS, QUADS)
private val CalfRaise = works(CALVES)
private val Crunch = works(ABS).and(OBLIQUES)
private val LegRaise = works(ABS).and(OBLIQUES, QUADS)
private val HangingRaise = works(ABS).and(OBLIQUES, QUADS, FOREARMS)
private val Clean = works(QUADS, GLUTES, HAMSTRINGS, TRAPS).and(LOWER_BACK, SHOULDERS, CALVES, FOREARMS)
private val Snatch = works(QUADS, GLUTES, HAMSTRINGS, TRAPS, SHOULDERS).and(LOWER_BACK, CALVES, TRICEPS)
private val Legs = works(QUADS, CALVES).and(HAMSTRINGS, GLUTES)

/**
 * Muscles for each built-in exercise, by its name in [SeedExercises]. Started from
 * yuhonas/free-exercise-db (Unlicense) where it has the same exercise, then filled in and corrected
 * by hand, in the muscles the body drawing has.
 */
internal val SeedMuscles: Map<String, MuscleUse> = mapOf(
    // Chest
    "Bench Press (Barbell)" to Press,
    "Bench Press (Dumbbell)" to Press,
    "Bench Press (Smith Machine)" to Press,
    "Incline Bench Press (Barbell)" to Press,
    "Incline Bench Press (Dumbbell)" to Press,
    "Decline Bench Press (Barbell)" to works(CHEST).and(TRICEPS, SHOULDERS),
    "Chest Press (Machine)" to Press,
    "Chest Fly (Dumbbell)" to Fly,
    "Chest Fly (Machine)" to Fly,
    "Cable Crossover" to Fly,
    "Around the World" to Fly,
    "Push Up" to works(CHEST).and(SHOULDERS, TRICEPS, ABS),
    "Incline Push Up" to works(CHEST).and(SHOULDERS, TRICEPS, ABS),
    "Decline Push Up" to works(CHEST, SHOULDERS).and(TRICEPS, ABS),
    "Chest Dip" to works(CHEST, TRICEPS).and(SHOULDERS),
    "Chest Dip (Assisted)" to works(CHEST, TRICEPS).and(SHOULDERS),
    "Pullover (Dumbbell)" to works(CHEST, LATS).and(TRICEPS),
    // Back
    "Deadlift (Barbell)" to Deadlift,
    "Deadlift (Trap Bar)" to works(QUADS, GLUTES, HAMSTRINGS).and(LOWER_BACK, TRAPS, FOREARMS),
    "Sumo Deadlift (Barbell)" to works(GLUTES, QUADS, HAMSTRINGS).and(ADDUCTORS, LOWER_BACK, TRAPS, FOREARMS),
    "Bent Over Row (Barbell)" to works(UPPER_BACK, LATS).and(BICEPS, SHOULDERS, LOWER_BACK, FOREARMS),
    "Bent Over One Arm Row (Dumbbell)" to Row,
    "Pendlay Row (Barbell)" to works(UPPER_BACK, LATS).and(BICEPS, SHOULDERS, LOWER_BACK, FOREARMS),
    "T Bar Row" to works(UPPER_BACK, LATS).and(BICEPS, SHOULDERS, LOWER_BACK, FOREARMS),
    "Seated Row (Cable)" to Row,
    "Seated Row (Machine)" to Row,
    "Chest Supported Row (Dumbbell)" to Row,
    "Lat Pulldown (Cable)" to Pulldown,
    "Lat Pulldown (Machine)" to Pulldown,
    "Lat Pulldown - Close Grip (Cable)" to Pulldown,
    "Straight Arm Pulldown (Cable)" to works(LATS).and(TRICEPS, ABS),
    "Pull Up" to Pulldown,
    "Pull Up (Weighted)" to Pulldown,
    "Pull Up (Assisted)" to Pulldown,
    "Chin Up" to ChinUp,
    "Chin Up (Weighted)" to ChinUp,
    "Inverted Row" to works(UPPER_BACK, LATS).and(BICEPS, SHOULDERS, ABS),
    "Back Extension" to BackExtension,
    "Back Extension (Machine)" to BackExtension,
    "Good Morning (Barbell)" to works(HAMSTRINGS, LOWER_BACK).and(GLUTES),
    "Rack Pull (Barbell)" to works(LOWER_BACK, GLUTES, TRAPS).and(HAMSTRINGS, FOREARMS, UPPER_BACK),
    "Shrug (Barbell)" to Shrug,
    "Shrug (Dumbbell)" to Shrug,
    "Face Pull (Cable)" to RearDelt,
    "Dead Hang" to works(FOREARMS).and(LATS, SHOULDERS),
    // Shoulders
    "Overhead Press (Barbell)" to works(SHOULDERS).and(TRICEPS, TRAPS, ABS),
    "Overhead Press (Dumbbell)" to works(SHOULDERS).and(TRICEPS, TRAPS, ABS),
    "Seated Overhead Press (Dumbbell)" to OverheadPress,
    "Shoulder Press (Machine)" to OverheadPress,
    "Arnold Press (Dumbbell)" to OverheadPress,
    "Push Press (Barbell)" to works(SHOULDERS).and(TRICEPS, QUADS, GLUTES, TRAPS),
    "Lateral Raise (Dumbbell)" to LateralRaise,
    "Lateral Raise (Cable)" to LateralRaise,
    "Lateral Raise (Machine)" to LateralRaise,
    "Front Raise (Dumbbell)" to works(SHOULDERS).and(CHEST, TRAPS),
    "Reverse Fly (Dumbbell)" to RearDelt,
    "Reverse Fly (Machine)" to RearDelt,
    "Upright Row (Barbell)" to works(SHOULDERS, TRAPS).and(BICEPS, FOREARMS),
    "Handstand Push Up" to works(SHOULDERS).and(TRICEPS, TRAPS, ABS),
    "Pike Push Up" to works(SHOULDERS).and(TRICEPS, CHEST),
    "Handstand Hold" to works(SHOULDERS).and(TRAPS, TRICEPS, ABS, FOREARMS),
    "Resistance Band Pull Apart" to RearDelt,
    // Arms
    "Bicep Curl (Barbell)" to Curl,
    "Bicep Curl (Dumbbell)" to Curl,
    "Bicep Curl (Cable)" to Curl,
    "Bicep Curl (Machine)" to Curl,
    "EZ Bar Curl" to Curl,
    "Hammer Curl (Dumbbell)" to works(BICEPS, FOREARMS),
    "Incline Curl (Dumbbell)" to Curl,
    "Preacher Curl (Barbell)" to Curl,
    "Preacher Curl (Dumbbell)" to Curl,
    "Concentration Curl (Dumbbell)" to Curl,
    "Reverse Curl (Barbell)" to works(FOREARMS, BICEPS),
    "Triceps Pushdown (Cable - Straight Bar)" to TricepsOnly,
    "Triceps Pushdown (Cable - Rope)" to TricepsOnly,
    "Triceps Extension (Dumbbell)" to TricepsOnly,
    "Triceps Extension (Cable)" to TricepsOnly,
    "Skullcrusher (Barbell)" to TricepsOnly,
    "Skullcrusher (Dumbbell)" to TricepsOnly,
    "Close Grip Bench Press (Barbell)" to works(TRICEPS).and(CHEST, SHOULDERS),
    "Triceps Dip" to works(TRICEPS).and(CHEST, SHOULDERS),
    "Bench Dip" to works(TRICEPS).and(CHEST, SHOULDERS),
    "Wrist Curl (Barbell)" to works(FOREARMS),
    // Legs
    "Squat (Barbell)" to Squat,
    "Front Squat (Barbell)" to works(QUADS, GLUTES).and(ABS, HAMSTRINGS, ADDUCTORS, UPPER_BACK),
    "Squat (Smith Machine)" to Squat,
    "Goblet Squat (Kettlebell)" to works(QUADS, GLUTES).and(ABS, HAMSTRINGS, ADDUCTORS),
    "Hack Squat" to works(QUADS).and(GLUTES, HAMSTRINGS, ADDUCTORS),
    "Leg Press" to works(QUADS, GLUTES).and(HAMSTRINGS, ADDUCTORS, CALVES),
    "Romanian Deadlift (Barbell)" to HipHinge,
    "Romanian Deadlift (Dumbbell)" to HipHinge,
    "Stiff Leg Deadlift (Barbell)" to HipHinge,
    "Bulgarian Split Squat (Dumbbell)" to Lunge,
    "Lunge (Dumbbell)" to Lunge,
    "Lunge (Barbell)" to Lunge,
    "Walking Lunge (Dumbbell)" to Lunge,
    "Step Up (Dumbbell)" to Lunge,
    "Leg Extension (Machine)" to works(QUADS),
    "Lying Leg Curl (Machine)" to LegCurl,
    "Seated Leg Curl (Machine)" to LegCurl,
    "Hip Thrust (Barbell)" to HipThrust,
    "Hip Thrust (Machine)" to HipThrust,
    "Glute Bridge" to works(GLUTES).and(HAMSTRINGS, LOWER_BACK),
    "Hip Abductor (Machine)" to works(GLUTES),
    "Hip Adductor (Machine)" to works(ADDUCTORS),
    "Standing Calf Raise (Machine)" to CalfRaise,
    "Standing Calf Raise (Dumbbell)" to CalfRaise,
    "Seated Calf Raise (Machine)" to CalfRaise,
    "Nordic Hamstring Curl" to works(HAMSTRINGS).and(GLUTES, CALVES, LOWER_BACK),
    "Pistol Squat" to works(QUADS, GLUTES).and(HAMSTRINGS, ADDUCTORS, CALVES, ABS),
    "Air Squat" to works(QUADS, GLUTES).and(HAMSTRINGS, ADDUCTORS),
    "Box Jump" to works(QUADS, GLUTES, CALVES).and(HAMSTRINGS),
    "Wall Sit" to works(QUADS).and(GLUTES, CALVES),
    // Core
    "Plank" to works(ABS).and(OBLIQUES, SHOULDERS, LOWER_BACK),
    "Side Plank" to works(OBLIQUES).and(ABS, SHOULDERS, GLUTES),
    "Hollow Body Hold" to works(ABS).and(OBLIQUES, QUADS),
    "L-Sit Hold" to works(ABS, QUADS).and(TRICEPS, SHOULDERS, OBLIQUES),
    "Crunch" to Crunch,
    "Crunch (Machine)" to Crunch,
    "Cable Crunch" to Crunch,
    "Sit Up" to works(ABS).and(OBLIQUES, QUADS),
    "Hanging Leg Raise" to HangingRaise,
    "Hanging Knee Raise" to HangingRaise,
    "Lying Leg Raise" to LegRaise,
    "Russian Twist" to works(OBLIQUES, ABS),
    "Ab Wheel" to works(ABS).and(OBLIQUES, LATS, SHOULDERS, TRICEPS),
    "Toes To Bar" to works(ABS).and(OBLIQUES, QUADS, LATS, FOREARMS),
    "Pallof Press (Cable)" to works(OBLIQUES, ABS).and(SHOULDERS),
    "Dead Bug" to Crunch,
    "Mountain Climber" to works(ABS).and(QUADS, SHOULDERS, OBLIQUES),
    // Full body & Olympic
    "Kettlebell Swing" to works(GLUTES, HAMSTRINGS).and(LOWER_BACK, SHOULDERS, ABS, FOREARMS),
    "Turkish Get Up (Kettlebell)" to works(SHOULDERS, ABS).and(GLUTES, QUADS, OBLIQUES, TRICEPS),
    "Burpee" to works(QUADS, CHEST).and(SHOULDERS, TRICEPS, GLUTES, ABS, CALVES),
    "Ball Slams" to works(ABS, LATS).and(SHOULDERS, TRICEPS, GLUTES, QUADS),
    "Thruster (Barbell)" to works(QUADS, GLUTES, SHOULDERS).and(TRICEPS, ABS, HAMSTRINGS),
    "Farmer's Walk (Dumbbell)" to works(FOREARMS, TRAPS).and(ABS, OBLIQUES, GLUTES, QUADS, CALVES),
    "Battle Ropes" to works(SHOULDERS).and(FOREARMS, ABS, UPPER_BACK, QUADS),
    "Jump Rope" to works(CALVES).and(QUADS, SHOULDERS, FOREARMS),
    "Muscle Up" to works(LATS, CHEST, TRICEPS).and(BICEPS, SHOULDERS, ABS, FOREARMS),
    "Clean (Barbell)" to Clean,
    "Power Clean" to Clean,
    "Hang Clean (Barbell)" to Clean,
    "Clean and Jerk (Barbell)" to works(QUADS, GLUTES, HAMSTRINGS, TRAPS, SHOULDERS).and(LOWER_BACK, TRICEPS, CALVES, FOREARMS),
    "Snatch (Barbell)" to Snatch,
    "Power Snatch (Barbell)" to Snatch,
    // Cardio
    "Running" to Legs,
    "Running (Treadmill)" to Legs,
    "Cycling" to works(QUADS).and(GLUTES, HAMSTRINGS, CALVES),
    "Cycling (Indoor)" to works(QUADS).and(GLUTES, HAMSTRINGS, CALVES),
    "Rowing (Machine)" to works(QUADS, UPPER_BACK, LATS).and(GLUTES, HAMSTRINGS, BICEPS, LOWER_BACK),
    "Elliptical Trainer" to works(QUADS, GLUTES).and(HAMSTRINGS, CALVES),
    "Stair Climber" to works(QUADS, GLUTES).and(CALVES, HAMSTRINGS),
    "Walking" to Legs,
    "Swimming" to works(LATS, SHOULDERS).and(TRICEPS, CHEST, ABS, QUADS),
    "Aerobics" to Legs,
)

/** What an exercise most likely works when all that's known is its body part. */
private fun bodyPartMuscles(part: BodyPart): MuscleUse = when (part) {
    BodyPart.CHEST -> Press
    BodyPart.BACK -> works(LATS, UPPER_BACK).and(BICEPS)
    BodyPart.SHOULDERS -> works(SHOULDERS)
    BodyPart.ARMS -> works(BICEPS, TRICEPS).and(FOREARMS)
    BodyPart.LEGS -> works(QUADS, GLUTES, HAMSTRINGS).and(CALVES)
    BodyPart.CORE -> Crunch
    BodyPart.FULL_BODY -> works(QUADS, GLUTES, SHOULDERS).and(ABS, UPPER_BACK)
    BodyPart.CARDIO -> Legs
    BodyPart.OLYMPIC -> Clean
    BodyPart.OTHER -> MuscleUse(emptySet())
}.copy(estimated = true)

private val SeedByKey: Map<String, MuscleUse> = SeedMuscles.mapKeys { nameWords(it.key).joinToString(" ") }
private val SeedParts: Map<String, BodyPart> = SeedExercises.associate { it.name to it.bodyPart }
private val SeedWords: List<Triple<Set<String>, BodyPart?, MuscleUse>> =
    SeedMuscles.map { (name, use) -> Triple(contentWords(nameWords(name)).toSet(), SeedParts[name], use) }

/**
 * The muscles [name] works. A built-in exercise has them listed. Anything else borrows from the
 * built-in exercise of the same [part] whose name is closest (half its words or more in common, so
 * "Cable Fly" gets "Chest Fly"'s), and failing that gets what the body part usually works; both are
 * marked [MuscleUse.estimated]. Empty for [BodyPart.OTHER] with an unfamiliar name.
 */
fun musclesFor(name: String, part: BodyPart): MuscleUse {
    val words = nameWords(name)
    SeedByKey[words.joinToString(" ")]?.let { return it }
    val query = contentWords(words).toSet()
    val closest = SeedWords.filter { it.second == part && it.first.isNotEmpty() && query.isNotEmpty() }
        .map { (seed, _, use) -> seed.count { it in query }.let { shared -> shared * shared / (seed.size * query.size).toDouble() } to use }
        .maxByOrNull { it.first }
    return closest?.takeIf { it.first >= 0.5 }?.second?.copy(estimated = true) ?: bodyPartMuscles(part)
}

fun musclesFor(e: ExerciseEntity): MuscleUse = musclesFor(e.name, e.bodyPart)

/**
 * How hard each muscle was worked over a whole workout, from 0 to 1 with the most worked at 1 and
 * coming first. [work] is each exercise's muscles with its number of working sets; a set counts in
 * full for a main muscle and as half for a helping one. Of two muscles worked as much, the one
 * that was more often a main muscle comes first. Muscles that did nothing are left out.
 */
fun muscleHeat(work: List<Pair<MuscleUse, Int>>): Map<Muscle, Float> {
    val main = mutableMapOf<Muscle, Float>()
    val load = mutableMapOf<Muscle, Float>()
    for ((use, sets) in work) {
        use.primary.forEach { main.merge(it, sets.toFloat(), Float::plus); load.merge(it, sets.toFloat(), Float::plus) }
        (use.secondary - use.primary).forEach { load.merge(it, sets / 2f, Float::plus) }
    }
    val most = load.values.maxOrNull()?.takeIf { it > 0f } ?: return emptyMap()
    return load.entries.filter { it.value > 0f }
        .sortedWith(compareByDescending<Map.Entry<Muscle, Float>> { it.value }.thenByDescending { main[it.key] ?: 0f })
        .associate { it.key to it.value / most }
}
