package com.cavylife

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BodyCompTest {
    private val D = 86_400_000L
    private val now = System.currentTimeMillis()
    private val profile = Profile(Goal.LOSE_WEIGHT, emptySet(), 175, 70.0, Experience.SOME, 20 * 60, "Bolota", Fur.GINGER)
    private fun state(fat: Double?) = AppState(profile = profile, weights = listOf(Weight(now - D, 100.0)),
        food = FoodState(FoodProfile(1990, Sex.MALE)), comps = listOfNotNull(fat?.let { BodyComp(now - D, mapOf("fat" to it)) }))

    @Test fun readsRowsTilesAndPortuguese() {
        // Renpho list: label left, value right on the same row (separate text boxes); one line with both; pounds.
        val rows = listOf(OcrLine("Body Fat", 40, 500, 200, 540), OcrLine("22.5%", 800, 502, 900, 538), OcrLine("Standard", 950, 502, 1050, 538),
            OcrLine("Visceral Fat 8", 40, 600, 300, 640), OcrLine("Muscle Mass", 40, 700, 250, 740), OcrLine("130.0lb", 800, 700, 950, 740),
            OcrLine("BMR", 40, 800, 120, 840), OcrLine("1680 kcal", 800, 800, 950, 840))
        val r = parseScale(rows)
        assertEquals(22.5, r["fat"]!!, 0.01); assertEquals(8.0, r["visceral"]!!, 0.01); assertEquals(58.97, r["muscle"]!!, 0.01); assertEquals(1680.0, r["bmr"]!!, 0.01)
        // Tile: value above its label; Portuguese with accents and comma decimals; "peso sem gordura" is lean mass, not weight.
        val tiles = listOf(OcrLine("55,2%", 100, 100, 200, 140), OcrLine("Água corporal", 80, 150, 260, 180),
            OcrLine("61,3kg", 400, 100, 500, 140), OcrLine("Peso sem gordura", 380, 150, 560, 180), OcrLine("Peso 82,4 kg", 40, 20, 300, 60))
        val t = parseScale(tiles)
        assertEquals(55.2, t["water"]!!, 0.01); assertEquals(61.3, t["lean"]!!, 0.01); assertEquals(82.4, t["weight"]!!, 0.01)
        assertNull(parseScale(listOf(OcrLine("Body Fat 99%", 0, 0, 100, 40)))["fat"]) // impossible: dropped
    }

    @Test fun bodyFatDrivesCaloriesProteinWaterAndShape() {
        assertNull(fatShape(state(null), now))
        assertEquals(4, fatShape(state(30.0), now)) // man, 30 %: obese band
        assertEquals(2, fatShape(state(15.0), now))
        // 100 kg at 30 % fat: lean 70 kg -> protein/water by 87.5 kg (20 % fat), Katch-McArdle 370 + 21.6 x 70 = 1882.
        assertEquals(87.5, refKg(state(30.0), now), 0.01)
        assertEquals(100.0, refKg(state(null), now), 0.01)
        assertEquals(3050, waterTargetMl(state(30.0)))
        assertEquals(1882.0, katchBmr(compNow(state(30.0), now)["lean"]!!), 0.01)
    }

    @Test fun healthConnectRecordsGroupIntoOneWeighIn() {
        val g = groupComp(listOf(Triple(0L, "fat", 20.0), Triple(60_000L, "lean", 60.0), Triple(D, "fat", 19.0)))
        assertEquals(2, g.size); assertEquals(mapOf("fat" to 20.0, "lean" to 60.0), g[0].v)
        val s = addComp(AppState(), BodyComp(5L, mapOf("weight" to 80.0, "fat" to 20.0)))
        assertEquals(1, s.weights.size); assertEquals(mapOf("fat" to 20.0), s.comps[0].v)
    }

    @Test fun readsTheOwnersRenphoScreenBrazilianTiles() {
        // Renpho "Todos os dados" (2026-12-18): label above value, labels split over two lines, "Viceral" typo, change pills below.
        fun l(s: String, a: Int, b: Int, c: Int, d: Int) = OcrLine(s, a, b, c, d)
        val lines = listOf(l("Todos os dados", 28, 185, 225, 210), l("Relatório", 424, 185, 523, 210), l("Comparado com 17/12/26 22:41:58", 28, 233, 330, 255),
            l("Peso", 97, 315, 143, 337), l("IMC", 298, 315, 338, 337), l("Percentual de", 455, 301, 587, 323), l("gordura corporal", 441, 329, 600, 351),
            l("99.70kg", 64, 360, 176, 394), l("27.6", 286, 360, 350, 394), l("22.1%", 481, 360, 561, 394),
            l("−1.60", 92, 420, 146, 442), l("−0.5", 298, 420, 341, 442), l("−0.6", 498, 420, 541, 442),
            l("Gordura", 80, 500, 158, 522), l("subcutânea", 70, 528, 175, 550), l("Gordura Viceral", 246, 514, 395, 536), l("Massa Muscular", 444, 514, 597, 536),
            l("19.1%", 84, 563, 157, 597), l("10", 301, 560, 336, 594), l("73.78kg", 465, 560, 577, 594),
            l("−0.5", 98, 620, 141, 642), l("−1", 305, 620, 332, 642), l("−0.57", 493, 620, 550, 642),
            l("Percentual", 69, 700, 171, 722), l("de músculo es...", 58, 728, 182, 750), l("Massa óssea", 261, 714, 380, 736),
            l("Peso corporal", 455, 700, 585, 722), l("sem gordura", 462, 728, 579, 750),
            l("50.2%", 76, 760, 165, 794), l("3.89kg", 272, 760, 369, 794), l("77.67kg", 456, 760, 573, 794),
            l("+0.4", 100, 817, 142, 839), l("−0.06", 292, 817, 349, 839), l("−0.63", 493, 817, 550, 839),
            l("Idade", 93, 899, 146, 921), l("Metabólica", 68, 927, 171, 949), l("TMB", 299, 913, 341, 935), l("Percentual de", 455, 899, 587, 921), l("água corporal", 461, 927, 582, 949),
            l("31", 101, 958, 135, 992), l("2049kcal", 259, 958, 381, 992), l("56.2%", 476, 958, 566, 992),
            l("0", 113, 1017, 124, 1039), l("−26", 298, 1017, 342, 1039), l("+0.4", 500, 1017, 542, 1039),
            l("Percentual de", 53, 1097, 187, 1119), l("proteína", 81, 1125, 159, 1147), l("Classificar", 272, 1177, 369, 1199), l("17.8%", 80, 1155, 159, 1189), l("+0.2", 98, 1214, 141, 1236))
        assertEquals(mapOf("weight" to 99.70, "fat" to 22.1, "subfat" to 19.1, "visceral" to 10.0, "muscle" to 73.78, "skeletal" to 50.2, "bone" to 3.89,
            "lean" to 77.67, "age" to 31.0, "bmr" to 2049.0, "water" to 56.2, "protein" to 17.8), parseScale(lines))
        // Their numbers: Katch-McArdle 370 + 21.6 x 77.67 = 2048 kcal (Renpho says 2049); 1 MET = 85 kcal/h instead of 99.7.
        assertEquals(2047.7, katchBmr(77.67), 0.1)
    }

    @Test fun workoutCaloriesUseYourOwnRestingRate() {
        val s = state(30.0) // 100 kg, lean 70 kg -> 1882 kcal/day -> 78.4 kcal per MET-hour
        assertEquals(78.4, metKg(s, now), 0.1)
        assertEquals(100.0, metKg(AppState(weights = listOf(Weight(now, 100.0))), now), 0.01) // nothing to go by: 1 kcal/kg/h
    }
}
