package com.cavylife

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DistanceTest {
    private val min = 60_000L
    private fun w(id: Long, a: Activity, minutes: Int, km: Double = 0.0, steps: List<Step> = emptyList()) = Workout(id, id * 60 * min, (id * 60 + minutes) * min, a, km = km, steps = steps)
    private fun text(f: () -> Unit) { val l = Locale.getDefault(); Locale.setDefault(Locale.US); try { f() } finally { Locale.setDefault(l) } }

    @Test fun minutesAndSeconds() {
        assertEquals("45 s", secText(45)); assertEquals("90 s", secText(90)); assertEquals("20 min", secText(1200)); assertEquals("20 min 5 s", secText(1205))
    }

    @Test fun distanceIsKeptAndOldEntriesHaveNone() {
        val run = w(1, Activity.RUN, 30, 5.2, listOf(Step("Jogging,_Treadmill", listOf(SetLog(1200, done = true, km = 3.1)), timed = true)))
        assertEquals(run, parseWorkouts(JSONArray(workoutsJson(listOf(run)).toString())).single())
        val old = workoutsJson(listOf(run)).apply { getJSONObject(0).remove("km"); getJSONObject(0).getJSONArray("steps").getJSONObject(0).getJSONArray("sets").getJSONObject(0).remove("km") }
        parseWorkouts(old).single().let { assertEquals(0.0, it.km, 0.0); assertEquals(0.0, it.distance(), 0.0) }
        assertEquals(8.3, run.distance(), 1e-9)
    }

    @Test fun paceForFeetSpeedForWheels() = text {
        assertEquals("6:00 min/km", paceText(w(1, Activity.RUN, 30, 5.0))); assertEquals("5:46 min/km", paceText(w(1, Activity.RUN, 30, 5.2)))
        assertEquals("20.0 km/h", paceText(w(1, Activity.BIKE, 30, 10.0)))
        assertNull(paceText(w(1, Activity.RUN, 30))); assertNull(paceText(w(1, Activity.SWIM, 30, 1.0)))
        assertEquals("3.1 km", fmtKm(3.1)); assertEquals("10 km", fmtKm(10.0))
    }

    @Test fun joinAddsUpAndARepeatStartsWithout() {
        val s = AppState(workouts = listOf(w(1, Activity.RUN, 30, 5.0), w(2, Activity.WALK, 20, 1.5)))
        assertEquals(6.5, joinWorkouts(s, setOf(1L, 2L)).workouts.single().km, 1e-9)
        val gym = w(3, Activity.WEIGHTS, 40, steps = listOf(Step("x", listOf(SetLog(1200, done = true, km = 3.0)), timed = true)))
        assertEquals(SetLog(1200), saveRoutine(AppState(), gym, "r", 1).routines.single().steps.single().sets.single())
    }
}
