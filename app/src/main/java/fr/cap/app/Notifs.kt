package fr.cap.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.time.LocalDate
import java.time.LocalDateTime

object Notifs {
    private const val REMIND = "rappels"
    private const val ALARM = "important"
    private const val PINNED = "jour"
    private const val TAG = "tache"
    private const val GOAL_TAG = "objectif"
    private const val PINNED_ID = 1
    const val ALARM_ID = 2
    private const val BLUE = 0xFF8AB4FF.toInt()
    private const val RED = 0xFFFF7D8A.toInt()

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(listOf(
            NotificationChannel(REMIND, "Rappels", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
            },
            // Le son et la vibration viennent d'AlarmService, qui passe outre le mode silencieux.
            NotificationChannel(ALARM, "Alarmes importantes", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
            NotificationChannel(PINNED, "Compteur du jour", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        ))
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
        .setSmallIcon(R.drawable.ic_cap)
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
            .build()
        post(context, TAG, t.id.toInt(), n)
    }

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

    /** Tâches encore affichées avec un ancien titre. */
    fun outdated(context: Context, open: List<Task>, s: Settings): List<Task> {
        val shown = context.getSystemService(NotificationManager::class.java).activeNotifications.filter { it.tag == TAG }
            .associate { it.id.toLong() to it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() }
        return open.filter { it.id in shown && shown[it.id] != it.shown(s) }
    }

    /** Un objectif prévu ce jour : une notification, sans relance, retirée une fois faite ou le lendemain. */
    fun goals(context: Context, today: List<GoalState>, due: Set<Long>, s: Settings, silent: Boolean) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val shown = nm.activeNotifications.filter { it.tag == GOAL_TAG }.associateBy { it.id.toLong() }
        shown.values.filter { n -> today.none { it.goal.id == n.id.toLong() } }.forEach { nm.cancel(GOAL_TAG, it.id) }
        var quiet = silent
        today.forEach { g ->
            val old = shown[g.goal.id]?.notification?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            val isDue = g.goal.id in due
            if (!isDue && (old == null || old == g.goal.shown(s))) return@forEach
            val n = NotificationCompat.Builder(context, REMIND)
                .setSmallIcon(R.drawable.ic_cap)
                .setColor(BLUE)
                .setContentTitle(g.goal.shown(s))
                .setContentText("Objectif du jour, ${g.progress()} cette semaine")
                .setContentIntent(openApp(context))
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSilent(quiet || !isDue)
                .addAction(0, "Fait", PendingIntent.getBroadcast(
                    context, 0,
                    Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.MARK).setData(Uri.parse("cap:goal${g.goal.id}")).putExtra(ActionReceiver.GOAL, g.goal.id),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ))
                .build()
            post(context, GOAL_TAG, g.goal.id.toInt(), n)
            quiet = true
        }
    }

    /** Compteur permanent, silencieux. L'icône dans la barre du haut est le nombre lui-même. */
    fun pin(context: Context, todo: List<Task>, goals: List<GoalState>, done: Int, tomorrow: Int, s: Settings) {
        val n = todo.size
        val b = NotificationCompat.Builder(context, PINNED)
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
        if (n == 0) {
            b.setSmallIcon(R.drawable.ic_cap)
            if (tomorrow > 0) b.setContentText("Demain : $tomorrow")
        } else b.setSmallIcon(number(n)).setContentText(todo.joinToString(", ") { it.shown(s) })
        if (n > 0 || goals.isNotEmpty()) {
            // Android n'affiche que quelques lignes : on garde de la place pour les objectifs.
            val room = 6 - minOf(goals.size, 3)
            val lines = NotificationCompat.InboxStyle()
            todo.take(room).forEach { lines.addLine((if (it.important) "! " else "") + it.shown(s)) }
            if (n > room) lines.addLine("et ${n - room} de plus")
            goals.take(3).forEach { lines.addLine("Objectif : ${it.goal.shown(s)} ${it.progress()}") }
            b.setStyle(lines)
        }
        if (done > 0) b.setSubText("$done sur ${n + done}").setProgress(n + done, done, false)
        post(context, null, PINNED_ID, b.build())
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

    private fun number(n: Int): IconCompat {
        val size = 96
        val text = if (n > 99) "99" else "$n"
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            textSize = if (text.length == 1) 104f else 80f
        }
        val y = size / 2f - (paint.descent() + paint.ascent()) / 2
        Canvas(bitmap).drawText(text, size / 2f, y, paint)
        return IconCompat.createWithBitmap(bitmap)
    }
}
