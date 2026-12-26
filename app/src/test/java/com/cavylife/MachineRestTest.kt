package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Test

class MachineRestTest {
    private val now = 1_800_000_000_000L
    private fun state(extra: Int) = AppState(
        settings = Settings(machineRestSec = extra),
        workouts = listOf(Workout(1, now - 600_000, null, Activity.WEIGHTS, steps = listOf(
            Step("A", listOf(SetLog(8), SetLog(8)), restSec = 90),
            Step("B", listOf(SetLog(8)), restSec = 90),
        ))),
    )

    @Test fun sameExerciseNormalRest() = assertEquals(now + 90_000, tickSet(state(30), 0, 0, now).restUntil)

    @Test fun lastSetAddsMachineTime() {
        val s = tickSet(state(30), 0, 0, now)
        assertEquals(now + 120_000, tickSet(s, 0, 1, now).restUntil)
    }

    @Test fun zeroMeansNoExtra() {
        val s = tickSet(state(0), 0, 0, now)
        assertEquals(now + 90_000, tickSet(s, 0, 1, now).restUntil)
    }
}
