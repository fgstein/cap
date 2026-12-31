package fr.cap.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch

/** Exécute un travail court sans que le téléphone se rendorme avant la fin. */
fun BroadcastReceiver.work(context: Context, f: suspend (Reminders) -> Unit) {
    val pending = goAsync()
    context.cap.scope.launch {
        try { f(context.cap.reminders) } finally { pending?.finish() }
    }
}

/** Réveils programmés, boutons des notifications et cases du widget. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ID, 0)
        if (intent.action == TEST) return AlarmService.ring(context, listOf(testTask()))
        if (id == TEST_ID) return AlarmService.stop(context)
        val goal = intent.getLongExtra(GOAL, 0)
        work(context) {
            when (intent.action) {
                MARK -> it.mark(goal)
                ALL_TOMORROW -> it.allTomorrow()
                UNDO -> it.undoTomorrow()
                DONE -> it.done(id)
                SNOOZE -> it.snooze(id)
                TOMORROW -> it.tomorrow(id)
                TOGGLE -> if (goal != 0L) it.toggleGoal(goal) else it.toggle(id)
                else -> it.refresh()
            }
        }
    }

    companion object {
        const val WAKE = "fr.cap.app.WAKE"
        const val TEST = "fr.cap.app.TEST"
        const val DONE = "fr.cap.app.DONE"
        const val SNOOZE = "fr.cap.app.SNOOZE"
        const val TOMORROW = "fr.cap.app.TOMORROW"
        const val TOGGLE = "fr.cap.app.TOGGLE"
        const val MARK = "fr.cap.app.MARK"
        const val ALL_TOMORROW = "fr.cap.app.ALL_TOMORROW"
        const val UNDO = "fr.cap.app.UNDO"
        const val ID = "id"
        const val GOAL = "goal"
        const val TEST_ID = -1L

        private fun testTask() = Task(id = TEST_ID, title = "Essai de l’alarme", day = 0, important = true, since = 0)
    }
}

/** Redémarrage, mise à jour de l'appli, changement d'heure : on reprogramme tout. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { it.refresh() }
}
