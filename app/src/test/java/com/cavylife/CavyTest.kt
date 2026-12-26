package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class CavyTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    // T is 08:00 Lisbon.
    private fun fasting(startAgoH: Long, now: Long) = AppState(fasts = listOf(Fast(1, now - startAgoH * H, null, 960)))

    @Test fun moodFollowsStage() {
        val now = T + 6 * H
        assertEquals(Mood.CALM, cavyLook(AppState(), now, zone).mood)
        assertEquals(Mood.CALM, cavyLook(fasting(2, now), now, zone).mood)
        assertEquals(Mood.PEEKISH, cavyLook(fasting(9, now), now, zone).mood)
        assertEquals(Mood.RUMBLING, cavyLook(fasting(13, now), now, zone).mood)
        assertEquals(Mood.DETERMINED, cavyLook(fasting(17, now), now, zone).mood)
        assertEquals(Mood.GLOWING, cavyLook(fasting(30, now), now, zone).mood)
    }

    @Test fun thirstyWhenBehindOnWater() {
        val now = T + 6 * H // 14:00
        assertTrue(cavyLook(AppState(), now, zone).thirsty)
        assertFalse(cavyLook(AppState(drinks = listOf(Drink(1, now - H, 900))), now, zone).thirsty)
        assertFalse(cavyLook(AppState(), T - H, zone).thirsty) // 07:00, before awake hours
    }

    @Test fun cheeksOnlyRightAfterEating() {
        val s = logMeal(AppState(goalMin = 960, fasts = listOf(Fast(1, T - 16 * H, T, 960))), T, 1)
        assertEquals(1f, cavyLook(s, T, zone).cheeks, 0.01f)
        assertEquals(0.5f, cavyLook(s, T + 10 * 60_000L, zone).cheeks, 0.01f)
        assertEquals(0f, cavyLook(s, T + 30 * 60_000L, zone).cheeks, 0.01f) // still in the eating window, done munching
        assertEquals(0f, cavyLook(AppState(fasts = listOf(Fast(1, T - 16 * H, T, 960))), T, zone).cheeks, 0.01f)
        assertEquals(0f, cavyLook(fasting(2, T), T, zone).cheeks, 0.01f)
    }

    @Test fun furComesFromProfile() {
        val p = Profile(Goal.HEALTH, emptySet(), 170, null, Experience.NEW, 1200, "Bolota", Fur.WHITE)
        assertEquals(Fur.WHITE, cavyLook(AppState(profile = p), T, zone).fur)
        assertEquals(Fur.GINGER, cavyLook(AppState(), T, zone).fur)
    }
}

class FeelingTest {
    private fun look(mood: Mood = Mood.CALM, thirsty: Boolean = false, cheeks: Float = 0f, angry: Boolean = false) =
        CavyLook(mood, thirsty, cheeks, Fur.GINGER, angry)

    @Test fun priorities() {
        assertEquals(Feeling.ANGRY, feeling(look(Mood.DETERMINED, thirsty = true, angry = true)))
        assertEquals(Feeling.THIRSTY, feeling(look(Mood.RUMBLING, thirsty = true)))
        assertEquals(Feeling.EATING, feeling(look(cheeks = 0.5f)))
        assertEquals(Feeling.RELAXED, feeling(look()))
        assertEquals(Feeling.PEEKISH, feeling(look(Mood.PEEKISH)))
        assertEquals(Feeling.HUNGRY, feeling(look(Mood.RUMBLING)))
        assertEquals(Feeling.STRONG, feeling(look(Mood.DETERMINED)))
        assertEquals(Feeling.GLOWING, feeling(look(Mood.GLOWING)))
    }

    @Test fun tooManyPokesMakesItAngry() {
        val five = List(5) { T + it * 500L }
        assertFalse(tooManyPokes(five, T + 2500))
        assertTrue(tooManyPokes(five + (T + 2600), T + 2600))
        // Spread out pokes are fine.
        assertFalse(tooManyPokes(List(6) { T + it * 2000L }, T + 10_000))
    }

    @Test fun bigFoodTakesLonger() {
        val m = 60_000L
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 0), listOf(0L, 4 * m, 5 * m, 14 * m, 15 * m, 29 * m, 30 * m).map { foodAt(it) })
    }

    @Test fun pokesEscalateAndAPauseCalmsDown() {
        val t0 = 1_000_000L
        fun taps(n: Int, gap: Long = 400) = (0 until n).map { t0 + it * gap }
        assertEquals(0, pokeLevel(taps(2))); assertEquals(1, pokeLevel(taps(3))); assertEquals(2, pokeLevel(taps(6)))
        assertEquals(3, pokeLevel(taps(9))); assertEquals(4, pokeLevel(taps(12)))
        assertEquals(0, pokeLevel(taps(8) + (t0 + 20_000))) // 5 s+ pause: starts again from one poke
    }

    @Test fun sleepyAtNightMorningAndMealHours() {
        assertTrue(sleepyHour(23)); assertTrue(sleepyHour(3)); assertFalse(sleepyHour(6)); assertFalse(sleepyHour(22))
        assertTrue(morningHour(7)); assertTrue(mealHour(12)); assertFalse(mealHour(16))
        assertEquals(Feeling.SLEEPY, feeling(look().copy(sleepy = true)))
        assertEquals(Feeling.ANGRY, feeling(look().copy(sleepy = true, angry = true))) // poked awake
    }
}
