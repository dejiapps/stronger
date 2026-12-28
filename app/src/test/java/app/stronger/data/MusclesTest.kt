package app.stronger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusclesTest {
    @Test fun everyBuiltInExerciseHasItsMusclesListed() {
        assertEquals(SeedExercises.map { it.name }.toSet(), SeedMuscles.keys)
        SeedExercises.forEach { e ->
            val use = musclesFor(e)
            assertFalse(e.name, use.estimated)
            assertTrue(e.name, use.primary.isNotEmpty())
            assertTrue("${e.name} lists a muscle as both main and helping", use.primary.none { it in use.secondary })
        }
    }

    @Test fun aBuiltInNameMatchesHoweverItIsTyped() {
        assertEquals(musclesFor("Bench Press (Barbell)", BodyPart.CHEST), musclesFor("bench press barbell", BodyPart.CHEST))
    }

    @Test fun aCustomExerciseBorrowsFromTheClosestBuiltInOfItsBodyPart() {
        val fly = musclesFor("Cable Fly", BodyPart.CHEST)
        assertTrue(fly.estimated)
        assertEquals(musclesFor("Chest Fly (Dumbbell)", BodyPart.CHEST).primary, fly.primary)
        assertEquals(setOf(Muscle.HAMSTRINGS), musclesFor("Leg Curl (Cable)", BodyPart.LEGS).primary)
    }

    @Test fun anUnfamiliarNameFallsBackToItsBodyPart() {
        val use = musclesFor("Zercher Carry", BodyPart.ARMS)
        assertTrue(use.estimated)
        assertEquals(setOf(Muscle.BICEPS, Muscle.TRICEPS), use.primary)
        assertTrue(musclesFor("Sauna", BodyPart.OTHER).isEmpty)
    }
}
