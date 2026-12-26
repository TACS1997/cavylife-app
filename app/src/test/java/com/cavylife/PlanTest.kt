package com.cavylife

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class PlanTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val s = AppState()
    private val foods = FoodDb.all(ctx, s).associateBy { it.id }
    private val all = MealDb.options(ctx, s)
    private val start = LocalDate.of(2026, 12, 14)
    private fun groups(o: PlanOption) = o.items.map { foods[it.food]?.group }
    private fun opt(key: String) = all.first { it.key == key }

    @Test fun mealsLoadWithAllFoods() {
        assertEquals(212, MealDb.all(ctx).size)
        assertEquals(212, all.size) // every ingredient is in the food list
        assertTrue(all.all { it.steps.isNotEmpty() })
    }

    @Test fun weekHasEverySlotNoRepeatsInADayAndSizesNearTheTarget() {
        val plan = makePlan(start, all, Diet.BALANCED, FoodPrefs(slots = setOf('b', 'l', 'd')), foods, 2100)
        assertEquals(21, plan.size)
        for ((day, ms) in plan.groupBy { it.day }) {
            assertEquals(listOf('b', 'l', 'd'), ms.map { it.slot })
            assertEquals(ms.size, ms.map { it.meal }.toSet().size)
            val k = ms.sumOf { opt(it.meal).k * it.x }
            assertTrue("$day $k", k in 1500.0..2700.0)
        }
        assertTrue(plan.all { it.x in 0.6..1.6 })
        assertTrue(plan.map { it.meal }.toSet().size >= 15) // varied
    }

    @Test fun dietsAllergiesDislikesAndLimitsAreKept() {
        val vegan = makePlan(start, all, Diet.VEGAN, FoodPrefs(slots = setOf('b', 'l', 'a', 'd')), foods, null)
        assertTrue(vegan.isNotEmpty() && vegan.all { pm -> groups(opt(pm.meal)).none { it in setOf("meat", "fish", "dairy", "egg") } })
        val veg = makePlan(start, all, Diet.VEGETARIAN, FoodPrefs(), foods, null)
        assertTrue(veg.all { pm -> groups(opt(pm.meal)).none { it == "meat" || it == "fish" } })
        val keto = makePlan(start, all, Diet.KETO, FoodPrefs(slots = setOf('b', 'l', 'a', 'd')), foods, null)
        assertEquals(28, keto.size); assertTrue(keto.all { opt(it.meal).items.sumOf { e -> e.c } <= 15 })
        val gf = makePlan(start, all, Diet.BALANCED, FoodPrefs(avoid = setOf("gluten", "milk")), foods, null)
        assertTrue(gf.all { pm -> opt(pm.meal).items.none { e -> allergensOf(e.food, foods[e.food]?.group).any { it == "gluten" || it == "milk" } } })
        val noSalmon = makePlan(start, all, Diet.BALANCED, FoodPrefs(dislikes = setOf("u175168")), foods, null)
        assertTrue(noSalmon.none { pm -> opt(pm.meal).items.any { it.food == "u175168" } })
        val quick = makePlan(start, all, Diet.BALANCED, FoodPrefs(maxMin = 15, easyOnly = true, budget = 0, cuisines = setOf("pt", "med")), foods, null)
        assertTrue(quick.isNotEmpty())
    }

    @Test fun changeShoppingAndSaving() {
        val plan = makePlan(start, all, Diet.BALANCED, FoodPrefs(), foods, 2000)
        val changed = changePlanned(plan, 4, all, Diet.BALANCED, FoodPrefs(), foods, 2000)
        assertNotEquals(plan[4].meal, changed[4].meal); assertEquals(plan[4].slot, changed[4].slot)
        val byKey = all.associateBy { it.key }
        val one = listOf(Planned(start.toString(), 'b', "b:oats_banana", 1.5), Planned(start.toString(), 'l', "b:oats_banana", 1.0, out = true),
            Planned(start.minusDays(1).toString(), 'b', "b:oats_banana"))
        assertEquals(mapOf("u173904" to 75.0, "u171267" to 375.0, "u173944" to 150.0), shopping(one, start, byKey))
        val st = AppState(food = FoodState(prefs = FoodPrefs(avoid = setOf("soy"), slots = setOf('a', 'd'), cuisines = setOf("pt")), plan = plan, bought = setOf("u173904"), have = setOf("u171267")))
        assertEquals(st.food, parseState(st.toJson()).food)
    }

    @Test fun newPlanIsDifferentAndLunchVariesEvenWithStrictSettings() {
        val a = makePlan(start, all, Diet.BALANCED, FoodPrefs(), foods, 2000, seed = 1)
        val b = makePlan(start, all, Diet.BALANCED, FoodPrefs(), foods, 2000, seed = 2)
        assertNotEquals(a.map { it.meal }, b.map { it.meal })
        for ((diet, p) in listOf(Diet.BALANCED to FoodPrefs(cuisines = setOf("pt")), Diet.VEGAN to FoodPrefs(maxMin = 15), Diet.KETO to FoodPrefs(budget = 0),
                Diet.VEGETARIAN to FoodPrefs(maxMin = 15, easyOnly = true, budget = 0), Diet.BALANCED to FoodPrefs(maxMin = 15))) {
            val plan = makePlan(start, all, diet, p, foods, 2000, seed = 7)
            val lunches = plan.filter { it.slot == 'l' }.map { it.meal }
            assertEquals(7, lunches.size)
            assertTrue("$diet $p ${lunches.toSet().size}", lunches.toSet().size >= 5)
            for (d in plan.groupBy { it.day }.values) assertEquals(d.size, d.map { it.meal }.toSet().size) // lunch ≠ dinner
            assertTrue(plan.all { pm -> suits(opt(pm.meal), diet, p.copy(maxMin = 999, easyOnly = false, budget = 2, cuisines = emptySet()), foods) })
        }
        // Portuguese only, when there are enough: every main is Portuguese.
        val pt = makePlan(start, all, Diet.BALANCED, FoodPrefs(cuisines = setOf("pt")), foods, 2000, seed = 3)
        assertTrue(pt.filter { it.slot == 'l' || it.slot == 'd' }.all { opt(it.meal).cuisine == "pt" })
    }

    @Test fun dislikedFoodsAreSwappedOrLeftOutSoMoreMealsFit() {
        val p = FoodPrefs(dislikes = setOf("u175168", "u170000", "u169967")) // salmon, onion, broccoli
        val swapped = MealDb.options(ctx, s, p)
        val salmon = swapped.first { it.key == "b:salmon_keto" }
        assertTrue(salmon.items.none { it.food == "u175168" } && salmon.items.any { it.food == "u175139" || it.food == "u175120" || it.food == "u174198" })
        assertTrue(salmon.swaps.isNotEmpty())
        val soup = swapped.first { it.key == "b:lentil_soup" }
        assertTrue(soup.items.none { it.food == "u170000" } && soup.swaps.any { it.second == null }) // onion left out
        assertTrue(swapped.none { o -> o.items.any { it.food in p.dislikes } && suits(o, Diet.BALANCED, p, foods) })
        val with = fitCounts(swapped, Diet.BALANCED, p, foods)
        val without = fitCounts(all, Diet.BALANCED, p, foods)
        assertTrue("$with vs $without", with.second > without.second + 20)
        // Gluten-free: pasta becomes rice, bread becomes something without gluten or the meal is out.
        val gf = FoodPrefs(avoid = setOf("gluten"))
        val gfo = MealDb.options(ctx, s, gf).filter { suits(it, Diet.BALANCED, gf, foods) }
        assertTrue(gfo.any { it.key == "b:turkey_pasta" })
        assertTrue(gfo.all { o -> o.items.none { "gluten" in allergensOf(it.food, foods[it.food]?.group) } })
    }

    // 1.46 froze the app (ANR) building options with many dislikes: regexes were compiled again for every meal.
    @Test fun optionsWithManyDislikesAreFast() {
        val p = FoodPrefs(dislikes = MealDb.swaps(ctx).words.keys)
        MealDb.options(ctx, s, p)
        val t0 = System.nanoTime()
        val o = MealDb.options(ctx, s, p)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("took $ms ms", ms < 400)
        assertEquals(212, o.count { it.key.startsWith("b:") })
    }

    @Test fun mealsFollowTheEatingWindowOrYourChoice() {
        assertEquals(listOf('l', 'a', 'd'), fastingSlots(20 * 60, 16 * 60)) // 16:8, eat 12:00–20:00: no breakfast, afternoon snack
        assertEquals(listOf('x', 'l', 'a'), fastingSlots(18 * 60, 16 * 60)) // eat 10:00–18:00
        assertEquals(listOf('b', 'x', 'l', 'a', 'd'), fastingSlots(21 * 60, 12 * 60)) // 12:12, eat 9:00–21:00
        assertEquals(listOf('d'), fastingSlots(20 * 60, 23 * 60)) // OMAD
        val plan = makePlan(start, all, Diet.BALANCED, FoodPrefs(), foods, 1800, auto = fastingSlots(20 * 60, 16 * 60))
        assertEquals(listOf('l', 'a', 'd'), plan.filter { it.day == start.toString() }.map { it.slot })
        assertEquals('s', opt(plan.first { it.slot == 'a' }.meal).slot)
        val mine = makePlan(start, all, Diet.BALANCED, FoodPrefs(slots = setOf('d', 'b')), foods, 1800, auto = listOf('l'))
        assertEquals(listOf('b', 'd'), mine.filter { it.day == start.toString() }.map { it.slot })
        val st = AppState(food = FoodState(prefs = FoodPrefs(slots = setOf('x', 'e'))))
        assertEquals(setOf('x', 'e'), parseState(st.toJson()).food.prefs.slots)
        assertEquals(null, parseState(AppState().toJson()).food.prefs.slots)
    }

    @Test fun leftOutAndSwappedFoodsChangeTheNameAndSteps() {
        assertEquals("Have the apple.", dropWords("Have the apple with the almonds.", listOf("almonds"), false))
        assertEquals("Apple", dropWords("Apple and almonds", listOf("almonds"), false))
        assertEquals("Chop the carrot and soften.", dropWords("Chop the onion and carrot and soften.", listOf("onions", "onion"), false))
        assertEquals("Season with salt and pepper.", swapWords("Season with salt and pepper.", listOf("pepper"), "courgette"))
        assertEquals("Maçã", dropWords("Maçã e amêndoas", listOf("amêndoas"), true))
        val p = FoodPrefs(dislikes = setOf("u170567", "u170187", "u170162", "u175168", "u170000")) // almonds, walnuts, cashews, salmon, onion
        val o = MealDb.options(ctx, s, p).associateBy { it.key }
        val apple = o.getValue("b:apple_almonds")
        assertEquals("Apple", apple.name); assertTrue(apple.steps.none { "almond" in it })
        val salmon = o.getValue("b:salmon_keto")
        assertTrue(salmon.name, "salmon" !in salmon.name.lowercase() && salmon.steps.none { "salmon" in it.lowercase() })
        // Nothing you don't like is named anywhere in a meal that fits.
        for (x in o.values.filter { it.key.startsWith("b:") && suits(it, Diet.BALANCED, p, foods) })
            assertTrue(x.key, listOf("almond", "salmon", "onion").none { w -> w in x.name.lowercase() || x.steps.any { w in it.lowercase() } })
    }
}
