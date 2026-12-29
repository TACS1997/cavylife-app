package com.cavylife

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

// ---- Tasks widget: one list, ticked right on the home screen. Each widget has its own list. ----

private fun prefs(ctx: Context) = ctx.getSharedPreferences("taskwidget", Context.MODE_PRIVATE)
/** The list of widget [id]; the first one if it was deleted. */
private fun viewOf(ctx: Context, id: Int, st: TaskState): Long = prefs(ctx).getLong("w$id", 0).let { if (it < 0) it else st.target(it).id }

/** Something was done on widget [id]: the tasks page opens on the same list next time. */
private fun worked(ctx: Context, id: Int) { if (id > 0) App.store.update { it.copy(tasks = it.tasks.copy(at = viewOf(ctx, id, it.tasks))) } }

class TaskWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        // Placed from the app's menu: the launcher does not ask for the list, it is the one that was open.
        val p = prefs(ctx)
        if (p.contains("next")) ids.firstOrNull { !p.contains("w$it") }?.let { p.edit().putLong("w$it", p.getLong("next", 0)).remove("next").apply() }
        updateWidgets(ctx)
    }
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: Bundle) = updateWidgets(ctx) // resized
    override fun onDeleted(ctx: Context, ids: IntArray) = prefs(ctx).edit().apply { for (i in ids) remove("w$i") }.apply()
}

fun canPinTasks(ctx: Context) = AppWidgetManager.getInstance(ctx)?.isRequestPinAppWidgetSupported == true
fun pinTasks(ctx: Context, view: Long) {
    prefs(ctx).edit().putLong("next", view).apply()
    AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, TaskWidget::class.java), null, null)
}

/**
 * The rows of a widget list, sent together with the rest. Asking Android to refresh the rows apart made Android 15+ send the old widget
 * again with the new rows, so the title stayed as before. Android 11 only knows the older way ([service] and a refresh).
 */
fun RemoteViews.putRows(f: RemoteViewsService.RemoteViewsFactory, service: Intent) {
    if (android.os.Build.VERSION.SDK_INT < 31) { @Suppress("DEPRECATION") return setRemoteAdapter(R.id.rows, service) }
    f.onDataSetChanged()
    val b = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
    // shortcut: the first 100 rows (all must fit in one 1 MB message to the launcher), page them if someone keeps longer lists.
    for (i in 0 until minOf(f.count, 100)) b.addItem(f.getItemId(i), f.getViewAt(i))
    setRemoteAdapter(R.id.rows, b.build())
}
@Suppress("DEPRECATION") fun refreshRows(m: AppWidgetManager, ids: IntArray) { if (android.os.Build.VERSION.SDK_INT < 31) m.notifyAppWidgetViewDataChanged(ids, R.id.rows) }

/** The layout for widget [id] with [rows] dp of rows: when they don't fit, the one whose list fills the widget and scrolls. */
fun listLayout(ctx: Context, id: Int, rows: Int): Int {
    val h = AppWidgetManager.getInstance(ctx)?.getAppWidgetOptions(id)?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
    return if (rows > (if (h > 0) h else 180) - 62) R.layout.widget_tasks_full else R.layout.widget_tasks // 62 = title row and padding
}

/** Opens the app on the tasks page; [id] > 0: on that task. */
fun openTaskIntent(ctx: Context, id: Long): Intent = Intent(ctx, MainActivity::class.java).putExtra("task", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
fun openTask(ctx: Context, id: Long): PendingIntent = PendingIntent.getActivity(ctx, taskNotifId(id), openTaskIntent(ctx, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

private val later = android.os.Handler(android.os.Looper.getMainLooper())

fun updateTaskWidgets(ctx: Context, m: AppWidgetManager) {
    val ids = m.getAppWidgetIds(ComponentName(ctx, TaskWidget::class.java))
    if (ids.isEmpty()) return
    for (id in ids) m.updateAppWidget(id, taskViews(ctx, id))
    refreshRows(m, ids)
    val now = System.currentTimeMillis()
    // What was just ticked leaves the list a moment later. If Android closes the app before that, the next redraw does it.
    later.removeCallbacksAndMessages(null)
    App.store.state.value.tasks.items.mapNotNull { it.done }.filter { it > now - TICK_MS }.minOrNull()?.let { later.postDelayed({ Crashes.guard { updateTaskWidgets(App.instance.localized(), m) } }, it + TICK_MS - now + 100) }
}

/** Everything widget [id] shows. */
fun taskViews(ctx: Context, id: Int): RemoteViews {
    val st = App.store.state.value.tasks
    val now = System.currentTimeMillis()
    val today = LocalDate.now()
    val view = viewOf(ctx, id, st)
    val rows = TaskRows(App.instance, id).apply { onDataSetChanged() }
    val full = listLayout(ctx, id, rows.height()) == R.layout.widget_tasks_full
    val v = RemoteViews(ctx.packageName, listLayout(ctx, id, rows.height()))
    val left = open(st, view, now, today).count { it.done == null }
    v.setTextViewText(R.id.title, viewName(ctx, st, view) + " ▾")
    v.setTextViewText(R.id.count, if (left > 0) "$left" else "")
    v.setTextViewText(R.id.empty, ctx.getString(if (completed(st, view, now).isEmpty()) R.string.tk_none_short else R.string.tk_all_done))
    // The address makes each widget's rows and buttons its own (Android compares it, not the extras).
    fun of(c: Class<*>) = Intent(ctx, c).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).setData(Uri.parse("cavylife://tasks/$id"))
    fun open(c: Class<*>) = PendingIntent.getActivity(ctx, 0, of(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    v.putRows(rows, of(TaskRowsService::class.java))
    v.setEmptyView(R.id.rows, R.id.empty)
    v.setOnClickPendingIntent(R.id.title, open(TaskWidgetPick::class.java))
    v.setOnClickPendingIntent(R.id.add, open(TaskAddPopup::class.java))
    // The list is only as tall as its rows, so the space below them is the widget's own.
    val page = PendingIntent.getActivity(ctx, 0, openTaskIntent(ctx, 0).putExtra("list", view).setData(Uri.parse("cavylife://tasks/$id")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    for (r in listOf(if (full) R.id.head else R.id.root, R.id.count, R.id.empty)) v.setOnClickPendingIntent(r, page)
    // Mutable: each row fills in which task and what to do. An activity, since a broadcast may not open the app on every phone.
    v.setPendingIntentTemplate(R.id.rows, PendingIntent.getActivity(ctx, 0, of(TaskTap::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
    return v
}

class TaskRowsService : RemoteViewsService() {
    override fun onGetViewFactory(i: Intent): RemoteViewsFactory = TaskRows(applicationContext, i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
}

class TaskRows(private val app: Context, private val widget: Int) : RemoteViewsService.RemoteViewsFactory {
    private var rows = emptyList<Task>()
    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() {
        val st = App.store.state.value.tasks; val now = System.currentTimeMillis()
        rows = open(st, viewOf(app, widget, st), now, LocalDate.now()).flatMap { t -> listOf(t) + st.subs(t.id).filter { it.done == null || t.done != null || it.done > now - TICK_MS } }
    }
    /** About how tall the rows are, in dp. */
    fun height() = rows.size * 56
    override fun getCount() = rows.size
    override fun getItemId(i: Int) = rows.getOrNull(i)?.id ?: 0
    override fun hasStableIds() = true
    override fun getViewTypeCount() = 1
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewAt(i: Int): RemoteViews {
        val ctx = app.localized()
        val v = RemoteViews(ctx.packageName, R.layout.widget_task_row)
        val t = rows.getOrNull(i) ?: return v
        val today = LocalDate.now()
        val done = t.done != null
        v.setViewVisibility(R.id.indent, if (t.parent != null) View.VISIBLE else View.GONE)
        v.setImageViewResource(R.id.tick, if (done) R.drawable.ic_task_done else R.drawable.ic_task_open)
        v.setContentDescription(R.id.tick, ctx.getString(if (done) R.string.tk_untick else R.string.tk_tick) + ": " + t.name)
        v.setTextViewText(R.id.name, if (done) SpannableString(t.name).apply { setSpan(StrikethroughSpan(), 0, length, 0) } else t.name)
        v.setTextColor(R.id.name, ctx.getColor(if (done) R.color.widget_sub else R.color.widget_text))
        val line = listOf(dayText(ctx, t, today), t.note.lineSequence().first().trim()).filter { it.isNotEmpty() }.joinToString(" · ")
        v.setTextViewText(R.id.line, line)
        v.setTextColor(R.id.line, ctx.getColor(if (late(t, today)) R.color.widget_late else R.color.widget_sub))
        v.setViewVisibility(R.id.line, if (line.isEmpty()) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.star, if (t.star) View.VISIBLE else View.GONE)
        v.setOnClickFillInIntent(R.id.tick, Intent().putExtra("tick", t.id))
        for (r in listOf(R.id.body, R.id.star, R.id.indent)) v.setOnClickFillInIntent(r, Intent().putExtra("open", t.id))
        return v
    }
}

/** A tap on a row of the widget: ticks the task without showing anything, or opens it in the app. */
class TaskTap : android.app.Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        worked(this, intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
        intent.getLongExtra("tick", 0).takeIf { it > 0 }?.let { tickTask(it); buzz(); App.store.flush() }
        intent.getLongExtra("open", 0).takeIf { it > 0 }?.let { startActivity(openTaskIntent(this, it)) }
        finish()
    }
}

/** "+" on the widget: a box over the home screen, for as many tasks as you like. */
class TaskAddPopup : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        worked(this, id)
        setContent {
            val s by App.store.state.collectAsStateWithLifecycle()
            CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) {
                val view = viewOf(this@TaskAddPopup, id, s.tasks)
                Box(Modifier.fillMaxSize().clickable(MutableInteractionSource(), null) { finish() }.safeDrawingPadding(), contentAlignment = Alignment.BottomCenter) {
                    Card(Modifier.padding(12.dp).clickable(MutableInteractionSource(), null) {}, elevation = CardDefaults.cardElevation(8.dp)) {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
                            Text(viewName(this@TaskAddPopup, s.tasks, view), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            TaskBox(s.tasks, view, focus = true)
                            TextButton({ finish() }, Modifier.align(Alignment.End)) { Text(getString(R.string.done)) }
                        }
                    }
                }
            }
        }
    }
}

/** Which list this widget shows: asked when it is placed, and when its title is tapped. */
class TaskWidgetPick : AppCompatActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        if (id == 0) return finish()
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result) // leaving without choosing: the launcher doesn't place it
        setContent {
            val s by App.store.state.collectAsStateWithLifecycle()
            var new by remember { mutableStateOf(false) }
            fun show(v: Long) { prefs(this).edit().putLong("w$id", v).commit(); worked(this, id); setResult(RESULT_OK, result); updateWidgets(applicationContext); finish() }
            CavyTheme(s.settings.dark, s.settings.palette, s.serious(), s.settings.calm) {
                if (new) NameDialog(getString(R.string.tk_new_list), "", { new = false }) { show(newList(it)); App.store.flush() }
                else AlertDialog({ finish() }, title = { Text(getString(R.string.tk_pick)) }, text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ViewItems(s.tasks, if (prefs(this@TaskWidgetPick).contains("w$id")) viewOf(this@TaskWidgetPick, id, s.tasks) else null, System.currentTimeMillis(), LocalDate.now(), ::show)
                        HorizontalDivider()
                        DropdownMenuItem({ Text(getString(R.string.tk_new_list)) }, { new = true }, leadingIcon = { Icon(Icons.Rounded.Add, null) })
                    }
                }, confirmButton = { TextButton({ finish() }) { Text(getString(R.string.cancel)) } })
            }
        }
    }
}
