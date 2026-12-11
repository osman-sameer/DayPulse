/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.daypulse.app.DayPulseApp
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.repository.TaskRepository
import java.time.LocalDate

class TaskWidgetActionCallback : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val taskId = parameters[TASK_ID_KEY] ?: return
        val actionType = parameters[ACTION_TYPE_KEY] ?: return
        val db = DayPulseDatabase.getInstance(context)
        val repository = (context.applicationContext as? DayPulseApp)?.repository
            ?: TaskRepository(db.taskDao(), db.labelDao(), context.applicationContext)

        val today = LocalDate.now()
        when (actionType) {
            ACTION_TOGGLE_DONE -> repository.toggleSimpleTaskDone(taskId, today)
            ACTION_START -> repository.startTask(taskId, today)
            ACTION_PAUSE -> repository.pauseTask(taskId, today)
            ACTION_RESUME -> repository.resumeTask(taskId, today)
            ACTION_END -> repository.endTask(taskId, today)
        }
    }

    companion object {
        val TASK_ID_KEY = ActionParameters.Key<Long>("task_id")
        val ACTION_TYPE_KEY = ActionParameters.Key<String>("action_type")

        const val ACTION_TOGGLE_DONE = "TOGGLE_DONE"
        const val ACTION_START = "START"
        const val ACTION_PAUSE = "PAUSE"
        const val ACTION_RESUME = "RESUME"
        const val ACTION_END = "END"
    }
}

class RefreshWidgetActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val db = DayPulseDatabase.getInstance(context)
        val repository = (context.applicationContext as? DayPulseApp)?.repository
            ?: TaskRepository(db.taskDao(), db.labelDao(), context.applicationContext)
        val hasActive = repository.hasActiveTasksToday()
        DayPulseWidgetUpdater.updateAllAndSchedule(context, hasActive)
    }
}
