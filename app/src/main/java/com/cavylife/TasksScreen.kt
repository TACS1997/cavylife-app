package com.cavylife

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

val tasksPage = mutableStateOf(false)
val taskPage = mutableStateOf<Long?>(null)

private fun upd(f: (TaskState) -> TaskState) = App.store.update { it.copy(tasks = stamped(it.tasks, f(it.tasks), System.currentTimeMillis())) }
private fun updTask(id: Long, f: (Task) -> Task) = upd { st -> st.copy(items = st.items.map { if (it.id == id) f(it) else it }) }
/** Makes a list and gives its id. */
fun newList(name: String): Long {
    val id = maxOf(System.currentTimeMillis(), App.store.state.value.tasks.lists.maxOf { it.id } + 1)
    upd { it.copy(lists = it.lists + TaskList(id, name.trim().take(40))) }
    return id
}
fun tickTask(id: Long) = upd { tick(it, id, System.currentTimeMillis(), ZoneId.systemDefault()) }

fun viewName(ctx: Context, st: TaskState, view: Long): String = when (view) {
    STARRED -> ctx.getString(R.string.tk_starred); TODAY -> ctx.getString(R.string.today); RECENT -> ctx.getString(R.string.tk_recent)
    else -> st.target(view).name.ifEmpty { ctx.getString(R.string.tk_mine) }
}

/** "Today 10:00", "Tomorrow", "Fri 2 Jan", "2 Aug 2027" further away: empty without a date. */
fun dayText(ctx: Context, t: Task, today: LocalDate): String {
    val d = t.day ?: return ""
    val l = ctx.resources.configuration.locales[0]
    val name = when (d) {
        today -> ctx.getString(R.string.today); today.plusDays(1) -> ctx.getString(R.string.tk_tomorrow); today.minusDays(1) -> ctx.getString(R.string.yesterday)
        else -> DateTimeFormatter.ofPattern(if (kotlin.math.abs(d.toEpochDay() - today.toEpochDay()) < 180) "EEE d MMM" else "d MMM yyyy", l).format(d)
    }
    return name + (t.min?.let { " %02d:%02d".format(it / 60, it % 60) } ?: "")
}

private fun send(ctx: Context, text: String) = ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))

/** The new-event screen of Google Calendar (or another calendar), filled in: nothing is saved until you do it there. */
private fun toCalendar(ctx: Context, t: Task): Boolean {
    val day = t.day ?: return false
    val zone = ZoneId.systemDefault()
    val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, t.name).putExtra(CalendarContract.Events.DESCRIPTION, t.note)
    if (t.min != null) dayAt(day, t.min, zone).let { i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it + 30 * 60_000) }
    // All-day events are given in UTC.
    else day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli().let { i.putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it + 86_400_000) }
    when (t.rep.firstOrNull()) { 'd' -> "DAILY"; 'b' -> "WEEKLY;BYDAY=MO,TU,WE,TH,FR"; 'w' -> "WEEKLY"; 'm' -> "MONTHLY"; 'y' -> "YEARLY"; else -> null }?.let { i.putExtra(CalendarContract.Events.RRULE, "FREQ=$it") }
    return runCatching { ctx.startActivity(Intent(i).setPackage("com.google.android.calendar")) }.recoverCatching { ctx.startActivity(i) }.isSuccess
}

/** The time now, renewed when a crossed-out task has to leave. */
@Composable
private fun tickNow(st: TaskState): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(st.items) {
        while (true) {
            now = System.currentTimeMillis()
            delay((st.items.mapNotNull { it.done }.filter { it > now - TICK_MS }.minOrNull() ?: break) + TICK_MS - now + 50)
        }
    }
    return now
}

/** Everything of the tasks that opens over the screen: called once by the app root. */
@Composable
fun TaskPages(s: AppState) {
    if (tasksPage.value) TasksPage(s)
    taskPage.value?.let { id -> val t = s.tasks.task(id); if (t != null) key(id) { TaskPage(s, t) } else LaunchedEffect(id) { taskPage.value = null } }
}

/**
 * The box to type a task in. A date in the text ("tomorrow at 10") shows below, and can be left out. Stays open for the next one.
 * [parent]: adds subtasks. [focus]: opens the keyboard.
 */
@Composable
fun TaskBox(st: TaskState, view: Long, parent: Task? = null, focus: Boolean = false, typed: String = "") {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    var q by remember { mutableStateOf(typed) }
    var plain by remember { mutableStateOf(false) } // the date was not meant as one
    var noVoice by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)
    val t = remember(q, plain, today) { if (plain) TypedTask(q.trim()) else typedTask(q, now, zone) }
    fun add() {
        if (t.name.isBlank()) return
        val x = Task(0, parent?.list ?: st.target(view).id, t.name, day = t.day ?: if (view == TODAY && parent == null) today else null, min = t.min, star = view == STARRED && parent == null, parent = parent?.id)
        upd { addTask(it, x, System.currentTimeMillis()) }
        q = ""; plain = false; buzz()
    }
    val speak = rememberVoice({ noVoice = true }) { q = it.take(200); plain = false }
    val ask = remember { androidx.compose.ui.focus.FocusRequester() }
    if (focus) LaunchedEffect(Unit) { delay(150); runCatching { ask.requestFocus() } }
    val cs = MaterialTheme.colorScheme
    Column {
        OutlinedTextField(q, { q = it.take(200); if (it.isBlank()) plain = false }, Modifier.fillMaxWidth().focusRequester(ask), singleLine = true, shape = MaterialTheme.shapes.large,
            placeholder = { Text(stringResource(if (parent == null) R.string.tk_box else R.string.tk_box_sub), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Add, null, tint = LocalAccentText.current) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = cs.primary, unfocusedContainerColor = cs.surfaceContainerHighest, focusedContainerColor = cs.surfaceContainerHighest),
            trailingIcon = {
                if (q.isNotBlank()) Button(::add, Modifier.padding(end = 6.dp)) { Text(stringResource(R.string.fd_add)) }
                else IconButton(speak) { Icon(Icons.Rounded.Mic, stringResource(R.string.sh_voice)) }
            })
        if (t.day != null) InputChip(true, { plain = true }, { Text(dayText(ctx, Task(0, 0, "", day = t.day, min = t.min), today)) },
            leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, stringResource(R.string.tk_no_date), Modifier.size(18.dp)) })
        if (noVoice) Text(stringResource(R.string.sh_no_voice), style = MaterialTheme.typography.bodySmall)
    }
}

/** Rows to put in your own order: hold one and drag it. The [row] puts the given modifier on itself. */
@Composable
internal fun DragColumn(ids: List<Long>, enabled: Boolean, onOrder: (List<Long>) -> Unit, row: @Composable (Long, Modifier) -> Unit) {
    val order = remember(ids) { mutableStateListOf(*ids.toTypedArray()) }
    var held by remember { mutableStateOf<Long?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    var top by remember { mutableFloatStateOf(0f) }
    val tall = remember { mutableMapOf<Long, Int>() }
    val haptic = LocalHapticFeedback.current
    val bring = remember { BringIntoViewRequester() }
    val band = with(LocalDensity.current) { 72.dp.toPx() }
    val up = stringResource(R.string.tk_up); val down = stringResource(R.string.tk_down)
    fun place() {
        val id = held ?: return
        while (true) {
            val i = order.indexOf(id)
            val step = if (dy > 0) 1 else -1
            val h = tall[order.getOrNull(i + step) ?: return] ?: return
            if (kotlin.math.abs(dy) <= h / 2f) return
            order.add(i + step, order.removeAt(i)); dy -= step * h
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    // Near an edge the page scrolls under the finger.
    LaunchedEffect(held) { while (held != null) { withFrameNanos { }; bring.bringIntoView(Rect(0f, dy - band, 1f, dy + (tall[held] ?: 0) + band)); place() } }
    Column(Modifier.onGloballyPositioned { val y = it.positionInWindow().y; if (held != null) dy += top - y; top = y }) {
        for (id in order) key(id) {
            Box(Modifier.fillMaxWidth().onSizeChanged { tall[id] = it.height }.zIndex(if (id == held) 1f else 0f).then(if (id == held) Modifier.bringIntoViewRequester(bring) else Modifier)
                .graphicsLayer { if (id == held) { translationY = dy; shadowElevation = 12.dp.toPx() } }) {
                row(id, if (!enabled || ids.size < 2) Modifier else Modifier.pointerInput(id, ids) {
                    detectDragGesturesAfterLongPress(onDragStart = { held = id; dy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onDragEnd = { held = null; if (order.toList() != ids) onOrder(order.toList()) }, onDragCancel = { held = null }) { c, d -> c.consume(); dy += d.y; place() }
                }.semantics {
                    fun move(by: Int): Boolean { val i = ids.indexOf(id); if (i + by !in ids.indices) return false; onOrder(ids.toMutableList().apply { add(i + by, removeAt(i)) }); return true }
                    customActions = listOf(CustomAccessibilityAction(up) { move(-1) }, CustomAccessibilityAction(down) { move(1) })
                })
            }
        }
    }
}

@Composable
private fun TaskRow(t: Task, st: TaskState, today: LocalDate, modifier: Modifier = Modifier, list: Boolean = false) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val done = t.done != null
    val late = late(t, today)
    Column(Modifier.fillMaxWidth().clickable { taskPage.value = t.id }.then(modifier)) {
        Row(Modifier.padding(start = if (t.parent != null) 32.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ tickTask(t.id); buzz() }) { Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, stringResource(if (done) R.string.tk_untick else R.string.tk_tick), tint = if (done) cs.primary else cs.onSurfaceVariant) }
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(t.name, textDecoration = if (done) TextDecoration.LineThrough else null, color = if (done) cs.onSurfaceVariant else cs.onSurface)
                if (t.note.isNotBlank()) Text(t.note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val more = listOfNotNull(dayText(ctx, t, today).ifEmpty { null }?.let { if (t.rep.isNotEmpty()) "$it ↻" else it }, if (list) viewName(ctx, st, t.list) else null).joinToString(" · ")
                if (more.isNotEmpty()) Text(more, style = MaterialTheme.typography.labelMedium, color = if (late) cs.error else cs.onSurfaceVariant)
            }
            if (t.parent == null) IconButton({ updTask(t.id) { it.copy(star = !it.star) } }) { Icon(if (t.star) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.tk_star), tint = if (t.star) cs.primary else cs.onSurfaceVariant) }
        }
        if (late && t.parent == null) Row(Modifier.padding(start = 48.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((name, d) in listOf(R.string.today to today, R.string.tk_tomorrow to today.plusDays(1))) AssistChip({ updTask(t.id) { it.copy(day = d, snooze = null) } }, { Text(stringResource(name)) })
        }
    }
}

/** Home card: today and late, starred, then the list last used; ticked right there. */
@Composable
fun TasksCard(s: AppState) {
    val st = s.tasks
    val now = tickNow(st)
    val today = LocalDate.now()
    val left = st.items.count { it.parent == null && it.done == null }
    val title = stringResource(R.string.tk_title)
    val count = if (left == 0) stringResource(R.string.tk_none_short) else pluralStringResource(R.plurals.tk_left, left, left)
    val open = { tasksPage.value = true }
    if (LocalHalf.current) {
        HalfCard(Icons.Rounded.Checklist, title, count, first(st, now, today, 1).firstOrNull { it.done == null }?.name, onClick = open) {
            Button(open, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.fd_add)) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = open)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CardHeader(Icons.Rounded.Checklist, title, action = { Text(count, style = MaterialTheme.typography.labelLarge) })
            for (t in first(st, now, today, 4)) TaskRow(t, st, today)
            TextButton(open) { Icon(Icons.Rounded.Add, null); Text(" " + stringResource(R.string.tk_box)) }
        }
    }
}

/** The lists: which one is on top, a box to type in, the tasks (hold to move, swipe right to edit, left to delete) and what is completed. */
@Composable
fun TasksPage(s: AppState, typed: String = "", showDone: Boolean = false) {
    val ctx = LocalContext.current
    val st = s.tasks
    val view = if (st.at < 0) st.at else st.target().id
    val now = tickNow(st)
    val today = LocalDate.now()
    val list = open(st, view, now, today)
    val done = completed(st, view, now)
    var menu by remember { mutableStateOf(false) }
    var lists by remember { mutableStateOf(false) }
    var pc by remember { mutableStateOf(false) }
    if (pc) PcDialog { pc = false }
    var newList by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var delList by remember { mutableStateOf(false) }
    var delDone by remember { mutableStateOf(false) }
    var doneOpen by remember(view) { mutableStateOf(showDone) }
    var gone by remember { mutableStateOf<Pair<Task, TaskState>?>(null) } // just deleted: can come back
    LaunchedEffect(gone) { if (gone != null) { delay(7000); gone = null } }
    fun off(t: Task) { gone = t to App.store.state.value.tasks; upd { deleteTasks(it, setOf(t.id)) } }
    fun text(v: Long) = taskText(viewName(ctx, st, v), open(st, v, now, today), st) { dayText(ctx, it, today) }
    @Composable fun row(t: Task, m: Modifier = Modifier, named: Boolean = view < 0) = SwipeRow({ taskPage.value = t.id }, { off(t) }) { TaskRow(t, st, today, m, list = named) }
    FullPage(stringResource(R.string.tk_title), onClose = { tasksPage.value = false }, action = {
        Box {
            IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.sh_menu)) }
            DropdownMenu(menu, { menu = false }) {
                @Composable fun item(name: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, go: () -> Unit) = DropdownMenuItem({ Text(stringResource(name)) }, { menu = false; go() }, leadingIcon = { Icon(icon, null) })
                if (list.any { it.done == null }) item(R.string.share, Icons.Rounded.Share) { send(ctx, text(view)) }
                if (st.lists.size > 1 && st.items.any { it.done == null }) item(R.string.tk_share_all, Icons.Rounded.Share) { send(ctx, st.lists.filter { l -> open(st, l.id, now, today).any { it.done == null } }.joinToString("\n\n") { text(it.id) }) }
                if (canPinTasks(ctx)) item(R.string.tk_pin, Icons.Rounded.Widgets) { pinTasks(ctx, view) }
                item(R.string.pc_title, Icons.Rounded.Computer) { pc = true }
                item(R.string.tk_new_list, Icons.Rounded.Add) { newList = true }
                if (view > 0) item(R.string.tk_rename, Icons.Rounded.Edit) { rename = true }
                if (done.isNotEmpty() && view > 0) item(R.string.tk_delete_done, Icons.Rounded.DoneAll) { delDone = true }
                if (view > 0 && (st.lists.size > 1 || st.items.isNotEmpty())) item(R.string.tk_delete_list, Icons.Rounded.Delete) { delList = true }
            }
        }
    }, bottom = {
        gone?.let { (t, old) ->
            Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.inverseSurface).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tk_deleted, t.name), Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton({ upd { restore(it, old, setOf(t.id)) }; gone = null }) { Text(stringResource(R.string.undo), color = MaterialTheme.colorScheme.inversePrimary) }
            }
        }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                TextButton({ lists = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text(viewName(ctx, st, view), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ArrowDropDown, stringResource(R.string.tk_list), tint = MaterialTheme.colorScheme.onSurface)
                }
                DropdownMenu(lists, { lists = false }) {
                    ViewItems(st, view, now, today) { v -> lists = false; upd { it.copy(at = v) } }
                    HorizontalDivider()
                    DropdownMenuItem({ Text(stringResource(R.string.tk_new_list)) }, { lists = false; newList = true }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
                }
            }
            list.count { it.done == null }.let { if (it > 0) Text(pluralStringResource(R.plurals.tk_left, it, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        TaskBox(st, view, typed = typed)
        if (list.isEmpty()) EmptyState(stringResource(if (done.isEmpty()) R.string.tk_empty else R.string.tk_all_done))
        else ListCard {
            DragColumn(list.map { it.id }, enabled = view > 0, { o -> upd { reorder(it, o) } }) { id, m ->
                val t = list.firstOrNull { it.id == id }
                if (t != null) Column {
                    row(t, m)
                    val subs = st.subs(id).filter { it.done == null || t.done != null || it.done > now - TICK_MS }
                    if (subs.isNotEmpty()) DragColumn(subs.map { it.id }, true, { o -> upd { reorder(it, o) } }) { x, n -> subs.firstOrNull { it.id == x }?.let { row(it, n) } }
                    if (t !== list.last()) HorizontalDivider()
                }
            }
        }
        if (done.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clickable { doneOpen = !doneOpen }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tk_completed, done.size), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(if (doneOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, stringResource(if (doneOpen) R.string.show_less else R.string.sh_more))
            }
            // shortcut: the last 200 only (a plain column), a lazy list if someone needs older ones.
            // Starred, today and recent mix every list: here each list has its own part.
            if (doneOpen) for ((l, ts) in done.take(200).groupBy { it.list }.toList().sortedBy { (l, _) -> st.lists.indexOfFirst { it.id == l } }) {
                if (view < 0) Text("${viewName(ctx, st, l)} (${done.count { it.list == l }})", Modifier.padding(start = 4.dp, top = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ListCard { ts.forEachIndexed { i, t -> if (i > 0) HorizontalDivider(); key(t.id) { row(t, named = false) } } }
            }
        }
    }
    if (newList) NameDialog(stringResource(R.string.tk_new_list), "", { newList = false }) { n -> val id = newList(n); upd { it.copy(at = id) }; newList = false }
    if (rename) NameDialog(stringResource(R.string.tk_rename), viewName(ctx, st, view), { rename = false }) { n -> upd { it.copy(lists = it.lists.map { l -> if (l.id == view) l.copy(name = n.take(40)) else l }) }; rename = false }
    @Composable fun sure(title: Int, text: Int, close: () -> Unit, go: () -> Unit) = AlertDialog(close, title = { Text(stringResource(title)) }, text = { Text(stringResource(text)) },
        confirmButton = { TextButton({ go(); close() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
    if (delList) sure(R.string.tk_delete_list, R.string.tk_delete_list_q, { delList = false }) { upd { deleteList(it, view) } }
    if (delDone) sure(R.string.tk_delete_done, if (s.serious()) R.string.tk_delete_done_q_plain else R.string.tk_delete_done_q, { delDone = false }) { upd { deleteTasks(it, done.map { t -> t.id }.toSet()) } }
}

/** Starred, today, last changed and every list, with how many are left in each. */
@Composable
fun ViewItems(st: TaskState, view: Long?, now: Long, today: LocalDate, onPick: (Long) -> Unit) {
    val ctx = LocalContext.current
    for (v in listOf(STARRED, TODAY, RECENT) + st.lists.map { it.id }) {
        val n = open(st, v, now, today).count { it.done == null }
        DropdownMenuItem({ Text(viewName(ctx, st, v) + if (n > 0) " ($n)" else "", maxLines = 1, overflow = TextOverflow.Ellipsis) }, { onPick(v) },
            leadingIcon = { Icon(when (v) { STARRED -> Icons.Rounded.Star; TODAY -> Icons.Rounded.Today; RECENT -> Icons.Rounded.History; else -> Icons.Rounded.Checklist }, null) }, trailingIcon = { if (v == view) Icon(Icons.Rounded.Check, null) })
    }
}

/** One task: everything about it, saved as you change it. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskPage(s: AppState, t: Task) {
    val ctx = LocalContext.current
    val st = s.tasks
    val today = LocalDate.now()
    var field by remember { mutableStateOf(TextFieldValue(t.name, TextRange(t.name.length))) }
    val name = field.text
    var note by remember { mutableStateOf(t.note) }
    var date by remember { mutableStateOf(false) }
    var time by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    var noCal by remember { mutableStateOf(false) }
    // Only what was written here is saved: a change that came from the PC meanwhile shows, and is not written over.
    var was by remember { mutableStateOf(t.name to t.note) }
    fun save() { val x = field.text.trim() to note; if (x.first.isNotEmpty() && x != was) { was = x; updTask(t.id) { it.copy(name = x.first, note = x.second) } } }
    LaunchedEffect(t.name, t.note) { val x = t.name to t.note; if (x != was) { if (field.text.trim() to note == was) { field = TextFieldValue(t.name, TextRange(t.name.length)); note = t.note }; was = x } }
    LaunchedEffect(name, note) { delay(500); save() }
    val last by rememberUpdatedState(::save)
    DisposableEffect(Unit) { onDispose { last() } } // also when closed right after typing
    // Opens ready to go on writing, at the end of the name.
    val ask = remember { androidx.compose.ui.focus.FocusRequester() }
    if (t.done == null) LaunchedEffect(Unit) { delay(150); runCatching { ask.requestFocus() } }
    val close = { taskPage.value = t.parent?.takeIf { st.task(it) != null } }
    FullPage(stringResource(if (t.parent == null) R.string.tk_name else R.string.tk_box_sub).let { if (t.parent == null) it else st.task(t.parent)?.name ?: it }, onClose = close, action = {
        if (t.parent == null) IconButton({ updTask(t.id) { it.copy(star = !it.star) } }) { Icon(if (t.star) Icons.Rounded.Star else Icons.Rounded.StarBorder, stringResource(R.string.tk_star), tint = if (t.star) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton({ del = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
    }, bottom = {
        Button({ save(); tickTask(t.id); buzz(); if (t.done == null) close() }, Modifier.fillMaxWidth().padding(16.dp)) { Icon(if (t.done == null) Icons.Rounded.Check else Icons.Rounded.Replay, null); Text(" " + stringResource(if (t.done == null) R.string.tk_finish else R.string.tk_reopen)) }
    }) {
        OutlinedTextField(field, { field = it.copy(text = it.text.take(200)) }, Modifier.fillMaxWidth().focusRequester(ask), label = { Text(stringResource(R.string.tk_name)) }, isError = name.isBlank(), textStyle = MaterialTheme.typography.titleMedium,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        OutlinedTextField(note, { note = it.take(4000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.tk_note)) }, minLines = 2, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
        if (t.parent == null && st.lists.size > 1) DropField(stringResource(R.string.tk_list), st.lists.map { "${it.id}" }, "${t.list}", { viewName(ctx, st, it.toLong()) }) { v -> upd { moveTask(it, t.id, v.toLong()) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            @Composable fun pick(text: String?, add: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, open: () -> Unit, clear: () -> Unit) = InputChip(text != null, open, { Text(text ?: stringResource(add)) }, leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                trailingIcon = if (text == null) null else ({ IconButton(clear, Modifier.size(24.dp)) { Icon(Icons.Rounded.Close, stringResource(R.string.delete), Modifier.size(18.dp)) } }))
            pick(t.day?.let { dayText(ctx, t.copy(min = null), today) }, R.string.tk_add_date, Icons.Rounded.Event, { date = true }) { updTask(t.id) { it.copy(day = null, min = null, rep = "", snooze = null) } }
            pick(t.min?.let { "%02d:%02d".format(it / 60, it % 60) }, R.string.tk_add_time, Icons.Rounded.Schedule, { time = true }) { updTask(t.id) { it.copy(min = null, snooze = null) } }
        }
        if (t.day != null && t.min == null) Text(stringResource(R.string.tk_time_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (t.day != null && t.done == null) {
            val names = mapOf("" to R.string.tk_rep_none, "d" to R.string.tk_rep_d, "b" to R.string.tk_rep_b, "w" to R.string.tk_rep_w, "m" to R.string.tk_rep_m, "y" to R.string.tk_rep_y)
            if (t.parent == null) DropField(stringResource(R.string.tk_repeat), names.keys.toList(), t.rep.take(1), { stringResource(names.getValue(it)) }) { r -> updTask(t.id) { it.copy(rep = if (r == "m" || r == "y") "$r${t.day.dayOfMonth}" else r) } }
            OutlinedButton({ save(); noCal = !toCalendar(ctx, t.copy(name = name.trim().ifEmpty { t.name }, note = note)) }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.CalendarMonth, null); Text(" " + stringResource(R.string.tk_calendar)) }
            if (noCal) Text(stringResource(R.string.tk_no_calendar), color = MaterialTheme.colorScheme.error)
        }
        if (t.parent == null) {
            Text(stringResource(R.string.tk_subs), style = MaterialTheme.typography.titleSmall, color = LocalAccentText.current)
            val subs = st.subs(t.id)
            if (subs.isNotEmpty()) ListCard { DragColumn(subs.map { it.id }, true, { o -> upd { reorder(it, o) } }) { id, m -> subs.firstOrNull { it.id == id }?.let { x -> SwipeRow({ taskPage.value = id }, { upd { deleteTasks(it, setOf(id)) } }) { TaskRow(x, st, today, m) } } } }
            if (t.done == null) TaskBox(st, t.list, parent = t)
        }
    }
    if (date) {
        val dp = rememberDatePickerState((t.day ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog({ date = false }, confirmButton = { TextButton({
            // Repeating monthly or yearly follows the new day.
            dp.selectedDateMillis?.let { ms -> val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate(); updTask(t.id) { it.copy(day = d, snooze = null, rep = if (it.rep.length > 1) it.rep.take(1) + d.dayOfMonth else it.rep) } }
            date = false
        }) { Text(stringResource(R.string.ok)) } }, dismissButton = { TextButton({ date = false }) { Text(stringResource(R.string.cancel)) } }) { DatePicker(dp) }
    }
    if (del) AlertDialog({ del = false }, title = { Text(stringResource(R.string.tk_delete_q)) }, text = { Text(t.name) },
        confirmButton = { TextButton({ close(); upd { deleteTasks(it, setOf(t.id)) } }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton({ del = false }) { Text(stringResource(R.string.cancel)) } })
    if (time) TimeOnlyDialog(t.min ?: (9 * 60), { time = false }) { m -> updTask(t.id) { it.copy(min = m, day = it.day ?: today, snooze = null) }; time = false }
}
