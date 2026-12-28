package com.cavylife

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.ZoneId

class SmallWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
}

class WideWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
}

class ExerciseWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
}

class EatDrinkWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
}

class ExerciseWidgetBig : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
}

/** Redraw every widget from the current state. Timers are system Chronometers, so they stay right between updates. */
fun updateWidgets(context: Context) {
    val ctx = context.localized()
    val m = AppWidgetManager.getInstance(ctx)
    val small = m.getAppWidgetIds(ComponentName(ctx, SmallWidget::class.java))
    val wide = m.getAppWidgetIds(ComponentName(ctx, WideWidget::class.java))
    val ex = m.getAppWidgetIds(ComponentName(ctx, ExerciseWidget::class.java))
    if (ex.isNotEmpty()) updateExerciseWidgets(ctx, m, ex, false)
    val eat = m.getAppWidgetIds(ComponentName(ctx, EatDrinkWidget::class.java))
    if (eat.isNotEmpty()) {
        val s = App.store.state.value
        val now = System.currentTimeMillis()
        val v = RemoteViews(ctx.packageName, R.layout.widget_eat)
        v.cavyOrNone(s) { cavyBitmap(cavyLook(s, now, ZoneId.systemDefault()).copy(scene = true), 200) }
        v.setTextViewText(R.id.state, s.activeFast?.let { "⏳ " + fmtHm((now - it.start) / 60_000) } ?: ctx.getString(R.string.eating_window_short))
        v.setOnClickPendingIntent(R.id.root, Alarms.openPage(ctx, if (s.has(Module.FOOD)) "FOOD" else "HOME"))
        v.setOnClickPendingIntent(R.id.drink, Alarms.waterAction(ctx))
        v.setViewVisibility(R.id.drink, if (s.has(Module.WATER)) android.view.View.VISIBLE else android.view.View.GONE)
        v.setOnClickPendingIntent(R.id.eat, android.app.PendingIntent.getActivity(ctx, 30,
            android.content.Intent(ctx, EatPopup::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK), android.app.PendingIntent.FLAG_IMMUTABLE))
        for (id in eat) m.updateAppWidget(id, v)
    }
    updateTaskWidgets(ctx, m); updateNoteWidgets(ctx, m)
    val exBig = m.getAppWidgetIds(ComponentName(ctx, ExerciseWidgetBig::class.java))
    if (exBig.isNotEmpty()) updateExerciseWidgets(ctx, m, exBig, true)
    if (small.isEmpty() && wide.isEmpty()) return
    val s = App.store.state.value
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val cavy = cavyBitmap(cavyLook(s, now, zone).copy(scene = true), 240)
    val f = s.activeFast
    val names = ctx.resources.getStringArray(R.array.stage_names)
    val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! }
    val wEnd = last?.let { windowEnd(it, s.goalMin, s.meals) }?.takeIf { it > now }

    fun RemoteViews.fill(): RemoteViews {
        cavyOrNone(s) { cavy }
        setOnClickPendingIntent(R.id.root, Alarms.openPage(ctx, "HOME"))
        when {
            f != null -> {
                setViewVisibility(R.id.timer, View.VISIBLE)
                // Time to the goal, then "+" past it. Plain text redrawn every minute: some launchers (Xiaomi) count widget countdowns the wrong way.
                val goalAt = f.start + f.goalMin * 60_000L
                setTextViewText(R.id.timer, if (now < goalAt) fmtHm((goalAt - now + 59_999) / 60_000) else "+" + fmtHm((now - goalAt) / 60_000))
                val st = stageAt(elapsedMin(f, now))
                setTextViewText(R.id.stage, "${stageEmoji(st)} ${names[st.ordinal]}")
            }
            wEnd != null -> {
                setViewVisibility(R.id.timer, View.VISIBLE)
                setTextViewText(R.id.timer, fmtHm((wEnd - now + 59_999) / 60_000))
                setTextViewText(R.id.stage, ctx.getString(R.string.until_next_fast) + " · " + ctx.getString(R.string.w_closes, fmtClock(wEnd, zone)))
            }
            else -> {
                setViewVisibility(R.id.timer, View.GONE)
                setTextViewText(R.id.stage, ctx.getString(R.string.ready))
            }
        }
        return this
    }

    // A timer on screen: redraw on the next minute (not a wake-up alarm, so nothing runs while the phone sleeps).
    if (f != null || wEnd != null) {
        val pi = android.app.PendingIntent.getBroadcast(ctx, 43, android.content.Intent(ctx, BootReceiver::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
        ctx.getSystemService(android.app.AlarmManager::class.java).set(android.app.AlarmManager.RTC, (now / 60_000 + 1) * 60_000, pi)
    }
    for (id in small) m.updateAppWidget(id, RemoteViews(ctx.packageName, R.layout.widget_small).fill())
    for (id in wide) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_wide).fill()
        val progress = if (f == null) 0 else ((now - f.start) * 100 / (f.goalMin * 60_000L)).toInt().coerceIn(0, 100)
        v.setProgressBar(R.id.progress, 100, progress, false)
        v.setViewVisibility(R.id.progress, if (f == null) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.goal, if (f == null) "" else "→ ${fmtGoal(f.goalMin)}")
        val drunk = waterTodayMl(s.drinks, now, zone)
        v.setTextViewText(R.id.water, "${fmtLitres(drunk, 2)}/${fmtLitres(waterTargetMl(s))} L")
        v.setImageViewBitmap(R.id.add_water, glassBitmap((40 * ctx.resources.displayMetrics.density).toInt(), drunk.toFloat() / waterTargetMl(s), face = !s.serious()))
        // The bar takes the current stage's colour (RemoteViews can only set tints from Android 12).
        if (f != null && android.os.Build.VERSION.SDK_INT >= 31)
            v.setColorStateList(R.id.progress, "setProgressTintList", android.content.res.ColorStateList.valueOf(stageColor(stageAt(elapsedMin(f, now))).toInt()))
        v.setOnClickPendingIntent(R.id.add_water, Alarms.waterAction(ctx))
        val w = if (s.has(Module.WATER)) android.view.View.VISIBLE else android.view.View.GONE // water module off: no water on the widget
        v.setViewVisibility(R.id.add_water, w); v.setViewVisibility(R.id.water, w)
        m.updateAppWidget(id, v)
    }
}

/** Exercise widgets (4×1 and 4×2): cavy in its headband, today's minutes and calories, steps, quick starts + Workout; live timer while exercising. */
private fun updateExerciseWidgets(ctx: Context, m: AppWidgetManager, ids: IntArray, big: Boolean) {
    val s = App.store.state.value
    val now = System.currentTimeMillis()
    val zone = ZoneId.systemDefault()
    val v = RemoteViews(ctx.packageName, if (big) R.layout.widget_exercise_big else R.layout.widget_exercise)
    v.cavyOrNone(s) { cavyBitmap(cavyLook(s, now, zone).copy(headband = true), 240) }
    v.setOnClickPendingIntent(R.id.root, Alarms.openPage(ctx, if (s.has(Module.EXERCISE)) "EXERCISE" else "HOME"))
    val btns = listOf(Triple(R.id.btn0, R.id.emo0, R.id.lab0), Triple(R.id.btn1, R.id.emo1, R.id.lab1), Triple(R.id.btn2, R.id.emo2, R.id.lab2)) +
        if (big) listOf(Triple(R.id.btn3, R.id.emo3, R.id.lab3)) else emptyList()
    val steps = todaySteps(s, now, zone)
    val kg = currentKg(s)
    val w = s.activeWorkout
    if (w != null) {
        v.setViewVisibility(R.id.timer, View.VISIBLE)
        v.setChronometer(R.id.timer, SystemClock.elapsedRealtime() - (now - w.start), null, true)
        v.setTextViewText(R.id.title, "${w.emoji.ifEmpty { activityEmoji(w.activity) }} ${activityName(ctx, w)}".calmIf(s))
        val ex = w.steps.getOrNull(w.current)?.let { ExDb.byId(ctx, it.exId) }
        v.setTextViewText(R.id.sub, ex?.let { ExDb.name(ctx, it) } ?: ctx.getString(R.string.tap_to_open))
        for ((b, _, _) in btns) v.setViewVisibility(b, View.GONE)
    } else {
        v.setViewVisibility(R.id.timer, View.GONE)
        val kcal = todayWorkouts(s.workouts, now, zone).sumOf { kcal(it, metKg(s, now), now) } + stepsKcal(steps, kg)
        v.setTextViewText(R.id.title, ctx.getString(R.string.widget_ex_today, todayMinutes(s.workouts, now, zone), kcal))
        v.setTextViewText(R.id.sub, if (s.settings.healthConnect) ctx.getString(R.string.steps_of, steps, s.settings.stepGoal) else ctx.getString(R.string.widget_ex_hint))
        // Stairs always has a button (logged in a popup, the app does not open).
        val keys = quickKeys(s).filter { it != Activity.WEIGHTS.name && it != Activity.STAIRS.name }.take(btns.size - 2) + Activity.STAIRS.name + "MAKER"
        for ((i, b) in btns.withIndex()) {
            val k = keys.getOrNull(i)
            v.setViewVisibility(b.first, if (k == null) View.GONE else View.VISIBLE)
            if (k == null) continue
            val (emoji, label) = if (k == "MAKER") "🏋️" to ctx.getString(R.string.workout_short) else quickLabel(ctx, s, k).split(" ", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
            v.setTextViewText(b.second, if (s.serious()) "" else emoji); v.setTextViewText(b.third, label) // serious mode: words only
            val intent = (if (k == Activity.STAIRS.name) android.content.Intent(ctx, StairsPopup::class.java)
                else android.content.Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_START, k))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            v.setOnClickPendingIntent(b.first, android.app.PendingIntent.getActivity(ctx, (if (big) 20 else 10) + i, intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE))
        }
    }
    if (big) {
        v.setProgressBar(R.id.steps_bar, 100, (steps * 100 / s.settings.stepGoal.coerceAtLeast(1)).coerceIn(0, 100), false)
        v.setViewVisibility(R.id.steps_bar, if (s.settings.healthConnect && w == null) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.week, weekDots(s, now, zone, ctx.resources.configuration.locales[0]))
    }
    for (id in ids) m.updateAppWidget(id, v)
}

/** "S● T● Q○ …": this week's days, filled when something was logged. */
fun weekDots(s: AppState, now: Long, zone: ZoneId, locale: java.util.Locale): String {
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
    val days = s.workouts.filter { it.end != null && it.counts() }.map { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.toSet()
    return (0..6).joinToString(" ") { i ->
        val d = monday.plusDays(i.toLong())
        d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, locale) + if (d in days) "●" else if (d.isAfter(today)) "·" else "○"
    }
}

/** The widget's cavy picture, or none in serious mode. */
private fun RemoteViews.cavyOrNone(s: AppState, picture: () -> android.graphics.Bitmap) {
    if (s.serious()) { setViewVisibility(R.id.cavy, android.view.View.GONE); return }
    setViewVisibility(R.id.cavy, android.view.View.VISIBLE)
    setImageViewBitmap(R.id.cavy, picture())
}
