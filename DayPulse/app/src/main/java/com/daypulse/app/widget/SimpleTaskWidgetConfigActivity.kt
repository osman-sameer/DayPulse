/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daypulse.app.DayPulseApp
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.ui.theme.DayPulseTheme
import com.daypulse.app.ui.theme.EmeraldCompleted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

class SimpleTaskWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = application as DayPulseApp
        val repository = app.repository
        val currentlyBoundTaskId = WidgetBindingStore.getTaskId(this, appWidgetId)

        setContent {
            val userSettings by app.userPreferences.settings.collectAsStateWithLifecycle()
            DayPulseTheme(
                themeMode = userSettings.themeMode,
                themePreset = userSettings.activeTheme
            ) {
                val allTasks by repository.observeAllTasks().collectAsStateWithLifecycle(initialValue = emptyList())
                WidgetTaskPickerScreen(
                    title = "Select a Simple Task",
                    subtitle = "Tap any task below to pin it to this home screen widget for one-tap Completed / Not Completed toggling.",
                    preferredType = TaskType.SIMPLE,
                    allTasks = allTasks,
                    currentlyBoundTaskId = currentlyBoundTaskId,
                    onTaskSelected = { task ->
                        bindAndFinish(
                            app = app,
                            appWidgetId = appWidgetId,
                            taskId = task.id,
                            widget = SimpleTaskWidget()
                        )
                    },
                    onQuickCreateAndSelect = { title, label ->
                        val nowMin = LocalTime.now().hour * 60 + LocalTime.now().minute
                        val id = repository.addTask(
                            title = title,
                            description = title,
                            scheduledDate = LocalDate.now(),
                            startTimeMinutes = nowMin,
                            endTimeMinutes = (nowMin + 15) % (24 * 60),
                            repeatType = RepeatType.DAILY,
                            repeatDaysMask = 0,
                            accentColorIndex = 1,
                            taskType = TaskType.SIMPLE,
                            label = label,
                            reminderTimesMinutes = listOf(nowMin)
                        )
                        bindAndFinish(
                            app = app,
                            appWidgetId = appWidgetId,
                            taskId = id,
                            widget = SimpleTaskWidget()
                        )
                    }
                )
            }
        }
    }

    private suspend fun bindAndFinish(
        app: DayPulseApp,
        appWidgetId: Int,
        taskId: Long,
        widget: GlanceAppWidget
    ) {
        WidgetBindingStore.bindTask(this, appWidgetId, taskId)
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultIntent)

        val appCtx = applicationContext
        val now = System.currentTimeMillis()
        runCatching {
            val glanceId = GlanceAppWidgetManager(appCtx).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetPrefsKeys.BOUND_TASK_ID] = taskId
                    this[WidgetPrefsKeys.REFRESH_TIMESTAMP] = now
                }
            }
            widget.update(appCtx, glanceId)
        }
        runCatching { widget.updateAll(appCtx) }

        app.appScope.launch {
            delay(350L)
            val ts = System.currentTimeMillis()
            runCatching {
                val glanceId = GlanceAppWidgetManager(appCtx).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetPrefsKeys.BOUND_TASK_ID] = taskId
                        this[WidgetPrefsKeys.REFRESH_TIMESTAMP] = ts
                    }
                }
                widget.update(appCtx, glanceId)
            }
            runCatching { widget.updateAll(appCtx) }
        }
        finish()
    }
}

class ComplexTaskWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setResult(RESULT_CANCELED)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val app = application as DayPulseApp
        val repository = app.repository
        val currentlyBoundTaskId = WidgetBindingStore.getTaskId(this, appWidgetId)

        setContent {
            val userSettings by app.userPreferences.settings.collectAsStateWithLifecycle()
            DayPulseTheme(
                themeMode = userSettings.themeMode,
                themePreset = userSettings.activeTheme
            ) {
                val allTasks by repository.observeAllTasks().collectAsStateWithLifecycle(initialValue = emptyList())
                WidgetTaskPickerScreen(
                    title = "Select a Complex Task",
                    subtitle = "Tap any task below to track live progress, productive time, and idle time on your home screen.",
                    preferredType = TaskType.COMPLEX,
                    allTasks = allTasks,
                    currentlyBoundTaskId = currentlyBoundTaskId,
                    onTaskSelected = { task ->
                        bindAndFinish(
                            app = app,
                            appWidgetId = appWidgetId,
                            taskId = task.id,
                            widget = ComplexTaskWidget()
                        )
                    },
                    onQuickCreateAndSelect = { title, label ->
                        val startMin = LocalTime.now().hour * 60 + LocalTime.now().minute
                        val id = repository.addTask(
                            title = title,
                            description = title,
                            scheduledDate = LocalDate.now(),
                            startTimeMinutes = startMin,
                            endTimeMinutes = (startMin + 60) % (24 * 60),
                            repeatType = RepeatType.DAILY,
                            repeatDaysMask = 0,
                            accentColorIndex = 0,
                            taskType = TaskType.COMPLEX,
                            label = label,
                            reminderTimesMinutes = emptyList()
                        )
                        bindAndFinish(
                            app = app,
                            appWidgetId = appWidgetId,
                            taskId = id,
                            widget = ComplexTaskWidget()
                        )
                    }
                )
            }
        }
    }

    private suspend fun bindAndFinish(
        app: DayPulseApp,
        appWidgetId: Int,
        taskId: Long,
        widget: GlanceAppWidget
    ) {
        WidgetBindingStore.bindTask(this, appWidgetId, taskId)
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, resultIntent)

        val appCtx = applicationContext
        val now = System.currentTimeMillis()
        runCatching {
            val glanceId = GlanceAppWidgetManager(appCtx).getGlanceIdBy(appWidgetId)
            updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                prefs.toMutablePreferences().apply {
                    this[WidgetPrefsKeys.BOUND_TASK_ID] = taskId
                    this[WidgetPrefsKeys.REFRESH_TIMESTAMP] = now
                }
            }
            widget.update(appCtx, glanceId)
        }
        runCatching { widget.updateAll(appCtx) }

        app.appScope.launch {
            delay(350L)
            val ts = System.currentTimeMillis()
            runCatching {
                val glanceId = GlanceAppWidgetManager(appCtx).getGlanceIdBy(appWidgetId)
                updateAppWidgetState(appCtx, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[WidgetPrefsKeys.BOUND_TASK_ID] = taskId
                        this[WidgetPrefsKeys.REFRESH_TIMESTAMP] = ts
                    }
                }
                widget.update(appCtx, glanceId)
            }
            runCatching { widget.updateAll(appCtx) }
        }
        finish()
    }
}

@Composable
internal fun WidgetTaskPickerScreen(
    title: String,
    subtitle: String,
    preferredType: TaskType,
    allTasks: List<TaskEntity>,
    currentlyBoundTaskId: Long?,
    onTaskSelected: suspend (TaskEntity) -> Unit,
    onQuickCreateAndSelect: suspend (title: String, label: String) -> Unit
) {
    val matchingTasks = remember(allTasks, preferredType) {
        allTasks.filter { it.taskType == preferredType }
    }
    var showAllTasks by remember(matchingTasks.isEmpty(), allTasks.isNotEmpty()) {
        mutableStateOf(matchingTasks.isEmpty() && allTasks.isNotEmpty())
    }
    var showQuickCreateDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val displayedTasks = if (showAllTasks) allTasks else matchingTasks

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { showQuickCreateDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New")
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (allTasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showAllTasks,
                        onClick = { showAllTasks = false },
                        label = { Text("${preferredType.shortLabel} (${matchingTasks.size})") }
                    )
                    FilterChip(
                        selected = showAllTasks,
                        onClick = { showAllTasks = true },
                        label = { Text("All Tasks (${allTasks.size})") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (displayedTasks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No ${preferredType.displayName}s available yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (allTasks.isNotEmpty()) {
                                "Switch to \"All Tasks\" above to pick an existing task, or create a new ${preferredType.displayName} right here."
                            } else {
                                "Create a ${preferredType.displayName} right here to immediately pin it to this widget."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(onClick = { showQuickCreateDialog = true }) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Quick Create ${preferredType.displayName}")
                        }
                    }
                }
            } else {
                val grouped = remember(displayedTasks) {
                    displayedTasks.groupBy { it.normalizedLabel }.toSortedMap()
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    grouped.forEach { (label, labelTasks) ->
                        item(key = "header_$label") {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(labelTasks, key = { it.id }) { task ->
                            val isCurrent = task.id == currentlyBoundTaskId
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch { onTaskSelected(task) }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) EmeraldCompleted else MaterialTheme.colorScheme.outlineVariant
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        val timeInfo = if (task.taskType == TaskType.SIMPLE) {
                                            val rem = task.reminderTimesMinutes.size
                                            val remText = if (rem > 0) " • $rem reminder(s)" else ""
                                            "${TaskScheduleEngine.formatTime(task.startTimeMinutes)}$remText"
                                        } else {
                                            TaskScheduleEngine.formatTimeRange(task.startTimeMinutes, task.endTimeMinutes)
                                        }
                                        Text(
                                            text = "${task.taskType.shortLabel} • $timeInfo • ${TaskScheduleEngine.formatRepeatBadge(task.repeatType, task.repeatDaysMask)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = if (isCurrent) EmeraldCompleted.copy(alpha = 0.16f)
                                        else MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = EmeraldCompleted,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = if (isCurrent) "Selected" else "Select",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isCurrent) EmeraldCompleted
                                                else MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQuickCreateDialog) {
        var nameInput by remember { mutableStateOf("") }
        var labelInput by remember {
            mutableStateOf(if (preferredType == TaskType.SIMPLE) "Health" else "Work")
        }
        AlertDialog(
            onDismissRequest = { showQuickCreateDialog = false },
            title = { Text("Quick Create ${preferredType.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Task Name") },
                        placeholder = {
                            Text(
                                if (preferredType == TaskType.SIMPLE) "e.g., Take Meds"
                                else "e.g., Deep Work Sprint"
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Label") },
                        placeholder = { Text("e.g., Health, Work, Errands") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = nameInput.trim()
                        if (cleaned.isNotEmpty()) {
                            showQuickCreateDialog = false
                            scope.launch {
                                onQuickCreateAndSelect(cleaned, labelInput.trim().ifEmpty { "General" })
                            }
                        }
                    }
                ) {
                    Text("Create & Pin")
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
