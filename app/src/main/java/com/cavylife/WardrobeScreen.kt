package com.cavylife

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZoneId
import kotlinx.coroutines.launch

/** The wardrobe is open (long-press the cavy on Home, or Me → Your cavy). */
val wardrobeOpen = mutableStateOf(false)
val wardrobeTab = androidx.compose.runtime.mutableIntStateOf(0)

@Composable fun itemName(i: Item) = stringArrayResource(R.array.item_names)[ITEMS.indexOf(i)]
@Composable fun badgeName(b: Badge) = stringArrayResource(R.array.badge_names)[BADGES.indexOf(b)]

/** "Finish 25 workouts" and so on, from the badge's kind; a secret badge gives only its hint unless [reveal]. */
@Composable
fun badgeGoal(b: Badge, reveal: Boolean = false): String = stringResource(when {
    b.secret && !reveal -> when (b.id) {
        "pokes_100" -> R.string.hint_pokes; "opens_30" -> R.string.hint_opens; "tried_10" -> R.string.hint_tried
        "vip" -> R.string.hint_vip; else -> R.string.hint_shares
    }
    b.id == "pokes_100" -> R.string.goal_pokes
    b.id == "opens_30" -> R.string.goal_opens
    b.id == "tried_10" -> R.string.goal_tried
    b.id == "vip" -> R.string.goal_vip
    b.id == "shares_5" -> R.string.goal_shares
    b.id.startsWith("couples_") -> R.string.goal_couples
    b.id.startsWith("couple_weeks") -> R.string.goal_couple_weeks
    b.id.startsWith("stairs_") -> R.string.goal_stairs
    b.id.startsWith("sleep_") -> R.string.goal_sleep
    b.id.startsWith("lost_") -> R.string.goal_lost
    b.id.startsWith("meals_") -> R.string.goal_meals
    b.id.startsWith("fast_") -> R.string.goal_long
    b.id == "early_bird" -> R.string.goal_early
    b.id == "first_fast" || b.id.startsWith("fasts_") -> R.string.goal_fasts
    b.id.startsWith("streak_") -> R.string.goal_streak
    b.id.startsWith("hours_") -> R.string.goal_hours
    b.id == "first_workout" || b.id.startsWith("workouts_") -> R.string.goal_workouts
    b.id == "first_pr" || b.id.startsWith("prs_") -> R.string.goal_prs
    b.id.startsWith("water_") -> R.string.goal_water
    b.id.startsWith("steps_") -> R.string.goal_steps
    b.id.startsWith("meds_") -> R.string.goal_meds
    else -> R.string.goal_weigh
}, b.target)

@Composable
fun WardrobeDialog(s: AppState) {
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val st = remember(s) { stats(s, now, zone) }
    val earned = remember(st) { earnedBadges(st) }
    val lvl = remember(s) { levelOf(xp(s, java.time.ZoneId.systemDefault())).n } // level unlocks (LEVEL_ITEMS)
    val wallet = remember(s) { coins(s, zone) }
    val pager = androidx.compose.foundation.pager.rememberPagerState(wardrobeTab.intValue) { Slot.entries.size + 1 }
    SnapWhenStuck(pager)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(wardrobeTab.intValue) { pager.scrollToPage(wardrobeTab.intValue) }
    var tryOn by remember { mutableStateOf<Item?>(null) }
    var buying by remember { mutableStateOf<Item?>(null) }
    var colouring by remember { mutableStateOf<Item?>(null) }
    // Opened from the carrot popup on one item: show it on the cavy first; buying is a button under the preview.
    androidx.compose.runtime.LaunchedEffect(wardrobePick.value) {
        val it = ITEMS.firstOrNull { i -> i.id == wardrobePick.value } ?: return@LaunchedEffect
        wardrobePick.value = null
        pager.scrollToPage(it.slot.ordinal); tryOn = it
    }
    val tabs = stringArrayResource(R.array.slot_names).toList() + stringResource(R.string.badges)
    val base = remember(s) { cavyLook(s, now, zone).copy(headband = false, trophy = false, scene = true) }
    val shown = tryOn?.let { base.copy(outfit = base.outfit + (it.slot.name to it.id)) } ?: base
    Dialog({ wardrobeOpen.value = false; tryOn = null }, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ wardrobeOpen.value = false }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.wardrobe), style = MaterialTheme.typography.titleLarge)
                        // "Trying on" sits up here, so nothing covers the cavy and its outfit.
                        tryOn?.let { Text("👀 " + stringResource(R.string.trying_on) + ": " + itemName(it), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary) }
                    }
                    CoinChip(wallet) { coinHistoryOpen.value = true }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CavyView(shown, Modifier.size(200.dp), force = true) }
                // Buy only after seeing it on the cavy.
                tryOn?.takeIf { it.price > 0 && !unlocked(s, it, earned, lvl) }?.let { item ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ tryOn = null }, Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                        Button({ buying = item }, Modifier.weight(1f)) { Text(stringResource(R.string.buy_for, item.price)) }
                    }
                }
                // Tabs and swiping both move between the pages.
                androidx.compose.runtime.LaunchedEffect(pager.currentPage) { if (tryOn?.slot?.ordinal != pager.currentPage) tryOn = null }
                // More tabs than fit: a › on the edge (to the next tab; the row follows the selected tab).
                Box {
                    ScrollableTabRow(pager.currentPage, edgePadding = 8.dp) {
                        for ((i, t) in tabs.withIndex()) Tab(pager.currentPage == i, { scope.launch { pager.animateScrollToPage(i) } }, text = { Text(t) })
                    }
                    if (pager.currentPage < tabs.lastIndex) Surface({ scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                        Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).size(30.dp), shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 3.dp) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.more_right), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize(), flingBehavior = easySwipe(pager), verticalAlignment = Alignment.Top) { tab ->
                if (tab < Slot.entries.size) {
                    val slot = Slot.entries[tab]
                    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ITEMS.filter { it.slot == slot }, key = { it.id }) { item ->
                            val open = unlocked(s, item, earned, lvl)
                            val wearing = s.wear[slot.name] == item.id
                            Card(Modifier.clickable {
                                if (item.id !in s.settings.tried) App.store.update { it.copy(settings = it.settings.copy(tried = it.settings.tried + item.id)) }
                                if (open) { App.store.update { wearToggle(it, item) }; tryOn = null; buzz() }
                                else tryOn = item
                            }, colors = CardDefaults.cardColors(containerColor = if (wearing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                                Box { Column(Modifier.fillMaxWidth().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    CavyView(base.copy(outfit = base.outfit + (slot.name to item.id), scene = slot == Slot.BG), Modifier.size(84.dp).alpha(if (open) 1f else 0.6f), force = true, still = true)
                                    Text(itemName(item), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, minLines = 2, maxLines = 2)
                                    Text(when {
                                        wearing -> "✓ " + stringResource(R.string.wearing)
                                        open -> stringResource(R.string.tap_to_wear)
                                        item.price > 0 -> "🥕 ${item.price}" + (LEVEL_ITEMS[item.id]?.let { " · " + stringResource(R.string.lv_or, it) } ?: "")
                                        else -> "🔒 " + BADGES.first { it.id == item.badge }.let { badgeGoal(it) }
                                    }, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, minLines = 2, maxLines = 4, // badge goals need the whole sentence
                                        color = if (wearing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                // Worn and recolourable: 🎨 picks its colour.
                                if (wearing && item.id in TINTABLE) IconButton({ colouring = item }, Modifier.align(Alignment.TopEnd).size(36.dp)) {
                                    Icon(Icons.Rounded.Palette, stringResource(R.string.item_colour), tint = MaterialTheme.colorScheme.primary)
                                } }
                            }
                        }
                    }
                } else BadgeList(s, st)
                }
            }
        }
    }
    colouring?.let { item ->
        fun set(c: Int?) = App.store.update { it.copy(settings = it.settings.copy(tints = if (c == null) it.settings.tints - item.id else it.settings.tints + (item.id to c))) }
        AlertDialog(
            onDismissRequest = { colouring = null },
            title = { Text(itemName(item)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CavyView(cavyLook(s, now, zone).copy(headband = false, trophy = false), Modifier.size(110.dp), force = true)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (c in SWATCHES) {
                            val on = s.settings.tints[item.id] == c
                            Box(Modifier.size(40.dp).clip(CircleShape).background(Color(c))
                                .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                .clickable { set(c); buzz() })
                        }
                    }
                }
            },
            confirmButton = { TextButton({ colouring = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ set(null) }) { Text(stringResource(R.string.item_colour_reset)) } },
        )
    }
    buying?.let { item ->
        val enough = wallet >= item.price
        AlertDialog(
            onDismissRequest = { buying = null },
            title = { Text(itemName(item)) },
            text = { Text(if (enough) stringResource(R.string.buy_q, item.price, wallet) else stringResource(R.string.need_more, item.price - wallet)) },
            confirmButton = {
                if (enough) TextButton({ App.store.update { wearToggle(buy(it, item, zone), item) }; buying = null; tryOn = null; buzz() }) { Text(stringResource(R.string.buy_wear)) }
                else TextButton({ buying = null }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { if (enough) TextButton({ buying = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Every badge: icon, name, goal, progress, date earned, and the item it unlocks. */
@Composable
private fun BadgeList(s: AppState, st: Stats) {
    val fmt = dayFmt()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(badgeOrder(BADGES), key = { it.id }) { b ->
            val v = b.value(st).coerceAtMost(b.target)
            val done = v >= b.target
            val hidden = b.secret && !done // secret: only a hint until earned
            Card(colors = CardDefaults.cardColors(containerColor = if (done) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(Modifier.size(52.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        Box(contentAlignment = Alignment.Center) { Text(if (hidden) "❓" else b.emoji, fontSize = 26.sp, modifier = Modifier.alpha(if (done) 1f else 0.35f)) }
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(if (hidden) stringResource(R.string.secret_badge) else badgeName(b), fontWeight = FontWeight.SemiBold)
                        Text(badgeGoal(b, reveal = done), style = MaterialTheme.typography.bodySmall)
                        if (!done) LinearProgressIndicator({ v.toFloat() / b.target }, Modifier.fillMaxWidth().padding(top = 4.dp))
                        Text(if (done) s.badgeDates[b.id]?.let { stringResource(R.string.earned_on, fmt.format(java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()))) }
                            ?: stringResource(R.string.earned) else "$v / ${b.target}", style = MaterialTheme.typography.labelSmall)
                        ITEMS.firstOrNull { it.badge == b.id }?.let { Text("🎁 " + itemName(it), style = MaterialTheme.typography.labelSmall, color = LocalAccentText.current) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
fun CoinChip(n: Int, onClick: () -> Unit) = AssistChip(onClick, { Text("🥕 $n", fontWeight = FontWeight.SemiBold) })

/** Carrots gained (and new badges): one popup that must be dismissed, saying what earned them, the new total and items to buy. */
@Composable
fun Rewards(s: AppState) {
    val zone = ZoneId.systemDefault()
    val ledger = remember(s.fasts, s.workouts, s.drinks, s.stepCounts, s.weights, s.settings.stepGoal, s.reads, s.settings.readGoal, s.habits, s.tasks.items) { coinLedger(s, zone) }
    val earnedCoins = ledger.sumOf { it.n }
    val st = remember(s.fasts, s.workouts, s.drinks, s.stepCounts, s.weights, s.settings, s.doseLogs) { stats(s, System.currentTimeMillis(), zone) }
    val freshBadges = newBadges(s, earnedBadges(st))
    // First run of 1.1: everything so far counts as seen.
    androidx.compose.runtime.LaunchedEffect(s.coinKeys == null) { if (s.coinKeys == null) App.store.update { it.copy(coinKeys = coinLedger(it, zone).map { e -> e.key }.toSet()) } }
    val fresh = if (s.coinKeys == null) emptyList() else newEntries(ledger, s.coinKeys)
    val gained = fresh.sumOf { it.n }
    if (gained > 0 || freshBadges.isNotEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) { buzz() }
        val badges = BADGES.filter { it.id in freshBadges }
        val why = remember(fresh) { fresh.groupBy { it.kind }.map { (k, l) -> k to l.sumOf { it.n } } }
        val wallet = coins(s, zone)
        val ctx = LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            Alarms.milestone(ctx, s, if (gained > 0) "+$gained 🥕" else ctx.getString(R.string.new_badge), ctx.getString(R.string.carrots_now, wallet) + badges.joinToString("") { " " + it.emoji })
        }
        // Up to 3 random items not owned that the carrots pay for; none: the cheapest, with how many are missing.
        val shop = ITEMS.filter { it.price > 0 && it.id !in s.owned }
        val ideas = remember(wallet) { shop.filter { it.price <= wallet }.shuffled().take(3).ifEmpty { listOfNotNull(shop.minByOrNull { it.price }) } }
        fun seen() {
            val t = System.currentTimeMillis()
            App.store.update { it.copy(coinsSeen = earnedCoins, coinKeys = (it.coinKeys ?: emptySet()) + ledger.map { e -> e.key }, badgeDates = it.badgeDates + freshBadges.associateWith { t }) }
        }
        val base = cavyLook(s, System.currentTimeMillis(), zone).copy(headband = false)
        AlertDialog(
            onDismissRequest = {}, // must be dismissed with a button
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(if (gained > 0) "+$gained 🥕" else stringResource(if (badges.size == 1) R.string.new_badge else R.string.new_badges, badges.size), fontSize = 26.sp) },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CavyView(base.copy(trophy = badges.isNotEmpty()), Modifier.size(100.dp), force = true)
                    for ((k, n) in why) Text("${coinReason(k)}  +$n 🥕")
                    if (gained > 0) Text(stringResource(R.string.carrots_now, wallet), fontWeight = FontWeight.SemiBold)
                    for (b in badges.take(8)) {
                        Text("${b.emoji} ${badgeName(b)}", fontWeight = FontWeight.SemiBold)
                        ITEMS.firstOrNull { it.badge == b.id }?.let { Text("🎁 " + stringResource(R.string.unlocked_item, itemName(it)), style = MaterialTheme.typography.bodySmall) }
                    }
                    if (badges.size > 8) Text("+${badges.size - 8}")
                    if (ideas.isNotEmpty()) {
                        Text(stringResource(if (ideas.first().price <= wallet) R.string.you_could_buy else R.string.save_up_for), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (item in ideas) Column(Modifier.weight(1f).clickable { seen(); wardrobePick.value = item.id; wardrobeTab.intValue = item.slot.ordinal; wardrobeOpen.value = true },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                CavyView(base.copy(outfit = base.outfit + (item.slot.name to item.id), scene = item.slot == Slot.BG), Modifier.size(64.dp), force = true)
                                Text(itemName(item), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
                                Text(if (item.price <= wallet) "🥕 ${item.price}" else stringResource(R.string.n_more, item.price - wallet), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({
                // Straight to the reward, tried on: an item a new badge unlocked, else the first idea to buy.
                val pick = badges.firstNotNullOfOrNull { b -> ITEMS.firstOrNull { it.badge == b.id } } ?: ideas.firstOrNull()
                seen(); pick?.let { wardrobePick.value = it.id; wardrobeTab.intValue = it.slot.ordinal }; wardrobeOpen.value = true
            }) { Text(stringResource(R.string.open_wardrobe)) } },
            dismissButton = { TextButton(::seen) { Text(stringResource(R.string.yay)) } },
        )
    }
    if (wardrobeOpen.value) WardrobeDialog(s)
    if (coinHistoryOpen.value) CoinHistory(s) { coinHistoryOpen.value = false }
}

/** An item to show (try on + buy) when the wardrobe opens, from the carrot popup. */
val wardrobePick = mutableStateOf<String?>(null)
val coinHistoryOpen = mutableStateOf(false)

@Composable
fun coinReason(kind: String): String = when {
    kind.startsWith("buy:") -> ITEMS.firstOrNull { it.id == kind.removePrefix("buy:") }?.let { "🛍️ " + itemName(it) } ?: kind
    else -> stringArrayResource(R.array.coin_reasons)[listOf("fast", "streak", "workout", "water", "steps", "weight", "couples", "team", "stairs", "games", "reading", "habit", "habits", "task").indexOf(kind).coerceAtLeast(0)]
}

/** Every carrot earned and spent, newest first. */
@Composable
fun CoinHistory(s: AppState, onDismiss: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val rows = remember(s) { (coinLedger(s, zone) + spendLedger(s)).sortedByDescending { it.at } }
    val fmt = dayFmt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.carrot_history) + "  🥕 ${coins(s, zone)}") },
        text = {
            if (rows.isEmpty()) Text(stringResource(R.string.carrot_history_empty))
            else LazyColumn(Modifier.height(420.dp)) {
                items(rows.size) { i ->
                    val e = rows[i]
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(coinReason(e.kind))
                            Text(if (e.at == 0L) stringResource(R.string.earlier) else fmt.format(java.time.Instant.ofEpochMilli(e.at).atZone(zone)) + " " + fmtClock(e.at, zone),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text((if (e.n > 0) "+" else "") + e.n, fontWeight = FontWeight.Bold,
                            color = if (e.n > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** A short happy vibration (ticks, fasts, unlocks). */
fun buzz(ms: Long = 30) {
    runCatching {
        App.instance.getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
