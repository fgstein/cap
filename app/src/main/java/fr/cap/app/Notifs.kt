package fr.cap.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.LocalDateTime

object Notifs {
    private const val REMIND = "rappels"
    private const val ALARM = "important"
    private const val PINNED = "jour"
    private const val GOALS = "objectifs"
    private const val TAG = "tache"
    private const val GOAL_TAG = "objectif"
    private const val PINNED_ID = 1
    const val ALARM_ID = 2
    const val GOALS_ID = 3
    private const val BUNDLE_ID = 4
    const val EVENING_ID = 5
    private const val EVENING = "bilan"
    private const val BLUE = 0xFF8AB4FF.toInt()
    private const val GREEN = 0xFF5FD3B8.toInt()
    private const val RED = 0xFFFF7D8A.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(REMIND, "Rappels", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
            },
            NotificationChannel(EVENING, "Bilan du soir", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250)
            },
            // Le son et la vibration viennent d'AlarmService, qui passe outre le mode silencieux.
            NotificationChannel(ALARM, "Alarmes importantes", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(PINNED, "Compteur du jour", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
            NotificationChannel(GOALS, "Objectifs", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        ))
    }

    /** Choses à faire aujourd'hui, tenu à jour par Reminders avant tout affichage. */
    @Volatile var todo = 0

    /**
     * Toutes les notifications portent le nombre : Android n'en montre parfois qu'une dans la barre du haut,
     * et remplace l'icône par la flèche s'il regroupe des icônes différentes.
     */
    @DrawableRes
    fun icon(context: Context, n: Int = todo, @DrawableRes none: Int = R.drawable.ic_cap): Int {
        if (n == 0) return none
        val icons = context.resources.obtainTypedArray(R.array.numbers)
        return icons.getResourceId(minOf(n, icons.length()) - 1, none).also { icons.recycle() }
    }

    fun openApp(context: Context, add: Boolean = false): PendingIntent = PendingIntent.getActivity(
        context, if (add) 1 else 0,
        Intent(context, MainActivity::class.java).putExtra(MainActivity.ADD, add).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(context: Context, action: String, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        // L'adresse rend chaque intention unique par tâche.
        Intent(context, ActionReceiver::class.java).setAction(action).setData(Uri.parse("cap:$id")).putExtra(ActionReceiver.ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun base(context: Context, channel: String, t: Task, s: Settings) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(icon(context))
        .setContentTitle(t.shown(s))
        .setContentIntent(openApp(context))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .addAction(0, "Fait", action(context, ActionReceiver.DONE, t.id))
        .addAction(0, "+1 h", action(context, ActionReceiver.SNOOZE, t.id))
        .addAction(0, "Demain", action(context, ActionReceiver.TOMORROW, t.id))

    fun remind(context: Context, t: Task, next: LocalDateTime, s: Settings, silent: Boolean) {
        val n = base(context, REMIND, t, s)
            .setContentText("${whenLabel(t, LocalDate.now())}. Prochain rappel ${nextLabel(next)}.")
            .setColor(if (t.important) RED else BLUE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setGroup(REMIND)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        post(context, TAG, t.id.toInt(), n)
    }

    /**
     * Réunit les rappels sous une seule icône dans la barre du haut, sinon ils en chassent le compteur.
     * Chacun sonne et s'affiche toujours séparément. Ne retirer cet en-tête qu'une fois vide : il emporte ses rappels.
     */
    fun bundle(context: Context, reminders: Int) {
        if (reminders == 0) return NotificationManagerCompat.from(context).cancel(BUNDLE_ID)
        post(context, null, BUNDLE_ID, NotificationCompat.Builder(context, REMIND)
            .setSmallIcon(icon(context))
            .setColor(BLUE)
            .setContentTitle(if (reminders == 1) "1 rappel" else "$reminders rappels")
            .setContentIntent(openApp(context))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(REMIND)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build())
    }

    fun shownReminders(context: Context): Set<Long> = context.getSystemService(NotificationManager::class.java)
        .activeNotifications.filter { it.tag == TAG }.map { it.id.toLong() }.toSet()

    /** Notification de l'alarme : ouvre le plein écran si le téléphone est verrouillé, une bannière sinon. */
    fun alarm(context: Context, t: Task): Notification {
        val full = PendingIntent.getActivity(
            context, 2, Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return base(context, ALARM, t, context.cap.prefs.settings.value)
            .setContentText("Important")
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .setColor(RED)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Tâches encore affichées avec un ancien titre ou un ancien nombre. */
    fun outdated(context: Context, open: List<Task>, s: Settings): List<Task> {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.tag == TAG }.associateBy { it.id.toLong() }
        return open.filter { t -> shown[t.id]?.notification?.let { !it.upToDate(context, t.shown(s)) } ?: false }
    }

    private fun Notification.upToDate(context: Context, title: String) =
        extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == title && smallIcon?.let { it.type == Icon.TYPE_RESOURCE && it.resId == icon(context) } == true

    /** Un objectif prévu ce jour : une notification, sans relance, retirée une fois faite ou le lendemain. */
    fun goals(context: Context, today: List<GoalState>, due: Set<Long>, s: Settings, silent: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val shown = nm.activeNotifications.filter { it.tag == GOAL_TAG }.associateBy { it.id.toLong() }
        shown.values.filter { n -> today.none { it.goal.id == n.id.toLong() } }.forEach { nm.cancel(GOAL_TAG, it.id) }
        var quiet = silent
        today.forEach { g ->
            val old = shown[g.goal.id]?.notification
            val isDue = g.goal.id in due
            if (!isDue && (old == null || old.upToDate(context, g.goal.shown(s)))) return@forEach
            val n = NotificationCompat.Builder(context, REMIND)
                .setSmallIcon(icon(context))
                .setColor(BLUE)
                .setContentTitle(g.goal.shown(s))
                .setContentText(if (g.counted) "Objectif du jour, ${g.progress()} cette semaine" else "Objectif du jour")
                .setContentIntent(openApp(context))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(quiet || !isDue)
            if (g.counted) n.addAction(0, "Fait", mark(context, g.goal.id))
            post(context, GOAL_TAG, g.goal.id.toInt(), n.build())
            quiet = true
        }
    }

    private fun mark(context: Context, goal: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.MARK).setData(Uri.parse("cap:goal$goal")).putExtra(ActionReceiver.GOAL, goal),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Objectifs, en permanence et en vert : un à la fois, tous une fois dépliée. */
    fun pinGoals(context: Context, goals: List<GoalState>, at: LocalDateTime, s: Settings) {
        val now = goals.turn(at) ?: return NotificationManagerCompat.from(context).cancel(GOALS_ID)
        fun line(g: GoalState) = g.goal.shown(s) + if (g.counted) "  ${g.progress()}" else ""
        val others = goals.filter { it != now }.map(::line)
        // Android réserve les notifications colorées à quelques usages : le fond vert est donc dessiné par Cap.
        fun view(full: Boolean) = RemoteViews(context.packageName, R.layout.notif_goal).apply {
            setTextViewText(R.id.goal_now, line(now))
            if (full && others.isNotEmpty()) {
                val more = others.size - 6
                setViewVisibility(R.id.goal_others, View.VISIBLE)
                setTextViewText(R.id.goal_others, (others.take(6) + if (more > 0) listOf("et $more de plus") else emptyList()).joinToString("\n"))
            }
        }
        val b = NotificationCompat.Builder(context, GOALS)
            .setSmallIcon(icon(context, none = R.drawable.ic_goal))
            .setColor(GREEN)
            .setContentTitle(now.goal.shown(s))
            .setSubText("Objectifs")
            .setCustomContentView(view(false))
            .setCustomBigContentView(view(true))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Sinon Android la range avec le compteur du jour, et on ne voit plus la couleur.
            .setGroup("objectifs")
            .setDeleteIntent(action(context, ActionReceiver.WAKE, 0))
        if (now.counted) b.addAction(0, "Noter une fois", mark(context, now.goal.id))
        post(context, null, GOALS_ID, b.build())
    }

    /** Compteur permanent, silencieux. L'icône dans la barre du haut est le nombre lui-même. */
    fun pin(context: Context, todo: List<Task>, done: Int, tomorrow: Int, s: Settings, undo: Boolean) {
        val n = todo.size
        val b = NotificationCompat.Builder(context, PINNED)
            .setSmallIcon(icon(context))
            .setContentTitle(when (n) {
                0 -> if (done > 0) "Tout est fait pour aujourd’hui" else "Rien à faire aujourd’hui"
                1 -> "1 chose à faire"
                else -> "$n choses à faire"
            })
            .setContentIntent(openApp(context))
            .setColor(BLUE)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // Android permet de la balayer : elle revient aussitôt (désactivable dans les réglages).
            .setDeleteIntent(action(context, ActionReceiver.WAKE, 0))
            .addAction(0, "Ajouter", openApp(context, add = true))
        if (n > 0) b.addAction(0, "Tout à demain", action(context, ActionReceiver.ALL_TOMORROW, 0))
        if (undo) b.addAction(0, "Annuler", action(context, ActionReceiver.UNDO, 0))
        if (n == 0) {
            if (tomorrow > 0) b.setContentText("Demain : $tomorrow")
        } else b.setContentText(todo.joinToString(", ") { it.shown(s) })
        if (n > 0) {
            val lines = NotificationCompat.InboxStyle()
            todo.take(6).forEach { lines.addLine((if (it.important) "! " else "") + it.shown(s)) }
            if (n > 6) lines.addLine("et ${n - 6} de plus")
            b.setStyle(lines)
        }
        if (done > 0) b.setSubText("$done sur ${n + done}").setProgress(n + done, done, false)
        post(context, null, PINNED_ID, b.build())
    }

    /** Bilan du soir : une seule sonnerie, puis la notification suit le nombre et disparaît quand il n'y a plus rien. */
    fun evening(context: Context, todo: List<Task>, s: Settings, due: Boolean, today: Boolean, undo: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val old = nm.activeNotifications.find { it.id == EVENING_ID }?.notification
        val n = todo.size
        val b = NotificationCompat.Builder(context, EVENING)
            .setSmallIcon(icon(context))
            .setColor(BLUE)
            .setContentIntent(openApp(context))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(EVENING)
            .setSilent(!due)
        when {
            undo -> b.setContentTitle("Tout est remis à demain").addAction(0, "Annuler", action(context, ActionReceiver.UNDO, 0)).setTimeoutAfter(600_000)
            n == 0 || !today || (!due && old == null) -> return nm.cancel(EVENING_ID)
            else -> {
                val names = todo.joinToString(", ") { it.shown(s) }
                b.setContentTitle(if (n == 1) "Il reste 1 chose à faire" else "Il reste $n choses à faire")
                    .setContentText(names).setStyle(NotificationCompat.BigTextStyle().bigText(names))
                    .addAction(0, "Tout à demain", action(context, ActionReceiver.ALL_TOMORROW, 0))
            }
        }
        post(context, null, EVENING_ID, b.build())
    }

    fun unpin(context: Context) = NotificationManagerCompat.from(context).cancel(PINNED_ID)

    fun cancelAllBut(context: Context, keep: Set<Long>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.activeNotifications.filter { it.tag == TAG && it.id.toLong() !in keep }.forEach { nm.cancel(TAG, it.id) }
    }

    private fun post(context: Context, tag: String?, id: Int, n: Notification) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(context).notify(tag, id, n)
    }
}
