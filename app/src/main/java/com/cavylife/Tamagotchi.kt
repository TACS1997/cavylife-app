package com.cavylife

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// =====================================================================================
// Tamagotchi mode: the whole app as a pixel pet device. Caring for the cavy = logging.
// In: 10 taps on Home in the bottom bar within 4 s. Out: SETUP > Back to normal app, or 10 taps on SETUP.
// =====================================================================================

/** Everything the pet device remembers: its look, its icons, sounds, and the mini-game carrots and best scores. */
data class TamaSet(
    val on: Boolean = false, val shape: String = "egg", val shell: String = "pink", val lcd: String = "green", val px: Int = 3,
    val scene: String = "meadow", val dots: Boolean = true, val icons: List<String> = TAMA_ICONS_DEFAULT,
    val beeps: Boolean = true, val buzz: Boolean = true,
    val best: Map<String, Int> = emptyMap(), // game id -> best score
    val carrots: Map<String, Int> = emptyMap(), val carrotAt: Map<String, Long> = emptyMap(), // ISO day -> carrots won in games (max 10), last win
) {
    fun json(): JSONObject = JSONObject().put("on", on).put("shape", shape).put("shell", shell).put("lcd", lcd).put("px", px).put("scene", scene)
        .put("dots", dots).put("icons", org.json.JSONArray(icons)).put("beeps", beeps).put("buzz", buzz)
        .put("best", JSONObject(best)).put("carrots", JSONObject(carrots)).put("carrotAt", JSONObject(carrotAt))

    companion object {
        fun from(o: JSONObject?): TamaSet {
            if (o == null) return TamaSet()
            val d = TamaSet()
            fun ints(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.getInt(it) } } ?: emptyMap()
            val icons = o.optJSONArray("icons")?.let { a -> (0 until a.length()).map { a.getString(it) } }?.filter { it in TAMA_ICONS }
            return TamaSet(o.optBoolean("on", d.on), o.optString("shape", d.shape), o.optString("shell", d.shell), o.optString("lcd", d.lcd),
                o.optInt("px", d.px).coerceIn(2, 4), o.optString("scene", d.scene), o.optBoolean("dots", d.dots),
                icons?.takeIf { it.size == 8 } ?: d.icons, o.optBoolean("beeps", d.beeps), o.optBoolean("buzz", d.buzz),
                ints("best"), ints("carrots"), o.optJSONObject("carrotAt")?.let { m -> m.keys().asSequence().associateWith { m.getLong(it) } } ?: emptyMap())
        }
    }
}

val TAMA_ICONS_DEFAULT = listOf("feed", "drink", "meds", "weigh", "train", "stats", "games", "setup")
val TAMA_ICONS = listOf("feed", "drink", "meds", "weigh", "train", "sleep", "stats", "games", "setup", "day", "sugar")
val TAMA_SHAPES = listOf("egg", "round", "square")
val TAMA_SHELLS = linkedMapOf(
    "pink" to listOf(0xFFFFD6E6, 0xFFF39BBD, 0xFFD96A98), "mint" to listOf(0xFFDCFFE9, 0xFF8FDCB0, 0xFF4FAE7D),
    "sky" to listOf(0xFFE0F2FF, 0xFF8CC8F2, 0xFF4F93CF), "lilac" to listOf(0xFFF0E4FF, 0xFFC3A3F0, 0xFF8F6AD0),
    "black" to listOf(0xFF6A6A72, 0xFF2C2C33, 0xFF141418), "clear" to listOf(0xEEFFFFFF, 0xCCD7E8F0, 0xBBA9C3D2),
    "glitter" to listOf(0xFFFFD6F0, 0xFFE58BD0, 0xFFA95CC0),
)
val TAMA_LCDS = linkedMapOf("green" to (0xFFC9D8A4 to 0xFF2F3A1F), "grey" to (0xFFCFD3C9 to 0xFF26282A), "blue" to (0xFFA9CFE6 to 0xFF10304A),
    "amber" to (0xFFF2CD7A to 0xFF4A2A00), "pink" to (0xFFF6D2DE to 0xFF4A1830))
val TAMA_SCENES = listOf("none", "meadow", "room", "night")
fun lcdPaper(lcd: String) = Color((TAMA_LCDS[lcd] ?: TAMA_LCDS.getValue("green")).first)
fun lcdInk(lcd: String) = Color((TAMA_LCDS[lcd] ?: TAMA_LCDS.getValue("green")).second)

fun setTama(f: (TamaSet) -> TamaSet) = App.store.update { it.copy(settings = it.settings.copy(tama = f(it.settings.tama))) }

/** SETUP menus that preview as the cursor moves (A or a tap) and save only on B. */
val PREVIEW_MENUS = setOf("shape", "shell", "lcd", "px", "scene")
fun previewKeys(menu: String): List<String> = when (menu) {
    "shape" -> TAMA_SHAPES; "shell" -> TAMA_SHELLS.keys.toList(); "lcd" -> TAMA_LCDS.keys.toList(); "px" -> listOf("2", "3", "4"); "scene" -> TAMA_SCENES
    else -> emptyList()
}
fun previewCur(t: TamaSet, menu: String) = when (menu) { "shape" -> t.shape; "shell" -> t.shell; "lcd" -> t.lcd; "px" -> t.px.toString(); "scene" -> t.scene; else -> "" }
/** The look on screen: the saved one, or the one under the cursor in a look menu. */
fun tamaPreview(t: TamaSet, view: String, top: Pair<String, Int>?): TamaSet {
    if (view != "setup" || top == null || top.first !in PREVIEW_MENUS) return t
    val keys = previewKeys(top.first)
    val k = keys[top.second % keys.size]
    return when (top.first) { "shape" -> t.copy(shape = k); "shell" -> t.copy(shell = k); "lcd" -> t.copy(lcd = k); "px" -> t.copy(px = k.toInt()); else -> t.copy(scene = k) }
}

// ---------------- the secret way in and out ----------------

/** True on the [need]th tap within [windowMs] (then starts counting again). */
class Taps(private val need: Int = 10, private val windowMs: Long = 4_000) {
    private val at = ArrayDeque<Long>()
    fun tap(now: Long): Boolean {
        at.addLast(now)
        while (at.isNotEmpty() && now - at.first() > windowMs) at.removeFirst()
        if (at.size >= need) { at.clear(); return true }
        return false
    }
}
val homeTaps = Taps()
val setupTaps = Taps()

/** Switch the whole app to the pet device or back, with a buzz and a little tune. */
fun switchTama(on: Boolean) {
    setTama { it.copy(on = on) }
    TamaUi.reset()
    if (on) { TamaUi.say(App.instance.getString(R.string.tm_hello)); TamaUi.happy() }
    buzz(if (on) 120 else 60)
    Beep.tune(on)
}

// ---------------- sound + buzz (never on silent) ----------------

object Beep {
    private val tg by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull() }
    private fun ok() = App.store.state.value.settings.tama.beeps &&
        App.instance.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_NORMAL
    fun key(b: Char) { if (ok()) runCatching { tg?.startTone(when (b) { 'A' -> ToneGenerator.TONE_DTMF_1; 'B' -> ToneGenerator.TONE_DTMF_5; else -> ToneGenerator.TONE_DTMF_9 }, 45) } }
    fun good() { if (ok()) runCatching { tg?.startTone(ToneGenerator.TONE_PROP_ACK, 160) } }
    fun bad() { if (ok()) runCatching { tg?.startTone(ToneGenerator.TONE_PROP_NACK, 200) } }
    fun tune(up: Boolean) { if (ok()) runCatching { tg?.startTone(if (up) ToneGenerator.TONE_CDMA_CONFIRM else ToneGenerator.TONE_PROP_PROMPT, 400) } }
}
fun tamaBuzz(ms: Long = 20) { if (App.store.state.value.settings.tama.buzz) buzz(ms) }

// ---------------- needs: worked out from what you logged; they drop gently, never sick, never dead ----------------

data class Needs(val water: Int, val meds: Int, val sleep: Int, val fit: Int, val food: Int) {
    val average get() = (water + meds + sleep + fit + food) / 5f
}
private fun hearts(r: Double) = when { r >= 0.95 -> 4; r >= 0.65 -> 3; r >= 0.35 -> 2; r > 0.0 -> 1; else -> 0 }

fun needs(s: AppState, now: Long, zone: ZoneId): Needs {
    val t = Instant.ofEpochMilli(now).atZone(zone)
    val hour = t.hour + t.minute / 60.0
    // Water: what you drank against the share of the target expected by now (08:00 to 22:00). No thirst before 09:00.
    val want = waterTargetMl(s) * ((hour - 8) / 14).coerceIn(0.1, 1.0)
    val water = if (!s.has(Module.WATER)) 4 else if (hour < 9) maxOf(3, hearts(waterTodayMl(s.drinks, now, zone) / want)) else hearts(waterTodayMl(s.drinks, now, zone) / want)
    // Medicine: the doses due so far today that were taken.
    val due = if (s.has(Module.MEDICINE)) dosesToday(s, now, zone).filter { (m, d) -> d <= now && !m.optional } else emptyList()
    val meds = if (due.isEmpty()) 4 else hearts(due.count { (m, d) -> doseLog(s, m.id, d)?.taken == true }.toDouble() / due.size)
    // Sleep: last night against 7.5 h.
    val night = if (s.has(Module.SLEEP)) lastNight(s.sleeps, now, zone) else null
    val sleep = night?.let { hearts(it.minutes / 450.0) } ?: 3
    // Fit: a workout in the last 2 days, else today's steps.
    val recent = s.workouts.any { it.end != null && it.end > now - 2 * 86_400_000L }
    val steps = s.stepCounts[t.toLocalDate().toString()] ?: 0
    val fit = if (!s.has(Module.EXERCISE) || recent) 4 else maxOf(1, hearts(steps / s.settings.stepGoal.coerceAtLeast(1).toDouble()))
    // Food never drops while you fast: the pet never asks you to eat.
    val food = if (s.activeFast != null) 4 else if (s.meals.any { it.at > now - 6 * 3_600_000L }) 4 else 3
    return Needs(water, meds, sleep, fit, food)
}

enum class PetLook { HAPPY, OK, THIRSTY, SLEEPY, MEDS, SAD }

fun petLook(n: Needs, hour: Int, lightsOff: Boolean, happy: Boolean) = when {
    happy -> PetLook.HAPPY
    lightsOff || hour >= 23 || hour < 6 || n.sleep <= 1 -> PetLook.SLEEPY
    n.water <= 1 -> PetLook.THIRSTY
    n.meds <= 1 -> PetLook.MEDS
    n.average < 2f -> PetLook.SAD
    else -> PetLook.OK
}

// ---------------- the screen's state (one device per app) ----------------

object TamaUi {
    var view by mutableStateOf("home")
    var sel by mutableIntStateOf(0) // highlighted icon
    var cur by mutableIntStateOf(0) // cursor in a list, or page
    var msg by mutableStateOf<String?>(null)
    var msgUntil by mutableLongStateOf(0L)
    var happyUntil by mutableLongStateOf(0L)
    var lightsOff by mutableStateOf(false)
    val stack = mutableStateListOf<Pair<String, Int>>() // SETUP menus: id + cursor
    var open by mutableStateOf<String?>(null) // a pixel page over the device
    var game by mutableStateOf<MiniGame?>(null)
    var slot by mutableIntStateOf(0) // CARE ICONS: which slot is being changed
    var mealAt by mutableLongStateOf(0L) // the meal just eaten (FEED > Eat now), to adjust it
    fun reset() { view = "home"; cur = 0; stack.clear(); open = null; game = null }
    fun say(text: String, ms: Long = 4_000) { msg = text; msgUntil = System.currentTimeMillis() + ms }
    fun happy(ms: Long = 2_500) { happyUntil = System.currentTimeMillis() + ms }
    fun go(v: String) { view = v; cur = 0 }
}

// ---------------- pixel sprites ----------------

val CAVY_PX = listOf("................", "..........ee....", "...bbbbbbbbbb...", "..qqqbbbbbbbbb..", ".qqqqbbbbbkbbb..", ".qqqqbbbbbbbbbp.",
    "qqqqqbbbbbbbbbb.", "qqqqbbbbbbbbbbb.", "qqqbbbbbbbbbbb..", ".qqbbbbbbbbbbb..", "..pp......pp....")
private val CAVY_CLOSED = CAVY_PX.mapIndexed { y, r -> if (y == 4) r.replace('k', 'b') else if (y == 5) r.substring(0, 9) + "kk" + r.substring(11) else r }
private val HAT_PX = mapOf(
    "cone" to listOf(".........h......", "........hhh.....", ".......hhhhh...."), "crown" to listOf("........y.y.y...", "........yyyyy..."),
    "band" to listOf(".......hhhhhh...", "......hhhhhhhh.."), "brim" to listOf("........hhhh....", "......hhhhhhhh.."),
)
val SPRITES = mapOf(
    "carrot" to listOf("..g.", ".gg.", "oooo", ".oo.", ".oo.", "..o."), "hay" to listOf(".hhhhhh.", "hhyhhyhh", "hhhhhhhh", "hyhhhyhh", "hhhhhhhh", ".hhhhhh."),
    "bird1" to listOf(".k....k.", "..k..k..", "...kk...", "..kkkk.."), "bird2" to listOf("........", "...kk...", "kkkkkkkk", "..kkkk.."),
    "leaf" to listOf("..gg", ".ggg", "gggg", "ggg.", "g..."), "pepper" to listOf(".g..", "rrr.", "rrrr", "rrrr", ".rr."),
    "candy" to listOf("m.mm.m", ".mmmm.", "m.mm.m"), "chips" to listOf("yyyy", "yxxy", "yyyy", "yxxy", "yyyy"),
    "cup" to listOf("..cccccc..", ".cccccccc.", ".cccccccc.", "cccccccccc", "cccccccccc", "cccccccccc", "cccccccccc", "cccccccccc"),
    "pellet" to listOf(".o.", "ooo", ".o."), "drop" to listOf(".B.", "BBB", "BBB", ".B."), "heart" to listOf("r.r", "rrr", ".r."),
    "bowl" to listOf("kkkkkkk", ".kkkkk."), "pill" to listOf("mmww", "mmww"),
)
private val SPRITE_COLOURS = mapOf('k' to Color(0xFF1E1A12), 'p' to Color(0xFFF0A890), 'r' to Color(0xFFE0455A), 'y' to Color(0xFFF2C230),
    'g' to Color(0xFF4F9A47), 'o' to Color(0xFFF08A24), 'h' to Color(0xFFD9B45A), 'm' to Color(0xFFE86FB0), 'x' to Color(0xFFC98A20),
    'c' to Color(0xFF8A5A3C), 'B' to Color(0xFF3A8FE0), 'w' to Color.White)

/** Your cavy's colours for the pixel pet: fur, back patch, ears. */
data class PixelCoat(val base: Color, val patch: Color, val ear: Color)
fun pixelCoatOf(s: AppState) = pixelCoat(s.profile?.fur ?: Fur.GINGER, s.settings.maker).let { (b, p, e) -> PixelCoat(Color(b), Color(p), Color(e)) }

/** The hat they wear, as a pixel shape and colour (worn items from the wardrobe). */
private fun hatOf(id: String?): Pair<List<String>, Color>? = when (id) {
    null -> null
    "crown" -> HAT_PX.getValue("crown") to Color(0xFFF2C230)
    "party_hat" -> HAT_PX.getValue("cone") to Color(0xFFE86FB0)
    "witch_hat" -> HAT_PX.getValue("cone") to Color(0xFF6A3FA0)
    "beanie" -> HAT_PX.getValue("band") to Color(0xFFD9443F)
    "chef_hat" -> HAT_PX.getValue("band") to Color.White
    "flower_crown" -> HAT_PX.getValue("band") to Color(0xFF4F9A47)
    else -> HAT_PX.getValue("brim") to Color(0xFF8A5A3C)
}

/** Draws pixel art: each char of [map] is one pixel of [cell] px, '.' is see-through. */
class Pix(val scope: DrawScope, val cell: Float, val ink: Color, val paper: Color) {
    fun dot(x: Float, y: Float, c: Color = ink, w: Float = 1f, h: Float = 1f) =
        scope.drawRect(c, Offset(Math.round(x) * cell, Math.round(y) * cell), Size(w * cell + 0.5f, h * cell + 0.5f))
    fun sprite(map: List<String>, x: Float, y: Float, flip: Boolean = false, colour: (Char) -> Color? = { SPRITE_COLOURS[it] ?: ink }) {
        for ((j, row) in map.withIndex()) for ((i, ch) in row.withIndex()) {
            if (ch == '.') continue
            val c = colour(ch) ?: continue
            dot(x + (if (flip) row.length - 1 - i else i), y + j, c)
        }
    }
    fun cavy(coat: PixelCoat, x: Float, y: Float, flip: Boolean, closed: Boolean = false, hat: String? = null, squash: Boolean = false) {
        val map = (if (closed) CAVY_CLOSED else CAVY_PX).let { if (squash) it.filterIndexed { i, _ -> i !in setOf(2, 6, 8) } else it }
        sprite(map, x, y + (if (squash) 3 else 0), flip) { ch ->
            when (ch) { 'b' -> coat.base; 'q' -> coat.patch; 'e' -> coat.ear; else -> SPRITE_COLOURS[ch] }
        }
        if (!squash) hatOf(hat)?.let { (m, c) -> sprite(m, x, y - m.size + 2, flip) { ch -> if (ch == 'y') Color(0xFFF2C230) else c } }
    }
}

/** The LCD background: ground line plus the chosen scene. Returns the ground row. */
fun Pix.scene(w: Int, h: Int, scene: String, night: Boolean): Int {
    scope.drawRect(paper)
    val ground = h - (h * 0.2f).toInt()
    dot(0f, ground.toFloat(), ink, w.toFloat(), 1f)
    when (scene) {
        "meadow" -> { for (i in 3 until w step 9) { dot(i.toFloat(), ground - 2f); dot(i + 1f, ground - 1f) }; if (!night) dot(w - 14f, 10f, Color(0xFFF2C230), 5f, 5f) }
        "room" -> { dot(10f, 12f, ink, 16f, 12f); dot(11f, 13f, paper, 6f, 4f); dot(19f, 13f, paper, 6f, 4f); dot(11f, 19f, paper, 6f, 4f); dot(19f, 19f, paper, 6f, 4f) }
    }
    if (scene == "night" || night) {
        for ((a, b) in listOf(12 to 10, 30 to 18, w - 30 to 8, w - 50 to 20, w / 2 to 12)) dot(a.toFloat(), b.toFloat())
        dot(w - 16f, 8f, ink, 4f, 4f); dot(w - 15f, 8f, paper, 3f, 3f)
    }
    return ground
}

// ---------------- pixel theme: every normal screen, LCD style ----------------

val PixelFont = FontFamily(Font(R.font.silkscreen))

@Composable
fun PixelTheme(lcd: String, content: @Composable () -> Unit) {
    val paper = lcdPaper(lcd); val ink = lcdInk(lcd)
    fun mix(f: Float) = lerp(paper, ink, f)
    val cs = lightColorScheme(
        primary = ink, onPrimary = paper, primaryContainer = mix(.28f), onPrimaryContainer = ink,
        secondary = ink, onSecondary = paper, secondaryContainer = mix(.18f), onSecondaryContainer = ink,
        tertiary = ink, onTertiary = paper, tertiaryContainer = mix(.18f), onTertiaryContainer = ink,
        background = paper, onBackground = ink, surface = paper, onSurface = ink, surfaceVariant = mix(.14f), onSurfaceVariant = ink,
        surfaceContainerLowest = paper, surfaceContainerLow = mix(.05f), surfaceContainer = mix(.09f), surfaceContainerHigh = mix(.13f),
        surfaceContainerHighest = mix(.18f), surfaceTint = ink, outline = ink, outlineVariant = mix(.45f),
        inverseSurface = ink, inverseOnSurface = paper, inversePrimary = paper,
        error = Color(0xFF8E1B1B), onError = paper, errorContainer = mix(.25f), onErrorContainer = Color(0xFF8E1B1B),
    )
    val t = MaterialTheme.typography
    fun TextStyle.p() = copy(fontFamily = PixelFont, fontWeight = FontWeight.Normal, fontSize = fontSize * 0.82f, lineHeight = lineHeight * 0.95f, letterSpacing = 0.sp, fontFeatureSettings = null)
    val type = t.copy(displayLarge = t.displayLarge.p(), displayMedium = t.displayMedium.p(), displaySmall = t.displaySmall.p(),
        headlineLarge = t.headlineLarge.p(), headlineMedium = t.headlineMedium.p(), headlineSmall = t.headlineSmall.p(),
        titleLarge = t.titleLarge.p(), titleMedium = t.titleMedium.p(), titleSmall = t.titleSmall.p(),
        bodyLarge = t.bodyLarge.p(), bodyMedium = t.bodyMedium.p(), bodySmall = t.bodySmall.p(),
        labelLarge = t.labelLarge.p(), labelMedium = t.labelMedium.p(), labelSmall = t.labelSmall.p())
    val sq = RoundedCornerShape(2.dp)
    CompositionLocalProvider(LocalAccentText provides ink, LocalSerious provides false) {
        MaterialTheme(colorScheme = cs, typography = type, shapes = Shapes(sq, sq, sq, sq, sq), content = content)
    }
}

/** A normal screen of the app, full size, in the pixel style. Back (or ◀) returns to the device. */
@Composable
fun PixelPage(lcd: String, title: String, onClose: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        PixelTheme(lcd) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.systemBarsPadding()) {
                    Row(Modifier.fillMaxWidth().clickable(onClick = onClose).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("◀ " + stringResource(R.string.tm_back) + "  ·  " + title.uppercase(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    HorizontalDivider(thickness = 3.dp, color = MaterialTheme.colorScheme.onSurface)
                    content(Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

// ---------------- the device ----------------

private val EggShape = GenericShape { size, _ ->
    val w = size.width; val h = size.height
    moveTo(w / 2, 0f)
    cubicTo(w * 0.93f, 0f, w, h * 0.42f, w, h * 0.62f); cubicTo(w, h * 0.9f, w * 0.8f, h, w / 2, h)
    cubicTo(w * 0.2f, h, 0f, h * 0.9f, 0f, h * 0.62f); cubicTo(0f, h * 0.42f, w * 0.07f, 0f, w / 2, 0f); close()
}
private val OvalShape = GenericShape { size, _ -> addOval(Rect(0f, 0f, size.width, size.height)) }

private val ICON_EMOJI = mapOf("feed" to "🍽️", "drink" to "💧", "meds" to "💊", "weigh" to "⚖️", "train" to "🏋️", "sleep" to "💤",
    "stats" to "📊", "games" to "🎮", "setup" to "⚙️", "day" to "📜", "sugar" to "🩸")

@Composable
fun iconLabel(id: String) = stringResource(when (id) {
    "feed" -> R.string.tm_i_feed; "drink" -> R.string.tm_i_drink; "meds" -> R.string.tm_i_meds; "weigh" -> R.string.tm_i_weigh
    "train" -> R.string.tm_i_train; "sleep" -> R.string.tm_i_sleep; "stats" -> R.string.tm_i_stats; "games" -> R.string.tm_i_games
    "setup" -> R.string.tm_i_setup; "day" -> R.string.tm_i_day; else -> R.string.tm_i_sugar
})

/** The whole app while Tamagotchi mode is on. [gamesOnly]: the games device opened from the normal app (no care icons). */
@Composable
fun TamaScreen(s: AppState, gamesOnly: Boolean = false, onClose: () -> Unit = {}) {
    val set = tamaPreview(s.settings.tama, TamaUi.view, TamaUi.stack.lastOrNull())
    val now = rememberNow()
    val zone = ZoneId.systemDefault()
    // Back: a game, a page or a menu first, then the home screen; on the home screen the system takes it (leaves the app).
    BackHandler(TamaUi.game != null) { TamaUi.game = null; TamaUi.go("games") }
    BackHandler(TamaUi.game == null && (TamaUi.view != "home" || gamesOnly)) { if (gamesOnly) onClose() else back(gamesOnly, onClose) }
    val shell = TAMA_SHELLS[set.shell] ?: TAMA_SHELLS.getValue("pink")
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFFBEFF5), Color(0xFFECD9E6)))), contentAlignment = Alignment.Center) {
        // The device is drawn to scale: the phone's font size setting must not make its labels spill out.
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
            val k = minOf(maxWidth.value / 350f, maxHeight.value / 690f)
            val shape = when (set.shape) { "round" -> OvalShape; "square" -> RoundedCornerShape(34.dp); else -> EggShape }
            Box(Modifier.requiredSize(330.dp, 670.dp).graphicsLayer(scaleX = k, scaleY = k)) {
                Box(Modifier.fillMaxSize().clip(shape).background(Brush.radialGradient(shell.map { Color(it) }, center = Offset(330f, 380f), radius = 1300f))
                    .border(2.dp, Color.White.copy(alpha = if (set.shell == "clear") 0.8f else 0.25f), shape))
                if (set.shell == "glitter") Glitter(Modifier.fillMaxSize().clip(shape))
                if (set.shell == "clear") Canvas(Modifier.fillMaxSize().clip(shape)) {
                    for (x in 0..size.width.toInt() step 46) drawRect(Color(0x228FB7A4), Offset(x.toFloat(), 0f), Size(5f, size.height))
                    for (y in 0..size.height.toInt() step 58) drawRect(Color(0x228FB7A4), Offset(0f, y.toFloat()), Size(size.width, 5f))
                }
                // Egg and round shells are narrow at the top: the top row sits lower and narrower so it stays inside.
                val curved = set.shape != "square"
                Column(Modifier.fillMaxSize().padding(top = if (curved) 116.dp else 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val icons = set.icons
                    if (!gamesOnly) IconRow(icons.take(4), 0, s, if (curved) 228.dp else 272.dp) else Spacer(Modifier.height(48.dp))
                    Box(Modifier.padding(vertical = 10.dp).size(270.dp, 236.dp).clip(RoundedCornerShape(16.dp)).border(6.dp, Color(0xFF5B3A50), RoundedCornerShape(16.dp))
                        .background(lcdPaper(set.lcd)).padding(6.dp)) {
                        Lcd(s, set, now, zone, gamesOnly, onClose)
                        if (set.dots) Canvas(Modifier.fillMaxSize()) {
                            val step = set.px * 2.dp.toPx() / 1.5f
                            val c = lcdPaper(set.lcd).copy(alpha = 0.35f)
                            var x = 0f; while (x < size.width) { drawRect(c, Offset(x, 0f), Size(1f, size.height)); x += step }
                            var y = 0f; while (y < size.height) { drawRect(c, Offset(0f, y), Size(size.width, 1f)); y += step }
                        }
                    }
                    if (!gamesOnly) IconRow(icons.drop(4), 4, s) else Spacer(Modifier.height(48.dp))
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Top) {
                        DevButton("A") { press(s, 'A', gamesOnly, onClose) }
                        DevButton("B", Modifier.padding(top = 22.dp)) { press(s, 'B', gamesOnly, onClose) }
                        DevButton("C") { press(s, 'C', gamesOnly, onClose) }
                    }
                    Text("CAVY·LIFE", Modifier.padding(top = 12.dp), fontFamily = PixelFont, fontSize = 11.sp, color = Color(0xAA5B3A50), letterSpacing = 2.sp)
                }
            }
        }
        }
    }
    TamaPages(s, set)
}

@Composable
private fun Glitter(modifier: Modifier) {
    val t by produceState(0) { while (true) { delay(120); value++ } }
    Canvas(modifier) {
        val r = java.util.Random(7)
        repeat(60) { i ->
            val x = r.nextFloat() * size.width; val y = r.nextFloat() * size.height
            val on = (i + t) % 9 < 5
            drawRect(if (i % 3 == 0) Color(0xFFFFE9A8) else Color.White, Offset(x, y), Size(if (on) 5f else 2f, if (on) 5f else 2f), alpha = if (on) 0.9f else 0.5f)
        }
    }
}

@Composable
private fun IconRow(ids: List<String>, from: Int, s: AppState, width: Dp = 272.dp) {
    Row(Modifier.width(width), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for ((j, id) in ids.withIndex()) {
            val i = from + j
            val sel = TamaUi.sel == i && TamaUi.view == "home"
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = if (sel) 0.85f else 0.5f))
                .border(2.dp, if (sel) Color(0xFF5B3A50) else Color.Transparent, RoundedCornerShape(12.dp))
                .clickable { tapIcon(s, i) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(ICON_EMOJI[id] ?: "?", fontSize = 18.sp)
                Text(iconLabel(id).uppercase(), fontFamily = PixelFont, fontSize = 8.sp, color = Color(0xFF3B2A33), maxLines = 1)
            }
        }
    }
}

@Composable
private fun DevButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(54.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFFFFE7A0), Color(0xFFF2B233)), center = Offset(50f, 40f), radius = 150f))
        .border(3.dp, Color(0xFFB97F12), CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, fontFamily = PixelFont, fontSize = 18.sp, color = Color(0xFF6B4A1A))
    }
}

// ---------------- what the icons and buttons do ----------------

fun tapIcon(s: AppState, i: Int) {
    val id = s.settings.tama.icons.getOrNull(i) ?: return
    TamaUi.sel = i; TamaUi.game = null; Beep.key('B'); tamaBuzz(10)
    if (id == "setup" && setupTaps.tap(System.currentTimeMillis())) { switchTama(false); return }
    when (id) {
        "drink" -> drink(s)
        "setup" -> { TamaUi.stack.clear(); TamaUi.stack.add("root" to 0); TamaUi.go("setup") }
        "sugar" -> TamaUi.open = "glucose"
        else -> TamaUi.go(id)
    }
}

private fun drink(s: AppState) {
    val ml = s.settings.glassMl
    App.store.update { addDrink(it, ml, System.currentTimeMillis()) }
    val st = App.store.state.value
    val zone = ZoneId.systemDefault()
    TamaUi.go("home"); TamaUi.happy(); Beep.good()
    TamaUi.say(App.instance.getString(R.string.tm_glug, ml, waterTodayMl(st.drinks, System.currentTimeMillis(), zone) / 1000f, waterTargetMl(st) / 1000f))
}

/** C: one step back. */
private fun back(gamesOnly: Boolean, onClose: () -> Unit) {
    when {
        TamaUi.view == "setup" && TamaUi.stack.size > 1 -> TamaUi.stack.removeAt(TamaUi.stack.lastIndex)
        TamaUi.view == "games" && gamesOnly -> onClose()
        TamaUi.view in setOf("search") -> TamaUi.go("feed")
        else -> TamaUi.go(if (gamesOnly) "games" else "home")
    }
}

class LcdMenu(val title: String, val items: List<Pair<String, () -> Unit>>, val hint: String)

fun press(s: AppState, b: Char, gamesOnly: Boolean, onClose: () -> Unit) {
    Beep.key(b); tamaBuzz(10)
    TamaUi.game?.let { g -> g.key(b); if (b == 'C' && g.over) { TamaUi.game = null; TamaUi.go("games") }; return }
    if (b == 'C') { back(gamesOnly, onClose); return }
    val v = TamaUi.view
    val menu = shownMenuNow()
    if (v == "home") {
        if (b == 'A') TamaUi.sel = (TamaUi.sel + 1) % 8 else tapIcon(s, TamaUi.sel)
        return
    }
    if (menu != null && menu.items.isNotEmpty()) {
        val n = menu.items.size
        if (v == "setup") {
            val (id, c) = TamaUi.stack.last()
            if (b == 'A') TamaUi.stack[TamaUi.stack.lastIndex] = id to (c + 1) % n else menu.items[c % n].second()
        } else {
            if (b == 'A') TamaUi.cur = (TamaUi.cur + 1) % n else menu.items[TamaUi.cur % n].second()
        }
        return
    }
    // Page views: A turns the page (or the second thing), B does the main thing.
    when (v) {
        "weigh" -> TamaUi.open = if (b == 'A') "wchart" else "weight"
        "sleep" -> if (b == 'A') TamaUi.lightsOff = !TamaUi.lightsOff else TamaUi.open = "sleep"
        "stats" -> if (b == 'A') TamaUi.cur = (TamaUi.cur + 1) % shownPagesNow().coerceAtLeast(1) else TamaUi.open = "progress"
        "day" -> if (b == 'B') TamaUi.open = "progress"
    }
}
