/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app

import android.app.Application
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.repository.NoteRepository
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.messaging.ChatAtRestCrypto
import com.daypulse.app.messaging.LocalMessagingManager
import com.daypulse.app.messaging.NearbyMessagingService
import com.daypulse.app.reminder.TaskReminderScheduler
import com.daypulse.app.widget.DayPulseWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DayPulseApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: DayPulseDatabase by lazy {
        DayPulseDatabase.getInstance(this)
    }

    val repository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.labelDao(), this)
    }

    val noteRepository: NoteRepository by lazy {
        NoteRepository(database.noteDao())
    }

    val userPreferences: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this)
    }

    val localMessagingManager: LocalMessagingManager by lazy {
        LocalMessagingManager(
            appContext = this,
            appScope = appScope,
            friendDao = database.friendDao(),
            chatMessageDao = database.chatMessageDao(),
            chatGroupDao = database.chatGroupDao(),
            groupMessageDao = database.groupMessageDao(),
            taskRepository = repository,
            noteRepository = noteRepository,
            userPreferences = userPreferences
        )
    }

    override fun onCreate() {
        super.onCreate()
        ChatAtRestCrypto.init(this)
        ChatMediaStorage.clearDecryptedViewCache(this)
        TaskReminderScheduler.ensureNotificationChannel(this)
        localMessagingManager.ensureMessageNotificationChannel()
        val settings = userPreferences.settings.value
        TaskReminderScheduler.syncDailySummaryAlarm(
            context = this,
            enabled = settings.dailySummaryEnabled,
            timeMinutes = settings.dailySummaryTimeMinutes
        )
        DayPulseWidgetUpdater.triggerAsyncThemeRefresh(this)
        if (settings.account.isSignedIn && settings.account.localMeshEnabled) {
            NearbyMessagingService.start(this)
        }
        appScope.launch {
            repository.ensureDefaultLabels()
        }
    }
}
