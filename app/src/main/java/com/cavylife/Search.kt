package com.cavylife

import android.content.Context
import android.content.res.Configuration
import java.text.Normalizer
import java.util.Locale

/** Searches match English and Portuguese, whatever language the app shows, and ignore accents and case. */
object Lang {
    private val cache = HashMap<String, Context>()

    private fun ctx(base: Context, tag: String): Context = synchronized(cache) {
        cache.getOrPut(tag) {
            base.applicationContext.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
        }
    }

    /** A string in both languages. */
    fun both(base: Context, id: Int): List<String> = listOf("en", "pt").map { ctx(base, it).getString(id) }

    /** [id] in the language the app is not showing (null when it reads the same). */
    fun other(base: Context, id: Int): String? = base.getString(id).let { cur -> both(base, id).firstOrNull { it != cur } }

    /** Item [i] of a string array in both languages. */
    fun bothItem(base: Context, id: Int, i: Int): List<String> = listOf("en", "pt").mapNotNull { ctx(base, it).resources.getStringArray(id).getOrNull(i) }
}

/** The ready names and units of habits, each word in either language -> both. */
@Volatile private var ready: Map<String, List<String>>? = null

private fun readyWords(ctx: Context) = ready ?: buildMap {
    for (id in listOf(R.array.hb_ideas, R.array.hb_quits)) for (i in ctx.resources.getStringArray(id).indices) {
        val (en, pt) = Lang.bothItem(ctx, id, i).map { it.split("|") }
        for (n in listOf(1, 3)) { val both = listOf(en.getOrNull(n) ?: continue, pt.getOrNull(n) ?: continue); for (w in both) if (w.isNotEmpty()) put(w, both) }
    }
}.also { ready = it }

/** Habits taken from the ready ideas, in the app's language now; the ones you named yourself stay as you wrote them. */
fun HabitState.localized(ctx: Context): HabitState {
    if (list.isEmpty() && quits.isEmpty()) return this
    val words = readyWords(ctx); val i = if (ctx.resources.configuration.locales[0].language == "pt") 1 else 0
    fun now(t: String) = words[t]?.get(i) ?: t
    return copy(list = list.map { it.copy(name = now(it.name), unit = now(it.unit)) }, quits = quits.map { it.copy(name = now(it.name)) })
}

/** Of a name in English and Portuguese, the one the app is not showing (null when the same or missing). */
fun otherName(ctx: Context, en: String?, pt: String?): String? {
    val showPt = ctx.resources.configuration.locales[0].language == "pt"
    val o = if (showPt) en else pt
    return o?.takeIf { it.isNotBlank() && !it.equals(if (showPt) pt else en, ignoreCase = true) }
}

private val MARKS = Regex("\\p{M}+")

fun norm(s: String): String = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase()

fun matches(q: String, texts: Iterable<String>): Boolean = q.isBlank() || norm(q.trim()).let { n -> texts.any { norm(it).contains(n) } }

/** An exercise's name in English and Portuguese plus its muscles in both, for searching. */
fun exSearchTexts(ctx: Context, e: Ex): List<String> =
    listOfNotNull(e.name, ExDb.ptName(ctx, e)) + e.primary.flatMap { m -> MUSCLES.indexOf(m).takeIf { it >= 0 }?.let { Lang.bothItem(ctx, R.array.muscles, it) } ?: listOf(m) }
