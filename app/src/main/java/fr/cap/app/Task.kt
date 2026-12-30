package fr.cap.app

import android.content.Context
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
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
    val time: LocalTime? get() = minute?.let { LocalTime.of(it / 60, it % 60) }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY day, minute IS NULL, minute, id")
    fun watch(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE doneAt IS NULL ORDER BY day, minute IS NULL, minute, id")
    suspend fun open(): List<Task>

    @Query("SELECT * FROM tasks WHERE doneAt >= :from ORDER BY doneAt")
    suspend fun doneSince(from: Long): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)
}

@Database(entities = [Task::class], version = 1)
abstract class CapDb : RoomDatabase() {
    abstract fun tasks(): TaskDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, CapDb::class.java, "cap.db").build()
    }
}
