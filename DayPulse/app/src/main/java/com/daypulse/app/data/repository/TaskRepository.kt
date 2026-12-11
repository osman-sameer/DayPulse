package com.daypulse.app.data.repository

import android.content.Context
import com.daypulse.app.data.local.LabelDao
import com.daypulse.app.data.local.LabelEntity
import com.daypulse.app.data.local.TaskDao
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.local.TaskSessionEntity
import com.daypulse.app.data.model.RepeatDaysMask
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.domain.CalendarDayIndicator
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.reminder.TaskReminderScheduler
import com.daypulse.app.widget.DayPulseWidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

class TaskRepository(
    private val taskDao: TaskDao,
    private val labelDao: LabelDao,
    private val appContext: Context? = null
) {

    fun observeAllLabels(): Flow<List<LabelEntity>> = labelDao.observeAllLabels()

    suspend fun ensureDefaultLabels() {
        labelDao.insertLabels(LabelEntity.DEFAULT_LABELS)
    }

    suspend fun addCustomLabel(name: String, colorIndex: Int): String {
        val cleaned = name.trim()
        if (cleaned.isNotEmpty()) {
            labelDao.insertLabel(LabelEntity(name = cleaned, colorIndex = colorIndex))
        }
        return cleaned
    }

    fun observeTasksForDate(date: LocalDate): Flow<List<TaskOccurrence>> {
        val epochDay = date.toEpochDay()
        return combine(
            taskDao.observeAllTasks(),
            taskDao.observeSessionsForDate(epochDay)
        ) { tasks, sessions ->
            val sessionByTaskId = sessions.associateBy { it.taskId }
            tasks
                .filter { TaskScheduleEngine.occursOn(it, date) }
                .sortedWith(compareBy<TaskEntity> { it.startTimeMinutes }.thenBy { it.id })
                .map { task ->
                    TaskOccurrence(
                        task = task,
                        date = date,
                        session = sessionByTaskId[task.id]
                    )
                }
        }
    }

    fun observeMonthIndicators(yearMonth: YearMonth): Flow<Map<LocalDate, CalendarDayIndicator>> {
        val firstDay = yearMonth.atDay(1)
        val lastDay = yearMonth.atEndOfMonth()
        return combine(
            taskDao.observeAllTasks(),
            taskDao.observeSessionsInRange(firstDay.toEpochDay(), lastDay.toEpochDay())
        ) { tasks, sessions ->
            val sessionsByDay = sessions.groupBy { it.dateEpochDay }
            val result = mutableMapOf<LocalDate, CalendarDayIndicator>()
            for (dayOfMonth in 1..yearMonth.lengthOfMonth()) {
                val date = yearMonth.atDay(dayOfMonth)
                val epochDay = date.toEpochDay()
                val daySessions = sessionsByDay[epochDay].orEmpty().associateBy { it.taskId }
                val occurrences = tasks
                    .filter { TaskScheduleEngine.occursOn(it, date) }
                    .map { TaskOccurrence(it, date, daySessions[it.id]) }
                val indicator = TaskScheduleEngine.computeDayIndicator(occurrences)
                if (indicator != CalendarDayIndicator.NONE) {
                    result[date] = indicator
                }
            }
            result
        }
    }

    suspend fun getTasksForDateSnapshot(date: LocalDate): List<TaskOccurrence> {
        val epochDay = date.toEpochDay()
        val tasks = taskDao.getAllTasks()
        val sessionByTaskId = taskDao.getSessionsForDate(epochDay).associateBy { it.taskId }
        return tasks
            .filter { TaskScheduleEngine.occursOn(it, date) }
            .sortedWith(compareBy<TaskEntity> { it.startTimeMinutes }.thenBy { it.id })
            .map { task ->
                TaskOccurrence(
                    task = task,
                    date = date,
                    session = sessionByTaskId[task.id]
                )
            }
    }

    fun observeTaskOccurrence(taskId: Long, date: LocalDate): Flow<TaskOccurrence?> {
        val epochDay = date.toEpochDay()
        return combine(
            taskDao.observeTaskById(taskId),
            taskDao.observeSession(taskId, epochDay)
        ) { task, session ->
            task?.let { TaskOccurrence(task = it, date = date, session = session) }
        }
    }

    suspend fun getTaskOccurrenceSnapshot(taskId: Long, date: LocalDate): TaskOccurrence? {
        val task = taskDao.getTaskById(taskId) ?: return null
        val session = taskDao.getSession(taskId, date.toEpochDay())
        return TaskOccurrence(task = task, date = date, session = session)
    }

    fun observeAllTasks(): Flow<List<TaskEntity>> = taskDao.observeAllTasks()

    fun observeTasksByType(taskType: TaskType): Flow<List<TaskEntity>> =
        taskDao.observeTasksByType(taskType)

    suspend fun getTasksByTypeSnapshot(taskType: TaskType): List<TaskEntity> =
        taskDao.getTasksByType(taskType)

    suspend fun getTaskById(taskId: Long): TaskEntity? = taskDao.getTaskById(taskId)

    suspend fun getSessionSnapshot(taskId: Long, date: LocalDate): TaskSessionEntity? =
        taskDao.getSession(taskId, date.toEpochDay())

    suspend fun addTask(
        title: String,
        description: String,
        scheduledDate: LocalDate,
        startTimeMinutes: Int,
        endTimeMinutes: Int,
        repeatType: RepeatType,
        repeatDaysMask: Int,
        accentColorIndex: Int,
        taskType: TaskType = TaskType.COMPLEX,
        label: String = "General",
        reminderTimesMinutes: List<Int> = emptyList()
    ): Long {
        val cleanDescription = description.trim()
        val cleanTitle = title.trim().ifEmpty {
            cleanDescription.lineSequence().firstOrNull()?.take(48)?.trim().orEmpty().ifEmpty { "Untitled Task" }
        }
        val cleanLabel = label.trim().ifEmpty { "General" }
        if (cleanLabel != "General") {
            labelDao.insertLabel(LabelEntity(name = cleanLabel, colorIndex = accentColorIndex))
        }

        val effectiveMask = if (repeatType == RepeatType.WEEKLY && repeatDaysMask == 0) {
            RepeatDaysMask.bitFor(scheduledDate.dayOfWeek)
        } else {
            repeatDaysMask
        }

        val entity = TaskEntity(
            title = cleanTitle,
            description = cleanDescription,
            scheduledDateEpochDay = scheduledDate.toEpochDay(),
            startTimeMinutes = startTimeMinutes,
            endTimeMinutes = endTimeMinutes,
            repeatType = repeatType,
            repeatDaysMask = effectiveMask,
            accentColorIndex = accentColorIndex,
            taskType = taskType,
            label = cleanLabel,
            reminderTimesCsv = TaskScheduleEngine.encodeReminderMinutes(reminderTimesMinutes)
        )
        val id = taskDao.insertTask(entity)
        val saved = entity.copy(id = id)

        appContext?.let { ctx ->
            if (saved.reminderTimesMinutes.isNotEmpty()) {
                TaskReminderScheduler.scheduleRemindersForTask(ctx, saved)
            }
        }
        notifyWidgets()
        return id
    }

    suspend fun deleteTask(taskId: Long) {
        val existing = taskDao.getTaskById(taskId)
        if (existing != null) {
            appContext?.let { TaskReminderScheduler.cancelRemindersForTask(it, existing) }
        }
        taskDao.deleteTask(taskId)
        notifyWidgets()
    }

    suspend fun toggleSimpleTaskDone(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionToggleSimpleDone(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun markSimpleTaskDone(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        if (existing?.status == TaskStatus.COMPLETED) return
        val updated = TaskScheduleEngine.transitionToggleSimpleDone(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun startTask(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionStart(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun pauseTask(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionPause(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun resumeTask(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionResume(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun endTask(taskId: Long, date: LocalDate, nowEpochMs: Long = System.currentTimeMillis()) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionEnd(taskId, epochDay, existing, nowEpochMs)
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun logComplexTaskTime(
        taskId: Long,
        date: LocalDate,
        addProductiveMinutes: Int,
        addIdleMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val epochDay = date.toEpochDay()
        val existing = taskDao.getSession(taskId, epochDay)
        val updated = TaskScheduleEngine.transitionLogManualTime(
            taskId = taskId,
            dateEpochDay = epochDay,
            existing = existing,
            addProductiveMs = addProductiveMinutes.coerceAtLeast(0) * 60_000L,
            addIdleMs = addIdleMinutes.coerceAtLeast(0) * 60_000L,
            nowEpochMs = nowEpochMs
        )
        taskDao.upsertSession(updated)
        notifyWidgets()
    }

    suspend fun hasActiveTasksToday(): Boolean {
        val todayEpoch = LocalDate.now().toEpochDay()
        return taskDao.countActiveSessionsForDate(todayEpoch) > 0
    }

    suspend fun seedSampleTasks(today: LocalDate = LocalDate.now()) {
        ensureDefaultLabels()
        val samples = listOf(
            TaskEntity(
                title = "Take Morning Vitamins & Meds",
                description = "Take daily vitamin D and prescribed morning medication with water.",
                scheduledDateEpochDay = today.toEpochDay(),
                startTimeMinutes = 8 * 60,
                endTimeMinutes = 8 * 60 + 15,
                repeatType = RepeatType.DAILY,
                accentColorIndex = 1,
                taskType = TaskType.SIMPLE,
                label = "Health",
                reminderTimesCsv = TaskScheduleEngine.encodeReminderMinutes(listOf(8 * 60, 13 * 60, 20 * 60))
            ),
            TaskEntity(
                title = "Call Dentist for Checkup",
                description = "Schedule 6-month cleaning appointment for next week.",
                scheduledDateEpochDay = today.toEpochDay(),
                startTimeMinutes = 11 * 60,
                endTimeMinutes = 11 * 60 + 15,
                repeatType = RepeatType.NONE,
                accentColorIndex = 1,
                taskType = TaskType.SIMPLE,
                label = "Health",
                reminderTimesCsv = TaskScheduleEngine.encodeReminderMinutes(listOf(11 * 60))
            ),
            TaskEntity(
                title = "Pick Up Groceries",
                description = "Milk, eggs, spinach, coffee beans, and fruit on the way home.",
                scheduledDateEpochDay = today.toEpochDay(),
                startTimeMinutes = 17 * 60 + 30,
                endTimeMinutes = 18 * 60,
                repeatType = RepeatType.NONE,
                accentColorIndex = 3,
                taskType = TaskType.SIMPLE,
                label = "Groceries / Errands",
                reminderTimesCsv = TaskScheduleEngine.encodeReminderMinutes(listOf(17 * 60, 17 * 60 + 30))
            ),
            TaskEntity(
                title = "Deep Work Architecture Sprint",
                description = "Design and implement core API endpoints with productive vs. idle focus tracking.",
                scheduledDateEpochDay = today.toEpochDay(),
                startTimeMinutes = 9 * 60 + 30,
                endTimeMinutes = 11 * 60,
                repeatType = RepeatType.WEEKDAYS,
                accentColorIndex = 0,
                taskType = TaskType.COMPLEX,
                label = "Work"
            ),
            TaskEntity(
                title = "Evening Kotlin Study Session",
                description = "Complete Jetpack Glance and Room migration exercises.",
                scheduledDateEpochDay = today.toEpochDay(),
                startTimeMinutes = 19 * 60,
                endTimeMinutes = 20 * 60,
                repeatType = RepeatType.DAILY,
                accentColorIndex = 2,
                taskType = TaskType.COMPLEX,
                label = "Study"
            )
        )
        taskDao.insertTasks(samples)
        appContext?.let { ctx ->
            TaskReminderScheduler.rescheduleAll(ctx, taskDao.getAllTasks())
        }
        notifyWidgets()
    }

    private suspend fun notifyWidgets() {
        val context = appContext ?: return
        val hasActive = hasActiveTasksToday()
        DayPulseWidgetUpdater.updateAllAndSchedule(context, hasActive)
    }
}
