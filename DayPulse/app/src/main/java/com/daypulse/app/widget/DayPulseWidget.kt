/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.content.Context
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
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class DayPulseWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as? DayPulseApp
        val db = DayPulseDatabase.getInstance(context)
        val repository = app?.repository
            ?: TaskRepository(db.taskDao(), db.labelDao(), context.applicationContext)
        val userPrefs = app?.userPreferences ?: UserPreferencesRepository(context.applicationContext)

        val today = LocalDate.now()
        val initialTasks = repository.getTasksForDateSnapshot(today)
        val initialSettings = userPrefs.settings.value
        val tasksFlow = repository.observeTasksForDate(today)

        provideContent {
            val prefs = currentState<Preferences>()
            val nowEpochMs = prefs[WidgetPrefsKeys.REFRESH_TIMESTAMP] ?: System.currentTimeMillis()
            val tasks by tasksFlow.collectAsState(initial = initialTasks)
            val userSettings by userPrefs.settings.collectAsState(initial = initialSettings)
            val palette = remember(userSettings.themeMode, userSettings.activeTheme) {
                WidgetThemePalette.from(userSettings.themeMode, userSettings.activeTheme)
            }

            GlanceTheme {
                DayPulseWidgetContent(
                    today = LocalDate.now(),
                    tasks = tasks,
                    nowEpochMs = maxOf(nowEpochMs, System.currentTimeMillis()),
                    palette = palette
                )
            }
        }
    }
}

val OpenTabParamKey = ActionParameters.Key<Int>(MainActivity.EXTRA_INITIAL_TAB)

@Composable
private fun DayPulseWidgetContent(
    today: LocalDate,
    tasks: List<TaskOccurrence>,
    nowEpochMs: Long,
    palette: WidgetThemePalette
) {
    val completedCount = tasks.count { it.status == TaskStatus.COMPLETED }
    val activeCount = tasks.count { it.status == TaskStatus.IN_PROGRESS }
    val formattedDate = today.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(palette.surfaceBg)
            .cornerRadius(20.dp)
            .padding(10.dp)
    ) {
        // Header bar
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(palette.headerBg)
                .cornerRadius(14.dp)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(OpenTabParamKey to MainActivity.TAB_TODAY)
                        )
                    )
            ) {
                Text(
                    text = "DayPulse • $formattedDate",
                    style = TextStyle(
                        color = palette.onHeader,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                val subtitle = when {
                    tasks.isEmpty() -> "No tasks scheduled today"
                    activeCount > 0 -> "$completedCount/${tasks.size} done • $activeCount running"
                    else -> "$completedCount/${tasks.size} completed today"
                }
                Text(
                    text = subtitle,
                    style = TextStyle(
                        color = palette.headerSubtitle,
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
            }

            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .background(palette.headerActionBg)
                    .cornerRadius(8.dp)
                    .clickable(actionRunCallback<RefreshWidgetActionCallback>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_refresh),
                    contentDescription = "Refresh progress",
                    modifier = GlanceModifier.size(16.dp),
                    colorFilter = ColorFilter.tint(palette.onHeader)
                )
            }

            Spacer(modifier = GlanceModifier.width(6.dp))

            Box(
                modifier = GlanceModifier
                    .size(28.dp)
                    .background(palette.secondary)
                    .cornerRadius(8.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(OpenTabParamKey to MainActivity.TAB_ADD)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_add),
                    contentDescription = "Add new task",
                    modifier = GlanceModifier.size(17.dp),
                    colorFilter = ColorFilter.tint(palette.onSecondary)
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (tasks.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(palette.cardBg)
                    .cornerRadius(14.dp)
                    .clickable(
                        actionStartActivity<MainActivity>(
                            actionParametersOf(OpenTabParamKey to MainActivity.TAB_ADD)
                        )
                    )
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Your day is open",
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Tap + to add a task or habit",
                        style = TextStyle(
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    )
                }
            }
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(tasks, itemId = { it.task.id }) { occurrence ->
                    Column(modifier = GlanceModifier.fillMaxWidth()) {
                        if (occurrence.isSimple) {
                            WidgetSimpleTaskRow(occurrence = occurrence, palette = palette)
                        } else {
                            WidgetComplexTaskRow(
                                occurrence = occurrence,
                                nowEpochMs = nowEpochMs,
                                palette = palette
                            )
                        }
                        Spacer(modifier = GlanceModifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetSimpleTaskRow(
    occurrence: TaskOccurrence,
    palette: WidgetThemePalette
) {
    val task = occurrence.task
    val isDone = occurrence.isDone
    val reminderCount = task.reminderTimesMinutes.size
    val meta = buildString {
        append(task.normalizedLabel)
        append(" • ")
        append(TaskScheduleEngine.formatCompactTime(task.startTimeMinutes))
        if (reminderCount > 0) {
            append(" • ${reminderCount}rem")
        }
    }

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(if (isDone) palette.cardCompletedBg else palette.cardBg)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(OpenTabParamKey to MainActivity.TAB_TODAY)
                    )
                )
        ) {
            Text(
                text = task.title,
                style = TextStyle(
                    color = if (isDone) palette.textSecondary else palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = if (isDone) "$meta • Done" else meta,
                style = TextStyle(
                    color = if (isDone) palette.completedGreen else palette.textSecondary,
                    fontSize = 10.sp
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.width(8.dp))

        Row(
            modifier = GlanceModifier
                .background(if (isDone) palette.completedGreen else palette.primary)
                .cornerRadius(10.dp)
                .clickable(
                    actionRunCallback<TaskWidgetActionCallback>(
                        actionParametersOf(
                            TaskWidgetActionCallback.TASK_ID_KEY to task.id,
                            TaskWidgetActionCallback.ACTION_TYPE_KEY to TaskWidgetActionCallback.ACTION_TOGGLE_DONE
                        )
                    )
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val contentTint = if (isDone) ColorProvider(Color.White) else palette.onPrimary
            Image(
                provider = ImageProvider(R.drawable.ic_widget_check),
                contentDescription = if (isDone) "Mark not done" else "Mark done",
                modifier = GlanceModifier.size(14.dp),
                colorFilter = ColorFilter.tint(contentTint)
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = if (isDone) "Done" else "Mark",
                style = TextStyle(
                    color = contentTint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun WidgetComplexTaskRow(
    occurrence: TaskOccurrence,
    nowEpochMs: Long,
    palette: WidgetThemePalette
) {
    val task = occurrence.task
    val status = occurrence.status
    val progress = occurrence.progressFraction(nowEpochMs)
    val percent = occurrence.progressPercent(nowEpochMs)
    val productiveMs = occurrence.productiveMs(nowEpochMs)
    val idleMs = occurrence.idleMs(nowEpochMs)
    val timeRange = TaskScheduleEngine.formatCompactTimeRange(task.startTimeMinutes, task.endTimeMinutes)

    val progressBarColor = when (status) {
        TaskStatus.IN_PROGRESS -> palette.secondary
        TaskStatus.PAUSED -> palette.tertiary
        TaskStatus.COMPLETED -> palette.completedGreen
        TaskStatus.NOT_STARTED -> palette.primary
    }

    val statusText = when (status) {
        TaskStatus.NOT_STARTED -> "${task.normalizedLabel} • $timeRange"
        TaskStatus.IN_PROGRESS -> "Prod ${TaskScheduleEngine.formatDurationCompact(productiveMs)} • Idle ${TaskScheduleEngine.formatDurationCompact(idleMs)} • $percent%"
        TaskStatus.PAUSED -> "Idle ${TaskScheduleEngine.formatDurationCompact(idleMs)} • Prod ${TaskScheduleEngine.formatDurationCompact(productiveMs)}"
        TaskStatus.COMPLETED -> "Done • Prod ${TaskScheduleEngine.formatDurationCompact(productiveMs)} / Idle ${TaskScheduleEngine.formatDurationCompact(idleMs)}"
    }

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(palette.cardBg)
            .cornerRadius(12.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(
                    actionStartActivity<MainActivity>(
                        actionParametersOf(OpenTabParamKey to MainActivity.TAB_TODAY)
                    )
                )
        ) {
            Text(
                text = task.title,
                style = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = statusText,
                style = TextStyle(
                    color = if (status == TaskStatus.NOT_STARTED) palette.textSecondary else progressBarColor,
                    fontSize = 10.sp,
                    fontWeight = if (status == TaskStatus.IN_PROGRESS) FontWeight.Medium else FontWeight.Normal
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(5.dp))
            LinearProgressIndicator(
                progress = progress,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(5.dp),
                color = progressBarColor,
                backgroundColor = palette.trackBg
            )
        }

        Spacer(modifier = GlanceModifier.width(8.dp))

        ComplexWidgetControlsRow(taskId = task.id, status = status, palette = palette)
    }
}

@Composable
internal fun ComplexWidgetControlsRow(
    taskId: Long,
    status: TaskStatus,
    palette: WidgetThemePalette
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 1. Start / Pause toggle button
        val isRunning = status == TaskStatus.IN_PROGRESS
        val startPauseAction = if (isRunning) {
            TaskWidgetActionCallback.ACTION_PAUSE
        } else {
            TaskWidgetActionCallback.ACTION_START
        }
        val startPauseBg = when (status) {
            TaskStatus.NOT_STARTED -> palette.primary
            TaskStatus.IN_PROGRESS -> palette.tertiary
            TaskStatus.PAUSED, TaskStatus.COMPLETED -> palette.mutedBg
        }
        val startPauseIconTint = when (status) {
            TaskStatus.NOT_STARTED -> palette.onPrimary
            TaskStatus.IN_PROGRESS -> palette.onTertiary
            TaskStatus.PAUSED, TaskStatus.COMPLETED -> palette.mutedIcon
        }
        WidgetControlToggle(
            iconRes = if (isRunning) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
            contentDescription = if (isRunning) "Pause task" else "Start task",
            backgroundColor = startPauseBg,
            iconTint = startPauseIconTint,
            taskId = taskId,
            actionType = startPauseAction
        )

        Spacer(modifier = GlanceModifier.width(4.dp))

        // 2. Resume toggle button
        val resumeHighlighted = status == TaskStatus.PAUSED
        WidgetControlToggle(
            iconRes = R.drawable.ic_widget_resume,
            contentDescription = "Resume task",
            backgroundColor = if (resumeHighlighted) palette.secondary else palette.mutedBg,
            iconTint = if (resumeHighlighted) palette.onSecondary else palette.mutedIcon,
            taskId = taskId,
            actionType = TaskWidgetActionCallback.ACTION_RESUME
        )

        Spacer(modifier = GlanceModifier.width(4.dp))

        // 3. End / Complete toggle button
        val isCompleted = status == TaskStatus.COMPLETED
        val endBg = when {
            isCompleted -> palette.completedGreen
            status == TaskStatus.IN_PROGRESS || status == TaskStatus.PAUSED -> palette.endRed
            else -> palette.mutedBg
        }
        val endTint = if (status == TaskStatus.NOT_STARTED) palette.mutedIcon else ColorProvider(Color.White)
        WidgetControlToggle(
            iconRes = if (isCompleted) R.drawable.ic_widget_check else R.drawable.ic_widget_end,
            contentDescription = "End task",
            backgroundColor = endBg,
            iconTint = endTint,
            taskId = taskId,
            actionType = TaskWidgetActionCallback.ACTION_END
        )
    }
}

@Composable
internal fun WidgetControlToggle(
    iconRes: Int,
    contentDescription: String,
    backgroundColor: ColorProvider,
    iconTint: ColorProvider,
    taskId: Long,
    actionType: String
) {
    Box(
        modifier = GlanceModifier
            .size(30.dp)
            .background(backgroundColor)
            .cornerRadius(9.dp)
            .clickable(
                actionRunCallback<TaskWidgetActionCallback>(
                    actionParametersOf(
                        TaskWidgetActionCallback.TASK_ID_KEY to taskId,
                        TaskWidgetActionCallback.ACTION_TYPE_KEY to actionType
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(iconRes),
            contentDescription = contentDescription,
            modifier = GlanceModifier.size(16.dp),
            colorFilter = ColorFilter.tint(iconTint)
        )
    }
}
