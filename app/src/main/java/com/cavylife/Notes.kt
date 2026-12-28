package com.cavylife

import org.json.JSONArray
import org.json.JSONObject

// ---- Notes: a board of cards like Google Keep (text or a list to tick, colour, pin, labels, photos, lock, archive, bin) ----

data class NoteLine(val text: String, val done: Boolean = false)

/**
 * [lines]: a list to tick instead of [text]. [colour] 0 = none, 1..[NOTE_COLOURS], or any other colour as ARGB (always below 0). [photos]: file names in files/notes. [lock]: asks for the
 * fingerprint or PIN; only its title shows outside. [gone]: in the bin since then. [at]: last changed.
 */
data class Note(val id: Long, val title: String = "", val text: String = "", val lines: List<NoteLine>? = null, val colour: Int = 0, val pin: Boolean = false, val labels: Set<String> = emptySet(),
                val photos: List<String> = emptyList(), val lock: Boolean = false, val archived: Boolean = false, val gone: Long? = null, val at: Long = id)

data class NoteState(val items: List<Note> = emptyList(), val labels: List<String> = emptyList())

const val NOTE_COLOURS = 8
const val BIN_DAYS = 30
/** Views of the board besides "" (all) and "#label". */
const val ARCHIVE = "archive"
const val BIN = "bin"

fun NoteState.note(id: Long?) = items.firstOrNull { it.id == id }
fun Note.empty() = title.isBlank() && text.isBlank() && lines.orEmpty().all { it.text.isBlank() } && photos.isEmpty()

/** What the board shows: pinned first, then the last changed. A locked note is found by its title only. */
fun board(st: NoteState, view: String, q: String = ""): List<Note> = st.items.filter { n ->
    when {
        view == BIN -> n.gone != null
        n.gone != null -> false
        view == ARCHIVE -> n.archived
        // A search looks in the archive too, like Keep.
        n.archived -> q.isNotBlank() && view.isEmpty()
        view.startsWith("#") -> view.drop(1) in n.labels
        else -> true
    } && matches(q, if (n.lock) listOf(n.title) else listOf(n.title, n.text) + n.lines.orEmpty().map { it.text } + n.labels)
}.sortedWith(compareByDescending<Note> { it.pin && view != BIN }.thenByDescending { if (view == BIN) it.gone else it.at })

/** For the widget: the pinned ones, or all in the order of the board when none is. */
fun widgetNotes(st: NoteState) = board(st, "").let { l -> l.filter { it.pin }.ifEmpty { l } }

fun newNoteId(st: NoteState, now: Long) = maxOf(now, (st.items.maxOfOrNull { it.id } ?: 0) + 1)
fun putNote(st: NoteState, n: Note) = st.copy(items = if (st.note(n.id) == null) st.items + n else st.items.map { if (it.id == n.id) n else it })

/** Out of the bin for good after 30 days: what stays and the photos to delete. */
fun purge(st: NoteState, now: Long): Pair<NoteState, List<String>> {
    val (old, keep) = st.items.partition { it.gone != null && it.gone < now - BIN_DAYS * 86_400_000L }
    return (if (old.isEmpty()) st else st.copy(items = keep)) to old.flatMap { it.photos }
}

/** Text to lines and back: nothing typed is lost (ticks are). */
fun toLines(text: String) = text.split("\n").filter { it.isNotBlank() }.map { NoteLine(it.trim()) }
fun toText(lines: List<NoteLine>) = lines.filter { it.text.isNotBlank() }.joinToString("\n") { it.text }

/** The body as text; a list as ☐ and ☑. */
fun Note.body(): String = lines?.filter { it.text.isNotBlank() }?.sortedBy { it.done }?.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text } ?: text.trim()
fun noteText(n: Note) = listOf(n.title.trim(), n.body()).filter { it.isNotEmpty() }.joinToString("\n")
/** Several notes as one text. */
fun notesText(l: List<Note>) = l.map(::noteText).filter { it.isNotEmpty() }.joinToString("\n\n")

/** A list with a title becomes a list in Tasks, each line a task (without a title: tasks in the list last used); a text becomes one task with it as details. */
fun noteToTasks(st: TaskState, n: Note, now: Long): TaskState {
    val lines = n.lines?.filter { it.text.isNotBlank() && !it.done }
    if (lines == null) {
        val name = n.title.ifBlank { n.text.trim().lineSequence().first() }.trim().take(200)
        val rest = if (n.title.isBlank()) n.text.trim().lineSequence().drop(1).joinToString("\n").trim() else n.text.trim()
        return if (name.isEmpty()) st else addTask(st, Task(0, st.target().id, name, rest), now).copy(at = st.target().id)
    }
    if (lines.isEmpty()) return st
    val list = if (n.title.isBlank()) st.target().id else maxOf(now, st.lists.maxOf { it.id } + 1)
    val to = st.copy(lists = if (n.title.isBlank()) st.lists else st.lists + TaskList(list, n.title.trim().take(40)), at = list)
    return lines.reversed().fold(to) { x, l -> addTask(x, Task(0, list, l.text.trim().take(200)), now) } // each goes on top
}

// ---- JSON ----

fun NoteState.json(): JSONObject = JSONObject().put("labels", JSONArray(labels)).put("items", JSONArray(items.map { n ->
    JSONObject().put("id", n.id).put("at", n.at).apply {
        if (n.title.isNotEmpty()) put("n", n.title); if (n.text.isNotEmpty()) put("t", n.text)
        n.lines?.let { l -> put("l", JSONArray(l.map { JSONArray(listOf(it.text, it.done)) })) }
        if (n.colour != 0) put("c", n.colour); if (n.pin) put("p", true); if (n.labels.isNotEmpty()) put("tags", JSONArray(n.labels.toList())); if (n.photos.isNotEmpty()) put("ph", JSONArray(n.photos))
        if (n.lock) put("k", true); if (n.archived) put("a", true); n.gone?.let { put("x", it) } } }))

fun parseNotes(o: JSONObject?): NoteState {
    if (o == null) return NoteState()
    fun JSONObject.strings(k: String) = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
    return NoteState(o.optJSONArray("items")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { n ->
        Note(n.getLong("id"), n.optString("n"), n.optString("t"), n.optJSONArray("l")?.let { l -> (0 until l.length()).map { i -> l.getJSONArray(i).let { NoteLine(it.getString(0), it.getBoolean(1)) } } },
            n.optInt("c"), n.optBoolean("p"), n.strings("tags").toSet(), n.strings("ph"), n.optBoolean("k"), n.optBoolean("a"), if (n.has("x")) n.getLong("x") else null, n.optLong("at", n.getLong("id"))) } } ?: emptyList(), o.strings("labels"))
}
