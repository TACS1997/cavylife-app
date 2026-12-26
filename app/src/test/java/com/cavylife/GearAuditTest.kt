package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

/** Gear the steps need must be ticked at the place, not only gear in the name. */
class GearAuditTest {
    private val all = (parseExercises(java.io.File("src/main/assets/exercises.json").readText()) + BUILTIN_EXERCISES + WGER_EXERCISES).associateBy { it.name }
    private fun ok(name: String, vararg gear: String) = gearOk(all.getValue(name), gear.toSet() + "body")

    @Test fun stepsDecideTheGear() {
        val gym = GEAR.toSet()
        val noBench = gym - "bench"
        // Lying or sitting on a bench, without "bench" in the name.
        for (n in listOf("Dumbbell Flyes", "Arnold Dumbbell Press", "One-Arm Dumbbell Row", "Cable Lying Triceps Extension", "Smith Machine Bench Press",
            "Flat Bench Cable Flyes", "EZ-Bar Skullcrusher", "Concentration Curls"))
            assertEquals(n, false, gearOk(all.getValue(n), noBench))
        // Optional or only mentioned: still fine without a bench.
        for (n in listOf("Crunches", "Barbell Rear Delt Row", "One Arm Floor Press", "Lying Leg Curls", "Full Range-Of-Motion Lat Pulldown"))
            assertEquals(n, true, gearOk(all.getValue(n), noBench))
        // A box or a bench: either does.
        assertEquals(true, ok("Decline Push-Up", "plyo_box")); assertEquals(true, ok("Decline Push-Up", "bench")); assertEquals(false, ok("Decline Push-Up"))
        // Bar from a rack, pull-up bar, parallel bars, bands, exercise ball.
        assertEquals(false, ok("Barbell Bench Press - Medium Grip", "barbell", "bench")); assertEquals(true, ok("Barbell Bench Press - Medium Grip", "barbell", "bench", "rack"))
        assertEquals(false, ok("Weighted Pull Ups", "other")); assertEquals(false, ok("Dips - Chest Version", "other"))
        assertEquals(false, ok("Band Assisted Pull-Up", "other", "pullup_bar")); assertEquals(true, ok("Band Assisted Pull-Up", "other", "pullup_bar", "bands"))
        assertEquals(false, ok("Squat with Bands", "barbell", "rack")); assertEquals(false, ok("Cable Russian Twists", "cable", "cable_handle"))
        // Stretches with "a belt, rope or band" need nothing.
        assertEquals(true, ok("Quad Stretch", "other"))
    }
}
