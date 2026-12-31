package fr.cap.app

import java.time.LocalDate
import java.time.YearMonth

/** Première date qui convient, à partir de [from] compris. */
fun firstDate(repeat: Repeat, days: Int, from: LocalDate): LocalDate = when (repeat) {
    Repeat.None, Repeat.Day -> from
    Repeat.Week -> if (days == 0) from else generateSequence(from) { it.plusDays(1) }.first { days and dayBit(it.dayOfWeek.value) != 0 }
    Repeat.Month -> {
        // Le 31 devient le dernier jour des mois plus courts.
        fun on(m: YearMonth) = m.atDay(days.coerceIn(1, m.lengthOfMonth()))
        val m = YearMonth.from(from)
        on(m).takeIf { it >= from } ?: on(m.plusMonths(1))
    }
}

fun dayBit(weekday: Int) = 1 shl (weekday - 1)

/** Occurrence suivante une fois la tâche faite : jamais deux lignes, même après plusieurs semaines de retard. */
fun Task.following(today: LocalDate): LocalDate = firstDate(repeat, repeatDays, maxOf(today, date).plusDays(1))

private val DAYS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")
fun weekdayName(weekday: Int) = DAYS[weekday - 1]

fun repeatLabel(repeat: Repeat, days: Int): String? = when (repeat) {
    Repeat.None -> null
    Repeat.Day -> "chaque jour"
    Repeat.Week -> when (days) {
        127 -> "chaque jour"
        31 -> "en semaine"
        else -> {
            val names = DAYS.filterIndexed { i, _ -> days and (1 shl i) != 0 }
            "chaque " + if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " et " + names.last()
        }
    }
    Repeat.Month -> "le ${if (days == 1) "1er" else "$days"} du mois"
}
