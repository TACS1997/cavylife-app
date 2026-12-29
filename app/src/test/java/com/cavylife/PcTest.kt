package com.cavylife

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** What was changed on the PC goes into the phone once, and nothing changed here is lost. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class PcTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val now = 1_800_000_000_000
    private val start = AppState(tasks = TaskState(listOf(TaskList(1, ""), TaskList(2, "Casa")), listOf(Task(10, 1, "Pay", "a", star = true), Task(11, 1, "sub", parent = 10), Task(12, 2, "Clean", day = LocalDate.of(2027, 1, 5), min = 600, rep = "w"))),
        notes = NoteState(listOf(Note(20, "Trip", "bags"), Note(21, "List", lines = listOf(NoteLine("a"), NoteLine("b"))), Note(22, "Secret", "code", lock = true)), listOf("Home")))
    private fun task(s: AppState, id: Long) = s.tasks.json().getJSONArray("items").let { a -> (0 until a.length()).map(a::getJSONObject).first { it.getLong("id") == id } }
    private fun note(s: AppState, id: Long) = s.notes.json().getJSONArray("items").let { a -> (0 until a.length()).map(a::getJSONObject).first { it.getLong("id") == id } }
    private fun edit(n: Long, k: String, id: Long, base: JSONObject?, item: JSONObject?) = JSONObject().put("n", n).put("k", k).put("id", id).put("base", base ?: JSONObject.NULL).put("item", item ?: JSONObject.NULL)
    private fun JSONObject.but(vararg p: Pair<String, Any?>) = JSONObject(toString()).apply { p.forEach { (k, v) -> if (v == null) remove(k) else put(k, v) } }
    // Through text, as it comes from Drive.
    private fun go(s: AppState, vararg e: JSONObject) = applyEdits(s, JSONObject(JSONObject().put("v", 1).put("edits", JSONArray(e.toList())).toString()), now, zone)

    @Test fun eachChangeGoesInOnce() {
        val b = task(start, 10); val e = edit(5, "task", 10, b, b.but("n" to "Pay rent", "s" to null))
        val x = go(start, e)
        assertEquals("Pay rent", x.tasks.task(10)!!.name); assertFalse(x.tasks.task(10)!!.star); assertEquals(5, x.pcSeen)
        val later = x.copy(tasks = x.tasks.copy(items = x.tasks.items.map { if (it.id == 10L) it.copy(name = "Paid") else it }))
        assertEquals(later, go(later, e)); assertEquals(5, parseState(x.toJson()).pcSeen)
        assertEquals("Pay all", go(later, e, edit(6, "task", 10, task(later, 10), task(later, 10).but("n" to "Pay all"))).tasks.task(10)!!.name)
    }

    @Test fun bothSidesChanged() {
        val b = task(start, 10); val nb = note(start, 20)
        val here = start.copy(tasks = start.tasks.copy(items = start.tasks.items.map { if (it.id == 10L) it.copy(note = "phone", min = 60, day = LocalDate.of(2027, 1, 1)) else it }), notes = putNote(start.notes, start.notes.note(20)!!.copy(text = "phone", pin = true)))
        val x = go(here, edit(5, "task", 10, b, b.but("t" to "pc", "n" to "Pay PC")), edit(6, "note", 20, nb, nb.but("t" to "pc", "c" to 3)))
        val t = x.tasks.task(10)!!; assertEquals("Pay PC", t.name); assertEquals("phone\n\npc", t.note); assertEquals(60, t.min)
        val n = x.notes.note(20)!!; assertEquals("phone", n.text); assertTrue(n.pin); assertEquals(3, n.colour)
        assertEquals("pc", x.notes.items.single { it.title == "Trip (PC)" }.text)
    }

    @Test fun tickingDoesAllATickDoes() {
        val b = task(start, 12); val x = go(start, edit(5, "task", 12, b, b.but("ok" to 5L)))
        assertNotNull(x.tasks.task(12)!!.done); assertEquals(1, x.tasks.items.count { it.from == 12L && it.done == null })
        val p = task(start, 10); val y = go(start, edit(5, "task", 10, p, p.but("ok" to 5L)))
        assertNotNull(y.tasks.task(11)!!.done)
        // Ticked on both sides: still ticked, not brought back.
        assertNotNull(go(start.copy(tasks = tick(start.tasks, 10, 4, zone)), edit(5, "task", 10, p, p.but("ok" to 5L))).tasks.task(10)!!.done)
        val d = go(start, edit(5, "task", 12, b, b.but("d" to null, "m" to null))).tasks.task(12)!!; assertNull(d.day); assertEquals("", d.rep)
    }

    @Test fun newAndDeleted() {
        val b = task(start, 10)
        val x = go(start, edit(5, "list", 9, null, JSONObject().put("n", "Obras")), edit(6, "task", 30, null, JSONObject().put("id", 30).put("l", 9).put("n", "Tinta")),
            edit(7, "task", 31, null, JSONObject().put("id", 31).put("l", 9).put("n", "azul").put("p", 30)), edit(8, "note", 40, null, JSONObject().put("id", 40).put("n", "Nova")), edit(9, "task", 10, b, null))
        assertEquals(30L, x.tasks.items.first().id); assertEquals(9L, x.tasks.items.first().list); assertEquals(30L, x.tasks.task(31)!!.parent)
        assertEquals("Obras", x.tasks.lists.last().name); assertEquals("Nova", x.notes.note(40)!!.title); assertNull(x.tasks.task(10)); assertNull(x.tasks.task(11))
        // Changed here after the PC saw it: a delete there does not take it away.
        val here = start.copy(tasks = start.tasks.copy(items = start.tasks.items.map { if (it.id == 10L) it.copy(name = "Changed") else it }))
        assertNotNull(go(here, edit(9, "task", 10, b, null)).tasks.task(10))
        // Deleted here, text changed there: the text comes back.
        val gone = start.copy(tasks = deleteTasks(start.tasks, setOf(10)))
        assertEquals("More", go(gone, edit(9, "task", 10, b, b.but("t" to "More"))).tasks.task(10)!!.note); assertNull(go(gone, edit(9, "task", 10, b, b.but("ok" to 9L))).tasks.task(10))
        val nb = note(start, 21); assertNotNull(go(start, edit(9, "note", 21, nb, nb.but("x" to 9L))).notes.note(21)!!.gone)
    }

    /** The files the page itself wrote in tools/desk_e2e.mjs (branch web-app). */
    @Test fun whatThePageReallyWrites() {
        fun file(n: String) = JSONObject(javaClass.getResource("/pc/$n.json")!!.readText())
        val p = file("phone"); val e = file("edits")
        val s = AppState(tasks = parseTasks(p.getJSONObject("tasks")), notes = parseNotes(p.getJSONObject("notes")))
        val x = applyEdits(s, e, e.getLong("last"), zone)
        assertEquals(e.getLong("last"), x.pcSeen); assertEquals("Comprar pão", x.tasks.items.first().name)
        assertNotNull(x.tasks.task(11)!!.done); assertNotNull(x.tasks.task(12)!!.done)
        val t = x.tasks.task(13)!!; assertEquals("Regar as plantas todas", t.name); assertEquals(1140, t.min); assertFalse(t.star); assertEquals("as de fora", x.tasks.subs(13).single().name)
        assertEquals(6, x.notes.items.single { it.text == "Olá do PC" }.colour); assertEquals(listOf(true, true, false), x.notes.note(20)!!.lines!!.map { it.done })
        assertEquals(s.notes.items.drop(1), x.notes.items.drop(1).dropLast(1)) // the rest is as it was
        assertEquals(x, applyEdits(x, e, e.getLong("last"), zone))
    }

    @Test fun aBrokenChangeStopsNothing() {
        val b = task(start, 10)
        val x = go(start, edit(5, "task", 10, b, b.but("d" to "nonsense")), edit(6, "task", 10, b, b.but("n" to "Fine")))
        assertEquals("Fine", x.tasks.task(10)!!.name); assertEquals(6, x.pcSeen)
    }

    @Test fun lockedNotesNeedThePin() {
        assertFalse(pcFile(start, null, "pt", now).toString().contains("code"))
        val h = pinHash("1234", ByteArray(16) { it.toByte() }); assertEquals(h, pinHash("1234", ByteArray(16) { it.toByte() })); assertNotEquals(h, pinHash("1235", ByteArray(16) { it.toByte() }))
        val f = pcFile(start, h, "pt", now); assertTrue(f.toString().contains("code")); assertEquals(64, f.getJSONObject("pin").getString("h").length)
        assertFalse(f.has("weights")); println("PIN1234 $h")
        // A locked note sent without its text, then given a colour there, keeps its text here.
        val b = note(AppState(notes = parseNotes(pcFile(start, null, "pt", now).getJSONObject("notes"))), 22)
        assertEquals("code", go(start, edit(5, "note", 22, b, b.but("c" to 2))).notes.note(22)!!.text)
    }
}
