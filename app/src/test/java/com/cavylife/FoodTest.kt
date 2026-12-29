package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FoodTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val day = LocalDate.of(2026, 12, 11)
    private fun at(h: Int, d: LocalDate = day) = d.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
    private val now = at(20)
    private val D = 86_400_000L
    private val rice = Food("u1", "White rice", "Arroz branco", "grain", 130.0, 2.7, 28.2, 0.3)
    private val profile = Profile(Goal.LOSE_WEIGHT, emptySet(), 175, 70.0, Experience.SOME, 20 * 60, "Bolota", Fur.GINGER)
    private fun state(goal: Goal = Goal.LOSE_WEIGHT, diet: Diet = Diet.BALANCED, weights: List<Weight> = listOf(Weight(now - D, 80.0)), own: Int? = null) =
        AppState(profile = profile.copy(mainGoal = goal), weights = weights,
            food = FoodState(FoodProfile(1990, Sex.MALE, activity = 0, diet = diet, kcal = own)))

    @Test fun entriesKeepTheirOwnTotals() {
        val e = entryOf(rice, 150.0, "Arroz")
        assertEquals(195.0, e.k, 0.01); assertEquals(42.3, e.c, 0.01)
        val m = Meal(1, at(13), foods = listOf(e, quickEntry("Bolo", 300.0)))
        assertEquals(495.0, mealMacros(m)!!.k, 0.01)
        assertEquals(800.0, mealMacros(Meal(2, at(20), kcal = outKcal(1), out = true))!!.k, 0.0)
        assertNull(mealMacros(Meal(3, at(9))))
    }

    @Test fun dayCountsMealsWithFoodsAndTheOnesWithout() {
        val meals = listOf(Meal(1, at(9)), Meal(2, at(13), foods = listOf(entryOf(rice, 100.0, "r"))), Meal(3, at(13, day.minusDays(1)), kcal = 900))
        val d = foodDay(meals, day, zone)
        assertEquals(130.0, d.total.k, 0.01)
        assertEquals(1, d.unknown)
        assertEquals(listOf(1L, 2L), d.meals.map { it.id })
    }

    @Test fun targetsFromProfileGoalAndDiet() {
        // Man, 36, 175 cm, 80 kg: BMR 10*80 + 6.25*175 - 5*36 + 5 = 1718.75; sitting x1.2 = 2062.5; lose weight x0.8 = 1650,
        // but never below resting energy: 1720.
        val t = foodTargets(state(), now, zone)!!
        assertEquals(1720, t.kcal)
        assertEquals(128, t.p) // 1.6 g/kg
        assertEquals(57, t.f) // 30 % of kcal
        assertEquals(173, t.c)
        val active = state().let { it.copy(food = it.food.copy(profile = it.food.profile!!.copy(activity = 2))) }
        assertEquals(2130, foodTargets(active, now, zone)!!.kcal) // 1718.75 x 1.55 x 0.8
        val keto = foodTargets(state(diet = Diet.KETO), now, zone)!!
        assertEquals(30, keto.c)
        assertEquals(160, foodTargets(state(goal = Goal.MUSCLE), now, zone)!!.p) // 2 g/kg
        assertEquals(2000, foodTargets(state(own = 2000), now, zone)!!.kcal) // own target wins
        assertNull(foodTargets(AppState(profile = profile), now, zone)) // no Food setup yet
    }

    @Test fun theDaysExerciseIsAddedToTheGoal() {
        val run = Workout(1, at(10), at(10) + 30 * 60_000L, Activity.RUN)
        val s = state().copy(workouts = listOf(run))
        val burned = kcal(run, metKg(s, now), now)
        val t = foodTargets(s, now, zone, day)!!
        assertTrue(burned > 100); assertEquals(burned, t.moved); assertEquals(1720 + burned, t.kcal); assertEquals(128, t.p)
        assertEquals(1720, foodTargets(s, now, zone, day.minusDays(1))!!.kcal) // a day without exercise
        assertEquals(0, foodTargets(s, now, zone, day = null)!!.moved) // plans: the 2-week average instead
        assertEquals(2000 + burned, foodTargets(state(own = 2000).copy(workouts = listOf(run)), now, zone, day)!!.kcal)
    }

    @Test fun exerciseCanBeLeftOut() {
        val s = state().copy(workouts = listOf(Workout(1, at(10), at(10) + 30 * 60_000L, Activity.RUN)))
        val off = s.copy(food = s.food.copy(profile = s.food.profile!!.copy(move = false)))
        for (d in listOf(day, null)) { val t = foodTargets(off, now, zone, d)!!; assertEquals(1720, t.kcal); assertEquals(0, t.moved) }
        assertEquals(false, parseFoodState(off.food.json()).profile!!.move)
    }

    @Test fun neverBelowRestingEnergy() {
        val tiny = state(weights = listOf(Weight(now - D, 45.0))).let { it.copy(profile = it.profile!!.copy(heightCm = 150), food = it.food.copy(profile = it.food.profile!!.copy(sex = Sex.FEMALE))) }
        assertTrue(foodTargets(tiny, now, zone)!!.kcal >= 1200)
    }

    @Test fun weightTrendNudgesTheTarget() {
        val flat = listOf(Weight(now - 20 * D, 80.0), Weight(now - 10 * D, 80.1), Weight(now - D, 80.0))
        assertEquals(-150, trendAdjust(state(weights = flat), now))
        val fast = listOf(Weight(now - 14 * D, 82.0), Weight(now - 7 * D, 80.5), Weight(now - D, 79.0)) // ~1.6 kg a week
        assertEquals(150, trendAdjust(state(weights = fast), now))
        assertEquals(0, trendAdjust(state(weights = listOf(Weight(now - D, 80.0))), now)) // too few weigh-ins
    }

    @Test fun addingFoodsRemembersRecentOnes() {
        var s = AppState(meals = listOf(Meal(5, at(13))))
        s = addFoods(s, 5, listOf(entryOf(rice, 100.0, "r"), quickEntry("x", 100.0)))
        assertEquals(2, s.meals.single().foods.size)
        assertEquals(listOf("u1"), s.food.recent)
    }

    @Test fun savedAndLoaded() {
        val s = state().copy(meals = listOf(Meal(5, at(13), foods = listOf(entryOf(rice, 100.0, "Arroz")), kcal = 700, out = true)),
            food = state().food.copy(mine = listOf(rice.copy(id = "m1")), recipes = listOf(Recipe(9, "Breakfast", listOf(entryOf(rice, 50.0, "r")))), favs = setOf("u1")))
        val back = parseState(s.toJson())
        assertEquals(s.meals, back.meals)
        assertEquals(s.food, back.food)
    }

    @Test fun barcodeProductBecomesAFood() {
        val o = org.json.JSONObject("""{"product":{"product_name":"Iogurte natural","product_name_en":"","brands":"Mimosa, Lactogal","serving_quantity":125,
            "nutriments":{"energy-kcal_100g":62,"proteins_100g":4.1,"carbohydrates_100g":5.2,"fat_100g":2.8}},"status":1}""")
        val f = offFood("5601234", o)!!
        assertEquals("b5601234", f.id); assertEquals("Iogurte natural (Mimosa)", f.en); assertEquals(f.en, f.pt)
        assertEquals(62.0, f.k, 0.0); assertEquals(125.0, f.unitG!!, 0.0); assertEquals("u", f.unit)
        // kJ only: turned into kcal; no energy at all, or no product: nothing
        val kj = offFood("1", org.json.JSONObject("""{"product":{"product_name":"X","nutriments":{"energy_100g":418.4}}}"""))!!
        assertEquals(100.0, kj.k, 0.01); assertNull(kj.unitG)
        assertNull(offFood("1", org.json.JSONObject("""{"product":{"product_name":"X","nutriments":{}}}""")))
        assertNull(offFood("1", org.json.JSONObject("""{"status":0}""")))
    }

    @Test fun pastMealsNewestFirstEachOnce() {
        val egg = quickEntry("Egg", 80.0); val toast = quickEntry("Toast", 120.0)
        val meals = listOf(Meal(1, 1, foods = listOf(egg, toast)), Meal(2, 2), Meal(3, 3, foods = listOf(toast, egg)), Meal(4, 4, foods = listOf(egg)))
        org.junit.Assert.assertEquals(listOf(4L, 3L), pastMeals(meals).map { it.id }) // no foods: skipped; same foods: newest only
    }
}
