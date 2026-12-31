package fr.cap.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate

/** Fichier choisi, et dernier jour où la copie a réussi. */
data class BackupInfo(val uri: String, val name: String, val day: Long) {
    /** Un raté d'une nuit se rattrape tout seul ; au-delà, il faut le dire. */
    fun failing(today: LocalDate) = day < today.toEpochDay() - 1
}

/** Copie de tout Cap dans un seul fichier lisible, refaite chaque jour. */
object Backup {
    class Content(val day: Long, val tasks: List<Task>, val goals: List<Goal>, val marks: List<Mark>, val settings: Settings)

    private val lock = Mutex()

    fun toJson(c: Content): String = JSONObject()
        .put("app", "cap").put("version", 1).put("day", c.day)
        .put("tasks", JSONArray(c.tasks.map { t ->
            JSONObject().put("id", t.id).put("title", t.title).put("note", t.note).put("day", t.day).put("minute", t.minute).put("important", t.important)
                .put("doneAt", t.doneAt).put("since", t.since).put("snoozedUntil", t.snoozedUntil).put("postponed", t.postponed)
                .put("repeat", t.repeat.name).put("repeatDays", t.repeatDays).put("secret", t.secret).put("parent", t.parent)
        }))
        .put("goals", JSONArray(c.goals.map { g ->
            JSONObject().put("id", g.id).put("title", g.title).put("target", g.target).put("weekday", g.weekday).put("secret", g.secret).put("notifiedDay", g.notifiedDay)
        }))
        .put("marks", JSONArray(c.marks.map { m -> JSONObject().put("id", m.id).put("goalId", m.goalId).put("day", m.day).put("target", m.target) }))
        .put("settings", c.settings.run {
            JSONObject().put("everyDay", everyDay).put("everyTimed", everyTimed).put("everyImportant", everyImportant)
                .put("quietFrom", quietFrom).put("quietTo", quietTo).put("weekendFrom", weekendFrom).put("weekendTo", weekendTo)
                .put("pinned", pinned).put("loudWhenSilent", loudWhenSilent).put("hideAll", hideAll).put("pinnedGoals", pinnedGoals).put("eveningAt", eveningAt)
        })
        .toString(1)

    /** Lève une exception si le fichier ne vient pas de Cap ou est incomplet : on ne restaure jamais à moitié. */
    fun fromJson(text: String): Content {
        val o = JSONObject(text)
        require(o.optString("app") == "cap") { "Ce fichier ne vient pas de Cap" }
        fun list(key: String) = o.getJSONArray(key).let { a -> List(a.length()) { a.getJSONObject(it) } }
        fun JSONObject.long(key: String) = if (isNull(key)) null else getLong(key)
        fun JSONObject.int(key: String) = if (isNull(key)) null else getInt(key)
        val s = o.getJSONObject("settings"); val d = Settings()
        return Content(
            o.getLong("day"),
            list("tasks").map { t ->
                Task(
                    t.getLong("id"), t.getString("title"), t.getLong("day"), t.int("minute"), t.getBoolean("important"), t.long("doneAt"), t.getLong("since"),
                    t.long("snoozedUntil"), t.getInt("postponed"), Repeat.valueOf(t.getString("repeat")), t.getInt("repeatDays"), t.getBoolean("secret"), t.long("parent"), t.optString("note"),
                )
            },
            list("goals").map { g -> Goal(g.getLong("id"), g.getString("title"), g.getInt("target"), g.int("weekday"), g.getBoolean("secret"), g.long("notifiedDay")) },
            list("marks").map { m -> Mark(m.getLong("id"), m.getLong("goalId"), m.getLong("day"), m.getInt("target")) },
            Settings(
                s.optInt("everyDay", d.everyDay), s.optInt("everyTimed", d.everyTimed), s.optInt("everyImportant", d.everyImportant),
                s.optInt("quietFrom", d.quietFrom), s.optInt("quietTo", d.quietTo), s.optInt("weekendFrom", d.weekendFrom), s.optInt("weekendTo", d.weekendTo),
                s.optBoolean("pinned", d.pinned), s.optBoolean("loudWhenSilent", d.loudWhenSilent), s.optBoolean("hideAll", d.hideAll),
                s.optBoolean("pinnedGoals", d.pinnedGoals), s.optInt("eveningAt", d.eveningAt),
            ),
        )
    }

    /** Fichier que l'on vient de choisir : gardé seulement si une première copie réussit. */
    suspend fun choose(context: Context, uri: Uri): Boolean {
        val ok = runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.isSuccess && write(context, uri)
        if (ok) context.cap.prefs.saveBackup(BackupInfo(uri.toString(), name(context, uri), LocalDate.now().toEpochDay()))
        return ok
    }

    suspend fun now(context: Context): Boolean {
        val info = context.cap.prefs.backup.value ?: return false
        val ok = write(context, Uri.parse(info.uri))
        if (ok && context.cap.prefs.backup.value?.uri == info.uri) context.cap.prefs.saveBackup(info.copy(day = LocalDate.now().toEpochDay()))
        return ok
    }

    /** Une fois par jour ; après un échec, nouvel essai au réveil suivant. */
    fun daily(context: Context) {
        val info = context.cap.prefs.backup.value ?: return
        if (info.day != LocalDate.now().toEpochDay()) context.cap.scope.launch { now(context) }
    }

    private suspend fun write(context: Context, uri: Uri): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                val text = toJson(context.cap.reminders.content())
                // « wt » efface l'ancien contenu, sinon la fin d'un fichier plus long resterait.
                (context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Fichier inaccessible")).use { it.write(text.toByteArray()) }
                // Relu aussitôt : une sauvegarde illisible ne doit pas passer pour réussie.
                read(context, uri) == text
            } catch (e: Exception) {
                Log.w("Cap", "Sauvegarde impossible", e)
                false
            }
        }
    }

    suspend fun load(context: Context, uri: Uri): Content? = withContext(Dispatchers.IO) {
        runCatching { fromJson(read(context, uri)) }.onFailure { Log.w("Cap", "Fichier illisible", it) }.getOrNull()
    }

    private fun read(context: Context, uri: Uri) =
        (context.contentResolver.openInputStream(uri) ?: throw IOException("Fichier inaccessible")).use { it.readBytes().decodeToString() }

    private fun name(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "cap-sauvegarde.json"
}
