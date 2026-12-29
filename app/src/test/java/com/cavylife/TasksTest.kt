package com.cavylife

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TasksTest {
    private val zone = ZoneId.of("Europe/Lisbon")
    private val today = LocalDate.of(2026, 12, 28) // a Monday
    private val now = today.atTime(15, 0).atZone(zone).toInstant().toEpochMilli()
    private val h = 3_600_000L
    private fun t(id: Long, name: String = "t$id", list: Long = 1, day: LocalDate? = null, min: Int? = null, rep: String = "", parent: Long? = null, star: Boolean = false) =
        Task(id, list, name, day = day, min = min, rep = rep, parent = parent, star = star)
    private fun typed(s: String) = typedTask(s, now, zone)
    private fun d(m: Int, d: Int, y: Int = 2027) = LocalDate.of(y, m, d)

    @Test fun datesInWhatIsTyped() {
        val tomorrow = today.plusDays(1)
        assertEquals(TypedTask("pagar a renda", tomorrow, 600), typed("pagar a renda amanhã às 10"))
        assertEquals(TypedTask("Pay the rent", tomorrow, 17 * 60 + 30), typed("Pay the rent tomorrow at 5:30pm"))
        assertEquals(TypedTask("ligar ao Zé", today.plusDays(2)), typed("ligar ao Zé depois de amanhã"))
        assertEquals(TypedTask("dentista", d(1, 1), 9 * 60 + 15), typed("dentista sexta às 9h15"))
        assertEquals(TypedTask("dentista", d(1, 1)), typed("dentista na sexta-feira"))
        assertEquals(TypedTask("Call mum", d(1, 3)), typed("Call mum on Sunday"))
        assertEquals(TypedTask("IUC", d(3, 15)), typed("IUC 15 de março"))
        assertEquals(TypedTask("Taxes", d(5, 2)), typed("Taxes by May 2nd"))
        assertEquals(TypedTask("revisão", d(1, 5)), typed("revisão dia 5"))
        assertEquals(TypedTask("festa", d(2, 14)), typed("festa 14/2"))
        assertEquals(TypedTask("regar", today.plusDays(3)), typed("regar daqui a 3 dias"))
        assertEquals(TypedTask("almoço", tomorrow, 12 * 60), typed("almoço ao meio-dia")) // already past 12 today
        assertEquals(TypedTask("ginásio", today, 18 * 60), typed("ginásio 18h"))
    }

    @Test fun ordinaryTextStaysAsItIs() {
        for (s in listOf("comprar carro em segunda mão", "Ver a quarta temporada", "Comprar 2 leites", "ler 1984", "fazer a cama", "maio é bonito", "Pedir 1/2 dose e 3 pães", "May the force", "hoje", "arroz 1,5 kg", "dia 45 não existe"))
            assertEquals(TypedTask(s), typed(s))
    }

    @Test fun repeatingDates() {
        assertEquals(today.plusDays(1), nextDay("d", today.minusDays(5), today)) // five days late: only once
        assertEquals(d(1, 1), nextDay("b", LocalDate.of(2026, 12, 31), today))
        assertEquals(d(1, 4), nextDay("b", d(1, 1), today)) // Friday -> Monday
        assertEquals(d(1, 2), nextDay("w", LocalDate.of(2026, 12, 12), today))
        assertEquals(d(2, 28), nextDay("m31", d(1, 31), today)); assertEquals(d(3, 31), nextDay("m31", d(2, 28), today)) // back to the 31st
        assertEquals(LocalDate.of(2028, 2, 29), nextDay("y29", d(2, 28), today))
    }

    @Test fun tickAndBack() {
        val st = TaskState(items = listOf(t(1), t(2, parent = 1), t(3, parent = 1), t(4)))
        val some = tick(st, 2, now - h, zone)
        val x = tick(some, 1, now, zone)
        assertTrue(x.items.filter { it.id != 4L }.all { it.done != null })
        assertEquals(some, tick(x, 1, now + 1, zone)) // the subtask ticked before stays ticked
        assertNull(tick(x, 3, now, zone).task(1)!!.done) // a subtask back opens its task
        assertEquals(listOf(1L, 4L), open(x, 1, now + 1000, today).map { it.id }) // crossed out for a moment
        assertEquals(listOf(4L), open(x, 1, now + TICK_MS, today).map { it.id }); assertEquals(listOf(1L), completed(x, 1, now + TICK_MS).map { it.id })
    }

    @Test fun repeatingTaskLeavesTheNextOne() {
        val st = TaskState(items = listOf(t(1, day = today, min = 600, rep = "w"), t(2, parent = 1), t(3)))
        val x = tick(tick(st, 2, now, zone), 1, now, zone)
        val next = x.items.first { it.from == 1L }
        assertEquals(today.plusWeeks(1), next.day); assertEquals("w", next.rep); assertEquals(600, next.min)
        assertNull(x.subs(next.id).single().done)
        val back = tick(x, 1, now + 1, zone)
        assertEquals(listOf(1L, 2L, 3L), back.items.map { it.id }); assertEquals("w", back.task(1)!!.rep)
        assertEquals(x.items.size, x.items.map { it.id }.toSet().size)
    }

    @Test fun viewsAndOrder() {
        val st = TaskState(listOf(TaskList(1, ""), TaskList(2, "Casa")), listOf(t(1, day = today.minusDays(2)), t(2, list = 2, day = today, min = 900), t(3, star = true), t(4, day = today.plusDays(1)), t(5, list = 2, day = today)))
        assertEquals(listOf(1L, 5L, 2L), open(st, TODAY, now, today).map { it.id }); assertEquals(listOf(3L), open(st, STARRED, now, today).map { it.id })
        assertEquals(listOf(1L, 5L, 2L, 3L, 4L), first(st, now, today, 9).map { it.id })
        assertEquals(listOf(4L, 2L, 1L, 3L, 5L), reorder(st, listOf(4, 1, 3)).items.map { it.id })
        assertTrue(late(st.items[0], today)); assertFalse(late(st.items[4], today))
        val moved = moveTask(st.copy(items = st.items + t(6, parent = 3)), 3, 2); assertEquals(listOf(2L, 2L), listOf(3L, 6L).map { moved.task(it)!!.list })
        val gone = deleteList(st.copy(at = 2), 2); assertEquals(listOf(1L, 3L, 4L), gone.items.map { it.id }); assertEquals(1L, gone.at)
        assertEquals(1, deleteList(gone, 1).lists.size)
    }

    @Test fun deleteCanComeBackAndKeepsCarrots() {
        val st = tick(TaskState(items = listOf(t(1), t(2, parent = 1), t(3))), 1, now, zone)
        val x = deleteTasks(st, setOf(1)); assertEquals(listOf(3L), x.items.map { it.id })
        assertEquals(paidTasks(st, zone), paidTasks(x, zone))
        val more = addTask(x, t(0, "new"), now)
        assertEquals(listOf("new", "t1", "t2", "t3"), restore(more, st, setOf(1)).items.map { it.name }); assertEquals(emptyList<Any>(), restore(more, st, setOf(1)).past)
    }

    @Test fun carrotsStopAtFiveADay() {
        var st = TaskState(items = (1L..8L).map { t(it) } + t(9, parent = 8))
        for (i in 1L..8L) st = tick(st, i, now + i, zone)
        val s = AppState(tasks = st)
        assertEquals(5, coinLedger(s, zone, now + h).sumOf { it.n }); assertEquals(5, xp(s, zone))
        assertEquals(8, timelineDay(s, today, zone, now + h).count { it.kind == TKind.TASK }) // subtasks have no line of their own
    }

    @Test fun onlyTasksWithATimeRemind() {
        val st = TaskState(items = listOf(t(1, day = today, min = 16 * 60), t(2, day = today), t(3), t(4, day = today, min = 600), t(5, day = today, min = 600).copy(snooze = now + h / 2)))
        val s = AppState(tasks = st)
        assertEquals(listOf(5L, 1L), nextEvents(s, now, zone).filter { it.kind == EventKind.TASK }.map { it.med })
        assertTrue(nextEvents(s.copy(settings = Settings(modulesOff = setOf("TASKS"))), now, zone).none { it.kind == EventKind.TASK })
        assertTrue(nextEvents(s.copy(tasks = tick(st, 1, now, zone)), now, zone).none { it.med == 1L })
    }

    @Test fun lastChangedFirst() {
        val st = TaskState(listOf(TaskList(1, ""), TaskList(2, "Casa")), listOf(t(1), t(2, list = 2), t(3), t(4, parent = 1)))
        assertEquals(listOf(1L, 3L, 2L), open(st, RECENT, now, today).map { it.id }) // new subtask 4 counts for 1
        val x = stamped(st, st.copy(items = st.items.map { if (it.id == 2L) it.copy(note = "a") else it }), now)
        assertEquals(listOf(2L, 1L, 3L), open(x, RECENT, now, today).map { it.id })
        assertEquals(x, parseState(AppState(tasks = x).toJson()).tasks)
        val y = tick(x, 3, now, zone); assertEquals(y, stamped(x, y, now + 1)) // ticking moves nothing
        assertEquals(st.items.reversed(), stamped(st, st.copy(items = st.items.reversed()), now).items) // nor does the order
    }

    @Test fun savedAndShared() {
        val st = TaskState(listOf(TaskList(1, ""), TaskList(5, "Casa")), listOf(t(1, "Limpar", 5, today, 600, "m31", star = true).copy(note = "bem\nmesmo", snooze = 9, from = 7), t(2, "Pó", 5, parent = 1), t(3, "Feita").copy(done = 8)), TODAY, listOf(4L to 5L))
        assertEquals(st, parseState(AppState(tasks = st).toJson()).tasks); assertEquals(TaskState(), parseTasks(null))
        assertEquals("Casa\n☐ Limpar (hoje)\n   bem\n   mesmo\n   ☐ Pó", taskText("Casa", listOf(st.items[0], st.items[2]), st) { if (it.day == null) "" else "hoje" })
    }
}
