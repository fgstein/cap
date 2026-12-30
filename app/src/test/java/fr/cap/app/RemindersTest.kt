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
    private val r = Reminders(app, dao, app.prefs)
    private val nm = app.getSystemService(NotificationManager::class.java)
    private val today = System.currentTimeMillis().toLocal().toLocalDate().toEpochDay()

    @Before fun setup() {
        shadowOf(app as Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        // Sans silence, pour que le test donne le même résultat à toute heure.
        app.prefs.save(Settings(quietFrom = 0, quietTo = 0, weekendFrom = 0, weekendTo = 0))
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
}
