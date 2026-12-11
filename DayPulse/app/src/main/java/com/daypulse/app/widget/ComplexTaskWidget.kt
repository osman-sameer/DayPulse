/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

class ComplexTaskWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val app = context.applicationContext as? DayPulseApp
        val db = DayPulseDatabase.getInstance(context)
        val repository = app?.repository
            ?: TaskRepository(db.taskDao(), db.labelDao(), context.applicationContext)
        val userPrefs = app?.userPreferences ?: UserPreferencesRepository(context.applicationContext)

        val today = LocalDate.now()
        val initialTaskId = WidgetBindingStore.getTaskId(context, appWidgetId)
        val initialOccurrence = initialTaskId?.let { repository.getTaskOccurrenceSnapshot(it, today) }
        val initialSettings = userPrefs.settings.value

        val configIntent = Intent(context, ComplexTaskWidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            data = Uri.parse("daypulse://complex_widget_config/$appWidgetId")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val glanceTaskId = prefs[WidgetPrefsKeys.BOUND_TASK_ID]
            val refreshTs = prefs[WidgetPrefsKeys.REFRESH_TIMESTAMP] ?: System.currentTimeMillis()
            val storeTaskId by WidgetBindingStore
                .observeTaskId(context, appWidgetId)
                .collectAsState(initial = initialTaskId)
            val effectiveTaskId = storeTaskId ?: glanceTaskId

            val occurrence by remember(effectiveTaskId) {
                if (effectiveTaskId == null) flowOf(null)
                else repository.observeTaskOccurrence(effectiveTaskId, LocalDate.now())
            }.collectAsState(
                initial = if (effectiveTaskId == initialTaskId) initialOccurrence else null
            )

            val userSettings by userPrefs.settings.collectAsState(initial = initialSettings)
            val palette = remember(userSettings.themeMode, userSettings.activeTheme) {
                WidgetThemePalette.from(userSettings.themeMode, userSettings.activeTheme)
            }

            GlanceTheme {
                ComplexTaskWidgetContent(
                    occurrence = occurrence,
                    nowEpochMs = maxOf(refreshTs, System.currentTimeMillis()),
                    configIntent = configIntent,
                    palette = palette
                )
            }
        }
    }
}

@Composable
private fun ComplexTaskWidgetContent(
    occurrence: TaskOccurrence?,
    nowEpochMs: Long,
    configIntent: Intent,
    palette: WidgetThemePalette
) {
    if (occurrence == null) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.surfaceBg)
                .cornerRadius(20.dp)
                .clickable(actionStartActivity(configIntent))
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Complex Task Tracker",
                    style = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Box(
                    modifier = GlanceModifier
                        .background(palette.primary)
                        .cornerRadius(10.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Tap to Select Task",
                        style = TextStyle(
                            color = palette.onPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
        return
    }

    val task = occurrence.task
    val status = occurrence.status
    val progress = occurrence.progressFraction(nowEpochMs)
    val percent = occurrence.progressPercent(nowEpochMs)
    val productiveMs = occurrence.productiveMs(nowEpochMs)
    val idleMs = occurrence.idleMs(nowEpochMs)
    val efficiency = occurrence.focusEfficiencyPercent(nowEpochMs)

    val statusColor = when (status) {
        TaskStatus.IN_PROGRESS -> palette.secondary
        TaskStatus.PAUSED -> palette.tertiary
        TaskStatus.COMPLETED -> palette.completedGreen
        TaskStatus.NOT_STARTED -> palette.primary
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.cardBg)
            .cornerRadius(20.dp)
            .padding(11.dp)
    ) {
        // Header: Label + Status + Switch + Refresh
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .background(palette.primaryContainer)
                    .cornerRadius(8.dp)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = task.normalizedLabel,
                    style = TextStyle(
                        color = palette.primary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = "${status.label} • $percent%",
                style = TextStyle(
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            Box(
                modifier = GlanceModifier
                    .size(26.dp)
                    .background(palette.mutedBg)
                    .cornerRadius(8.dp)
                    .clickable(actionStartActivity(configIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_swap),
                    contentDescription = "Select or change complex task",
                    modifier = GlanceModifier.size(14.dp),
                    colorFilter = ColorFilter.tint(palette.textPrimary)
                )
            }
            Spacer(modifier = GlanceModifier.width(4.dp))
            Box(
                modifier = GlanceModifier
                    .size(26.dp)
                    .background(palette.mutedBg)
                    .cornerRadius(8.dp)
                    .clickable(actionRunCallback<RefreshWidgetActionCallback>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = "Refresh task progress",
                    modifier = GlanceModifier.size(14.dp),
                    colorFilter = ColorFilter.tint(palette.textPrimary)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Text(
            text = task.title,
            modifier = GlanceModifier.clickable(
                actionStartActivity<MainActivity>(
                    actionParametersOf(OpenTabParamKey to MainActivity.TAB_TODAY)
                )
            ),
            style = TextStyle(
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )

        Spacer(modifier = GlanceModifier.height(6.dp))

        LinearProgressIndicator(
            progress = progress,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(6.dp),
            color = statusColor,
            backgroundColor = palette.trackBg
        )

        Spacer(modifier = GlanceModifier.defaultWeight())

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "Prod: ${TaskScheduleEngine.formatDurationCompact(productiveMs)}",
                    style = TextStyle(
                        color = palette.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                val idleLine = buildString {
                    append("Idle: ${TaskScheduleEngine.formatDurationCompact(idleMs)}")
                    if (efficiency != null) {
                        append(" • ${efficiency}% focus")
                    }
                }
                Text(
                    text = idleLine,
                    style = TextStyle(
                        color = palette.tertiary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            ComplexWidgetControlsRow(taskId = task.id, status = status, palette = palette)
        }
    }
}
