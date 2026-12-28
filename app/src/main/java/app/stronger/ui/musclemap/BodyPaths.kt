//
// BodyPaths.kt
//
// Cut down from the Kotlin port (github.com/binarybeastt/musclemap) of the MIT-licensed MuscleMap
// Swift package (github.com/melihcolpan/MuscleMap, Copyright (c) 2026 Melih Colpan). See LICENSE.
//

package app.stronger.ui.musclemap

import app.stronger.data.Muscle

/** A part of the body drawing. [muscles] colour it; parts with none are drawn plain. */
internal enum class BodySlug(val muscles: Set<Muscle> = emptySet(), val detail: Boolean = false) {
    Abs(setOf(Muscle.ABS)),
    Biceps(setOf(Muscle.BICEPS)),
    Calves(setOf(Muscle.CALVES)),
    Chest(setOf(Muscle.CHEST)),
    Deltoids(setOf(Muscle.SHOULDERS)),
    Feet,
    Forearm(setOf(Muscle.FOREARMS)),
    Gluteal(setOf(Muscle.GLUTES)),
    Hamstring(setOf(Muscle.HAMSTRINGS)),
    Hands,
    Hair,
    Head,
    Knees,
    LowerBack(setOf(Muscle.LOWER_BACK)),
    Obliques(setOf(Muscle.OBLIQUES)),
    Quadriceps(setOf(Muscle.QUADS)),
    Tibialis,
    Trapezius(setOf(Muscle.TRAPS)),
    Triceps(setOf(Muscle.TRICEPS)),
    UpperBack(setOf(Muscle.LATS, Muscle.UPPER_BACK)),
    Ankles,
    Adductors(setOf(Muscle.ADDUCTORS)),
    Neck,

    // Finer areas drawn over the ones above. Stronger doesn't tell them apart, so they're skipped.
    Serratus(detail = true),
    HipFlexors(detail = true),
    UpperChest(detail = true),
    LowerChest(detail = true),
    InnerQuad(detail = true),
    OuterQuad(detail = true),
    UpperAbs(detail = true),
    LowerAbs(detail = true),
    FrontDeltoid(detail = true),
}

/** SVG path data for one body part: shared, left and right outlines. */
internal class BodyPartPathData(
    val slug: BodySlug,
    val common: List<String> = emptyList(),
    val left: List<String> = emptyList(),
    val right: List<String> = emptyList(),
) {
    val allPaths: List<String> get() = common + left + right
}

/** The part of the SVG's coordinate space a drawing sits in. */
internal data class BodyViewBox(val originX: Float, val originY: Float, val width: Float, val height: Float) {
    companion object {
        val MaleFront = BodyViewBox(originX = 0f, originY = 95f, width = 727f, height = 1280f)
        val MaleBack = BodyViewBox(originX = 718f, originY = 95f, width = 727f, height = 1280f)
    }
}
