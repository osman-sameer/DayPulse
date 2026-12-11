/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app

import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.local.TaskSessionEntity
import com.daypulse.app.data.model.CustomThemePreset
import com.daypulse.app.data.model.RepeatDaysMask
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.data.model.ThemeSettingsReducer
import com.daypulse.app.data.model.UserProfile
import com.daypulse.app.data.model.UserSettings
import com.daypulse.app.domain.CalendarDayIndicator
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class TaskScheduleEngineTest {

    @Test
    fun `one-time task occurs only on scheduled date`() {
        val date = LocalDate.of(2026, 11, 19)
        val task = sampleTask(date = date, repeatType = RepeatType.NONE)

        assertFalse(TaskScheduleEngine.occursOn(task, date.minusDays(1)))
        assertTrue(TaskScheduleEngine.occursOn(task, date))
        assertFalse(TaskScheduleEngine.occursOn(task, date.plusDays(1)))
    }

    @Test
    fun `daily task occurs on and after anchor date`() {
        val anchor = LocalDate.of(2026, 11, 19)
        val task = sampleTask(date = anchor, repeatType = RepeatType.DAILY)

        assertFalse(TaskScheduleEngine.occursOn(task, anchor.minusDays(1)))
        assertTrue(TaskScheduleEngine.occursOn(task, anchor))
        assertTrue(TaskScheduleEngine.occursOn(task, anchor.plusDays(30)))
    }

    @Test
    fun `weekdays and weekends rules match expected days`() {
        val monday = LocalDate.of(2026, 11, 16)
        val saturday = LocalDate.of(2026, 11, 21)
        val weekdayTask = sampleTask(date = monday, repeatType = RepeatType.WEEKDAYS)
        val weekendTask = sampleTask(date = monday, repeatType = RepeatType.WEEKENDS)

        assertTrue(TaskScheduleEngine.occursOn(weekdayTask, monday))
        assertFalse(TaskScheduleEngine.occursOn(weekdayTask, saturday))

        assertFalse(TaskScheduleEngine.occursOn(weekendTask, monday))
        assertTrue(TaskScheduleEngine.occursOn(weekendTask, saturday))
    }

    @Test
    fun `weekly custom mask matches selected days`() {
        val anchor = LocalDate.of(2026, 11, 16)
        val mask = RepeatDaysMask.bitFor(DayOfWeek.MONDAY) or RepeatDaysMask.bitFor(DayOfWeek.WEDNESDAY)
        val task = sampleTask(date = anchor, repeatType = RepeatType.WEEKLY, repeatDaysMask = mask)

        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 11, 16)))
        assertFalse(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 11, 17)))
        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 11, 18)))
        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 11, 23)))
    }

    @Test
    fun `monthly task clamps to end of shorter month`() {
        val anchor = LocalDate.of(2026, 1, 31)
        val task = sampleTask(date = anchor, repeatType = RepeatType.MONTHLY)

        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 1, 31)))
        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 2, 28)))
        assertFalse(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 2, 27)))
        assertTrue(TaskScheduleEngine.occursOn(task, LocalDate.of(2026, 3, 31)))
    }

    @Test
    fun `planned duration handles normal overnight and equal times`() {
        assertEquals(60 * 60_000L, TaskScheduleEngine.plannedDurationMs(9 * 60, 10 * 60))
        assertEquals(120 * 60_000L, TaskScheduleEngine.plannedDurationMs(23 * 60, 1 * 60))
        assertEquals(30 * 60_000L, TaskScheduleEngine.plannedDurationMs(9 * 60, 9 * 60))
    }

    @Test
    fun `simple task toggles cleanly between not started and completed`() {
        val date = LocalDate.of(2026, 11, 19)
        val epochDay = date.toEpochDay()
        val simpleTask = sampleTask(date = date, taskType = TaskType.SIMPLE)

        val done = TaskScheduleEngine.transitionToggleSimpleDone(simpleTask.id, epochDay, null, 1_000L)
        assertEquals(TaskStatus.COMPLETED, done.status)
        assertEquals(1.0f, TaskScheduleEngine.progressFraction(simpleTask, done, 2_000L), 0.001f)

        val undone = TaskScheduleEngine.transitionToggleSimpleDone(simpleTask.id, epochDay, done, 3_000L)
        assertEquals(TaskStatus.NOT_STARTED, undone.status)
        assertEquals(0.0f, TaskScheduleEngine.progressFraction(simpleTask, undone, 4_000L), 0.001f)
    }

    @Test
    fun `complex task tracks productive time idle time and focus efficiency across pause and resume`() {
        val date = LocalDate.of(2026, 11, 19)
        val epochDay = date.toEpochDay()
        val task = sampleTask(date = date, startMin = 9 * 60, endMin = 10 * 60, taskType = TaskType.COMPLEX)

        // Start at t = 1_000_000
        val started = TaskScheduleEngine.transitionStart(task.id, epochDay, null, 1_000_000L)
        assertEquals(TaskStatus.IN_PROGRESS, started.status)
        assertEquals(0.25f, TaskScheduleEngine.progressFraction(task, started, 1_900_000L), 0.001f)
        assertEquals(0L, TaskScheduleEngine.idleMs(started, 1_900_000L))

        // Pause after 15 minutes (900_000 ms productive) -> begins tracking idle time
        val paused = TaskScheduleEngine.transitionPause(task.id, epochDay, started, 1_900_000L)
        assertEquals(TaskStatus.PAUSED, paused.status)
        assertNull(paused.lastResumedAtEpochMs)
        assertEquals(1_900_000L, paused.lastPausedAtEpochMs)
        assertEquals(900_000L, paused.accumulatedElapsedMs)

        // 5 minutes later (300_000 ms) while paused -> productive stays 15m, idle is 5m, focus is 75%
        assertEquals(900_000L, TaskScheduleEngine.productiveMs(paused, 2_200_000L))
        assertEquals(300_000L, TaskScheduleEngine.idleMs(paused, 2_200_000L))
        assertEquals(75, TaskScheduleEngine.focusEfficiencyPercent(paused, 2_200_000L))

        // Resume at t = 2_200_000 -> flushes 5m idle, resumes productive tracking
        val resumed = TaskScheduleEngine.transitionResume(task.id, epochDay, paused, 2_200_000L)
        assertEquals(TaskStatus.IN_PROGRESS, resumed.status)
        assertNull(resumed.lastPausedAtEpochMs)
        assertEquals(300_000L, resumed.accumulatedIdleMs)

        // Run for another 15 minutes (total 30m productive, 5m idle)
        assertEquals(1_800_000L, TaskScheduleEngine.productiveMs(resumed, 3_100_000L))
        assertEquals(300_000L, TaskScheduleEngine.idleMs(resumed, 3_100_000L))
        assertEquals(0.50f, TaskScheduleEngine.progressFraction(task, resumed, 3_100_000L), 0.001f)

        // End at t = 3_100_000 -> locks productive (30m) & idle (5m), progress = 100%
        val ended = TaskScheduleEngine.transitionEnd(task.id, epochDay, resumed, 3_100_000L)
        assertEquals(TaskStatus.COMPLETED, ended.status)
        assertEquals(1_800_000L, ended.accumulatedElapsedMs)
        assertEquals(300_000L, ended.accumulatedIdleMs)
        assertEquals(1.0f, TaskScheduleEngine.progressFraction(task, ended, 9_000_000L), 0.001f)
    }

    @Test
    fun `manual time logging adds productive and idle durations cleanly`() {
        val date = LocalDate.of(2026, 11, 19)
        val epochDay = date.toEpochDay()
        val logged = TaskScheduleEngine.transitionLogManualTime(
            taskId = 7L,
            dateEpochDay = epochDay,
            existing = null,
            addProductiveMs = 20 * 60_000L,
            addIdleMs = 5 * 60_000L,
            nowEpochMs = 1_000L
        )
        assertEquals(TaskStatus.PAUSED, logged.status)
        assertEquals(20 * 60_000L, logged.accumulatedElapsedMs)
        assertEquals(5 * 60_000L, logged.accumulatedIdleMs)
        assertEquals(80, TaskScheduleEngine.focusEfficiencyPercent(logged, 1_000L))
    }

    @Test
    fun `reminder encoding parsing and next trigger calculation work for multiple reminders`() {
        val csv = TaskScheduleEngine.encodeReminderMinutes(listOf(20 * 60, 8 * 60, 13 * 60, 8 * 60, -5, 1500))
        assertEquals("480,780,1200", csv)
        assertEquals(listOf(480, 780, 1200), TaskScheduleEngine.parseReminderMinutes(csv))

        val date = LocalDate.of(2026, 11, 19)
        val dailyTask = sampleTask(date = date, repeatType = RepeatType.DAILY, taskType = TaskType.SIMPLE)
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 11, 19, 10, 0, 0, 0, zone)

        // 8:00 AM already passed today -> schedules for tomorrow 8:00 AM
        val nextMorning = TaskScheduleEngine.nextReminderEpochMs(dailyTask, 8 * 60, now)
        assertNotNull(nextMorning)
        val expectedTomorrow = ZonedDateTime.of(2026, 11, 20, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedTomorrow, nextMorning)

        // 1:00 PM still ahead today -> schedules for today 1:00 PM
        val nextNoon = TaskScheduleEngine.nextReminderEpochMs(dailyTask, 13 * 60, now)
        val expectedToday = ZonedDateTime.of(2026, 11, 19, 13, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedToday, nextNoon)
    }

    @Test
    fun `calendar indicator prioritizes completed and in progress states`() {
        val date = LocalDate.of(2026, 11, 19)
        val task = sampleTask(date = date)

        assertEquals(CalendarDayIndicator.NONE, TaskScheduleEngine.computeDayIndicator(emptyList()))

        val notStarted = TaskOccurrence(task, date, null)
        val inProgress = TaskOccurrence(
            task,
            date,
            TaskSessionEntity(task.id, date.toEpochDay(), TaskStatus.IN_PROGRESS)
        )
        val completed = TaskOccurrence(
            task,
            date,
            TaskSessionEntity(task.id, date.toEpochDay(), TaskStatus.COMPLETED)
        )

        assertEquals(CalendarDayIndicator.SCHEDULED, TaskScheduleEngine.computeDayIndicator(listOf(notStarted)))
        assertEquals(CalendarDayIndicator.IN_PROGRESS, TaskScheduleEngine.computeDayIndicator(listOf(notStarted, inProgress)))
        assertEquals(CalendarDayIndicator.COMPLETED, TaskScheduleEngine.computeDayIndicator(listOf(completed)))
    }

    @Test
    fun `user profile calculates age from birthday and derives initials`() {
        val today = LocalDate.of(2026, 11, 19)
        val profileBeforeBday = UserProfile(
            name = "Alex Morgan",
            birthdayEpochDay = LocalDate.of(1996, 12, 1).toEpochDay()
        )
        assertEquals("AM", profileBeforeBday.initials)
        assertEquals("Alex", profileBeforeBday.firstName)
        assertEquals(29, profileBeforeBday.resolvedAge(today))

        val profileAfterBday = UserProfile(
            name = "Sam",
            birthdayEpochDay = LocalDate.of(1996, 5, 10).toEpochDay()
        )
        assertEquals("SA", profileAfterBday.initials)
        assertEquals(30, profileAfterBday.resolvedAge(today))

        val manualAgeProfile = UserProfile(name = "", manualAge = 34)
        assertEquals("DP", manualAgeProfile.initials)
        assertEquals(34, manualAgeProfile.resolvedAge(today))
    }

    @Test
    fun `custom themes support up to 4 user created themes default selection and safe deletion`() {
        var settings = UserSettings()
        assertTrue(settings.canCreateMoreThemes)

        for (i in 1..4) {
            val updated = ThemeSettingsReducer.addUserTheme(
                current = settings,
                name = "Theme $i",
                primaryArgb = 0xFF112233.toInt() + i,
                secondaryArgb = 0xFF445566.toInt() + i,
                tertiaryArgb = 0xFF778899.toInt() + i,
                saveAsDefault = (i == 2),
                generatedId = "custom_$i"
            )
            assertNotNull(updated)
            settings = updated!!
        }

        // All 4 created, marked as user created, and 5th is rejected
        assertEquals(4, settings.userThemes.size)
        assertTrue(settings.userThemes.all { it.isUserCreated })
        assertFalse(settings.canCreateMoreThemes)
        assertEquals("custom_4", settings.activeThemeId)
        assertEquals("custom_2", settings.defaultThemeId)
        assertNull(
            ThemeSettingsReducer.addUserTheme(
                current = settings,
                name = "Theme 5",
                primaryArgb = 0xFF000000.toInt(),
                secondaryArgb = 0xFF111111.toInt(),
                tertiaryArgb = 0xFF222222.toInt(),
                saveAsDefault = false
            )
        )

        // Deleting active theme falls back to saved default theme (custom_2)
        settings = ThemeSettingsReducer.deleteUserTheme(settings, "custom_4")
        assertEquals(3, settings.userThemes.size)
        assertTrue(settings.canCreateMoreThemes)
        assertEquals("custom_2", settings.activeThemeId)
        assertEquals("custom_2", settings.defaultThemeId)

        // Deleting default theme falls back to built-in classic
        settings = ThemeSettingsReducer.deleteUserTheme(settings, "custom_2")
        assertEquals(CustomThemePreset.BUILTIN_CLASSIC_ID, settings.defaultThemeId)
        assertEquals(CustomThemePreset.BUILTIN_CLASSIC_ID, settings.activeThemeId)
    }

    @Test
    fun `daily summary trigger schedules today if ahead and tomorrow if passed`() {
        val zone = ZoneId.of("UTC")
        val morningNow = ZonedDateTime.of(2026, 11, 19, 7, 30, 0, 0, zone)
        val atEightAmToday = ZonedDateTime.of(2026, 11, 19, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(atEightAmToday, TaskScheduleEngine.nextDailyTriggerEpochMs(8 * 60, morningNow))

        val afternoonNow = ZonedDateTime.of(2026, 11, 19, 14, 0, 0, 0, zone)
        val atEightAmTomorrow = ZonedDateTime.of(2026, 11, 20, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(atEightAmTomorrow, TaskScheduleEngine.nextDailyTriggerEpochMs(8 * 60, afternoonNow))
    }

    @Test
    fun `daily summary notification summarizes simple and complex tasks cleanly`() {
        val date = LocalDate.of(2026, 11, 19)
        val simple = TaskOccurrence(
            sampleTask(id = 1L, date = date, taskType = TaskType.SIMPLE).copy(title = "Take Meds", label = "Health"),
            date,
            null
        )
        val complex = TaskOccurrence(
            sampleTask(id = 2L, date = date, taskType = TaskType.COMPLEX).copy(title = "Deep Work", label = "Work"),
            date,
            null
        )
        val (title, body) = TaskScheduleEngine.buildDailySummaryNotification(listOf(simple, complex), "Alex")
        assertTrue(title.contains("Alex"))
        assertTrue(title.contains("2 tasks today"))
        assertTrue(title.contains("1 simple, 1 complex"))
        assertTrue(body.contains("Take Meds"))
        assertTrue(body.contains("Deep Work"))

        val (emptyTitle, emptyBody) = TaskScheduleEngine.buildDailySummaryNotification(emptyList(), null)
        assertTrue(emptyTitle.contains("DayPulse"))
        assertTrue(emptyBody.contains("no tasks scheduled"))
    }

    private fun sampleTask(
        id: Long = 1L,
        date: LocalDate = LocalDate.of(2026, 11, 19),
        startMin: Int = 9 * 60,
        endMin: Int = 10 * 60,
        repeatType: RepeatType = RepeatType.NONE,
        repeatDaysMask: Int = 0,
        taskType: TaskType = TaskType.COMPLEX
    ): TaskEntity = TaskEntity(
        id = id,
        title = "Sample",
        description = "Sample description",
        scheduledDateEpochDay = date.toEpochDay(),
        startTimeMinutes = startMin,
        endTimeMinutes = endMin,
        repeatType = repeatType,
        repeatDaysMask = repeatDaysMask,
        taskType = taskType
    )
}
