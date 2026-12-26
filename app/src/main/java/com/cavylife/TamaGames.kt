package com.cavylife

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

// =====================================================================================
// Mini games on the pet device: runner, catch the veggies, cups.
// Carrots: at most 10 a day from all games together. Best scores are kept.
// The game logic is plain Kotlin (tested); drawing is pixels on the LCD.
// =====================================================================================

val GAME_IDS = listOf("runner", "catch", "cups")

fun newGame(id: String, rnd: Random = Random.Default): MiniGame = when (id) {
    "catch" -> CatchGame(rnd); "cups" -> CupsGame(rnd); else -> RunnerGame(rnd)
}

/** A banner on the game screen: a string and its number, if any. */
data class Banner(val res: Int, val arg: Int? = null)

abstract class MiniGame(val id: String) {
    var w = 107; var h = 78
    private var sized = false
    var over = false; var score = 0; var carrots = 0
    var t = 0 // ticks of 30 ms
    var onCarrot: () -> Boolean = { true } // asks the app for a carrot (false at the daily cap)
    var onOver: (Int) -> Unit = {}
    fun size(width: Int, height: Int) { if (!sized || width != w || height != h) { w = width; h = height; sized = true; reset() } }
    fun ground() = h - (h * 0.2f).toInt()
    abstract fun reset()
    abstract fun step()
    private var acc = 0f
    /** [k] ticks of 30 ms went by since the last screen frame. Most games step whole ticks; the runner moves smoothly. */
    open fun advance(k: Float) { acc += k; while (acc >= 1f) { step(); acc -= 1f } }
    abstract fun key(b: Char)
    open fun tap(x: Float, y: Float) {}
    open fun drag(x: Float) {}
    abstract fun draw(p: Pix, set: TamaSet, coat: PixelCoat, hat: String?)
    abstract fun hud(): String
    abstract fun banner(): Banner?
    protected fun finish(final: Int) { over = true; score = final; onOver(final) }
}

// ---------------- 1. cavy runner: jump hay, duck birds, grab carrots; it speeds up ----------------

class RunnerGame(private val rnd: Random = Random.Default) : MiniGame("runner") {
    class Ob(var x: Float, val y: Float, val kind: String)
    var y = 0f; var vy = 0f; var duck = 0f; val obs = mutableListOf<Ob>(); var speed = 1.2f; private var dist = 0f
    private var clock = 0f; private var nextOb = 0f
    override fun reset() { y = 0f; vy = 0f; duck = 0f; obs.clear(); speed = 1.2f; dist = 0f; score = 0; over = false; carrots = 0; t = 0; clock = 0f; nextOb = 28f }
    override fun key(b: Char) {
        if (over) { if (b != 'C') reset(); return }
        if (b == 'C') { duck = 18f; if (y > 0f) vy = minOf(vy, -5f) } // ducking in the air drops fast
        else if (y == 0f) { vy = 3.4f; duck = 0f }
    }
    override fun tap(x: Float, y: Float) = key(if (y > h * 0.6f) 'C' else 'B')
    override fun step() = advance(1f)
    /** Moves by [k] ticks (a fraction at 60 or 120 Hz), so it glides with the screen instead of jumping every 30 ms. */
    override fun advance(k: Float) {
        if (over) return
        clock += k; t = clock.toInt(); dist += speed / 4 * k; score = dist.toInt(); speed += 0.0015f * k
        vy -= 0.22f * k; y = maxOf(0f, y + vy * k); if (y == 0f) vy = 0f
        if (duck > 0) duck -= k
        val g = ground()
        obs.forEach { it.x -= speed * 1.6f * k } // move first, then a new one starts at the edge
        if (clock >= nextOb) {
            nextOb += maxOf(28, (80 / speed).toInt())
            val r = rnd.nextFloat()
            val x = w - (clock - (nextOb - maxOf(28, (80 / speed).toInt()))) * speed * 1.6f // where it is by now, had it started on time
            obs += when { score > 60 && r < 0.3f -> Ob(x, g - 12f, "bird"); r < 0.55f -> Ob(x, g - 24f, "carrot"); else -> Ob(x, g - 6f, "hay") }
        }
        obs.removeAll { it.x < -10 }
        if (hit()) finish(score)
    }
    /** Collects carrots it touches; true if it ran into hay or a bird. */
    fun hit(): Boolean {
        val g = ground(); val cx = 14f
        val top = g - (if (duck > 0) 8 else 11) - y; val bottom = g - y
        for (o in obs.toList()) {
            val ow = if (o.kind == "carrot") 4 else 8
            val oh = when (o.kind) { "hay" -> 6; "bird" -> 4; else -> 6 }
            if (o.x < cx + 14 && o.x + ow > cx + 2 && o.y < bottom && o.y + oh > top) {
                if (o.kind == "carrot") { obs.remove(o); if (onCarrot()) carrots++ } else return true
            }
        }
        return false
    }
    override fun draw(p: Pix, set: TamaSet, coat: PixelCoat, hat: String?) {
        val g = p.scene(w, h, set.scene, false)
        for (o in obs) p.sprite(SPRITES.getValue(if (o.kind == "bird") (if (t % 10 < 5) "bird1" else "bird2") else o.kind), o.x, o.y)
        p.cavy(coat, 14f, g - 11f - y, false, hat = hat, squash = duck > 0)
    }
    override fun hud() = "🥕$carrots  $score"
    override fun banner() = if (over) Banner(R.string.tm_g_over, score) else if (t < 70) Banner(R.string.tm_g_runner) else null
}

// ---------------- 2. catch the veggies: move left/right, dodge junk food ----------------

class CatchGame(private val rnd: Random = Random.Default) : MiniGame("catch") {
    class Item(var x: Float, var y: Float, val kind: String, val junk: Boolean, val v: Float)
    var x = 0f; val items = mutableListOf<Item>(); var lives = 3
    override fun reset() { x = w / 2f - 8; items.clear(); lives = 3; score = 0; over = false; carrots = 0; t = 0 }
    override fun key(b: Char) {
        if (over) { if (b != 'C') reset(); return }
        if (b == 'A') x -= 8 else if (b == 'C') x += 8
        x = x.coerceIn(0f, w - 16f)
    }
    override fun drag(x: Float) { if (!over) this.x = (x - 8).coerceIn(0f, w - 16f) }
    override fun tap(x: Float, y: Float) = key(if (x < this.x + 8) 'A' else 'C')
    override fun step() {
        if (over) return
        t++
        if (t % maxOf(14, 40 - score / 3) == 0) {
            val junk = rnd.nextFloat() < 0.3f
            items += Item(4 + rnd.nextFloat() * (w - 12), 10f, if (junk) (if (rnd.nextBoolean()) "candy" else "chips") else listOf("carrot", "leaf", "pepper")[rnd.nextInt(3)], junk, 0.6f + score / 60f)
        }
        items.forEach { it.y += it.v }
        val g = ground()
        for (o in items.toList()) if (o.y > g - 16 && o.y < g - 4 && o.x > x - 4 && o.x < x + 15) {
            items.remove(o)
            if (o.junk) { lives--; if (lives <= 0) { finish(score); return } }
            else { score++; if (score % 5 == 0 && onCarrot()) carrots++ }
        }
        items.removeAll { it.y >= g }
    }
    override fun draw(p: Pix, set: TamaSet, coat: PixelCoat, hat: String?) {
        val g = p.scene(w, h, set.scene, false)
        for (o in items) p.sprite(SPRITES.getValue(o.kind), o.x, o.y)
        p.cavy(coat, x, g - 11f, false, hat = hat)
    }
    override fun hud() = "♥".repeat(lives.coerceAtLeast(0)) + " 🥕$carrots  $score"
    override fun banner() = if (over) Banner(R.string.tm_g_catch_over, score) else if (t < 70) Banner(R.string.tm_g_catch) else null
}

// ---------------- 3. cups: watch the treat, the cups shuffle, pick with A / B / C ----------------

class CupsGame(private val rnd: Random = Random.Default) : MiniGame("cups") {
    var pos = intArrayOf(0, 1, 2) // pos[cup] = slot it stands in
    var under = 0; var phase = "show"; var round = 1; var swapsLeft = 0; var picked = -1
    var swapA = -1; var swapB = -1; var swapF = 0f; private var pt = 0
    override fun reset() { round = 1; carrots = 0; score = 0; over = false; t = 0; newRound() }
    private fun newRound() { pos = intArrayOf(0, 1, 2); under = rnd.nextInt(3); phase = "show"; pt = 0; swapsLeft = 2 + round * 2; swapA = -1; picked = -1 }
    val won get() = phase == "reveal" && pos[under] == picked
    override fun key(b: Char) {
        when (phase) {
            "pick" -> { picked = when (b) { 'A' -> 0; 'B' -> 1; else -> 2 }; phase = "reveal"; pt = 0
                if (pos[under] == picked) { if (onCarrot()) carrots++ } else finish(round - 1) }
            "reveal" -> if (pt > 20) { if (pos[under] == picked) { round++; score = round - 1; newRound() } else if (b != 'C') reset() }
        }
    }
    override fun tap(x: Float, y: Float) { if (phase == "pick") key(listOf('A', 'B', 'C')[((x - (w / 2f - 30)) / 25).toInt().coerceIn(0, 2)]) else key('B') }
    override fun step() {
        t++; pt++
        when (phase) {
            "show" -> if (pt > 60) { phase = "shuffle"; pt = 0 }
            "shuffle" -> {
                if (swapA < 0) { swapA = rnd.nextInt(3); swapB = (swapA + 1 + rnd.nextInt(2)) % 3; swapF = 0f }
                swapF += 0.06f + round * 0.02f
                if (swapF >= 1f) { val a = pos[swapA]; pos[swapA] = pos[swapB]; pos[swapB] = a; swapA = -1; if (--swapsLeft <= 0) phase = "pick" }
            }
        }
    }
    private fun slotX(i: Int) = w / 2f - 30 + i * 25
    override fun draw(p: Pix, set: TamaSet, coat: PixelCoat, hat: String?) {
        val g = p.scene(w, h, set.scene, false)
        val cupY = g - 8f
        val lift = when (phase) { "show" -> if (pt < 40) minOf(8f, pt / 2f) else maxOf(0f, 8 - (pt - 40) / 2f); "reveal" -> minOf(8f, pt / 2f); else -> 0f }
        for (c in 0..2) {
            var x = slotX(pos[c])
            if (swapA >= 0 && (c == swapA || c == swapB)) {
                val from = slotX(pos[c]); val to = slotX(pos[if (c == swapA) swapB else swapA]); x = from + (to - from) * swapF
            }
            val up = if ((phase == "show" && c == under) || (phase == "reveal" && (pos[c] == picked || c == under))) lift else 0f
            if (c == under && up > 0) p.sprite(SPRITES.getValue("pellet"), x + 4, cupY + 5)
            p.sprite(SPRITES.getValue("cup"), x, cupY - up)
        }
        p.cavy(coat, 2f, g - 11f, false, closed = won && t % 20 < 10, hat = hat)
    }
    override fun hud() = "R$round 🥕$carrots"
    override fun banner() = when {
        phase == "pick" -> Banner(R.string.tm_g_cups)
        phase == "reveal" && pt > 20 -> if (won) Banner(R.string.tm_g_cups_win) else Banner(R.string.tm_g_cups_over, round - 1)
        else -> null
    }
}

// ---------------- carrots (10 a day) and best scores ----------------

private fun dayKey(now: Long, zone: ZoneId) = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()
fun gameCarrotsToday(s: AppState, now: Long, zone: ZoneId) = s.settings.tama.carrots[dayKey(now, zone)] ?: 0

/** One more carrot from a game, unless today's 10 are already won. */
fun winGameCarrot(s: AppState, now: Long, zone: ZoneId): AppState? {
    val d = dayKey(now, zone)
    val n = s.settings.tama.carrots[d] ?: 0
    if (n >= 10) return null
    return s.copy(settings = s.settings.copy(tama = s.settings.tama.copy(carrots = s.settings.tama.carrots + (d to n + 1), carrotAt = s.settings.tama.carrotAt + (d to now))))
}

fun withBest(s: AppState, game: String, score: Int): AppState {
    val b = s.settings.tama.best[game]
    if (score <= 0 || (b != null && score <= b)) return s
    return s.copy(settings = s.settings.copy(tama = s.settings.tama.copy(best = s.settings.tama.best + (game to score))))
}

@Composable
fun GameView(s: AppState, g: MiniGame, set: TamaSet, ink: Color, paper: Color) {
    val coat = remember(s.profile?.fur, s.settings.maker) { pixelCoatOf(s) }
    val hat = s.wear[Slot.HAT.name]
    var frame by remember { mutableIntStateOf(0) }
    // Score line and banner: state that changes only when their text does (the canvas alone redraws every frame).
    var hud by remember(g) { mutableStateOf(g.hud()) }
    var banner by remember(g) { mutableStateOf(g.banner()) }
    val zone = ZoneId.systemDefault()
    LaunchedEffect(g) {
        g.onCarrot = {
            val next = winGameCarrot(App.store.state.value, System.currentTimeMillis(), zone)
            if (next != null) { App.store.replace(next); Beep.good(); true } else false
        }
        g.onOver = { sc -> App.store.update { withBest(it, g.id, sc) }; Beep.bad(); tamaBuzz(80) }
        // In step with the screen's frames (a 30 ms timer judders against 60 Hz); a long pause counts as at most 3 ticks.
        var last = 0L
        while (true) withFrameNanos { n ->
            if (last != 0L) g.advance(((n - last) / 30_000_000f).coerceAtMost(3f)); last = n; frame++
            g.hud().let { if (it != hud) hud = it }; g.banner().let { if (it != banner) banner = it }
        }
    }
    val w = 320 / set.px; val h = 236 / set.px
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()
            .pointerInput(g) { detectTapGestures { o -> g.tap(o.x / size.width * w, o.y / size.height * h) } }
            .pointerInput(g) { detectDragGestures { c, _ -> g.drag(c.position.x / size.width * w) } }) {
            frame // redraw every tick
            g.size(w, h)
            g.draw(Pix(this, size.width / w, ink, paper), set, coat, hat)
        }
        val style = TextStyle(fontFamily = PixelFont, fontSize = 10.sp, color = ink)
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            Text(hud, style = style)
            Spacer(Modifier.weight(1f))
            val best = s.settings.tama.best[g.id]
            Text(stringResource(R.string.tm_best) + " " + (best?.toString() ?: "-"), style = style)
        }
        banner?.let { b ->
            Text((if (b.arg != null) stringResource(b.res, b.arg) else stringResource(b.res)).uppercase(), Modifier.align(Alignment.Center).padding(8.dp),
                style = style.copy(fontSize = 11.sp, lineHeight = 15.sp, background = paper.copy(alpha = 0.85f)), textAlign = TextAlign.Center)
        }
    }
}
