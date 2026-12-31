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
    val reminders by lazy { Reminders(this, db, prefs) }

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

    /** Dernier jour où le bilan du soir a été donné. */
    var eveningDay: Long
        get() = p.getLong("eveningDay", 0)
        set(v) = p.edit().putLong("eveningDay", v).apply()

    /** Ce que « Tout à demain » a déplacé, tant qu'on peut encore l'annuler. */
    var undo: String?
        get() = p.getString("undo", null)
        set(v) = p.edit().putString("undo", v).apply()

    private val backupState = MutableStateFlow(p.getString("backupUri", null)?.let { BackupInfo(it, p.getString("backupName", "")!!, p.getLong("backupDay", 0)) })
    val backup: StateFlow<BackupInfo?> = backupState
    fun saveBackup(b: BackupInfo) {
        p.edit().putString("backupUri", b.uri).putString("backupName", b.name).putLong("backupDay", b.day).apply()
        backupState.value = b
    }

    private fun read() = Settings().let { d ->
        Settings(
            p.getInt("everyDay", d.everyDay), p.getInt("everyTimed", d.everyTimed), p.getInt("everyImportant", d.everyImportant),
            p.getInt("quietFrom", d.quietFrom), p.getInt("quietTo", d.quietTo),
            p.getInt("weekendFrom", d.weekendFrom), p.getInt("weekendTo", d.weekendTo),
            p.getBoolean("pinned", d.pinned), p.getBoolean("loudWhenSilent", d.loudWhenSilent), p.getBoolean("hideAll", d.hideAll),
            p.getBoolean("pinnedGoals", d.pinnedGoals), p.getInt("eveningAt", d.eveningAt),
        )
    }

    fun save(s: Settings) {
        p.edit()
            .putInt("everyDay", s.everyDay).putInt("everyTimed", s.everyTimed).putInt("everyImportant", s.everyImportant)
            .putInt("quietFrom", s.quietFrom).putInt("quietTo", s.quietTo)
            .putInt("weekendFrom", s.weekendFrom).putInt("weekendTo", s.weekendTo)
            .putBoolean("pinned", s.pinned).putBoolean("loudWhenSilent", s.loudWhenSilent).putBoolean("hideAll", s.hideAll).putBoolean("pinnedGoals", s.pinnedGoals).putInt("eveningAt", s.eveningAt)
            .apply()
        state.value = s
    }
}
