package fr.cap.app

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** Objectif au long cours : un nombre de fois par semaine, sans jamais être en retard. */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Fois par semaine ; 0 = rien à compter, seulement à garder en tête. */
    val target: Int = 1,
    /** Jour du rappel, 1 = lundi ; null = aucun rappel. */
    val weekday: Int? = null,
    val secret: Boolean = false,
    /** Dernier jour où le rappel a été donné, pour n'en donner qu'un. */
    val notifiedDay: Long? = null,
)

/** Une fois où l'objectif a été tenu. L'objectif de l'époque est gardé : le changer ne réécrit pas le passé. */
@Entity(tableName = "marks")
data class Mark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val day: Long,
    val target: Int,
)

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY id") fun watch(): Flow<List<Goal>>
    @Query("SELECT * FROM marks ORDER BY id") fun watchMarks(): Flow<List<Mark>>
    @Query("SELECT * FROM goals ORDER BY id") suspend fun all(): List<Goal>
    @Query("SELECT * FROM marks ORDER BY id") suspend fun marks(): List<Mark>
    @Query("SELECT * FROM goals WHERE id = :id") suspend fun get(id: Long): Goal?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(goal: Goal): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(marks: List<Mark>)
    @Insert suspend fun insertGoals(goals: List<Goal>)
    @Query("DELETE FROM goals") suspend fun clear()
    @Query("DELETE FROM marks") suspend fun clearMarks()
    @Query("DELETE FROM goals WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM marks WHERE goalId = :id") suspend fun deleteMarks(id: Long)
    @Query("DELETE FROM marks WHERE id = (SELECT MAX(id) FROM marks WHERE goalId = :goal AND day >= :from)")
    suspend fun deleteLast(goal: Long, from: Long)
}

/** L'objectif mis en avant à cette heure : chacun son tour, et pas toujours à la même heure d'un jour à l'autre. */
fun List<GoalState>.turn(at: LocalDateTime): GoalState? =
    if (isEmpty()) null else this[((at.toLocalDate().toEpochDay() * 25 + at.hour) % size).toInt()]

fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Où en est un objectif : fois faites cette semaine, et total des semaines réussies. */
data class GoalState(val goal: Goal, val count: Int, val weeks: Int, val markedToday: Boolean) {
    val counted get() = goal.target > 0
    val reached get() = counted && count >= goal.target

    companion object {
        fun of(goals: List<Goal>, marks: List<Mark>, today: LocalDate): List<GoalState> {
            val monday = today.monday()
            val byGoal = marks.groupBy { it.goalId }
            return goals.map { g ->
                val weeks = byGoal[g.id].orEmpty().groupBy { LocalDate.ofEpochDay(it.day).monday() }
                val now = weeks[monday].orEmpty()
                val past = weeks.count { (week, m) -> week != monday && m.size >= m.last().target }
                GoalState(g, now.size, past + if (g.target > 0 && now.size >= g.target) 1 else 0, now.any { it.day == today.toEpochDay() })
            }
        }
    }
}
