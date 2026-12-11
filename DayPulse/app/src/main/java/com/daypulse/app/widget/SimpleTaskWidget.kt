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
import androidx.compose.ui.graphics.Color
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
import androidx.glance.unit.ColorProvider
import com.daypulse.app.DayPulseApp
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.local.DayPulseDatabase
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import kotlinx.coroutines.flow.flowOf
import java.time.LocalDate

class SimpleTaskWidget : GlanceAppWidget() {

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

        val configIntent = Intent(context, SimpleTaskWidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            data = Uri.parse("daypulse://simple_widget_config/$appWidgetId")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        provideContent {
            val prefs = currentState<Preferences>()
            val glanceTaskId = prefs[WidgetPrefsKeys.BOUND_TASK_ID]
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
                SimpleTaskWidgetContent(
                    occurrence = occurrence,
                    configIntent = configIntent,
                    palette = palette
                )
            }
        }
    }
}

@Composable
private fun SimpleTaskWidgetContent(
    occurrence: TaskOccurrence?,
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
                    text = "Simple Task Widget",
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
    val isDone = occurrence.isDone
    val reminderCount = task.reminderTimesMinutes.size
    val cardBg = if (isDone) palette.cardCompletedBg else palette.cardBg
    val badgeBg = if (isDone) palette.secondaryContainer else palette.primaryContainer
    val badgeText = if (isDone) palette.completedGreen else palette.primary

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(cardBg)
            .cornerRadius(20.dp)
            .padding(10.dp)
    ) {
        // Label + Reminder + Switch Task button row
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = GlanceModifier
                    .background(badgeBg)
                    .cornerRadius(8.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(OpenTabParamKey to MainActivity.TAB_TODAY)
                        )
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = task.normalizedLabel,
                    style = TextStyle(
                        color = badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
            }
            Spacer(modifier = GlanceModifier.defaultWeight())
            Text(
                text = if (reminderCount > 0) "${reminderCount}rem" else TaskScheduleEngine.formatCompactTime(task.startTimeMinutes),
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            Box(
                modifier = GlanceModifier
                    .size(24.dp)
                    .background(palette.mutedBg)
                    .cornerRadius(7.dp)
                    .clickable(actionStartActivity(configIntent)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_swap),
                    contentDescription = "Select or change simple task",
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
            maxLines = 2
        )

        if (task.description.isNotBlank() && task.description != task.title) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = task.description,
                style = TextStyle(
                    color = palette.textSecondary,
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.defaultWeight())

        // Prominent Completed / Not Completed toggle button
        val buttonBg = if (isDone) palette.completedGreen else palette.primary
        val buttonContentTint = if (isDone) ColorProvider(Color.White) else palette.onPrimary
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(buttonBg)
                .cornerRadius(12.dp)
                .clickable(
                    actionRunCallback<TaskWidgetActionCallback>(
                        actionParametersOf(
                            TaskWidgetActionCallback.TASK_ID_KEY to task.id,
                            TaskWidgetActionCallback.ACTION_TYPE_KEY to TaskWidgetActionCallback.ACTION_TOGGLE_DONE
                        )
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_check),
                contentDescription = if (isDone) "Completed" else "Not completed",
                modifier = GlanceModifier.size(16.dp),
                colorFilter = ColorFilter.tint(buttonContentTint)
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = if (isDone) "Completed" else "Not Completed",
                style = TextStyle(
                    color = buttonContentTint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
