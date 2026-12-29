package com.cavylife

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.time.ZoneId

const val CH_LIVE = "fast_live"
const val CH_REMIND = "reminders"
const val CH_REST = "rest"
const val CH_DOWNLOAD = "downloads"
const val CH_WORKOUT = "workout"
const val CH_WATCH = "watch"
const val DOWNLOAD_ID = 3
const val LIVE_ID = 1
const val WORKOUT_ID = 2

object Alarms {
    fun channels(context: Context) {
        val ctx = context.localized()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_LIVE, ctx.getString(R.string.ch_live), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, ctx.getString(R.string.ch_remind), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_DOWNLOAD, ctx.getString(R.string.ch_download), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_REST, ctx.getString(R.string.ch_rest), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true); vibrationPattern = longArrayOf(0, 300, 150, 300)
        })
        // For the watch: alerting, not grouped, so watch apps (Notify for Mi Band...) forward it.
        nm.createNotificationChannel(NotificationChannel(CH_WATCH, ctx.getString(R.string.ch_watch), NotificationManager.IMPORTANCE_HIGH).apply {
            enableVibration(true); vibrationPattern = longArrayOf(0, 250, 120, 250)
        })
        // Workout controls on the lock screen: silent channels (LOW) are hidden there on many phones, so this one is DEFAULT with no sound.
        nm.createNotificationChannel(NotificationChannel(CH_WORKOUT, ctx.getString(R.string.ch_workout), NotificationManager.IMPORTANCE_DEFAULT).apply {
            setSound(null, null); enableVibration(false); lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        })
    }

    /** One alarm at a time: the soonest upcoming event. Rescheduled after every change and after each alarm. */
    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val next = nextEvents(App.store.state.value, System.currentTimeMillis(), ZoneId.systemDefault()).firstOrNull()
        val pi = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, AlarmReceiver::class.java).putExtra("at", next?.at ?: 0L),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.cancel(pi)
        if (next == null) return
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.at, pi)
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)

    /** The app on [tab] (or "EXERCISE"): the free space of a widget opens the page the widget is about. */
    fun openPage(ctx: Context, tab: String): PendingIntent = PendingIntent.getActivity(ctx, 80 + listOf("HOME", "FOOD", "EXERCISE").indexOf(tab),
        Intent(ctx, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun waterAction(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 1,
        Intent(ctx, WaterPopup::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)

    /** A medicine dose: Taken / Snooze 10 min / Skip right from the notification (one notification per medicine). */
    private fun postMed(ctx: Context, s: AppState, e: Event) {
        val m = s.meds.firstOrNull { it.id == e.med } ?: return
        val due = e.due ?: return
        if (doseLog(s, m.id, due) != null) return
        val id = medNotifId(m.id)
        fun act(kind: String, code: Int) = PendingIntent.getBroadcast(ctx, id * 4 + code, Intent(ctx, MedReceiver::class.java)
            .putExtra("kind", kind).putExtra("med", m.id).putExtra("due", due), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = listOfNotNull(m.dose.ifBlank { null },
            when (m.food) { 1 -> ctx.getString(R.string.med_with_food); 2 -> ctx.getString(R.string.med_empty); else -> null },
            daysLeft(m)?.takeIf { needsRefill(m) }?.let { ctx.getString(R.string.med_refill, it) }).joinToString(" · ")
        val b = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon())
            .setContentTitle(if (s.petOn()) petTitle(ctx, s, EventKind.MED, m.name) else ("💊 " + ctx.getString(R.string.med_time, m.name)).calmIf(s)).setContentText(text)
            .setContentIntent(openApp(ctx)).setAutoCancel(true)
            .addAction(0, ctx.getString(R.string.med_taken), act("take", 0))
            .addAction(0, ctx.getString(R.string.med_snooze), act("snooze", 1))
            .addAction(0, ctx.getString(R.string.med_skip), act("skip", 2))
        // Not mandatory: one quiet reminder in the shade, not sent to the watch.
        if (m.optional) { if (s.petOn()) petStyle(ctx, s, EventKind.MED, b); notifyGrouped(ctx, id, b.setSilent(true)); return }
        send(ctx, s, EventKind.MED, id, b)
    }

    /** Which notifications go to the watch, by the switches in Me > Notifications. */
    fun forWatch(n: Notif, k: EventKind) = when (k) {
        EventKind.STAGE, EventKind.WATCH_HOUR -> n.watchFast
        EventKind.GOAL_REACHED -> n.watchFast || n.watchMilestones
        EventKind.REST -> n.watchRest
        EventKind.REFRESH -> false
        else -> n.watchRemind
    }

    /** For the watch: its own alerting channel, no group (watch apps skip grouped ones); else the usual group. */
    @Suppress("MissingPermission")
    private fun send(ctx: Context, s: AppState, k: EventKind, id: Int, b: NotificationCompat.Builder): Unit {
        if (s.petOn()) petStyle(ctx, s, k, b)
        sendNow(ctx, s, k, id, b)
    }

    /** Tamagotchi mode: same notifications at the same times, written as the pet, with the pixel icon. */
    fun petTitle(ctx: Context, s: AppState, k: EventKind, med: String? = null): String? {
        val n = s.profile?.cavyName ?: "Bolota"
        return when (k) {
            EventKind.WATER -> ctx.getString(R.string.tm_n_water, n); EventKind.START_REMINDER -> ctx.getString(R.string.tm_n_start, n)
            EventKind.GOAL_REACHED -> ctx.getString(R.string.tm_n_goal, n); EventKind.STAGE -> ctx.getString(R.string.tm_n_stage, n)
            EventKind.WINDOW_CLOSING -> ctx.getString(R.string.tm_n_window, n); EventKind.ELECTROLYTES -> ctx.getString(R.string.tm_n_salt, n)
            EventKind.WEIGH -> ctx.getString(R.string.tm_n_weigh, n); EventKind.GLUCOSE -> ctx.getString(R.string.tm_n_glucose, n)
            EventKind.REST -> ctx.getString(R.string.tm_n_rest, n); EventKind.MED -> ctx.getString(R.string.tm_n_med, n, med ?: "")
            else -> null
        }
    }
    private fun petStyle(ctx: Context, s: AppState, k: EventKind, b: NotificationCompat.Builder) {
        b.setSmallIcon(R.drawable.ic_stat_pixel)
        if (k != EventKind.MED) petTitle(ctx, s, k)?.let { b.setContentTitle(it) }
    }

    @Suppress("MissingPermission")
    private fun sendNow(ctx: Context, s: AppState, k: EventKind, id: Int, b: NotificationCompat.Builder) {
        // A task rings at the time you chose for it, also outside the reminder hours (then only on the phone).
        if (!forWatch(s.settings.notif, k) || k == EventKind.TASK && !inReminderHours(s, System.currentTimeMillis())) return notifyGrouped(ctx, id, b)
        // Watch alerts keep the phone's reminder hours: outside them nothing is sent (owner's choice, not even to the phone).
        if (inReminderHours(s, System.currentTimeMillis())) NotificationManagerCompat.from(ctx).notify(id, b.setChannelId(CH_WATCH).setPriority(NotificationCompat.PRIORITY_HIGH).build())
    }

    /**
     * Watch check: null when a test can go out (sent in [delayMs], time to lock the phone: many watch apps forward only then),
     * else what blocks it: "app" (notifications off for CavyLife) or "channel" (the For your watch channel turned off).
     */
    @Suppress("MissingPermission")
    fun watchTest(context: Context, delayMs: Long = 10_000): String? {
        val ctx = context.localized()
        val nm = NotificationManagerCompat.from(ctx)
        if (!canNotify(ctx) || !nm.areNotificationsEnabled()) return "app"
        channels(ctx)
        if ((nm.getNotificationChannel(CH_WATCH)?.importance ?: 0) == NotificationManagerCompat.IMPORTANCE_NONE) return "channel"
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            nm.notify(9_101, NotificationCompat.Builder(ctx, CH_WATCH).setSmallIcon(statIcon())
                .setContentTitle(ctx.getString(R.string.watch_test_title)).setContentText(ctx.getString(R.string.watch_test_text))
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(openApp(ctx)).setAutoCancel(true).build())
        }, delayMs)
        return null
    }

    /** A milestone (carrots, badges) for the watch, when that switch is on. */
    @Suppress("MissingPermission")
    fun milestone(context: Context, s: AppState, title: String, text: String) {
        if (!s.settings.notif.watchMilestones || !canNotify(context) || !inReminderHours(s, System.currentTimeMillis())) return
        NotificationManagerCompat.from(context).notify(9_100, NotificationCompat.Builder(context, CH_WATCH).setSmallIcon(statIcon())
            .setContentTitle(title.calmIf(s)).setContentText(text).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context)).setAutoCancel(true).build())
    }

    private const val GROUP = "cavylife"
    private const val SUMMARY_ID = 9_000

    /** Reminders, meds and rest alerts share one group: with two or more showing, Android folds them under a summary. */
    @Suppress("MissingPermission")
    private fun notifyGrouped(ctx: Context, id: Int, b: NotificationCompat.Builder) {
        val nm = NotificationManagerCompat.from(ctx)
        nm.notify(id, b.setGroup(GROUP).build())
        val shown = ctx.getSystemService(android.app.NotificationManager::class.java).activeNotifications
            .filter { it.notification.group == GROUP && it.id != SUMMARY_ID }
        if (shown.size < 2) return
        val inbox = NotificationCompat.InboxStyle()
        for (n in shown) n.notification.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.let { inbox.addLine(it) }
        nm.notify(SUMMARY_ID, NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon())
            .setContentTitle(ctx.getString(R.string.n_group, shown.size)).setStyle(inbox)
            .setGroup(GROUP).setGroupSummary(true).setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setContentIntent(openApp(ctx)).setAutoCancel(true).build())
    }

    fun medNotifId(medId: Long) = 500 + (medId % 400).toInt()

    fun canNotify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, s: AppState, e: Event, now: Long) {
        if (e.kind == EventKind.REFRESH || !canNotify(context)) return
        val ctx = context.localized()
        val name = s.profile?.cavyName ?: "Bolota"
        val (title, text) = when (e.kind) {
            EventKind.STAGE -> "${stageEmoji(e.stage!!)} ${ctx.resources.getStringArray(R.array.stage_names)[e.stage.ordinal]}" to
                ctx.resources.getStringArray(R.array.stage_desc)[e.stage.ordinal]
            EventKind.GOAL_REACHED -> ctx.getString(R.string.n_goal_title) to ctx.cavyLine(s, R.string.n_goal_text, R.string.n_goal_text_plain, name, fmtGoal(s.activeFast?.goalMin ?: s.goalMin))
            EventKind.WATER -> {
                if (!cavyLook(s, now, ZoneId.systemDefault()).thirsty) return
                ctx.cavyLine(s, R.string.n_water_title, R.string.n_water_title_plain, name) to ctx.getString(R.string.n_water_text)
            }
            EventKind.WINDOW_CLOSING -> ctx.getString(R.string.n_window_title) to ctx.getString(R.string.n_window_text)
            EventKind.START_REMINDER -> {
                if (s.activeFast != null) return
                ctx.getString(R.string.n_start_title) to ctx.getString(R.string.n_start_text)
            }
            EventKind.ELECTROLYTES -> ctx.getString(R.string.n_electro_title) to ctx.getString(R.string.n_electro_text)
            EventKind.REFRESH -> return
            EventKind.MED -> { postMed(ctx, s, e); return }
            EventKind.GLUCOSE -> {
                if (!s.has(Module.DIABETES)) return
                val b = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon())
                    .setContentTitle(ctx.getString(R.string.gl_n_title)).setContentText(ctx.getString(R.string.gl_n_text))
                    .setContentIntent(openApp(ctx)).setAutoCancel(true)
                    .addAction(0, ctx.getString(R.string.gl_log_short), PendingIntent.getActivity(ctx, 44, Intent(ctx, GlucosePopup::class.java)
                        .putExtra("tag", "check").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                send(ctx, s, e.kind, 100 + e.kind.ordinal, b)
                return
            }
            EventKind.WATCH_HOUR -> {
                val f = s.activeFast ?: return
                val el = (now - f.start) / 60_000; val left = f.goalMin - el
                ctx.getString(R.string.n_hour_title, el / 60) to
                    if (left > 0) ctx.getString(R.string.n_hour_left, fmtHm(left), fmtGoal(f.goalMin)) else ctx.getString(R.string.n_hour_past, fmtHm(-left))
            }
            EventKind.REST -> {
                val w = s.activeWorkout ?: return
                if (App.instance.foreground && !s.settings.notif.watchRest) return
                val next = w.steps.getOrNull(w.current)?.let { st -> setOnScreen(w)?.let { j ->
                    ExDb.byId(ctx, st.exId)?.let { ex -> ctx.getString(R.string.n_next_set, ExDb.name(ctx, ex), j + 1, st.sets.size) } } }
                val b = NotificationCompat.Builder(ctx, CH_REST).setSmallIcon(statIcon())
                    .setContentTitle(ctx.getString(R.string.rest_over_title)).setContentText(next ?: ctx.cavyLine(s, R.string.rest_over_text, R.string.rest_over_text_plain, name))
                    .setContentIntent(openApp(ctx)).setAutoCancel(true).setTimeoutAfter(60_000)
                    .setSilent(!s.settings.restSound && !s.settings.restVibrate && !s.settings.notif.watchRest)
                send(ctx, s, e.kind, 100 + e.kind.ordinal, b)
                return
            }
            EventKind.WEIGH -> {
                if (s.weights.any { it.at > now - 3 * 86_400_000L }) return
                ctx.getString(R.string.n_weigh_title, name) to ctx.getString(R.string.n_weigh_text)
            }
            EventKind.READ -> {
                val left = s.settings.readGoal - pagesOn(s, java.time.Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate(), ZoneId.systemDefault())
                if (left <= 0) return
                ctx.getString(R.string.n_read_title) to ctx.getString(R.string.n_read_text, left) + (openBooks(s).firstOrNull()?.let { " · " + it.title } ?: "")
            }
            EventKind.HABIT -> {
                val h = s.habits.localized(ctx).list.firstOrNull { it.id == e.med } ?: return
                val d = java.time.Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
                if (s.habits.mark(h.id, d)?.let { it.done || it.skip } == true || h.perWeek > 0 && weekCount(s.habits, h, d) >= h.perWeek) return
                val b = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon())
                    .setContentTitle((h.emoji + " " + h.name).calmIf(s)).setContentText(ctx.getString(R.string.n_habit)).setContentIntent(openApp(ctx)).setAutoCancel(true)
                send(ctx, s, e.kind, 30_000 + (h.id % 10_000).toInt(), b) // one line per habit
                return
            }
            EventKind.TASK -> {
                val t = s.tasks.task(e.med)?.takeIf { it.done == null } ?: return
                fun act(kind: String, code: Int) = PendingIntent.getBroadcast(ctx, taskNotifId(t.id) * 2 + code, Intent(ctx, TaskReceiver::class.java).putExtra("kind", kind).putExtra("task", t.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val b = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon()).setContentTitle(("☑️ " + t.name).calmIf(s)).setContentText(t.note.ifBlank { ctx.getString(R.string.tk_title) })
                    .setContentIntent(openTask(ctx, t.id)).setAutoCancel(true)
                    .addAction(0, ctx.getString(R.string.tk_finish), act("done", 0)).addAction(0, ctx.getString(R.string.tk_snooze), act("snooze", 1))
                send(ctx, s, e.kind, taskNotifId(t.id), b)
                return
            }
            EventKind.TIMER -> {
                val t = s.habits.timer ?: return
                App.store.update { it.copy(habits = endTimer(it.habits, now)) }
                if (App.instance.foreground) return // the screen plays the sound
                ctx.getString(R.string.n_timer) to ctx.getString(when (t.kind) { "focus" -> R.string.n_timer_focus; "break" -> R.string.n_timer_break; else -> R.string.n_timer_calm })
            }
            EventKind.WEEKLY -> {
                val text = weekText(ctx, weekReport(s, now, ZoneId.systemDefault()))
                val b = NotificationCompat.Builder(ctx, CH_REMIND).setSmallIcon(statIcon())
                    .setContentTitle(ctx.getString(R.string.wr_title)).setContentText(text.lineSequence().first())
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(openApp(ctx)).setAutoCancel(true)
                    .addAction(0, ctx.getString(R.string.share), PendingIntent.getActivity(ctx, 45,
                        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ctx.getString(R.string.wr_title) + "\n" + text), null)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                send(ctx, s, e.kind, 100 + e.kind.ordinal, b)
                return
            }
        }
        val b = NotificationCompat.Builder(ctx, CH_REMIND)
            .setSmallIcon(statIcon()).setContentTitle(title.calmIf(s)).setContentText(text.calmIf(s))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text.calmIf(s)))
            .setContentIntent(openApp(ctx)).setAutoCancel(true)
        if (e.kind == EventKind.WATER) b.addAction(0, ctx.getString(R.string.add_glass), waterAction(ctx))
        send(ctx, s, e.kind, 100 + e.kind.ordinal, b)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val at = intent.getLongExtra("at", 0L)
        val s = App.store.state.value
        val now = System.currentTimeMillis()
        // Everything due at this moment (two events can share a time, e.g. goal 16h + ketosis).
        for (e in nextEvents(s, at - 1, ZoneId.systemDefault()).filter { it.at == at }) Alarms.post(ctx, s, e, now)
        App.instance.refresh()
    }
}

fun taskNotifId(id: Long) = 40_000 + (id % 10_000).toInt()

/** Done / In 1 hour from a task's notification. */
class TaskReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra("task", 0); val now = System.currentTimeMillis()
        App.store.update { s -> s.copy(tasks = when {
            s.tasks.task(id)?.done != null -> s.tasks // ticked meanwhile
            intent.getStringExtra("kind") == "done" -> tick(s.tasks, id, now, ZoneId.systemDefault())
            else -> s.tasks.copy(items = s.tasks.items.map { if (it.id == id) it.copy(snooze = now + 3_600_000) else it })
        }) }
        NotificationManagerCompat.from(ctx).cancel(taskNotifId(id))
        App.store.flush() // a notification button: save before Android closes the app
    }
}

/** Boot, clock or time-zone change: put the alarm and live notification back. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) = App.instance.refresh()
}

object LiveNotification {
    fun update(context: Context, s: AppState) {
        val ctx = context.localized()
        val nm = NotificationManagerCompat.from(ctx)
        workout(ctx, nm, s)
        val f = s.activeFast
        if (!Alarms.canNotify(ctx)) { nm.cancel(LIVE_ID); return }
        val now = System.currentTimeMillis()
        if (f == null) { eating(ctx, nm, s, now); return }
        val st = stageAt(elapsedMin(f, now))
        val done = ((now - f.start).toFloat() / (f.goalMin * 60_000L)).coerceIn(0f, 1f)
        val colour = stageColor(st).toInt()
        val n = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(ringIcon(ctx, s, done))
            .setLargeIcon(ringPicture(ctx, s, done, colour))
            .setColor(stageColor(st).toInt()) // the stage's colour
            .setContentTitle("${stageEmoji(st)} ${ctx.resources.getStringArray(R.array.stage_names)[st.ordinal]}".calmIf(s))
            .setContentText(ctx.getString(R.string.live_text, fmtGoal(f.goalMin), fmtClock(f.start + f.goalMin * 60_000L, ZoneId.systemDefault())))
            // Counts down to the goal, then up past it (a REFRESH alarm redraws at the goal).
            .setUsesChronometer(true).setChronometerCountDown(now < f.start + f.goalMin * 60_000L).setWhen(f.start + f.goalMin * 60_000L).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(Alarms.openApp(ctx))
            .apply { if (s.has(Module.WATER)) addAction(0, ctx.getString(R.string.add_glass), Alarms.waterAction(ctx)) }
            .apply { if (s.has(Module.EXERCISE)) addAction(0, ctx.getString(R.string.card_stairs), stairsAction(ctx)) }
            .build()
        @Suppress("MissingPermission")
        nm.notify(LIVE_ID, n)
        redrawSoon(ctx, now, f.start + f.goalMin * 60_000L)
    }

    /** The eating window: counts down to its end, the ring empties; Start fast and Log meal buttons. */
    private fun eating(ctx: Context, nm: NotificationManagerCompat, s: AppState, now: Long) {
        val last = s.fasts.filter { it.end != null }.maxByOrNull { it.end!! }
        val wEnd = last?.let { windowEnd(it, s.goalMin, s.meals) }
        // No meal yet since the fast ended (within a day): the window waits for the first meal, like the ring on Home.
        val waitUntil = last?.end?.plus(86_400_000L)
        val waiting = wEnd == null && waitUntil != null && waitUntil > now && windowTargetMin(s.goalMin) > 0
        if (!s.settings.eatNotif || last == null || (!waiting && (wEnd == null || wEnd <= now))) { nm.cancel(LIVE_ID); return }
        val left = if (waiting) 1f else ((wEnd!! - now).toFloat() / (windowTargetMin(s.goalMin) * 60_000L)).coerceIn(0f, 1f)
        val n = NotificationCompat.Builder(ctx, CH_LIVE)
            .setSmallIcon(ringIcon(ctx, s, left))
            .setLargeIcon(ringPicture(ctx, s, left, EAT_COLOUR))
            .setColor(EAT_COLOUR)
            .setContentTitle(("🥗 " + ctx.getString(R.string.eat_live_title)).calmIf(s))
            .apply {
                if (waiting) setContentText(ctx.getString(R.string.window_waits)).setShowWhen(false)
                else setContentText(ctx.getString(R.string.eat_live_text, fmtClock(wEnd!!, ZoneId.systemDefault())))
                    .setUsesChronometer(true).setChronometerCountDown(true).setWhen(wEnd).setShowWhen(true)
            }
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(Alarms.openApp(ctx))
            .addAction(0, ctx.getString(R.string.start_fast), PendingIntent.getBroadcast(ctx, 40, Intent(ctx, StartFastReceiver::class.java), PendingIntent.FLAG_IMMUTABLE))
            .addAction(0, ctx.getString(R.string.log_meal), PendingIntent.getActivity(ctx, 41, Intent(ctx, EatPopup::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
            .apply { if (s.has(Module.EXERCISE)) addAction(0, ctx.getString(R.string.card_stairs), stairsAction(ctx)) }
            .build()
        @Suppress("MissingPermission")
        nm.notify(LIVE_ID, n)
        redrawSoon(ctx, now, if (waiting) waitUntil!! else wEnd!!)
    }

    private const val EAT_COLOUR = 0xFF6BA368.toInt()

    /** The ring moves on every 5 minutes. Not a wake-up alarm: while the phone sleeps nobody sees it anyway. */
    private fun redrawSoon(ctx: Context, now: Long, until: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 42, Intent(ctx, BootReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.set(AlarmManager.RTC, minOf(now + 5 * 60_000L, until.takeIf { it > now } ?: Long.MAX_VALUE), pi)
    }

    /** Status bar icon: the cavy (not in serious mode) inside a ring filled to [done] (Android draws it in one colour, so the track is see-through). */
    private fun ringIcon(ctx: Context, s: AppState, done: Float): androidx.core.graphics.drawable.IconCompat {
        val px = 96
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        if (!s.serious()) ContextCompat.getDrawable(ctx, R.drawable.ic_stat)?.apply { setBounds(22, 22, px - 22, px - 22); setTint(android.graphics.Color.WHITE); draw(c) }
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 9f; color = android.graphics.Color.WHITE; strokeCap = android.graphics.Paint.Cap.ROUND }
        val r = android.graphics.RectF(6f, 6f, px - 6f, px - 6f)
        p.alpha = 80; c.drawOval(r, p)
        p.alpha = 255; c.drawArc(r, -90f, 360f * done, false, p)
        return androidx.core.graphics.drawable.IconCompat.createWithBitmap(bmp)
    }

    /** The colour picture: the app's icon inside the same ring as the Home screen (only the ring in serious mode). */
    internal fun ringPicture(ctx: Context, s: AppState, done: Float, colour: Int): android.graphics.Bitmap {
        val px = 192
        val bmp = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        if (!s.serious()) {
            c.save()
            c.clipPath(android.graphics.Path().apply { addCircle(px / 2f, px / 2f, 72f, android.graphics.Path.Direction.CW) })
            for (d in listOf(R.drawable.ic_bg, R.drawable.ic_fg)) ContextCompat.getDrawable(ctx, d)?.apply { setBounds(-19, -23, px + 19, px + 15); draw(c) }
            c.restore()
        }
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 14f; strokeCap = android.graphics.Paint.Cap.ROUND }
        val r = android.graphics.RectF(9f, 9f, px - 9f, px - 9f)
        p.color = 0x33888888; c.drawOval(r, p)
        p.color = colour; c.drawArc(r, -90f, 360f * done, false, p)
        return bmp
    }

    /** While working out: elapsed time, or the rest countdown, and the current exercise. */
    private fun workout(ctx: Context, nm: NotificationManagerCompat, s: AppState) {
        val w = s.activeWorkout
        if (w == null || !s.settings.workoutNotif || !Alarms.canNotify(ctx)) { nm.cancel(WORKOUT_ID); return }
        val now = System.currentTimeMillis()
        val resting = s.restUntil > now
        val st = w.steps.getOrNull(w.current)
        val ex = st?.let { ExDb.byId(ctx, it.exId) }
        // The set on screen, so the lock screen says what comes next ("Bench press · 8×65 kg").
        val j = setOnScreen(w)
        val next = j?.let { st?.let { x -> (if (w.partner != null && w.pTurn) x.pSets else x.sets).getOrNull(it) } }?.let { setText(it, st?.timed == true) }
        val who = if (w.partner != null && w.pTurn) s.partners.firstOrNull { it.id == w.partner }?.name?.let { "$it · " } ?: "" else ""
        val text = when {
            resting -> ctx.getString(R.string.resting) + (next?.let { " · " + ctx.getString(R.string.n_next, who + it) } ?: "")
            ex != null -> ExDb.name(ctx, ex) + (next?.let { " · $who$it" } ?: "")
            else -> ctx.getString(R.string.keep_going)
        }
        fun act(kind: String, code: Int) = PendingIntent.getBroadcast(ctx, 60 + code, Intent(ctx, WorkoutReceiver::class.java).putExtra("kind", kind),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .apply {
                // Lock-screen controls: Done for the set on screen; while resting +30 s and Skip.
                if (w.activity == Activity.WEIGHTS && j != null && st?.sets?.getOrNull(j)?.done == false && !resting) addAction(0, ctx.getString(R.string.done), act("done", 0))
                if (resting) { addAction(0, "+30 s", act("more", 1)); addAction(0, ctx.getString(R.string.skip), act("skip", 2)) }
            }
            .setSmallIcon(statIcon())
            .setContentTitle("${activityEmoji(w.activity)} ${activityName(ctx, w)}".calmIf(s)).setContentText(text)
            .setUsesChronometer(true).setChronometerCountDown(resting).setWhen(if (resting) s.restUntil else w.start).setShowWhen(true)
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setContentIntent(Alarms.openApp(ctx))
            .build()
        @Suppress("MissingPermission")
        nm.notify(WORKOUT_ID, n)
    }
}

/** "Start fast" from the eating-window notification: starts now, like the button on Home. */
class StartFastReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        App.store.update { s -> (startFast(s, now, now) as? EditResult.Ok)?.state ?: s }
        App.store.flush() // a notification button: save before Android closes the app
    }
}

/** Taken / Snooze / Skip from a medicine notification. */
class MedReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val med = intent.getLongExtra("med", 0); val due = intent.getLongExtra("due", 0); val now = System.currentTimeMillis()
        App.store.update { s ->
            when (intent.getStringExtra("kind")) { "take" -> takeDose(s, med, due, now); "skip" -> skipDose(s, med, due, now); "snooze" -> snoozeDose(s, med, due, now); else -> s }
        }
        NotificationManagerCompat.from(ctx).cancel(Alarms.medNotifId(med))
        App.store.flush() // a notification button: save before Android closes the app
    }
}

/** "Took the stairs" from a notification: asks the flights in a popup over whatever is on screen. */
fun stairsAction(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 43,
    Intent(ctx, StairsPopup::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)

/** Lock-screen workout buttons: Done (the set on screen), +30 s and Skip rest. */
class WorkoutReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        App.store.update { s ->
            when (intent.getStringExtra("kind")) {
                "more" -> s.copy(restUntil = maxOf(s.restUntil, now) + 30_000)
                "skip" -> s.copy(restUntil = 0)
                "done" -> s.activeWorkout?.let { w -> setOnScreen(w)?.let { j ->
                    if (w.partner != null) tickCouples(s, w.current, j, now) else tickSet(s, w.current, j, now) } } ?: s
                else -> s
            }
        }
        App.store.flush() // a notification button: save before Android closes the app
    }
}
