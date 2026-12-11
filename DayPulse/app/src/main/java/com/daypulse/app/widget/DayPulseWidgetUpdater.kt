/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.daypulse.app.DayPulseApp
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.repository.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object DayPulseWidgetUpdater {

    const val ACTION_REFRESH_WIDGET = "com.daypulse.app.ACTION_REFRESH_WIDGET"
    private const val REFRESH_INTERVAL_MS = 60_000L
    private const val REQUEST_CODE_REFRESH = 4041

    fun triggerAsyncThemeRefresh(context: Context) {
        val appContext = context.applicationContext
        val scope = (appContext as? DayPulseApp)?.appScope ?: CoroutineScope(Dispatchers.IO)
        scope.launch {
            val now = System.currentTimeMillis()
            refreshProvider(appContext, DayPulseWidget(), DayPulseWidget::class.java, now)
            refreshProvider(appContext, SimpleTaskWidget(), SimpleTaskWidget::class.java, now)
            refreshProvider(appContext, ComplexTaskWidget(), ComplexTaskWidget::class.java, now)
        }
    }

    suspend fun updateAllAndSchedule(context: Context, hasActiveTasks: Boolean) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        refreshProvider(appContext, DayPulseWidget(), DayPulseWidget::class.java, now)
        refreshProvider(appContext, SimpleTaskWidget(), SimpleTaskWidget::class.java, now)
        refreshProvider(appContext, ComplexTaskWidget(), ComplexTaskWidget::class.java, now)
        syncPeriodicRefresh(appContext, hasActiveTasks)
    }

    private suspend fun <T : GlanceAppWidget> refreshProvider(
        context: Context,
        widget: T,
        providerClass: Class<T>,
        nowEpochMs: Long
    ) {
        runCatching {
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(providerClass)
            glanceIds.forEach { glanceId ->
                runCatching {
                    updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[WidgetPrefsKeys.REFRESH_TIMESTAMP] = nowEpochMs
                        }
                    }
                    widget.update(context, glanceId)
                }
            }
        }
    }

    fun syncPeriodicRefresh(context: Context, hasActiveTasks: Boolean) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_REFRESH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (hasActiveTasks) {
            val triggerAt = SystemClock.elapsedRealtime() + REFRESH_INTERVAL_MS
            alarmManager.set(AlarmManager.ELAPSED_REALTIME, triggerAt, pendingIntent)
        } else {
            alarmManager.cancel(pendingIntent)
        }
    }
}

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = DayPulseDatabase.getInstance(context)
                val repository = (context.applicationContext as? DayPulseApp)?.repository
                    ?: TaskRepository(db.taskDao(), db.labelDao(), context.applicationContext)
                val hasActive = repository.hasActiveTasksToday()
                DayPulseWidgetUpdater.updateAllAndSchedule(context, hasActive)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
