package com.cavylife

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class Cavy19Test {
    private fun count(lang: String, name: String): Int {
        val xml = File("src/main/res/$lang/strings.xml").readText()
        val body = Regex("<string-array name=\"$name\">(.*?)</string-array>", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]
        return Regex("<item>").findAll(body).count()
    }

    @Test fun everyItemAndBadgeHasANameInBothLanguages() {
        for (lang in listOf("values", "values-pt")) {
            assertEquals(lang, ITEMS.size, count(lang, "item_names"))
            assertEquals(lang, BADGES.size, count(lang, "badge_names"))
            assertEquals(lang, Breed.entries.size, count(lang, "breed_names"))
            assertEquals(lang, CAVY_COLOURS.size, count(lang, "cavy_colours"))
        }
    }

    @Test fun vipCoatGoesBackToThePreviousOne() {
        val p = Profile(Goal.HEALTH, emptySet(), 170, null, Experience.NEW, 1200, "B", Fur.GINGER)
        var s = AppState(profile = p, settings = Settings(vip = true))
        s = pickFur(s, Fur.OSCAR)
        assertEquals(Fur.OSCAR, s.profile!!.fur)
        s = pickFur(s, Fur.NELITO) // VIP to VIP keeps the remembered plain coat
        s = setVip(s, false)
        assertEquals(Fur.GINGER, s.profile!!.fur)
        // Nothing remembered: the closest plain coat.
        val n = setVip(AppState(profile = p.copy(fur = Fur.NELITO), settings = Settings(vip = true)), false)
        assertEquals(Fur.BLACK_WHITE, n.profile!!.fur)
    }

    @Test fun makerSurvivesJson() {
        val m = CavyMaker(Breed.TEXEL, 0xFF112233.toInt(), null, 0xFF445566.toInt(), eyes = 2, earL = 0xFF3A3330.toInt(), nose = 0xFF2E2826.toInt(), size = 3, earShape = 2, earSize = 2, noseSize = 0, earPos = 1, flopRight = true)
        assertEquals(m, CavyMaker.from(JSONObject(m.json().toString())))
        assertEquals(CavyMaker(), CavyMaker.from(null))
        // 1.9 kept floppy in the shape and one colour for both ears.
        val old = CavyMaker.from(JSONObject().put("breed", "TEDDY").put("earShape", 4).put("ear", 5))
        assertEquals(2, old.earPos); assertEquals(0, old.earShape); assertEquals(5, old.earL); assertEquals(5, old.earR)
    }
}
