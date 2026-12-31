package fr.cap.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime

/**
 * Point de passage unique : toute modification d'une tâche passe par ici, puis refresh() remet d'accord
 * les notifications, l'alarme, le widget et le prochain réveil du téléphone.
 */
class Reminders(private val context: Context, private val db: CapDb, private val prefs: Prefs) {
    private val dao = db.tasks()
    private val goals = db.goals()
    private val lock = Mutex()
    private fun now() = System.currentTimeMillis()

    suspend fun save(task: Task) = change { dao.insert(task.copy(since = now(), snoozedUntil = null)) }
    suspend fun restore(task: Task) = change { dao.insert(task) }
    suspend fun delete(task: Task) = change { dao.delete(task) }

    suspend fun done(id: Long) = change { dao.get(id)?.let { finish(it) } }
    suspend fun undo(id: Long) = change { dao.get(id)?.let { reopen(it) } }
    suspend fun toggle(id: Long) = change { dao.get(id)?.let { if (it.doneAt == null) finish(it) else reopen(it) } }

    private suspend fun finish(t: Task) {
        if (t.doneAt != null) return
        val done = t.copy(doneAt = now(), snoozedUntil = null)
        if (t.repeat == Repeat.None) return dao.update(done)
        // L'occurrence faite part dans l'historique, la tâche avance à la prochaine date.
        dao.insert(done.copy(id = 0, repeat = Repeat.None, repeatDays = 0, parent = t.id))
        dao.update(t.copy(day = t.following(now().toLocal().toLocalDate()).toEpochDay(), since = now(), snoozedUntil = null, postponed = 0))
    }

    private suspend fun reopen(t: Task) {
        val parent = t.parent?.let { dao.get(it) }
        if (parent == null) return dao.update(t.copy(doneAt = null, since = now(), parent = null))
        // On ramène la tâche récurrente à cette date, plutôt que d'avoir deux lignes.
        dao.delete(t)
        dao.update(parent.copy(day = minOf(parent.day, t.day), since = now(), snoozedUntil = null))
    }

    suspend fun saveGoal(g: Goal) = change {
        // Ajouté dans la journée pour aujourd'hui : pas de rappel immédiat, on vient de l'écrire.
        val local = now().toLocal()
        val late = g.weekday == local.dayOfWeek.value && local.toLocalTime() >= Planner.MORNING
        goals.insert(if (late) g.copy(notifiedDay = local.toLocalDate().toEpochDay()) else g)
    }
    suspend fun mark(id: Long) = change { goals.get(id)?.takeIf { it.target > 0 }?.let { addMark(it) } }
    suspend fun unmark(id: Long) = change { removeMark(id) }

    /** Depuis le widget : une fois de plus, ou annuler la dernière si l'objectif est déjà atteint. */
    suspend fun toggleGoal(id: Long) = change {
        val g = goals.get(id)?.takeIf { it.target > 0 } ?: return@change
        if (GoalState.of(listOf(g), goals.marks(), now().toLocal().toLocalDate()).first().reached) removeMark(id) else addMark(g)
    }

    private suspend fun addMark(g: Goal) = goals.insert(listOf(Mark(goalId = g.id, day = now().toLocal().toLocalDate().toEpochDay(), target = g.target)))
    private suspend fun removeMark(id: Long) = goals.deleteLast(id, now().toLocal().toLocalDate().monday().toEpochDay())

    suspend fun deleteGoal(id: Long): List<Mark> {
        val marks = goals.marks().filter { it.goalId == id }
        change { goals.delete(id); goals.deleteMarks(id) }
        return marks
    }
    suspend fun restoreGoal(g: Goal, marks: List<Mark>) = change { goals.insert(g); goals.insert(marks) }

    suspend fun snooze(id: Long) = edit(id) { it.copy(snoozedUntil = now() + HOUR) }
    suspend fun tomorrow(id: Long) = edit(id) {
        it.copy(day = now().toLocal().toLocalDate().plusDays(1).toEpochDay(), since = now(), snoozedUntil = null, postponed = it.postponed + 1)
    }
    /** Toutes les choses à faire du jour, retards compris. Annulable jusqu'à la prochaine modification. */
    suspend fun allTomorrow() {
        val day = now().toLocal().toLocalDate().toEpochDay()
        change {
            val todo = dao.open().filter { it.day <= day }
            if (todo.isEmpty()) return@change
            todo.forEach { dao.update(it.copy(day = day + 1, since = now(), snoozedUntil = null, postponed = it.postponed + 1)) }
            prefs.undo = "$day;" + todo.joinToString(";") { "${it.id},${it.day},${it.postponed}" }
        }
    }

    suspend fun undoTomorrow() {
        val saved = prefs.undo ?: return refresh()
        change {
            saved.split(";").drop(1).map { it.split(",").map(String::toLong) }.forEach { (id, day, postponed) ->
                dao.get(id)?.takeIf { it.doneAt == null }?.let { dao.update(it.copy(day = day, postponed = postponed.toInt(), since = now())) }
            }
        }
    }

    suspend fun content() = lock.withLock { Backup.Content(now().toLocal().toLocalDate().toEpochDay(), dao.all(), goals.all(), goals.marks(), prefs.settings.value) }

    /** Remplace tout par une sauvegarde, en entier ou pas du tout. */
    suspend fun restoreAll(c: Backup.Content) = change {
        db.withTransaction {
            dao.clear(); goals.clear(); goals.clearMarks()
            // Reparti de maintenant, pour ne pas recevoir d'un coup tous les rappels manqués.
            dao.insert(c.tasks.map { if (it.doneAt == null) it.copy(since = now(), snoozedUntil = null) else it })
            goals.insertGoals(c.goals); goals.insert(c.marks)
        }
        prefs.save(c.settings)
    }

    suspend fun flag(id: Long) = edit(id) { it.copy(important = !it.important, since = now()) }
    suspend fun keep(id: Long) = edit(id) { it.copy(postponed = 0) }

    private suspend fun edit(id: Long, f: (Task) -> Task) = change { dao.get(id)?.let { dao.update(f(it)) } }

    private suspend fun change(f: suspend () -> Unit) {
        // Seul le dernier geste s'annule : allTomorrow le renote juste après.
        lock.withLock { prefs.undo = null; f() }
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

        val dueGoals = goals.all().filter { g -> planner.next(g, local)?.let { !it.isAfter(local) } == true }
        dueGoals.forEach { goals.insert(it.copy(notifiedDay = today.toEpochDay())) }
        val states = GoalState.of(goals.all(), goals.marks(), today)

        val open = dao.open()
        val next = open.associate { it.id to planner.next(it, local) }

        val todo = open.filter { it.date <= today }
        Notifs.todo = todo.size

        // Une tâche faite, reportée ou supprimée ne doit plus rien afficher.
        val waiting = open.filter { it.date <= today && it.snoozedUntil == null }.map { it.id }.toSet()
        val (loud, normal) = open.filter { it.id in dueIds }.partition { it.important }
        // L'alarme remplace la notification laissée par la précédente.
        val keep = waiting - loud.map { it.id }.toSet()
        val reminders = (Notifs.shownReminders(context) intersect keep) + normal.map { it.id }
        Notifs.cancelAllBut(context, keep)
        if (reminders.isEmpty()) Notifs.bundle(context, 0)
        AlarmService.keepOnly(context, waiting)

        // Un titre modifié ou devenu privé doit changer aussi dans ce qui est déjà affiché.
        Notifs.outdated(context, open, settings).forEach { Notifs.remind(context, it, next.getValue(it.id), settings, silent = true) }

        val goalsToday = states.filter { it.goal.weekday == today.dayOfWeek.value && !it.markedToday && !it.reached }
        Notifs.goals(context, goalsToday, dueGoals.map { it.id }.toSet(), settings, silent = loud.isNotEmpty() || normal.isNotEmpty())

        // Une seule sonnerie, même si plusieurs tâches tombent en même temps.
        normal.forEachIndexed { i, t -> Notifs.remind(context, t, next.getValue(t.id), settings, silent = i > 0 || loud.isNotEmpty()) }
        if (reminders.isNotEmpty()) Notifs.bundle(context, reminders.size)
        if (loud.isNotEmpty()) AlarmService.ring(context, loud)

        val undo = prefs.undo?.startsWith("${today.toEpochDay()};") == true
        val doneToday = dao.doneSince(today.atStartOfDay().toMillis())
        val free = states.filter { it.goal.weekday == null }
        if (settings.pinned) Notifs.pin(context, todo, doneToday.size, open.count { it.date == today.plusDays(1) }, settings, undo)
        else Notifs.unpin(context)

        val eveningDue = planner.nextEvening(local, prefs.eveningDay)?.isAfter(local) == false
        if (eveningDue) prefs.eveningDay = today.toEpochDay()
        // Sans compteur permanent, c'est ici qu'on peut encore annuler.
        Notifs.evening(context, todo, settings, due = eveningDue, today = prefs.eveningDay == today.toEpochDay(), undo = undo && !settings.pinned)
        // Un objectif atteint laisse la place aux autres jusqu'à lundi.
        val shownGoals = if (settings.pinnedGoals) states.filter { !it.reached } else emptyList()
        Notifs.pinGoals(context, shownGoals, local, settings)
        val turn = if (shownGoals.size > 1) planner.nextTurn(local) else null
        CapTile.update(context)
        CapWidget.update(context, todo, doneToday, free, today, settings)

        schedule(open, next, goals.all().mapNotNull { planner.next(it, local) } + listOfNotNull(turn, planner.nextEvening(local, prefs.eveningDay)), today.plusDays(1).atStartOfDay())
        Backup.daily(context)
    }

    /** Un seul réveil programmé à la fois : le plus proche. Minuit compte, pour changer de jour. */
    private fun schedule(open: List<Task>, next: Map<Long, LocalDateTime>, goals: List<LocalDateTime>, midnight: LocalDateTime) {
        val am = context.getSystemService(AlarmManager::class.java)
        val at = (next.values + goals).minOrNull()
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
