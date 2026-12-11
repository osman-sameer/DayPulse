/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.content.Context
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

object WidgetPrefsKeys {
    val BOUND_TASK_ID = longPreferencesKey("bound_task_id")
    val REFRESH_TIMESTAMP = longPreferencesKey("refresh_timestamp")
}

object WidgetBindingStore {

    private const val PREFS_NAME = "daypulse_widget_bindings"
    private const val KEY_PREFIX = "widget_task_"

    private val versionFlow = MutableStateFlow(0L)

    fun bindTask(context: Context, appWidgetId: Int, taskId: Long) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("$KEY_PREFIX$appWidgetId", taskId)
            .commit()
        versionFlow.value = versionFlow.value + 1L
    }

    fun getTaskId(context: Context, appWidgetId: Int): Long? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$KEY_PREFIX$appWidgetId"
        return if (prefs.contains(key)) prefs.getLong(key, -1L).takeIf { it > 0L } else null
    }

    fun observeTaskId(context: Context, appWidgetId: Int): Flow<Long?> {
        val appCtx = context.applicationContext
        return versionFlow
            .map { getTaskId(appCtx, appWidgetId) }
            .distinctUntilChanged()
    }

    fun clearBinding(context: Context, appWidgetId: Int) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_PREFIX$appWidgetId")
            .commit()
        versionFlow.value = versionFlow.value + 1L
    }
}
