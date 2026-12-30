package fr.cap.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

/**
 * Point de passage unique : toute modification d'une tâche passe par ici, puis refresh() remet d'accord
 * les notifications, l'alarme, le widget et le prochain réveil du téléphone.
 */
class Reminders(private val context: Context, private val dao: TaskDao, private val prefs: Prefs) {
    private val lock = Mutex()
    private fun now() = System.currentTimeMillis()

    suspend fun save(task: Task) = change { dao.insert(task.copy(since = now(), snoozedUntil = null)) }
    suspend fun restore(task: Task) = change { dao.insert(task) }
    suspend fun delete(task: Task) = change { dao.delete(task) }

    suspend fun done(id: Long) = edit(id) { it.copy(doneAt = now(), snoozedUntil = null) }
    suspend fun undo(id: Long) = edit(id) { it.copy(doneAt = null, since = now()) }
    suspend fun toggle(id: Long) = edit(id) {
        if (it.doneAt == null) it.copy(doneAt = now(), snoozedUntil = null) else it.copy(doneAt = null, since = now())
    }
    suspend fun snooze(id: Long) = edit(id) { it.copy(snoozedUntil = now() + HOUR) }
    suspend fun tomorrow(id: Long) = edit(id) {
        it.copy(day = now().toLocal().toLocalDate().plusDays(1).toEpochDay(), since = now(), snoozedUntil = null, postponed = it.postponed + 1)
    }
    suspend fun flag(id: Long) = edit(id) { it.copy(important = !it.important, since = now()) }
    suspend fun keep(id: Long) = edit(id) { it.copy(postponed = 0) }

    private suspend fun edit(id: Long, f: (Task) -> Task) = change { dao.get(id)?.let { dao.update(f(it)) } }

    private suspend fun change(f: suspend () -> Unit) {
        lock.withLock { f() }
        refresh()
    }

    suspend fun refresh() = lock.withLock {
        val at = now()
        val local = at.toLocal()
        val today = local.toLocalDate()
        val settings = prefs.settings.value
        val planner = Planner(settings)

        val due = dao.open().filter { !planner.next(it, local).isAfter(local) }
        due.forEach { dao.update(it.copy(since = at, snoozedUntil = null)) }
        val dueIds = due.map { it.id }.toSet()

        val open = dao.open()
        val next = open.associate { it.id to planner.next(it, local) }

        // Une tâche faite, reportée ou supprimée ne doit plus rien afficher.
        val waiting = open.filter { it.date <= today && it.snoozedUntil == null }.map { it.id }.toSet()
        val (loud, normal) = open.filter { it.id in dueIds }.partition { it.important }
        // L'alarme remplace la notification laissée par la précédente.
        Notifs.cancelAllBut(context, waiting - loud.map { it.id }.toSet())
        AlarmService.keepOnly(context, waiting)

        // Une seule sonnerie, même si plusieurs tâches tombent en même temps.
        normal.forEachIndexed { i, t -> Notifs.remind(context, t, next.getValue(t.id), silent = i > 0 || loud.isNotEmpty()) }
        if (loud.isNotEmpty()) AlarmService.ring(context, loud)

        val doneToday = dao.doneSince(today.atStartOfDay().toMillis())
        val todo = open.filter { it.date <= today }
        if (settings.pinned) Notifs.pin(context, todo, doneToday.size, open.count { it.date == today.plusDays(1) })
        else Notifs.unpin(context)
        CapWidget.update(context, todo, doneToday, today)

        schedule(open, next, today.plusDays(1).atStartOfDay())
    }

    /** Un seul réveil programmé à la fois : le plus proche. Minuit compte, pour changer de jour. */
    private fun schedule(open: List<Task>, next: Map<Long, LocalDateTime>, midnight: LocalDateTime) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = next.values.minOrNull()
        val first = open.filter { next[it.id] == at }
        val wake = PendingIntent.getBroadcast(
            context, 0, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.WAKE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null || !at.isBefore(midnight)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, midnight.toMillis(), wake)
        } else if (first.any { it.important || it.minute != null }) {
            // Traité par Android comme un vrai réveil : ni la veille ni l'économie d'énergie ne le retardent.
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at.toMillis(), Notifs.openApp(context)), wake)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toMillis(), wake)
        }
    }

    /** Alarme d'essai dans dix secondes, pour vérifier que le téléphone la laisse passer. */
    fun testAlarm() {
        val pi = PendingIntent.getBroadcast(
            context, 1, Intent(context, ActionReceiver::class.java).setAction(ActionReceiver.TEST),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(now() + 10_000, Notifs.openApp(context)), pi)
    }

    private companion object { const val HOUR = 3_600_000L }
}
