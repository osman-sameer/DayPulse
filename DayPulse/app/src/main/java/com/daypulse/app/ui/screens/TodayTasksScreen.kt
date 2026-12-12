/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.domain.RichTextEngine
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.ui.components.RichTextRenderer
import com.daypulse.app.ui.theme.AmberPaused
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.IndigoPrimary
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import com.daypulse.app.ui.theme.taskAccentColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class TodayInternalTab(val label: String) {
    TASKS("Today's Tasks"),
    NOTES("All Notes")
}

@Composable
fun TodayTasksScreen(
    todayDate: LocalDate,
    tasks: List<TaskOccurrence>,
    notes: List<NoteEntity> = emptyList(),
    selectedLabelFilter: String?,
    groupByLabel: Boolean,
    onSelectLabelFilter: (String?) -> Unit,
    onToggleGroupByLabel: () -> Unit,
    onToggleSimpleDone: (Long) -> Unit,
    onStartTask: (Long) -> Unit,
    onPauseTask: (Long) -> Unit,
    onResumeTask: (Long) -> Unit,
    onEndTask: (Long) -> Unit,
    onLogComplexTime: (taskId: Long, addProductiveMinutes: Int, addIdleMinutes: Int) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onAddTaskClick: () -> Unit,
    onSeedSamples: () -> Unit,
    onOpenNote: (NoteEntity) -> Unit = {},
    onCreateNewNote: () -> Unit = {},
    onTogglePinNote: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteNote: (Long) -> Unit = {}
) {
    var activeTab by rememberSaveable { mutableStateOf(TodayInternalTab.TASKS) }
    var noteSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedNoteLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteNote by remember { mutableStateOf<NoteEntity?>(null) }

    // Tick every second when any Complex task is running (productive) OR paused (idle)
    val hasTickingTask = remember(tasks) {
        tasks.any { it.isComplex && (it.status == TaskStatus.IN_PROGRESS || it.status == TaskStatus.PAUSED) }
    }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingDeleteTask by remember { mutableStateOf<TaskOccurrence?>(null) }
    var logTimeTarget by remember { mutableStateOf<TaskOccurrence?>(null) }

    LaunchedEffect(hasTickingTask, tasks) {
        nowEpochMs = System.currentTimeMillis()
        while (hasTickingTask) {
            delay(1_000L)
            nowEpochMs = System.currentTimeMillis()
        }
    }

    val dateHeader = remember(todayDate) {
        todayDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault()))
    }
    val distinctLabels = remember(tasks) {
        tasks.map { it.task.normalizedLabel }.distinct().sorted()
    }
    val effectiveLabelFilter = if (selectedLabelFilter != null && selectedLabelFilter in distinctLabels) {
        selectedLabelFilter
    } else {
        null
    }
    val visibleTasks = remember(tasks, effectiveLabelFilter) {
        if (effectiveLabelFilter == null) tasks
        else tasks.filter { it.task.normalizedLabel == effectiveLabelFilter }
    }

    val distinctNoteLabels = remember(notes) {
        notes.map { it.normalizedLabel }.distinct().sorted()
    }
    val effectiveNoteLabel = if (selectedNoteLabel != null && selectedNoteLabel in distinctNoteLabels) {
        selectedNoteLabel
    } else {
        null
    }
    val filteredNotes = remember(notes, noteSearchQuery, effectiveNoteLabel) {
        val q = noteSearchQuery.trim().lowercase()
        notes.filter { note ->
            val labelMatches = effectiveNoteLabel == null || note.normalizedLabel == effectiveNoteLabel
            val textMatches = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.contentText.lowercase().contains(q) ||
                note.normalizedLabel.lowercase().contains(q)
            labelMatches && textMatches
        }
    }
    val noteDateFormatter = remember {
        DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
    }
    val quoteTint = MaterialTheme.colorScheme.onSurfaceVariant
    val doneTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)

    val completedCount = tasks.count { it.status == TaskStatus.COMPLETED }
    val runningCount = tasks.count { it.status == TaskStatus.IN_PROGRESS }
    val totalProductiveMs = tasks.filter { it.isComplex }.sumOf { it.productiveMs(nowEpochMs) }
    val totalIdleMs = tasks.filter { it.isComplex }.sumOf { it.idleMs(nowEpochMs) }

    val overallProgress = remember(tasks, nowEpochMs) {
        if (tasks.isEmpty()) 0f
        else tasks.map { it.progressFraction(nowEpochMs) }.average().toFloat().coerceIn(0f, 1f)
    }
    val animatedOverallProgress by animateFloatAsState(
        targetValue = overallProgress,
        label = "overall_day_progress"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Segmented Split Switcher: Today's Tasks | All Notes
        item(key = "today_split_tabs") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TodaySegmentPill(
                        label = TodayInternalTab.TASKS.label,
                        count = tasks.size,
                        selected = activeTab == TodayInternalTab.TASKS,
                        onClick = { activeTab = TodayInternalTab.TASKS },
                        modifier = Modifier.weight(1f)
                    )
                    TodaySegmentPill(
                        label = TodayInternalTab.NOTES.label,
                        count = notes.size,
                        selected = activeTab == TodayInternalTab.NOTES,
                        onClick = { activeTab = TodayInternalTab.NOTES },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (activeTab == TodayInternalTab.TASKS) {
        // Daily Overview Hero Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Today's Tasks",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = dateHeader,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(
                                    text = "${(overallProgress * 100).toInt()}%",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        LinearProgressIndicator(
                            progress = { animatedOverallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = Color(0xFF63E6BE),
                            trackColor = Color.White.copy(alpha = 0.22f),
                            strokeCap = StrokeCap.Round
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            SummaryStatPill(label = "Done", value = "$completedCount/${tasks.size}")
                            SummaryStatPill(label = "Running", value = runningCount.toString())
                            SummaryStatPill(
                                label = "Productive",
                                value = TaskScheduleEngine.formatDurationCompact(totalProductiveMs)
                            )
                            SummaryStatPill(
                                label = "Idle",
                                value = TaskScheduleEngine.formatDurationCompact(totalIdleMs)
                            )
                        }
                    }
                }
            }
        }

        // Label Filter & Grouping Bar
        if (tasks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "filter_all") {
                            FilterChip(
                                selected = effectiveLabelFilter == null,
                                onClick = { onSelectLabelFilter(null) },
                                label = { Text("All (${tasks.size})") }
                            )
                        }
                        items(distinctLabels, key = { "filter_$it" }) { label ->
                            val count = tasks.count { it.task.normalizedLabel == label }
                            FilterChip(
                                selected = effectiveLabelFilter == label,
                                onClick = {
                                    onSelectLabelFilter(if (effectiveLabelFilter == label) null else label)
                                },
                                label = { Text("$label ($count)") }
                            )
                        }
                    }

                    FilterChip(
                        selected = groupByLabel,
                        onClick = onToggleGroupByLabel,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ViewAgenda,
                                contentDescription = "Group by label",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (groupByLabel) "Grouped" else "List") }
                    )
                }
            }
        }

        if (tasks.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TaskAlt,
                            contentDescription = null,
                            modifier = Modifier.size(44.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No activities for today yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Add a Simple task (Done/Not Done + reminders) or a Complex task (Productive & Idle tracking), or load sample tasks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onAddTaskClick) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Task")
                            }
                            OutlinedButton(onClick = onSeedSamples) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Load Samples")
                            }
                        }
                    }
                }
            }
        } else if (groupByLabel && effectiveLabelFilter == null) {
            val grouped = visibleTasks.groupBy { it.task.normalizedLabel }.toSortedMap()
            grouped.forEach { (labelName, groupItems) ->
                item(key = "group_header_$labelName") {
                    val doneInGroup = groupItems.count { it.isDone }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Label,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = labelName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "$doneInGroup/${groupItems.size} done",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(groupItems, key = { it.task.id }) { occurrence ->
                    if (occurrence.isSimple) {
                        SimpleTaskCard(
                            occurrence = occurrence,
                            onToggleDone = { onToggleSimpleDone(occurrence.task.id) },
                            onDeleteRequest = { pendingDeleteTask = occurrence }
                        )
                    } else {
                        ComplexTaskTrackerCard(
                            occurrence = occurrence,
                            nowEpochMs = nowEpochMs,
                            onStart = { onStartTask(occurrence.task.id) },
                            onPause = { onPauseTask(occurrence.task.id) },
                            onResume = { onResumeTask(occurrence.task.id) },
                            onEnd = { onEndTask(occurrence.task.id) },
                            onLogTimeClick = { logTimeTarget = occurrence },
                            onDeleteRequest = { pendingDeleteTask = occurrence }
                        )
                    }
                }
            }
        } else {
            items(visibleTasks, key = { it.task.id }) { occurrence ->
                if (occurrence.isSimple) {
                    SimpleTaskCard(
                        occurrence = occurrence,
                        onToggleDone = { onToggleSimpleDone(occurrence.task.id) },
                        onDeleteRequest = { pendingDeleteTask = occurrence }
                    )
                } else {
                    ComplexTaskTrackerCard(
                        occurrence = occurrence,
                        nowEpochMs = nowEpochMs,
                        onStart = { onStartTask(occurrence.task.id) },
                        onPause = { onPauseTask(occurrence.task.id) },
                        onResume = { onResumeTask(occurrence.task.id) },
                        onEnd = { onEndTask(occurrence.task.id) },
                        onLogTimeClick = { logTimeTarget = occurrence },
                        onDeleteRequest = { pendingDeleteTask = occurrence }
                    )
                }
            }
        }

        } else {
            // ALL NOTES SPLIT VIEW
            item(key = "notes_header_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "All Saved Notes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${notes.size} note${if (notes.size == 1) "" else "s"} • Tap any note to view or edit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onCreateNewNote,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Note", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (notes.isNotEmpty()) {
                item(key = "notes_search") {
                    OutlinedTextField(
                        value = noteSearchQuery,
                        onValueChange = { noteSearchQuery = it },
                        placeholder = { Text("Search notes by title, text, or label...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = if (noteSearchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { noteSearchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (distinctNoteLabels.isNotEmpty()) {
                    item(key = "notes_label_filters") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "note_filter_all") {
                                FilterChip(
                                    selected = effectiveNoteLabel == null,
                                    onClick = { selectedNoteLabel = null },
                                    label = { Text("All (${notes.size})") }
                                )
                            }
                            items(distinctNoteLabels, key = { "note_filter_$it" }) { label ->
                                val count = notes.count { it.normalizedLabel == label }
                                FilterChip(
                                    selected = effectiveNoteLabel == label,
                                    onClick = {
                                        selectedNoteLabel = if (effectiveNoteLabel == label) null else label
                                    },
                                    label = { Text("$label ($count)") }
                                )
                            }
                        }
                    }
                }
            }

            if (filteredNotes.isEmpty()) {
                item(key = "notes_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Notes,
                                contentDescription = null,
                                modifier = Modifier.size(44.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (notes.isEmpty()) "No notes saved yet" else "No matching notes",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (notes.isEmpty()) {
                                    "Create rich-text notes with checklists, highlights, headings, and labels — all your saved notes live right here."
                                } else {
                                    "Try clearing your search or selecting a different label filter."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = onCreateNewNote) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Rich Text Note")
                            }
                        }
                    }
                }
            } else {
                items(filteredNotes, key = { "today_note_${it.id}" }) { note ->
                    val accent = taskAccentColor(note.accentColorIndex)
                    val richPreview = remember(note.contentText, note.spansJson, quoteTint, doneTint) {
                        val parsed = RichTextEngine.deserializeSpans(note.spansJson, note.contentText.length)
                        RichTextRenderer.buildAnnotated(
                            text = note.contentText,
                            spans = parsed,
                            quoteTint = quoteTint,
                            completedChecklistTint = doneTint
                        )
                    }
                    val updatedText = remember(note.updatedAtEpochMs) {
                        Instant.ofEpochMilli(note.updatedAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(noteDateFormatter)
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenNote(note) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            width = if (note.isPinned) 1.5.dp else 1.dp,
                            color = if (note.isPinned) accent.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onTogglePinNote(note.id, !note.isPinned) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = if (note.isPinned) "Unpin" else "Pin",
                                        tint = if (note.isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { pendingDeleteNote = note },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete note",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (note.contentText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = richPreview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = accent.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = note.normalizedLabel,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = updatedText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(84.dp)) }
    }

    pendingDeleteNote?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            title = { Text("Delete note?") },
            text = { Text("Permanently remove \"${target.title}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(target.id)
                        pendingDeleteNote = null
                    }
                ) {
                    Text("Delete", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteNote = null }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteTask?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTask = null },
            title = { Text("Delete task?") },
            text = {
                Text("Remove \"${target.task.title}\", its reminders, and its progress history? This also updates your home screen widgets.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTask(target.task.id)
                        pendingDeleteTask = null
                    }
                ) {
                    Text("Delete", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTask = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    logTimeTarget?.let { target ->
        LogComplexTimeDialog(
            taskTitle = target.task.title,
            onDismiss = { logTimeTarget = null },
            onConfirm = { prodMin, idleMin ->
                onLogComplexTime(target.task.id, prodMin, idleMin)
                logTimeTarget = null
            }
        )
    }
}

@Composable
private fun SummaryStatPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f)
        )
    }
}

@Composable
private fun SimpleTaskCard(
    occurrence: TaskOccurrence,
    onToggleDone: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val task = occurrence.task
    val isDone = occurrence.isDone
    val accent = taskAccentColor(task.accentColorIndex)
    val reminders = task.reminderTimesMinutes

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDone) EmeraldCompleted.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Simple",
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete task",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (task.description.isNotBlank() && task.description != task.title) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Metadata row: Label + Time + Repeat + Reminders
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = task.normalizedLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = TaskScheduleEngine.formatTime(task.startTimeMinutes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Repeat,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = TaskScheduleEngine.formatRepeatBadge(task.repeatType, task.repeatDaysMask),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (reminders.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val reminderText = reminders.joinToString(", ") { TaskScheduleEngine.formatTime(it) }
                    Text(
                        text = "Reminders (${reminders.size}): $reminderText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Done / Not Done toggle CTA
            Button(
                onClick = onToggleDone,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDone) EmeraldCompleted else IndigoPrimary,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                Icon(
                    imageVector = if (isDone) Icons.Filled.Check else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isDone) "Completed (Tap to undo)" else "Mark as Done",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ComplexTaskTrackerCard(
    occurrence: TaskOccurrence,
    nowEpochMs: Long,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
    onLogTimeClick: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    val task = occurrence.task
    val status = occurrence.status
    val accent = taskAccentColor(task.accentColorIndex)
    val progressFraction = occurrence.progressFraction(nowEpochMs)
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        label = "task_progress_${task.id}"
    )
    val productiveMs = occurrence.productiveMs(nowEpochMs)
    val idleMs = occurrence.idleMs(nowEpochMs)
    val efficiency = occurrence.focusEfficiencyPercent(nowEpochMs)
    val plannedMs = occurrence.plannedDurationMs
    val percent = occurrence.progressPercent(nowEpochMs)

    val statusColor = when (status) {
        TaskStatus.NOT_STARTED -> MaterialTheme.colorScheme.onSurfaceVariant
        TaskStatus.IN_PROGRESS -> TealActive
        TaskStatus.PAUSED -> AmberPaused
        TaskStatus.COMPLETED -> EmeraldCompleted
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (status == TaskStatus.IN_PROGRESS) 4.dp else 1.dp
        ),
        border = when (status) {
            TaskStatus.IN_PROGRESS -> BorderStroke(1.5.dp, TealActive.copy(alpha = 0.65f))
            TaskStatus.PAUSED -> BorderStroke(1.5.dp, AmberPaused.copy(alpha = 0.65f))
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Top Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = status.label,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(
                    onClick = onDeleteRequest,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete task",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (task.description.isNotBlank() && task.description != task.title) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Metadata chips: Label + Complex tag + Time Window + Repeat
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = task.normalizedLabel,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Complex",
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "${TaskScheduleEngine.formatTimeRange(task.startTimeMinutes, task.endTimeMinutes)} (${TaskScheduleEngine.formatPlannedDuration(plannedMs)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // Productive vs. Idle Time & Progress Bar section
            AnimatedVisibility(visible = occurrence.isStartedOrFinished || productiveMs > 0L || idleMs > 0L) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (status) {
                                TaskStatus.IN_PROGRESS -> "Active • Tracking productive time"
                                TaskStatus.PAUSED -> "Paused • Accruing idle time"
                                TaskStatus.COMPLETED -> "Completed"
                                TaskStatus.NOT_STARTED -> "Logged time"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor
                        )
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelLarge,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    LinearProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Productive Time / Idle Time / Focus % Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MetricChip(
                            icon = Icons.Filled.Bolt,
                            label = "Productive",
                            value = TaskScheduleEngine.formatDurationVerbose(productiveMs),
                            color = TealActive,
                            modifier = Modifier.weight(1f)
                        )
                        MetricChip(
                            icon = Icons.Filled.HourglassTop,
                            label = "Idle",
                            value = TaskScheduleEngine.formatDurationVerbose(idleMs),
                            color = AmberPaused,
                            modifier = Modifier.weight(1f)
                        )
                        if (efficiency != null) {
                            Surface(
                                color = IndigoPrimary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Focus",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = IndigoPrimary
                                    )
                                    Text(
                                        text = "$efficiency%",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IndigoPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Controls: Start/Pause, Resume, End + Log Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isRunning = status == TaskStatus.IN_PROGRESS
                Button(
                    onClick = if (isRunning) onPause else onStart,
                    modifier = Modifier.weight(1f),
                    enabled = status == TaskStatus.NOT_STARTED || status == TaskStatus.IN_PROGRESS,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) AmberPaused else IndigoPrimary,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (isRunning) "Idle" else "Start",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                FilledTonalButton(
                    onClick = onResume,
                    modifier = Modifier.weight(1f),
                    enabled = status == TaskStatus.PAUSED || status == TaskStatus.COMPLETED,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = TealActive.copy(alpha = 0.16f),
                        contentColor = TealActive
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (status == TaskStatus.COMPLETED) "Restart" else "Resume",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onEnd,
                    modifier = Modifier.weight(1f),
                    enabled = status != TaskStatus.COMPLETED,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldCompleted,
                        contentColor = Color.White,
                        disabledContainerColor = EmeraldCompleted.copy(alpha = 0.2f),
                        disabledContentColor = EmeraldCompleted
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (status == TaskStatus.COMPLETED) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.Stop
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (status == TaskStatus.COMPLETED) "Done" else "End",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onLogTimeClick,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = "Log productive or idle time",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = color
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    color = color,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun LogComplexTimeDialog(
    taskTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (productiveMinutes: Int, idleMinutes: Int) -> Unit
) {
    var productiveInput by remember { mutableStateOf("15") }
    var idleInput by remember { mutableStateOf("5") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Time • $taskTitle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Manually log additional productive or idle minutes for today's session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = productiveInput,
                    onValueChange = { value -> productiveInput = value.filter { it.isDigit() } },
                    label = { Text("Productive Time (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = idleInput,
                    onValueChange = { value -> idleInput = value.filter { it.isDigit() } },
                    label = { Text("Idle Time (minutes)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val prod = productiveInput.toIntOrNull() ?: 0
                    val idle = idleInput.toIntOrNull() ?: 0
                    if (prod > 0 || idle > 0) {
                        onConfirm(prod, idle)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("Log Time")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun TodaySegmentPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        tonalElevation = if (selected) 2.dp else 0.dp,
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
                    },
                    shape = CircleShape
                ) {
                    Text(
                        text = if (count > 99) "99+" else count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
