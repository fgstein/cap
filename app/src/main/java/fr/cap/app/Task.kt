package fr.cap.app

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    /** Jour prévu, en LocalDate.toEpochDay(). */
    val day: Long,
    /** Heure prévue, en minutes depuis minuit ; null = dans la journée. */
    val minute: Int? = null,
    val important: Boolean = false,
    val doneAt: Long? = null,
    /** Dernier événement (création, modification, rappel) : le prochain rappel se calcule à partir de là. */
    val since: Long,
    val snoozedUntil: Long? = null,
    val postponed: Int = 0,
    @ColumnInfo(defaultValue = "None") val repeat: Repeat = Repeat.None,
    /** Chaque semaine : un bit par jour, lundi = 1. Chaque mois : le jour du mois. */
    @ColumnInfo(defaultValue = "0") val repeatDays: Int = 0,
    /** Privé : seul le début des mots s'affiche hors de l'appli. */
    @ColumnInfo(defaultValue = "0") val secret: Boolean = false,
    /** Pour une occurrence faite : la tâche récurrente d'où elle vient. */
    val parent: Long? = null,
    /** Mémo, visible seulement quand on ouvre la tâche. */
    @ColumnInfo(defaultValue = "") val note: String = "",
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
    val time: LocalTime? get() = minute?.let { LocalTime.of(it / 60, it % 60) }
}

enum class Repeat { None, Day, Week, Month }

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY day, minute IS NULL, minute, id")
    fun watch(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE doneAt IS NULL ORDER BY day, minute IS NULL, minute, id")
    suspend fun open(): List<Task>

    @Query("SELECT * FROM tasks WHERE doneAt >= :from ORDER BY doneAt")
    suspend fun doneSince(from: Long): List<Task>

    @Query("SELECT * FROM tasks ORDER BY id") suspend fun all(): List<Task>
    @Insert suspend fun insert(tasks: List<Task>)
    @Query("DELETE FROM tasks") suspend fun clear()

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)
}

@Database(entities = [Task::class, Goal::class, Mark::class], version = 3, autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3)])
abstract class CapDb : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun goals(): GoalDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, CapDb::class.java, "cap.db").build()
    }
}
