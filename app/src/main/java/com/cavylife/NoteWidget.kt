package com.cavylife

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

// ---- Notes widget: the pinned notes (none pinned: the latest); a tap opens one, "+" writes a new one ----

class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = updateWidgets(ctx)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) = updateWidgets(ctx) // resized
}

/** Opens the app on note [id]; -1 = a new one, 0 = the board. */
private fun noteIntent(ctx: Context, id: Long?) = Intent(ctx, MainActivity::class.java).setAction("notes").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply { if (id != null) putExtra("note", id) }

fun updateNoteWidgets(ctx: Context, m: AppWidgetManager) {
    val ids = m.getAppWidgetIds(ComponentName(ctx, NoteWidget::class.java))
    for (id in ids) m.updateAppWidget(id, noteViews(ctx, id))
    if (ids.isNotEmpty()) refreshRows(m, ids)
}

/** Everything widget [id] shows. */
fun noteViews(ctx: Context, id: Int): RemoteViews {
    val rows = NoteRows(App.instance).apply { onDataSetChanged() }
    val layout = listLayout(ctx, id, rows.height())
    val v = RemoteViews(ctx.packageName, layout)
    v.setTextViewText(R.id.title, ctx.getString(R.string.no_title))
    v.setTextViewText(R.id.empty, ctx.getString(R.string.no_widget_empty))
    v.setContentDescription(R.id.add, ctx.getString(R.string.no_new))
    v.putRows(rows, Intent(ctx, NoteRowsService::class.java))
    v.setEmptyView(R.id.rows, R.id.empty)
    fun open(id: Long, code: Int) = PendingIntent.getActivity(ctx, code, noteIntent(ctx, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    for (r in listOf(if (layout == R.layout.widget_tasks_full) R.id.head else R.id.root, R.id.title, R.id.empty)) v.setOnClickPendingIntent(r, open(0, 70)); v.setOnClickPendingIntent(R.id.add, open(-1, 71))
    // Mutable: each row fills in which note.
    v.setPendingIntentTemplate(R.id.rows, PendingIntent.getActivity(ctx, 72, noteIntent(ctx, null), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE))
    return v
}

class NoteRowsService : RemoteViewsService() {
    override fun onGetViewFactory(i: Intent): RemoteViewsFactory = NoteRows(applicationContext)
}

class NoteRows(private val app: Context) : RemoteViewsService.RemoteViewsFactory {
    private var rows = emptyList<Note>()
    override fun onCreate() {}
    override fun onDestroy() {}
    override fun onDataSetChanged() { rows = widgetNotes(App.store.state.value.notes) }
    /** About how tall the rows are, in dp (a line holds some 40 letters, six lines at most). */
    fun height() = rows.sumOf { n -> 34 + if (n.lock) 0 else 19 * n.body().lines().sumOf { it.length / 40 + 1 }.coerceAtMost(6) }
    override fun getCount() = rows.size
    override fun getItemId(i: Int) = rows.getOrNull(i)?.id ?: 0
    override fun hasStableIds() = true
    override fun getViewTypeCount() = 1
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewAt(i: Int): RemoteViews {
        val ctx = app.localized()
        val v = RemoteViews(ctx.packageName, R.layout.widget_note_row)
        val n = rows.getOrNull(i) ?: return v
        v.setInt(R.id.bar, "setBackgroundColor", if (n.colour in 1..NOTE_COLOURS) NOTE_HUES[n.colour].toInt() else ctx.getColor(R.color.carrot))
        val title = if (n.lock) "🔒 " + n.title.ifBlank { ctx.getString(R.string.no_locked) } else n.title.ifBlank { if (n.empty() || n.body().isEmpty()) ctx.getString(R.string.no_photo) else "" }
        val body = if (n.lock) "" else n.body()
        v.setTextViewText(R.id.name, title); v.setViewVisibility(R.id.name, if (title.isEmpty()) View.GONE else View.VISIBLE)
        v.setTextViewText(R.id.line, body.take(600)); v.setViewVisibility(R.id.line, if (body.isEmpty()) View.GONE else View.VISIBLE)
        v.setOnClickFillInIntent(R.id.body, Intent().putExtra("note", n.id))
        return v
    }
}
