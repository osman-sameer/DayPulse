/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.local.GroupMessageEntity
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.model.ActiveLiveLocationShare
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.FriendReminderPayload
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.SharedLocationPayload
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.messaging.DayPulseSticker
import com.daypulse.app.messaging.StagedRichMedia
import com.daypulse.app.messaging.VoiceNoteRecorder
import com.daypulse.app.ui.components.BuiltInImageViewerDialog
import com.daypulse.app.ui.components.BuiltInVideoPlayerDialog
import com.daypulse.app.ui.components.ChatWallpaperBackground
import com.daypulse.app.ui.components.LocationMapViewerDialog
import com.daypulse.app.ui.components.LocationShareDialog
import com.daypulse.app.ui.components.RichMediaChatInputField
import com.daypulse.app.ui.components.StickerPickerTray
import com.daypulse.app.ui.theme.AmberPaused
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import kotlinx.coroutines.delay
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatThreadScreen(
    group: ChatGroupEntity,
    myUserId: String,
    onlinePeerIds: Set<String>,
    allFriends: List<FriendEntity>,
    allGroups: List<ChatGroupEntity> = emptyList(),
    messages: List<GroupMessageEntity>,
    transferProgress: Map<String, Float> = emptyMap(),
    myActiveLiveShare: ActiveLiveLocationShare? = null,
    chatWallpaper: ChatWallpaperSettings = ChatWallpaperSettings(),
    readReceiptsEnabled: Boolean = true,
    myTasks: List<TaskEntity>,
    myNotes: List<NoteEntity>,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendRichMedia: (StagedRichMedia) -> Unit = {},
    onSendBuiltInSticker: (DayPulseSticker) -> Unit = {},
    onEditText: (messageId: String, newText: String) -> Unit = { _, _ -> },
    onForwardText: (text: String, peerIds: List<String>, groupIds: List<String>) -> Unit = { _, _, _ -> },
    onSendVoiceNote: (rawAudioFile: File, durationMs: Long) -> Unit,
    onVoiceNoteFeedback: (String) -> Unit,
    onPickPhotoOrVideo: () -> Unit,
    onPickDocumentFile: () -> Unit,
    onOpenMediaFile: (localPath: String, mimeType: String) -> Unit,
    onSaveMediaFile: (localPath: String, fileName: String, mimeType: String) -> Unit,
    onShareTask: (TaskEntity) -> Unit,
    onShareNote: (NoteEntity) -> Unit,
    onSendGroupReminder: (FriendReminderPayload) -> Unit,
    onOpenTripPlanner: () -> Unit = {},
    onShareLocationMarker: (SharedLocationPayload) -> Unit = {},
    onStartLiveLocation: (label: String, durationMin: Int, lat: Double, lng: Double) -> Unit = { _, _, _, _ -> },
    onStopLiveLocation: () -> Unit = {},
    onImportSharedTask: (GroupMessageEntity) -> Unit,
    onImportSharedNote: (GroupMessageEntity) -> Unit,
    onAcceptReminder: (GroupMessageEntity) -> Unit,
    onDeclineAction: (String) -> Unit,
    onRenameGroup: (String) -> Unit,
    onAddMembers: (List<String>) -> Unit,
    onClearChat: () -> Unit,
    onLeaveGroup: () -> Unit
) {
    val context = LocalContext.current
    val members = remember(group.membersJson) { group.members }
    val memberIds = remember(members) { members.map { it.peerId }.toSet() }
    val onlineCount = remember(members, onlinePeerIds, myUserId) {
        members.count { it.peerId != myUserId && it.peerId in onlinePeerIds }
    }
    val addableFriends = remember(allFriends, memberIds) {
        allFriends.filter { it.status == FriendStatus.ACCEPTED && it.peerId !in memberIds }
    }

    var messageInput by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<GroupMessageEntity?>(null) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAttachmentTray by remember { mutableStateOf(false) }
    var showStickerTray by remember { mutableStateOf(false) }
    var showTaskPicker by remember { mutableStateOf(false) }
    var showNotePicker by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var viewingLocation by remember { mutableStateOf<Pair<SharedLocationPayload, String>?>(null) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showMembersDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var actionMenuMessage by remember { mutableStateOf<GroupMessageEntity?>(null) }
    var forwardingText by remember { mutableStateOf<String?>(null) }
    var showAddMembersDialog by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var previewImagePayload by remember { mutableStateOf<SharedMediaPayload?>(null) }
    var previewVideoPayload by remember { mutableStateOf<SharedMediaPayload?>(null) }
    var activePlayingVoiceId by remember { mutableStateOf<String?>(null) }

    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var waveformBars by remember { mutableStateOf(List(16) { 0.14f }) }

    LaunchedEffect(editingMessage?.id) {
        while (true) {
            nowEpochMs = System.currentTimeMillis()
            val curEdit = editingMessage
            if (curEdit != null && !MeshProtocol.canEditMessage(curEdit.direction, curEdit.messageType, curEdit.createdAtEpochMs, nowEpochMs)) {
                editingMessage = null
                messageInput = ""
                onVoiceNoteFeedback("5-minute edit window expired")
            }
            delay(if (editingMessage != null) 1_000L else 15_000L)
        }
    }

    fun beginVoiceRecording() {
        showAttachmentTray = false
        activePlayingVoiceId = null
        if (voiceRecorder.start()) {
            isRecordingVoice = true
            recordingElapsedMs = 0L
            waveformBars = List(16) { 0.14f }
        } else {
            onVoiceNoteFeedback("Could not start microphone recording")
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) beginVoiceRecording()
        else onVoiceNoteFeedback("Microphone permission is needed for voice notes")
    }

    fun requestOrStartVoiceRecording() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) beginVoiceRecording()
        else recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            val amp = voiceRecorder.pollNormalizedAmplitude()
            waveformBars = waveformBars.drop(1) + amp
            if (recordingElapsedMs >= VoiceNoteRecorder.MAX_DURATION_MS) {
                isRecordingVoice = false
                val recorded = voiceRecorder.stop()
                if (recorded != null) onSendVoiceNote(recorded.file, recorded.durationMs)
                break
            }
            delay(120L)
        }
    }

    DisposableEffect(voiceRecorder) {
        onDispose { voiceRecorder.cancel() }
    }

    val attachRotation by animateFloatAsState(
        targetValue = if (showAttachmentTray) 45f else 0f,
        label = "group_attach_rotation"
    )
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()) }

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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column(
                        modifier = Modifier.clickable { showMembersDialog = true }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "End-to-End Encrypted",
                                tint = EmeraldCompleted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "${members.size} members" + if (onlineCount > 0) " • $onlineCount online • Tap for info" else " • Local E2EE",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (onlineCount > 0) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenTripPlanner) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = "Group Trip Planner Map",
                            tint = EmeraldCompleted
                        )
                    }
                    IconButton(onClick = { showMembersDialog = true }) {
                        Icon(Icons.Filled.Groups, contentDescription = "Group members")
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More group options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Trip Planner Map") },
                                leadingIcon = { Icon(Icons.Filled.Map, contentDescription = null, tint = EmeraldCompleted) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenTripPlanner()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Rename Group") },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    showRenameDialog = true
                                }
                            )
                            if (addableFriends.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Add Members") },
                                    leadingIcon = { Icon(Icons.Filled.GroupAdd, contentDescription = null, tint = TealActive) },
                                    onClick = {
                                        showMoreMenu = false
                                        showAddMembersDialog = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Send Group Reminder") },
                                leadingIcon = { Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    showMoreMenu = false
                                    showReminderDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear Group Chat", color = RoseEnd) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = RoseEnd) },
                                onClick = {
                                    showMoreMenu = false
                                    showClearChatDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Leave Group", color = RoseEnd) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = RoseEnd) },
                                onClick = {
                                    showMoreMenu = false
                                    showLeaveDialog = true
                                }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    AnimatedVisibility(
                        visible = showAttachmentTray,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.PhotoLibrary,
                                    label = "Photo/Video",
                                    tint = Color(0xFF3B82F6),
                                    onClick = {
                                        showAttachmentTray = false
                                        onPickPhotoOrVideo()
                                    }
                                )
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.AttachFile,
                                    label = "File/Doc",
                                    tint = TealActive,
                                    onClick = {
                                        showAttachmentTray = false
                                        onPickDocumentFile()
                                    }
                                )
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.LocationOn,
                                    label = "Location",
                                    tint = RoseEnd,
                                    onClick = {
                                        showAttachmentTray = false
                                        showLocationDialog = true
                                    }
                                )
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.Map,
                                    label = "Trip Map",
                                    tint = EmeraldCompleted,
                                    onClick = {
                                        showAttachmentTray = false
                                        onOpenTripPlanner()
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.TaskAlt,
                                    label = "Task",
                                    tint = EmeraldCompleted,
                                    onClick = {
                                        showAttachmentTray = false
                                        showTaskPicker = true
                                    }
                                )
                                ChatAttachmentOptionTile(
                                    icon = Icons.AutoMirrored.Filled.Notes,
                                    label = "Note",
                                    tint = Color(0xFF8B5CF6),
                                    onClick = {
                                        showAttachmentTray = false
                                        showNotePicker = true
                                    }
                                )
                                ChatAttachmentOptionTile(
                                    icon = Icons.Filled.NotificationsActive,
                                    label = "Reminder",
                                    tint = AmberPaused,
                                    onClick = {
                                        showAttachmentTray = false
                                        showReminderDialog = true
                                    }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }

                    if (editingMessage != null) {
                        val activeEdit = editingMessage!!
                        val remainingMs = MeshProtocol.remainingEditMs(activeEdit.createdAtEpochMs, nowEpochMs)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Editing message • ${MeshProtocol.formatRemainingEditTime(remainingMs)} left",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = activeEdit.bodyText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingMessage = null
                                        messageInput = ""
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Cancel editing",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isRecordingVoice) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    isRecordingVoice = false
                                    voiceRecorder.cancel()
                                    onVoiceNoteFeedback("Voice note discarded")
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(RoseEnd.copy(alpha = 0.14f))
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Cancel", tint = RoseEnd, modifier = Modifier.size(21.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                color = RoseEnd.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, RoseEnd.copy(alpha = 0.35f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(RoseEnd)
                                    )
                                    Text(
                                        text = MeshProtocol.formatDuration(recordingElapsedMs),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RoseEnd,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        waveformBars.forEach { level ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height((4 + (level * 18f)).dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(RoseEnd.copy(alpha = 0.78f))
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            IconButton(
                                onClick = {
                                    isRecordingVoice = false
                                    val recorded = voiceRecorder.stop()
                                    if (recorded != null) {
                                        onSendVoiceNote(recorded.file, recorded.durationMs)
                                    } else {
                                        onVoiceNoteFeedback("Recording too short — hold a bit longer")
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(EmeraldCompleted)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice note", tint = Color.White)
                            }
                        }
                    } else {
                        AnimatedVisibility(visible = showStickerTray) {
                            StickerPickerTray(
                                onSelectSticker = { sticker ->
                                    showStickerTray = false
                                    onSendBuiltInSticker(sticker)
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    showStickerTray = false
                                    showAttachmentTray = !showAttachmentTray
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (showAttachmentTray) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = if (showAttachmentTray) "Close attachments" else "Attach",
                                    tint = if (showAttachmentTray) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .rotate(attachRotation)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    showAttachmentTray = false
                                    showStickerTray = !showStickerTray
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (showStickerTray) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EmojiEmotions,
                                    contentDescription = if (showStickerTray) "Close stickers" else "Stickers & GIFs",
                                    tint = if (showStickerTray) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            RichMediaChatInputField(
                                value = messageInput,
                                onValueChange = { messageInput = it },
                                placeholder = if (editingMessage != null) "Edit your message..." else "Message ${group.name}...",
                                onReceiveRichMedia = { staged ->
                                    showAttachmentTray = false
                                    showStickerTray = false
                                    onSendRichMedia(staged)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val hasText = messageInput.isNotBlank()
                            val isEditingNow = editingMessage != null
                            IconButton(
                                onClick = {
                                    if (isEditingNow) {
                                        val target = editingMessage!!
                                        val clean = messageInput.trim()
                                        if (clean.isNotEmpty()) {
                                            onEditText(target.id, clean)
                                            editingMessage = null
                                            messageInput = ""
                                        }
                                    } else if (hasText) {
                                        showAttachmentTray = false
                                        showStickerTray = false
                                        onSendText(messageInput.trim())
                                        messageInput = ""
                                    } else {
                                        showStickerTray = false
                                        requestOrStartVoiceRecording()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isEditingNow) EmeraldCompleted else MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = when {
                                        isEditingNow -> Icons.Filled.Check
                                        hasText -> Icons.AutoMirrored.Filled.Send
                                        else -> Icons.Filled.Mic
                                    },
                                    contentDescription = when {
                                        isEditingNow -> "Save edited message"
                                        hasText -> "Send message"
                                        else -> "Record voice note"
                                    },
                                    tint = if (isEditingNow) Color.White else MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            ChatWallpaperBackground(
                wallpaper = chatWallpaper,
                modifier = Modifier.fillMaxSize()
            )
            val savedTripPlan = remember(group.tripPlanJson) { group.tripPlan }
            Column(modifier = Modifier.fillMaxSize()) {
                if (myActiveLiveShare != null) {
                    LiveLocationActiveBanner(
                        share = myActiveLiveShare,
                        nowEpochMs = nowEpochMs,
                        onStop = onStopLiveLocation
                    )
                }
                if (savedTripPlan.stops.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = EmeraldCompleted.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenTripPlanner() }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Map,
                                contentDescription = null,
                                tint = EmeraldCompleted,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val distTxt = if (savedTripPlan.stops.size >= 2) {
                                " • ${MeshProtocol.formatDistance(MeshProtocol.totalTripDistanceKm(savedTripPlan.stops))}"
                            } else ""
                            Text(
                                text = "Trip Map: ${savedTripPlan.tripTitle} (${savedTripPlan.stops.size} stops$distTxt)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldCompleted,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            if (messages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = TealActive,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Welcome to ${group.name}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Messages, tasks, notes, reminders, media & voice notes are end-to-end encrypted for all ${members.size} members over local Wi-Fi & Bluetooth.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val timeLabel = remember(msg.createdAtEpochMs) {
                            Instant.ofEpochMilli(msg.createdAtEpochMs)
                                .atZone(ZoneId.systemDefault())
                                .format(timeFormatter)
                        }
                        val editableNow = MeshProtocol.canEditMessage(
                            direction = msg.direction,
                            messageType = msg.messageType,
                            createdAtEpochMs = msg.createdAtEpochMs,
                            nowEpochMs = nowEpochMs
                        )
                        ChatMessageBubble(
                            message = msg.toChatMessageEntity(),
                            timeLabel = timeLabel,
                            transferProgress = transferProgress[msg.id],
                            isVoiceActive = activePlayingVoiceId == msg.id,
                            onVoiceActiveChanged = { shouldPlay ->
                                activePlayingVoiceId = if (shouldPlay) msg.id else if (activePlayingVoiceId == msg.id) null else activePlayingVoiceId
                            },
                            onImportTask = { onImportSharedTask(msg) },
                            onImportNote = { onImportSharedNote(msg) },
                            onAcceptReminder = { onAcceptReminder(msg) },
                            onDeclineAction = { onDeclineAction(msg.id) },
                            onPreviewImage = { media -> previewImagePayload = media },
                            onPlayVideo = { media -> previewVideoPayload = media },
                            onOpenMedia = onOpenMediaFile,
                            onSaveMedia = onSaveMediaFile,
                            onViewLocation = { loc, senderTitle ->
                                viewingLocation = loc to senderTitle
                            },
                            onOpenTripMap = onOpenTripPlanner,
                            senderNameBadge = msg.senderName,
                            isEditableNow = editableNow,
                            readReceiptsEnabled = readReceiptsEnabled,
                            onEditClick = if (editableNow) {
                                {
                                    showAttachmentTray = false
                                    editingMessage = msg
                                    messageInput = msg.bodyText
                                }
                            } else null,
                            onTextActionClick = if (msg.messageType == ChatMessageType.TEXT) {
                                {
                                    actionMenuMessage = msg
                                }
                            } else null
                        )
                    }
                }
            }
            }
        }
    }

    actionMenuMessage?.let { targetMsg ->
        val canEditTarget = MeshProtocol.canEditMessage(
            direction = targetMsg.direction,
            messageType = targetMsg.messageType,
            createdAtEpochMs = targetMsg.createdAtEpochMs,
            nowEpochMs = nowEpochMs
        )
        TextMessageActionDialog(
            bodyText = targetMsg.bodyText,
            canEdit = canEditTarget,
            onCopy = {
                copyMessageToClipboard(context, targetMsg.bodyText)
                onVoiceNoteFeedback("Copied to clipboard")
                actionMenuMessage = null
            },
            onForward = {
                forwardingText = targetMsg.bodyText
                actionMenuMessage = null
            },
            onEdit = {
                showAttachmentTray = false
                editingMessage = targetMsg
                messageInput = targetMsg.bodyText
                actionMenuMessage = null
            },
            onDismiss = { actionMenuMessage = null }
        )
    }

    forwardingText?.let { rawText ->
        ForwardMessageDialog(
            messageText = rawText,
            friends = allFriends,
            groups = allGroups,
            onConfirmForward = { peerIds, groupIds ->
                forwardingText = null
                onForwardText(formatForwardedText(rawText), peerIds, groupIds)
            },
            onDismiss = { forwardingText = null }
        )
    }

    if (showMembersDialog) {
        AlertDialog(
            onDismissRequest = { showMembersDialog = false },
            icon = { Icon(Icons.Filled.Groups, contentDescription = null, tint = TealActive) },
            title = { Text("${group.name} (${members.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    members.forEach { m ->
                        val isMe = m.peerId == myUserId
                        val isOnline = isMe || m.peerId in onlinePeerIds
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isMe) "${m.displayName} (You)" else m.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = m.handle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (isOnline) "Online" else "Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOnline) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (addableFriends.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = {
                                showMembersDialog = false
                                showAddMembersDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Friends to Group")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMembersDialog = false }) { Text("Close") }
            }
        )
    }

    if (showRenameDialog) {
        var nameInput by remember(group.name) { mutableStateOf(group.name) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Rename Group") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Group Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            showRenameDialog = false
                            onRenameGroup(nameInput.trim())
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddMembersDialog) {
        var pickedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
        AlertDialog(
            onDismissRequest = { showAddMembersDialog = false },
            title = { Text("Add Members") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    addableFriends.forEach { friend ->
                        val checked = friend.peerId in pickedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    pickedIds = if (checked) pickedIds - friend.peerId else pickedIds + friend.peerId
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { now ->
                                    pickedIds = if (now) pickedIds + friend.peerId else pickedIds - friend.peerId
                                }
                            )
                            Column {
                                Text(friend.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(friend.handle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = pickedIds.isNotEmpty(),
                    onClick = {
                        showAddMembersDialog = false
                        onAddMembers(pickedIds.toList())
                    }
                ) { Text("Add (${pickedIds.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showAddMembersDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showTaskPicker) {
        ShareTaskPickerDialog(
            tasks = myTasks,
            onDismiss = { showTaskPicker = false },
            onSelectTask = { task ->
                showTaskPicker = false
                onShareTask(task)
            }
        )
    }

    if (showNotePicker) {
        ShareNotePickerDialog(
            notes = myNotes,
            onDismiss = { showNotePicker = false },
            onSelectNote = { note ->
                showNotePicker = false
                onShareNote(note)
            }
        )
    }

    if (showReminderDialog) {
        CreateFriendReminderDialog(
            friendName = group.name,
            isVipPartner = false,
            onDismiss = { showReminderDialog = false },
            onSendReminder = { payload ->
                showReminderDialog = false
                onSendGroupReminder(payload)
            }
        )
    }

    if (showLocationDialog) {
        LocationShareDialog(
            recipientLabel = group.name,
            onShareMarker = { payload ->
                showLocationDialog = false
                onShareLocationMarker(payload)
            },
            onStartLiveLocation = { label, durationMin, lat, lng ->
                showLocationDialog = false
                onStartLiveLocation(label, durationMin, lat, lng)
            },
            onDismiss = { showLocationDialog = false }
        )
    }

    viewingLocation?.let { (loc, senderTitle) ->
        LocationMapViewerDialog(
            location = loc,
            senderTitle = senderTitle,
            onDismiss = { viewingLocation = null }
        )
    }

    previewImagePayload?.let { media ->
        BuiltInImageViewerDialog(
            media = media,
            onDismiss = { previewImagePayload = null },
            onOpenExternally = { onOpenMediaFile(media.localPath, media.mimeType) },
            onSaveToGallery = { onSaveMediaFile(media.localPath, media.fileName, media.mimeType) }
        )
    }

    previewVideoPayload?.let { media ->
        BuiltInVideoPlayerDialog(
            media = media,
            onDismiss = { previewVideoPayload = null },
            onOpenExternally = { onOpenMediaFile(media.localPath, media.mimeType) },
            onSaveToGallery = { onSaveMediaFile(media.localPath, media.fileName, media.mimeType) }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            icon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = RoseEnd) },
            title = { Text("Clear ${group.name}?") },
            text = {
                Text("This clears all local messages and media in ${group.name} on this phone while keeping you in the group.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatDialog = false
                        activePlayingVoiceId = null
                        onClearChat()
                    }
                ) { Text("Clear Chat", color = RoseEnd, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            icon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = RoseEnd) },
            title = { Text("Leave ${group.name}?") },
            text = {
                Text("You will be removed from ${group.name} and its local messages on this device will be deleted.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveDialog = false
                        activePlayingVoiceId = null
                        onLeaveGroup()
                    }
                ) { Text("Leave Group", color = RoseEnd, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}
