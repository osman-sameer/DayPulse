/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.local.LabelEntity
import com.daypulse.app.data.model.RepeatDaysMask
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.ui.theme.TaskAccentColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTaskScreen(
    initialDate: LocalDate,
    availableLabels: List<LabelEntity>,
    onBack: () -> Unit = {},
    onCreateCustomLabel: (name: String, colorIndex: Int) -> Unit,
    onSaveTask: (
        title: String,
        description: String,
        scheduledDate: LocalDate,
        startTimeMinutes: Int,
        endTimeMinutes: Int,
        repeatType: RepeatType,
        repeatDaysMask: Int,
        accentColorIndex: Int,
        taskType: TaskType,
        label: String,
        reminderTimesMinutes: List<Int>
    ) -> Unit
) {
    val defaultStartMin = remember {
        val now = LocalTime.now()
        val nextHour = ((now.hour + 1) % 24)
        nextHour * 60
    }
    val defaultEndMin = remember(defaultStartMin) {
        (defaultStartMin + 60) % (24 * 60)
    }

    var taskType by remember { mutableStateOf(TaskType.SIMPLE) }
    var selectedLabel by remember { mutableStateOf("Health") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var startTimeMinutes by remember { mutableIntStateOf(defaultStartMin) }
    var endTimeMinutes by remember { mutableIntStateOf(defaultEndMin) }

    // Customizable single or multiple reminders
    var remindersEnabled by remember { mutableStateOf(true) }
    var reminderTimes by remember { mutableStateOf(listOf(defaultStartMin)) }

    var isRepeating by remember { mutableStateOf(false) }
    var repeatType by remember { mutableStateOf(RepeatType.DAILY) }
    var repeatDaysMask by remember { mutableIntStateOf(RepeatDaysMask.bitFor(initialDate.dayOfWeek)) }
    var accentColorIndex by remember { mutableIntStateOf(0) }
    var validationError by remember { mutableStateOf<String?>(null) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showAddReminderPicker by remember { mutableStateOf(false) }
    var showNewLabelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialDate) {
        selectedDate = initialDate
        if (repeatDaysMask == 0) {
            repeatDaysMask = RepeatDaysMask.bitFor(initialDate.dayOfWeek)
        }
    }

    val plannedDurationMs = TaskScheduleEngine.plannedDurationMs(startTimeMinutes, endTimeMinutes)
    val plannedDurationLabel = TaskScheduleEngine.formatPlannedDuration(plannedDurationMs)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault()) }

    val labelNames = remember(availableLabels, selectedLabel) {
        val base = availableLabels.map { it.name }.ifEmpty {
            LabelEntity.DEFAULT_LABELS.map { it.name }
        }
        if (selectedLabel.isNotBlank() && selectedLabel !in base) base + selectedLabel else base
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "New Task",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Category, label, reminders & repeat rules",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

        // Section 1: Task Type (Simple vs Complex)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Task Category",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = taskType == TaskType.SIMPLE,
                        onClick = {
                            taskType = TaskType.SIMPLE
                            if (reminderTimes.isEmpty()) {
                                reminderTimes = listOf(startTimeMinutes)
                            }
                            remindersEnabled = true
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Simple Task")
                    }
                    SegmentedButton(
                        selected = taskType == TaskType.COMPLEX,
                        onClick = {
                            taskType = TaskType.COMPLEX
                            if (endTimeMinutes == startTimeMinutes) {
                                endTimeMinutes = (startTimeMinutes + 60) % (24 * 60)
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Complex Task")
                    }
                }

                Text(
                    text = if (taskType == TaskType.SIMPLE) {
                        "Quick Done / Not Done toggle with optional single or multiple reminders (e.g., taking meds, calling a friend, booking an appointment)."
                    } else {
                        "Live progress tracking with automatic Productive Time, Idle Time (while paused), Focus Efficiency %, and manual time logging."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Section 2: Label Grouping
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Label,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Label",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(onClick = { showNewLabelDialog = true }) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Label")
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    labelNames.forEach { labelName ->
                        FilterChip(
                            selected = selectedLabel == labelName,
                            onClick = {
                                selectedLabel = labelName
                                availableLabels.firstOrNull { it.name == labelName }?.let {
                                    accentColorIndex = it.colorIndex
                                }
                            },
                            label = { Text(labelName) }
                        )
                    }
                }
            }
        }

        // Section 3: Task Details (Title + Description)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Task Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        validationError = null
                    },
                    label = { Text("Task Name (optional)") },
                    placeholder = {
                        Text(
                            if (taskType == TaskType.SIMPLE) "e.g., Take Meds, Call Alex"
                            else "e.g., Deep Work Sprint, Study Session"
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = {
                        description = it
                        validationError = null
                    },
                    label = { Text("Description *") },
                    placeholder = { Text("Describe the task, checklist items, or goal...") },
                    minLines = 3,
                    maxLines = 5,
                    isError = validationError != null,
                    supportingText = validationError?.let { err -> { Text(err) } },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Section 4: Date & Time Window
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Date & Time",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (taskType == TaskType.COMPLEX) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Target: $plannedDurationLabel",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Quick date chips
                val today = LocalDate.now()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedDate == today,
                        onClick = { selectedDate = today },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = selectedDate == today.plusDays(1),
                        onClick = { selectedDate = today.plusDays(1) },
                        label = { Text("Tomorrow") }
                    )
                }

                // Date Picker Row
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarToday,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Date",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = selectedDate.format(dateFormatter),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (taskType == TaskType.SIMPLE) {
                    TimeSelectorCard(
                        label = "Scheduled Time",
                        formattedTime = TaskScheduleEngine.formatTime(startTimeMinutes),
                        onClick = { showStartTimePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TimeSelectorCard(
                            label = "Start Time",
                            formattedTime = TaskScheduleEngine.formatTime(startTimeMinutes),
                            onClick = { showStartTimePicker = true },
                            modifier = Modifier.weight(1f)
                        )
                        TimeSelectorCard(
                            label = "End Time",
                            formattedTime = TaskScheduleEngine.formatTime(endTimeMinutes),
                            onClick = { showEndTimePicker = true },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Section 5: Customizable Single / Multiple Reminders
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Reminders",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Add 1 or multiple custom reminder times",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = remindersEnabled,
                        onCheckedChange = { enabled ->
                            remindersEnabled = enabled
                            if (enabled && reminderTimes.isEmpty()) {
                                reminderTimes = listOf(startTimeMinutes)
                            }
                        }
                    )
                }

                if (remindersEnabled) {
                    // Quick presets for 1, 2, or 3 reminders
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = { reminderTimes = listOf(startTimeMinutes) },
                            label = { Text("1× At time") }
                        )
                        AssistChip(
                            onClick = { reminderTimes = listOf(9 * 60, 20 * 60) },
                            label = { Text("2× (9 AM, 8 PM)") }
                        )
                        AssistChip(
                            onClick = { reminderTimes = listOf(8 * 60, 13 * 60, 20 * 60) },
                            label = { Text("3× (8 AM, 1 PM, 8 PM)") }
                        )
                    }

                    // Active reminder chips (removable)
                    if (reminderTimes.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            reminderTimes.sorted().forEach { remMin ->
                                InputChip(
                                    selected = true,
                                    onClick = {
                                        reminderTimes = reminderTimes.filterNot { it == remMin }
                                    },
                                    label = { Text(TaskScheduleEngine.formatTime(remMin)) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove reminder",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showAddReminderPicker = true },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Custom Reminder Time")
                    }
                }
            }
        }

        // Section 6: Repeat Configuration
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Recurrence",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isRepeating,
                        onClick = { isRepeating = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("No Repeat")
                    }
                    SegmentedButton(
                        selected = isRepeating,
                        onClick = { isRepeating = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Repeat")
                    }
                }

                if (isRepeating) {
                    val repeatOptions = listOf(
                        RepeatType.DAILY,
                        RepeatType.WEEKDAYS,
                        RepeatType.WEEKENDS,
                        RepeatType.WEEKLY,
                        RepeatType.MONTHLY
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeatOptions.forEach { option ->
                            FilterChip(
                                selected = repeatType == option,
                                onClick = { repeatType = option },
                                label = { Text(option.displayName) }
                            )
                        }
                    }

                    if (repeatType == RepeatType.WEEKLY) {
                        Text(
                            text = "Repeat on days",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val days = listOf(
                            DayOfWeek.MONDAY to "M",
                            DayOfWeek.TUESDAY to "T",
                            DayOfWeek.WEDNESDAY to "W",
                            DayOfWeek.THURSDAY to "T",
                            DayOfWeek.FRIDAY to "F",
                            DayOfWeek.SATURDAY to "S",
                            DayOfWeek.SUNDAY to "S"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            days.forEach { (dayOfWeek, shortLabel) ->
                                val selected = RepeatDaysMask.contains(repeatDaysMask, dayOfWeek)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable {
                                            val toggled = RepeatDaysMask.toggle(repeatDaysMask, dayOfWeek)
                                            if (toggled != 0) {
                                                repeatDaysMask = toggled
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 7: Color Tag
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Color Tag",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TaskAccentColors.forEachIndexed { idx, color ->
                        val isSelected = idx == accentColorIndex
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { accentColorIndex = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected color",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Save CTA
        Button(
            onClick = {
                if (description.isBlank() && title.isBlank()) {
                    validationError = "Please enter a task description or name"
                    return@Button
                }
                val finalRepeatType = if (isRepeating) repeatType else RepeatType.NONE
                val finalMask = if (finalRepeatType == RepeatType.WEEKLY) repeatDaysMask else 0
                val finalDescription = description.trim().ifEmpty { title.trim() }
                val finalEndMin = if (taskType == TaskType.SIMPLE) {
                    (startTimeMinutes + 15) % (24 * 60)
                } else {
                    endTimeMinutes
                }
                val finalReminders = if (remindersEnabled) reminderTimes.distinct().sorted() else emptyList()

                onSaveTask(
                    title.trim(),
                    finalDescription,
                    selectedDate,
                    startTimeMinutes,
                    finalEndMin,
                    finalRepeatType,
                    finalMask,
                    accentColorIndex,
                    taskType,
                    selectedLabel.ifBlank { "General" },
                    finalReminders
                )

                title = ""
                description = ""
                validationError = null
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            Text(
                text = "Save ${taskType.displayName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Material 3 Date Picker Dialog
    if (showDatePicker) {
        val initialMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showStartTimePicker) {
        TimePickerDialogWrapper(
            title = if (taskType == TaskType.SIMPLE) "Select Scheduled Time" else "Select Start Time",
            initialMinutes = startTimeMinutes,
            onDismiss = { showStartTimePicker = false },
            onConfirm = { pickedMinutes ->
                val oldStart = startTimeMinutes
                startTimeMinutes = pickedMinutes
                if (endTimeMinutes == pickedMinutes) {
                    endTimeMinutes = (pickedMinutes + 30) % (24 * 60)
                }
                if (reminderTimes == listOf(oldStart)) {
                    reminderTimes = listOf(pickedMinutes)
                }
                showStartTimePicker = false
            }
        )
    }

    if (showEndTimePicker) {
        TimePickerDialogWrapper(
            title = "Select End Time",
            initialMinutes = endTimeMinutes,
            onDismiss = { showEndTimePicker = false },
            onConfirm = { pickedMinutes ->
                endTimeMinutes = pickedMinutes
                showEndTimePicker = false
            }
        )
    }

    if (showAddReminderPicker) {
        TimePickerDialogWrapper(
            title = "Add Reminder Time",
            initialMinutes = startTimeMinutes,
            onDismiss = { showAddReminderPicker = false },
            onConfirm = { pickedMinutes ->
                reminderTimes = (reminderTimes + pickedMinutes).distinct().sorted()
                remindersEnabled = true
                showAddReminderPicker = false
            }
        )
    }

    if (showNewLabelDialog) {
        var newLabelInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewLabelDialog = false },
            title = { Text("Create Custom Label") },
            text = {
                OutlinedTextField(
                    value = newLabelInput,
                    onValueChange = { newLabelInput = it },
                    label = { Text("Label Name") },
                    placeholder = { Text("e.g., Finance, Family, Reading") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cleaned = newLabelInput.trim()
                        if (cleaned.isNotEmpty()) {
                            onCreateCustomLabel(cleaned, accentColorIndex)
                            selectedLabel = cleaned
                        }
                        showNewLabelDialog = false
                    }
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewLabelDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TimeSelectorCard(
    label: String,
    formattedTime: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.AccessTime,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialogWrapper(
    title: String,
    initialMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = (initialMinutes / 60).coerceIn(0, 23),
        initialMinute = (initialMinutes % 60).coerceIn(0, 59),
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = timePickerState)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(timePickerState.hour * 60 + timePickerState.minute)
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
