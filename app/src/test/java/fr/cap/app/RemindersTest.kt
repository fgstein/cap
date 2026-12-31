package fr.cap.app

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Vérifie l'enchaînement complet sur un Android simulé : base, notifications, alarme, réveil programmé. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RemindersTest {
    private val app = ApplicationProvider.getApplicationContext<CapApp>()
    private val db = Room.inMemoryDatabaseBuilder(app, CapDb::class.java).allowMainThreadQueries().build()
    private val dao = db.tasks()
    private val r = Reminders(app, db, app.prefs)
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val today = System.currentTimeMillis().toLocal().toLocalDate().toEpochDay()

    @Before fun setup() {
        shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        // Sans silence, pour que le test donne le même résultat à toute heure.
        app.prefs.save(Settings(quietFrom = 0, quietTo = 0, weekendFrom = 0, weekendTo = 0, eveningAt = NEVER))
        app.prefs.eveningDay = 0
    }
    @After fun close() { AlarmService.keepOnly(app, emptySet()); db.close() }

    private fun shown(id: Long) = shadowOf(nm).getNotification("tache", id.toInt())
    private fun pinned() = shadowOf(nm).getNotification(1)?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    /** Une tâche dont le « +1 h » vient d'arriver à échéance. */
    private fun due(title: String, important: Boolean = false) = runBlocking {
        val now = System.currentTimeMillis()
        dao.insert(Task(title = title, day = today, important = important, since = now - 3_600_000, snoozedUntil = now - 1000))
    }

    @Test fun rappel_puis_boutons() = runBlocking {
        val a = due("A"); val b = due("B"); val c = due("C")
        r.refresh()
        assertEquals(listOf("Fait", "+1 h", "Demain"), shown(a)!!.actions.map { it.title.toString() })
        assertNotNull(shown(b)); assertNotNull(shown(c))
        assertEquals("3 choses à faire", pinned())
        assertNull(dao.get(a)!!.snoozedUntil)

        r.done(a)
        assertNull(shown(a))
        assertEquals("2 choses à faire", pinned())
        r.snooze(b)
        assertNull(shown(b))
        assertEquals("2 choses à faire", pinned())
        r.tomorrow(c)
        assertNull(shown(c))
        assertEquals(today + 1, dao.get(c)!!.day)
        assertEquals(1, dao.get(c)!!.postponed)
        assertEquals("1 chose à faire", pinned())
        r.done(b)
        assertEquals("Tout est fait pour aujourd’hui", pinned())
    }

    @Test fun le_prochain_reveil_est_programme() = runBlocking {
        val id = due("A"); r.refresh(); r.snooze(id)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.single()
        val midnight = System.currentTimeMillis().toLocal().toLocalDate().plusDays(1).atStartOfDay().toMillis()
        assertEquals(minOf(midnight, dao.get(id)!!.snoozedUntil!!), alarm.triggerAtMs)
    }

    @Test fun importante_lance_l_alarme() = runBlocking {
        val id = due("Assurance", important = true); val n = due("Piles")
        r.refresh()
        assertEquals(AlarmService::class.java.name, shadowOf(app as Application).nextStartedService.component!!.className)
        assertEquals(listOf(id), AlarmService.ringing.value.map { it.id })
        assertNull(shown(id)); assertNotNull(shown(n))
        val alarm = Notifs.alarm(app, dao.get(id)!!)
        assertNotNull(alarm.fullScreenIntent)
        r.done(id)
        assertTrue(AlarmService.ringing.value.isEmpty())
    }

    @Test fun alarme_sans_reponse_laisse_une_notification() = runBlocking {
        val id = due("Assurance", important = true); r.refresh()
        AlarmService.stop(app)
        assertNotNull(shown(id))
        assertTrue(AlarmService.ringing.value.isEmpty())
    }

    @Test fun compteur_desactivable_et_silencieux() = runBlocking {
        due("A"); r.refresh()
        val n = shadowOf(nm).getNotification(1)
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel(n.channelId).importance)
        app.prefs.save(app.prefs.settings.value.copy(pinned = false)); r.refresh()
        assertNull(pinned())
        assertFalse(app.prefs.settings.value.pinned)
    }

    private fun title(tag: String, id: Long) = shadowOf(nm).getNotification(tag, id.toInt())?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    @Test fun recurrente_avance_sans_doublon() = runBlocking {
        val id = dao.insert(Task(title = "Courses", day = today - 15, since = 0, repeat = Repeat.Day, postponed = 2))
        r.done(id)
        val open = dao.open().single()
        assertEquals(id, open.id); assertEquals(today + 1, open.day); assertEquals(0, open.postponed)
        val copy = dao.doneSince(0).single()
        assertEquals(Repeat.None, copy.repeat); assertEquals(id, copy.parent)
        // Annuler ramène la même tâche, sans en créer une deuxième.
        r.undo(copy.id)
        assertEquals(today - 15, dao.open().single().day)
        assertTrue(dao.doneSince(0).isEmpty())
    }

    @Test fun prive_masque_les_notifications() = runBlocking {
        val now = System.currentTimeMillis()
        val a = dao.insert(Task(title = "Appeler le plombier", day = today, since = 0, snoozedUntil = now - 1000, secret = true))
        val b = due("Acheter des piles")
        r.refresh()
        assertEquals("App… plo…", title("tache", a)); assertEquals("Acheter des piles", title("tache", b))
        val text = shadowOf(nm).getNotification(1).extras.toString()
        assertFalse(text.contains("plombier"))
        app.prefs.save(app.prefs.settings.value.copy(hideAll = true)); r.refresh()
        assertEquals("Ach… pi…", title("tache", b))
    }

    @Test fun objectif_un_seul_rappel_puis_fait() = runBlocking {
        val now = System.currentTimeMillis().toLocal()
        val id = db.goals().insert(Goal(title = "Sport", target = 1, weekday = now.dayOfWeek.value))
        r.refresh()
        if (now.hour >= 9) {
            assertEquals("Sport", title("objectif", id))
            assertEquals(today, db.goals().get(id)!!.notifiedDay)
        }
        r.mark(id)
        assertNull(title("objectif", id))
        r.unmark(id); r.refresh()
        assertNull(title("objectif", id))
        assertTrue(db.goals().marks().isEmpty())
        val marks = run { r.mark(id); r.deleteGoal(id) }
        assertEquals(1, marks.size); assertTrue(db.goals().all().isEmpty() && db.goals().marks().isEmpty())
    }

    /** Une base créée par la version 1.0 doit s'ouvrir avec toutes ses tâches. */
    @Test fun mise_a_jour_garde_les_taches() = runBlocking {
        val name = "ancienne.db"
        app.getDatabasePath(name).apply { parentFile!!.mkdirs(); delete() }
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(app.getDatabasePath(name), null).use {
            it.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, day INTEGER NOT NULL, minute INTEGER, important INTEGER NOT NULL, doneAt INTEGER, since INTEGER NOT NULL, snoozedUntil INTEGER, postponed INTEGER NOT NULL)")
            it.execSQL("INSERT INTO tasks VALUES (5, 'Dentiste', 20000, 840, 1, NULL, 7, NULL, 2)")
            it.version = 1
        }
        val old = Room.databaseBuilder(app, CapDb::class.java, name).build()
        assertEquals(Task(5, "Dentiste", 20000, 840, true, null, 7, null, 2), old.tasks().open().single())
        assertTrue(old.goals().all().isEmpty())
        old.close()
    }

    @Test fun notif_des_objectifs() = runBlocking {
        fun pinned() = shadowOf(nm).getNotification(Notifs.GOALS_ID)
        r.refresh()
        assertNull(pinned())
        r.saveGoal(Goal(title = "Etre plus detendu", target = 0, secret = true))
        assertEquals(mask("Etre plus detendu"), pinned().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue(pinned().actions.isNullOrEmpty())
        val calm = db.goals().all().single().id
        // Rien à compter : ni la notif ni le widget ne doivent rien noter.
        r.mark(calm); r.toggleGoal(calm)
        assertTrue(db.goals().marks().isEmpty())
        r.deleteGoal(calm)
        r.saveGoal(Goal(title = "Sport", target = 1))
        assertEquals("Noter une fois", pinned().actions.single().title)
        // Atteint : il laisse la place jusqu'à lundi.
        r.mark(db.goals().all().single().id)
        assertNull(pinned())
        r.unmark(db.goals().all().single().id)
        assertNotNull(pinned())
        app.prefs.save(app.prefs.settings.value.copy(pinnedGoals = false)); r.refresh()
        assertNull(pinned())
    }

    @Test fun le_nombre_sur_toutes_les_notifs() = runBlocking {
        fun bundle() = shadowOf(nm).getNotification(4)?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        fun icons() = nm.activeNotifications.map { app.resources.getResourceEntryName(it.notification.smallIcon.resId) }.toSet()
        r.saveGoal(Goal(title = "Lire", target = 0))
        assertEquals("sans tâche, chacune la sienne", setOf("ic_cap", "ic_goal"), icons())
        val ids = listOf(due("a"), due("b"), due("c"))
        r.refresh()
        assertEquals("compteur, objectifs, en-tête et 3 rappels", 6, nm.activeNotifications.size)
        assertEquals("3 rappels", bundle())
        assertEquals(setOf("ic_n3"), icons())
        // Les rappels déjà affichés suivent aussi.
        r.done(ids[0])
        assertEquals(5, nm.activeNotifications.size)
        assertEquals(setOf("ic_n2"), icons())
        r.done(ids[1])
        assertEquals("1 rappel", bundle())
        assertNotNull(title("tache", ids[2]))
        r.done(ids[2])
        assertNull("plus rien à rappeler", bundle())
        assertEquals("ic_n99", app.resources.getResourceEntryName(Notifs.icon(app, 140)))
    }

    @Test fun tout_a_demain_puis_annuler() = runBlocking {
        val a = due("a"); val late = dao.insert(Task(title = "retard", day = today - 3, since = 0, postponed = 1))
        val later = dao.insert(Task(title = "plus tard", day = today + 5, since = 0))
        r.refresh()
        fun actions() = shadowOf(nm).getNotification(1).actions.map { it.title.toString() }
        assertEquals(listOf("Ajouter", "Tout à demain"), actions())
        r.allTomorrow()
        assertEquals(listOf(today + 1, today + 1, today + 5), listOf(a, late, later).map { dao.get(it)!!.day })
        assertEquals(2, dao.get(late)!!.postponed)
        assertNull(shown(a)); assertNull(shown(late))
        assertEquals(listOf("Ajouter", "Annuler"), actions())
        r.undoTomorrow()
        assertEquals(listOf(today, today - 3, today + 5), listOf(a, late, later).map { dao.get(it)!!.day })
        assertEquals(1, dao.get(late)!!.postponed)
        assertEquals(listOf("Ajouter", "Tout à demain"), actions())
        // Un autre geste ferme la possibilité d'annuler.
        r.allTomorrow(); r.save(Task(title = "nouvelle", day = today, since = 0))
        assertEquals(listOf("Ajouter", "Tout à demain"), actions())
    }

    @Test fun bilan_du_soir() = runBlocking {
        val hour = System.currentTimeMillis().toLocal().hour
        fun evening() = shadowOf(nm).getNotification(Notifs.EVENING_ID)
        app.prefs.save(app.prefs.settings.value.copy(eveningAt = hour))
        val a = dao.insert(Task(title = "Assurance", day = today, since = System.currentTimeMillis(), secret = true))
        val b = dao.insert(Task(title = "b", day = today, since = System.currentTimeMillis()))
        r.refresh()
        assertEquals("Il reste 2 choses à faire", evening().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("Ass…, b", evening().extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals("Tout à demain", evening().actions.single().title)
        r.done(b)
        assertEquals("Il reste 1 chose à faire", evening().extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        // Balayé, il ne revient pas.
        nm.cancel(Notifs.EVENING_ID); r.refresh()
        assertNull(evening())
        r.done(a)
        app.prefs.eveningDay = 0; r.refresh()
        assertNull("rien à faire, rien à dire", evening())
    }

    @Test fun sauvegarde_et_restauration() = runBlocking {
        dao.insert(Task(title = "Dentiste \"14 h\"", day = today, minute = 840, important = true, since = 5, repeat = Repeat.Month, repeatDays = 31, secret = true, note = "ligne 1\nligne 2"))
        dao.insert(Task(title = "Faite", day = today, since = 5, doneAt = 77, parent = 1))
        db.goals().insert(Goal(title = "Lire", target = 0, weekday = 3)); db.goals().insert(listOf(Mark(goalId = 1, day = today, target = 2)))
        val before = r.content()
        val read = Backup.fromJson(Backup.toJson(before))
        assertEquals(before.tasks, read.tasks); assertEquals(before.goals, read.goals)
        assertEquals(before.marks, read.marks); assertEquals(before.settings, read.settings)

        r.delete(dao.get(1)!!); r.save(Task(title = "Intruse", day = today, since = 0)); r.deleteGoal(1)
        r.restoreAll(read)
        val after = r.content()
        assertEquals(before.tasks.map { it.copy(since = 0) }, after.tasks.map { it.copy(since = 0) })
        assertEquals(before.goals.map { it.copy(notifiedDay = null) }, after.goals.map { it.copy(notifiedDay = null) }); assertEquals(before.marks, after.marks)
        for (bad in listOf("", "{}", "{\"app\":\"autre\"}", Backup.toJson(before).dropLast(40))) assertTrue(runCatching { Backup.fromJson(bad) }.isFailure)
    }

    @Test fun fichier_de_sauvegarde() = runBlocking {
        val file = java.io.File(app.cacheDir, "s.json").apply { writeText("x".repeat(100_000)) }
        val uri = android.net.Uri.fromFile(file)
        app.prefs.saveBackup(BackupInfo(uri.toString(), "s.json", today - 3))
        assertTrue(app.prefs.backup.value!!.failing(java.time.LocalDate.ofEpochDay(today)))
        assertTrue(Backup.now(app))
        assertEquals(today, app.prefs.backup.value!!.day)
        assertNotNull("l'ancien contenu est bien effacé", Backup.load(app, uri))
        app.prefs.saveBackup(BackupInfo("file:///absent/s.json", "s.json", today - 3))
        assertFalse(Backup.now(app))
        assertEquals("un échec ne passe pas pour une réussite", today - 3, app.prefs.backup.value!!.day)
    }
}
