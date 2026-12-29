package com.cavylife

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.*
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
fun ProgressScreen(s: AppState, modifier: Modifier) {
    // Tabs follow a swipe, and a tap on a tab slides to it.
    // Plain remember (not saved): entering by a main swipe always lands on the tab on that side.
    // Fasts, Body (only with the Weight and body module), Insights.
    val pages = listOfNotNull(R.string.p_fasts, R.string.p_body.takeIf { s.has(Module.BODY) }, R.string.p_insights, R.string.p_timeline)
    val pager = androidx.compose.runtime.remember(pages.size) { androidx.compose.foundation.pager.PagerState(entryPage(Tab.PROGRESS, pages.lastIndex) ?: 0) { pages.size } }
    SnapWhenStuck(pager)
    FaceTheSwipe(Tab.PROGRESS, pager, pages.lastIndex)
    val jump = progressPage.value
    androidx.compose.runtime.LaunchedEffect(jump) { if (jump != null) { pages.indexOf(jump).takeIf { it >= 0 }?.let { pager.scrollToPage(it) }; progressPage.value = null } }
    val scope = rememberCoroutineScope()

    Column(modifier) {
        PrimaryScrollableTabRow(pager.currentPage, edgePadding = 0.dp) { // scrolls: four tabs (Timeline) do not fit side by side
            for ((i, r) in pages.withIndex())
                Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(stringResource(r)) })
        }
        HorizontalPager(pager, Modifier.fillMaxSize().keepSwipeInside(), flingBehavior = easySwipe(pager), verticalAlignment = Alignment.Top) { page ->
            if (pages[page] == R.string.p_timeline) { TimelineList(s, Modifier.fillMaxSize().padding(horizontal = 8.dp)); return@HorizontalPager } // its own scrolling list
            Column(Modifier.fillMaxSize().verticalScroll(rememberTopScroll(Tab.PROGRESS)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (pages[page]) {
                    R.string.p_fasts -> FastsTab(s)
                    R.string.p_body -> BodyTab(s)

                    else -> InsightsTab(s)
                }
            }
        }
    }
}

/** Set from outside (e.g. the Home weight card) to open a Progress tab: its title string, like R.string.p_body. */
val progressPage = androidx.compose.runtime.mutableStateOf<Int?>(null)

@Composable
private fun Section(title: String, action: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) =
    Part(title, action) { content() }

@Composable
fun dateFmt(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(pattern, LocalConfiguration.current.locales[0])

// ---------------- Fasts ----------------

@Composable
internal fun FastsTab(s: AppState) {
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    val st = streak(s, now, zone)
    val stats = fastStats(s)
    var edit by remember { mutableStateOf<Fast?>(null) }
    var adding by remember { mutableStateOf(false) }
    var hungerEdit by remember { mutableStateOf<HungerTap?>(null) }

    ArrangedCards(s, "fasts", FASTS_CARDS) { card -> val half = LocalHalf.current; when (card) {
    "ketones" -> KetoneCard(s)
    "streak" -> if (half) HalfCard(Icons.Rounded.LocalFireDepartment, stringResource(R.string.card_streak), stringResource(R.string.streak_now, st.current), stringResource(R.string.streak_best, st.best),
        container = MaterialTheme.colorScheme.primaryContainer) {
        Text(stringResource(R.string.stat_goal) + ": ${stats.goalPct}%", style = MaterialTheme.typography.bodySmall)
        CavyView(cavyLook(s, now, zone).copy(mood = if (st.current > 0) Mood.GLOWING else Mood.CALM), Modifier.size(56.dp).align(Alignment.CenterHorizontally))
    } else Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CavyView(cavyLook(s, now, zone).copy(mood = if (st.current > 0) Mood.GLOWING else Mood.CALM), Modifier.size(80.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.streak_now, st.current).calmIf(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.streak_best, st.best), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }

    "stats" -> if (half) HalfCard(Icons.Rounded.QueryStats, stringResource(R.string.card_stats), null) {
        for ((l, v) in listOf(R.string.stat_count to "${stats.count}", R.string.stat_avg to fmtHm(stats.avgMin.toLong()),
            R.string.stat_longest to fmtHm(stats.longestMin.toLong()), R.string.stat_goal to "${stats.goalPct}%")) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(l), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(v, fontWeight = FontWeight.Bold)
        }
    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Stat(stringResource(R.string.stat_count), "${stats.count}", Modifier.weight(1f))
        Stat(stringResource(R.string.stat_avg), fmtHm(stats.avgMin.toLong()), Modifier.weight(1f))
        Stat(stringResource(R.string.stat_longest), fmtHm(stats.longestMin.toLong()), Modifier.weight(1f))
        Stat(stringResource(R.string.stat_goal), "${stats.goalPct}%", Modifier.weight(1f))
    }

    "calendar" -> Section(stringResource(R.string.heatmap_title)) {
        FastCalendar(s, now, zone)
    }

    "hunger" -> Section(stringResource(R.string.hunger_by_hour)) {
        val h = hungerByHour(s, zone)
        if (h.sum() == 0) Text(stringResource(R.string.no_hunger_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else HourBars(h)
        // Most recent taps, each editable and deletable.
        val hf = dateFmt("d MMM")
        SevenAndAll(s.hunger.sortedByDescending { it.at }, stringResource(R.string.hungry), { hf.format(Instant.ofEpochMilli(it.at).atZone(zone)) }) { h ->
            HungerList(listOf(h), withDay = true) { hungerEdit = it }
        }
    }

    "history" -> if (half) {
        val done = s.fasts.filter { it.end != null }.sortedByDescending { it.end }
        val last = done.firstOrNull()
        HalfCard(Icons.Rounded.History, stringResource(R.string.history), last?.let { fmtHm((it.end!! - it.start) / 60_000) + if (reachedGoal(it)) " ✅" else " ⏸️" },
            last?.let { dateFmt("EEE d MMM").format(Instant.ofEpochMilli(it.end!!).atZone(zone)) } ?: stringResource(R.string.no_fasts_yet), onClick = last?.let { { edit = it } }) {
            for (f in done.drop(1).take(3)) Text("${dateFmt("d MMM").format(Instant.ofEpochMilli(f.end!!).atZone(zone))} · ${fmtHm((f.end!! - f.start) / 60_000)} " +
                if (reachedGoal(f)) "✅" else "⏸️", style = MaterialTheme.typography.bodySmall)
            OutlinedButton({ adding = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_fast), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    } else Section(stringResource(R.string.history), action = {
        TextButton({ adding = true }) { Icon(Icons.Rounded.Add, null); Text(stringResource(R.string.add_fast)) }
    }) {
        val done = s.fasts.filter { it.end != null }.sortedByDescending { it.end }
        if (done.isEmpty()) EmptyState(stringResource(R.string.no_fasts_yet))
        val dayF = dateFmt("EEE d MMM")
        SevenAndAll(done, stringResource(R.string.history), { dayF.format(Instant.ofEpochMilli(it.end!!).atZone(zone)) }) { f ->
        Row(Modifier.fillMaxWidth().clickable { edit = f }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayF.format(Instant.ofEpochMilli(f.end!!).atZone(zone)), fontWeight = FontWeight.SemiBold)
                Text("${fmtClock(f.start, zone)} → ${fmtClock(f.end!!, zone)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Text(fmtHm((f.end!! - f.start) / 60_000), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            // Drawn status icon: green check = goal reached, amber pause = stopped early.
            if (reachedGoal(f)) Icon(Icons.Rounded.CheckCircle, stringResource(R.string.cal_done), tint = Color(0xFF6BA368))
            else Icon(Icons.Rounded.PauseCircle, stringResource(R.string.cal_short), tint = Color(0xFFE0A93B))
        }
        }
    }
    }}
    ArrangeButton("fasts", FASTS_CARDS)

    edit?.let { f ->
        FastEditDialog(f, s.hunger.filter { it.fastId == f.id }, { edit = null }, onDelete = { App.store.update { deleteFast(it, f.id) }; edit = null }) { a, b ->
            when (val r = editFast(App.store.state.value, f.id, a, b, System.currentTimeMillis())) {
                is EditResult.Ok -> { App.store.replace(r.state); edit = null; null }
                is EditResult.Err -> r.reason
            }
        }
    }
    hungerEdit?.let { h ->
        TimeDialog(stringResource(R.string.hungry), "", h.at, { hungerEdit = null }) { at ->
            when (val r = moveHunger(App.store.state.value, h, at, System.currentTimeMillis())) {
                is EditResult.Ok -> { App.store.replace(r.state); hungerEdit = null; null }
                is EditResult.Err -> r.reason
            }
        }
    }
    if (adding) FastEditDialog(null, emptyList(), { adding = false }) { a, b ->
        when (val r = addPastFast(App.store.state.value, a, b, System.currentTimeMillis())) {
            is EditResult.Ok -> { App.store.replace(r.state); adding = false; null }
            is EditResult.Err -> r.reason
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 6.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            ScrollText(value, fontWeight = FontWeight.Bold, style = androidx.compose.ui.text.TextStyle(fontSize = 18.sp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

/**
 * The fasting calendar: one month at a time (arrows or a month/year picker), from the month of the first fast. Each day since the first
 * fast is green (goal reached), amber (fasted, goal not reached) or soft red (no fast). Tap a day to see its fast.
 */
@Composable
private fun FastCalendar(s: AppState, now: Long, zone: ZoneId) {
    val best = remember(s.fasts) { dayMarks(s, zone) }
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val first = best.keys.minOrNull() ?: today
    var picked by remember { mutableStateOf(today) }
    val done = Color(0xFF6BA368); val short = Color(0xFFE0A93B); val none = Color(0xFFE8505B).copy(alpha = 0.35f)
    val loc = LocalConfiguration.current.locales[0]
    val monthFmt = dateFmt("LLLL yyyy")
    fun colour(d: java.time.LocalDate): Color? = when {
        d.isBefore(first) || d.isAfter(today) -> null
        else -> best[d]?.let { if (reachedGoal(it)) done else short } ?: if (d == today) null else none
    }
    // One month at a time: arrows step a month, tapping the name picks any month and year (first fast's month to now).
    val firstMonth = first.withDayOfMonth(1); val lastMonth = today.withDayOfMonth(1)
    var month by remember { mutableStateOf(lastMonth) }
    var choosing by remember { mutableStateOf(false) }
    // At the top (where the tree rings were, which the owner found strange), the month shown as a donut: share of days with the goal reached, short, or no fast (serious mode: the plain legend).
    val inMonth = (1..month.lengthOfMonth()).map { month.withDayOfMonth(it) }.mapNotNull { d -> colour(d)?.let { d to it } }
    if (!LocalSerious.current && inMonth.isNotEmpty()) {
        val n = listOf(done, short, none).map { c -> inMonth.count { it.second == c }.toFloat() }
        Donut(listOf(Triple(stringResource(R.string.cal_done), n[0], done), Triple(stringResource(R.string.cal_short), n[1], short), Triple(stringResource(R.string.cal_none), n[2], none)),
            Modifier.padding(bottom = 8.dp), size = 96.dp, centre = "${n[0].toInt()}/${inMonth.size}")
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month = month.minusMonths(1) }, enabled = month > firstMonth) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.back)) }
            Text(monthFmt.format(month).replaceFirstChar { it.uppercase() } + " ▾", Modifier.weight(1f).clickable { choosing = true }.padding(vertical = 8.dp),
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            IconButton({ month = month.plusMonths(1) }, enabled = month < lastMonth) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.next)) }
        }
        Row { for (d in 1..7) Text(DayOfWeek.of(d).getDisplayName(java.time.format.TextStyle.NARROW, loc), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
        val lead = month.dayOfWeek.value - 1
        val len = month.lengthOfMonth()
        for (week in 0 until (lead + len + 6) / 7) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (dow in 0 until 7) {
                val n = week * 7 + dow - lead + 1
                Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    if (n in 1..len) {
                        val d = month.withDayOfMonth(n)
                        val c = colour(d)
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(c ?: Color.Transparent)
                            .then(if (d == picked) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)) else Modifier)
                            .clickable(enabled = !d.isAfter(today)) { picked = d }, contentAlignment = Alignment.Center) {
                            Text("$n", style = MaterialTheme.typography.labelMedium,
                                color = if (c != null && c != none) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (choosing) {
        var year by remember { mutableIntStateOf(month.year) }
        val shortMonth = java.time.format.DateTimeFormatter.ofPattern("LLL", loc)
        AlertDialog({ choosing = false }, { TextButton({ choosing = false }) { Text(stringResource(R.string.cancel)) } }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ year-- }, enabled = year > firstMonth.year) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) }
                    Text("$year", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                    IconButton({ year++ }, enabled = year < lastMonth.year) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }
                }
                for (row in 0 until 4) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (col in 0 until 3) {
                        val m = java.time.LocalDate.of(year, row * 3 + col + 1, 1)
                        val ok = m in firstMonth..lastMonth
                        OneChip(m == month, { if (ok) { month = m; choosing = false } }, { Text(shortMonth.format(m).replaceFirstChar { it.uppercase() }) },
                            Modifier.weight(1f).then(if (ok) Modifier else Modifier.alpha(0.35f)))
                    }
                }
            }
        })
    }
    val f = best[picked]
    val dayName = dateFmt("EEE d MMM").format(picked)
    val running = s.activeFast?.takeIf { picked == today && f == null }
    Text(if (running != null) stringResource(R.string.cal_running, dayName, fmtHm((now - running.start) / 60_000)) else if (f == null) stringResource(R.string.day_no_fast, dayName) else "$dayName: ${fmtHm((f.end!! - f.start) / 60_000)} " + if (reachedGoal(f)) "✅" else "⏸️",
        Modifier.padding(top = 8.dp), fontWeight = FontWeight.SemiBold)
    if (LocalSerious.current || inMonth.isEmpty())
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((c, label) in listOf(done to R.string.cal_done, short to R.string.cal_short, none to R.string.cal_none))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(c, RoundedCornerShape(3.dp)))
                Text(" " + stringResource(label), style = MaterialTheme.typography.labelSmall)
            }
    }
}

@Composable
private fun HourBars(h: IntArray) {
    // One bar per hour (taps are counts, so bars, not a smooth curve that invents taps between hours).
    val bar = MaterialTheme.colorScheme.secondary; val empty = MaterialTheme.colorScheme.surfaceVariant
    val max = h.max().coerceAtLeast(1)
    Column {
        Text(stringResource(R.string.hunger_most, max), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(90.dp).padding(top = 4.dp)) {
            val w = size.width / 24f
            for (i in 0 until 24) {
                val bh = if (h[i] == 0) 3.dp.toPx() else size.height * h[i] / max
                drawRoundRect(if (h[i] == 0) empty else bar, androidx.compose.ui.geometry.Offset(i * w + w * 0.15f, size.height - bh),
                    androidx.compose.ui.geometry.Size(w * 0.7f, bh), androidx.compose.ui.geometry.CornerRadius(w * 0.3f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            for (l in listOf("0h", "6h", "12h", "18h")) Text(l, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Edit (fast != null) or add a fast; end = null when it is still going. onSave returns an error to show, or null when saved. */
/** A fast's full page from elsewhere (the timeline): change its times or delete it. */
@Composable
internal fun FastPage(s: AppState, f: Fast, onDismiss: () -> Unit) =
    FastEditDialog(f, s.hunger.filter { it.fastId == f.id }, onDismiss, onDelete = { App.store.update { deleteFast(it, f.id) }; onDismiss() }) { a, b ->
        when (val r = editFast(App.store.state.value, f.id, a, b, System.currentTimeMillis())) { is EditResult.Ok -> { App.store.replace(r.state); onDismiss(); null }; is EditResult.Err -> r.reason }
    }

@Composable
private fun FastEditDialog(fast: Fast?, taps: List<HungerTap>, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (Long, Long?) -> EditError?) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    var start by remember { mutableStateOf(fast?.start ?: (now - 16 * 3_600_000L)) }
    var end by remember { mutableStateOf(fast?.end ?: now) }
    var ongoing by remember { mutableStateOf(fast != null && fast.end == null) }
    var pick by remember { mutableIntStateOf(0) } // 1 start, 2 end, 3 a hungry tap
    var tap by remember { mutableStateOf<HungerTap?>(null) }
    var error by remember { mutableStateOf<EditError?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val f = dateFmt("EEE d MMM, HH:mm")
    when (pick) {
        1 -> { TimeDialog(stringResource(R.string.fast_start), "", start, { pick = 0 }, anyDate = true) { start = it; pick = 0; null }; return }
        2 -> { TimeDialog(stringResource(R.string.fast_end), "", end, { pick = 0 }, anyDate = true) { end = it; pick = 0; null }; return }
        3 -> {
            val h = tap!!
            TimeDialog(stringResource(R.string.hungry), "", h.at, { pick = 0 }) { at ->
                when (val r = moveHunger(App.store.state.value, h, at, System.currentTimeMillis())) {
                    is EditResult.Ok -> { App.store.replace(r.state); pick = 0; null }
                    is EditResult.Err -> r.reason
                }
            }
            return
        }
    }
    if (confirmDelete) {
        AlertDialog({ confirmDelete = false }, title = { Text(stringResource(R.string.delete_fast_q)) },
            confirmButton = { TextButton({ onDelete?.invoke() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text(stringResource(R.string.cancel)) } })
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (fast == null) R.string.add_past_fast else R.string.edit_fast)) },
        text = {
            Column {
                for ((label, at, which) in listOfNotNull(Triple(R.string.fast_start, start, 1), Triple(R.string.fast_end, end, 2).takeIf { !ongoing }))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                            Text(f.format(Instant.ofEpochMilli(at).atZone(zone)))
                        }
                        TextButton({ pick = which }) { Text(stringResource(R.string.change)) }
                    }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.fast_ongoing), Modifier.weight(1f))
                    Switch(ongoing, { ongoing = it; error = null })
                }
                val stop = if (ongoing) now else end
                if (stop > start) Text(fmtHm((stop - start) / 60_000), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                error?.let { Text(stringResource(errorRes(it)), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                HungerList(taps) { tap = it; pick = 3 }
                if (onDelete != null) TextButton({ confirmDelete = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ error = onSave(start, end.takeUnless { ongoing }) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// ---------------- Body ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BodyTab(s: AppState) {
    val zone = ZoneId.systemDefault()
    val now = rememberNow()
    val ctx = LocalContext.current
    var logging by remember { mutableStateOf(false) }
    var weightMap by remember { mutableStateOf(false) }
    if (weightMap) WeightMapDialog(s) { weightMap = false }
    val sorted = s.weights.sortedBy { it.at }
    val latest = sorted.lastOrNull()
    val target = s.profile?.targetKg
    val look = cavyLook(s, now, zone)

    ArrangedCards(s, "body", BODY_CARDS) { card -> val half = LocalHalf.current; when (card) {
    "measures" -> MeasuresCard(s)
    "comp" -> CompCard(s)
    "shape" -> if (half) HalfCard(if (LocalSerious.current) Icons.Rounded.MonitorWeight else Icons.Rounded.Pets, stringResource(R.string.start_vs_now), null,
        sorted.firstOrNull()?.let { f -> latest?.let { l -> "%+.1f kg".format(l.kg - f.kg) } }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for ((label, w) in listOf(R.string.start_label to sorted.firstOrNull(), R.string.now_label to latest)) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CavyView(look.copy(mood = Mood.CALM, thirsty = false, cheeks = 0f, shape = shapeOf(s, w?.kg)), Modifier.size(56.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelSmall)
                Text(w?.let { "%.1f".format(it.kg) } ?: "–", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
            }
        }
    } else Section(stringResource(R.string.start_vs_now)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            for ((label, w) in listOf(R.string.start_label to sorted.firstOrNull(), R.string.now_label to latest)) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CavyView(look.copy(mood = Mood.CALM, thirsty = false, cheeks = 0f, shape = shapeOf(s, w?.kg)), Modifier.size(110.dp))
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                Text(w?.let { "%.1f kg".format(it.kg) } ?: "–", fontWeight = FontWeight.Bold)
            }
        }
    }

    "weight" -> if (half) HalfCard(Icons.Rounded.MonitorWeight, stringResource(R.string.weight), latest?.let { "%.1f kg".format(it.kg) } ?: stringResource(R.string.weight_none),
        listOfNotNull(s.profile?.heightCm?.let { h -> latest?.let { ctx.getString(R.string.bmi, "%.1f".format(it.kg / (h / 100.0) / (h / 100.0))) } },
            target?.let { ctx.getString(R.string.target_is, "%.1f".format(it)) }).joinToString("\n").ifBlank { null }, onClick = if (sorted.size >= 2) ({ weightMap = true }) else null) {
        FilledTonalButton({ logging = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.log_weight), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
    } else Section(stringResource(R.string.weight), action = { Button({ logging = true }) { Text(stringResource(R.string.log_weight)) } }) {
        // Weight now: the number big, then BMI and target. (Trend and weigh-ins are their own cards; Health Connect is in Me.)
        if (latest == null) Text(stringResource(R.string.weight_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            val h = s.profile?.heightCm
            Text("%.1f kg".format(latest.kg), style = MaterialTheme.typography.headlineMedium)
            Text(listOfNotNull(h?.let { ctx.getString(R.string.bmi, "%.1f".format(latest.kg / (it / 100.0) / (it / 100.0))) },
                target?.let { ctx.getString(R.string.target_is, "%.1f".format(it)) },
                target?.let { t -> kotlin.math.abs(latest.kg - t).takeIf { it >= 0.1 }?.let { ctx.getString(R.string.weight_to_go, "%.1f".format(it)) } })
                .joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    "trend" -> Section(stringResource(R.string.card_trend)) {
        if (sorted.size < 2) Text(stringResource(R.string.trend_wait), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            if (target != null) ForecastPanel(s, sorted, now) else WeightChart(sorted, null)
            OutlinedButton({ weightMap = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.wmap_title)) }
        }
    }

    "recent" -> Section(stringResource(R.string.recent_weights)) {
        val undoScope = rememberCoroutineScope() // a deleted weight can come back from the Undo bar
        if (sorted.isEmpty()) Text(stringResource(R.string.weight_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val dayF = dateFmt("d MMM"); val clock = dateFmt("d MMM · HH:mm")
        SevenAndAll(sorted.reversed(), stringResource(R.string.recent_weights), { dayF.format(Instant.ofEpochMilli(it.at).atZone(zone)) }) { w ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${clock.format(Instant.ofEpochMilli(w.at).atZone(zone))} · %.1f kg".format(w.kg) + if (w.source != "manual") " ⤓" else "", Modifier.weight(1f))
                IconButton({ App.store.update { deleteWeight(it, w.at) }; undoScope.launch { offerUndo(ctx.getString(R.string.weight_deleted, "%.1f".format(w.kg)), ctx.getString(R.string.undo)) { App.store.update { st -> st.copy(weights = (st.weights + w).sortedBy { it.at }) } } } }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }

    "photos" -> PhotosSection()
    }}
    ArrangeButton("body", BODY_CARDS)

    if (logging) WeightDialog({ logging = false }) { kg -> App.store.update { logWeight(it, kg, System.currentTimeMillis()) }; logging = false }
}

/** Weight forecast: the trend so far, a dotted line on to the target with a shaded likely range, and what-if chips. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ForecastPanel(s: AppState, ws: List<Weight>, now: Long) {
    var extra by remember { mutableStateOf(emptySet<String>()) }
    val f = forecast(s, now, extra) ?: return
    val zone = ZoneId.systemDefault()
    val line = areaColour(Area.WEIGHT)
    val goal = MaterialTheme.colorScheme.tertiary
    val dot = MaterialTheme.colorScheme.onSurfaceVariant
    val trend = weightTrend(ws).filter { it.first >= now - 56 * DAY_MS }.ifEmpty { weightTrend(ws).takeLast(1) }
    // Up to the goal date (at most a year ahead; 3 months when the goal is not in reach).
    val end = (f.dateHi ?: f.date)?.coerceAtMost(now + 365 * DAY_MS) ?: (now + 90 * DAY_MS)
    val t0 = trend.first().first
    val span = (end - t0).coerceAtLeast(1)
    fun kgAt(at: Long, perWeek: Double) = f.fromKg + perWeek * (at - f.fromAt) / (7.0 * DAY_MS)
    val all = trend.map { it.second } + listOf(f.target, kgAt(end, f.perWeek))
    val lo = all.min() - 1; val hi = all.max() + 1
    Canvas(Modifier.fillMaxWidth().height(180.dp).padding(vertical = 8.dp)) {
        fun pt(at: Long, kg: Double) = Offset(size.width * (at - t0) / span, (size.height * (1 - (kg.coerceIn(lo, hi) - lo) / (hi - lo))).toFloat())
        val y = pt(t0, f.target).y
        drawLine(goal, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        // Likely range: a soft wedge between 30 % faster and 30 % slower.
        val wedge = androidx.compose.ui.graphics.Path().apply {
            pt(f.fromAt, f.fromKg).let { moveTo(it.x, it.y) }
            pt(end, kgAt(end, f.perWeek * 1.3)).let { lineTo(it.x, it.y) }
            pt(end, kgAt(end, f.perWeek * 0.7)).let { lineTo(it.x, it.y) }
            close()
        }
        drawPath(wedge, line.copy(alpha = 0.15f))
        for (w in ws.filter { it.at >= t0 }) drawCircle(dot.copy(alpha = 0.5f), 3.dp.toPx(), pt(w.at, w.kg))
        val path = androidx.compose.ui.graphics.Path()
        trend.forEachIndexed { i, (at, kg) -> pt(at, kg).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
        drawPath(path, line, style = Stroke(3.dp.toPx()))
        val goalAt = f.date?.takeIf { it <= end } ?: end
        drawLine(line, pt(f.fromAt, f.fromKg), pt(goalAt, kgAt(goalAt, f.perWeek)), 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f)))
        if (f.date != null && f.date <= end) drawCircle(goal, 6.dp.toPx(), pt(f.date, f.target))
    }
    val fmt = dateFmt("d MMM yyyy")
    fun d(at: Long) = fmt.format(Instant.ofEpochMilli(at).atZone(zone))
    // No date: either too few weigh-ins, or enough of them but the weight moves away from the target (say that, not "log more").
    val wrongWay = f.sure > 0 && (f.target - f.fromKg) * f.perWeek <= 0
    Text(when { f.date != null -> stringResource(R.string.forecast_date, "%.1f".format(f.target), d(f.date))
        wrongWay -> stringResource(R.string.forecast_wrong_way, "%.1f".format(f.target)); else -> stringResource(R.string.no_goal_date) }, fontWeight = FontWeight.SemiBold)
    if (f.date != null && f.dateLo != null && f.dateHi != null) Text(stringResource(R.string.forecast_range, d(f.dateLo), d(f.dateHi)), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.forecast_sure, stringArrayResource(R.array.forecast_sure)[f.sure], f.weighIns), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.forecast_pace, "%+.2f".format(f.perWeek)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(R.string.forecast_what_if), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val names = stringArrayResource(R.array.what_ifs)
        for ((i, k) in WHAT_IFS.withIndex()) ManyChip(k in extra, { extra = if (k in extra) extra - k else extra + k }, { Text(names[i]) })
    }
    Text(stringResource(R.string.forecast_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private const val DAY_MS = 86_400_000L

@Composable
private fun WeightChart(ws: List<Weight>, target: Double?) {
    val trend = weightTrend(ws)
    val dot = MaterialTheme.colorScheme.onSurfaceVariant
    val line = areaColour(Area.WEIGHT)
    val goal = MaterialTheme.colorScheme.tertiary
    val lo = (listOfNotNull(target) + ws.map { it.kg }).min() - 1
    val hi = (listOfNotNull(target) + ws.map { it.kg }).max() + 1
    val t0 = ws.first().at
    val span = (ws.last().at - t0).coerceAtLeast(1)
    Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp)) {
        fun pt(at: Long, kg: Double) = Offset(size.width * (at - t0) / span, (size.height * (1 - (kg - lo) / (hi - lo))).toFloat())
        target?.let {
            val y = pt(t0, it).y
            drawLine(goal, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        }
        for (w in ws) drawCircle(dot.copy(alpha = 0.5f), 3.dp.toPx(), pt(w.at, w.kg))
        val path = androidx.compose.ui.graphics.Path()
        trend.forEachIndexed { i, (at, kg) -> pt(at, kg).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
        drawPath(path, line, style = Stroke(3.dp.toPx()))
    }
    Row(Modifier.fillMaxWidth()) {
        Text("%.0f–%.0f kg".format(lo + 1, hi - 1), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun WeightDialog(onDismiss: () -> Unit, onOk: (Double) -> Unit) {
    var v by remember { mutableStateOf(App.store.state.value.weights.maxByOrNull { it.at }?.kg?.toString() ?: "") }
    val kg = v.toNum()
    val ok = kg != null && kg in 30.0..300.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.log_weight)) },
        text = {
            Column {
                NumField(v, { v = it }, stringResource(R.string.weight_kg))
                if (!ok && v.isNotBlank()) Text(stringResource(R.string.weight_invalid), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton({ onOk(kg!!) }, enabled = ok) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun HealthConnectRow(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var missing by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(Health.permissionContract()) { granted ->
        if (granted.isNotEmpty()) {
            App.store.update { it.copy(settings = it.settings.copy(healthConnect = true)) }
            scope.launch { runCatching { Health.importAll(ctx) } }
        }
    }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.hc_import), Modifier.weight(1f))
        Switch(s.settings.healthConnect, { on ->
            if (!on) App.store.update { it.copy(settings = it.settings.copy(healthConnect = false)) }
            else if (!Health.available(ctx)) missing = true
            else ask.launch(Health.PERMS)
        })
    }
    if (missing) Text(stringResource(R.string.hc_missing), color = MaterialTheme.colorScheme.error)
}

/** Settings → Health Connect: on/off, and Reconnect (asks again, then re-reads a year of weight, workouts and steps). */
@Composable
fun HealthConnectSettings(s: AppState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Boolean?>(null) }
    val ask = rememberLauncherForActivityResult(Health.permissionContract()) { granted ->
        if (granted.isEmpty()) { done = false; return@rememberLauncherForActivityResult }
        App.store.update { it.copy(settings = it.settings.copy(healthConnect = true)) }
        busy = true
        scope.launch { done = runCatching { Health.importAll(ctx, full = true) }.isSuccess; busy = false }
    }
    HealthConnectRow(s)
    Text(stringResource(R.string.hc_reconnect_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FilledTonalButton({ if (Health.available(ctx)) ask.launch(Health.PERMS) else done = false }, enabled = !busy) {
        Text(stringResource(if (busy) R.string.hc_importing else R.string.hc_reconnect))
    }
    done?.let { Text(stringResource(if (it) R.string.hc_reimported else R.string.hc_failed)) }
    var removed by remember { mutableStateOf(false) }
    OutlinedButton({ removed = true }) { Text(stringResource(R.string.hc_removed)) }
    if (removed) RemovedImportsDialog { removed = false }
}

// ---------------- Photos (app-private, never backed up) ----------------

private fun photoDir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }

/** Copies a picture into the app as a JPEG of at most 1600 px (EXIF rotation applied by ImageDecoder). */
internal fun savePhoto(ctx: Context, uri: Uri, to: File = File(photoDir(ctx), "${System.currentTimeMillis()}.jpg")) {
    val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        val big = maxOf(info.size.width, info.size.height)
        if (big > 1600) d.setTargetSize(info.size.width * 1600 / big, info.size.height * 1600 / big)
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    to.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
}

internal fun thumb(f: File, sample: Int): Bitmap? = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotosSection() {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) } // bump to re-list files
    val files = remember(version) { photoDir(ctx).listFiles()?.filter { it.extension == "jpg" }?.sortedByDescending { it.name }.orEmpty() }
    var open by remember { mutableStateOf<File?>(null) }
    val shot = remember { File(ctx.cacheDir, "camera/shot.jpg").apply { parentFile?.mkdirs() } }
    val shotUri = remember { FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", shot) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) runCatching { savePhoto(ctx, Uri.fromFile(shot)) }; shot.delete(); version++
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching { savePhoto(ctx, uri) }; version++
    }
    Section(stringResource(R.string.photos)) {
        Text(stringResource(R.string.photos_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ camera.launch(shotUri) }) { Text("📷 " + stringResource(R.string.take_photo)) }
            OutlinedButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("🖼️ " + stringResource(R.string.pick_photo)) }
        }
        val dayF = dateFmt("d MMM yyyy")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (f in files) {
                val bmp = remember(f) { thumb(f, 8) }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).clickable { open = f }, contentScale = ContentScale.Crop) }
                    Text(f.nameWithoutExtension.toLongOrNull()?.let { dayF.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) } ?: "", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    open?.let { f ->
        val bmp = remember(f) { thumb(f, 2) }
        var confirm by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { open = null },
            text = { bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit) } },
            confirmButton = { TextButton({ open = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = {
                if (!confirm) TextButton({ confirm = true }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
                else TextButton({ f.delete(); open = null; version++ }) { Text(stringResource(R.string.delete_photo_q), color = MaterialTheme.colorScheme.error) }
            },
        )
    }
}

// ---------------- Insights ----------------

@Composable
internal fun InsightsTab(s: AppState) {
    val zone = ZoneId.systemDefault()
    val list = insights(s, zone)
    ArrangedCards(s, "insights", INSIGHT_CARDS) { card -> val half = LocalHalf.current; when (card) {
    "week" -> WeekCard(s)
    "recap" -> RecapCard(s)
    "coach" -> CoachCard(s)
    "goal" -> if (half) HalfCard(Icons.Rounded.TrackChanges, stringResource(R.string.card_goal), fmtGoal(s.goalMin), planName(s.goalMin)) {
        Text(stringResource(R.string.goal_window, fmtGoal(windowTargetMin(s.goalMin))), style = MaterialTheme.typography.bodySmall)
        Text(stringResource(R.string.goal_fasts_at, s.fasts.count { it.end != null && it.goalMin == s.goalMin }), style = MaterialTheme.typography.bodySmall)
    } else Text(stringResource(R.string.current_goal, "${planName(s.goalMin)} (${fmtGoal(s.goalMin)})"), style = MaterialTheme.typography.titleMedium)
    "patterns" -> if (half) HalfCard(Icons.Rounded.Insights, stringResource(R.string.your_patterns), null,
        if (list.isEmpty()) stringResource(R.string.patterns_wait, INSIGHT_MIN_FASTS, s.fasts.count { it.end != null }) else null) {
        for (i in list.take(3)) Text("• " + when (i) {
            is Insight.StartTime -> stringResource(R.string.ins_start, i.earlyPct, i.latePct)
            is Insight.HungerPeak -> stringResource(R.string.ins_hunger, "%02d:00".format(i.hour))
            is Insight.LengthEnergy -> stringResource(if (i.longBetter) R.string.ins_energy_long else R.string.ins_energy_short)
            is Insight.WeightWeek -> stringResource(if (i.kgPerWeek <= 0) R.string.ins_weight_down else R.string.ins_weight_up, "%.1f".format(kotlin.math.abs(i.kgPerWeek)))
        }, style = MaterialTheme.typography.bodySmall, maxLines = 4)
    } else Section(stringResource(R.string.your_patterns)) {
        if (list.isEmpty()) EmptyState(stringResource(R.string.patterns_wait, INSIGHT_MIN_FASTS, s.fasts.count { it.end != null }))
        for (i in list) Text("• " + when (i) {
            is Insight.StartTime -> stringResource(R.string.ins_start, i.earlyPct, i.latePct)
            is Insight.HungerPeak -> stringResource(R.string.ins_hunger, "%02d:00".format(i.hour))
            is Insight.LengthEnergy -> stringResource(if (i.longBetter) R.string.ins_energy_long else R.string.ins_energy_short)
            is Insight.WeightWeek -> stringResource(if (i.kgPerWeek <= 0) R.string.ins_weight_down else R.string.ins_weight_up, "%.1f".format(kotlin.math.abs(i.kgPerWeek)))
        }, Modifier.padding(vertical = 4.dp))
    }
    "tips" -> if (half) {
        val arr = when (s.profile?.mainGoal ?: Goal.HEALTH) {
            Goal.LOSE_WEIGHT -> R.array.tips_lose; Goal.HEALTH -> R.array.tips_health
            Goal.DISCIPLINE -> R.array.tips_discipline; Goal.MUSCLE -> R.array.tips_muscle
        }
        HalfCard(Icons.Rounded.Lightbulb, stringResource(R.string.tips_for_goal), null, stringArrayResource(arr).toList().shuffled(kotlin.random.Random(tipSeed.intValue)).first())
    } else Section(stringResource(R.string.tips_for_goal)) {
        val arr = when (s.profile?.mainGoal ?: Goal.HEALTH) {
            Goal.LOSE_WEIGHT -> R.array.tips_lose; Goal.HEALTH -> R.array.tips_health
            Goal.DISCIPLINE -> R.array.tips_discipline; Goal.MUSCLE -> R.array.tips_muscle
        }
        for (t in stringArrayResource(arr).toList().shuffled(kotlin.random.Random(tipSeed.intValue))) Text("• $t", Modifier.padding(vertical = 4.dp))
    }
    }}
    ArrangeButton("insights", INSIGHT_CARDS)
}

val FASTS_CARDS = listOf("streak", "stats", "calendar", "hunger", "ketones", "history")
val BODY_CARDS = listOf("shape", "weight", "comp", "measures", "trend", "recent", "photos")
val INSIGHT_CARDS = listOf("week", "recap", "coach", "goal", "patterns", "tips")

/** No suggestion right now: what the coach is watching, so the card is never empty (hidden only with the module off). */
@Composable
private fun CoachStatusCard(s: AppState, now: Long, name: String) {
    val st = coachStatus(s, now) ?: return
    val text = when (st) {
        CoachStatus.Off -> stringResource(R.string.cs_off)
        CoachStatus.NoFasts -> cavyLine(R.string.cs_no_fasts, R.string.cs_no_fasts_plain, name)
        CoachStatus.Struggled -> stringResource(R.string.cs_struggled)
        CoachStatus.AtMax -> stringResource(R.string.cs_at_max, fmtGoal(s.goalMin))
        is CoachStatus.Wait -> stringResource(R.string.cs_wait, dateFmt("EEE d MMM").format(Instant.ofEpochMilli(st.until).atZone(ZoneId.systemDefault())))
        is CoachStatus.Building -> stringResource(R.string.cs_building, st.good, fmtGoal(s.goalMin), fmtGoal(st.next))
    }
    val title = cavyLine(R.string.cs_title, R.string.cs_title_plain, name)
    val good = (st as? CoachStatus.Building)?.good
    if (LocalHalf.current) {
        HalfCard(if (LocalSerious.current) Icons.Rounded.Flag else Icons.Rounded.Pets, title, fmtGoal(s.goalMin), text, container = MaterialTheme.colorScheme.secondaryContainer) {
            if (good != null) androidx.compose.material3.LinearProgressIndicator({ good / 3f }, Modifier.fillMaxWidth())
        }
        return
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CavyView(cavyLook(s, now, ZoneId.systemDefault()).copy(mood = if (st == CoachStatus.Struggled) Mood.CALM else Mood.GLOWING), Modifier.size(64.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(text)
                if (good != null) androidx.compose.material3.LinearProgressIndicator({ good / 3f }, Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

/** The coach's goal suggestion (Home and Insights); without one, what it is watching. */
@Composable
fun CoachCard(s: AppState) {
    val now = rememberNow()
    val name = s.profile?.cavyName ?: "Bolota"
    val g = coachSuggestion(s, now) ?: return CoachStatusCard(s, now, name)
    if (LocalHalf.current) {
        HalfCard(if (LocalSerious.current) Icons.Rounded.Flag else Icons.Rounded.Pets, cavyLine(R.string.coach_title, R.string.coach_title_plain, name), fmtGoal(g), stringResource(if (g > s.goalMin) R.string.coach_up else R.string.coach_down, fmtGoal(g)),
            container = MaterialTheme.colorScheme.secondaryContainer) {
            Button({ App.store.update { acceptCoach(it, g, System.currentTimeMillis()) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.accept), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            TextButton({ App.store.update { dismissCoach(it) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.not_now), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        return
    }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CavyView(cavyLook(s, now, ZoneId.systemDefault()).copy(mood = if (g > s.goalMin) Mood.DETERMINED else Mood.CALM), Modifier.size(64.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(cavyLine(R.string.coach_title, R.string.coach_title_plain, name), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(if (g > s.goalMin) R.string.coach_up else R.string.coach_down, fmtGoal(g)))
                Row {
                    TextButton({ App.store.update { acceptCoach(it, g, System.currentTimeMillis()) } }) { Text(stringResource(R.string.accept)) }
                    TextButton({ App.store.update { dismissCoach(it) } }) { Text(stringResource(R.string.not_now)) }
                }
            }
        }
    }
}
