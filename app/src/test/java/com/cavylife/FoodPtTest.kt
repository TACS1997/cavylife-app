package com.cavylife

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FoodPtTest {
    private fun food(id: String, pt: String) = Food(id, pt, pt, "fast", 100.0, 1.0, 1.0, 1.0)

    @Test fun pluralsFindSingularsAndDishesComeFirst() {
        val all = listOf(food("o1", "Rissóis de carne (Auchan)"), food("rrissol_camarao", "Rissol de camarão"), food("o2", "Pastéis de nata (Continente)"),
            food("u1", "Pão de forma"), food("o3", "Croquetes de Carne (Pingo-Doce)"), food("rcroquete_carne", "Croquete de carne"))
        val keys = foodKeys(all)
        assertEquals(listOf("rrissol_camarao", "o1"), foodSearch("rissóis", all, keys).map { it.id })
        assertEquals(listOf("rrissol_camarao", "o1"), foodSearch("rissol", all, keys).map { it.id })
        // Without accents, as typed on a phone keyboard: same results.
        assertEquals(listOf("rrissol_camarao", "o1"), foodSearch("rissois", all, keys).map { it.id })
        assertEquals(listOf("u1"), foodSearch("pao", all, keys).map { it.id })
        assertEquals(listOf("o2"), foodSearch("PASTEIS", all, keys).map { it.id })
        assertEquals(listOf("o2"), foodSearch("pastel nata", all, keys).map { it.id })
        assertEquals(listOf("u1"), foodSearch("pães", all, keys).map { it.id })
        assertEquals(listOf("rcroquete_carne", "o3"), foodSearch("croquetes carne", all, keys).map { it.id })
    }

    @Test fun builtInPortugueseListIsSane() {
        val a = JSONArray(File("src/main/assets/foods_pt.json").readText())
        val ids = HashSet<String>()
        assertTrue("expected thousands of foods, got ${a.length()}", a.length() > 3000)
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val id = o.getString("id"); assertTrue("duplicate $id", ids.add(id))
            val k = o.getDouble("k"); val p = o.getDouble("p"); val c = o.getDouble("c"); val f = o.getDouble("f")
            assertTrue("$id ${o.getString("pt")}: $k kcal", k in 0.0..900.0 && p in 0.0..100.0 && c in 0.0..100.0 && f in 0.0..100.0)
            if (id.startsWith("r") || id.startsWith("o")) // recipes and labels: energy matches the macros (within 20 % or 15 kcal)
                assertTrue("$id ${o.getString("pt")}", kotlin.math.abs(k - (4 * p + 4 * c + 9 * f + 2 * o.optDouble("fi", 0.0))) <= maxOf(15.0, 0.2 * k) || id.startsWith("r") && o.getString("g") == "drink")
        }
        for (dish in listOf("Rissol de camarão", "Croquete de carne", "Pastel / bolinho de bacalhau", "Francesinha", "Bola de Berlim", "Caldo verde"))
            assertTrue(dish, (0 until a.length()).any { a.getJSONObject(it).getString("pt") == dish })
    }

    @Test fun onlineLabelsMustAddUp() {
        assertTrue(believable(Food("b1", "", "Rissóis de carne", "mine", 210.0, 6.9, 34.0, 4.7, 1.8)))
        assertTrue(!believable(Food("b2", "", "Rissois", "mine", 102.0, 13.1, 0.0, 1.7, 7.0) .copy(c = 30.0))) // 102 kcal but 13 g protein + 30 g carbs
    }
}
