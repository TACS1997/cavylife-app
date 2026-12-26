package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private fun lcdStyle(ink: Color, size: TextUnit = 11.sp) = TextStyle(fontFamily = PixelFont, fontSize = size, lineHeight = size * 1.35f, color = ink)
private val HEART_FULL = listOf(".xx.xx.", "xxxxxxx", "xxxxxxx", ".xxxxx.", "..xxx..", "...x...")
private val HEART_EMPTY = listOf(".xx.xx.", "x..x..x", "x.....x", ".x...x.", "..x.x..", "...x...")

/** Four pixel hearts, [n] of them full. */
@Composable
private fun Hearts(n: Int, ink: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(4) { i ->
            Canvas(Modifier.size(16.dp, 14.dp)) {
                val p = Pix(this, size.width / 7, ink, Color.Transparent)
                p.sprite(if (i < n) HEART_FULL else HEART_EMPTY, 0f, 0f) { ink }
            }
        }
    }
}
private fun now() = System.currentTimeMillis()

/** What the LCD shows: the pet, a list, a page or a game. */
@Composable
fun Lcd(s: AppState, set: TamaSet, now: Long, zone: ZoneId, gamesOnly: Boolean, onClose: () -> Unit) {
    val ink = lcdInk(set.lcd); val paper = lcdPaper(set.lcd)
    TamaUi.game?.let { GameView(s, it, set, ink, paper); setShown(null, 1); return }
    val hint = stringResource(R.string.tm_hint_list)
    when (TamaUi.view) {
        "home" -> { setShown(null, 1); PetHome(s, set, now, zone, ink, paper) }
        "feed" -> MenuLcd(feedMenu(s, hint), ink)
        "meds" -> MedsLcd(s, now, zone, ink, hint)
        "train" -> MenuLcd(trainMenu(s, now, zone, hint), ink)
        "games" -> MenuLcd(gamesMenu(s, now, zone), ink)
        "setup" -> MenuLcd(setupMenu(s), ink, setup = true)
        "weigh" -> { setShown(null, 1); WeighLcd(s, ink) }
        "sleep" -> { setShown(null, 1); SleepLcd(s, now, zone, ink) }
        "stats" -> { setShown(null, 5); StatsLcd(s, now, zone, ink, TamaUi.cur % 5) }
        "day" -> { setShown(null, 1); DayLcd(s, now, zone, ink, stringResource(R.string.tm_hint_more)) }
        else -> { setShown(null, 1); TamaUi.go("home") }
    }
}

private var shownMenuRef: LcdMenu? = null
private var shownPagesRef = 1
private fun setShown(m: LcdMenu?, pages: Int) { shownMenuRef = m; shownPagesRef = pages }
fun shownMenuNow() = shownMenuRef
fun shownPagesNow() = shownPagesRef

// ---------------- lists ----------------

@Composable
private fun MenuLcd(m: LcdMenu, ink: Color, setup: Boolean = false, lines: Int = 6) {
    setShown(m, 1)
    val cur = if (setup) TamaUi.stack.lastOrNull()?.second ?: 0 else TamaUi.cur
    LcdList(m.title, m.items.map { it.first }, cur % m.items.size.coerceAtLeast(1), m.hint, ink, lines) { i ->
        // A look menu (shape, colours...): the first tap only previews it, a second tap on it saves (like B).
        val look = setup && TamaUi.stack.lastOrNull()?.first in PREVIEW_MENUS
        if (look && i != cur % m.items.size) { TamaUi.stack[TamaUi.stack.lastIndex] = TamaUi.stack.last().first to i; Beep.key('A'); return@LcdList }
        if (setup) TamaUi.stack[TamaUi.stack.lastIndex] = TamaUi.stack.last().first to i else TamaUi.cur = i
        Beep.key('B'); m.items[i].second()
    }
}

/** A list that fits the screen: at most [lines] rows, the rest scroll with the cursor (▲ ▼ show there is more). */
@Composable
fun LcdList(title: String, items: List<String>, sel: Int, hint: String, ink: Color, lines: Int = 6, onPick: (Int) -> Unit) {
    val from = (sel - 2).coerceAtMost(items.size - lines).coerceAtLeast(0)
    Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
        if (title.isNotEmpty() || from > 0) Text(title + if (from > 0) "  ▲" else "", style = lcdStyle(ink, 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        for (i in from until minOf(items.size, from + lines))
            Text((if (i == sel) "▶ " else "   ") + items[i], Modifier.fillMaxWidth().clickable { onPick(i) }.padding(vertical = 1.dp),
                style = lcdStyle(ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (from + lines < items.size) Text("   ▼", style = lcdStyle(ink))
        Spacer(Modifier.weight(1f))
        Text(hint, style = lcdStyle(ink, 9.sp), maxLines = 2)
    }
}

@Composable
private fun feedMenu(s: AppState, hint: String): LcdMenu {
    val ctx = LocalContext.current
    val food = stringResource(R.string.tm_food_page) to { TamaUi.open = "food" }
    val items = if (s.activeFast != null) listOf(
        stringResource(R.string.tm_end_fast) to {
            val st = App.store.state.value
            val f = st.activeFast
            val r = endFast(st, now(), now(), null, null, null, "")
            if (r is EditResult.Ok && f != null) { App.store.replace(r.state); TamaUi.happy(); Beep.good(); TamaUi.go("home"); TamaUi.say(ctx.getString(R.string.tm_fast_ended, fmtHm((now() - f.start) / 60_000))) }
        },
        stringResource(R.string.tm_hungry) to { App.store.update { tapHungry(it, now()) }; TamaUi.go("home"); TamaUi.say(ctx.getString(R.string.tm_hungry_ok)) },
        food,
    ) else listOf(
        // Like Home: the meal dialog (with foods) opens first; only its Save logs the meal, Cancel leaves nothing.
        stringResource(R.string.tm_eat_now) to { TamaUi.mealAt = now(); TamaUi.open = "meal" },
        food,
        stringResource(R.string.tm_start_fast) to {
            val r = startFast(App.store.state.value, now(), now())
            if (r is EditResult.Ok) { App.store.replace(r.state); Beep.good(); TamaUi.go("home"); TamaUi.say(ctx.getString(R.string.tm_fast_started)) }
        },
    )
    return LcdMenu(stringResource(R.string.tm_feed_title, s.profile?.cavyName ?: "").uppercase(), items, hint)
}

@Composable
private fun trainMenu(s: AppState, now: Long, zone: ZoneId, hint: String): LcdMenu {
    val steps = s.stepCounts[Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()] ?: 0
    return LcdMenu(stringResource(R.string.tm_i_train).uppercase(), listOf(
        stringResource(if (s.activeWorkout != null) R.string.tm_continue_workout else R.string.tm_workouts) to { TamaUi.open = "exercise" },
        stringResource(R.string.library) to { TamaUi.open = "library" },
        stringResource(R.string.tm_stairs) to { stairsOpen.value = true },
        stringResource(R.string.tm_steps, steps, s.settings.stepGoal) to { stepsOpen.value = true },
    ), hint)
}

@Composable
private fun gamesMenu(s: AppState, now: Long, zone: ZoneId): LcdMenu {
    val names = stringArrayResource(R.array.tm_games)
    val best = s.settings.tama.best
    return LcdMenu(stringResource(R.string.tm_games_title, gameCarrotsToday(s, now, zone)),
        GAME_IDS.mapIndexed { i, id -> "${names[i]} · ${best[id] ?: "-"}" to { TamaUi.game = newGame(id) } },
        stringResource(R.string.tm_hint_games))
}

// ---------------- the pet ----------------

@Composable
private fun PetHome(s: AppState, set: TamaSet, now: Long, zone: ZoneId, ink: Color, paper: Color) {
    val coat = remember(s.profile?.fur, s.settings.maker) { pixelCoatOf(s) }
    val hat = s.wear[Slot.HAT.name]
    val n = remember(s, now / 60_000) { needs(s, now, zone) }
    val hour = Instant.ofEpochMilli(now).atZone(zone).hour
    val look = petLook(n, hour, TamaUi.lightsOff, now < TamaUi.happyUntil)
    val t by produceState(0) { while (true) { delay(90); value++ } }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 320 / set.px; val h = 236 / set.px
            val p = Pix(this, size.width / w, ink, paper)
            val ground = p.scene(w, h, set.scene, TamaUi.lightsOff || hour >= 21 || hour < 6)
            p.sprite(SPRITES.getValue("bowl"), 6f, ground - 2f)
            // Walks to and fro (slowly when sleepy or sad), turning at the edges.
            val span = (w - 44).coerceAtLeast(1)
            val walk = if (look == PetLook.SLEEPY) 0 else t / (if (look == PetLook.SAD) 6 else 3)
            val pos = walk % (2 * span)
            val flip = pos >= span
            val x = 18f + if (flip) 2 * span - pos else pos
            val bob = if (look == PetLook.SLEEPY || look == PetLook.SAD || t % 8 < 4) 0 else -1
            val y = ground - 11f + bob
            p.cavy(coat, x, y, !flip, closed = look == PetLook.SLEEPY || t % 40 == 0, hat = hat)
            val bx = x + if (flip) -5 else 15; val by = y - 9
            when (look) {
                PetLook.THIRSTY -> p.sprite(SPRITES.getValue("drop"), bx, by)
                PetLook.HAPPY -> if (t % 6 < 4) p.sprite(SPRITES.getValue("heart"), bx, by - (t % 6))
                PetLook.MEDS -> p.sprite(SPRITES.getValue("pill"), bx, by)
                PetLook.SLEEPY -> { val z = if (t % 10 < 5) 0f else 1f; p.dot(bx, by + z, ink, 3f, 1f); p.dot(bx + 1, by + 1 + z); p.dot(bx, by + 2 + z, ink, 3f, 1f) }
                PetLook.SAD -> p.dot(x + if (flip) 4 else 11, y + 6 + (t % 6 / 3), Color(0xFF3A8FE0), 1f, 2f)
                PetLook.OK -> {}
            }
        }
        val fast = s.activeFast
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(if (fast != null) "☾ " + fmtHm((now - fast.start) / 60_000) else "☀ " + stringResource(R.string.tm_eating), style = lcdStyle(ink, 10.sp))
            Spacer(Modifier.weight(1f))
            if (s.has(Module.WARDROBE)) Text("🥕${coins(s, zone)}", style = lcdStyle(ink, 10.sp))
        }
        val msg = TamaUi.msg?.takeIf { now < TamaUi.msgUntil } ?: stringResource(when (look) {
            PetLook.THIRSTY -> R.string.tm_m_thirsty; PetLook.SLEEPY -> R.string.tm_m_sleepy; PetLook.MEDS -> R.string.tm_m_meds
            PetLook.SAD -> R.string.tm_m_sad; else -> if (fast != null) R.string.tm_m_fasting else R.string.tm_m_ok
        }, s.profile?.cavyName ?: "")
        Text(msg.uppercase(), Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp), style = lcdStyle(ink, 9.sp), textAlign = TextAlign.Center, maxLines = 2)
    }
}

// ---------------- pages ----------------

@Composable
private fun MedsLcd(s: AppState, now: Long, zone: ZoneId, ink: Color, hint: String) {
    val ctx = LocalContext.current
    if (!s.has(Module.MEDICINE) || s.meds.isEmpty()) {
        MenuLcd(LcdMenu(stringResource(R.string.med_title).uppercase(), listOf(stringResource(R.string.med_add) to { TamaUi.open = "meds" }), hint), ink); return
    }
    val today = dosesToday(s, now, zone)
    val items = today.map { (m, due) ->
        val log = doseLog(s, m.id, due)
        "${fmtClock(doseAt(s, m.id, due), zone)} ${m.name} ${when { log == null -> ""; log.taken -> "✓"; else -> "✗" }}" to {
            if (doseLog(App.store.state.value, m.id, due) == null) {
                App.store.update { takeDose(it, m.id, due, now()) }; TamaUi.happy(); Beep.good(); TamaUi.go("home")
                TamaUi.say(ctx.getString(R.string.tm_pill_taken, m.name))
            } else TamaUi.open = "meds"
        }
    } + (stringResource(R.string.med_manage) to { TamaUi.open = "meds" })
    val m = LcdMenu(stringResource(R.string.tm_pillbox).uppercase(), items, hint)
    setShown(m, 1)
    val (slots, rows) = remember(s, now / 60_000) { weekPills(s, now, zone) }
    val todayCol = Instant.ofEpochMilli(now).atZone(zone).dayOfWeek.value - 1
    Column(Modifier.fillMaxSize()) {
        Text(m.title, Modifier.padding(start = 6.dp, top = 4.dp), style = lcdStyle(ink, 12.sp))
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (row in rows.take(3)) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for ((i, p) in row.withIndex()) Box(Modifier.size(28.dp, 9.dp).border(if (i == todayCol) 2.dp else 1.dp, ink.copy(alpha = if (p == Pill.NONE) 0.2f else 1f))
                    .background(when (p) { Pill.TAKEN -> ink; Pill.LATE -> ink.copy(alpha = 0.6f); Pill.SKIPPED, Pill.MISSED -> ink.copy(alpha = 0.25f); else -> Color.Transparent }))
            }
            if (slots.size > 3) Text("+${slots.size - 3}", style = lcdStyle(ink, 8.sp))
        }
        Box(Modifier.weight(1f)) {
            LcdList("", m.items.map { it.first }, TamaUi.cur % m.items.size, hint, ink, lines = 4) { i -> TamaUi.cur = i; m.items[i].second() }
        }
    }
}

@Composable
private fun WeighLcd(s: AppState, ink: Color) {
    val last = s.weights.maxByOrNull { it.at }
    Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.tm_scale).uppercase(), style = lcdStyle(ink, 12.sp))
        Box(Modifier.padding(vertical = 6.dp).border(3.dp, ink).padding(horizontal = 14.dp, vertical = 2.dp)) {
            Text(last?.let { "%.1f".format(it.kg) } ?: "--.-", style = lcdStyle(ink, 30.sp))
        }
        gaugeOf(s)?.let { (a, g, n) ->
            val f = gaugeFraction(a, g, n)
            // From the first weigh-in to the goal: 10 blocks, filled as far as you are.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("%.1f".format(a), style = lcdStyle(ink, 9.sp))
                Spacer(Modifier.width(2.dp))
                for (i in 0 until 10) Box(Modifier.size(9.dp, 11.dp).border(1.dp, ink).background(if (i < (f * 10).toInt()) ink else Color.Transparent))
                Spacer(Modifier.width(2.dp))
                Text("%.1f".format(g), style = lcdStyle(ink, 9.sp))
            }
        }
        last?.let { Text(dayFmt().format(Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault())).uppercase(), style = lcdStyle(ink, 9.sp)) }
        Spacer(Modifier.weight(1f))
        Text(stringResource(R.string.tm_hint_weigh), style = lcdStyle(ink, 9.sp))
    }
}

@Composable
private fun SleepLcd(s: AppState, now: Long, zone: ZoneId, ink: Color) {
    val night = lastNight(s.sleeps, now, zone)
    Column(Modifier.fillMaxSize().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.tm_last_night).uppercase(), style = lcdStyle(ink, 12.sp))
        if (night == null) Text(stringResource(R.string.tm_no_sleep).uppercase(), Modifier.padding(top = 20.dp), style = lcdStyle(ink), textAlign = TextAlign.Center)
        else {
            Text("${night.minutes / 60}H${"%02d".format(night.minutes % 60)}", Modifier.padding(vertical = 4.dp), style = lcdStyle(ink, 30.sp))
            Text("${fmtClock(night.bed, zone)} → ${fmtClock(night.wake, zone)}", style = lcdStyle(ink))
            Hearts(needs(s, now, zone).sleep, ink)
        }
        Spacer(Modifier.weight(1f))
        Text(stringResource(if (TamaUi.lightsOff) R.string.tm_hint_sleep_on else R.string.tm_hint_sleep_off), style = lcdStyle(ink, 8.sp))
    }
}

@Composable
private fun Bars(values: List<Float>, ink: Color, labels: List<String>? = null) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1f
    Row(Modifier.fillMaxWidth().height(70.dp).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        for (v in values) Box(Modifier.weight(1f).fillMaxHeight(maxOf(0.04f, v / max)).background(ink))
    }
    labels?.let { l -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) { for (x in l) Text(x, Modifier.weight(1f), style = lcdStyle(ink, 9.sp), textAlign = TextAlign.Center) } }
}

@Composable
private fun StatsLcd(s: AppState, now: Long, zone: ZoneId, ink: Color, page: Int) {
    val hint = stringResource(R.string.tm_hint_pages, page + 1, 5)
    if (page == 4) { DayLcd(s, now, zone, ink, hint); return }
    val n = remember(s, now / 60_000) { needs(s, now, zone) }
    Column(Modifier.fillMaxSize().padding(6.dp)) {
        when (page) {
            0 -> {
                val st = streak(s, now, zone)
                Text("${s.profile?.cavyName?.uppercase() ?: ""} · ${stringResource(R.string.tm_streak, st.current)}", style = lcdStyle(ink, 11.sp), maxLines = 1)
                for ((label, v) in listOf(R.string.tm_i_drink to n.water, R.string.tm_i_meds to n.meds, R.string.tm_i_sleep to n.sleep, R.string.tm_fit to n.fit, R.string.tm_i_feed to n.food))
                    Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(label).uppercase(), Modifier.width(90.dp), style = lcdStyle(ink)); Hearts(v, ink) }
            }
            1 -> {
                val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
                val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
                val hours = days.map { d -> s.fasts.filter { it.end != null && Instant.ofEpochMilli(it.end).atZone(zone).toLocalDate() == d }.maxOfOrNull { (it.end!! - it.start) / 3_600_000f } ?: 0f }
                Text(stringResource(R.string.tm_fasts_week).uppercase(), style = lcdStyle(ink, 12.sp))
                Bars(hours, ink, days.map { it.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()) })
                val done = hours.filter { it > 0 }
                if (done.isNotEmpty()) Text(stringResource(R.string.tm_avg, "%.1f".format(done.average())), style = lcdStyle(ink, 10.sp))
            }
            2 -> {
                val ws = s.weights.sortedBy { it.at }.takeLast(12)
                Text("${stringResource(R.string.weight).uppercase()} ${ws.lastOrNull()?.let { "%.1f".format(it.kg) } ?: ""}", style = lcdStyle(ink, 12.sp))
                if (ws.size >= 2) { val lo = ws.minOf { it.kg } - 0.5; Bars(ws.map { (it.kg - lo).toFloat() }, ink); Text("%+.1f KG".format(ws.last().kg - ws.first().kg), style = lcdStyle(ink, 10.sp)) }
                else Text(stringResource(R.string.wmap_none).uppercase(), style = lcdStyle(ink, 9.sp))
            }
            3 -> {
                Text(stringResource(R.string.tm_records).uppercase(), style = lcdStyle(ink, 12.sp))
                val longest = s.fasts.filter { it.end != null }.maxOfOrNull { it.end!! - it.start }
                for (line in listOfNotNull(
                    longest?.let { stringResource(R.string.tm_rec_fast, fmtHm(it / 60_000)) },
                    stringResource(R.string.tm_rec_fasts, s.fasts.count { it.end != null }),
                    stringResource(R.string.tm_rec_workouts, s.workouts.count { it.end != null }),
                    stringResource(R.string.tm_rec_badges, s.badgeDates.size),
                    if (s.has(Module.WARDROBE)) "🥕 ${coins(s, zone)}" else null,
                )) Text(line.uppercase(), style = lcdStyle(ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(hint, style = lcdStyle(ink, 8.sp))
    }
}

/** Today in one list: what was done and what is still planned (dimmed). */
@Composable
private fun DayLcd(s: AppState, now: Long, zone: ZoneId, ink: Color, hint: String) {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val list = remember(s, now / 60_000) { timelineDay(s, today, zone, now) }
    val kinds = stringArrayResource(R.array.tm_tkinds)
    Column(Modifier.fillMaxSize().padding(6.dp)) {
        Text(stringResource(R.string.tm_today).uppercase(), style = lcdStyle(ink, 12.sp))
        if (list.isEmpty()) Text(stringResource(R.string.tl_nothing).uppercase(), style = lcdStyle(ink, 9.sp))
        val past = list.filter { !it.planned }.takeLast(5); val next = list.filter { it.planned }.take(2)
        for (e in past) Text("${fmtClock(e.at, zone)} ${kinds.getOrElse(e.kind.ordinal) { "" }}", style = lcdStyle(ink), maxLines = 1)
        if (next.isNotEmpty()) Text("── ${stringResource(R.string.tl_now).uppercase()} ${fmtClock(now, zone)} ──", style = lcdStyle(ink, 9.sp))
        for (e in next) Text("${fmtClock(e.at, zone)} ${kinds.getOrElse(e.kind.ordinal) { "" }}", style = lcdStyle(ink.copy(alpha = 0.55f)), maxLines = 1)
        Spacer(Modifier.weight(1f))
        Text(hint, style = lcdStyle(ink, 8.sp))
    }
}

// ---------------- SETUP: everything you can change ----------------

@Composable
private fun setupMenu(s: AppState): LcdMenu {
    val set = s.settings.tama
    val id = TamaUi.stack.lastOrNull()?.first ?: "root"
    val on = stringResource(R.string.tm_on); val off = stringResource(R.string.tm_off)
    // A look menu opens on the saved choice, so the preview starts as it is now.
    fun push(next: String) = TamaUi.stack.add(next to (previewKeys(next).indexOf(previewCur(set, next)).coerceAtLeast(0)))
    @Composable fun pick(title: Int, keys: List<String>, names: Array<String>, cur: String, apply: (TamaSet, String) -> TamaSet) =
        LcdMenu(stringResource(title).uppercase(), keys.mapIndexed { i, k -> (names.getOrElse(i) { k } + if (k == cur) " ✓" else "") to { setTama { apply(it, k) }; Beep.good() } },
            stringResource(R.string.tm_hint_preview))
    return when (id) {
        "shape" -> pick(R.string.tm_s_shape, TAMA_SHAPES, stringArrayResource(R.array.tm_shapes), set.shape) { t, k -> t.copy(shape = k) }
        "shell" -> pick(R.string.tm_s_shell, TAMA_SHELLS.keys.toList(), stringArrayResource(R.array.tm_shells), set.shell) { t, k -> t.copy(shell = k) }
        "lcd" -> pick(R.string.tm_s_lcd, TAMA_LCDS.keys.toList(), stringArrayResource(R.array.tm_lcds), set.lcd) { t, k -> t.copy(lcd = k) }
        "px" -> pick(R.string.tm_s_px, listOf("2", "3", "4"), stringArrayResource(R.array.tm_px), set.px.toString()) { t, k -> t.copy(px = k.toInt()) }
        "scene" -> pick(R.string.tm_s_scene, TAMA_SCENES, stringArrayResource(R.array.tm_scenes), set.scene) { t, k -> t.copy(scene = k) }
        "slots" -> LcdMenu(stringResource(R.string.tm_s_icons).uppercase(), set.icons.mapIndexed { i, ic -> "${i + 1} ${iconLabel(ic).uppercase()} ▸" to { TamaUi.slot = i; push("icon") } },
            stringResource(R.string.tm_hint_pick))
        "icon" -> LcdMenu("${stringResource(R.string.tm_s_icons).uppercase()} ${TamaUi.slot + 1}", TAMA_ICONS.map { ic ->
            (iconLabel(ic).uppercase() + if (set.icons.getOrNull(TamaUi.slot) == ic) " ✓" else "") to {
                setTama { t -> val l = t.icons.toMutableList(); val j = l.indexOf(ic); if (j >= 0) l[j] = l[TamaUi.slot]; l[TamaUi.slot] = ic; t.copy(icons = l) }
                Beep.good(); TamaUi.stack.removeAt(TamaUi.stack.lastIndex)
            }
        }, stringResource(R.string.tm_hint_pick))
        else -> LcdMenu(stringResource(R.string.tm_i_setup).uppercase(), listOf(
            stringResource(R.string.tm_s_shape) + " ▸" to { push("shape") },
            stringResource(R.string.tm_s_shell) + " ▸" to { push("shell") },
            stringResource(R.string.tm_s_lcd) + " ▸" to { push("lcd") },
            stringResource(R.string.tm_s_px) + " ▸" to { push("px") },
            stringResource(R.string.tm_s_scene) + " ▸" to { push("scene") },
            stringResource(R.string.tm_s_dots) + ": " + (if (set.dots) on else off) to { setTama { it.copy(dots = !it.dots) } },
            stringResource(R.string.tm_s_icons) + " ▸" to { push("slots") },
            stringResource(R.string.tm_s_beeps) + ": " + (if (set.beeps) on else off) to { setTama { it.copy(beeps = !it.beeps) } },
            stringResource(R.string.tm_s_buzz) + ": " + (if (set.buzz) on else off) to { setTama { it.copy(buzz = !it.buzz) } },
            stringResource(R.string.tm_s_cavy) + " ▸" to { TamaUi.open = "maker" },
            stringResource(R.string.wardrobe) + " ▸" to { wardrobeOpen.value = true },
            stringResource(R.string.tm_s_home) + " ▸" to { TamaUi.open = "home" },
            stringResource(R.string.tm_s_all) + " ▸" to { TamaUi.open = "me" },
            "◀ " + stringResource(R.string.tm_s_normal) to { switchTama(false) },
        ), stringResource(R.string.tm_hint_pick))
    }
}

// ---------------- the app's own screens, pixel style, over the device ----------------

@Composable
fun TamaPages(s: AppState, set: TamaSet) {
    val close = { TamaUi.open = null }
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    when (TamaUi.open) {
        "food" -> PixelPage(set.lcd, stringResource(R.string.tab_food), close) { FoodScreen(s, it) }
        "exercise" -> PixelPage(set.lcd, stringResource(R.string.tab_exercise), close) { ExerciseScreen(s, it) }
        "library" -> PixelPage(set.lcd, stringResource(R.string.library), close) { LibraryScreen(s, it) }
        "progress" -> PixelPage(set.lcd, stringResource(R.string.tab_progress), close) { ProgressScreen(s, it) }
        "home" -> PixelPage(set.lcd, stringResource(R.string.tab_home), close) { HomeScreen(s, it) {} }
        "me" -> PixelPage(set.lcd, stringResource(R.string.tab_me), close) { MeScreen(s, it, 0) {} }
        "weight" -> WeightDialog(close) { kg -> App.store.update { logWeight(it, kg, now()) }; close(); TamaUi.happy(); Beep.good(); TamaUi.go("home") }
        "wchart" -> WeightMapDialog(s, close)
        "sleep" -> SleepMapDialog(s, now(), zone, close)
        "glucose" -> GlucoseDialog(s, "check", close)
        "meds" -> MedsDialog(s, close)
        "maker" -> CavyMakerDialog(s, close)
        "meal" -> MealDialog(null, TamaUi.mealAt, close) { close(); TamaUi.happy(); Beep.good(); TamaUi.go("home"); TamaUi.say(ctx.getString(R.string.tm_yum)) }
    }
}
