package fr.cap.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate

class CapWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context) { it.refresh() }

    companion object {
        private const val BLUE = 0xFF98A5BD.toInt()
        private const val RED = 0xFFFF7D8A.toInt()

        fun update(context: Context, todo: List<Task>, done: List<Task>, today: LocalDate) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, CapWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            manager.updateAppWidget(widget, build(context, todo, done, today))
        }

        fun build(context: Context, todo: List<Task>, done: List<Task>, today: LocalDate): RemoteViews {
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            (todo + done).forEach { items.addItem(it.id, row(context, it, today)) }
            // Modifiable, car chaque ligne y ajoute l'identifiant de sa tâche.
            val template = PendingIntent.getBroadcast(
                context, 3, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.TOGGLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            return RemoteViews(context.packageName, R.layout.widget).apply {
                setTextViewText(R.id.title, when {
                    todo.isNotEmpty() -> "${todo.size} aujourd’hui"
                    done.isNotEmpty() -> "Tout est fait"
                    else -> "Aujourd’hui"
                })
                setOnClickPendingIntent(R.id.title, Notifs.openApp(context))
                setOnClickPendingIntent(R.id.add, Notifs.openApp(context, add = true))
                setRemoteAdapter(R.id.list, items.build())
                setPendingIntentTemplate(R.id.list, template)
                setViewVisibility(R.id.empty, if (todo.isEmpty() && done.isEmpty()) View.VISIBLE else View.GONE)
            }
        }

        private fun row(context: Context, t: Task, today: LocalDate) = RemoteViews(context.packageName, R.layout.widget_row).apply {
            val done = t.doneAt != null
            val hot = !done && (t.important || t.date < today)
            setImageViewResource(R.id.box, if (done) R.drawable.box_done else if (hot) R.drawable.box_red else R.drawable.box_blue)
            setTextViewText(R.id.name, if (done) SpannableString(t.title).apply { setSpan(StrikethroughSpan(), 0, length, 0) } else t.title)
            setTextViewText(R.id.sub, if (done) "Fait" else subLabel(t, today))
            setTextColor(R.id.sub, if (hot) RED else BLUE)
            setOnClickFillInIntent(R.id.row, Intent().putExtra(ActionReceiver.ID, t.id))
            setContentDescription(R.id.row, (if (done) "Remettre à faire : " else "Marquer comme fait : ") + t.title)
        }
    }
}

fun subLabel(t: Task, today: LocalDate): String =
    if (t.important) "Important, " + whenLabel(t, today).replaceFirstChar { it.lowercase() } else whenLabel(t, today)
