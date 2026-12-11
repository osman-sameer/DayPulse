/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.domain

import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.local.TaskSessionEntity
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import java.time.LocalDate

data class TaskOccurrence(
    val task: TaskEntity,
    val date: LocalDate,
    val session: TaskSessionEntity?
) {
    val status: TaskStatus
        get() = session?.status ?: TaskStatus.NOT_STARTED

    val isSimple: Boolean
        get() = task.taskType == TaskType.SIMPLE

    val isComplex: Boolean
        get() = task.taskType == TaskType.COMPLEX

    val isDone: Boolean
        get() = status == TaskStatus.COMPLETED

    val plannedDurationMs: Long
        get() = TaskScheduleEngine.plannedDurationMs(task.startTimeMinutes, task.endTimeMinutes)

    fun elapsedMs(nowEpochMs: Long): Long =
        TaskScheduleEngine.elapsedMs(session, nowEpochMs)

    fun productiveMs(nowEpochMs: Long): Long =
        TaskScheduleEngine.productiveMs(session, nowEpochMs)

    fun idleMs(nowEpochMs: Long): Long =
        TaskScheduleEngine.idleMs(session, nowEpochMs)

    fun focusEfficiencyPercent(nowEpochMs: Long): Int? =
        TaskScheduleEngine.focusEfficiencyPercent(session, nowEpochMs)

    fun progressFraction(nowEpochMs: Long): Float =
        TaskScheduleEngine.progressFraction(task, session, nowEpochMs)

    fun progressPercent(nowEpochMs: Long): Int =
        (progressFraction(nowEpochMs) * 100f).toInt().coerceIn(0, 100)

    val isStartedOrFinished: Boolean
        get() = status != TaskStatus.NOT_STARTED
}

enum class CalendarDayIndicator {
    NONE,
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED
}
