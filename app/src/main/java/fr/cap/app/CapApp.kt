package fr.cap.app

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class CapApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { CapDb.open(this) }
    val prefs by lazy { Prefs(this) }
    val reminders by lazy { Reminders(this, db.tasks(), db.goals(), prefs) }

    override fun onCreate() {
        super.onCreate()
        Notifs.createChannels(this)
    }
}

val Context.cap: CapApp get() = applicationContext as CapApp

class Prefs(context: Context) {
    private val p = context.getSharedPreferences("reglages", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val settings: StateFlow<Settings> = state

    var welcomed: Boolean
        get() = p.getBoolean("welcomed", false)
        set(v) = p.edit().putBoolean("welcomed", v).apply()

    private fun read() = Settings().let { d ->
        Settings(
            p.getInt("everyDay", d.everyDay), p.getInt("everyTimed", d.everyTimed), p.getInt("everyImportant", d.everyImportant),
            p.getInt("quietFrom", d.quietFrom), p.getInt("quietTo", d.quietTo),
            p.getInt("weekendFrom", d.weekendFrom), p.getInt("weekendTo", d.weekendTo),
            p.getBoolean("pinned", d.pinned), p.getBoolean("loudWhenSilent", d.loudWhenSilent), p.getBoolean("hideAll", d.hideAll),
            p.getBoolean("pinnedGoals", d.pinnedGoals),
        )
    }

    fun save(s: Settings) {
        p.edit()
            .putInt("everyDay", s.everyDay).putInt("everyTimed", s.everyTimed).putInt("everyImportant", s.everyImportant)
            .putInt("quietFrom", s.quietFrom).putInt("quietTo", s.quietTo)
            .putInt("weekendFrom", s.weekendFrom).putInt("weekendTo", s.weekendTo)
            .putBoolean("pinned", s.pinned).putBoolean("loudWhenSilent", s.loudWhenSilent).putBoolean("hideAll", s.hideAll).putBoolean("pinnedGoals", s.pinnedGoals)
            .apply()
        state.value = s
    }
}
