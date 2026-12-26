package com.cavylife

import java.time.Instant
import java.time.ZoneId

enum class Mood { CALM, PEEKISH, RUMBLING, DETERMINED, GLOWING }

/** [angry] is only on screen for a few seconds after too many pokes; it isn't stored. */
/** [shape] 0 slim .. 4 chubby, from BMI (2 = middle). */
/** [headband] while exercising; [trophy] right after a personal record. */
data class CavyLook(
    val mood: Mood, val thirsty: Boolean, val cheeks: Float, val fur: Fur, val angry: Boolean = false, val shape: Int = 2,
    val headband: Boolean = false, val trophy: Boolean = false,
    val outfit: Map<String, String> = emptyMap(), // Slot name → wardrobe item id
    val scene: Boolean = false, // draw the background item (only where the cavy is the main picture)
    val fx: Set<String> = emptySet(), // 3D looks switched on (see CAVY_FX)
    val maker: CavyMaker = CavyMaker(), // breed, own colours, eyes, ears, nose
    val body: Boolean = false, // the little body behind the head (inside the app; widgets and notifications show the head)
    val tints: Map<String, Int> = emptyMap(), // item id -> chosen main colour (Settings.tints)
    val sleepy: Boolean = false, // night: eyes closed, zzz
    val puffed: Boolean = false, // poked far too much: puffed up and red
)

/** A moment of a 3D move: [yaw] -1..1 head turned left/right, [hop] 0..1 off the ground, [munch] eating phase 0..1 (-1 = not eating), [food] 0 carrot, 1 lettuce, 2 bowl. */
/** The food the eating cavy holds at [ms]: it eats each for a time that fits it, carrot 5 min, lettuce 10, bowl 15, then again. */
fun foodAt(ms: Long): Int = ((ms / 60_000) % 30).let { if (it < 5) 0 else if (it < 15) 1 else 2 }.toInt()

data class Pose(val yaw: Float = 0f, val hop: Float = 0f, val munch: Float = -1f, val food: Int = 0, val facing: Float = 1f)

/** What the speech bubble says, most urgent first. */
enum class Feeling { ANGRY, TROPHY, THIRSTY, EATING, RELAXED, PEEKISH, HUNGRY, STRONG, GLOWING, SLEEPY }

fun feeling(l: CavyLook): Feeling = when {
    l.angry -> Feeling.ANGRY
    l.trophy -> Feeling.TROPHY
    l.sleepy -> Feeling.SLEEPY
    l.thirsty -> Feeling.THIRSTY
    l.headband -> Feeling.STRONG
    l.cheeks > 0f -> Feeling.EATING
    else -> when (l.mood) {
        Mood.CALM -> Feeling.RELAXED; Mood.PEEKISH -> Feeling.PEEKISH; Mood.RUMBLING -> Feeling.HUNGRY
        Mood.DETERMINED -> Feeling.STRONG; Mood.GLOWING -> Feeling.GLOWING
    }
}

/**
 * Snout pokes in a row (each under 5 s after the last) make the cavy crosser and crosser: 3 annoyed, 6 teeth chatter,
 * 9 puffed up and red, 12 turns its back and ignores you. A pause of 5 s calms it down.
 */
fun pokeLevel(pokes: List<Long>): Int {
    var n = 0; var last = Long.MIN_VALUE / 2
    for (p in pokes.sorted()) { n = if (p - last > 5_000) 1 else n + 1; last = p }
    return when { n >= 12 -> 4; n >= 9 -> 3; n >= 6 -> 2; n >= 3 -> 1; else -> 0 }
}

/** Night (23:00-06:00): the cavy sleeps. Lunch and dinner hours: it wheeks for food. Morning: a stretch and a yawn. */
fun sleepyHour(h: Int) = h >= 23 || h < 6
fun mealHour(h: Int) = h == 12 || h == 13 || h == 19 || h == 20
fun morningHour(h: Int) = h in 6..9

/** 6 snout pokes within 4 seconds is too many. */
fun tooManyPokes(pokes: List<Long>, now: Long) = pokes.count { now - it <= 4_000 } >= 6

fun cavyLook(s: AppState, now: Long, zone: ZoneId): CavyLook {
    val f = s.activeFast
    val mood = if (f == null) Mood.CALM else when (stageAt(elapsedMin(f, now))) {
        Stage.FED, Stage.SUGAR_DROP -> Mood.CALM
        Stage.GLYCOGEN -> Mood.PEEKISH
        Stage.FAT_BURN -> Mood.RUMBLING
        Stage.KETOSIS, Stage.DEEP_KETOSIS -> Mood.DETERMINED
        else -> Mood.GLOWING
    }
    return CavyLook(mood, thirsty(s, now, zone), if (f == null) cheeks(s, now) else 0f, s.profile?.fur ?: Fur.GINGER, shape = cavyShape(s),
        headband = s.activeWorkout != null, outfit = s.wear, fx = s.settings.cavyFx, maker = s.settings.maker, tints = s.settings.tints,
        sleepy = s.activeWorkout == null && sleepyHour(Instant.ofEpochMilli(now).atZone(zone).hour))
}

/** Behind by more than a quarter of the daily target, compared to an even spread from waking up to 2 h before bed. Never in those last 2 h. */
private fun thirsty(s: AppState, now: Long, zone: ZoneId): Boolean {
    val t = Instant.ofEpochMilli(now).atZone(zone)
    val minute = t.hour * 60 + t.minute
    val from = s.settings.awakeFromMin
    val to = waterEndMin(s)
    if (minute < from || minute >= to || !s.has(Module.WATER)) return false
    val share = ((minute - from).toFloat() / (to - from)).coerceAtMost(1f)
    val target = waterTargetMl(s)
    return waterTodayMl(s.drinks, now, zone) < share * target - 0.25f * target
}

/** Cheeks are full right after a meal is logged and empty over [MUNCH_MS]. */
const val MUNCH_MS = 20 * 60_000L

private fun cheeks(s: AppState, now: Long): Float {
    val last = s.meals.filter { it.at <= now }.maxByOrNull { it.at } ?: return 0f
    return (1f - (now - last.at).toFloat() / MUNCH_MS).coerceIn(0f, 1f)
}

/** Body size: chosen in Make your cavy, or from BMI. */
fun cavyShape(s: AppState) = s.settings.maker.size.takeIf { it in 0..4 } ?: shapeOf(s, null)
