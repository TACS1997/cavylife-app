package com.cavylife

import kotlinx.coroutines.sync.withLock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** free-exercise-db (Unlicense) built into the app; photos are fetched on demand and kept in files/exercises/. */
object ExDb {
    // shortcut: photos come straight from the database's GitHub repo; mirror them to cavylife-releases if it ever moves.
    private const val BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/"
    @Volatile private var list: List<Ex>? = null
    @Volatile private var map: Map<String, Ex> = emptyMap()
    @Volatile private var pt: Map<String, String>? = null

    private fun base(ctx: Context): List<Ex> = list ?: synchronized(this) {
        list ?: (parseExercises(ctx.assets.open("exercises.json").bufferedReader().readText()) + BUILTIN_EXERCISES + OUTDOOR_CARDIO + WGER_EXERCISES)
            .map { e -> WGER_PHOTOS[e.id]?.let { e.copy(images = it) } ?: e }.sortedBy { it.name }.also { l ->
            map = l.associateBy { it.id }; list = l
        }
    }

    /** Database + built-in machines + the user's own exercises. */
    fun all(ctx: Context): List<Ex> = (base(ctx) + App.store.state.value.ownExercises.map { it.toEx() }).map(::withOwnPhoto)

    /** Your own photo of an exercise comes first. */
    private fun withOwnPhoto(e: Ex): Ex = App.store.state.value.exPhotos[e.id]?.let { e.copy(images = listOf("own:$it") + e.images) } ?: e

    fun byId(ctx: Context, id: String): Ex? {
        base(ctx)
        return (map[id] ?: App.store.state.value.ownExercises.firstOrNull { it.id == id }?.toEx())?.let(::withOwnPhoto)
    }

    private fun ptNames(ctx: Context): Map<String, String> = pt ?: runCatching {
        val o = JSONObject(ctx.assets.open("exercises_pt.json").bufferedReader().readText())
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap()).also { pt = it }

    /** Name in the app's language (Portuguese names translated; the steps are in [steps]). */
    fun name(ctx: Context, e: Ex): String =
        if (ctx.resources.configuration.locales[0].language == "pt") ptName(ctx, e) ?: e.name else e.name

    @Volatile private var stepsPt: Map<String, List<String>>? = null

    /** How to do it, in the app's language: built-in exercises have a machine translation (tools/translate.py); null when there is none. */
    @Synchronized fun translated(ctx: Context, e: Ex): List<String>? {
        if (ctx.resources.configuration.locales[0].language != "pt") return null
        val all = stepsPt ?: runCatching {
            val o = JSONObject(ctx.assets.open("exercise_steps_pt.json").bufferedReader().readText())
            o.keys().asSequence().associateWith { k -> o.getJSONArray(k).let { a -> List(a.length()) { a.getString(it) } } }
        }.getOrDefault(emptyMap()).also { stepsPt = it }
        return all[e.id]?.takeIf { it.size == e.instructions.size }
    }

    /** Portuguese name, if there is one (for searching in both languages). */
    fun ptName(ctx: Context, e: Ex): String? = BUILTIN_PT[e.id] ?: WGER_PT[e.id] ?: ptNames(ctx)[e.id]

    fun photoFile(ctx: Context, img: String) = File(ctx.filesDir, "exercises/" + if (img.startsWith("https://")) "web/" + img.substringAfterLast('/') else img.replace("wger:", "wger/").replace("wm:", "wm/"))

    // wger.de photos (CC BY-SA) for machines free-exercise-db does not have.
    // Wikimedia Commons ("wm:" + the file's path, e.g. 2/25/Name.jpg; CC BY / BY-SA, credited by name in Licences): a 960 px copy.
    private fun url(img: String) = when {
        img.startsWith("wger:") -> "https://wger.de/media/" + img.removePrefix("wger:")
        img.startsWith("https://") -> img // a photo with its own address (Flickr, CC BY), credited in Licences
        img.startsWith("wm:") -> img.removePrefix("wm:").let { p -> "https://upload.wikimedia.org/wikipedia/commons/thumb/$p/960px-${p.substringAfterLast('/')}" }
        else -> BASE + img
    }

    /** Downloads one photo if it isn't here yet. Null when offline or it failed. */
    private val fileLocks = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()

    suspend fun photo(ctx: Context, img: String): File? = fileLocks.getOrPut(img) { kotlinx.coroutines.sync.Mutex() }.withLock { photoNow(ctx, img) }

    private suspend fun photoNow(ctx: Context, img: String): File? = withContext(Dispatchers.IO) {
        if (img.startsWith("own:")) return@withContext File(ctx.filesDir, img.removePrefix("own:")).takeIf { it.exists() }
        // Photos inside the app (Pixabay may not be loaded from its servers): copied out once.
        if (img.startsWith("asset:")) return@withContext File(ctx.filesDir, "exercises/asset/" + img.substringAfterLast('/')).also { f ->
            if (!f.exists()) { f.parentFile?.mkdirs(); ctx.assets.open(img.removePrefix("asset:")).use { i -> f.outputStream().use { i.copyTo(it) } } }
        }
        val f = photoFile(ctx, img)
        if (f.exists()) return@withContext f
        runCatching {
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            val c = URL(url(img)).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "CavyLife/1.3 (Android app)") // Wikimedia refuses requests without one
            try {
                if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                c.inputStream.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            } finally { c.disconnect() }
            if (!tmp.renameTo(f)) error("rename")
            f
        }.getOrNull()
    }

    suspend fun bitmap(ctx: Context, img: String): Bitmap? = photo(ctx, img)?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it.path) } }

    /** Fetch every photo of [ids]; [progress] gets done/total. Returns how many failed. */
    suspend fun prefetch(ctx: Context, ids: List<String>, progress: (Int, Int) -> Unit): Int {
        val imgs = ids.mapNotNull { byId(ctx, it) }.flatMap { it.images }
        var failed = 0
        for ((i, img) in imgs.withIndex()) { if (photo(ctx, img) == null) failed++; progress(i + 1, imgs.size) }
        return failed
    }
}

/** "Download all photos" (about 65 MB, once): runs on its own so leaving the screen does not stop it. */
object PhotoDownload {
    /** done / total while running; null when idle. */
    val progress = androidx.compose.runtime.mutableStateOf<Pair<Int, Int>?>(null)
    val failed = androidx.compose.runtime.mutableIntStateOf(0)
    private val scope = kotlinx.coroutines.CoroutineScope(Dispatchers.IO + kotlinx.coroutines.SupervisorJob())

    /** A progress notification while downloading ([done] -1 = finished). */
    @Suppress("MissingPermission")
    private fun notify(ctx: Context, done: Int, total: Int, bad: Int) {
        if (!Alarms.canNotify(ctx)) return
        val c = ctx.localized()
        val b = androidx.core.app.NotificationCompat.Builder(c, CH_DOWNLOAD).setSmallIcon(statIcon()).setSilent(true)
            .setContentIntent(Alarms.openApp(c))
        if (done >= 0) b.setContentTitle(c.getString(R.string.photos_downloading)).setContentText("$done / $total").setProgress(total, done, false).setOngoing(true)
        else b.setContentTitle(c.getString(if (bad == 0) R.string.photos_all_done else R.string.photos_failed, bad)).setAutoCancel(true)
        androidx.core.app.NotificationManagerCompat.from(c).notify(DOWNLOAD_ID, b.build())
    }

    fun missing(ctx: Context) = ExDb.all(ctx).flatMap { it.images }.filter { !it.startsWith("own:") && !it.startsWith("asset:") && !ExDb.photoFile(ctx, it).exists() }

    fun start(ctx: Context) {
        if (progress.value != null) return
        val app = ctx.applicationContext
        scope.launch {
            val todo = missing(app)
            progress.value = 0 to todo.size
            notify(app, 0, todo.size, 0)
            var done = 0
            var bad = 0
            // 6 at a time: much faster than one by one, still gentle on the server.
            todo.chunked(6).forEach { batch ->
                batch.map { img -> async { ExDb.photo(app, img) } }.forEach { if (it.await() == null) bad++ }
                done += batch.size
                progress.value = done to todo.size
                notify(app, done, todo.size, bad)
            }
            failed.intValue = bad
            progress.value = null
            notify(app, -1, todo.size, bad)
        }
    }
}

fun muscleName(ctx: Context, m: String): String {
    val i = MUSCLES.indexOf(m)
    return if (i < 0) m else ctx.resources.getStringArray(R.array.muscles)[i]
}

/** Equipment of an exercise in words: the gear it needs. */
fun equipmentName(ctx: Context, e: Ex): String =
    gearFor(e).joinToString(" + ") { grp -> grp.joinToString(" / ") { gearName(ctx, it) } }.ifEmpty { gearName(ctx, "body") }

fun activityEmoji(a: Activity) = when (a) {
    Activity.WALK -> "🚶"; Activity.RUN -> "🏃"; Activity.BIKE -> "🚴"; Activity.SWIM -> "🏊"
    Activity.WEIGHTS -> "🏋️"; Activity.YOGA -> "🧘"; Activity.HIIT -> "⚡"; Activity.OTHER -> "⭐"; Activity.STAIRS -> "🪜"
}

fun activityName(ctx: Context, a: Activity): String = ctx.resources.getStringArray(R.array.activities)[a.ordinal]
fun activityName(ctx: Context, w: Workout): String = w.name.ifBlank { activityName(ctx, w.activity) }

fun placeName(ctx: Context, p: Place) = p.name.ifBlank { ctx.getString(if (p.id == 1L) R.string.place_home else R.string.place_gym) }

fun fmtKg(kg: Double) = if (kg % 1.0 == 0.0) "%.0f".format(kg) else "%.1f".format(kg)

const val LB = 2.20462

/** Exercise weights in the user's unit (stored in kg). Unit tests have no store: kg. */
fun useLb() = runCatching { App.store.state.value.settings.lb }.getOrDefault(false)
fun wUnit() = if (useLb()) "lb" else "kg"
/** Always whole: 100 lb = 45 kg. The exact weight stays stored, so a machine keeps its real pin. */
fun wNum(kg: Double) = wShown(kg).toString()
private fun wShown(kg: Double) = Math.round(if (useLb()) kg * LB else kg)
/** [v] in the shown unit, as whole kg or lb; on a [stack] the pin that shows the same number. */
fun typedKg(v: Double, stack: Int = 0): Double {
    val kg = Math.round(v).let { if (useLb()) it / LB else it.toDouble() }
    val pin = if (stack > 0 && kg > 0) stackMove(kg, stack) else kg
    return if (wNum(pin) == wNum(kg)) pin else kg
}
fun fmtW(kg: Double) = wNum(kg) + " " + wUnit()
/** The − / + step for set weights, in the shown unit: whole numbers only (older settings could be 0.5, 1.25 or 2.5). */
fun wholeStep(step: Double) = if (step < 2) 1 else if (step < 5) 2 else 5
fun wStep() = wholeStep(runCatching { App.store.state.value.settings.wStep }.getOrDefault(2.5))
/** One press of − (-1) or + (1). */
fun nudge(kg: Double, dir: Int) = typedKg((wShown(kg) + dir * wStep()).coerceAtLeast(0).toDouble())

/** Copies a picked photo for an own exercise into files/own/ (max 1200 px). Returns its path inside files/. */
fun saveOwnPhoto(ctx: Context, uri: android.net.Uri, id: String) = saveOwnPhoto(ctx, android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri), id)

fun saveOwnPhoto(ctx: Context, from: android.graphics.ImageDecoder.Source, id: String): String {
    val bmp = android.graphics.ImageDecoder.decodeBitmap(from) { d, info, _ ->
        val big = maxOf(info.size.width, info.size.height)
        if (big > 1200) d.setTargetSize(info.size.width * 1200 / big, info.size.height * 1200 / big)
        d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val f = File(ctx.filesDir, "own/$id.jpg").apply { parentFile?.mkdirs() }
    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    return "own/$id.jpg"
}
