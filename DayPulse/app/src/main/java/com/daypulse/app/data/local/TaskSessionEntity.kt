package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import com.daypulse.app.data.model.TaskStatus

@Entity(
    tableName = "task_sessions",
    primaryKeys = ["taskId", "dateEpochDay"],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["dateEpochDay"])]
)
data class TaskSessionEntity(
    val taskId: Long,
    val dateEpochDay: Long,
    val status: TaskStatus = TaskStatus.NOT_STARTED,
    val accumulatedElapsedMs: Long = 0L,
    val lastResumedAtEpochMs: Long? = null,
    val startedAtEpochMs: Long? = null,
    val completedAtEpochMs: Long? = null,
    val accumulatedIdleMs: Long = 0L,
    val lastPausedAtEpochMs: Long? = null
)
