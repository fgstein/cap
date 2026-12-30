package fr.cap.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PlannerTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val p = Planner(Settings(), zone)
    // 30/12/2026 = mercredi, 1/1 = vendredi, 2/1 = samedi, 3/1 = dimanche
    private fun d(day: Int, h: Int, m: Int = 0): LocalDateTime = if (day > 5) LocalDateTime.of(2026, 12, day, h, m) else LocalDateTime.of(2027, 1, day, h, m)
    private fun task(day: Int, since: LocalDateTime, minute: Int? = null, important: Boolean = false, snooze: LocalDateTime? = null) =
        Task(title = "x", day = d(day, 0).toLocalDate().toEpochDay(), minute = minute, important = important, since = since.toMillis(zone), snoozedUntil = snooze?.toMillis(zone))
    private fun check(expected: LocalDateTime, t: Task, now: LocalDateTime = t.since.toLocal(zone)) = assertEquals(expected, p.next(t, now))

    @Test fun `tache du jour - 9 h puis toutes les heures`() {
        check(d(30, 9), task(30, d(29, 18)))
        check(d(30, 10), task(30, d(30, 9)))
        check(d(30, 16), task(30, d(30, 15, 20)))
        check(d(30, 16), task(30, d(30, 14, 55)))
    }
    @Test fun `silence en semaine - reprise le lendemain a 9 h`() = check(d(31, 9), task(30, d(30, 20)))
    @Test fun `en retard - continue les jours suivants`() = check(d(30, 12), task(28, d(30, 11)))
    @Test fun `heure precise - a l'heure puis toutes les 30 min`() {
        check(d(30, 14), task(30, d(30, 8), 14 * 60))
        check(d(30, 14), task(30, d(30, 13, 57), 14 * 60))
        check(d(30, 14, 30), task(30, d(30, 14), 14 * 60))
    }
    @Test fun `heure precise pendant le silence - sonne, puis attend le matin`() {
        check(d(30, 22), task(30, d(30, 12), 22 * 60))
        check(d(31, 8), task(30, d(30, 22), 22 * 60))
    }
    @Test fun `importante - toutes les 30 min`() = check(d(30, 9, 30), task(30, d(30, 9), important = true))
    @Test fun `plus une heure - exactement, meme en silence`() {
        check(d(30, 12, 5), task(30, d(30, 11), snooze = d(30, 12, 5)))
        check(d(30, 21, 30), task(30, d(30, 20), snooze = d(30, 21, 30)), d(30, 20, 30))
    }
    @Test fun `week-end - silence de minuit a 9 h`() {
        check(d(1, 22), task(1, d(1, 21)))
        check(d(2, 9), task(1, d(1, 23)))
        check(d(3, 9), task(2, d(2, 23)))
        check(d(4, 9), task(3, d(3, 20)))
    }
    @Test fun `limites du silence`() {
        assertNull(p.quietEnd(d(30, 20, 59)))
        assertEquals(d(31, 8), p.quietEnd(d(30, 21)))
        assertNull(p.quietEnd(d(31, 8)))
        assertNull(p.quietEnd(d(1, 23)))
        assertEquals(d(2, 9), p.quietEnd(d(2, 0)))
        assertEquals(d(4, 8), p.quietEnd(d(3, 21)))
        assertNull(Planner(Settings(quietFrom = 0, quietTo = 0), zone).quietEnd(d(30, 3)))
        assertEquals(d(30, 23), Planner(Settings(quietFrom = 22, quietTo = 23), zone).quietEnd(d(30, 22)))
    }
    @Test fun `rappel rate telephone eteint - du de suite le jour, pas la nuit`() {
        val t = task(30, d(29, 18))
        assertEquals(d(30, 9), p.next(t, d(30, 15, 12)))
        assertEquals(d(31, 9), p.next(t, d(31, 3)))
    }
    @Test fun `jamais de boucle - le prochain rappel est toujours apres le dernier`() {
        for (s in listOf(Settings(), Settings(15, 15, 15), Settings(120, 60, 15, 23, 7, 2, 11)))
            for (min in listOf(null, 0, 545, 1439)) for (imp in listOf(true, false)) {
                var now = LocalDate.of(2027, 3, 24).atTime(0, 7)
                val pl = Planner(s, zone)
                repeat(400) {
                    val t = Task(title = "x", day = LocalDate.of(2027, 3, 24).toEpochDay(), minute = min, important = imp, since = now.toMillis(zone))
                    val n = pl.next(t, now).toMillis(zone).toLocal(zone)
                    assert(n > now) { "$s $min $now -> $n" }
                    assert(java.time.Duration.between(now, n).toHours() < 26) { "$now -> $n" }
                    now = n
                }
            }
    }
}
