package com.cavylife

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val day = 86_400_000L
    private val a = Note(1, "Wifi", "cavia123", at = 10)
    private val b = Note(2, "Férias", lines = listOf(NoteLine("Protetor"), NoteLine("Toalha", true)), pin = true, labels = setOf("Casa"), at = 5)
    private val c = Note(3, "Cofre", "segredo", lock = true, at = 20)
    private val d = Note(4, "Velha", "arquivo", archived = true, at = 30)
    private val e = Note(5, "Lixo", gone = 100, photos = listOf("9.jpg"))
    private val st = NoteState(listOf(a, b, c, d, e), listOf("Casa"))

    @Test fun boardOrderAndViews() {
        assertEquals(listOf(2L, 3L, 1L), board(st, "").map { it.id }) // pinned first, then the last changed
        assertEquals(listOf(2L), board(st, "#Casa").map { it.id }); assertEquals(listOf(4L), board(st, ARCHIVE).map { it.id }); assertEquals(listOf(5L), board(st, BIN).map { it.id })
        assertEquals(listOf(2L), widgetNotes(st).map { it.id }); assertEquals(listOf(3L, 1L), widgetNotes(NoteState(listOf(a, c, d, e))).map { it.id }) // none pinned: the latest
    }

    @Test fun searchLooksEverywhereButNotInsideLockedNotes() {
        assertEquals(listOf(2L), board(st, "", "toalha").map { it.id }); assertEquals(listOf(2L), board(st, "", "ferias").map { it.id })
        assertEquals(listOf(4L), board(st, "", "arquivo").map { it.id }) // archived too
        assertTrue(board(st, "", "segredo").isEmpty()); assertEquals(listOf(3L), board(st, "", "cofre").map { it.id })
    }

    @Test fun binEmptiesAfter30Days() {
        assertSame(st, purge(st, 100 + 30 * day).first)
        val (left, files) = purge(st, 101 + 30 * day)
        assertNull(left.note(5)); assertEquals(4, left.items.size); assertEquals(listOf("9.jpg"), files)
    }

    @Test fun textAndLinesAndBack() {
        assertEquals(listOf("um", "dois"), toLines("um\n\n dois ").map { it.text }); assertEquals("um\ndois", toText(toLines("um\n\ndois")))
        assertEquals("Férias\n☐ Protetor\n☑ Toalha\n\nWifi\ncavia123", notesText(listOf(b, a, Note(9))))
    }

    @Test fun toTasks() {
        val t = noteToTasks(TaskState(), b.copy(lines = b.lines!! + NoteLine("Chapéu")), 1000)
        val l = t.lists.last(); assertEquals("Férias", l.name); assertEquals(l.id, t.at)
        assertEquals(listOf("Protetor", "Chapéu"), t.items.filter { it.list == l.id }.map { it.name }); assertEquals(2, t.items.map { it.id }.toSet().size)
        val x = noteToTasks(TaskState(), Note(1, "", "Ligar ao banco\nnúmero no email"), 1000).items.single()
        assertEquals("Ligar ao banco", x.name); assertEquals("número no email", x.note)
        assertTrue(noteToTasks(TaskState(), Note(1), 1000).items.isEmpty())
    }

    @Test fun anyColourIsKept() {
        val own = 0xFF3A5F0B.toInt(); val s = NoteState(listOf(Note(1, "a", colour = own)))
        assertEquals(s, parseNotes(JSONObject(s.json().toString()))); assertEquals(own, noteHue(own))
        assertEquals(null, noteHue(0)); assertEquals(NOTE_HUES[3].toInt(), noteHue(3))
    }

    @Test fun json() { assertEquals(st, parseNotes(JSONObject(st.json().toString()))); assertEquals(NoteState(), parseNotes(null)) }

    @Test fun backupCarriesTheNotePhotos() {
        val from = tmp.newFolder("from"); File(from, "9.jpg").writeBytes(byteArrayOf(1, 2, 3)); File(from, "77.jpg").writeBytes(byteArrayOf(9)) // 77: of no note
        val s = AppState(profile = Profile(Goal.HEALTH, emptySet(), 175, 72.0, Experience.SOME, 20 * 60, "B", Fur.GINGER), notes = st)
        val zip = ByteArrayOutputStream().also { writeBackup(s, it, from) }.toByteArray()
        val to = tmp.newFolder("to")
        assertEquals(st, readBackup(ByteArrayInputStream(zip), to).notes)
        assertEquals(listOf("9.jpg"), to.list()!!.toList()); assertArrayEquals(byteArrayOf(1, 2, 3), File(to, "9.jpg").readBytes())
    }

    @Test fun aBackupCannotWriteOutsideTheFolder() {
        val s = AppState(profile = Profile(Goal.HEALTH, emptySet(), 175, 72.0, Experience.SOME, 20 * 60, "B", Fur.GINGER))
        val zip = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> for ((n, v) in listOf("data.json" to s.toJson().toByteArray(), "notes/../evil.jpg" to byteArrayOf(1), "notes/a/b.jpg" to byteArrayOf(1))) { z.putNextEntry(ZipEntry(n)); z.write(v); z.closeEntry() } } }.toByteArray()
        val to = File(tmp.newFolder("safe"), "notes").apply { mkdirs() }
        readBackup(ByteArrayInputStream(zip), to)
        assertEquals(1, tmp.root.walkTopDown().count { it.name == "notes" }); assertTrue(tmp.root.walkTopDown().none { it.isFile })
    }
}
