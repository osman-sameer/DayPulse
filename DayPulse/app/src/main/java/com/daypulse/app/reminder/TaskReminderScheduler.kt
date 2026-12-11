/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.model.NotificationSoundSettings
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import java.time.ZonedDateTime

object TaskReminderScheduler {

    const val CHANNEL_ID = "daypulse_task_reminders"
    const val CHANNEL_DAILY_SUMMARY = "daypulse_daily_summary"
    const val ACTION_TASK_REMINDER = "com.daypulse.app.ACTION_TASK_REMINDER"
    const val ACTION_DAILY_SUMMARY = "com.daypulse.app.ACTION_DAILY_SUMMARY"
    const val ACTION_MARK_DONE_FROM_NOTIFICATION = "com.daypulse.app.ACTION_MARK_DONE_FROM_NOTIFICATION"

    const val EXTRA_TASK_ID = "extra_task_id"
    const val EXTRA_REMINDER_MINUTE = "extra_reminder_minute"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private const val DAILY_SUMMARY_REQUEST_CODE = 88001
    private const val DAILY_SUMMARY_NOTIFICATION_ID = 88002

    fun ensureNotificationChannel(context: Context) {
        val sounds = resolveSoundSettings(context)
        NotificationSoundManager.ensureChannels(context.applicationContext, sounds)
    }

    private fun resolveSoundSettings(context: Context): NotificationSoundSettings {
        val app = context.applicationContext as? DayPulseApp
        return app?.userPreferences?.settings?.value?.notificationSounds
            ?: UserPreferencesRepository(context.applicationContext).settings.value.notificationSounds
    }

    fun scheduleRemindersForTask(context: Context, task: TaskEntity) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = ZonedDateTime.now()
        task.reminderTimesMinutes.forEach { minute ->
            val triggerAt = TaskScheduleEngine.nextReminderEpochMs(task, minute, now)
            val pendingIntent = buildReminderPendingIntent(context, task.id, minute)
            if (triggerAt != null) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.cancel(pendingIntent)
            }
        }
    }

    fun cancelRemindersForTask(context: Context, task: TaskEntity) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        task.reminderTimesMinutes.forEach { minute ->
            alarmManager.cancel(buildReminderPendingIntent(context, task.id, minute))
        }
    }

    fun rescheduleAll(context: Context, tasks: List<TaskEntity>) {
        ensureNotificationChannel(context)
        tasks.forEach { task ->
            if (task.reminderTimesMinutes.isNotEmpty()) {
                scheduleRemindersForTask(context, task)
            }
        }
    }

    fun syncDailySummaryAlarm(context: Context, enabled: Boolean, timeMinutes: Int) {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildDailySummaryPendingIntent(appContext)

        if (!enabled) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val triggerAt = TaskScheduleEngine.nextDailyTriggerEpochMs(timeMinutes, ZonedDateTime.now())
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            pendingIntent
        )
    }

    fun postDailySummaryNotificationNow(
        context: Context,
        tasks: List<TaskOccurrence>,
        userFirstName: String?
    ): Boolean {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return false
        val sounds = resolveSoundSettings(appContext)
        NotificationSoundManager.ensureChannels(appContext, sounds)
        val activityChannelId = NotificationSoundManager.activityChannelId(sounds)

        val (title, body) = TaskScheduleEngine.buildDailySummaryNotification(tasks, userFirstName)
        val openTodayIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_TODAY)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            DAILY_SUMMARY_NOTIFICATION_ID,
            openTodayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, activityChannelId)
            .setSmallIcon(R.drawable.ic_notif_daypulse)
            .setSubText("🌅 Daily Task Summary")
            .setColor(0xFF0CA678.toInt())
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        NotificationManagerCompat.from(appContext).notify(DAILY_SUMMARY_NOTIFICATION_ID, notification)
        return true
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun notificationIdFor(taskId: Long, reminderMinute: Int): Int {
        val hash = (taskId * 31L + reminderMinute.toLong()) and 0x7FFFFFFFL
        return (10_000 + (hash % 500_000L)).toInt()
    }

    private fun buildReminderPendingIntent(
        context: Context,
        taskId: Long,
        reminderMinute: Int
    ): PendingIntent {
        val intent = Intent(context.applicationContext, TaskReminderReceiver::class.java).apply {
            action = ACTION_TASK_REMINDER
            putExtra(EXTRA_TASK_ID, taskId)
            putExtra(EXTRA_REMINDER_MINUTE, reminderMinute)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            notificationIdFor(taskId, reminderMinute),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildDailySummaryPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, TaskReminderReceiver::class.java).apply {
            action = ACTION_DAILY_SUMMARY
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            DAILY_SUMMARY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
