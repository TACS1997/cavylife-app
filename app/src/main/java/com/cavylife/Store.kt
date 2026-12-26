package com.cavylife

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** The whole app state in one JSON file; every change is saved at once (tmp file → rename, so a crash can't half-write it). */
class Store(private val dir: File) {
    private val file get() = File(dir, "data.json")
    private val _state = MutableStateFlow(withLog(load()))
    val state: StateFlow<AppState> = _state

    /** Called after every change (notifications, widgets). */
    var onChange: ((AppState) -> Unit)? = null

    private fun load(): AppState {
        if (!file.exists()) return AppState()
        return try {
            parseState(file.readText())
        } catch (e: Exception) {
            file.copyTo(File(dir, "data.bad.json"), overwrite = true) // keep the broken file instead of losing it
            AppState()
        }
    }

    @Synchronized fun update(f: (AppState) -> AppState) = replace(f(_state.value))

    /**
     * The screen gets the new state at once; saving (a year of data is tens of ms on a phone) runs on one background thread,
     * so taps never wait. Quick changes in a row are saved once, newest wins, always in order. [flush] waits for it (the app
     * calls it when it goes to the background). [onChange] (notification and widget pictures) has its own thread: one that
     * hangs must never keep changes off the disk.
     */
    @Synchronized fun replace(s: AppState) {
        logDrinks(_state.value.drinks, s.drinks)
        _state.value = s
        pending.set(s)
        saver.execute(::saveLatest)
    }

    private val pending = java.util.concurrent.atomic.AtomicReference<AppState?>(null)
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "store-save") }
    private val changed = java.util.concurrent.atomic.AtomicReference<AppState?>(null)
    private val notifier = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "store-change").apply { isDaemon = true } }

    private fun saveLatest() {
        val s = pending.getAndSet(null) ?: return
        val tmp = File(dir, "data.json.tmp")
        java.io.FileOutputStream(tmp).use { it.write(s.toJson().toByteArray()); it.fd.sync() } // really on the disk before it replaces the good file
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        changed.set(s)
        notifier.execute { changed.getAndSet(null)?.let { x -> runCatching { onChange?.invoke(x) } } }
    }

    /** Waits until every change is on disk. */
    fun flush() { saver.submit { }.get() }

    // ---- Today's water, twice: each glass is also written here at the tap, before anything else can go wrong ----
    // Lines "+ id at ml" (added or edited) and "- id at 0" (deleted), the last two days; the newest line of an id wins.

    private val log get() = File(dir, "drinks.log")

    private fun logDrinks(old: List<Drink>, new: List<Drink>) {
        if (old === new) return
        val before = old.associateBy { it.id }; val ids = new.mapTo(HashSet()) { it.id }
        val lines = new.filter { before[it.id] != it }.map { "+ ${it.id} ${it.at} ${it.ml}\n" } + old.filter { it.id !in ids }.map { "- ${it.id} ${it.at} 0\n" }
        if (lines.isNotEmpty()) runCatching { log.appendText(lines.joinToString("")) }
    }

    /** The saved data with any of the last two days' glasses it missed. */
    private fun withLog(s: AppState): AppState = runCatching {
        if (!log.exists()) return s
        val since = System.currentTimeMillis() - 2 * 86_400_000L
        val last = LinkedHashMap<Long, Pair<Boolean, Drink>>()
        for (l in log.readLines()) {
            val p = l.split(" ").takeIf { it.size == 4 } ?: continue // half a line: the phone died while writing it
            val d = Drink(p[1].toLongOrNull() ?: continue, p[2].toLongOrNull() ?: continue, p[3].toIntOrNull() ?: continue)
            if (d.at >= since) last[d.id] = (p[0] == "+") to d
        }
        log.writeText(last.values.joinToString("") { (on, d) -> "${if (on) "+" else "-"} ${d.id} ${d.at} ${d.ml}\n" })
        val drinks = (s.drinks.filter { it.id !in last } + last.values.filter { it.first }.map { it.second }).sortedBy { it.id }
        if (drinks == s.drinks.sortedBy { it.id }) s else s.copy(drinks = drinks)
    }.getOrDefault(s)
}
