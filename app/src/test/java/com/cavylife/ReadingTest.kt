package com.cavylife

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Reading, cravings, popups with ideas, and the drink / sweet / salty lists. */
class ReadingTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val today = LocalDate.of(2026, 12, 16)
    private fun at(back: Long, hour: Int = 12) = today.minusDays(back).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private val now = at(0, 18)
    private val profile = Profile(Goal.HEALTH, emptySet(), 170, null, Experience.NEW, 1200, "Bolota", Fur.GINGER)
    private val base = AppState(profile = profile, settings = Settings(modulesOn = setOf("READING"), openDays = 9, readGoal = 20, backupTree = "x"),
        books = listOf(Book(1, "A", pages = 100, start = 40)))

    @Test fun lastPageFinishesTheBookAndDeletingReopensIt() {
        val half = logRead(base, 1, 30, now - 1000)
        assertEquals(70, pageOf(half, half.books[0])); assertNull(half.books[0].done)
        val end = logRead(half, 1, 30, now)
        assertEquals(now, end.books[0].done)
        val back = deleteRead(end, end.reads.last().id)
        assertNull(back.books[0].done); assertEquals(70, pageOf(back, back.books[0]))
        assertEquals(2, logRead(logRead(base, 1, 1, 5), 1, 1, 5).reads.map { it.id }.toSet().size) // same moment, own ids
    }

    @Test fun streakCarrotsAndXp() {
        // Goal met yesterday (in two goes) and the day before; today not yet; a gap before that.
        var s = base.copy(books = listOf(Book(1, "A")))
        for ((d, p) in listOf(4L to 25, 2L to 20, 1L to 12, 1L to 8, 0L to 5)) s = logRead(s, 1, p, at(d))
        assertEquals(2, readStreak(s, now, zone))
        assertEquals(3, readStreak(logRead(s, 1, 15, now), now, zone))
        assertEquals(3, coinLedger(s, zone, now).count { it.kind == "reading" && it.n == 3 })
        assertEquals(9, xp(s, zone) - xp(s.copy(reads = emptyList()), zone))
    }

    @Test fun reminderOnlyWithTheModule() {
        val ev = nextEvents(base, now, zone).single { it.kind == EventKind.READ }
        assertEquals(at(0, 21), ev.at)
        assertEquals(at(-1, 21), nextEvents(base, at(0, 22), zone).single { it.kind == EventKind.READ }.at)
        assertTrue(nextEvents(base.copy(settings = base.settings.copy(modulesOn = emptySet())), now, zone).none { it.kind == EventKind.READ })
        assertTrue(nextEvents(base.copy(settings = base.settings.copy(notif = Notif(reading = false))), now, zone).none { it.kind == EventKind.READ })
    }

    @Test fun cravings() {
        var s = base
        for (d in 1L..4L) s = addCraving(s, true, d != 1L, at(d, 16))
        s = addCraving(s, false, true, at(9, 10))
        assertEquals(3 to 1, cravingCount(s.cravings, true, now - 7 * 86_400_000L))
        assertEquals(0 to 0, cravingCount(s.cravings, false, now - 7 * 86_400_000L))
        assertEquals(16, cravingHour(s.cravings, zone))
        assertNull(cravingHour(s.cravings.take(4), zone))
    }

    @Test fun hintsOnceADayAndNotTooSoon() {
        val ids = hintsDue(base, now, zone).map { it.id }
        assertTrue("stairs" in ids); assertFalse("reading" in ids) // has a book already
        fun with(f: (Settings) -> Settings) = base.copy(settings = f(base.settings))
        assertTrue(hintsDue(with { it.copy(hintAt = now - 3_600_000) }, now, zone).isEmpty())
        assertTrue(hintsDue(with { it.copy(hints = false) }, now, zone).isEmpty())
        assertTrue(hintsDue(with { it.copy(openDays = 2) }, now, zone).isEmpty())
        assertTrue(hintsDue(base.copy(workouts = listOf(Workout(1, now - 1000, null, Activity.WEIGHTS))), now, zone).isEmpty())
        val seen = with { it.copy(hintSeen = mapOf("stairs" to now - 10 * 86_400_000L, "dial" to Long.MAX_VALUE, "games" to now - 40 * 86_400_000L)) }
        val later = hintsDue(seen, now, zone).map { it.id }
        assertFalse("stairs" in later); assertFalse("dial" in later); assertTrue("games" in later)
        assertEquals(HINTS.size, HINTS.map { it.id }.toSet().size)
    }

    @Test fun adviceFollowsTheNumbers() {
        fun ids(s: AppState) = hintsDue(s, now, zone).map { it.id }
        assertTrue("readmore" in ids(logRead(base, 1, 5, at(5)))); assertFalse("readmore" in ids(logRead(base, 1, 5, at(1))))
        assertTrue("weigh" in ids(base.copy(weights = listOf(Weight(at(20), 80.0))))); assertFalse("weigh" in ids(base.copy(weights = listOf(Weight(at(3), 80.0)))))
        fun drank(ml: Int) = base.copy(drinks = (1L..5L).map { Drink(it, at(it), ml) })
        assertTrue("water" in ids(drank(500))); assertFalse("water" in ids(drank(2600)))
    }

    private val foods = listOf("foods.json", "foods_pt.json").flatMap { n ->
        val a = JSONArray(File("src/main/assets/$n").readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Food(it.getString("id"), it.optString("en", it.optString("pt")), it.getString("pt"), it.getString("g"), it.getDouble("k"), it.getDouble("p"), it.getDouble("c"), it.getDouble("f")) } }
    }
    private fun named(pt: String): Food { val f = foods.firstOrNull { it.pt == pt }; assertNotNull(pt, f); return f!! }

    @Test fun onlyDrinksAreInMl() {
        for (n in listOf("Leite meio-gordo", "Sumo de laranja", "Cerveja", "Vinho tinto", "Café", "Chá", "Galão", "Licor (ex.: ginjinha)", "Bebida de soja", "Coca-cola", "Bebida de arroz (Continente)", "Iogurte Líquido (Lidl)"))
            assertEquals(n, "ml", foodUnit(named(n)))
        for (n in listOf("Proteína whey", "Café Solúvel (Delta)", "Bolachas de água e sal", "Arroz doce", "Leite creme", "Chocolate de leite", "Vinagre de Vinho Branco (Porsi)", "Atum Posta ao Natural em água (Pingo Doce)", "Azeitonas verdes", "Sopa de legumes".takeIf { x -> foods.any { it.pt == x } } ?: "Bolo"))
            assertEquals(n, "g", foodUnit(named(n)))
        assertTrue(foods.filter { liquid(it) }.none { it.group in setOf("meat", "egg", "nuts") })
    }

    @Test fun sweetAndSaltyLists() {
        for (n in listOf("Tremoços", "Rissol de camarão", "Batatas fritas de pacote", "Pastel / bolinho de bacalhau", "Coxinha de frango", "Amendoins salgados")) { assertTrue(n, inTaste(named(n), false)); assertFalse(n, inTaste(named(n), true)) }
        for (n in listOf("Brigadeiro", "Gomas", "Pipocas doces", "Pastel de nata")) { assertTrue(n, inTaste(named(n), true)); assertFalse(n, inTaste(named(n), false)) }
    }

    @Test fun everyModuleHasItsNameAndNote() {
        for (dir in listOf("values", "values-pt")) for (a in listOf("module_names", "module_notes")) {
            val body = Regex("<string-array name=\"$a\">(.*?)</string-array>", RegexOption.DOT_MATCHES_ALL).find(File("src/main/res/$dir/strings.xml").readText())!!.groupValues[1]
            assertEquals("$dir $a", Module.entries.size, Regex("<item>").findAll(body).count())
        }
    }
}
