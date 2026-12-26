package com.cavylife

import java.time.ZoneId

/**
 * Diabetic mode: rules only. Every threshold comes from docs/diabetes-safety.md (ADA, IDF-DAR, ISPAD...).
 * The app never suggests doses; it warns, says when to break the fast and when to get help.
 */
data class Glucose(val id: Long, val at: Long, val mgdl: Int, val ketones: Double? = null, val tag: String = "", val source: String = "manual")

enum class GlucoseAlert { URGENT_LOW, LOW, RECHECK, OK, CHECK_KETONES, HIGH }

/** What a reading means. [fasting]: a fast is running. */
fun glucoseAlert(mg: Int, fasting: Boolean, st: Settings): GlucoseAlert = when {
    mg < 54 -> GlucoseAlert.URGENT_LOW // ADA level 2
    mg < 70 -> GlucoseAlert.LOW // ADA level 1: break the fast, 15-15 rule
    fasting && mg > 300 -> GlucoseAlert.HIGH // IDF-DAR: break the fast above 300
    mg >= 240 && ketoneRisk(st) -> GlucoseAlert.CHECK_KETONES // ADA material: check ketones at 240+
    fasting && mg <= 90 -> GlucoseAlert.RECHECK // IDF-DAR: 70-90 while fasting, recheck within 1 h
    else -> GlucoseAlert.OK
}

enum class KetoneAlert { OK, AMBER, RED, URGENT }

/** Blood ketones (mmol/L): < 0.6 fine, 0.6-1.5 end the fast + sick-day plan, 1.5-3.0 call the doctor now, 3.0+ emergency (ISPAD, NDSS). */
fun ketoneAlert(k: Double) = when {
    k >= 3.0 -> KetoneAlert.URGENT
    k >= 1.5 -> KetoneAlert.RED
    k >= 0.6 -> KetoneAlert.AMBER
    else -> KetoneAlert.OK
}

/** Ketones matter for type 1, insulin users and SGLT2 inhibitors (ketoacidosis even with normal sugar). */
fun ketoneRisk(st: Settings) = st.diabType == 1 || "insulin" in st.diabMeds || "sglt2" in st.diabMeds

/** More low-sugar risk while fasting: type 1, insulin, sulfonylureas. */
fun lowRisk(st: Settings) = st.diabType == 1 || "insulin" in st.diabMeds || "sulfonylurea" in st.diabMeds

/** Minutes between check reminders during a fast. */
fun checkEveryMin(st: Settings) = if (lowRisk(st)) 120 else 240

/** Longest fast while diabetic mode is on: the user's choice, else 24 h for type 1 and 36 h for type 2. */
fun diabCap(st: Settings) = if (st.diabCapMin > 0) st.diabCapMin else if (st.diabType == 1) 24 * 60 else 36 * 60

/** The longest fast allowed right now (diabetic mode can lower the user's maximum). */
fun maxFast(s: AppState) = if (s.has(Module.DIABETES)) minOf(s.settings.maxFastMin, diabCap(s.settings)) else s.settings.maxFastMin

/** SGLT2 inhibitors and fasts longer than overnight: ketoacidosis risk with normal sugar. */
fun sglt2Warning(s: AppState, goalMin: Int) = s.has(Module.DIABETES) && "sglt2" in s.settings.diabMeds && goalMin > 16 * 60

fun addGlucose(s: AppState, mg: Int, at: Long, ketones: Double? = null, tag: String = ""): AppState {
    val id = maxOf(at, (s.glucose.maxOfOrNull { it.id } ?: 0) + 1)
    return s.copy(glucose = s.glucose + Glucose(id, at, mg, ketones, tag))
}

/**
 * When to ask for the next reading. During a fast: every [checkEveryMin] after the last reading (or the start), only in
 * awake hours; sooner after a worrying reading (low: 15 min, 70-90 / high: 1 h). After a meal: 2 h later ("meal" prompt).
 */
fun nextGlucoseCheck(s: AppState, now: Long, zone: ZoneId): Long? {
    if (!s.has(Module.DIABETES)) return null
    val st = s.settings
    val out = mutableListOf<Long>()
    val last = s.glucose.maxByOrNull { it.at }
    val f = s.activeFast
    if (last != null && now - last.at < 3 * 3_600_000L) when (glucoseAlert(last.mgdl, f != null && last.at >= f.start, st)) {
        GlucoseAlert.URGENT_LOW, GlucoseAlert.LOW -> out += last.at + 15 * 60_000L
        GlucoseAlert.RECHECK, GlucoseAlert.HIGH, GlucoseAlert.CHECK_KETONES -> out += last.at + 60 * 60_000L
        else -> {}
    }
    if (f != null) {
        val from = maxOf(f.start, s.glucose.filter { it.at >= f.start }.maxOfOrNull { it.at } ?: f.start)
        var t = from + checkEveryMin(st) * 60_000L
        while (t <= now) t += checkEveryMin(st) * 60_000L
        // Outside awake hours: the morning instead (night lows are for the doctor's plan and sensors).
        val m = java.time.Instant.ofEpochMilli(t).atZone(zone).let { it.hour * 60 + it.minute }
        if (m < st.awakeFromMin || m >= st.awakeToMin) {
            var d = java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
            if (m >= st.awakeToMin) d = d.plusDays(1)
            t = dayAt(d, st.awakeFromMin, zone)
        }
        out += t
    }
    if ("meal" in st.diabPrompts) for (meal in s.meals) {
        val due = meal.at + 2 * 3_600_000L
        if (due > now && s.glucose.none { it.at > meal.at + 90 * 60_000L }) out += due
    }
    return out.filter { it > now }.minOrNull()
}
