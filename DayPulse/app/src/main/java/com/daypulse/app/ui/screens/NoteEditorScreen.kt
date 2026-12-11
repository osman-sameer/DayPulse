/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daypulse.app.data.local.LabelEntity
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.domain.RichBlockType
import com.daypulse.app.domain.RichSpanStyle
import com.daypulse.app.domain.RichTextEngine
import com.daypulse.app.domain.RichTextSpan
import com.daypulse.app.ui.components.RichTextRenderer
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TaskAccentColors
import com.daypulse.app.ui.theme.taskAccentColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class EditorSnapshot(
    val textField: TextFieldValue,
    val spans: List<RichTextSpan>
)

private val InlineTextColors: List<Pair<String, Int?>> = listOf(
    "Default" to null,
    "Indigo" to 0xFF3B5BDB.toInt(),
    "Teal" to 0xFF0CA678.toInt(),
    "Amber" to 0xFFD97706.toInt(),
    "Crimson" to 0xFFE03131.toInt(),
    "Violet" to 0xFF7950F2.toInt()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    existingNote: NoteEntity?,
    totalNotesCount: Int,
    availableLabels: List<LabelEntity>,
    onBack: () -> Unit,
    onOpenNotesList: () -> Unit,
    onSaveNote: (
        existingId: Long,
        title: String,
        contentText: String,
        spansJson: String,
        label: String,
        accentColorIndex: Int,
        isPinned: Boolean,
        createdAtEpochMs: Long?
    ) -> Unit,
    onDeleteNote: ((Long) -> Unit)? = null
) {
    val initialText = existingNote?.contentText.orEmpty()
    val initialSpans = remember(existingNote?.id, existingNote?.spansJson) {
        RichTextEngine.deserializeSpans(existingNote?.spansJson, initialText.length)
    }

    var title by remember(existingNote?.id) { mutableStateOf(existingNote?.title.orEmpty()) }
    var textFieldValue by remember(existingNote?.id) {
        mutableStateOf(TextFieldValue(text = initialText, selection = TextRange(initialText.length)))
    }
    var spans by remember(existingNote?.id) { mutableStateOf(initialSpans) }
    var activeTypingStyle by remember(existingNote?.id) { mutableStateOf(RichSpanStyle()) }
    var selectedLabel by remember(existingNote?.id) {
        mutableStateOf(existingNote?.normalizedLabel ?: "General")
    }
    var accentColorIndex by remember(existingNote?.id) {
        mutableIntStateOf(existingNote?.accentColorIndex ?: 0)
    }
    var isPinned by remember(existingNote?.id) { mutableStateOf(existingNote?.isPinned ?: false) }
    var showColorRow by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val undoStack = remember(existingNote?.id) { mutableStateListOf<EditorSnapshot>() }
    val redoStack = remember(existingNote?.id) { mutableStateListOf<EditorSnapshot>() }

    fun pushUndoSnapshot() {
        undoStack.add(EditorSnapshot(textFieldValue, spans))
        if (undoStack.size > 40) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun applyStyleAction(
        updateTyping: (RichSpanStyle) -> RichSpanStyle,
        updateSpans: (List<RichTextSpan>, Int, Int, Int) -> List<RichTextSpan>
    ) {
        val sel = textFieldValue.selection
        if (!sel.collapsed) {
            pushUndoSnapshot()
            val updated = updateSpans(spans, textFieldValue.text.length, sel.min, sel.max)
            spans = updated
            activeTypingStyle = RichTextEngine.inspectSelectionStyle(updated, sel.min, sel.max)
        } else {
            activeTypingStyle = updateTyping(activeTypingStyle)
        }
    }

    val currentToolbarStyle = remember(spans, textFieldValue.selection, activeTypingStyle) {
        if (!textFieldValue.selection.collapsed) {
            RichTextEngine.inspectSelectionStyle(
                spans,
                textFieldValue.selection.min,
                textFieldValue.selection.max
            )
        } else {
            activeTypingStyle
        }
    }

    val quoteTint = MaterialTheme.colorScheme.onSurfaceVariant
    val completedChecklistTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val visualTransformation = remember(spans, quoteTint, completedChecklistTint) {
        RichTextRenderer.visualTransformation(
            spans = spans,
            quoteTint = quoteTint,
            completedChecklistTint = completedChecklistTint
        )
    }

    val labelOptions = remember(availableLabels, selectedLabel) {
        val names = listOf("General") + availableLabels.map { it.name }
        (names + selectedLabel).distinct()
    }

    val wordCount = remember(textFieldValue.text) {
        textFieldValue.text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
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
                    Text(
                        text = if (existingNote == null) "New Note" else "Edit Note",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    // Open Saved Notes Library
                    TextButton(onClick = onOpenNotesList) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Notes,
                            contentDescription = "All Notes",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Notes ($totalNotesCount)")
                    }

                    IconButton(onClick = { isPinned = !isPinned }) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) "Unpin note" else "Pin note",
                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (existingNote != null && onDeleteNote != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete note",
                                tint = RoseEnd
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (title.isBlank() && textFieldValue.text.isBlank()) {
                                onBack()
                                return@Button
                            }
                            val serialized = RichTextEngine.serializeSpans(
                                RichTextEngine.normalizeSpans(spans, textFieldValue.text.length)
                            )
                            onSaveNote(
                                existingNote?.id ?: 0L,
                                title,
                                textFieldValue.text,
                                serialized,
                                selectedLabel,
                                accentColorIndex,
                                isPinned,
                                existingNote?.createdAtEpochMs
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }
            )
        },
        bottomBar = {
            // Sticky Rich Text Formatting Toolbar above keyboard
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Optional expandable text color swatch strip
                    AnimatedVisibility(visible = showColorRow) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Text Color:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            InlineTextColors.forEach { (label, argb) ->
                                val swatchColor = argb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface
                                val isSelected = currentToolbarStyle.colorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                            } else {
                                                Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                            }
                                        )
                                        .clickable {
                                            applyStyleAction(
                                                updateTyping = { it.copy(colorArgb = argb) },
                                                updateSpans = { s, len, a, b ->
                                                    RichTextEngine.setColorOnSelection(s, len, a, b, argb)
                                                }
                                            )
                                            showColorRow = false
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = label,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Undo / Redo
                        FormatIconButton(
                            icon = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Undo",
                            active = false,
                            enabled = undoStack.isNotEmpty(),
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    redoStack.add(EditorSnapshot(textFieldValue, spans))
                                    val prev = undoStack.removeAt(undoStack.lastIndex)
                                    textFieldValue = prev.textField
                                    spans = prev.spans
                                }
                            }
                        )
                        FormatIconButton(
                            icon = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Redo",
                            active = false,
                            enabled = redoStack.isNotEmpty(),
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    undoStack.add(EditorSnapshot(textFieldValue, spans))
                                    val next = redoStack.removeAt(redoStack.lastIndex)
                                    textFieldValue = next.textField
                                    spans = next.spans
                                }
                            }
                        )

                        ToolbarDivider()

                        // Bold / Italic / Underline / Strikethrough / Highlight
                        FormatIconButton(
                            icon = Icons.Filled.FormatBold,
                            contentDescription = "Bold",
                            active = currentToolbarStyle.bold,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(bold = !it.bold) },
                                    updateSpans = RichTextEngine::toggleBoldOnSelection
                                )
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatItalic,
                            contentDescription = "Italic",
                            active = currentToolbarStyle.italic,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(italic = !it.italic) },
                                    updateSpans = RichTextEngine::toggleItalicOnSelection
                                )
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatUnderlined,
                            contentDescription = "Underline",
                            active = currentToolbarStyle.underline,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(underline = !it.underline) },
                                    updateSpans = RichTextEngine::toggleUnderlineOnSelection
                                )
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatStrikethrough,
                            contentDescription = "Strikethrough",
                            active = currentToolbarStyle.strikethrough,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(strikethrough = !it.strikethrough) },
                                    updateSpans = RichTextEngine::toggleStrikethroughOnSelection
                                )
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.BorderColor,
                            contentDescription = "Highlight",
                            active = currentToolbarStyle.highlight,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(highlight = !it.highlight) },
                                    updateSpans = RichTextEngine::toggleHighlightOnSelection
                                )
                            }
                        )

                        ToolbarDivider()

                        // H1 / H2 Heading Pills
                        FormatTextToggle(
                            label = "H1",
                            active = currentToolbarStyle.headingLevel == 1,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(headingLevel = if (it.headingLevel == 1) 0 else 1) },
                                    updateSpans = { s, len, a, b -> RichTextEngine.setHeadingOnSelection(s, len, a, b, 1) }
                                )
                            }
                        )
                        FormatTextToggle(
                            label = "H2",
                            active = currentToolbarStyle.headingLevel == 2,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { it.copy(headingLevel = if (it.headingLevel == 2) 0 else 2) },
                                    updateSpans = { s, len, a, b -> RichTextEngine.setHeadingOnSelection(s, len, a, b, 2) }
                                )
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatColorText,
                            contentDescription = "Text color",
                            active = showColorRow || currentToolbarStyle.colorArgb != null,
                            tintOverride = currentToolbarStyle.colorArgb?.let { Color(it) },
                            onClick = { showColorRow = !showColorRow }
                        )

                        ToolbarDivider()

                        // Block Formatting: Bullets, Numbered, Checklist, Quote
                        FormatIconButton(
                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                            contentDescription = "Bullet list",
                            active = false,
                            onClick = {
                                pushUndoSnapshot()
                                val res = RichTextEngine.toggleBlockPrefix(
                                    text = textFieldValue.text,
                                    spans = spans,
                                    selStart = textFieldValue.selection.min,
                                    selEnd = textFieldValue.selection.max,
                                    blockType = RichBlockType.BULLET
                                )
                                textFieldValue = TextFieldValue(
                                    text = res.text,
                                    selection = TextRange(res.selectionStart, res.selectionEnd)
                                )
                                spans = res.spans
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatListNumbered,
                            contentDescription = "Numbered list",
                            active = false,
                            onClick = {
                                pushUndoSnapshot()
                                val res = RichTextEngine.toggleNumberedList(
                                    text = textFieldValue.text,
                                    spans = spans,
                                    selStart = textFieldValue.selection.min,
                                    selEnd = textFieldValue.selection.max
                                )
                                textFieldValue = TextFieldValue(
                                    text = res.text,
                                    selection = TextRange(res.selectionStart, res.selectionEnd)
                                )
                                spans = res.spans
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.Checklist,
                            contentDescription = "Checklist item",
                            active = false,
                            onClick = {
                                pushUndoSnapshot()
                                val res = RichTextEngine.toggleBlockPrefix(
                                    text = textFieldValue.text,
                                    spans = spans,
                                    selStart = textFieldValue.selection.min,
                                    selEnd = textFieldValue.selection.max,
                                    blockType = RichBlockType.CHECKLIST
                                )
                                textFieldValue = TextFieldValue(
                                    text = res.text,
                                    selection = TextRange(res.selectionStart, res.selectionEnd)
                                )
                                spans = res.spans
                            }
                        )
                        FormatIconButton(
                            icon = Icons.Filled.FormatQuote,
                            contentDescription = "Quote block",
                            active = false,
                            onClick = {
                                pushUndoSnapshot()
                                val res = RichTextEngine.toggleBlockPrefix(
                                    text = textFieldValue.text,
                                    spans = spans,
                                    selStart = textFieldValue.selection.min,
                                    selEnd = textFieldValue.selection.max,
                                    blockType = RichBlockType.QUOTE
                                )
                                textFieldValue = TextFieldValue(
                                    text = res.text,
                                    selection = TextRange(res.selectionStart, res.selectionEnd)
                                )
                                spans = res.spans
                            }
                        )

                        ToolbarDivider()

                        FormatIconButton(
                            icon = Icons.Filled.FormatClear,
                            contentDescription = "Clear formatting",
                            active = false,
                            onClick = {
                                applyStyleAction(
                                    updateTyping = { RichSpanStyle() },
                                    updateSpans = { s, len, a, b ->
                                        RichTextEngine.transformSelectionStyle(s, len, a, b) { RichSpanStyle() }
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Label + Accent Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(labelOptions, key = { it }) { labelName ->
                        FilterChip(
                            selected = selectedLabel == labelName,
                            onClick = { selectedLabel = labelName },
                            label = { Text(labelName, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                // Compact color dot selector cycling/picking accent
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TaskAccentColors.take(4).forEachIndexed { idx, color ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(color)
                                .then(
                                    if (accentColorIndex == idx) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    } else Modifier
                                )
                                .clickable { accentColorIndex = idx }
                        )
                    }
                }
            }

            // Editor Paper Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    // Accent strip + Title input
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(28.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(taskAccentColor(accentColorIndex))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        BasicTextField(
                            value = title,
                            onValueChange = { title = it },
                            textStyle = MaterialTheme.typography.headlineMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 22.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { innerTextField ->
                                if (title.isEmpty()) {
                                    Text(
                                        text = "Note title...",
                                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Rich Text Body Input
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { incoming ->
                            val oldText = textFieldValue.text
                            val newText = incoming.text
                            if (oldText != newText) {
                                pushUndoSnapshot()
                                spans = RichTextEngine.applyTextEdit(
                                    oldText = oldText,
                                    newText = newText,
                                    oldSpans = spans,
                                    activeTypingStyle = activeTypingStyle
                                )
                            } else if (incoming.selection != textFieldValue.selection && incoming.selection.collapsed) {
                                // Sync toolbar toggles to cursor position when moving cursor
                                activeTypingStyle = RichTextEngine.inspectSelectionStyle(
                                    spans,
                                    incoming.selection.start,
                                    incoming.selection.end
                                )
                            }
                            textFieldValue = incoming
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 24.sp
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = visualTransformation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        decorationBox = { innerTextField ->
                            if (textFieldValue.text.isEmpty()) {
                                Text(
                                    text = "Start writing your note... Use the toolbar below for bold, italic, underline, highlights, headings, colors, lists, checklists, and quotes.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            innerTextField()
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "$wordCount word${if (wordCount == 1) "" else "s"} • ${textFieldValue.text.length} chars",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!currentToolbarStyle.isPlain) {
                            Text(
                                text = "Formatting active",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && existingNote != null && onDeleteNote != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete note?") },
            text = { Text("Permanently remove \"${existingNote.title}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteNote(existingNote.id)
                    }
                ) {
                    Text("Delete", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListScreen(
    notes: List<NoteEntity>,
    onBack: () -> Unit,
    onCreateNewNote: () -> Unit,
    onOpenNote: (NoteEntity) -> Unit,
    onTogglePin: (Long, Boolean) -> Unit,
    onDeleteNote: (Long) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<NoteEntity?>(null) }

    val distinctLabels = remember(notes) {
        notes.map { it.normalizedLabel }.distinct().sorted()
    }
    val filteredNotes = remember(notes, searchQuery, selectedLabel) {
        val q = searchQuery.trim().lowercase()
        notes.filter { note ->
            val labelMatches = selectedLabel == null || note.normalizedLabel == selectedLabel
            val textMatches = q.isEmpty() ||
                note.title.lowercase().contains(q) ||
                note.contentText.lowercase().contains(q) ||
                note.normalizedLabel.lowercase().contains(q)
            labelMatches && textMatches
        }
    }
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.getDefault())
    }
    val quoteTint = MaterialTheme.colorScheme.onSurfaceVariant
    val doneTint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)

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
                    Text(
                        text = "My Notes (${notes.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCreateNewNote,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Filled.Edit, contentDescription = "Create new note")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search notes by title, text, or label...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (distinctLabels.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedLabel == null,
                            onClick = { selectedLabel = null },
                            label = { Text("All (${notes.size})") }
                        )
                    }
                    items(distinctLabels, key = { it }) { label ->
                        FilterChip(
                            selected = selectedLabel == label,
                            onClick = { selectedLabel = if (selectedLabel == label) null else label },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredNotes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Notes,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (notes.isEmpty()) "No notes saved yet" else "No matching notes",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onCreateNewNote) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create Rich Text Note")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filteredNotes, key = { it.id }) { note ->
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
                                .format(dateFormatter)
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onTogglePin(note.id, !note.isPinned) },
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
                                        onClick = { pendingDelete = note },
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
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete note?") },
            text = { Text("Permanently remove \"${target.title}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteNote(target.id)
                        pendingDelete = null
                    }
                ) {
                    Text("Delete", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FormatIconButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    onClick: () -> Unit
) {
    val bgColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        tintOverride != null -> tintOverride
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun FormatTextToggle(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val bgColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}
