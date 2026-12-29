package com.cavylife

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

val notesPage = mutableStateOf(false)
val notePage = mutableStateOf<Long?>(null)

private fun upd(f: (NoteState) -> NoteState) = App.store.update { it.copy(notes = f(it.notes)) }
private fun updNote(id: Long, f: (Note) -> Note) = upd { st -> st.copy(items = st.items.map { if (it.id == id) f(it) else it }) }

/** Makes [n] (its id is given here) and opens it. */
fun openNewNote(n: Note = Note(0)) {
    val now = System.currentTimeMillis()
    val id = newNoteId(App.store.state.value.notes, now)
    upd { putNote(it, n.copy(id = id, at = now)) }
    notesPage.value = true; notePage.value = id
}

fun noteDir(ctx: Context) = File(ctx.filesDir, "notes").apply { mkdirs() }
/** Out of the bin after 30 days, with the photos: once each time the app starts. */
fun purgeNotes(ctx: Context) {
    val (st, files) = purge(App.store.state.value.notes, System.currentTimeMillis())
    if (st === App.store.state.value.notes) return
    upd { purge(it, System.currentTimeMillis()).first }
    for (f in files) File(noteDir(ctx), f).delete()
}
private fun deleteForever(ctx: Context, l: List<Note>) {
    val ids = l.map { it.id }.toSet()
    upd { st -> st.copy(items = st.items.filter { it.id !in ids }) }
    for (n in l) for (f in n.photos) File(noteDir(ctx), f).delete()
}

// ---- Locked notes ----

/** Opened with the fingerprint or PIN; closed again after a minute away from the app. */
val noteUnlocked = mutableStateMapOf<Long, Boolean>()
private var leftAt = 0L
/** The camera or gallery is open for a note: coming back must find it as it was. */
private var picking = false
fun noteLeave() { leftAt = System.currentTimeMillis() }
fun noteBack() { if (!picking && leftAt > 0 && System.currentTimeMillis() - leftAt > 60_000) noteUnlocked.clear(); picking = false }

private const val KEYS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
fun canLock(ctx: Context) = ctx.getSystemService(BiometricManager::class.java)?.canAuthenticate(KEYS) == BiometricManager.BIOMETRIC_SUCCESS

/** Asks for the fingerprint, face or the phone's PIN. With no screen lock on the phone (any more) there is nothing to ask for. */
private fun unlock(ctx: Context, title: String, onOk: () -> Unit) {
    if (!canLock(ctx)) return onOk()
    BiometricPrompt.Builder(ctx).setTitle(title).setAllowedAuthenticators(KEYS).build()
        .authenticate(android.os.CancellationSignal(), ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = onOk()
        })
}
private fun openNote(ctx: Context, n: Note, title: String) {
    if (!n.lock || noteUnlocked[n.id] == true) notePage.value = n.id else unlock(ctx, title) { noteUnlocked[n.id] = true; notePage.value = n.id }
}

// ---- Looks ----

val NOTE_HUES = longArrayOf(0, 0xFFE57373, 0xFFFFB04A, 0xFFF2D34B, 0xFF7DBB74, 0xFF4DB6AC, 0xFF64A8E8, 0xFFA98BE0, 0xFFE88AB0)
/** The colour of a note on [on]: a soft tint, so the text reads in light and dark. */
@Composable
private fun noteTint(i: Int, on: Color) = noteHue(i)?.let { lerp(on, Color(it), 0.3f) } ?: on
/** The full colour of a note's [Note.colour], or null for none. */
fun noteHue(c: Int): Int? = if (c < 0) c else if (c in 1..NOTE_COLOURS) NOTE_HUES[c].toInt() else null
private val RAINBOW = (0..6).map { Color.hsv(it * 60f % 360f, 0.65f, 0.95f) }

/** Any colour: which one, how strong and how bright, with the note's own look above. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColourDialog(start: Int, onDismiss: () -> Unit, onOk: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }; var s by remember { mutableFloatStateOf(hsv[1]) }; var v by remember { mutableFloatStateOf(hsv[2]) }
    val c = Color.hsv(h.coerceIn(0f, 360f), s, v)
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.no_own_colour)) }, confirmButton = { TextButton({ onOk(c.toArgb()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(noteTint(c.toArgb(), MaterialTheme.colorScheme.background)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(c).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    Text(stringResource(R.string.no_note), Modifier.padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(12.dp))
                @Composable fun bar(name: Int, x: Float, max: Float, track: List<Color>, set: (Float) -> Unit) {
                    val label = stringResource(name)
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Slider(x, set, Modifier.semantics { contentDescription = label }, valueRange = 0f..max,
                        track = { Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Brush.horizontalGradient(track))) })
                }
                bar(R.string.no_hue, h, 360f, RAINBOW) { h = it }
                bar(R.string.no_strength, s, 1f, listOf(Color.hsv(h.coerceIn(0f, 360f), 0f, v), Color.hsv(h.coerceIn(0f, 360f), 1f, v))) { s = it }
                bar(R.string.no_bright, v, 1f, listOf(Color.Black, Color.hsv(h.coerceIn(0f, 360f), s, 1f))) { v = it }
            }
        })
}

@Composable
private fun NotePhoto(name: String, modifier: Modifier, sample: Int, scale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, name, sample) { value = withContext(Dispatchers.IO) { runCatching { thumb(File(noteDir(ctx), name), sample) }.getOrNull() } }
    bmp.let { b -> if (b != null) Image(b.asImageBitmap(), stringResource(R.string.no_photo), modifier, contentScale = scale) else Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)) }
}

/** Called once by the app root. */
@Composable
fun NotePages(s: AppState) {
    if (notesPage.value) NotesPage(s)
    val ctx = LocalContext.current
    val title = stringResource(R.string.no_unlock)
    notePage.value?.let { id ->
        val n = s.notes.note(id)
        when {
            n == null -> LaunchedEffect(id) { notePage.value = null }
            // From the widget, or back after a minute: the lock first.
            n.lock && noteUnlocked[id] != true -> LaunchedEffect(id) { notePage.value = null; notesPage.value = true; openNote(ctx, n, title) }
            else -> key(id) { NotePage(s, n) }
        }
    }
}

private fun send(ctx: Context, text: String) { if (text.isNotBlank()) ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }

/** The board: search, pinned and other notes in two columns. Hold a note to pick several (share them as one text, archive, delete). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NotesPage(s: AppState, start: String = "", pickedAtStart: Set<Long> = emptySet()) {
    val ctx = LocalContext.current
    val st = s.notes
    var view by remember { mutableStateOf(start) }
    var q by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(pickedAtStart) }
    var views by remember { mutableStateOf(false) }
    var labels by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    var forever by remember { mutableStateOf<List<Note>?>(null) }
    var gone by remember { mutableStateOf<Pair<Int, NoteState>?>(null) } // archived or binned: can come back
    var skipped by remember { mutableStateOf(false) }
    var pc by remember { mutableStateOf(false) }
    if (pc) PcDialog { pc = false }
    var limit by remember(view, q) { mutableIntStateOf(60) }
    LaunchedEffect(gone) { if (gone != null) { delay(7000); gone = null } }
    LaunchedEffect(skipped) { if (skipped) { delay(5000); skipped = false } }
    if (view.startsWith("#") && view.drop(1) !in st.labels) view = ""
    val all = remember(st, view, q) { board(st, view, q) }
    val sel = all.filter { it.id in picked }
    val unlock = stringResource(R.string.no_unlock)
    @Composable fun viewName(v: String) = when (v) { "" -> stringResource(R.string.no_all); ARCHIVE -> stringResource(R.string.no_archive); BIN -> stringResource(R.string.no_bin); else -> v.drop(1) }
    fun change(msg: Int, f: (Note) -> Note) { val ids = sel.map { it.id }.toSet(); gone = msg to App.store.state.value.notes; upd { x -> x.copy(items = x.items.map { if (it.id in ids) f(it) else it }) }; picked = emptySet() }
    androidx.activity.compose.BackHandler(picked.isNotEmpty()) { picked = emptySet() }
    FullPage(if (sel.isEmpty()) stringResource(R.string.no_title) else "${sel.size}", onClose = { if (picked.isNotEmpty()) picked = emptySet() else notesPage.value = false }, action = {
        @Composable fun act(icon: ImageVector, name: Int, go: () -> Unit) = IconButton(go) { Icon(icon, stringResource(name)) }
        if (sel.isNotEmpty()) {
            if (view == BIN) {
                act(Icons.Rounded.RestoreFromTrash, R.string.no_restore) { change(R.string.no_restored) { it.copy(gone = null) } }
                act(Icons.Rounded.DeleteForever, R.string.no_forever) { forever = sel }
            } else {
                // Locked ones stay out, unless they were opened just now.
                act(Icons.Rounded.Share, R.string.share) { val free = sel.filter { !it.lock || noteUnlocked[it.id] == true }; skipped = free.size < sel.size; send(ctx, notesText(free)); picked = emptySet() }
                act(Icons.Rounded.PushPin, R.string.no_pin) { val on = sel.any { !it.pin }; val ids = sel.map { it.id }.toSet(); upd { x -> x.copy(items = x.items.map { if (it.id in ids) it.copy(pin = on) else it }) }; picked = emptySet() }
                act(Icons.AutoMirrored.Rounded.Label, R.string.no_labels) { labels = true }
                if (view == ARCHIVE) act(Icons.Rounded.Unarchive, R.string.no_unarchive) { change(R.string.no_restored) { it.copy(archived = false) } }
                else act(Icons.Rounded.Archive, R.string.no_to_archive) { change(R.string.no_archived) { it.copy(archived = true, pin = false) } }
                act(Icons.Rounded.Delete, R.string.delete) { bin = true }
            }
        } else {
            if (PC_HERE) act(Icons.Rounded.Computer, R.string.pc_title) { pc = true }
            if (all.isNotEmpty()) TextButton({ picked = all.map { it.id }.toSet() }) { Text(stringResource(R.string.no_pick_all)) }
        }
    }, bottom = {
        gone?.let { (msg, old) ->
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(msg), Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface)
                // Only where the notes were, so anything written meanwhile stays.
                TextButton({ upd { x -> x.copy(items = x.items.map { n -> old.note(n.id)?.let { n.copy(gone = it.gone, archived = it.archived, pin = it.pin) } ?: n }) }; gone = null }) { Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
        if (view != BIN && sel.isEmpty()) Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tag = if (view.startsWith("#")) setOf(view.drop(1)) else emptySet()
            Button({ openNewNote(Note(0, labels = tag)) }, Modifier.weight(1f)) { Icon(Icons.Rounded.Add, null); Text(" " + stringResource(R.string.no_new), maxLines = 1) }
            FilledTonalButton({ openNewNote(Note(0, lines = emptyList(), labels = tag)) }, Modifier.weight(1f)) { Icon(Icons.Rounded.Checklist, null); Text(" " + stringResource(R.string.no_new_list), maxLines = 1) }
        }
    }) {
        Box {
            TextButton({ views = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                Text(viewName(view), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.no_show), tint = MaterialTheme.colorScheme.onSurface)
            }
            DropdownMenu(views, { views = false }) {
                for (v in listOf("") + st.labels.map { "#$it" } + listOf(ARCHIVE, BIN)) {
                    if (v == ARCHIVE) HorizontalDivider()
                    val n = board(st, v).size
                    DropdownMenuItem({ Text(viewName(v) + if (n > 0) " ($n)" else "") }, { views = false; view = v; picked = emptySet() }, trailingIcon = { if (v == view) Icon(Icons.Rounded.Check, null) },
                        leadingIcon = { Icon(when { v.isEmpty() -> Icons.AutoMirrored.Rounded.StickyNote2; v == ARCHIVE -> Icons.Rounded.Archive; v == BIN -> Icons.Rounded.Delete; else -> Icons.AutoMirrored.Rounded.Label }, null) })
                }
            }
        }
        if (view == BIN) {
            Text(stringResource(R.string.no_bin_note, BIN_DAYS), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (all.isNotEmpty()) OutlinedButton({ forever = all }) { Text(stringResource(R.string.no_empty_bin)) }
        }
        if (st.items.isNotEmpty()) OutlinedTextField(q, { q = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.large, placeholder = { Text(stringResource(R.string.no_search)) }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete)) } })
        if (skipped) Text(stringResource(R.string.no_skipped), style = MaterialTheme.typography.labelLarge, color = LocalAccentText.current)
        if (all.isEmpty()) EmptyState(stringResource(when { q.isNotBlank() -> R.string.no_none; view == BIN -> R.string.no_bin_empty; view.isEmpty() -> R.string.no_empty; else -> R.string.no_none }))
        val shown = all.take(limit)
        val (top, rest) = shown.partition { it.pin && view != BIN }
        @Composable fun part(name: Int?, l: List<Note>) {
            if (l.isEmpty()) return
            if (name != null) Text(stringResource(name), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
            // Two columns, each note under the shorter one.
            val cols = listOf(mutableListOf<Note>(), mutableListOf()); val tall = intArrayOf(0, 0)
            for (n in l) { val c = if (tall[0] <= tall[1]) 0 else 1; cols[c] += n; tall[c] += 3 + (if (n.photos.isNotEmpty()) 5 else 0) + n.title.length / 16 + if (n.lock) 1 else minOf(8, n.lines?.size ?: (n.text.length / 22 + n.text.count { it == '\n' })) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in cols) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in c) key(n.id) { NoteCard(n, n.id in picked, { if (picked.isNotEmpty()) picked = if (n.id in picked) picked - n.id else picked + n.id else if (view == BIN) picked = setOf(n.id) else openNote(ctx, n, unlock) }) { picked = picked + n.id } }
                }
            }
        }
        part(R.string.no_pinned, top)
        part(if (top.isEmpty()) null else R.string.no_others, rest)
        if (all.size > limit) TextButton({ limit += 60 }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.sh_more)) }
    }
    if (labels) LabelsDialog(st, sel.map { it.labels }.let { l -> if (l.isEmpty()) emptySet() else l.reduce { a, b -> a intersect b } }, { labels = false; picked = emptySet() }) { name, on ->
        val ids = sel.map { it.id }.toSet(); upd { x -> x.copy(items = x.items.map { if (it.id in ids) it.copy(labels = if (on) it.labels + name else it.labels - name) else it }) } }
    if (bin) BinDialog(sel.size, { bin = false }) { change(R.string.no_binned) { it.copy(gone = System.currentTimeMillis()) } }
    forever?.let { l -> AlertDialog({ forever = null }, title = { Text(stringResource(R.string.no_forever)) }, text = { Text(pluralStringResource(R.plurals.no_forever_q, l.size, l.size)) },
        confirmButton = { TextButton({ deleteForever(ctx, l); forever = null; picked = emptySet() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ forever = null }) { Text(stringResource(R.string.cancel)) } }) }
}

@Composable
private fun BinDialog(n: Int, onDismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(onDismiss, title = { Text(pluralStringResource(R.plurals.no_bin_q, n, n)) }, text = { Text(stringResource(R.string.no_binned)) },
    confirmButton = { TextButton({ onDismiss(); onYes() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(n: Note, picked: Boolean, onClick: () -> Unit, onHold: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val hold = stringResource(R.string.no_pick)
    Column(Modifier.fillMaxWidth().clip(shape).background(noteTint(n.colour, cs.surfaceContainerHighest)).border(if (picked) 3.dp else 1.dp, if (picked) cs.primary else cs.outlineVariant, shape)
        .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = hold).semantics { selected = picked }) {
        if (!n.lock) n.photos.firstOrNull()?.let { NotePhoto(it, Modifier.fillMaxWidth().height(110.dp), 4) }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (n.lock) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, stringResource(R.string.no_locked), Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                Text(" " + n.title.ifBlank { stringResource(R.string.no_locked) }, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            } else {
                if (n.title.isNotBlank()) Text(n.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val lines = n.lines?.filter { it.text.isNotBlank() }
                if (lines == null) { if (n.text.isNotBlank()) Text(n.text.trim(), style = MaterialTheme.typography.bodyMedium, maxLines = 8, overflow = TextOverflow.Ellipsis) }
                else {
                    val left = lines.filter { !it.done }
                    for (l in left.take(7)) Row {
                        Icon(Icons.Rounded.CheckBoxOutlineBlank, null, Modifier.padding(top = 3.dp).size(16.dp), tint = cs.onSurfaceVariant)
                        Text(" " + l.text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (left.size > 7) Text("+ ${left.size - 7}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    (lines.size - left.size).let { if (it > 0) Text(pluralStringResource(R.plurals.no_ticked, it, it), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                }
            }
            if (n.labels.isNotEmpty()) Text(n.labels.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Ticks labels on and off; a new one is made here, and one can be deleted (the notes stay). */
@Composable
private fun LabelsDialog(st: NoteState, on: Set<String>, onDismiss: () -> Unit, onSet: (String, Boolean) -> Unit) {
    var new by remember { mutableStateOf("") }
    var del by remember { mutableStateOf<String?>(null) }
    fun add() {
        val n = new.trim().take(30).ifEmpty { return }
        val known = App.store.state.value.notes.labels.firstOrNull { norm(it) == norm(n) }
        if (known == null) upd { it.copy(labels = it.labels + n) }
        onSet(known ?: n, true); new = ""
    }
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.no_labels)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            OutlinedTextField(new, { new = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.no_new_label)) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
                trailingIcon = { if (new.isNotBlank()) IconButton(::add) { Icon(Icons.Rounded.Add, stringResource(R.string.fd_add)) } })
            for (l in st.labels) Row(Modifier.fillMaxWidth().clickable { onSet(l, l !in on) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(l in on, { onSet(l, it) }); Text(l, Modifier.weight(1f))
                IconButton({ del = l }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }, confirmButton = { TextButton({ add(); onDismiss() }) { Text(stringResource(R.string.done)) } })
    del?.let { l -> AlertDialog({ del = null }, title = { Text(l) }, text = { Text(stringResource(R.string.no_del_label)) },
        confirmButton = { TextButton({ upd { x -> x.copy(labels = x.labels - l, items = x.items.map { if (l in it.labels) it.copy(labels = it.labels - l) else it }) }; del = null }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ del = null }) { Text(stringResource(R.string.cancel)) } }) }
}

/** A line being written; [key] keeps its place on screen while the others move. */
private data class Row1(val key: Long, val line: NoteLine)

/** One note, saved as you write; left empty, it goes away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotePage(s: AppState, n: Note) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var title by remember { mutableStateOf(n.title) }
    var text by remember { mutableStateOf(n.text) }
    var next by remember { mutableLongStateOf(1000L) }
    fun rows(l: List<NoteLine>) = l.map { Row1(next++, it) }
    var lines by remember { mutableStateOf(n.lines?.let { rows(it.ifEmpty { listOf(NoteLine("")) }) }) }
    var focus by remember { mutableStateOf(if (n.empty()) (lines?.firstOrNull()?.key ?: -1L) else null) }
    var menu by remember { mutableStateOf(false) }
    var labels by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    var lockInfo by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<String?>(null) }
    fun now() = n.copy(title = title.trim(), text = if (lines == null) text else "", lines = lines?.map { it.line }?.filter { it.text.isNotBlank() })
    // Only what was written here is saved: a change that came from the PC meanwhile shows, and is not written over.
    var was by remember { mutableStateOf(n) }
    fun same(a: Note, b: Note) = a.title == b.title && a.text == b.text && a.lines == b.lines
    fun save() { val x = now(); if (!same(x, was)) { was = x; updNote(n.id) { it.copy(title = x.title, text = x.text, lines = x.lines, at = System.currentTimeMillis()) } } }
    LaunchedEffect(n.title, n.text, n.lines) { if (!same(n, was)) { if (same(now(), was)) { title = n.title; text = n.text; lines = n.lines?.let { rows(it.ifEmpty { listOf(NoteLine("")) }) } }; was = n } }
    LaunchedEffect(title, text, lines) { delay(500); save() }
    val last by rememberUpdatedState { save(); val x = App.store.state.value.notes.note(n.id); if (x != null && x.empty()) upd { st -> st.copy(items = st.items.filter { it.id != n.id }) } }
    DisposableEffect(Unit) { onDispose { if (!picking) last() } }
    val close = { notePage.value = null }
    fun addPhoto(uri: Uri) = scope.launch { withContext(Dispatchers.IO) { runCatching { "${System.currentTimeMillis()}.jpg".also { savePhoto(ctx, uri, File(noteDir(ctx), it)) } } }.getOrNull()?.let { f -> updNote(n.id) { it.copy(photos = it.photos + f, at = System.currentTimeMillis()) } } }
    val shot = remember { File(ctx.cacheDir, "camera/note.jpg").apply { parentFile?.mkdirs() } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> picking = false; if (ok) addPhoto(Uri.fromFile(shot)).invokeOnCompletion { shot.delete() } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { l -> picking = false; scope.launch { for (u in l) addPhoto(u).join() } }
    var mixing by remember { mutableStateOf(false) }
    if (mixing) ColourDialog(noteHue(n.colour) ?: NOTE_HUES[6].toInt(), { mixing = false }) { c -> updNote(n.id) { it.copy(colour = c) }; mixing = false }
    FullPage(stringResource(R.string.no_note), onClose = close, secure = n.lock, tint = if (n.colour == 0) null else noteTint(n.colour, cs.background), action = {
        IconButton({ updNote(n.id) { it.copy(pin = !it.pin, archived = false) } }) { Icon(if (n.pin) Icons.Rounded.PushPin else Icons.Outlined.PushPin, stringResource(if (n.pin) R.string.no_unpin else R.string.no_pin), tint = if (n.pin) cs.primary else cs.onSurfaceVariant) }
        IconButton({ save(); send(ctx, noteText(now())) }) { Icon(Icons.Rounded.Share, stringResource(R.string.share)) }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.sh_menu)) }
            DropdownMenu(menu, { menu = false }) {
                @Composable fun item(name: Int, icon: ImageVector, go: () -> Unit) = DropdownMenuItem({ Text(stringResource(name)) }, { menu = false; go() }, leadingIcon = { Icon(icon, null) })
                item(if (lines == null) R.string.no_as_list else R.string.no_as_text, if (lines == null) Icons.Rounded.Checklist else Icons.AutoMirrored.Rounded.Notes) {
                    val l = lines
                    if (l == null) { lines = rows(toLines(text).ifEmpty { listOf(NoteLine("")) }); text = "" } else { text = toText(l.map { it.line }); lines = null }
                }
                if (s.has(Module.TASKS)) item(R.string.no_to_tasks, Icons.Rounded.TaskAlt) { save(); val x = now(); App.store.update { it.copy(tasks = noteToTasks(it.tasks, x, System.currentTimeMillis())) }; close(); notesPage.value = false; tasksPage.value = true }
                item(if (n.lock) R.string.no_lock_off else R.string.no_lock, if (n.lock) Icons.Rounded.LockOpen else Icons.Rounded.Lock) {
                    if (n.lock) updNote(n.id) { it.copy(lock = false) } else { if (canLock(ctx)) { noteUnlocked[n.id] = true; updNote(n.id) { it.copy(lock = true) } }; lockInfo = true }
                }
                item(if (n.archived) R.string.no_unarchive else R.string.no_to_archive, if (n.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive) { updNote(n.id) { it.copy(archived = !it.archived, pin = false) }; close() }
                item(R.string.no_to_bin, Icons.Rounded.Delete) { bin = true }
            }
        }
    }, bottom = {
        val small = MaterialTheme.typography.labelMedium // all three on one line; long label names are cut short
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssistChip({ picking = true; runCatching { camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shot)) }.onFailure { picking = false } }, { Text(stringResource(R.string.take_photo), style = small, maxLines = 1) }, leadingIcon = { Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(18.dp)) })
            AssistChip({ picking = true; gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, { Text(stringResource(R.string.pick_photo), style = small, maxLines = 1) }, leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)) })
            AssistChip({ labels = true }, { Text(if (n.labels.isEmpty()) stringResource(R.string.no_labels) else n.labels.joinToString(" · "), style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }, Modifier.weight(1f, fill = false), leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null, Modifier.size(18.dp)) })
        }
        // Always one line: the circles share the width. The last one is any other colour.
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            val names = stringArrayResource(R.array.no_colours) + stringResource(R.string.no_own_colour)
            for (i in 0..NOTE_COLOURS + 1) {
                val own = i > NOTE_COLOURS
                val on = if (own) n.colour < 0 else n.colour == i
                val fill = if (i == 0) SolidColor(cs.surfaceContainerHighest) else if (!own) SolidColor(Color(NOTE_HUES[i])) else if (on) SolidColor(Color(n.colour)) else Brush.sweepGradient(RAINBOW)
                Box(Modifier.weight(1f).height(48.dp).clip(CircleShape).clickable { if (own) mixing = true else updNote(n.id) { it.copy(colour = i) } }.semantics { contentDescription = names[i]; selected = on }, Alignment.Center) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(fill).border(if (on) 3.dp else 1.dp, if (on) cs.onSurface else cs.outline, CircleShape))
                }
            }
        }
    }) {
        @Composable fun field(v: String, hint: Int, style: androidx.compose.ui.text.TextStyle, key: Long, single: Boolean = false, onEnter: (() -> Unit)? = null, onChange: (String) -> Unit, modifier: Modifier = Modifier, done: Boolean = false) {
            val ask = remember { FocusRequester() }
            LaunchedEffect(focus) { if (focus == key) { delay(80); runCatching { ask.requestFocus() }; focus = null } }
            BasicTextField(v, onChange, modifier.focusRequester(ask), textStyle = style.copy(color = if (done) cs.onSurfaceVariant else cs.onSurface, textDecoration = if (done) TextDecoration.LineThrough else null), cursorBrush = SolidColor(cs.primary), singleLine = single,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (onEnter != null) ImeAction.Next else ImeAction.Default), keyboardActions = if (onEnter != null) KeyboardActions { onEnter() } else KeyboardActions.Default,
                decorationBox = { inner -> Box { if (v.isEmpty()) Text(stringResource(hint), style = style, color = cs.onSurfaceVariant); inner() } })
        }
        field(title, R.string.no_name, MaterialTheme.typography.titleLarge, -2, onChange = { title = it.replace("\n", " ").take(200) }, modifier = Modifier.fillMaxWidth())
        val l = lines
        if (l == null) field(text, R.string.no_text, MaterialTheme.typography.bodyLarge, -1, onChange = { text = it.take(20_000) }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp))
        else {
            fun set(k: Long, f: (NoteLine) -> NoteLine) { lines = lines?.map { if (it.key == k) it.copy(line = f(it.line)) else it } }
            fun after(k: Long?, new: List<NoteLine>) { val r = rows(new); val x = lines.orEmpty(); val i = if (k == null) x.size else x.indexOfFirst { it.key == k } + 1; lines = x.take(i) + r + x.drop(i); focus = r.last().key }
            @Composable fun line(r: Row1, drag: Modifier?) = Row(verticalAlignment = Alignment.CenterVertically) {
                if (drag != null) Icon(Icons.Rounded.DragIndicator, stringResource(R.string.no_move), drag.size(28.dp).padding(2.dp), tint = cs.outline)
                Checkbox(r.line.done, { v -> set(r.key) { it.copy(done = v) }; buzz() })
                field(r.line.text, R.string.no_item, MaterialTheme.typography.bodyLarge, r.key, onEnter = { after(r.key, listOf(NoteLine(""))) }, modifier = Modifier.weight(1f), done = r.line.done, onChange = { t ->
                    // Several lines pasted at once are several items.
                    val p = t.split("\n"); set(r.key) { it.copy(text = p[0].take(500)) }; if (p.size > 1) after(r.key, p.drop(1).map { NoteLine(it.trim().take(500)) }) })
                IconButton({ lines = lines?.filter { it.key != r.key } }) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), Modifier.size(20.dp), tint = cs.onSurfaceVariant) }
            }
            val (done, open) = l.partition { it.line.done }
            DragColumn(open.map { it.key }, true, { o -> val by = open.associateBy { it.key }; lines = o.mapNotNull { by[it] } + done }) { k, m -> open.firstOrNull { it.key == k }?.let { line(it, m) } }
            TextButton({ after(open.lastOrNull()?.key, listOf(NoteLine(""))) }) { Icon(Icons.Rounded.Add, null); Text(" " + stringResource(R.string.no_add_item)) }
            if (done.isNotEmpty()) { Text(pluralStringResource(R.plurals.no_ticked, done.size, done.size), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current); for (r in done) key(r.key) { line(r, null) } }
        }
        if (n.photos.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { for (p in n.photos) NotePhoto(p, Modifier.size(104.dp).clip(RoundedCornerShape(12.dp)).clickable { photo = p }, 4) }
    }
    if (labels) LabelsDialog(s.notes, n.labels, { labels = false }) { name, on -> updNote(n.id) { it.copy(labels = if (on) it.labels + name else it.labels - name) } }
    if (bin) BinDialog(1, { bin = false }) { updNote(n.id) { it.copy(gone = System.currentTimeMillis()) }; close() }
    if (lockInfo) AlertDialog({ lockInfo = false }, title = { Text(stringResource(R.string.no_lock)) }, text = { Text(stringResource(if (n.lock) R.string.no_lock_on else R.string.no_lock_none)) }, confirmButton = { TextButton({ lockInfo = false }) { Text(stringResource(R.string.ok)) } })
    photo?.let { p -> var sure by remember(p) { mutableStateOf(false) }; AlertDialog({ photo = null }, properties = androidx.compose.ui.window.DialogProperties(securePolicy = if (n.lock) androidx.compose.ui.window.SecureFlagPolicy.SecureOn else androidx.compose.ui.window.SecureFlagPolicy.Inherit),
        text = { if (sure) Text(stringResource(R.string.no_photo_q)) else NotePhoto(p, Modifier.fillMaxWidth().heightIn(min = 200.dp).clip(RoundedCornerShape(12.dp)), 1, ContentScale.Fit) },
        confirmButton = { TextButton({ photo = null }) { Text(stringResource(if (sure) R.string.cancel else R.string.ok)) } },
        dismissButton = { TextButton({ if (!sure) { sure = true; return@TextButton }; updNote(n.id) { it.copy(photos = it.photos - p) }; File(noteDir(ctx), p).delete(); photo = null }) { Text(stringResource(R.string.delete), color = cs.error) } }) }
}
