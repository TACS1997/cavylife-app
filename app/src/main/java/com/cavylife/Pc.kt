package com.cavylife

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.ZoneId
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// ---- Tasks and notes on the PC (web/desk on the web-app branch) ----
// Two files in the hidden Drive folder, each with one writer, so neither side can overwrite the other:
// PC_FILE is written by the phone (tasks and notes as they are), PC_EDITS by the page (what was changed there).

/** Off in the public version until the owner decides (edit in apps-publicas/publish.py). */
const val PC_HERE = false
const val PC_FILE = "cavylife-pc.json"
const val PC_EDITS = "cavylife-pc-edits.json"
const val PC_URL = "https://tacs1997.github.io/cavylife-releases/desk/"

/** A PIN as "salt:hash" in hex. It keeps locked notes from someone at your open browser; the Drive copy itself is not encrypted. */
fun pinHash(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    return hex(salt) + ":" + hex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, PIN_ROUNDS, 256)).encoded)
}
private const val PIN_ROUNDS = 200_000

/** What the page shows. Without a PIN a locked note goes with its title only. */
fun pcFile(s: AppState, pin: String?, lang: String, now: Long): JSONObject {
    val notes = if (pin != null) s.notes else s.notes.copy(items = s.notes.items.map { if (it.lock) it.copy(text = "", lines = null, photos = emptyList()) else it })
    return JSONObject().put("v", 1).put("seen", s.pcSeen).put("at", now).put("lang", lang).put("tasks", s.tasks.json()).put("notes", notes.json())
        .apply { pin?.let { put("pin", JSONObject().put("s", it.substringBefore(':')).put("h", it.substringAfter(':')).put("i", PIN_ROUNDS)) } }
}

private fun JSONObject.str(k: String) = opt(k)?.toString()

/** [cur] with what changed from [base] to [item] in [keys], and the keys changed on both sides to different things. */
internal fun merge3(base: JSONObject, item: JSONObject, cur: JSONObject, keys: List<String>): Pair<JSONObject, Set<String>> {
    val out = JSONObject(cur.toString()); val both = mutableSetOf<String>()
    for (k in keys) {
        if (item.str(k) == base.str(k) || item.str(k) == cur.str(k)) continue
        if (cur.str(k) != base.str(k)) both += k
        if (item.has(k)) out.put(k, item.get(k)) else out.remove(k)
    }
    return out to both
}

/**
 * Puts the changes made on the PC into the state, each once ([AppState.pcSeen] = the last one put in).
 * What was changed only here stays; where both sides changed the same text, both texts are kept.
 */
fun applyEdits(s: AppState, file: JSONObject, now: Long, zone: ZoneId): AppState {
    val a = file.optJSONArray("edits") ?: JSONArray()
    return (0 until a.length()).map { a.getJSONObject(it) }.filter { it.getLong("n") > s.pcSeen }.sortedBy { it.getLong("n") }.fold(s) { st, e ->
        val id = e.getLong("id"); val n = e.getLong("n"); val at = minOf(n, now) // the PC's clock may be ahead
        val base = e.optJSONObject("base"); val item = e.optJSONObject("item")
        // One broken change must not stop the ones after it.
        runCatching { when (e.getString("k")) {
            "list" -> if (item == null || st.tasks.lists.any { it.id == id }) st else st.copy(tasks = st.tasks.copy(lists = st.tasks.lists + TaskList(id, item.getString("n").trim().take(40))))
            "task" -> st.copy(tasks = pcTask(st.tasks, id, base, item, at, zone))
            "note" -> if (item == null) st else st.copy(notes = pcNote(st.notes, id, base, item, at))
            else -> st
        } }.getOrDefault(st).copy(pcSeen = n)
    }
}

private fun oneTask(o: JSONObject) = parseTasks(JSONObject().put("items", JSONArray().put(o))).items.single().let { it.copy(name = it.name.trim().take(200), note = it.note.take(4000)) }
private fun Task.obj() = TaskState(items = listOf(this)).json().getJSONArray("items").getJSONObject(0)
private val TASK_KEYS = listOf("n", "t", "d", "m", "s", "l")

private fun pcTask(st: TaskState, id: Long, base: JSONObject?, item: JSONObject?, at: Long, zone: ZoneId): TaskState {
    val cur = st.task(id)
    if (item == null) {
        // Deleted on the PC: not if it was changed here meanwhile.
        val same = cur != null && base != null && cur.obj().let { c -> (TASK_KEYS + "ok").all { c.str(it) == base.str(it) } }
        return if (same) deleteTasks(st, setOf(id)) else st
    }
    if (cur == null) {
        // New on the PC; or deleted here while its text was changed there: the text comes back.
        if (base != null && base.str("n") == item.str("n") && base.str("t") == item.str("t")) return st
        val t = oneTask(item).let { x -> x.copy(id = id, list = st.target(x.list).id, parent = x.parent?.takeIf { p -> st.task(p) != null }, from = null, snooze = null, changed = at) }
        return if (t.name.isEmpty()) st else st.copy(items = if (t.parent == null) listOf(t) + st.items else st.items + t)
    }
    if (base == null) return st // already here
    val (m, both) = merge3(base, item, cur.obj(), TASK_KEYS)
    if ("t" in both && cur.note.isNotBlank() && item.optString("t").isNotBlank()) m.put("t", cur.note + "\n\n" + item.getString("t"))
    var t = oneTask(m).copy(changed = at)
    if (t.name.isEmpty()) t = t.copy(name = cur.name)
    if (t.day != cur.day || t.min != cur.min) t = t.copy(snooze = null, min = if (t.day == null) null else t.min, rep = if (t.day == null) "" else if (cur.rep.length > 1) cur.rep.take(1) + t.day!!.dayOfMonth else cur.rep)
    var x = st.copy(items = st.items.map { if (it.id == id) t.copy(list = cur.list) else it })
    if (t.list != cur.list && t.parent == null && st.lists.any { it.id == t.list }) x = moveTask(x, id, t.list)
    // Ticked or brought back there, and not already here: with everything a tick does (subtasks, the next one of a repeat).
    return if (item.has("ok") != base.has("ok") && item.has("ok") != (cur.done != null)) tick(x, id, at, zone) else x
}

private fun oneNote(o: JSONObject) = parseNotes(JSONObject().put("items", JSONArray().put(o))).items.single().let { it.copy(title = it.title.take(200), text = it.text.take(20_000)) }

private fun pcNote(st: NoteState, id: Long, base: JSONObject?, item: JSONObject, at: Long): NoteState {
    val cur = st.note(id)
    val there = oneNote(item).copy(photos = emptyList(), at = at)
    if (cur == null) return if (there.empty() || there.gone != null) st else putNote(st, there.copy(id = id))
    if (base == null) return st
    val now = NoteState(listOf(cur)).json().getJSONArray("items").getJSONObject(0)
    val (m, both) = merge3(base, item, now, listOf("n", "t", "l", "c", "p", "tags", "a", "x"))
    val text = both.intersect(setOf("n", "t", "l"))
    for (k in text) if (now.has(k)) m.put(k, now.get(k)) else m.remove(k)
    val x = putNote(st, oneNote(m).copy(at = at))
    // The same text changed on both sides: this phone's stays, the PC's becomes a note of its own.
    return if (text.isEmpty()) x else putNote(x, there.copy(id = newNoteId(x, at), title = (there.title + " (PC)").trim(), pin = false, gone = null))
}

/** From Tasks, Notes and Habits: open the page here, or send its address to the PC; first the switch when it is off. */
@Composable
fun PcDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val on = remember { DriveSync.pc(ctx) }
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.pc_title)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (on) R.string.pc_note else R.string.pc_first))
            if (on) Text(PC_URL, color = LocalAccentText.current)
            if (on) FilledTonalButton({ sendPc(ctx); onDismiss() }) { Text(stringResource(R.string.pc_send)) }
        }
    }, confirmButton = {
        if (on) TextButton({ runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PC_URL))) }; onDismiss() }) { Text(stringResource(R.string.pc_open)) }
        else TextButton({ onDismiss(); closePages(); openTab.value = Tab.ME; openMeArea.value = R.string.me_backup }) { Text(stringResource(R.string.pc_turn_on)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } })
}

private fun sendPc(ctx: android.content.Context) = ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, PC_URL), null))

// ---- Me > Backup: on or off, the page's address and the PIN for locked notes ----

@Composable
fun PcSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val small = MaterialTheme.typography.bodySmall
    var on by remember { mutableStateOf(DriveSync.pc(ctx)) }
    var pin by remember { mutableStateOf(DriveSync.pin(ctx)) }
    var ask by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.pc_title), Modifier.weight(1f))
        Switch(on, { on = it; DriveSync.setPc(ctx, it) })
    }
    Text(stringResource(R.string.pc_note), style = small)
    if (!on) return
    Text(PC_URL, style = small, color = LocalAccentText.current)
    @OptIn(ExperimentalLayoutApi::class)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ sendPc(ctx) }) { Text(stringResource(R.string.pc_send)) }
        OutlinedButton({ ask = true }) { Text(stringResource(if (pin == null) R.string.pc_pin_set else R.string.pc_pin_change)) }
        if (pin != null) TextButton({ pin = null; DriveSync.setPin(ctx, null) }) { Text(stringResource(R.string.pc_pin_remove)) }
    }
    Text(stringResource(if (pin == null) R.string.pc_pin_none else R.string.pc_pin_on), style = small)
    if (ask) {
        var p by remember { mutableStateOf("") }
        AlertDialog({ ask = false }, title = { Text(stringResource(R.string.pc_pin_title)) }, text = {
            OutlinedTextField(p, { v -> p = v.filter { it in '0'..'9' }.take(8) }, singleLine = true, label = { Text(stringResource(R.string.pc_pin_hint)) },
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        }, confirmButton = { TextButton({ ask = false; scope.launch(Dispatchers.Default) { pinHash(p).let { pin = it; DriveSync.setPin(ctx, it) } } }, enabled = p.length >= 4) { Text(stringResource(R.string.save)) } },
            dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.cancel)) } })
    }
}
