package fr.cap.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GoalsTest {
    // 30/12/2026 = mercredi
    private val wed = LocalDate.of(2026, 12, 30)
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun `prochaine occurrence`() {
        val sunday = Task(title = "x", day = d("2027-01-03").toEpochDay(), since = 0, repeat = Repeat.Week, repeatDays = 64)
        assertEquals(d("2027-01-10"), sunday.following(d("2027-01-03")))
        assertEquals("en avance", d("2027-01-10"), sunday.following(d("2027-01-01")))
        assertEquals("en retard", d("2027-01-10"), sunday.following(d("2027-01-05")))
        assertEquals("trois semaines de retard", d("2027-01-31"), sunday.following(d("2027-01-25")))
        assertEquals("reportee au lundi", d("2027-01-10"), sunday.copy(day = d("2027-01-04").toEpochDay()).following(d("2027-01-04")))
        val monThu = sunday.copy(repeatDays = 1 or 8, day = d("2027-01-04").toEpochDay())
        assertEquals(d("2027-01-07"), monThu.following(d("2027-01-04")))
        val end = Task(title = "x", day = d("2027-01-31").toEpochDay(), since = 0, repeat = Repeat.Month, repeatDays = 31)
        assertEquals(d("2027-02-28"), end.following(d("2027-01-31")))
        assertEquals(d("2027-03-31"), end.copy(day = d("2027-02-28").toEpochDay()).following(d("2027-02-28")))
    }

    @Test fun libelles() {
        assertEquals("chaque dimanche", repeatLabel(Repeat.Week, 64))
        assertEquals("chaque lundi, mardi et jeudi", repeatLabel(Repeat.Week, 11))
        assertEquals("en semaine", repeatLabel(Repeat.Week, 31))
        assertEquals("le 1er du mois", repeatLabel(Repeat.Month, 1))
    }

    @Test fun `semaines reussies`() {
        val g = Goal(1, "Lire", 2)
        fun m(s: String, target: Int = 2) = Mark(goalId = 1, day = d(s).toEpochDay(), target = target)
        // Semaines du 7 (2/2), du 14 (1/2), du 21 (1/1 a l'epoque), et du 28 en cours
        val past = listOf(m("2026-12-07"), m("2026-12-13"), m("2026-12-14"), m("2026-12-27", 1))
        fun s(vararg more: Mark) = GoalState.of(listOf(g), past + more, wed).single()
        assertEquals(GoalState(g, 0, 2, false), s())
        assertEquals(GoalState(g, 1, 2, false), s(m("2026-12-28")))
        assertEquals(GoalState(g, 2, 3, true), s(m("2026-12-28"), m("2026-12-30")))
        assertEquals("une fois de plus ne compte pas double", 3, s(m("2026-12-28"), m("2026-12-29"), m("2026-12-30")).weeks)
        assertEquals("changer l'objectif ne reecrit pas le passe", 2, GoalState.of(listOf(g.copy(target = 7)), past, wed).single().weeks)
    }

    @Test fun `rappel d'objectif - une fois, le matin`() {
        val p = Planner(Settings(), ZoneId.of("Europe/Paris"))
        fun at(h: Int, day: LocalDate = wed): LocalDateTime = day.atTime(h, 0)
        val g = Goal(1, "Sport", 1, 3)
        assertNull(p.next(g.copy(weekday = null), at(8)))
        assertEquals(at(9), p.next(g, at(8)))
        assertEquals("telephone rallume l'apres-midi", at(9), p.next(g, at(15)))
        assertEquals("trop tard dans la nuit", at(9, wed.plusDays(7)), p.next(g, at(22)))
        assertEquals(at(9, wed.plusDays(7)), p.next(g.copy(notifiedDay = wed.toEpochDay()), at(9)))
        assertEquals(at(9, wed.plusDays(3)), p.next(g.copy(weekday = 6), at(12)))
    }

    @Test fun `sans compter`() {
        val g = Goal(1, "Etre plus detendu", 0)
        val s = GoalState.of(listOf(g), emptyList(), wed).single()
        assertEquals(GoalState(g, 0, 0, false), s)
        assertEquals(false, s.reached)
        assertEquals("À garder en tête", s.weeksLabel())
        // Les semaines réussies quand on comptait encore restent acquises.
        assertEquals(1, GoalState.of(listOf(g), listOf(Mark(goalId = 1, day = wed.minusDays(7).toEpochDay(), target = 1)), wed).single().weeks)
    }

    @Test fun `chacun son tour`() {
        val all = (1L..3L).map { GoalState(Goal(it, "$it", 0), 0, 0, false) }
        val day = (9..20).map { all.turn(wed.atTime(it, 0))!!.goal.id }
        assertEquals(setOf(1L, 2L, 3L), day.take(3).toSet())
        assertEquals("quatre fois chacun", listOf(4, 4, 4), day.groupBy { it }.values.map { it.size })
        assertEquals("pas la meme heure le lendemain", false, all.turn(wed.atTime(9, 0)) == all.turn(wed.plusDays(1).atTime(9, 0)))
        assertNull(emptyList<GoalState>().turn(wed.atTime(9, 0)))
        val p = Planner(Settings(), ZoneId.of("Europe/Paris"))
        assertEquals(wed.atTime(15, 0), p.nextTurn(wed.atTime(14, 20)))
        assertEquals("pas la nuit", wed.plusDays(1).atTime(8, 0), p.nextTurn(wed.atTime(20, 30)))
    }

    @Test fun `bilan du soir`() {
        val p = Planner(Settings(), ZoneId.of("Europe/Paris")); val day = wed.toEpochDay()
        assertEquals("malgre le silence de 21 h", wed.atTime(21, 0), p.nextEvening(wed.atTime(15, 0), 0))
        assertEquals(wed.atTime(21, 0), p.nextEvening(wed.atTime(21, 40), day - 1))
        assertEquals("une fois par jour", wed.plusDays(1).atTime(21, 0), p.nextEvening(wed.atTime(21, 40), day))
        assertEquals("rate", wed.plusDays(1).atTime(21, 0), p.nextEvening(wed.atTime(22, 30), day - 1))
        assertNull(Planner(Settings(eveningAt = NEVER)).nextEvening(wed.atTime(15, 0), 0))
    }

    @Test fun masque() {
        assertEquals("App… plo…", mask("Appeler le plombier"))
        assertEquals("Ren… ass… au…", mask("Renouveler l’assurance auto"))
        assertEquals("Li…", mask("Lire"))
        assertEquals("S…", mask("Sam"))
        assertEquals("R… d…", mask("RDV dr"))
    }
}
