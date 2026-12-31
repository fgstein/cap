package fr.cap.app

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val LONG = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
private val HOUR = DateTimeFormatter.ofPattern("H:mm")

fun LocalTime.label(): String = format(HOUR)

fun LocalDate.label(today: LocalDate): String = when (ChronoUnit.DAYS.between(today, this)) {
    -1L -> "hier"
    0L -> "aujourd’hui"
    1L -> "demain"
    else -> format(LONG).replace(" 1 ", " 1er ")
}

fun String.cap1() = replaceFirstChar { it.titlecase(Locale.FRENCH) }

/** « 1/3 » et « 12 semaines réussies », ou la règle tant qu'aucune semaine n'est réussie. */
fun GoalState.progress() = if (counted) "$count/${goal.target}" else ""
fun GoalState.weeksLabel(): String {
    val day = goal.weekday?.let { ", ${weekdayName(it)}" } ?: ""
    if (!counted) return "À garder en tête$day"
    return when (weeks) {
        0 -> "${goal.target} fois par semaine"
        1 -> "1 semaine réussie"
        else -> "$weeks semaines réussies"
    } + day
}

/** « Prévu hier », « À 14:00 », « Dans la journée », « Demain à 9:30 ». */
fun whenLabel(t: Task, today: LocalDate): String {
    val at = t.time?.let { "à ${it.label()}" }
    return when {
        t.date < today -> "Prévu ${t.date.label(today)}" + (at?.let { " $it" } ?: "")
        t.date == today -> (at ?: "dans la journée").cap1()
        else -> (t.date.label(today) + (at?.let { " $it" } ?: "")).cap1()
    }
}

fun nextLabel(at: LocalDateTime, today: LocalDate = LocalDate.now()): String =
    (if (at.toLocalDate() == today) "" else at.toLocalDate().label(today) + " ") + "à ${at.toLocalTime().label()}"
