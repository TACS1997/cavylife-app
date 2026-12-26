package com.cavylife

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// ---- Reading habits: pages per book, a daily goal in pages, a streak ----

/** [pages] null = not known; [start]: the page you were on when the book was added; [done]: when it was finished. */
data class Book(val id: Long, val title: String, val author: String = "", val pages: Int? = null, val start: Int = 0, val done: Long? = null)

/** Pages read at one time. [book] may no longer exist: deleting a book keeps the days you read. */
data class ReadLog(val id: Long, val at: Long, val book: Long, val pages: Int)

/** The page you are on: worked out from the entries, so deleting one puts the book back. */
fun pageOf(s: AppState, b: Book) = b.start + s.reads.filter { it.book == b.id }.sumOf { it.pages }

private fun day(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

fun pagesOn(s: AppState, day: LocalDate, zone: ZoneId) = s.reads.filter { day(it.at, zone) == day }.sumOf { it.pages }

/** Days the reading goal was reached (today's goal for every day, like water). */
fun readDays(s: AppState, zone: ZoneId): Set<LocalDate> =
    s.reads.groupBy { day(it.at, zone) }.filterValues { l -> l.sumOf { it.pages } >= s.settings.readGoal }.keys

/** Goal days in a row up to today; a goal not reached yet today does not break it. */
fun readStreak(s: AppState, now: Long, zone: ZoneId): Int {
    val days = readDays(s, zone)
    var d = day(now, zone)
    if (d !in days) d = d.minusDays(1)
    var n = 0
    while (d in days) { n++; d = d.minusDays(1) }
    return n
}

/** Adds [pages] of [book]; reaching its last page finishes it. */
fun logRead(s: AppState, book: Long, pages: Int, at: Long): AppState {
    val x = s.copy(reads = s.reads + ReadLog(maxOf(at, (s.reads.maxOfOrNull { it.id } ?: 0) + 1), at, book, pages))
    return x.copy(books = x.books.map { b -> if (b.id == book && b.done == null && b.pages != null && pageOf(x, b) >= b.pages) b.copy(done = at) else b })
}

/** Removes an entry; a book it had finished goes back to reading. */
fun deleteRead(s: AppState, id: Long): AppState {
    val r = s.reads.firstOrNull { it.id == id } ?: return s
    val x = s.copy(reads = s.reads - r)
    return x.copy(books = x.books.map { b -> if (b.id == r.book && b.done != null && b.pages != null && pageOf(x, b) < b.pages) b.copy(done = null) else b })
}

/** Books being read, the last one read first. */
fun openBooks(s: AppState) = s.books.filter { it.done == null }.sortedByDescending { b -> s.reads.filter { it.book == b.id }.maxOfOrNull { it.at } ?: b.id }

val readOpen = mutableStateOf(false)
val readingPage = mutableStateOf(false)

private fun upd(f: (Settings) -> Settings) = App.store.update { it.copy(settings = f(it.settings)) }

@Composable
private fun pageText(s: AppState, b: Book) = if (b.pages != null) stringResource(R.string.rh_page_of, pageOf(s, b), b.pages) else stringResource(R.string.rh_page, pageOf(s, b))

/** Home card: today's pages against the goal, the streak, the current book. */
@Composable
fun ReadingCard(s: AppState, now: Long, zone: ZoneId) {
    val today = pagesOn(s, day(now, zone), zone)
    val goal = s.settings.readGoal
    val streak = readStreak(s, now, zone)
    val book = openBooks(s).firstOrNull()
    val icon = Icons.AutoMirrored.Rounded.MenuBook
    val add = if (book == null) R.string.rh_new_book else R.string.rh_log_short // with no book being read, that is what the button asks for
    @Composable fun bar() = LinearProgressIndicator({ (today.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = areaColour(Area.READING))
    if (LocalHalf.current) {
        HalfCard(icon, stringResource(R.string.rh_title), "$today / $goal", listOfNotNull(stringResource(R.string.rh_pages_today),
            if (streak > 0) "🔥 " + stringResource(R.string.rh_streak, streak) else null, book?.title).joinToString("\n"), onClick = { readingPage.value = true }) {
            bar()
            Button({ readOpen.value = true }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Text(stringResource(add)) }
        }
        return
    }
    Card(Modifier.fillMaxWidth().clickable { readingPage.value = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(icon, stringResource(R.string.rh_title))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.rh_today, today, goal), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (streak > 0) Text(("🔥 " + stringResource(R.string.rh_streak, streak)).calmIf(), style = MaterialTheme.typography.bodySmall)
                    if (book != null) Text(book.title + " · " + pageText(s, book), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
                Button({ readOpen.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(add)) }
            }
            bar()
        }
    }
}

@Composable
private fun num(label: String, v: String, onChange: (String) -> Unit) = OutlinedTextField(v, { onChange(it.filter(Char::isDigit).take(5)) }, Modifier.fillMaxWidth(), singleLine = true,
    label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** What was read: the book, and either the pages read or the page reached. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadDialog(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val books = openBooks(s)
    var pick by remember { mutableStateOf(books.firstOrNull()?.id) }
    var reached by remember { mutableStateOf(false) }
    var v by remember { mutableStateOf("") }
    var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pickTime by remember { mutableStateOf(false) }
    var newBook by remember { mutableStateOf(books.isEmpty()) } // no book yet: ask for one first
    if (newBook) { BookDialog(s, null, { newBook = false; if (books.isEmpty()) onDismiss() }) { pick = it; newBook = false }; return }
    if (pickTime) { TimeDialog(stringResource(R.string.rh_when), "", at, { pickTime = false }, anyDate = true) { at = minOf(it, System.currentTimeMillis()); pickTime = false; null }; return }
    val book = s.books.firstOrNull { it.id == pick }
    val page = book?.let { pageOf(s, it) } ?: 0
    val pages = v.toIntOrNull()?.let { if (reached) it - page else it }
    val tooFar = book?.pages != null && pages != null && page + pages > book.pages
    AlertDialog(onDismiss, title = { Text(stringResource(R.string.rh_log)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (b in books) OneChip(pick == b.id, { pick = b.id }, { Text(b.title, maxLines = 1) })
                AssistChip({ newBook = true }, { Text(stringResource(R.string.rh_new_book)) }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
            }
            if (book != null) Text(pageText(s, book), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Segmented(listOf(stringResource(R.string.rh_by_pages), stringResource(R.string.rh_by_page)), if (reached) 1 else 0) { reached = it == 1; v = "" }
            num(stringResource(if (reached) R.string.rh_by_page else R.string.rh_by_pages), v) { v = it }
            if (tooFar) Text(stringResource(R.string.rh_too_far, book.pages), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ pickTime = true }) { Text(dateFmt("EEE d MMM").format(Instant.ofEpochMilli(at).atZone(zone)) + " · " + fmtClock(at, zone)) }
        }
    }, confirmButton = {
        TextButton({ App.store.update { logRead(it, pick!!, pages!!, at) }; buzz(); onDismiss() }, enabled = book != null && pages != null && pages > 0 && !tooFar) { Text(stringResource(R.string.save)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** A new book, or [edit] one: title, author, pages, finished or not, delete. [onSaved] gets its id. */
@Composable
private fun BookDialog(s: AppState, edit: Book?, onDismiss: () -> Unit, onSaved: (Long) -> Unit) {
    var title by remember { mutableStateOf(edit?.title ?: "") }
    var author by remember { mutableStateOf(edit?.author ?: "") }
    var pages by remember { mutableStateOf(edit?.pages?.toString() ?: "") }
    var start by remember { mutableStateOf(edit?.start?.takeIf { it > 0 }?.toString() ?: "") }
    var done by remember { mutableStateOf(edit?.done != null) }
    var deleting by remember { mutableStateOf(false) }
    if (deleting && edit != null) {
        AlertDialog({ deleting = false }, title = { Text(edit.title) }, text = { Text(stringResource(R.string.rh_delete_text)) },
            confirmButton = { TextButton({ App.store.update { it.copy(books = it.books.filter { b -> b.id != edit.id }) }; onDismiss() }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } })
        return
    }
    val total = pages.toIntOrNull()
    val from = start.toIntOrNull() ?: 0
    val at = from + if (edit == null) 0 else pageOf(s, edit) - edit.start // the page this makes you be on
    val ok = title.isNotBlank() && (pages.isBlank() || total != null && total > 0 && (at < total || edit != null && at == total))
    AlertDialog(onDismiss, title = { Text(stringResource(if (edit == null) R.string.rh_new_book else R.string.rh_edit_book)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.rh_book_title)) })
            OutlinedTextField(author, { author = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.rh_author)) })
            num(stringResource(R.string.rh_total), pages) { pages = it }
            num(stringResource(R.string.rh_start), start) { start = it }
            if (title.isNotBlank() && !ok) Text(stringResource(R.string.rh_bad_pages), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (edit != null) {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.rh_finished), Modifier.weight(1f)); Switch(done, { done = it }) }
                TextButton({ deleting = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        }
    }, confirmButton = {
        TextButton({
            val now = System.currentTimeMillis()
            val b = Book(edit?.id ?: now, title.trim(), author.trim(), total, from, if (done) edit?.done ?: now else null)
            App.store.update { st -> st.copy(books = if (edit == null) st.books + b else st.books.map { if (it.id == b.id) b else it }) }
            onSaved(b.id)
        }, enabled = ok) { Text(stringResource(R.string.save)) }
    }, dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** The full page: today, goal and reminder, books, pages over time, every entry. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReadingPage(s: AppState) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = day(now, zone)
    val st = s.settings
    var editing by remember { mutableStateOf<Book?>(null) }
    var adding by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    FullPage(stringResource(R.string.rh_title), onClose = { readingPage.value = false }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rh_today, pagesOn(s, today, zone), st.readGoal), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.rh_streak, readStreak(s, now, zone)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // No book being read: the only thing to add is a book, and Books below has that button.
            if (openBooks(s).isNotEmpty()) Button({ readOpen.value = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.rh_log_short)) }
        }
        Part(stringResource(R.string.rh_books), action = { TextButton({ adding = true }) { Text(stringResource(R.string.rh_new_book)) } }) {
            if (s.books.isEmpty()) Text(stringResource(R.string.rh_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (b in openBooks(s) + s.books.filter { it.done != null }.sortedByDescending { it.done }) Column(Modifier.fillMaxWidth().clickable { editing = b }.padding(vertical = 6.dp)) {
                Text((if (b.done != null) "✓ " else "") + b.title, fontWeight = FontWeight.SemiBold)
                Text(listOfNotNull(b.author.ifBlank { null }, b.done?.let { stringResource(R.string.rh_finished_on, dateFmt("d MMM yyyy").format(Instant.ofEpochMilli(it).atZone(zone))) } ?: pageText(s, b)).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (b.done == null && b.pages != null) LinearProgressIndicator({ (pageOf(s, b).toFloat() / b.pages).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = areaColour(Area.READING))
            }
        }
        if (s.reads.isNotEmpty()) Part(stringResource(R.string.rh_graph)) {
            var period by remember { mutableIntStateOf(0) }
            Segmented(stringArrayResource(R.array.st_periods).take(2), period) { period = it }
            val b = chartDays(s.reads.minOf { day(it.at, zone) }, today, if (period == 0) 7 else 30).map { it to pagesOn(s, it, zone) }
            StairsBars(b, period, areaColour(Area.READING), R.string.rh_most)
        }
        Part(stringResource(R.string.rh_goal)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in listOf(5, 10, 20, 30, 50)) OneChip(st.readGoal == n, { upd { it.copy(readGoal = n) } }, { Text("$n") })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.nt_reading), Modifier.weight(1f))
                TextButton({ pickTime = true }, enabled = st.notif.reading) { Text(hhmm(st.readRemindMin)) }
                Switch(st.notif.reading, { v -> upd { it.copy(notif = it.notif.copy(reading = v)) } })
            }
        }
        if (s.reads.isNotEmpty()) Part(stringResource(R.string.history)) {
            var shown by remember { mutableIntStateOf(20) }
            for (r in s.reads.sortedByDescending { it.at }.take(shown)) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(androidx.compose.ui.res.pluralStringResource(R.plurals.rh_n_pages, r.pages, r.pages) + (s.books.firstOrNull { it.id == r.book }?.let { " · " + it.title } ?: ""))
                    Text(dateFmt("EEE d MMM").format(Instant.ofEpochMilli(r.at).atZone(zone)) + " · " + fmtClock(r.at, zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ App.store.update { deleteRead(it, r.id) } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (s.reads.size > shown) TextButton({ shown += 50 }) { Text(stringResource(R.string.rh_more)) }
        }
    }
    if (adding) BookDialog(s, null, { adding = false }) { adding = false }
    editing?.let { b -> BookDialog(s, b, { editing = null }) { editing = null } }
    if (pickTime) TimeOnlyDialog(st.readRemindMin, { pickTime = false }) { m -> upd { it.copy(readRemindMin = m) }; pickTime = false }
}
