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

        fun update(context: Context, todo: List<Task>, done: List<Task>, goals: List<GoalState>, today: LocalDate, s: Settings) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val widget = ComponentName(context, CapWidget::class.java)
            if (manager.getAppWidgetIds(widget).isEmpty()) return
            manager.updateAppWidget(widget, build(context, todo, done, goals, today, s))
        }

        fun build(context: Context, todo: List<Task>, done: List<Task>, goals: List<GoalState>, today: LocalDate, s: Settings): RemoteViews {
            val items = RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
            todo.forEach { items.addItem(it.id, row(context, it, today, s)) }
            // Identifiants négatifs, pour ne pas se confondre avec ceux des tâches.
            goals.forEach { items.addItem(-it.goal.id, goalRow(context, it, s)) }
            done.forEach { items.addItem(it.id, row(context, it, today, s)) }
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
                setViewVisibility(R.id.empty, if (todo.isEmpty() && done.isEmpty() && goals.isEmpty()) View.VISIBLE else View.GONE)
            }
        }

        private fun goalRow(context: Context, g: GoalState, s: Settings) = RemoteViews(context.packageName, R.layout.widget_row).apply {
            val title = g.goal.shown(s)
            setImageViewResource(R.id.box, when { !g.counted -> R.drawable.box_aim; g.reached -> R.drawable.box_done; else -> R.drawable.box_goal })
            setTextViewText(R.id.name, title)
            setTextViewText(R.id.sub, if (g.counted) "Objectif, ${g.progress()} cette semaine" else "Objectif")
            setTextColor(R.id.sub, BLUE)
            setOnClickFillInIntent(R.id.row, Intent().putExtra(ActionReceiver.GOAL, g.goal.id))
            setContentDescription(R.id.row, when { !g.counted -> "Objectif : "; g.reached -> "Annuler la dernière fois : "; else -> "Noter une fois : " } + title)
        }

        private fun row(context: Context, t: Task, today: LocalDate, s: Settings) = RemoteViews(context.packageName, R.layout.widget_row).apply {
            val done = t.doneAt != null
            val title = t.shown(s)
            val hot = !done && (t.important || t.date < today)
            setImageViewResource(R.id.box, if (done) R.drawable.box_done else if (hot) R.drawable.box_red else R.drawable.box_blue)
            setTextViewText(R.id.name, if (done) SpannableString(title).apply { setSpan(StrikethroughSpan(), 0, length, 0) } else title)
            setTextViewText(R.id.sub, if (done) "Fait" else subLabel(t, today))
            setTextColor(R.id.sub, if (hot) RED else BLUE)
            setOnClickFillInIntent(R.id.row, Intent().putExtra(ActionReceiver.ID, t.id))
            setContentDescription(R.id.row, (if (done) "Remettre à faire : " else "Marquer comme fait : ") + title)
        }
    }
}

fun subLabel(t: Task, today: LocalDate): String {
    val at = whenLabel(t, today)
    val base = if (t.important) "Important, " + at.replaceFirstChar { it.lowercase() } else at
    return base + (repeatLabel(t.repeat, t.repeatDays)?.let { ", $it" } ?: "")
}
