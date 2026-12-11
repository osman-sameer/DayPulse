package com.daypulse.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.daypulse.app.data.model.TaskType
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY startTimeMinutes ASC, id ASC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE taskType = :taskType ORDER BY label ASC, startTimeMinutes ASC, id ASC")
    fun observeTasksByType(taskType: TaskType): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE taskType = :taskType ORDER BY label ASC, startTimeMinutes ASC, id ASC")
    suspend fun getTasksByType(taskType: TaskType): List<TaskEntity>

    @Query("SELECT * FROM tasks ORDER BY startTimeMinutes ASC, id ASC")
    suspend fun getAllTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    fun observeTaskById(taskId: Long): Flow<TaskEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: Long)

    @Query("SELECT * FROM task_sessions WHERE dateEpochDay = :dateEpochDay")
    fun observeSessionsForDate(dateEpochDay: Long): Flow<List<TaskSessionEntity>>

    @Query("SELECT * FROM task_sessions WHERE dateEpochDay BETWEEN :startEpochDay AND :endEpochDay")
    fun observeSessionsInRange(startEpochDay: Long, endEpochDay: Long): Flow<List<TaskSessionEntity>>

    @Query("SELECT * FROM task_sessions WHERE dateEpochDay = :dateEpochDay")
    suspend fun getSessionsForDate(dateEpochDay: Long): List<TaskSessionEntity>

    @Query("SELECT * FROM task_sessions WHERE taskId = :taskId AND dateEpochDay = :dateEpochDay LIMIT 1")
    suspend fun getSession(taskId: Long, dateEpochDay: Long): TaskSessionEntity?

    @Query("SELECT * FROM task_sessions WHERE taskId = :taskId AND dateEpochDay = :dateEpochDay LIMIT 1")
    fun observeSession(taskId: Long, dateEpochDay: Long): Flow<TaskSessionEntity?>

    @Upsert
    suspend fun upsertSession(session: TaskSessionEntity)

    @Query(
        "SELECT COUNT(*) FROM task_sessions WHERE dateEpochDay = :dateEpochDay AND (status = 'IN_PROGRESS' OR status = 'PAUSED')"
    )
    suspend fun countActiveSessionsForDate(dateEpochDay: Long): Int
}
