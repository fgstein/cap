package fr.cap.app

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Fréquences en minutes, heures de silence en heures pleines. */
data class Settings(
    val everyDay: Int = 60,
    val everyTimed: Int = 30,
    val everyImportant: Int = 30,
    val quietFrom: Int = 21,
    val quietTo: Int = 8,
    val weekendFrom: Int = 0,
    val weekendTo: Int = 9,
    val pinned: Boolean = true,
    val loudWhenSilent: Boolean = false,
    val hideAll: Boolean = false,
    val pinnedGoals: Boolean = true,
    /** Heure du bilan du soir, ou NEVER. */
    val eveningAt: Int = 21,
)

fun Long.toLocal(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), zone)
fun LocalDateTime.toMillis(zone: ZoneId = ZoneId.systemDefault()): Long = atZone(zone).toInstant().toEpochMilli()

/** Pas de bilan du soir. */
const val NEVER = -1

/** Décide quand rappeler une tâche. Aucune dépendance à Android, pour rester facile à tester. */
class Planner(private val s: Settings, private val zone: ZoneId = ZoneId.systemDefault()) {

    /** Prochain rappel de la tâche ; s'il est passé, il est dû maintenant. */
    fun next(t: Task, now: LocalDateTime): LocalDateTime {
        val n = planned(t)
        // Un rappel raté depuis un moment (téléphone éteint) ne réveille pas en pleine nuit.
        return if (n.isBefore(now.minusMinutes(LATE)) && quietEnd(now) != null) settle(now, t.minute != null) else n
    }

    private fun planned(t: Task): LocalDateTime {
        // « +1 h » est un choix explicite : il passe même pendant le silence.
        t.snoozedUntil?.let { return it.toLocal(zone) }
        val since = t.since.toLocal(zone)
        val anchor = t.date.atTime(t.time ?: MORNING)
        // Une heure choisie exprès aussi.
        if (t.minute != null && anchor.isAfter(since)) return anchor
        val step = when {
            t.important -> s.everyImportant
            t.minute != null -> s.everyTimed
            else -> s.everyDay
        }.toLong()
        val from = since.plusMinutes(GAP)
        val next = if (anchor.isAfter(from)) anchor
        else anchor.plusMinutes((ChronoUnit.MINUTES.between(anchor, from) / step + 1) * step)
        return settle(next, t.minute != null)
    }

    /** Prochain rappel d'un objectif : une fois, le matin du jour choisi. S'il est passé, il est dû maintenant. */
    fun next(g: Goal, now: LocalDateTime): LocalDateTime? {
        val weekday = g.weekday ?: return null
        val today = now.toLocalDate()
        val from = if (g.notifiedDay == today.toEpochDay()) today.plusDays(1) else today
        val at = settle(firstDate(Repeat.Week, dayBit(weekday), from).atTime(MORNING), false)
        // Raté pendant le silence du soir : tant pis pour cette semaine, on ne réveille personne.
        return if (!at.isAfter(now) && quietEnd(now) != null) settle(firstDate(Repeat.Week, dayBit(weekday), today.plusDays(1)).atTime(MORNING), false) else at
    }

    /** Prochain bilan du soir, même pendant le silence puisque l'heure est choisie. Raté de plus d'une heure, il attend demain. */
    fun nextEvening(now: LocalDateTime, lastDay: Long): LocalDateTime? {
        if (s.eveningAt == NEVER) return null
        val at = now.toLocalDate().atTime(s.eveningAt, 0)
        return if (lastDay == now.toLocalDate().toEpochDay() || now.isAfter(at.plusHours(1))) at.plusDays(1) else at
    }

    /** Prochain changement de l'objectif affiché : à chaque heure pile, sauf la nuit. */
    fun nextTurn(now: LocalDateTime): LocalDateTime = now.truncatedTo(ChronoUnit.HOURS).plusHours(1).let { quietEnd(it) ?: it }

    /** Repousse hors du silence, et jamais avant 9 h pour une tâche sans heure. */
    private fun settle(at: LocalDateTime, timed: Boolean): LocalDateTime {
        var r = quietEnd(at) ?: at
        if (!timed && r.toLocalTime() < MORNING) {
            r = r.toLocalDate().atTime(MORNING)
            r = quietEnd(r) ?: r
        }
        return r
    }

    /** Fin du silence en cours à cet instant, ou null. */
    fun quietEnd(at: LocalDateTime): LocalDateTime? {
        for (back in 1L downTo 0L) {
            val night = at.toLocalDate().minusDays(back)
            val weekend = night.dayOfWeek == DayOfWeek.FRIDAY || night.dayOfWeek == DayOfWeek.SATURDAY
            val from = if (weekend) s.weekendFrom else s.quietFrom
            val to = if (weekend) s.weekendTo else s.quietTo
            if (from == to) continue
            // 21 h = le soir même ; 0 h ou 1 h = après minuit, donc le lendemain.
            val startDay = if (from < 12) night.plusDays(1) else night
            val start = startDay.atTime(from, 0)
            val end = (if (to > from) startDay else startDay.plusDays(1)).atTime(to, 0)
            if (!at.isBefore(start) && at.isBefore(end)) return end
        }
        // Un silence qui commence après minuit la nuit précédente est couvert par back = 1.
        return null
    }

    companion object {
        val MORNING: LocalTime = LocalTime.of(9, 0)
        private const val GAP = 10L
        private const val LATE = 10L
    }
}
