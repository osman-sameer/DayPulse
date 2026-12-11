/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskScheduleEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class TaskReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val db = DayPulseDatabase.getInstance(appContext)
                val app = appContext as? DayPulseApp
                val repository = app?.repository
                    ?: TaskRepository(db.taskDao(), db.labelDao(), appContext)
                val userPrefs = app?.userPreferences ?: UserPreferencesRepository(appContext)

                when (action) {
                    TaskReminderScheduler.ACTION_TASK_REMINDER -> {
                        val taskId = intent.getLongExtra(TaskReminderScheduler.EXTRA_TASK_ID, -1L)
                        val reminderMinute = intent.getIntExtra(TaskReminderScheduler.EXTRA_REMINDER_MINUTE, -1)
                        if (taskId > 0L && reminderMinute >= 0) {
                            handleTaskReminder(appContext, repository, userPrefs, taskId, reminderMinute)
                        }
                    }

                    TaskReminderScheduler.ACTION_DAILY_SUMMARY -> {
                        val settings = userPrefs.settings.value
                        if (settings.dailySummaryEnabled) {
                            val todayTasks = repository.getTasksForDateSnapshot(LocalDate.now())
                            TaskReminderScheduler.postDailySummaryNotificationNow(
                                context = appContext,
                                tasks = todayTasks,
                                userFirstName = settings.profile.firstName
                            )
                            // Reschedule for tomorrow at the chosen time
                            TaskReminderScheduler.syncDailySummaryAlarm(
                                context = appContext,
                                enabled = true,
                                timeMinutes = settings.dailySummaryTimeMinutes
                            )
                        }
                    }

                    TaskReminderScheduler.ACTION_MARK_DONE_FROM_NOTIFICATION -> {
                        val taskId = intent.getLongExtra(TaskReminderScheduler.EXTRA_TASK_ID, -1L)
                        val notificationId = intent.getIntExtra(TaskReminderScheduler.EXTRA_NOTIFICATION_ID, -1)
                        if (taskId > 0L) {
                            val task = repository.getTaskById(taskId)
                            val today = LocalDate.now()
                            if (task?.taskType == TaskType.SIMPLE) {
                                repository.markSimpleTaskDone(taskId, today)
                            } else {
                                repository.endTask(taskId, today)
                            }
                        }
                        if (notificationId >= 0) {
                            NotificationManagerCompat.from(appContext).cancel(notificationId)
                        }
                    }

                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        TaskReminderScheduler.rescheduleAll(appContext, db.taskDao().getAllTasks())
                        val settings = userPrefs.settings.value
                        TaskReminderScheduler.syncDailySummaryAlarm(
                            context = appContext,
                            enabled = settings.dailySummaryEnabled,
                            timeMinutes = settings.dailySummaryTimeMinutes
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleTaskReminder(
        context: Context,
        repository: TaskRepository,
        userPrefs: UserPreferencesRepository,
        taskId: Long,
        reminderMinute: Int
    ) {
        val task = repository.getTaskById(taskId) ?: return
        val today = LocalDate.now()
        val session = repository.getSessionSnapshot(taskId, today)
        val alreadyCompleted = session?.status == TaskStatus.COMPLETED

        if (!alreadyCompleted && TaskReminderScheduler.canPostNotifications(context)) {
            val sounds = userPrefs.settings.value.notificationSounds
            NotificationSoundManager.ensureChannels(context, sounds)
            val channelId = NotificationSoundManager.activityChannelId(sounds)
            val notificationId = TaskReminderScheduler.notificationIdFor(taskId, reminderMinute)

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_TODAY)
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val markDoneIntent = Intent(context, TaskReminderReceiver::class.java).apply {
                action = TaskReminderScheduler.ACTION_MARK_DONE_FROM_NOTIFICATION
                putExtra(TaskReminderScheduler.EXTRA_TASK_ID, taskId)
                putExtra(TaskReminderScheduler.EXTRA_NOTIFICATION_ID, notificationId)
            }
            val markDonePendingIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 1_000_000,
                markDoneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val formattedTime = TaskScheduleEngine.formatTime(reminderMinute)
            val contentText = buildString {
                append(task.normalizedLabel)
                append(" • ")
                append(formattedTime)
                if (task.description.isNotBlank() && task.description != task.title) {
                    append(" — ")
                    append(task.description)
                }
            }

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notif_daypulse)
                .setSubText("⏰ Task Reminder")
                .setColor(0xFFF59F00.toInt())
                .setContentTitle(task.title)
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openAppPendingIntent)
                .addAction(R.drawable.ic_widget_check, "Mark Done", markDonePendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }

        TaskReminderScheduler.scheduleRemindersForTask(context, task)
    }
}
