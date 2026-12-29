package com.cavylife

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.ZoneId

// ---- Routine file a friend opens in CavyLife (pure, tested) ----

fun routineFileJson(name: String, steps: List<Step>): String = JSONObject().put("cavylife", "routine").put("v", 1).put("name", name)
    .put("steps", JSONArray(steps.map { st -> stepJson(st.copy(sets = st.sets.map { it.again() })) })).toString()

/** A shared routine, or null if the text is not one. */
fun parseRoutineFile(text: String, id: Long): Routine? = runCatching {
    val o = JSONObject(text)
    if (o.optString("cavylife") != "routine") return null
    Routine(id, o.optString("name", "").take(40).ifBlank { "Routine" }, steps(o.getJSONArray("steps")).takeIf { it.isNotEmpty() } ?: return null)
}.getOrNull()

// ---- Sharing out ----

/** "Legs · Squat, Leg press +2" for a gym workout; the activity name otherwise. */
fun workoutTitle(ctx: Context, w: Workout): String {
    // A join of different activities: "Weights + Run".
    val shown = w.parts.filter { it.steps.isNotEmpty() } + ownParts(w)
    val kinds = shown.map { it.activity }.distinct()
    if (kinds.size > 1) return shown.sortedBy { it.start }.distinctBy { it.activity }.joinToString(" + ") { "${activityEmoji(it.activity)} ${activityName(ctx, it)}" }.substringAfter(' ')
    if (w.steps.isEmpty()) return activityName(ctx, w)
    // Only machines like the treadmill: their names say it, not a muscle.
    val cardio = w.steps.all { st -> ExDb.byId(ctx, st.exId)?.category == "cardio" }
    val focus = if (cardio) null else w.focus?.let { f -> runCatching { ctx.resources.getStringArray(R.array.focuses)[Focus.valueOf(f).ordinal] }.getOrNull() }
        ?: w.steps.flatMap { st -> ExDb.byId(ctx, st.exId)?.primary.orEmpty() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.let { muscleName(ctx, it) }
    val names = w.steps.filter { it.kind == "main" }.ifEmpty { w.steps }.mapNotNull { st -> ExDb.byId(ctx, st.exId)?.let { ExDb.name(ctx, it) } }
    val list = names.take(2).joinToString(", ") + if (names.size > 2) " +${names.size - 2}" else ""
    return listOfNotNull(focus?.replaceFirstChar { it.uppercase() }, list.ifBlank { null }).joinToString(" · ").ifBlank { activityName(ctx, w) }
}

fun workoutText(ctx: Context, s: AppState, w: Workout): String = buildString {
    appendLine("${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)}")
    appendLine(ctx.getString(R.string.today_move, durationMin(w, 0), kcal(w, metKg(s), 0)))
    for (st in w.steps) {
        val e = ExDb.byId(ctx, st.exId) ?: continue
        appendLine("• ${ExDb.name(ctx, e)}: " + st.sets.joinToString("  ") { setText(it, st.timed) })
        val partner = w.partner?.let { id -> s.partners.firstOrNull { it.id == id }?.name }
        if (partner != null && st.pSets.isNotEmpty()) appendLine("   $partner: " + st.pSets.filter { !it.warm }.joinToString("  ") { setText(it, st.timed) })
    }
    append("CavyLife")
}

private fun shareFile(ctx: Context, name: String, mime: String, write: (File) -> Unit) {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, name)
    write(f)
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Counts toward the "share 5 workouts" badge. */
private fun countShare() = App.store.update { it.copy(settings = it.settings.copy(shares = it.settings.shares + 1)) }

fun shareText(ctx: Context, s: AppState, w: Workout) {
    countShare()
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, workoutText(ctx, s, w)), null))
}

fun shareRoutineFile(ctx: Context, w: Workout) {
    val name = workoutTitle(ctx, w)
    shareFile(ctx, "CavyLife-routine.json", "application/json") { it.writeText(routineFileJson(name, w.steps)) }
}

/** The picture: palette gradient, the cavy in its outfit, title, stat tiles, exercises with PR trophies. [tall] = 9:16 story, else square. */
/** The picture's background: a top-left to bottom-right gradient and the text colour on it. */
data class CardBg(val from: Int, val to: Int, val text: Int)

fun workoutCard(ctx: Context, s: AppState, w: Workout, tall: Boolean, bg: CardBg): Bitmap {
    val W = 1080
    fun paint(size: Float, col: Int, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; color = col; textAlign = align; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    fun fit(text: String, p: Paint, max: Float): String { var x = text; while (p.measureText(x) > max && x.length > 4) x = x.dropLast(2) + "…"; return x }
    // Sets on as many lines as they need, broken between sets.
    fun wrap(parts: List<String>, p: Paint, max: Float, sep: String = "  "): List<String> {
        val out = mutableListOf<String>(); var line = ""
        for (x in parts) { val t = if (line.isEmpty()) x else "$line$sep$x"; if (p.measureText(t) <= max || line.isEmpty()) line = t else { out += line; line = x } }
        if (line.isNotEmpty()) out += line
        return out.map { fit(it, p, max) }
    }
    val zone = ZoneId.systemDefault()
    val white = bg.text
    val ink = 0xFF3D2B1F.toInt()
    // The big cavy in the middle; when the workout does not fit with it, a small cavy at the top left instead.
    var cavySize = if (tall) 520 else 200
    var cavyTop = if (tall) 150f else 110f
    var gap = if (tall) 60f else 30f
    val title = paint(if (tall) 68f else 56f, white, true, Paint.Align.CENTER).apply { if (android.graphics.Color.luminance(white) > 0.5f) setShadowLayer(8f, 0f, 3f, 0x55000000) }
    // The whole title, on as many lines as it needs.
    val full = "${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${workoutTitle(ctx, w)}"
    val lines = wrap(full.split(' '), title, W - 120f, " ")
    val lineH = title.textSize * 1.2f
    // Every exercise (and joined part) with every set; the partner's sets under mine; 🏆 after every set that beat the record.
    val before = s.workouts.filter { it.end != null && it.start < w.start }
    val partner = w.partner?.let { id -> s.partners.firstOrNull { it.id == id }?.name }
    val nameP = paint(if (tall) 44f else 40f, ink, true); val setP = paint(if (tall) 37f else 34f, 0xFF7A6656.toInt())
    val textW = W - 200f
    var prs = 0
    val rows: List<Pair<String, List<String>>> = ownParts(w).map {
        "${activityEmoji(it.activity)} ${activityName(ctx, it)}" to listOf("${durationMin(it, 0)} min · ${kcal(it, metKg(s), 0)} kcal")
    } + w.steps.mapNotNull { st ->
        val e = ExDb.byId(ctx, st.exId) ?: return@mapNotNull null
        // A set is a record when it beats the best before it (earlier workouts, then this workout's earlier sets).
        var top = records(before).firstOrNull { it.exId == st.exId }?.set
        fun sets(l: List<SetLog>, mark: Boolean) = l.filter { !it.warm && it.done }.ifEmpty { l.filter { !it.warm } }.map { x ->
            val rec = mark && x.done && top != null && better(x, top!!)
            if (rec) { prs++; top = x }
            setText(x, st.timed) + if (rec) " 🏆" else ""
        }
        val mine = wrap(sets(st.sets, true), setP, textW)
        val theirs = if (partner != null && st.pSets.isNotEmpty()) wrap(listOf("$partner:") + sets(st.pSets, false), setP, textW) else emptyList()
        ExDb.name(ctx, e) to (mine + theirs)
    }
    // Totals: time, kcal, volume or heart rate, sets, records.
    val work = w.steps.flatMap { it.sets }.filter { it.done && !it.warm }
    val volume = work.sumOf { it.kg * it.reps }
    val tiles = listOfNotNull("⏱️" to "${durationMin(w, 0)} min", "🔥" to "${kcal(w, metKg(s), 0)} kcal",
        if (volume > 0) "🏋️" to "${fmtW(volume).substringBefore(' ')} ${wUnit()}" else null, heartOf(w)?.let { "❤️" to "$it bpm" },
        if (work.isNotEmpty()) "✅" to ctx.getString(R.string.share_sets, work.size) else null,
        if (prs > 0) "🏆" to ctx.getString(R.string.share_prs, prs) else null)
    val tileRows = (tiles.size + 2) / 3
    val head = lines.size * lineH + 20f + tileRows * 180f + 10f
    val nameH = if (tall) 56f else 50f; val setH = if (tall) 46f else 42f; val rowPad = 26f
    val rowHs = rows.map { nameH + it.second.size * setH + rowPad }
    val listH = if (rows.isEmpty()) 0f else rowHs.sum() + 50f
    val baseH = if (tall) 1920 else 1080
    if (cavyTop + cavySize + gap + head + listH + 130f > baseH) { cavySize = 150; cavyTop = 125f; gap = 20f }
    val small = cavySize == 150
    val cavyBottom = cavyTop + cavySize
    // Still too long: the picture grows taller.
    val H = maxOf(baseH, (cavyBottom + gap + head + listH + 130f).toInt())
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawPaint(Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), bg.from, bg.to, android.graphics.Shader.TileMode.CLAMP) })
    // Soft round shapes behind the cavy, in the text colour.
    val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg.text and 0x00FFFFFF or 0x22000000 }
    c.drawCircle(W * 0.85f, baseH * 0.12f, 260f, glow); c.drawCircle(W * 0.1f, baseH * 0.45f, 200f, glow)
    // Header: brand and date.
    c.drawText("CavyLife", 60f, 100f, paint(40f, white, true))
    c.drawText(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy").format(java.time.Instant.ofEpochMilli(w.start).atZone(zone)), W - 60f, 100f, paint(36f, white, align = Paint.Align.RIGHT))
    // The cavy.
    val look = cavyLook(s, System.currentTimeMillis(), zone).copy(headband = w.activity != Activity.YOGA, trophy = false, scene = false)
    if (!s.serious()) c.drawBitmap(cavyBitmap(look, cavySize), if (small) 45f else (W - cavySize) / 2f, cavyTop, null)
    // Title, tiles, then the list; when there is room, everything is centred in the space under the cavy.
    var y = cavyBottom + gap + maxOf(0f, (H - 130f - cavyBottom - gap - head - listH) / 2)
    for (l in lines) { c.drawText(l, W / 2f, y + title.textSize, title); y += lineH }
    y += 20f
    val tw = (W - 120f - 2 * 30f) / 3
    val tile = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg.text and 0x00FFFFFF or 0x26000000 }
    for ((i, tv) in tiles.withIndex()) {
        val x = 60f + (i % 3) * (tw + 30f); val ty = y + (i / 3) * 180f
        c.drawRoundRect(RectF(x, ty, x + tw, ty + 150f), 36f, 36f, tile)
        c.drawText(tv.first, x + tw / 2, ty + 62f, paint(44f, white, align = Paint.Align.CENTER))
        c.drawText(fit(tv.second, paint(40f, white, true), tw - 20f), x + tw / 2, ty + 120f, paint(40f, white, true, Paint.Align.CENTER))
    }
    y += tileRows * 180f + 10f
    if (rows.isNotEmpty()) {
        c.drawRoundRect(RectF(60f, y, W - 60f, y + listH), 44f, 44f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF2FFFFFF.toInt() })
        var ry = y + 25f
        for ((n, sets) in rows) {
            ry += nameH; c.drawText(fit(n, nameP, textW), 100f, ry - 10f, nameP)
            for (l in sets) { ry += setH; c.drawText(l, 100f, ry - 8f, setP) }
            ry += rowPad
        }
    }
    c.drawText(ctx.getString(R.string.share_footer), W / 2f, H - 50f, paint(32f, white, align = Paint.Align.CENTER))
    return bmp
}

fun shareBitmap(ctx: Context, bmp: Bitmap) = countShare().let { _ ->
    shareFile(ctx, "CavyLife-workout.png", "image/png") { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
}

/** [importRoutineFile], and a message saying how it went. */
fun importRoutineAndSay(ctx: Context, uri: android.net.Uri): Boolean {
    val name = importRoutineFile(ctx, uri)
    android.widget.Toast.makeText(ctx, if (name != null) ctx.getString(R.string.routine_imported, name) else ctx.getString(R.string.routine_bad), android.widget.Toast.LENGTH_LONG).show()
    return name != null
}

/** A routine file a friend shared: saves it and returns its name, or null when it is not one. */
fun importRoutineFile(ctx: Context, uri: android.net.Uri): String? {
    val text = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull() ?: return null
    val r = parseRoutineFile(text, System.currentTimeMillis()) ?: return null
    App.store.update { it.copy(routines = it.routines + r) }
    return r.name
}
