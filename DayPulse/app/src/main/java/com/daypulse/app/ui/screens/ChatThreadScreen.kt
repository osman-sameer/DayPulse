/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaPlayer
import android.os.Build
import android.widget.ImageView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.local.ChatMessageEntity
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.model.ActiveLiveLocationShare
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.FriendReminderPayload
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.MessageActionState
import com.daypulse.app.data.model.MessageDirection
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.SharedLocationPayload
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.data.model.VipStatus
import com.daypulse.app.domain.RichTextEngine
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.messaging.DayPulseSticker
import com.daypulse.app.messaging.StagedRichMedia
import com.daypulse.app.messaging.VoiceNoteRecorder
import com.daypulse.app.ui.components.BuiltInImageViewerDialog
import com.daypulse.app.ui.components.BuiltInVideoPlayerDialog
import com.daypulse.app.ui.components.ChatWallpaperBackground
import com.daypulse.app.ui.components.InteractiveOsmMapView
import com.daypulse.app.ui.components.LocationMapViewerDialog
import com.daypulse.app.ui.components.LocationShareDialog
import com.daypulse.app.ui.components.MapPinMarker
import com.daypulse.app.ui.components.RichMediaChatInputField
import com.daypulse.app.ui.components.RichTextRenderer
import com.daypulse.app.ui.components.StickerPickerTray
import com.daypulse.app.ui.components.VipWallpaperPickerDialog
import com.daypulse.app.ui.components.openCoordinatesInExternalMaps
import com.daypulse.app.ui.theme.AmberPaused
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatThreadScreen(
    friend: FriendEntity,
    isOnline: Boolean,
    onlineTransportLabel: String,
    messages: List<ChatMessageEntity>,
    transferProgress: Map<String, Float> = emptyMap(),
    activeLiveShare: ActiveLiveLocationShare? = null,
    safetyCode: String = "",
    chatWallpaper: ChatWallpaperSettings = ChatWallpaperSettings(),
    vipWallpaperSyncEnabled: Boolean = false,
    shareLastSeen: Boolean = true,
    readReceiptsEnabled: Boolean = true,
    myTasks: List<TaskEntity>,
    myNotes: List<NoteEntity>,
    allFriends: List<FriendEntity> = emptyList(),
    allGroups: List<ChatGroupEntity> = emptyList(),
    openReminderComposerInitially: Boolean = false,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendRichMedia: (StagedRichMedia) -> Unit = {},
    onSendBuiltInSticker: (DayPulseSticker) -> Unit = {},
    onEditText: (messageId: String, newText: String) -> Unit = { _, _ -> },
    onForwardText: (text: String, peerIds: List<String>, groupIds: List<String>) -> Unit = { _, _, _ -> },
    onSendVoiceNote: (rawAudioFile: File, durationMs: Long) -> Unit = { _, _ -> },
    onVoiceNoteFeedback: (String) -> Unit = {},
    onStartVoiceCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onExchangeEncryptionKey: () -> Unit = {},
    onPickPhotoOrVideo: () -> Unit,
    onPickDocumentFile: () -> Unit,
    onOpenMediaFile: (localPath: String, mimeType: String) -> Unit,
    onSaveMediaFile: (localPath: String, fileName: String, mimeType: String) -> Unit,
    onShareTask: (TaskEntity) -> Unit,
    onShareNote: (NoteEntity) -> Unit,
    onSendFriendReminder: (FriendReminderPayload) -> Unit,
    onShareLocationMarker: (SharedLocationPayload) -> Unit = {},
    onStartLiveLocation: (label: String, durationMin: Int, lat: Double, lng: Double) -> Unit = { _, _, _, _ -> },
    onStopLiveLocation: () -> Unit = {},
    onImportSharedTask: (ChatMessageEntity) -> Unit,
    onImportSharedNote: (ChatMessageEntity) -> Unit,
    onAcceptFriendReminder: (ChatMessageEntity) -> Unit,
    onDeclineMessageAction: (String) -> Unit,
    onSendVipRequest: () -> Unit,
    onAcceptVipRequest: () -> Unit,
    onDeclineVipRequest: () -> Unit,
    onRevokeVipStatus: () -> Unit,
    onSelectVipWallpaperPreset: (String) -> Unit = {},
    onPickVipWallpaperPhoto: () -> Unit = {}
) {
    val context = LocalContext.current
    var messageInput by remember { mutableStateOf("") }
    var editingMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showAttachmentTray by remember { mutableStateOf(false) }
    var showStickerTray by remember { mutableStateOf(false) }
    var showTaskPicker by remember { mutableStateOf(false) }
    var showNotePicker by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var viewingLocation by remember { mutableStateOf<Pair<SharedLocationPayload, String>?>(null) }
    var showVipDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showClearChatDialog by remember { mutableStateOf(false) }
    var showVipWallpaperDialog by remember { mutableStateOf(false) }
    var previewImagePayload by remember { mutableStateOf<SharedMediaPayload?>(null) }
    var previewVideoPayload by remember { mutableStateOf<SharedMediaPayload?>(null) }
    var activePlayingVoiceId by remember { mutableStateOf<String?>(null) }
    var actionMenuMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }
    var forwardingText by remember { mutableStateOf<String?>(null) }

    // Voice note recording state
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

    var pendingCallAfterMicPermission by remember { mutableStateOf(false) }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val wasForCall = pendingCallAfterMicPermission
        pendingCallAfterMicPermission = false
        if (granted) {
            if (wasForCall) {
                onStartVoiceCall()
            } else {
                beginVoiceRecording()
            }
        } else {
            onVoiceNoteFeedback("Microphone permission is needed for voice notes and calls")
        }
    }

    fun requestOrStartVoiceRecording() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginVoiceRecording()
        } else {
            pendingCallAfterMicPermission = false
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val videoCallPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (micOk && camOk) {
            activePlayingVoiceId = null
            onStartVideoCall()
        } else {
            onVoiceNoteFeedback("Camera & Microphone permissions are needed for video calls")
        }
    }

    fun requestOrStartVideoCall() {
        val missing = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (missing.isEmpty()) {
            activePlayingVoiceId = null
            onStartVideoCall()
        } else {
            videoCallPermissionsLauncher.launch(missing.toTypedArray())
        }
    }

    fun requestOrStartVoiceCall() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            activePlayingVoiceId = null
            onStartVoiceCall()
        } else {
            pendingCallAfterMicPermission = true
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            recordingElapsedMs = voiceRecorder.elapsedMs()
            val amp = voiceRecorder.pollNormalizedAmplitude()
            waveformBars = waveformBars.drop(1) + amp
            if (recordingElapsedMs >= VoiceNoteRecorder.MAX_DURATION_MS) {
                isRecordingVoice = false
                val recorded = voiceRecorder.stop()
                if (recorded != null) {
                    onSendVoiceNote(recorded.file, recorded.durationMs)
                }
                break
            }
            delay(120L)
        }
    }

    DisposableEffect(voiceRecorder) {
        onDispose {
            voiceRecorder.cancel()
        }
    }

    var showReminderDialog by remember(openReminderComposerInitially) {
        mutableStateOf(openReminderComposerInitially)
    }
    val attachRotation by animateFloatAsState(
        targetValue = if (showAttachmentTray) 45f else 0f,
        label = "attach_tray_rotation"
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
                    Column {
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (friend.isEncrypted) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (friend.isEncrypted) "End-to-End Encrypted" else "Encryption key pending",
                                tint = if (friend.isEncrypted) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = when {
                                    isOnline -> "Online • $onlineTransportLabel"
                                    shareLastSeen && friend.peerShareLastSeen && friend.lastSeenEpochMs > 0L ->
                                        MeshProtocol.formatLastSeen(friend.lastSeenEpochMs, nowEpochMs)
                                    else -> "Offline"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isOnline) TealActive else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { requestOrStartVideoCall() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = "Video call ${friend.displayName}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = { requestOrStartVoiceCall() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = "Voice call ${friend.displayName}",
                            tint = EmeraldCompleted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { showReminderDialog = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Send reminder to ${friend.displayName}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = { showVipDialog = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (friend.isVip) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (friend.isVip) "VIP Partner settings" else "Request VIP Partner",
                            tint = when (friend.vipStatus) {
                                VipStatus.VIP, VipStatus.PENDING_INCOMING -> AmberPaused
                                VipStatus.PENDING_OUTGOING -> MaterialTheme.colorScheme.primary
                                VipStatus.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMoreMenu = true },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "More chat options",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Encryption & Safety Code") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (friend.isEncrypted) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                        contentDescription = null,
                                        tint = if (friend.isEncrypted) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showEncryptionDialog = true
                                }
                            )
                            if (friend.isVip) {
                                DropdownMenuItem(
                                    text = { Text("VIP Chat Wallpaper") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Wallpaper,
                                            contentDescription = null,
                                            tint = AmberPaused
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        showVipWallpaperDialog = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Clear Chat", color = RoseEnd) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = RoseEnd
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    showClearChatDialog = true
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

                    // Expandable Attachment Options Tray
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
                        // Live Voice Note Recording Bar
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
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Cancel voice note",
                                    tint = RoseEnd,
                                    modifier = Modifier.size(21.dp)
                                )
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
                                            .height(24.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        waveformBars.forEach { bar ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height((4f + bar * 20f).dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(RoseEnd.copy(alpha = 0.78f))
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    isRecordingVoice = false
                                    val recorded = voiceRecorder.stop()
                                    if (recorded != null) {
                                        onSendVoiceNote(recorded.file, recorded.durationMs)
                                    } else {
                                        onVoiceNoteFeedback("Recording too short")
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send voice note",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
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
                                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                    contentDescription = if (showAttachmentTray) "Close attachments" else "Attach media, file, task, note, or reminder",
                                    tint = if (showAttachmentTray) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(22.dp)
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
                                    tint = if (showStickerTray) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            RichMediaChatInputField(
                                value = messageInput,
                                onValueChange = { messageInput = it },
                                placeholder = if (editingMessage != null) "Edit your message..." else "Message ${friend.displayName}...",
                                onReceiveRichMedia = { staged ->
                                    showAttachmentTray = false
                                    showStickerTray = false
                                    onSendRichMedia(staged)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val hasText = messageInput.trim().isNotEmpty()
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
                wallpaper = friend.resolvedChatWallpaper(chatWallpaper),
                modifier = Modifier.fillMaxSize()
            )
            Column(modifier = Modifier.fillMaxSize()) {
            if (activeLiveShare != null) {
                LiveLocationActiveBanner(
                    share = activeLiveShare,
                    nowEpochMs = nowEpochMs,
                    onStop = onStopLiveLocation
                )
            }
            if (friend.vipStatus == VipStatus.PENDING_INCOMING) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberPaused.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberPaused.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = AmberPaused,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${friend.displayName} sent a VIP Partner request",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Accepting allows shared tasks & reminders to automatically add to both calendars without manual approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onAcceptVipRequest,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPaused,
                                    contentColor = Color.Black
                                )
                            ) {
                                Text("Accept VIP", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onDeclineVipRequest,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Decline")
                            }
                        }
                    }
                }
            } else if (friend.isVip) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = AmberPaused.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showVipDialog = true }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = AmberPaused,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "VIP Partner • Shared tasks & reminders auto-add to both calendars",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        shadowElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Start chatting with ${friend.displayName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (friend.isVip) {
                                    "VIP Partner active! Tasks and reminders you share will automatically appear on ${friend.displayName}'s calendar."
                                } else {
                                    "Send messages, share tasks/habits or rich-text notes, or tap the star icon above to request VIP Partner auto-sync."
                                },
                                style = MaterialTheme.typography.bodyMedium,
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
                            message = msg,
                            timeLabel = timeLabel,
                            transferProgress = transferProgress[msg.id],
                            isVoiceActive = activePlayingVoiceId == msg.id,
                            onVoiceActiveChanged = { shouldPlay ->
                                activePlayingVoiceId = if (shouldPlay) msg.id else if (activePlayingVoiceId == msg.id) null else activePlayingVoiceId
                            },
                            onImportTask = { onImportSharedTask(msg) },
                            onImportNote = { onImportSharedNote(msg) },
                            onAcceptReminder = { onAcceptFriendReminder(msg) },
                            onDeclineAction = { onDeclineMessageAction(msg.id) },
                            onPreviewImage = { media -> previewImagePayload = media },
                            onPlayVideo = { media -> previewVideoPayload = media },
                            onOpenMedia = onOpenMediaFile,
                            onSaveMedia = onSaveMediaFile,
                            onViewLocation = { loc, senderTitle ->
                                viewingLocation = loc to senderTitle
                            },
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

    if (showVipWallpaperDialog && friend.isVip) {
        VipWallpaperPickerDialog(
            friend = friend,
            globalWallpaper = chatWallpaper,
            myVipSyncEnabled = vipWallpaperSyncEnabled,
            onSelectPreset = onSelectVipWallpaperPreset,
            onPickDevicePhoto = onPickVipWallpaperPhoto,
            onDismiss = { showVipWallpaperDialog = false }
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
            friendName = friend.displayName,
            isVipPartner = friend.isVip,
            onDismiss = { showReminderDialog = false },
            onSendReminder = { payload ->
                showReminderDialog = false
                onSendFriendReminder(payload)
            }
        )
    }

    if (showLocationDialog) {
        LocationShareDialog(
            recipientLabel = friend.displayName,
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
            onOpenExternally = {
                onOpenMediaFile(media.localPath, media.mimeType)
            },
            onSaveToGallery = {
                onSaveMediaFile(media.localPath, media.fileName, media.mimeType)
            }
        )
    }

    previewVideoPayload?.let { media ->
        BuiltInVideoPlayerDialog(
            media = media,
            onDismiss = { previewVideoPayload = null },
            onOpenExternally = {
                onOpenMediaFile(media.localPath, media.mimeType)
            },
            onSaveToGallery = {
                onSaveMediaFile(media.localPath, media.fileName, media.mimeType)
            }
        )
    }

    if (showClearChatDialog) {
        AlertDialog(
            onDismissRequest = { showClearChatDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = RoseEnd
                )
            },
            title = { Text("Clear chat with ${friend.displayName}?") },
            text = {
                Text(
                    text = "This removes all local messages, voice notes, photos, videos, and files in this conversation on your device. ${friend.displayName} will remain in your friends list.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearChatDialog = false
                        activePlayingVoiceId = null
                        onClearChat()
                    }
                ) {
                    Text("Clear Chat", color = RoseEnd, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearChatDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEncryptionDialog) {
        EncryptionInfoDialog(
            friend = friend,
            safetyCode = safetyCode,
            onDismiss = { showEncryptionDialog = false },
            onExchangeKeysNow = {
                showEncryptionDialog = false
                onExchangeEncryptionKey()
            }
        )
    }

    if (showVipDialog) {
        VipPartnerDialog(
            friend = friend,
            onDismiss = { showVipDialog = false },
            onSendRequest = {
                showVipDialog = false
                onSendVipRequest()
            },
            onAcceptRequest = {
                showVipDialog = false
                onAcceptVipRequest()
            },
            onDeclineRequest = {
                showVipDialog = false
                onDeclineVipRequest()
            },
            onRevokeVip = {
                showVipDialog = false
                onRevokeVipStatus()
            }
        )
    }
}

@Composable
internal fun LiveLocationActiveBanner(
    share: ActiveLiveLocationShare,
    nowEpochMs: Long,
    onStop: () -> Unit
) {
    val remainingMin = (((share.expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = RoseEnd.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(RoseEnd)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE • Sharing your location (${remainingMin}m left)",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoseEnd,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${share.label} • ${MeshProtocol.formatCoordinates(share.lastLat, share.lastLng)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onStop,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Stop", color = RoseEnd, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ChatMessageBubble(
    message: ChatMessageEntity,
    timeLabel: String,
    transferProgress: Float?,
    isVoiceActive: Boolean,
    onVoiceActiveChanged: (Boolean) -> Unit,
    onImportTask: () -> Unit,
    onImportNote: () -> Unit,
    onAcceptReminder: () -> Unit,
    onDeclineAction: () -> Unit,
    onPreviewImage: (SharedMediaPayload) -> Unit,
    onPlayVideo: (SharedMediaPayload) -> Unit,
    onOpenMedia: (localPath: String, mimeType: String) -> Unit,
    onSaveMedia: (localPath: String, fileName: String, mimeType: String) -> Unit,
    onViewLocation: (SharedLocationPayload, String) -> Unit = { _, _ -> },
    onOpenTripMap: () -> Unit = {},
    senderNameBadge: String? = null,
    isEditableNow: Boolean = false,
    readReceiptsEnabled: Boolean = true,
    onEditClick: (() -> Unit)? = null,
    onTextActionClick: (() -> Unit)? = null
) {
    val isOutgoing = message.direction == MessageDirection.OUTGOING
    val bubbleBg = if (isOutgoing) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surface
    }
    val bubbleText = if (isOutgoing) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val bubbleSubText = if (isOutgoing) {
        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .then(
                    when {
                        onTextActionClick != null -> Modifier.combinedClickable(
                            onClick = { onTextActionClick() },
                            onLongClick = { onTextActionClick() }
                        )
                        isEditableNow && onEditClick != null -> Modifier.clickable { onEditClick() }
                        else -> Modifier
                    }
                ),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isOutgoing) 18.dp else 4.dp,
                bottomEnd = if (isOutgoing) 4.dp else 18.dp
            ),
            color = bubbleBg,
            border = if (isOutgoing) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isOutgoing && !senderNameBadge.isNullOrBlank()) {
                    Text(
                        text = senderNameBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                when (message.messageType) {
                    ChatMessageType.TEXT -> {
                        Text(
                            text = message.bodyText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = bubbleText
                        )
                    }

                    ChatMessageType.SHARED_TASK -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedTask(message.payloadJson)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.TaskAlt,
                                contentDescription = null,
                                tint = bubbleText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${if (isOutgoing) "↗ Sent" else "↙ Received"} ${payload?.taskType?.displayName ?: "Task"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = bubbleSubText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = payload?.title ?: message.bodyText,
                            style = MaterialTheme.typography.titleMedium,
                            color = bubbleText
                        )
                        if (!payload?.description.isNullOrBlank() && payload?.description != payload?.title) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = payload!!.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleSubText,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (payload != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${payload.label} • ${TaskScheduleEngine.formatTimeRange(payload.startTimeMinutes, payload.endTimeMinutes)} • ${TaskScheduleEngine.formatRepeatBadge(payload.repeatType, payload.repeatDaysMask)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = bubbleSubText
                            )
                        }
                        if (!isOutgoing) {
                            Spacer(modifier = Modifier.height(8.dp))
                            IncomingActionButtons(
                                actionState = message.actionState,
                                acceptLabel = "Import Task",
                                acceptedLabel = "Added to My Tasks ✓",
                                autoAddedLabel = "★ VIP Auto-Added to Calendar",
                                onAccept = onImportTask,
                                onDecline = onDeclineAction
                            )
                        }
                    }

                    ChatMessageType.SHARED_NOTE -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedNote(message.payloadJson)
                        }
                        val richText = remember(payload, bubbleSubText) {
                            if (payload == null) null
                            else {
                                val parsed = RichTextEngine.deserializeSpans(payload.spansJson, payload.contentText.length)
                                RichTextRenderer.buildAnnotated(
                                    text = payload.contentText,
                                    spans = parsed,
                                    quoteTint = bubbleSubText,
                                    completedChecklistTint = bubbleSubText
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Notes,
                                contentDescription = null,
                                tint = bubbleText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${if (isOutgoing) "↗ Sent Note" else "↙ Received Note"} • ${payload?.label ?: "General"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = bubbleSubText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = payload?.title ?: message.bodyText,
                            style = MaterialTheme.typography.titleMedium,
                            color = bubbleText
                        )
                        if (richText != null && richText.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = richText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleText,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isOutgoing) {
                            Spacer(modifier = Modifier.height(8.dp))
                            IncomingActionButtons(
                                actionState = message.actionState,
                                acceptLabel = "Save Note",
                                acceptedLabel = "Saved to My Notes ✓",
                                autoAddedLabel = "Saved to My Notes ✓",
                                onAccept = onImportNote,
                                onDecline = onDeclineAction
                            )
                        }
                    }

                    ChatMessageType.FRIEND_REMINDER -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeFriendReminder(message.payloadJson)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = if (isOutgoing) bubbleText else AmberPaused,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isOutgoing) "↗ Sent Reminder" else "↙ Received Reminder",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isOutgoing) bubbleSubText else AmberPaused,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = payload?.title ?: message.bodyText,
                            style = MaterialTheme.typography.titleMedium,
                            color = bubbleText
                        )
                        if (!payload?.note.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = payload!!.note,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleSubText
                            )
                        }
                        if (payload != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${payload.label} • ${MeshProtocol.summarizeReminder(payload)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = bubbleSubText
                            )
                        }
                        if (!isOutgoing) {
                            Spacer(modifier = Modifier.height(8.dp))
                            IncomingActionButtons(
                                actionState = message.actionState,
                                acceptLabel = "Accept & Schedule",
                                acceptedLabel = "Reminder Scheduled ✓",
                                autoAddedLabel = "★ VIP Auto-Scheduled to Calendar",
                                onAccept = onAcceptReminder,
                                onDecline = onDeclineAction
                            )
                        }
                    }

                    ChatMessageType.SHARED_IMAGE -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedMedia(message.payloadJson)
                        }
                        if (payload != null) {
                            if (!payload.isSticker) {
                                Text(
                                    text = if (isOutgoing) (if (payload.isGif) "↗ Sent GIF" else "↗ Sent Photo")
                                        else (if (payload.isGif) "↙ Received GIF" else "↙ Received Photo"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bubbleSubText,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            SharedImageBubbleContent(
                                media = payload,
                                bubbleText = bubbleText,
                                bubbleSubText = bubbleSubText,
                                onClickPreview = { onPreviewImage(payload) },
                                onSave = { onSaveMedia(payload.localPath, payload.fileName, payload.mimeType) }
                            )
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }

                    ChatMessageType.SHARED_VIDEO -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedMedia(message.payloadJson)
                        }
                        if (payload != null) {
                            Text(
                                text = if (isOutgoing) "↗ Sent Video" else "↙ Received Video",
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleSubText,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SharedVideoBubbleContent(
                                media = payload,
                                bubbleText = bubbleText,
                                bubbleSubText = bubbleSubText,
                                onPlay = { onPlayVideo(payload) },
                                onSave = { onSaveMedia(payload.localPath, payload.fileName, payload.mimeType) }
                            )
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }

                    ChatMessageType.SHARED_FILE -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedMedia(message.payloadJson)
                        }
                        if (payload != null) {
                            Text(
                                text = if (isOutgoing) "↗ Sent File" else "↙ Received File",
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleSubText,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SharedFileBubbleContent(
                                media = payload,
                                bubbleText = bubbleText,
                                bubbleSubText = bubbleSubText,
                                onOpen = { onOpenMedia(payload.localPath, payload.mimeType) },
                                onSave = { onSaveMedia(payload.localPath, payload.fileName, payload.mimeType) }
                            )
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }

                    ChatMessageType.SHARED_VOICE_NOTE -> {
                        val payload = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedMedia(message.payloadJson)
                        }
                        if (payload != null) {
                            Text(
                                text = if (isOutgoing) "↗ Sent Voice Note" else "↙ Received Voice Note",
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleSubText,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SharedVoiceNoteBubbleContent(
                                media = payload,
                                isActive = isVoiceActive,
                                bubbleText = bubbleText,
                                bubbleSubText = bubbleSubText,
                                onActiveChanged = onVoiceActiveChanged,
                                onSave = { onSaveMedia(payload.localPath, payload.fileName, payload.mimeType) }
                            )
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }

                    ChatMessageType.SHARED_LOCATION -> {
                        val locContext = LocalContext.current
                        val loc = remember(message.payloadJson) {
                            MeshProtocol.decodeSharedLocation(message.payloadJson)
                        }
                        if (loc != null) {
                            val isLiveNow = loc.isCurrentlyLive()
                            val headerLabel = when {
                                isLiveNow && isOutgoing -> "🔴 LIVE • Sharing Location"
                                isLiveNow -> "🔴 LIVE • Active Location"
                                loc.isLive -> "📍 Live Location (Ended)"
                                isOutgoing -> "↗ Sent Location Marker"
                                else -> "↙ Received Location Marker"
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isLiveNow) Icons.Filled.MyLocation else Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = if (isLiveNow && !isOutgoing) RoseEnd else bubbleText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = headerLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isLiveNow && !isOutgoing) RoseEnd else bubbleSubText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            InteractiveOsmMapView(
                                centerLat = loc.latitude,
                                centerLng = loc.longitude,
                                initialZoom = 15.0,
                                markers = listOf(
                                    MapPinMarker(
                                        id = message.id,
                                        latitude = loc.latitude,
                                        longitude = loc.longitude,
                                        label = loc.label.ifBlank { "Pin" },
                                        badgeText = if (isLiveNow) "●" else "📍",
                                        colorArgb = if (isLiveNow) 0xFFEF4444.toInt() else 0xFF3B5BDB.toInt(),
                                        isLive = isLiveNow
                                    )
                                ),
                                interactive = false,
                                showControls = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(132.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onViewLocation(loc, senderNameBadge ?: if (isOutgoing) "You" else "Shared Location")
                                    }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = loc.label.ifBlank { if (loc.isLive) "Live Location" else "Pinned Location" },
                                style = MaterialTheme.typography.titleSmall,
                                color = bubbleText,
                                fontWeight = FontWeight.Bold
                            )
                            if (loc.note.isNotBlank()) {
                                Text(
                                    text = loc.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bubbleSubText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = MeshProtocol.formatCoordinates(loc.latitude, loc.longitude),
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleSubText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = {
                                        onViewLocation(loc, senderNameBadge ?: if (isOutgoing) "You" else "Shared Location")
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isOutgoing) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Map,
                                            contentDescription = null,
                                            tint = if (isOutgoing) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "View Map",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isOutgoing) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        openCoordinatesInExternalMaps(
                                            locContext,
                                            loc.latitude,
                                            loc.longitude,
                                            loc.label.ifBlank { "Location" }
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isOutgoing) Color.White.copy(alpha = 0.2f) else EmeraldCompleted.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Navigation,
                                            contentDescription = null,
                                            tint = if (isOutgoing) Color.White else EmeraldCompleted,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Navigate",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isOutgoing) Color.White else EmeraldCompleted,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }

                    ChatMessageType.SHARED_TRIP -> {
                        val trip = remember(message.payloadJson) {
                            MeshProtocol.decodeTripPlan(message.payloadJson)
                        }
                        if (trip != null) {
                            val stopCount = trip.stops.size
                            val totalDist = MeshProtocol.totalTripDistanceKm(trip.stops)
                            val firstStop = trip.stops.firstOrNull()
                            val avgLat = if (trip.stops.isNotEmpty()) trip.stops.map { it.latitude }.average() else 37.7749
                            val avgLng = if (trip.stops.isNotEmpty()) trip.stops.map { it.longitude }.average() else -122.4194
                            val tripPins = remember(trip.stops) {
                                trip.stops.mapIndexed { idx, s ->
                                    MapPinMarker(
                                        id = s.id,
                                        latitude = s.latitude,
                                        longitude = s.longitude,
                                        label = s.name,
                                        badgeText = "${idx + 1}",
                                        colorArgb = 0xFF0CA678.toInt()
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Map,
                                    contentDescription = null,
                                    tint = if (isOutgoing) bubbleText else EmeraldCompleted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isOutgoing) "↗ Shared Trip Map Plan" else "↙ Shared Trip Map Plan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOutgoing) bubbleSubText else EmeraldCompleted,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (firstStop != null) {
                                InteractiveOsmMapView(
                                    centerLat = avgLat,
                                    centerLng = avgLng,
                                    initialZoom = if (stopCount <= 1) 14.0 else 12.0,
                                    markers = tripPins,
                                    routePolyline = trip.stops.map { it.latitude to it.longitude },
                                    interactive = false,
                                    showControls = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(136.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenTripMap() }
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            Text(
                                text = trip.tripTitle.ifBlank { "Group Trip Plan" },
                                style = MaterialTheme.typography.titleMedium,
                                color = bubbleText,
                                fontWeight = FontWeight.Bold
                            )
                            val totalPhotos = trip.stops.sumOf { it.media.size }
                            val totalNotes = trip.stops.sumOf { it.notes.size + if (it.note.isNotBlank()) 1 else 0 }
                            val totalLinks = trip.stops.sumOf { it.links.size }
                            val metaLine = buildString {
                                if (trip.tripDateText.isNotBlank()) append("${trip.tripDateText} • ")
                                append("$stopCount ${if (stopCount == 1) "stop" else "stops"}")
                                if (stopCount >= 2) append(" • ${MeshProtocol.formatDistance(totalDist)}")
                                if (totalPhotos > 0) append(" • 📷 $totalPhotos")
                                if (totalNotes > 0) append(" • 💬 $totalNotes")
                                if (totalLinks > 0) append(" • 🔗 $totalLinks")
                            }
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.labelMedium,
                                color = bubbleSubText
                            )
                            if (trip.tripNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = trip.tripNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bubbleSubText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (trip.stops.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                trip.stops.take(3).forEachIndexed { idx, s ->
                                    Text(
                                        text = "${idx + 1}. ${s.name}${if (s.timeText.isNotBlank()) " (${s.timeText})" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = bubbleSubText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (trip.stops.size > 3) {
                                    Text(
                                        text = "+${trip.stops.size - 3} more stops",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = bubbleSubText
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                onClick = onOpenTripMap,
                                shape = RoundedCornerShape(10.dp),
                                color = if (isOutgoing) Color.White.copy(alpha = 0.22f) else EmeraldCompleted.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Map,
                                        contentDescription = null,
                                        tint = if (isOutgoing) Color.White else EmeraldCompleted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Open Collaborative Trip Map",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isOutgoing) Color.White else EmeraldCompleted,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Text(text = message.bodyText, color = bubbleText)
                        }
                    }
                }

                if (transferProgress != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { transferProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (isOutgoing) Color.White else MaterialTheme.colorScheme.primary,
                        trackColor = if (isOutgoing) Color.White.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Transferring ${(transferProgress * 100).toInt()}%...",
                        style = MaterialTheme.typography.labelSmall,
                        color = bubbleSubText
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isEditableNow && onEditClick != null) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Tap to edit",
                            tint = bubbleSubText,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (message.isEdited) {
                        Text(
                            text = "Edited •",
                            style = MaterialTheme.typography.labelSmall,
                            color = bubbleSubText
                        )
                    }
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = bubbleSubText
                    )
                    if (isOutgoing) {
                        val effectiveStatus = if (message.deliveryStatus == DeliveryStatus.READ && !readReceiptsEnabled) {
                            DeliveryStatus.DELIVERED
                        } else {
                            message.deliveryStatus
                        }
                        val (statusIcon, tickTint, showScrim) = when (effectiveStatus) {
                            DeliveryStatus.READ -> Triple(Icons.Filled.DoneAll, Color(0xFF38BDF8), true)
                            DeliveryStatus.DELIVERED -> Triple(Icons.Filled.DoneAll, Color(0xFFFDE047), true)
                            DeliveryStatus.SENT -> Triple(Icons.Filled.Check, Color(0xFFE2E8F0), false)
                            DeliveryStatus.PENDING, DeliveryStatus.FAILED -> Triple(Icons.Filled.Schedule, bubbleSubText, false)
                        }
                        if (showScrim) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.24f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = effectiveStatus.name,
                                    tint = tickTint,
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp, vertical = 1.dp)
                                        .size(14.dp)
                                )
                            }
                        } else {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = effectiveStatus.name,
                                tint = tickTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingActionButtons(
    actionState: MessageActionState,
    acceptLabel: String,
    acceptedLabel: String,
    autoAddedLabel: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    when (actionState) {
        MessageActionState.NONE -> {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAccept,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldCompleted,
                        contentColor = Color.White
                    )
                ) {
                    Text(acceptLabel, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onDecline,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Dismiss", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        MessageActionState.ACCEPTED -> {
            Text(
                text = acceptedLabel,
                style = MaterialTheme.typography.labelLarge,
                color = EmeraldCompleted,
                fontWeight = FontWeight.Bold
            )
        }
        MessageActionState.AUTO_ADDED -> {
            Surface(
                color = AmberPaused.copy(alpha = 0.18f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = autoAddedLabel,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberPaused,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        MessageActionState.DECLINED -> {
            Text(
                text = "Dismissed",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ShareTaskPickerDialog(
    tasks: List<TaskEntity>,
    onDismiss: () -> Unit,
    onSelectTask: (TaskEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share a Task or Habit") },
        text = {
            if (tasks.isEmpty()) {
                Text("You don't have any tasks created yet.")
            } else {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTask(task) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${task.taskType.shortLabel} • ${task.normalizedLabel} • ${TaskScheduleEngine.formatTime(task.startTimeMinutes)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
internal fun ShareNotePickerDialog(
    notes: List<NoteEntity>,
    onDismiss: () -> Unit,
    onSelectNote: (NoteEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share a Rich-Text Note") },
        text = {
            if (notes.isEmpty()) {
                Text("You haven't created any notes yet. Use the + button → New Note first.")
            } else {
                LazyColumn(
                    modifier = Modifier.height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectNote(note) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = note.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (note.contentText.isNotBlank()) {
                                    Text(
                                        text = note.contentText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CreateFriendReminderDialog(
    friendName: String,
    isVipPartner: Boolean,
    onDismiss: () -> Unit,
    onSendReminder: (FriendReminderPayload) -> Unit
) {
    val defaultTime = remember {
        val now = LocalTime.now()
        ((now.hour + 1) % 24) * 60
    }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var selectedTimeMin by remember { mutableIntStateOf(defaultTime) }
    var selectedLabel by remember { mutableStateOf("Personal") }
    var selectedRepeat by remember { mutableStateOf(RepeatType.NONE) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reminder for $friendName") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isVipPartner) {
                    Surface(
                        color = AmberPaused.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = AmberPaused,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "VIP Partner — auto-schedules straight to $friendName's calendar",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder Title *") },
                    placeholder = { Text("e.g., Take meds, Bring keys") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Message (optional)") },
                    placeholder = { Text("Add extra details...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.CalendarToday, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(selectedDate.format(dateFormatter), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showTimePicker = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(TaskScheduleEngine.formatTime(selectedTimeMin), maxLines = 1)
                    }
                }

                Text("Label", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Personal", "Health", "Work", "Groceries / Errands").forEach { lbl ->
                        FilterChip(
                            selected = selectedLabel == lbl,
                            onClick = { selectedLabel = lbl },
                            label = { Text(lbl) }
                        )
                    }
                }

                Text("Repeat", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(RepeatType.NONE, RepeatType.DAILY, RepeatType.WEEKDAYS, RepeatType.WEEKLY).forEach { rep ->
                        FilterChip(
                            selected = selectedRepeat == rep,
                            onClick = { selectedRepeat = rep },
                            label = { Text(rep.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isNotEmpty()) {
                        onSendReminder(
                            FriendReminderPayload(
                                title = cleanTitle,
                                note = note.trim(),
                                dateEpochDay = selectedDate.toEpochDay(),
                                reminderTimeMinutes = selectedTimeMin,
                                label = selectedLabel,
                                repeatType = selectedRepeat
                            )
                        )
                    }
                }
            ) {
                Text("Send Reminder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { ms ->
                            selectedDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(
            initialHour = (selectedTimeMin / 60).coerceIn(0, 23),
            initialMinute = (selectedTimeMin % 60).coerceIn(0, 59),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Reminder Time") },
            text = {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = state)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTimeMin = state.hour * 60 + state.minute
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SharedImageBubbleContent(
    media: SharedMediaPayload,
    bubbleText: Color,
    bubbleSubText: Color,
    onClickPreview: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val fileExists = remember(media.localPath) {
        media.localPath.isNotBlank() && File(media.localPath).exists()
    }
    val readableAnimatedFile by produceState<File?>(initialValue = null, media.localPath, media.isAnimatedCapable) {
        value = if (fileExists && media.isAnimatedCapable) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.obtainReadableFile(context, media.localPath, media.fileName)
            }
        } else null
    }
    val bitmap by produceState<Bitmap?>(initialValue = null, media.localPath, media.isAnimatedCapable) {
        value = if (fileExists && (!media.isAnimatedCapable || Build.VERSION.SDK_INT < Build.VERSION_CODES.P)) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.decodeSampledBitmap(context, media.localPath, maxDim = 640)
            }
        } else null
    }

    val isSticker = media.isSticker
    val boxWidth = if (isSticker) 164.dp else 236.dp
    val boxHeight = if (isSticker) 164.dp else 176.dp

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .width(boxWidth)
                .height(boxHeight)
                .clip(RoundedCornerShape(if (isSticker) 14.dp else 12.dp))
                .background(if (isSticker) Color.Transparent else Color.Black.copy(alpha = 0.14f))
                .clickable(enabled = fileExists) { onClickPreview() },
            contentAlignment = Alignment.Center
        ) {
            when {
                readableAnimatedFile != null && media.isAnimatedCapable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    val animTarget = readableAnimatedFile!!
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                scaleType = if (isSticker) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                            }
                        },
                        update = { view ->
                            view.scaleType = if (isSticker) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
                            if (view.tag != animTarget.absolutePath) {
                                view.tag = animTarget.absolutePath
                                runCatching {
                                    val src = ImageDecoder.createSource(animTarget)
                                    val drawable = ImageDecoder.decodeDrawable(src)
                                    view.setImageDrawable(drawable)
                                    (drawable as? AnimatedImageDrawable)?.start()
                                }
                            } else {
                                (view.drawable as? AnimatedImageDrawable)?.let { if (!it.isRunning) it.start() }
                            }
                        }
                    )
                }

                bitmap != null -> {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = media.fileName,
                        contentScale = if (isSticker) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                else -> {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = bubbleSubText,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            if (media.isGif && !isSticker) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "GIF",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (!isSticker) {
            Row(
                modifier = Modifier.width(236.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${media.fileName} • ${MeshProtocol.formatFileSize(media.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = bubbleSubText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (fileExists) {
                    IconButton(
                        onClick = onSave,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Save to Gallery",
                            tint = bubbleText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SharedVideoBubbleContent(
    media: SharedMediaPayload,
    bubbleText: Color,
    bubbleSubText: Color,
    onPlay: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val fileExists = remember(media.localPath) {
        media.localPath.isNotBlank() && File(media.localPath).exists()
    }
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, media.thumbnailPath) {
        value = if (media.thumbnailPath.isNotBlank() && File(media.thumbnailPath).exists()) {
            withContext(Dispatchers.IO) {
                ChatMediaStorage.decodeSampledBitmap(context, media.thumbnailPath, maxDim = 640)
            }
        } else null
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .width(236.dp)
                .height(152.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0F172A))
                .clickable(enabled = fileExists) { onPlay() },
            contentAlignment = Alignment.Center
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap!!.asImageBitmap(),
                    contentDescription = media.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play video",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp),
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(6.dp)
            ) {
                val badge = buildString {
                    append("VIDEO")
                    if (media.durationMs > 0L) {
                        append(" • ")
                        append(MeshProtocol.formatDuration(media.durationMs))
                    }
                    append(" • ")
                    append(MeshProtocol.formatFileSize(media.fileSizeBytes))
                }
                Text(
                    text = badge,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(
            modifier = Modifier.width(236.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = media.fileName,
                style = MaterialTheme.typography.labelMedium,
                color = bubbleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (fileExists) {
                IconButton(onClick = onSave, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Save video to Gallery",
                        tint = bubbleSubText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SharedFileBubbleContent(
    media: SharedMediaPayload,
    bubbleText: Color,
    bubbleSubText: Color,
    onOpen: () -> Unit,
    onSave: () -> Unit
) {
    val fileExists = remember(media.localPath) {
        media.localPath.isNotBlank() && File(media.localPath).exists()
    }
    val lowerName = media.fileName.lowercase()
    val lowerMime = media.mimeType.lowercase()
    val (extLabel, icon, tintColor) = when {
        lowerMime.contains("pdf") || lowerName.endsWith(".pdf") ->
            Triple("PDF", Icons.Filled.PictureAsPdf, Color(0xFFEF4444))
        lowerMime.startsWith("audio/") || lowerName.endsWith(".mp3") || lowerName.endsWith(".m4a") || lowerName.endsWith(".wav") ->
            Triple("AUDIO", Icons.Filled.AudioFile, Color(0xFF8B5CF6))
        lowerMime.contains("zip") || lowerMime.contains("archive") || lowerName.endsWith(".zip") ->
            Triple("ZIP", Icons.Filled.FolderZip, AmberPaused)
        lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ->
            Triple("DOC", Icons.Filled.Description, Color(0xFF3B82F6))
        lowerName.endsWith(".xls") || lowerName.endsWith(".xlsx") || lowerName.endsWith(".csv") ->
            Triple("SHEET", Icons.Filled.Description, EmeraldCompleted)
        lowerName.endsWith(".ppt") || lowerName.endsWith(".pptx") ->
            Triple("SLIDE", Icons.Filled.Description, Color(0xFFF97316))
        else -> {
            val ext = media.fileName.substringAfterLast('.', "").uppercase().take(5).ifBlank { "FILE" }
            Triple(ext, Icons.Filled.Description, TealActive)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .widthIn(min = 210.dp, max = 260.dp)
                .clickable(enabled = fileExists) { onOpen() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = tintColor.copy(alpha = 0.22f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = extLabel,
                        tint = tintColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = media.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    color = bubbleText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$extLabel • ${MeshProtocol.formatFileSize(media.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = bubbleSubText
                )
            }
        }

        if (fileExists) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    onClick = onOpen,
                    color = bubbleText.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = bubbleText, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open", style = MaterialTheme.typography.labelMedium, color = bubbleText, fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(
                    onClick = onSave,
                    color = bubbleText.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, tint = bubbleText, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save", style = MaterialTheme.typography.labelMedium, color = bubbleText, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatAttachmentOptionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(
            color = tint.copy(alpha = 0.16f),
            shape = CircleShape,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun EncryptionInfoDialog(
    friend: FriendEntity,
    safetyCode: String,
    onDismiss: () -> Unit,
    onExchangeKeysNow: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (friend.isEncrypted) Icons.Filled.Lock else Icons.Filled.LockOpen,
                contentDescription = null,
                tint = if (friend.isEncrypted) EmeraldCompleted else AmberPaused,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                if (friend.isEncrypted) "End-to-End Encrypted"
                else "Encryption Key Pending"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (friend.isEncrypted) {
                        "Messages, tasks, notes, reminders, photos, videos, and files with ${friend.displayName} are protected with ECDH P-256 + AES-256-GCM encryption in transit over Wi-Fi and Bluetooth."
                    } else {
                        "Your device hasn't received ${friend.displayName}'s public key yet. Tap Exchange Keys Now while nearby to enable End-to-End Encryption."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Local chat history and media files on this phone are also encrypted at rest using Android Keystore (AES-256-GCM).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (friend.isEncrypted && safetyCode.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Safety Number (compare in person)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = safetyCode,
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!friend.isEncrypted) {
                Button(onClick = onExchangeKeysNow) {
                    Text("Exchange Keys Now")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Done") }
            }
        },
        dismissButton = {
            if (!friend.isEncrypted) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
private fun SharedVoiceNoteBubbleContent(
    media: SharedMediaPayload,
    isActive: Boolean,
    bubbleText: Color,
    bubbleSubText: Color,
    onActiveChanged: (Boolean) -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val fileExists = remember(media.localPath) {
        media.localPath.isNotBlank() && File(media.localPath).exists()
    }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember(media.durationMs) { mutableIntStateOf(media.durationMs.toInt().coerceAtLeast(1000)) }
    var positionMs by remember { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    fun releasePlayer() {
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        isPlaying = false
    }

    // Stop playback immediately if another voice note becomes active
    LaunchedEffect(isActive) {
        if (!isActive && isPlaying) {
            runCatching { mediaPlayer?.pause() }
            isPlaying = false
        }
    }

    // Smooth seek-bar progress polling while playing
    LaunchedEffect(isPlaying, isSeeking) {
        while (isPlaying && !isSeeking) {
            mediaPlayer?.let { mp ->
                runCatching {
                    positionMs = mp.currentPosition.coerceIn(0, durationMs.coerceAtLeast(1))
                }
            }
            delay(150L)
        }
    }

    DisposableEffect(media.localPath) {
        onDispose {
            releasePlayer()
        }
    }

    fun applySpeed(mp: MediaPlayer, speed: Float) {
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    fun togglePlayback() {
        if (!fileExists) return
        val existing = mediaPlayer
        if (existing != null) {
            runCatching {
                if (existing.isPlaying) {
                    existing.pause()
                    isPlaying = false
                    onActiveChanged(false)
                } else {
                    onActiveChanged(true)
                    applySpeed(existing, playbackSpeed)
                    existing.start()
                    isPlaying = true
                }
            }
            return
        }

        // Decrypt Keystore-encrypted voice note (instant cache hit via 0ms warm cache) and play inline
        val readable = ChatMediaStorage.obtainReadableFile(context, media.localPath, media.fileName) ?: return
        onActiveChanged(true)
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(readable.absolutePath)
                prepare()
                durationMs = duration.coerceAtLeast(1000)
                setOnCompletionListener {
                    isPlaying = false
                    positionMs = 0
                    runCatching { seekTo(0) }
                    onActiveChanged(false)
                }
                if (positionMs in 1 until durationMs) {
                    seekTo(positionMs)
                }
                applySpeed(this, playbackSpeed)
                start()
            }
            mediaPlayer = mp
            isPlaying = true
        }.onFailure {
            releasePlayer()
            onActiveChanged(false)
        }
    }

    Column(
        modifier = Modifier.width(236.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { togglePlayback() },
                color = bubbleText.copy(alpha = 0.18f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause voice note" else "Play voice note",
                        tint = bubbleText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Slider(
                value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat().coerceAtLeast(1f)),
                onValueChange = { newVal ->
                    isSeeking = true
                    positionMs = newVal.toInt()
                },
                onValueChangeFinished = {
                    runCatching { mediaPlayer?.seekTo(positionMs) }
                    isSeeking = false
                },
                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = bubbleText,
                    activeTrackColor = bubbleText,
                    inactiveTrackColor = bubbleText.copy(alpha = 0.28f)
                ),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = bubbleSubText,
                    modifier = Modifier.size(13.dp)
                )
                val timeDisplay = if (isPlaying || positionMs > 0) {
                    "${MeshProtocol.formatDuration(positionMs.toLong())} / ${MeshProtocol.formatDuration(durationMs.toLong())}"
                } else {
                    "${MeshProtocol.formatDuration(durationMs.toLong())} • ${MeshProtocol.formatFileSize(media.fileSizeBytes)}"
                }
                Text(
                    text = timeDisplay,
                    style = MaterialTheme.typography.labelSmall,
                    color = bubbleSubText
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    onClick = {
                        playbackSpeed = when (playbackSpeed) {
                            1.0f -> 1.5f
                            1.5f -> 2.0f
                            else -> 1.0f
                        }
                        mediaPlayer?.let { if (isPlaying) applySpeed(it, playbackSpeed) }
                    },
                    color = bubbleText.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (playbackSpeed == 1.0f) "1×" else if (playbackSpeed == 1.5f) "1.5×" else "2×",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = bubbleText,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (fileExists) {
                    IconButton(onClick = onSave, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = "Save voice note",
                            tint = bubbleSubText,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun copyMessageToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("DayPulse message", text))
}

internal fun formatForwardedText(rawText: String): String {
    val clean = rawText.trim()
    return if (clean.startsWith("↪ Forwarded:\n")) clean else "↪ Forwarded:\n$clean"
}

@Composable
internal fun TextMessageActionDialog(
    bodyText: String,
    canEdit: Boolean,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Message Options") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = bodyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
                FilledTonalButton(
                    onClick = onCopy,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copy Text")
                }
                FilledTonalButton(
                    onClick = onForward,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Forward to Contact or Group")
                }
                if (canEdit) {
                    OutlinedButton(
                        onClick = onEdit,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Edit Message")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun ForwardMessageDialog(
    messageText: String,
    friends: List<FriendEntity>,
    groups: List<ChatGroupEntity>,
    onConfirmForward: (peerIds: List<String>, groupIds: List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val acceptedFriends = remember(friends) { friends.filter { it.status == FriendStatus.ACCEPTED } }
    var selectedPeerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedGroupIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filterQuery by remember { mutableStateOf("") }

    val q = filterQuery.trim().lowercase()
    val filteredFriends = remember(acceptedFriends, q) {
        if (q.isEmpty()) acceptedFriends
        else acceptedFriends.filter {
            it.displayName.lowercase().contains(q) || it.handle.lowercase().contains(q)
        }
    }
    val filteredGroups = remember(groups, q) {
        if (q.isEmpty()) groups
        else groups.filter { it.name.lowercase().contains(q) }
    }
    val totalSelected = selectedPeerIds.size + selectedGroupIds.size

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Forward Message") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = messageText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    )
                }

                if (acceptedFriends.size + groups.size > 4) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Search contacts or groups...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (filteredFriends.isEmpty() && filteredGroups.isEmpty()) {
                    Text(
                        text = "No contacts or groups available to forward to.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (filteredFriends.isNotEmpty()) {
                    Text(
                        text = "Contacts",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    filteredFriends.forEach { target ->
                        val checked = target.peerId in selectedPeerIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedPeerIds = if (checked) selectedPeerIds - target.peerId else selectedPeerIds + target.peerId
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isNow ->
                                    selectedPeerIds = if (isNow) selectedPeerIds + target.peerId else selectedPeerIds - target.peerId
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = target.handle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (filteredGroups.isNotEmpty()) {
                    Text(
                        text = "Group Chats",
                        style = MaterialTheme.typography.labelLarge,
                        color = TealActive,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    filteredGroups.forEach { grp ->
                        val checked = grp.groupId in selectedGroupIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedGroupIds = if (checked) selectedGroupIds - grp.groupId else selectedGroupIds + grp.groupId
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isNow ->
                                    selectedGroupIds = if (isNow) selectedGroupIds + grp.groupId else selectedGroupIds - grp.groupId
                                }
                            )
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = TealActive,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = grp.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${grp.members.size} members",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = totalSelected > 0,
                onClick = {
                    onConfirmForward(selectedPeerIds.toList(), selectedGroupIds.toList())
                }
            ) {
                Text(if (totalSelected > 1) "Forward ($totalSelected)" else "Forward")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
