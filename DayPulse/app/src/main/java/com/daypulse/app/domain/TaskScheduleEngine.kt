/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.domain

import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.local.TaskSessionEntity
import com.daypulse.app.data.model.RepeatDaysMask
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object TaskScheduleEngine {

    private const val MINUTES_PER_DAY = 24 * 60
    private const val MS_PER_MINUTE = 60_000L
    private const val DEFAULT_DURATION_MS = 30 * MS_PER_MINUTE

    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    private val compactTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("H:mm", Locale.getDefault())

    fun occursOn(task: TaskEntity, date: LocalDate): Boolean {
        val anchor = task.scheduledDate
        if (date.isBefore(anchor)) return false

        return when (task.repeatType) {
            RepeatType.NONE -> date == anchor
            RepeatType.DAILY -> true
            RepeatType.WEEKDAYS -> date.dayOfWeek != DayOfWeek.SATURDAY && date.dayOfWeek != DayOfWeek.SUNDAY
            RepeatType.WEEKENDS -> date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            RepeatType.WEEKLY -> {
                if (task.repeatDaysMask == 0) {
                    date.dayOfWeek == anchor.dayOfWeek
                } else {
                    RepeatDaysMask.contains(task.repeatDaysMask, date.dayOfWeek)
                }
            }
            RepeatType.MONTHLY -> {
                val targetDay = minOf(anchor.dayOfMonth, date.lengthOfMonth())
                date.dayOfMonth == targetDay
            }
        }
    }

    fun plannedDurationMs(startTimeMinutes: Int, endTimeMinutes: Int): Long {
        val diffMinutes = when {
            endTimeMinutes > startTimeMinutes -> endTimeMinutes - startTimeMinutes
            endTimeMinutes < startTimeMinutes -> (MINUTES_PER_DAY - startTimeMinutes) + endTimeMinutes
            else -> 0
        }
        return if (diffMinutes > 0) diffMinutes * MS_PER_MINUTE else DEFAULT_DURATION_MS
    }

    /**
     * Productive / active elapsed time (alias of elapsedMs for backward compatibility).
     */
    fun elapsedMs(session: TaskSessionEntity?, nowEpochMs: Long): Long =
        productiveMs(session, nowEpochMs)

    fun productiveMs(session: TaskSessionEntity?, nowEpochMs: Long): Long {
        if (session == null) return 0L
        return when (session.status) {
            TaskStatus.NOT_STARTED -> 0L
            TaskStatus.IN_PROGRESS -> {
                val resumedAt = session.lastResumedAtEpochMs ?: nowEpochMs
                val runningDelta = (nowEpochMs - resumedAt).coerceAtLeast(0L)
                session.accumulatedElapsedMs.coerceAtLeast(0L) + runningDelta
            }
            TaskStatus.PAUSED, TaskStatus.COMPLETED -> session.accumulatedElapsedMs.coerceAtLeast(0L)
        }
    }

    fun idleMs(session: TaskSessionEntity?, nowEpochMs: Long): Long {
        if (session == null) return 0L
        val baseIdle = session.accumulatedIdleMs.coerceAtLeast(0L)
        return when (session.status) {
            TaskStatus.PAUSED -> {
                val pausedAt = session.lastPausedAtEpochMs ?: nowEpochMs
                val idleDelta = (nowEpochMs - pausedAt).coerceAtLeast(0L)
                baseIdle + idleDelta
            }
            TaskStatus.IN_PROGRESS, TaskStatus.COMPLETED -> baseIdle
            TaskStatus.NOT_STARTED -> 0L
        }
    }

    fun focusEfficiencyPercent(session: TaskSessionEntity?, nowEpochMs: Long): Int? {
        val productive = productiveMs(session, nowEpochMs)
        val idle = idleMs(session, nowEpochMs)
        val total = productive + idle
        if (total <= 0L) return null
        return ((productive * 100L) / total).toInt().coerceIn(0, 100)
    }

    fun progressFraction(task: TaskEntity, session: TaskSessionEntity?, nowEpochMs: Long): Float {
        if (session == null) return 0f
        if (task.taskType == TaskType.SIMPLE) {
            return if (session.status == TaskStatus.COMPLETED) 1f else 0f
        }
        return when (session.status) {
            TaskStatus.NOT_STARTED -> 0f
            TaskStatus.COMPLETED -> 1f
            TaskStatus.IN_PROGRESS, TaskStatus.PAUSED -> {
                val planned = plannedDurationMs(task.startTimeMinutes, task.endTimeMinutes)
                if (planned <= 0L) 0f
                else (productiveMs(session, nowEpochMs).toFloat() / planned.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    fun transitionToggleSimpleDone(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        nowEpochMs: Long
    ): TaskSessionEntity {
        val currentlyDone = existing?.status == TaskStatus.COMPLETED
        return if (currentlyDone) {
            TaskSessionEntity(
                taskId = taskId,
                dateEpochDay = dateEpochDay,
                status = TaskStatus.NOT_STARTED,
                accumulatedElapsedMs = 0L,
                lastResumedAtEpochMs = null,
                startedAtEpochMs = null,
                completedAtEpochMs = null,
                accumulatedIdleMs = 0L,
                lastPausedAtEpochMs = null
            )
        } else {
            TaskSessionEntity(
                taskId = taskId,
                dateEpochDay = dateEpochDay,
                status = TaskStatus.COMPLETED,
                accumulatedElapsedMs = 0L,
                lastResumedAtEpochMs = null,
                startedAtEpochMs = nowEpochMs,
                completedAtEpochMs = nowEpochMs,
                accumulatedIdleMs = 0L,
                lastPausedAtEpochMs = null
            )
        }
    }

    fun transitionStart(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        nowEpochMs: Long
    ): TaskSessionEntity {
        return when (existing?.status) {
            TaskStatus.IN_PROGRESS -> existing
            TaskStatus.PAUSED -> transitionResume(taskId, dateEpochDay, existing, nowEpochMs)
            TaskStatus.NOT_STARTED, TaskStatus.COMPLETED, null -> TaskSessionEntity(
                taskId = taskId,
                dateEpochDay = dateEpochDay,
                status = TaskStatus.IN_PROGRESS,
                accumulatedElapsedMs = 0L,
                lastResumedAtEpochMs = nowEpochMs,
                startedAtEpochMs = nowEpochMs,
                completedAtEpochMs = null,
                accumulatedIdleMs = 0L,
                lastPausedAtEpochMs = null
            )
        }
    }

    fun transitionPause(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        nowEpochMs: Long
    ): TaskSessionEntity {
        if (existing == null || existing.status != TaskStatus.IN_PROGRESS) {
            return existing ?: TaskSessionEntity(
                taskId = taskId,
                dateEpochDay = dateEpochDay,
                status = TaskStatus.NOT_STARTED
            )
        }
        val totalProductive = productiveMs(existing, nowEpochMs)
        return existing.copy(
            status = TaskStatus.PAUSED,
            accumulatedElapsedMs = totalProductive,
            lastResumedAtEpochMs = null,
            lastPausedAtEpochMs = nowEpochMs
        )
    }

    fun transitionResume(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        nowEpochMs: Long
    ): TaskSessionEntity {
        return when (existing?.status) {
            TaskStatus.PAUSED -> {
                val totalIdle = idleMs(existing, nowEpochMs)
                existing.copy(
                    status = TaskStatus.IN_PROGRESS,
                    lastResumedAtEpochMs = nowEpochMs,
                    accumulatedIdleMs = totalIdle,
                    lastPausedAtEpochMs = null
                )
            }
            TaskStatus.IN_PROGRESS -> existing
            TaskStatus.COMPLETED -> TaskSessionEntity(
                taskId = taskId,
                dateEpochDay = dateEpochDay,
                status = TaskStatus.IN_PROGRESS,
                accumulatedElapsedMs = 0L,
                lastResumedAtEpochMs = nowEpochMs,
                startedAtEpochMs = nowEpochMs,
                completedAtEpochMs = null,
                accumulatedIdleMs = 0L,
                lastPausedAtEpochMs = null
            )
            TaskStatus.NOT_STARTED, null -> transitionStart(taskId, dateEpochDay, existing, nowEpochMs)
        }
    }

    fun transitionEnd(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        nowEpochMs: Long
    ): TaskSessionEntity {
        val totalProductive = productiveMs(existing, nowEpochMs)
        val totalIdle = idleMs(existing, nowEpochMs)
        return TaskSessionEntity(
            taskId = taskId,
            dateEpochDay = dateEpochDay,
            status = TaskStatus.COMPLETED,
            accumulatedElapsedMs = totalProductive,
            lastResumedAtEpochMs = null,
            startedAtEpochMs = existing?.startedAtEpochMs ?: nowEpochMs,
            completedAtEpochMs = nowEpochMs,
            accumulatedIdleMs = totalIdle,
            lastPausedAtEpochMs = null
        )
    }

    fun transitionLogManualTime(
        taskId: Long,
        dateEpochDay: Long,
        existing: TaskSessionEntity?,
        addProductiveMs: Long,
        addIdleMs: Long,
        nowEpochMs: Long
    ): TaskSessionEntity {
        val safeProd = addProductiveMs.coerceAtLeast(0L)
        val safeIdle = addIdleMs.coerceAtLeast(0L)
        val base = existing ?: TaskSessionEntity(
            taskId = taskId,
            dateEpochDay = dateEpochDay,
            status = TaskStatus.PAUSED,
            startedAtEpochMs = nowEpochMs
        )
        val nextStatus = if (base.status == TaskStatus.NOT_STARTED && (safeProd > 0L || safeIdle > 0L)) {
            TaskStatus.PAUSED
        } else {
            base.status
        }
        return base.copy(
            status = nextStatus,
            accumulatedElapsedMs = (base.accumulatedElapsedMs + safeProd).coerceAtLeast(0L),
            accumulatedIdleMs = (base.accumulatedIdleMs + safeIdle).coerceAtLeast(0L),
            startedAtEpochMs = base.startedAtEpochMs ?: nowEpochMs
        )
    }

    fun computeDayIndicator(occurrences: List<TaskOccurrence>): CalendarDayIndicator {
        if (occurrences.isEmpty()) return CalendarDayIndicator.NONE
        if (occurrences.all { it.status == TaskStatus.COMPLETED }) return CalendarDayIndicator.COMPLETED
        if (occurrences.any { it.status == TaskStatus.IN_PROGRESS || it.status == TaskStatus.PAUSED }) {
            return CalendarDayIndicator.IN_PROGRESS
        }
        return CalendarDayIndicator.SCHEDULED
    }

    fun encodeReminderMinutes(minutes: Collection<Int>): String =
        minutes
            .filter { it in 0 until MINUTES_PER_DAY }
            .distinct()
            .sorted()
            .joinToString(",")

    fun parseReminderMinutes(csv: String): List<Int> =
        csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0 until MINUTES_PER_DAY }
            .distinct()
            .sorted()

    /**
     * Computes the next future epoch millisecond at which [reminderMinute] should fire for [task].
     * Returns null if no occurrence exists within the next [lookaheadDays] days.
     */
    fun nextReminderEpochMs(
        task: TaskEntity,
        reminderMinute: Int,
        now: ZonedDateTime,
        lookaheadDays: Int = 31
    ): Long? {
        val normalized = reminderMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        val targetTime = LocalTime.of(normalized / 60, normalized % 60)
        val startDate = if (now.toLocalDate().isBefore(task.scheduledDate)) {
            task.scheduledDate
        } else {
            now.toLocalDate()
        }

        val zone: ZoneId = now.zone
        for (offset in 0L..lookaheadDays.toLong()) {
            val candidateDate = startDate.plusDays(offset)
            if (!occursOn(task, candidateDate)) continue
            val candidateDateTime = ZonedDateTime.of(candidateDate, targetTime, zone)
            if (candidateDateTime.isAfter(now)) {
                return candidateDateTime.toInstant().toEpochMilli()
            }
        }
        return null
    }

    fun nextDailyTriggerEpochMs(minuteOfDay: Int, now: ZonedDateTime): Long {
        val normalized = minuteOfDay.coerceIn(0, MINUTES_PER_DAY - 1)
        val targetTime = LocalTime.of(normalized / 60, normalized % 60)
        val todayCandidate = ZonedDateTime.of(now.toLocalDate(), targetTime, now.zone)
        val next = if (todayCandidate.isAfter(now)) todayCandidate else todayCandidate.plusDays(1)
        return next.toInstant().toEpochMilli()
    }

    fun buildDailySummaryNotification(
        tasks: List<TaskOccurrence>,
        userFirstName: String? = null
    ): Pair<String, String> {
        val greeting = if (!userFirstName.isNullOrBlank()) "Good morning, $userFirstName!" else "Your DayPulse Summary"
        if (tasks.isEmpty()) {
            return greeting to "You have no tasks scheduled today. Tap to plan your day."
        }

        val simpleCount = tasks.count { it.isSimple }
        val complexCount = tasks.count { it.isComplex }
        val breakdown = buildList {
            if (simpleCount > 0) add("$simpleCount simple")
            if (complexCount > 0) add("$complexCount complex")
        }.joinToString(", ")

        val title = "$greeting • ${tasks.size} task${if (tasks.size == 1) "" else "s"} today ($breakdown)"
        val lines = tasks.take(5).map { occ ->
            val timeLabel = formatTime(occ.task.startTimeMinutes)
            "• ${occ.task.title} (${occ.task.normalizedLabel}, $timeLabel)"
        }
        val extraCount = tasks.size - lines.size
        val body = buildString {
            append(lines.joinToString("\n"))
            if (extraCount > 0) {
                append("\n+ $extraCount more task${if (extraCount == 1) "" else "s"} — tap to view Today")
            }
        }
        return title to body
    }

    fun formatTime(minutes: Int): String {
        val normalized = minutes.coerceIn(0, MINUTES_PER_DAY - 1)
        return LocalTime.of(normalized / 60, normalized % 60).format(timeFormatter)
    }

    fun formatCompactTime(minutes: Int): String {
        val normalized = minutes.coerceIn(0, MINUTES_PER_DAY - 1)
        return LocalTime.of(normalized / 60, normalized % 60).format(compactTimeFormatter)
    }

    fun formatTimeRange(startMinutes: Int, endMinutes: Int): String =
        "${formatTime(startMinutes)} – ${formatTime(endMinutes)}"

    fun formatCompactTimeRange(startMinutes: Int, endMinutes: Int): String =
        "${formatCompactTime(startMinutes)}–${formatCompactTime(endMinutes)}"

    fun formatDurationVerbose(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> String.format(Locale.getDefault(), "%dh %02dm %02ds", hours, minutes, seconds)
            minutes > 0 -> String.format(Locale.getDefault(), "%dm %02ds", minutes, seconds)
            else -> String.format(Locale.getDefault(), "%ds", seconds)
        }
    }

    fun formatDurationCompact(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun formatPlannedDuration(durationMs: Long): String {
        val totalMinutes = (durationMs / MS_PER_MINUTE).coerceAtLeast(1L)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatRepeatBadge(repeatType: RepeatType, repeatDaysMask: Int): String = when (repeatType) {
        RepeatType.NONE -> "One-time"
        RepeatType.DAILY -> "Daily"
        RepeatType.WEEKDAYS -> "Weekdays"
        RepeatType.WEEKENDS -> "Weekends"
        RepeatType.WEEKLY -> RepeatDaysMask.formatDays(repeatDaysMask)
        RepeatType.MONTHLY -> "Monthly"
    }
}
