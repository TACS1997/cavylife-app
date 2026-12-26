package com.cavylife

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.Locale

/** Everything on the screen follows the chosen language, also what was saved in the other one. */
@RunWith(RobolectricTestRunner::class)
class TranslationTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private fun ctx(tag: String) = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })

    /** An exercise without its steps in Portuguese: they are written to app/build/steps_missing.json; then run tools/translate.py steps. */
    @Test fun everyExerciseHasPortugueseSteps() {
        val pt = ctx("pt")
        val missing = ExDb.all(app).filter { it.instructions.isNotEmpty() && ExDb.translated(pt, it) == null }
        if (missing.isNotEmpty()) File("build/steps_missing.json").writeText(JSONObject(missing.associate { it.id to JSONArray(it.instructions) }).toString())
        assertEquals(emptyList<String>(), missing.map { it.id })
        assertNull(ExDb.translated(ctx("en"), ExDb.all(app).first()))
    }

    @Test fun shoppingListFollowsTheLanguage() {
        val f = FoodDb.base(app).first { it.id == "c8703" }
        val s = AppState(shop = ShopState(items = listOf(ShopItem(1, f.id, f.en, f.group), ShopItem(2, "s:x", "Bolo da avó", "mine")), trips = listOf(ShopTrip(1, "p", listOf(ShopItem(3, f.id, f.pt, f.group))))))
        val pt = s.shop.localized(ctx("pt"), s); val en = s.shop.localized(ctx("en"), s)
        assertEquals(listOf(f.pt, "Bolo da avó"), pt.items.map { it.name })
        assertEquals(listOf(f.en, "Bolo da avó"), en.items.map { it.name })
        assertEquals(f.en, en.trips[0].items[0].name)
    }

    @Test fun readyHabitsFollowTheLanguage() {
        val h = HabitState(list = listOf(Habit(1, "Brush teeth", "🦷", 2, "times", from = java.time.LocalDate.now()), Habit(2, "A minha coisa", "✨", from = java.time.LocalDate.now())))
        val pt = h.localized(ctx("pt")).list
        assertEquals(Lang.bothItem(app, R.array.hb_ideas, 4)[1].split("|")[1], pt[0].name); assertEquals("vezes", pt[0].unit); assertEquals("A minha coisa", pt[1].name)
        assertEquals("Brush teeth", h.copy(list = pt).localized(ctx("en")).list[0].name)
    }

    /** The packet's own name stands under a translation, and only then; it is kept in the backup and found by the search. */
    @Test fun packNames() {
        val f = Food("o1", "Extra fine dark chocolate (Lindt)", "Chocolate preto extra fino (Lindt)", "sweet", 500.0, 0.0, 0.0, 0.0, orig = "Extra fine dark chocolate")
        assertEquals("Extra fine dark chocolate", packName(ctx("pt"), f)); assertNull(packName(ctx("en"), f))
        assertEquals(f, foodFrom(f.json()))
        val es = f.copy(en = "Milk (H)", pt = "Leite (H)", orig = "Leche")
        assertEquals("Leche", packName(ctx("en"), es)); assertEquals(listOf(es), foodSearch("leche", listOf(es), foodKeys(listOf(es))))
    }

    /** No peanut that became an almond: the allergens named on the packet are in both names, and none is new. */
    @Test fun translatedNamesKeepTheirAllergens() {
        val words = listOf(listOf("amendoi", "peanut", "cacahuet"), listOf("amendoa", "almonds?\\b", "almendra", "amande", "mandel"), listOf("avela", "hazelnut", "avellana", "noisette", "haselnuss", "nocciol"), listOf("caju", "cashew", "anacard", "cajou"), listOf("pista", "pistazie"))
        val wrong = (FoodDb.base(app) + FoodDb.read(app, "shop.json")).filter { it.orig.isNotEmpty() }.filter { f -> words.any { w ->
            fun has(t: String) = norm(t).let { n -> w.any { Regex("\\b$it").containsMatchIn(n) } }
            has(f.orig) != has(f.en.substringBeforeLast(" (")) || has(f.orig) != has(f.pt.substringBeforeLast(" (")) } }
        assertEquals(emptyList<String>(), wrong.map { "${it.orig} | ${it.en} | ${it.pt}" })
    }

    @Test fun datesAndMoneyFollowTheLanguage() {
        val was = Locale.getDefault()
        try {
            speak(Locale.forLanguageTag("pt"))
            assertEquals("12,30 €", java.text.NumberFormat.getCurrencyInstance().apply { currency = java.util.Currency.getInstance("EUR") }.format(12.3).replace('\u00a0', ' '))
            speak(Locale.ENGLISH); assertEquals("Monday", dayName(1, java.time.format.TextStyle.FULL))
        } finally { Locale.setDefault(was) }
    }
}
