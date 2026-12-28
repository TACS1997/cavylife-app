package com.cavylife

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Where an item goes on the cavy. */
enum class Slot { HAT, FACE, NECK, BG, TOY }

/** A wardrobe item: bought for [price] carrot coins, or unlocked by [badge]. */
data class Item(val id: String, val slot: Slot, val price: Int = 0, val badge: String? = null)

val ITEMS = listOf(
    Item("party_hat", Slot.HAT, badge = "first_fast"), Item("beanie", Slot.HAT, 40), Item("chef_hat", Slot.HAT, 50),
    Item("flower_crown", Slot.HAT, 70), Item("cowboy_hat", Slot.HAT, 90), Item("witch_hat", Slot.HAT, 110), Item("crown", Slot.HAT, badge = "streak_30"),
    Item("glasses", Slot.FACE, 30), Item("sunglasses", Slot.FACE, 60), Item("monocle", Slot.FACE, 90), Item("star_glasses", Slot.FACE, badge = "fasts_50"),
    Item("bow_tie", Slot.NECK, 30), Item("scarf", Slot.NECK, 45), Item("bandana", Slot.NECK, 55), Item("pearls", Slot.NECK, 100),
    Item("medal", Slot.NECK, badge = "workouts_25"),
    Item("meadow", Slot.BG, 60), Item("kitchen", Slot.BG, 90), Item("beach", Slot.BG, 120), Item("space", Slot.BG, 150),
    Item("hay_house", Slot.BG, badge = "water_30"),
    Item("ball", Slot.TOY, 30), Item("carrot_pillow", Slot.TOY, 50), Item("tunnel", Slot.TOY, 80), Item("bird", Slot.TOY, badge = "steps_30"),
    // Seasonal
    Item("santa_hat", Slot.HAT, 80), Item("antlers", Slot.HAT, 70), Item("pumpkin_hat", Slot.HAT, 70), Item("bunny_ears", Slot.HAT, 60),
    Item("snow", Slot.BG, 100), Item("autumn", Slot.BG, 100),
    // Sporty
    Item("cap", Slot.HAT, 40), Item("sweatband", Slot.HAT, 35), Item("whistle", Slot.NECK, 40), Item("dumbbell", Slot.TOY, 60),
    Item("gym", Slot.BG, 110), Item("stopwatch", Slot.TOY, badge = "early_bird"),
    // Cute and food
    Item("strawberry_hat", Slot.HAT, 60), Item("lettuce_scarf", Slot.NECK, 45), Item("bell_collar", Slot.NECK, 50), Item("cucumber", Slot.TOY, 40),
    Item("flower_field", Slot.BG, badge = "sleep_30"), Item("rainbow_glasses", Slot.FACE, 70),
    // Fancy
    Item("top_hat", Slot.HAT, badge = "hours_1000"), Item("ear_bow", Slot.HAT, 55), Item("heart_glasses", Slot.FACE, 60),
    Item("gold_chain", Slot.NECK, badge = "fasts_100"), Item("castle", Slot.BG, badge = "streak_100"), Item("teddy", Slot.TOY, badge = "pokes_100"),
)

/** Numbers the badges are measured on. */
data class Stats(
    val goalFasts: Int, val bestStreak: Int, val fastHours: Int, val workouts: Int, val prs: Int,
    val waterDays: Int, val stepDays: Int, val weighIns: Int,
    val sleepNights: Int = 0, val lostKg: Int = 0, val meals: Int = 0, val longestFastH: Int = 0, val earlyWorkouts: Int = 0,
    val couples: Int = 0, val coupleWeeks: Int = 0, val flights: Int = 0,
    val pokes: Int = 0, val openDays: Int = 0, val tried: Int = 0, val vip: Int = 0, val shares: Int = 0, val medStreak: Int = 0,
)

/** An achievement: [emoji], reached when [value] of the stats gets to [target]. A [secret] one shows only a hint until earned. */
data class Badge(val id: String, val emoji: String, val target: Int, val secret: Boolean = false, val value: (Stats) -> Int)

val BADGES = listOf(
    Badge("first_fast", "🎉", 1) { it.goalFasts }, Badge("fasts_10", "⏳", 10) { it.goalFasts }, Badge("fasts_50", "🌟", 50) { it.goalFasts },
    Badge("streak_3", "🔥", 3) { it.bestStreak }, Badge("streak_7", "🔥", 7) { it.bestStreak }, Badge("streak_30", "👑", 30) { it.bestStreak },
    Badge("hours_100", "💯", 100) { it.fastHours }, Badge("hours_500", "🏔️", 500) { it.fastHours },
    Badge("first_workout", "🏋️", 1) { it.workouts }, Badge("workouts_10", "💪", 10) { it.workouts }, Badge("workouts_25", "🏅", 25) { it.workouts },
    Badge("workouts_100", "🦾", 100) { it.workouts }, Badge("first_pr", "🏆", 1) { it.prs }, Badge("prs_10", "🏆", 10) { it.prs },
    Badge("water_7", "💧", 7) { it.waterDays }, Badge("water_30", "🌊", 30) { it.waterDays },
    Badge("steps_7", "👟", 7) { it.stepDays }, Badge("steps_30", "🐦", 30) { it.stepDays }, Badge("weigh_10", "⚖️", 10) { it.weighIns },
    // Bigger milestones
    Badge("fasts_100", "💎", 100) { it.goalFasts }, Badge("fasts_250", "🏛️", 250) { it.goalFasts }, Badge("hours_1000", "🕰️", 1000) { it.fastHours },
    Badge("streak_60", "☄️", 60) { it.bestStreak }, Badge("streak_100", "🏰", 100) { it.bestStreak }, Badge("workouts_250", "🏟️", 250) { it.workouts },
    Badge("water_100", "🐳", 100) { it.waterDays }, Badge("steps_100", "🗺️", 100) { it.stepDays },
    // New areas
    Badge("sleep_7", "😴", 7) { it.sleepNights }, Badge("sleep_30", "🌙", 30) { it.sleepNights },
    Badge("lost_1", "🪶", 1) { it.lostKg }, Badge("lost_5", "🎈", 5) { it.lostKg }, Badge("lost_10", "🦋", 10) { it.lostKg },
    Badge("meals_50", "🥗", 50) { it.meals }, Badge("fast_24", "🌅", 24) { it.longestFastH }, Badge("fast_36", "🌄", 36) { it.longestFastH },
    Badge("early_bird", "🐓", 1) { it.earlyWorkouts },
    // Fun and secret (a hint shows until earned)
    Badge("pokes_100", "👉", 100, secret = true) { it.pokes }, Badge("opens_30", "📅", 30, secret = true) { it.openDays },
    Badge("tried_10", "👗", 10, secret = true) { it.tried }, Badge("vip", "⭐", 1, secret = true) { it.vip },
    Badge("shares_5", "📣", 5, secret = true) { it.shares },
    Badge("meds_7", "💊", 7) { it.medStreak },
    // Together
    Badge("couples_1", "💞", 1) { it.couples }, Badge("couples_10", "💑", 10) { it.couples }, Badge("couple_weeks_4", "🗓️", 4) { it.coupleWeeks },
    // Stairs
    Badge("stairs_100", "🪜", 100) { it.flights }, Badge("stairs_1000", "🏙️", 1000) { it.flights },
)

/** The same challenge together ("100 hours", "500 hours", "1000 hours"), smallest goal first; families in the order they first appear. */
fun badgeOrder(list: List<Badge>): List<Badge> {
    fun family(b: Badge) = when (b.id) { "first_fast" -> "fasts"; "first_workout" -> "workouts"; "first_pr" -> "prs"; else -> b.id.substringBeforeLast('_') }
    return list.groupBy(::family).values.flatMap { g -> g.sortedBy { it.target } }
}

/** Items whose main colour can be changed (free once owned); SWATCHES are the colours offered. */
val TINTABLE = setOf("party_hat", "beanie", "cowboy_hat", "witch_hat", "santa_hat", "cap", "sweatband", "top_hat", "ear_bow",
    "glasses", "sunglasses", "bow_tie", "scarf", "bandana", "bell_collar")
val SWATCHES = listOf(0xFFE8505B, 0xFFF28C28, 0xFFFFC93C, 0xFF6BC57A, 0xFF3CBFA8, 0xFF4DA8E8, 0xFF3D5AB8, 0xFFA48BD8,
    0xFFF27BA8, 0xFF9C6B3F, 0xFF2B2118, 0xFFF4F1EA).map { it.toInt() }

private fun day(at: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

/** Days the water target was reached (today's target for every day). */
private fun waterDays(s: AppState, zone: ZoneId): Set<LocalDate> {
    val target = waterTargetMl(s)
    return s.drinks.groupBy { day(it.at, zone) }.filterValues { d -> d.sumOf { it.ml } >= target }.keys
}

private fun stepDays(s: AppState): Int = s.stepCounts.values.count { it >= s.settings.stepGoal }

/** New records: sets that beat every earlier finished workout's best for that exercise. */
private fun prCount(s: AppState): Int {
    var n = 0
    val best = mutableMapOf<String, SetLog>()
    for (w in s.workouts.filter { it.end != null }.sortedBy { it.start }) for (st in w.steps.filter { it.kind == "main" }) {
        val top = st.sets.filter { it.done && !it.warm }.maxWithOrNull(compareBy({ it.kg }, { it.reps })) ?: continue
        val b = best[st.exId]
        if (b != null && (top.kg > b.kg || (top.kg == b.kg && top.reps > b.reps))) n++
        if (b == null || top.kg > b.kg || (top.kg == b.kg && top.reps > b.reps)) best[st.exId] = top
    }
    return n
}

fun stats(s: AppState, now: Long, zone: ZoneId) = Stats(
    goalFasts = s.fasts.count(::reachedGoal), bestStreak = streak(s, now, zone).best,
    fastHours = (s.fasts.filter { it.end != null }.sumOf { it.end!! - it.start } / 3_600_000L).toInt(),
    workouts = s.workouts.count { it.end != null && it.counts() && it.activity != Activity.STAIRS }, prs = prCount(s),
    waterDays = waterDays(s, zone).size, stepDays = stepDays(s), weighIns = s.weights.size,
    sleepNights = nights(s.sleeps, zone).count { it.minutes >= 7 * 60 }, lostKg = lostKg(s), meals = s.meals.size,
    longestFastH = (s.fasts.filter { it.end != null }.maxOfOrNull { it.end!! - it.start } ?: 0L).let { (it / 3_600_000L).toInt() },
    earlyWorkouts = s.workouts.count { it.end != null && it.counts() && it.activity != Activity.STAIRS && Instant.ofEpochMilli(it.end).atZone(zone).hour < 8 },
    couples = s.workouts.count { it.end != null && it.partner != null }, coupleWeeks = coupleStreak(s, now, zone),
    flights = s.workouts.filter { it.activity == Activity.STAIRS && it.end != null }.sumOf { it.flights },
    pokes = s.settings.pokes, openDays = s.settings.openDays, tried = s.settings.tried.size, vip = if (s.settings.vip) 1 else 0, shares = s.settings.shares, medStreak = medStreak(s, now, zone),
)

/** Whole kilos lost: the first weigh-in down to the lowest one since. */
private fun lostKg(s: AppState): Int {
    val w = s.weights.sortedBy { it.at }
    val first = w.firstOrNull() ?: return 0
    return (first.kg - w.minOf { it.kg }).toInt()
}

fun earnedBadges(st: Stats) = BADGES.filter { it.value(st) >= it.target }.map { it.id }.toSet()

/** One line of the carrot history: when, how many (spent is negative) and why ("fast", "streak", "workout", "water", "steps", "weight", "buy:<item>"). */
/** [key] stays the same when the thing behind it is edited (fast id, workout id, day), so a popup never repeats. */
data class CoinEntry(val at: Long, val n: Int, val kind: String, val key: String = "$kind@$at")

/** Every carrot earned, worked out from history (see design doc 15), so edits stay fair. */
fun coinLedger(s: AppState, zone: ZoneId, now: Long = System.currentTimeMillis()): List<CoinEntry> {
    val out = mutableListOf<CoinEntry>()
    val goal = s.fasts.filter(::reachedGoal).sortedBy { it.end }
    for ((i, f) in goal.withIndex()) {
        out += CoinEntry(f.end!!, 10, "fast", "fast@${f.id}")
        // Continues a streak: the previous goal fast ended the day before (or the same day).
        val prev = goal.getOrNull(i - 1)
        if (prev != null && !day(prev.end!!, zone).isBefore(day(f.end, zone).minusDays(1))) out += CoinEntry(f.end, 5, "streak", "streak@${f.id}")
    }
    for (w in s.workouts) if (w.end != null && w.counts() && w.activity != Activity.STAIRS) out += CoinEntry(w.end, 8, "workout", "workout@${w.id}")
    // Stairs: the entry that reached the daily stairs goal.
    for ((dd, d) in s.workouts.filter { it.activity == Activity.STAIRS }.groupBy { day(it.start, zone) }) {
        var sum = 0
        d.sortedBy { it.start }.firstOrNull { sum += it.flights; sum >= s.settings.stairsGoal }?.let { out += CoinEntry(it.end ?: it.start, 3, "stairs", "stairs@$dd") }
    }
    // Together: a bonus for the couples workout, another when both finished every set.
    for (w in s.workouts) if (w.end != null && w.partner != null) {
        out += CoinEntry(w.end, 5, "couples", "couples@${w.id}")
        if (couplesResult(s, w).teamGoal) out += CoinEntry(w.end, 5, "team", "team@${w.id}")
    }
    // Water: the drink that reached the target that day.
    val target = waterTargetMl(s)
    for ((dd, d) in s.drinks.groupBy { day(it.at, zone) }) {
        var sum = 0
        d.sortedBy { it.at }.firstOrNull { sum += it.ml; sum >= target }?.let { out += CoinEntry(it.at, 3, "water", "water@$dd") }
    }
    // Reading: the entry that reached the day's page goal.
    for ((dd, d) in s.reads.groupBy { day(it.at, zone) }) {
        var sum = 0
        d.sortedBy { it.at }.firstOrNull { sum += it.pages; sum >= s.settings.readGoal }?.let { out += CoinEntry(it.at, 3, "reading", "reading@$dd") }
    }
    // Habits: 1 each, up to 5 a day; 3 more when every habit of the day is done.
    for (m in paidMarks(s.habits)) out += CoinEntry(m.at, 1, "habit", "habit@${m.habit}@${m.day}")
    for ((id, at) in paidTasks(s.tasks, zone)) out += CoinEntry(at, 1, "task", "task@$id")
    for ((d, at) in s.habits.full) out += CoinEntry(at, 3, "habits", "habits@$d")
    for ((d, n) in s.stepCounts) if (n >= s.settings.stepGoal)
        out += CoinEntry(minOf(LocalDate.parse(d).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1, now), 3, "steps", "steps@$d")
    for (w in s.weights) out += CoinEntry(w.at, 1, "weight")
    // Mini games: up to 10 a day.
    for ((d, n) in s.settings.tama.carrots) if (n > 0)
        out += CoinEntry(s.settings.tama.carrotAt[d] ?: LocalDate.parse(d).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), n, "games", "games@$d")
    return out.sortedByDescending { it.at }
}

fun coinsEarned(s: AppState, zone: ZoneId): Int = coinLedger(s, zone).sumOf { it.n }

/** Purchases as negative lines (older ones have no date: 0). */
fun spendLedger(s: AppState) = ITEMS.filter { it.id in s.owned && it.price > 0 && it.id !in s.settings.levelSwaps.values }.map { CoinEntry(s.boughtAt[it.id] ?: 0, -it.price, "buy:${it.id}") }

/** Ledger lines not shown in a popup yet. */
fun newEntries(ledger: List<CoinEntry>, seen: Set<String>) = ledger.filter { it.key !in seen }

fun coinsSpent(s: AppState) = ITEMS.filter { it.id in s.owned && it.price > 0 && it.id !in s.settings.levelSwaps.values }.sumOf { it.price }

fun coins(s: AppState, zone: ZoneId): Int {
    // The coin chip on Home redraws every second: same state (it never changes in place) = same answer, no recount.
    coinCache?.let { (st, z, n) -> if (st === s && z == zone) return n }
    return (coinsEarned(s, zone) - coinsSpent(s)).coerceAtLeast(0).also { coinCache = Triple(s, zone, it) }
}
@Volatile private var coinCache: Triple<AppState, ZoneId, Int>? = null

/** An item can be worn when bought, when its badge is earned, or while VIP (the easter egg). */
fun unlocked(s: AppState, item: Item, earned: Set<String>, level: Int = 0) = s.settings.vip || item.id in s.owned || (item.badge != null && item.badge in earned) ||
    LEVEL_ITEMS[item.id]?.let { level >= it } == true

/** VIP on or off; turning it off takes off anything worn that is not really unlocked. */
fun setVip(s: AppState, on: Boolean, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): AppState {
    var v = s.copy(settings = s.settings.copy(vip = on))
    if (on) return v
    val fur = v.profile?.fur
    if (fur != null && fur in VIP_FURS) // back to the coat worn before (or the closest plain one)
        v = v.copy(profile = v.profile.copy(fur = v.settings.prevFur?.takeIf { it !in VIP_FURS } ?: if (fur == Fur.NELITO) Fur.BLACK_WHITE else Fur.TRICOLOUR))
    val earned = earnedBadges(stats(v, now, zone))
    return v.copy(wear = v.wear.filterValues { id -> ITEMS.firstOrNull { it.id == id }?.let { unlocked(v, it, earned, levelOf(xp(v, zone)).n) } ?: false })
}

/** Buys [item] if there are enough coins; otherwise the state is unchanged. */
fun buy(s: AppState, item: Item, zone: ZoneId, now: Long = System.currentTimeMillis()): AppState =
    if (item.price > 0 && item.id !in s.owned && coins(s, zone) >= item.price) s.copy(owned = s.owned + item.id, boughtAt = s.boughtAt + (item.id to now)) else s

/** Puts [item] on (or takes it off when already worn). */
fun wearToggle(s: AppState, item: Item): AppState =
    s.copy(wear = if (s.wear[item.slot.name] == item.id) s.wear - item.slot.name else s.wear + (item.slot.name to item.id))

/** Badges earned that have no date yet: they are new (the caller celebrates them and stores the date). */
fun newBadges(s: AppState, earned: Set<String>) = earned - s.badgeDates.keys
