/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.local.ChatWallpaperStorage
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.ProfilePhotoStorage
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.NotificationSoundSettings
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.reminder.NotificationSoundManager
import com.daypulse.app.ui.AppTab
import com.daypulse.app.ui.DayPulseViewModel
import com.daypulse.app.ui.components.LockUnlockOverlay
import com.daypulse.app.ui.components.ProfilePhotoPickerDialog
import com.daypulse.app.ui.components.VoiceCallOverlay
import com.daypulse.app.ui.screens.AddTaskScreen
import com.daypulse.app.ui.screens.CalendarScreen
import com.daypulse.app.ui.screens.ChatSettingsScreen
import com.daypulse.app.ui.screens.ChatThreadScreen
import com.daypulse.app.ui.screens.GroupChatThreadScreen
import com.daypulse.app.ui.screens.MessagesScreen
import com.daypulse.app.ui.screens.NoteEditorScreen
import com.daypulse.app.ui.screens.NotesListScreen
import com.daypulse.app.ui.screens.SettingsScreen
import com.daypulse.app.ui.screens.TodayTasksScreen
import com.daypulse.app.ui.screens.TripPlannerMapScreen
import com.daypulse.app.ui.theme.DayPulseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

class MainActivity : FragmentActivity() {

    private var backgroundedAtElapsedMs: Long = 0L
    private var appLockRequired by mutableStateOf(false)
    private var relockGeneration by mutableStateOf(0)

    private val viewModel: DayPulseViewModel by viewModels {
        val app = application as DayPulseApp
        DayPulseViewModel.Factory(
            app.repository,
            app.noteRepository,
            app.userPreferences,
            app.localMessagingManager
        )
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully by receivers */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentTab(intent)

        val initialLock = (application as DayPulseApp).userPreferences.settings.value.appLock
        if (initialLock.isAppLockActive) {
            appLockRequired = true
        }

        setContent {
            val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
            DayPulseTheme(
                themeMode = userSettings.themeMode,
                themePreset = userSettings.activeTheme
            ) {
                DayPulseRoot(
                    viewModel = viewModel,
                    appLockRequired = appLockRequired && userSettings.appLock.isAppLockActive,
                    relockGeneration = relockGeneration,
                    onAppUnlocked = { appLockRequired = false },
                    onEnsureNotificationPermission = ::requestNotificationPermissionIfNeeded
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentTab(intent)
    }

    override fun onStart() {
        super.onStart()
        viewModel.setAppInForeground(true)
        val lock = (application as DayPulseApp).userPreferences.settings.value.appLock
        if (backgroundedAtElapsedMs > 0L) {
            val awayMs = SystemClock.elapsedRealtime() - backgroundedAtElapsedMs
            backgroundedAtElapsedMs = 0L
            if (lock.isAppLockActive && awayMs >= lock.autoLockTimeoutSeconds * 1000L) {
                appLockRequired = true
                relockGeneration++
            } else if (lock.lockedPeerIds.isNotEmpty() && awayMs >= lock.autoLockTimeoutSeconds * 1000L) {
                relockGeneration++
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            viewModel.setAppInForeground(false)
            backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshTodayIfNeeded()
    }

    private fun handleIntentTab(intent: Intent?) {
        val groupId = intent?.getStringExtra(EXTRA_OPEN_GROUP_ID)
        if (!groupId.isNullOrBlank()) {
            viewModel.requestOpenGroupChat(groupId)
            return
        }
        val peerId = intent?.getStringExtra(EXTRA_OPEN_PEER_ID)
        if (!peerId.isNullOrBlank()) {
            viewModel.requestOpenChatWithPeer(peerId)
            return
        }
        val tabIndex = intent?.getIntExtra(EXTRA_INITIAL_TAB, -1) ?: -1
        when (tabIndex) {
            TAB_ADD -> viewModel.openAddTaskForDate(LocalDate.now())
            TAB_CALENDAR, TAB_TODAY, TAB_CHAT, TAB_SETTINGS -> viewModel.selectTab(AppTab.fromIndex(tabIndex))
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_TAB = "extra_initial_tab"
        const val EXTRA_OPEN_PEER_ID = "extra_open_peer_id"
        const val EXTRA_OPEN_GROUP_ID = "extra_open_group_id"
        const val TAB_CALENDAR = 0
        const val TAB_TODAY = 1
        const val TAB_ADD = 2
        const val TAB_SETTINGS = 3
        const val TAB_CHAT = 4
    }
}

private sealed interface ActiveOverlay {
    data object None : ActiveOverlay
    data class AddTask(val prefillDate: LocalDate) : ActiveOverlay
    data class NoteEditor(val note: NoteEntity?, val returnToList: Boolean = false) : ActiveOverlay
    data object NotesList : ActiveOverlay
    data class ChatThread(val peerId: String, val openReminderInitially: Boolean = false) : ActiveOverlay
    data class GroupChat(val groupId: String) : ActiveOverlay
    data class GroupTripPlanner(val groupId: String) : ActiveOverlay
    data object ChatSettings : ActiveOverlay
}

@Composable
private fun DayPulseRoot(
    viewModel: DayPulseViewModel,
    appLockRequired: Boolean,
    relockGeneration: Int,
    onAppUnlocked: () -> Unit,
    onEnsureNotificationPermission: () -> Unit
) {
    val context = LocalContext.current
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val displayedMonth by viewModel.displayedMonth.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val todayDate by viewModel.todayDate.collectAsStateWithLifecycle()
    val monthIndicators by viewModel.monthIndicators.collectAsStateWithLifecycle()
    val selectedDateTasks by viewModel.selectedDateTasks.collectAsStateWithLifecycle()
    val todayTasks by viewModel.todayTasks.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val prefillDate by viewModel.addTaskPrefillDate.collectAsStateWithLifecycle()
    val pendingOpenAddTask by viewModel.pendingOpenAddTask.collectAsStateWithLifecycle()
    val pendingOpenChatPeerId by viewModel.pendingOpenChatPeerId.collectAsStateWithLifecycle()
    val pendingOpenGroupId by viewModel.pendingOpenGroupId.collectAsStateWithLifecycle()
    val labels by viewModel.labels.collectAsStateWithLifecycle()
    val selectedLabelFilter by viewModel.selectedLabelFilter.collectAsStateWithLifecycle()
    val groupByLabel by viewModel.groupByLabel.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val discoveredPeers by viewModel.discoveredPeers.collectAsStateWithLifecycle()
    val meshStatus by viewModel.meshStatus.collectAsStateWithLifecycle()
    val cloudOnlinePeerIds by viewModel.cloudOnlinePeerIds.collectAsStateWithLifecycle()
    val transferProgress by viewModel.transferProgress.collectAsStateWithLifecycle()
    val activeCall by viewModel.activeCall.collectAsStateWithLifecycle()
    val activeLiveShares by viewModel.activeLiveShares.collectAsStateWithLifecycle()
    val unreadByPeer by viewModel.unreadByPeer.collectAsStateWithLifecycle()
    val unreadByGroup by viewModel.unreadByGroup.collectAsStateWithLifecycle()
    val totalChatBadgeCount by viewModel.totalChatBadgeCount.collectAsStateWithLifecycle()
    val tilePopupsByPeer by viewModel.tilePopupsByPeer.collectAsStateWithLifecycle()
    val tilePopupsByGroup by viewModel.tilePopupsByGroup.collectAsStateWithLifecycle()
    val foregroundBannerPopup by viewModel.foregroundBannerPopup.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var snackbarJob by remember { mutableStateOf<Job?>(null) }

    fun dismissSnackbar() {
        snackbarJob?.cancel()
        snackbarJob = null
        snackbarHostState.currentSnackbarData?.dismiss()
    }

    fun showQuickSnackbar(message: String, durationMs: Long = 1_600L) {
        dismissSnackbar()
        snackbarJob = scope.launch {
            val displayJob = launch {
                snackbarHostState.showSnackbar(
                    message = message,
                    duration = SnackbarDuration.Indefinite
                )
            }
            delay(durationMs)
            snackbarHostState.currentSnackbarData?.dismiss()
            displayJob.cancel()
        }
    }

    var showPhotoPickerDialog by remember { mutableStateOf(false) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var pendingMediaTargetPeerId by remember { mutableStateOf<String?>(null) }
    var pendingMediaTargetGroupId by remember { mutableStateOf<String?>(null) }
    var pendingVipWallpaperPeerId by remember { mutableStateOf<String?>(null) }
    var pendingSoundPickerTarget by remember { mutableStateOf<String?>(null) }
    var activeOverlay by remember { mutableStateOf<ActiveOverlay>(ActiveOverlay.None) }
    var pendingUnlockPeerId by remember { mutableStateOf<String?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }

    fun openChatThreadWithLockCheck(peerId: String) {
        dismissSnackbar()
        if (userSettings.appLock.isChatLocked(peerId)) {
            pendingUnlockPeerId = peerId
        } else {
            activeOverlay = ActiveOverlay.ChatThread(peerId)
        }
    }

    LaunchedEffect(relockGeneration) {
        if (relockGeneration > 0) {
            val cur = activeOverlay
            if (cur is ActiveOverlay.ChatThread && userSettings.appLock.isChatLocked(cur.peerId)) {
                activeOverlay = ActiveOverlay.None
            }
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val target = pendingSoundPickerTarget
        pendingSoundPickerTarget = null
        if (result.resultCode != Activity.RESULT_OK || target.isNullOrBlank()) return@rememberLauncherForActivityResult
        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        val uriString = pickedUri?.toString() ?: NotificationSoundSettings.SILENT_URI
        val fallbackLabel = if (target == "CALL") "Android Ringtone" else "Android Sound"
        val title = NotificationSoundManager.resolveSoundTitle(context, pickedUri, fallbackLabel)
        when (target) {
            "CHAT" -> {
                viewModel.updateChatNotificationSound(useAndroidSound = true, uri = uriString, title = title)
                showQuickSnackbar("Chat sound: $title")
            }
            "ACTIVITY" -> {
                viewModel.updateActivityNotificationSound(useAndroidSound = true, uri = uriString, title = title)
                showQuickSnackbar("Activity sound: $title")
            }
            "CALL" -> {
                viewModel.updateCallRingtoneSound(useAndroidSound = true, uri = uriString, title = title)
                showQuickSnackbar("Call ringtone: $title")
            }
        }
    }

    fun launchAndroidSoundPicker(target: String) {
        NotificationSoundManager.stopPreview()
        pendingSoundPickerTarget = target
        val sounds = userSettings.notificationSounds
        val isCall = target == "CALL"
        val existingUri: Uri? = when (target) {
            "CHAT" -> NotificationSoundManager.resolveChatSoundUri(context, sounds.copy(useAndroidChatSound = true))
            "ACTIVITY" -> NotificationSoundManager.resolveActivitySoundUri(context, sounds.copy(useAndroidActivitySound = true))
            else -> NotificationSoundManager.resolveCallRingtoneUri(context, sounds.copy(useAndroidCallSound = true))
        }
        val pickerIntent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_TYPE,
                if (isCall) RingtoneManager.TYPE_RINGTONE else RingtoneManager.TYPE_NOTIFICATION
            )
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_TITLE,
                when (target) {
                    "CHAT" -> "Choose Android Chat Sound"
                    "ACTIVITY" -> "Choose Android Activity Sound"
                    else -> "Choose Android Call Ringtone"
                }
            )
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        runCatching { ringtonePickerLauncher.launch(pickerIntent) }.onFailure {
            showQuickSnackbar("Could not open Android sound picker")
        }
    }

    val acceptCallPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micOk) {
            viewModel.acceptIncomingCall()
        } else {
            showQuickSnackbar("Microphone permission is required to answer calls")
            viewModel.declineIncomingCall()
        }
    }

    val chatVisualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val peerId = pendingMediaTargetPeerId
        val groupId = pendingMediaTargetGroupId
        pendingMediaTargetPeerId = null
        pendingMediaTargetGroupId = null
        if (uri != null) {
            if (!groupId.isNullOrBlank()) {
                showQuickSnackbar("Preparing group attachment...")
                viewModel.sendGroupMediaAttachment(groupId, uri) { resultMsg ->
                    showQuickSnackbar(resultMsg)
                }
            } else if (!peerId.isNullOrBlank()) {
                showQuickSnackbar("Preparing attachment...")
                viewModel.sendMediaAttachment(peerId, uri) { resultMsg ->
                    showQuickSnackbar(resultMsg)
                }
            }
        }
    }

    val chatDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val peerId = pendingMediaTargetPeerId
        val groupId = pendingMediaTargetGroupId
        pendingMediaTargetPeerId = null
        pendingMediaTargetGroupId = null
        if (uri != null) {
            if (!groupId.isNullOrBlank()) {
                showQuickSnackbar("Preparing group file...")
                viewModel.sendGroupMediaAttachment(groupId, uri) { resultMsg ->
                    showQuickSnackbar(resultMsg)
                }
            } else if (!peerId.isNullOrBlank()) {
                showQuickSnackbar("Preparing file...")
                viewModel.sendMediaAttachment(peerId, uri) { resultMsg ->
                    showQuickSnackbar(resultMsg)
                }
            }
        }
    }

    val bluetoothEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onBluetoothPermissionsOrStateChanged(context)
        showQuickSnackbar("Bluetooth discovery refreshed")
    }

    val screenShareConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            viewModel.startCallScreenShare(result.resultCode, data)
            showQuickSnackbar("Sharing screen (End-to-End Encrypted)")
        } else {
            showQuickSnackbar("Screen sharing cancelled")
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.any { it }) {
            viewModel.onBluetoothPermissionsOrStateChanged(context)
            showQuickSnackbar("Bluetooth discovery enabled • Device is now searchable")
        } else {
            showQuickSnackbar("Bluetooth permission denied (Wi-Fi discovery still works)")
        }
    }

    fun requestBluetoothEnableOrPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val missing = arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE
            ).filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty()) {
                bluetoothPermissionLauncher.launch(missing.toTypedArray())
                return
            }
        } else {
            val hasLoc = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasLoc) {
                bluetoothPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))
                return
            }
        }

        if (!meshStatus.bluetoothEnabled) {
            runCatching {
                bluetoothEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }.onFailure {
                showQuickSnackbar("Turn on Bluetooth in Android Settings to discover nearby devices")
            }
        } else {
            viewModel.onBluetoothPermissionsOrStateChanged(context)
            showQuickSnackbar("Scanning Bluetooth & Wi-Fi peers...")
        }
    }

    LaunchedEffect(selectedTab, userSettings.account.isSignedIn, userSettings.account.localMeshEnabled) {
        if (selectedTab == AppTab.CHAT && userSettings.account.isSignedIn && userSettings.account.localMeshEnabled) {
            viewModel.scanNearbyPeers(context)
        }
    }

    LaunchedEffect(selectedTab, activeOverlay, userSettings.account.isSignedIn, userSettings.cloudRelay.isConfigured) {
        val needsPresence = selectedTab == AppTab.CHAT || activeOverlay is ActiveOverlay.ChatThread || activeOverlay is ActiveOverlay.GroupChat
        if (needsPresence && userSettings.account.isSignedIn && userSettings.cloudRelay.isConfigured) {
            while (true) {
                viewModel.refreshFriendsPresence()
                delay(25_000L)
            }
        }
    }

    LaunchedEffect(pendingOpenAddTask, prefillDate) {
        if (pendingOpenAddTask) {
            fabExpanded = false
            activeOverlay = ActiveOverlay.AddTask(prefillDate)
            viewModel.consumePendingAddTask()
        }
    }

    LaunchedEffect(pendingOpenChatPeerId) {
        val peerId = pendingOpenChatPeerId
        if (!peerId.isNullOrBlank()) {
            fabExpanded = false
            openChatThreadWithLockCheck(peerId)
            viewModel.consumePendingOpenChatPeer()
        }
    }

    LaunchedEffect(pendingOpenGroupId) {
        val groupId = pendingOpenGroupId
        if (!groupId.isNullOrBlank()) {
            fabExpanded = false
            activeOverlay = ActiveOverlay.GroupChat(groupId)
            viewModel.consumePendingOpenGroup()
        }
    }

    BackHandler(enabled = fabExpanded || activeOverlay !is ActiveOverlay.None) {
        if (fabExpanded) {
            fabExpanded = false
        } else {
            dismissSnackbar()
            activeOverlay = when (val current = activeOverlay) {
                is ActiveOverlay.NoteEditor -> if (current.returnToList) ActiveOverlay.NotesList else ActiveOverlay.None
                ActiveOverlay.NotesList -> ActiveOverlay.None
                is ActiveOverlay.AddTask -> ActiveOverlay.None
                is ActiveOverlay.ChatThread -> ActiveOverlay.None
                is ActiveOverlay.GroupChat -> ActiveOverlay.None
                is ActiveOverlay.GroupTripPlanner -> ActiveOverlay.GroupChat(current.groupId)
                ActiveOverlay.ChatSettings -> ActiveOverlay.None
                ActiveOverlay.None -> ActiveOverlay.None
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    ProfilePhotoStorage.saveAvatarFromUri(
                        context = context,
                        sourceUri = uri,
                        previousPhotoPath = userSettings.profile.photoPath
                    )
                }
                if (savedPath != null) {
                    viewModel.updateProfilePhoto(savedPath)
                    showQuickSnackbar("Display photo updated")
                } else {
                    showQuickSnackbar("Could not load selected image")
                }
            }
        }
    }

    val chatWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    ChatWallpaperStorage.saveWallpaperFromUri(
                        context = context,
                        sourceUri = uri,
                        previousPath = userSettings.chatWallpaper.customImagePath
                    )
                }
                if (savedPath != null) {
                    viewModel.setCustomChatWallpaper(savedPath)
                    showQuickSnackbar("Chat wallpaper updated")
                } else {
                    showQuickSnackbar("Could not load selected wallpaper")
                }
            }
        }
    }

    val vipWallpaperLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetPeerId = pendingVipWallpaperPeerId
        pendingVipWallpaperPeerId = null
        if (uri != null && !targetPeerId.isNullOrBlank()) {
            showQuickSnackbar("Applying VIP chat wallpaper...")
            viewModel.updateVipChatWallpaperCustomPhoto(targetPeerId, uri) { resultMsg ->
                showQuickSnackbar(resultMsg)
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captureFile = pendingCameraFile
        pendingCameraFile = null
        if (success && captureFile != null) {
            scope.launch {
                val savedPath = withContext(Dispatchers.IO) {
                    val saved = ProfilePhotoStorage.saveAvatarFromFile(
                        context = context,
                        sourceFile = captureFile,
                        previousPhotoPath = userSettings.profile.photoPath
                    )
                    captureFile.delete()
                    saved
                }
                if (savedPath != null) {
                    viewModel.updateProfilePhoto(savedPath)
                    showQuickSnackbar("Display photo captured & updated")
                } else {
                    showQuickSnackbar("Could not save captured photo")
                }
            }
        } else {
            captureFile?.delete()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val overlay = activeOverlay) {
            is ActiveOverlay.ChatThread -> {
                val initialFriend = remember(overlay.peerId) {
                    friends.firstOrNull { it.peerId == overlay.peerId }
                }
                val friendLookupFlow = remember(overlay.peerId) {
                    viewModel.observeFriend(overlay.peerId).map { it to true }
                }
                val messagesFlow = remember(overlay.peerId) { viewModel.observeMessagesForPeer(overlay.peerId) }
                val friendLookup by friendLookupFlow.collectAsStateWithLifecycle(
                    initialValue = initialFriend to (initialFriend != null)
                )
                val chatMessages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val livePeer = discoveredPeers.firstOrNull { it.peerId == overlay.peerId }

                DisposableEffect(overlay.peerId) {
                    viewModel.setActiveChatPeer(overlay.peerId)
                    onDispose { viewModel.setActiveChatPeer(null) }
                }

                val (currentFriend, hasLoadedFriend) = friendLookup
                when {
                    currentFriend != null -> {
                        val safetyCode = remember(currentFriend.publicKeyBase64) {
                            viewModel.computeSafetyCode(currentFriend.publicKeyBase64)
                        }
                        val isCloudOnline = currentFriend.peerId in cloudOnlinePeerIds
                        ChatThreadScreen(
                            friend = currentFriend,
                            isOnline = livePeer != null || isCloudOnline,
                            onlineTransportLabel = when {
                                livePeer != null && meshStatus.bluetoothOnlyMode -> "Bluetooth (Wi-Fi Off)"
                                livePeer != null -> livePeer.transport.label
                                isCloudOnline -> "PC Cloud"
                                meshStatus.bluetoothOnlyMode -> "Bluetooth"
                                else -> currentFriend.lastTransport
                            },
                            messages = chatMessages,
                            transferProgress = transferProgress,
                            activeLiveShare = activeLiveShares[currentFriend.peerId],
                            safetyCode = safetyCode,
                            chatWallpaper = userSettings.chatWallpaper,
                            vipWallpaperSyncEnabled = userSettings.vipWallpaperSyncEnabled,
                            shareLastSeen = userSettings.chatPrivacy.shareLastSeen,
                            readReceiptsEnabled = userSettings.chatPrivacy.readReceiptsEnabled,
                            myTasks = allTasks,
                            myNotes = notes,
                            allFriends = friends,
                            allGroups = groups,
                            openReminderComposerInitially = overlay.openReminderInitially,
                            onBack = {
                                dismissSnackbar()
                                activeOverlay = ActiveOverlay.None
                            },
                            onSendText = { text -> viewModel.sendTextMessage(currentFriend.peerId, text) },
                            onSendRichMedia = { staged ->
                                viewModel.sendStagedRichMedia(currentFriend.peerId, staged) { msg ->
                                    showQuickSnackbar(msg)
                                }
                            },
                            onSendBuiltInSticker = { sticker ->
                                viewModel.sendBuiltInSticker(currentFriend.peerId, sticker)
                            },
                            onEditText = { msgId, newText ->
                                viewModel.editTextMessage(currentFriend.peerId, msgId, newText) { res ->
                                    res.onFailure { err ->
                                        showQuickSnackbar(err.message ?: "Could not edit message")
                                    }
                                }
                            },
                            onForwardText = { forwardedText, peerIds, groupIds ->
                                peerIds.forEach { pid -> viewModel.sendTextMessage(pid, forwardedText) }
                                groupIds.forEach { gid -> viewModel.sendGroupTextMessage(gid, forwardedText) }
                                val total = peerIds.size + groupIds.size
                                val label = if (total == 1) {
                                    peerIds.firstOrNull()?.let { pid -> friends.firstOrNull { it.peerId == pid }?.displayName }
                                        ?: groupIds.firstOrNull()?.let { gid -> groups.firstOrNull { it.groupId == gid }?.name }
                                        ?: "1 chat"
                                } else "$total chats"
                                showQuickSnackbar("Forwarded to $label")
                            },
                            onSendVoiceNote = { audioFile, durationMs ->
                                viewModel.sendVoiceNote(currentFriend.peerId, audioFile, durationMs) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onVoiceNoteFeedback = { msg -> showQuickSnackbar(msg) },
                            onStartVoiceCall = {
                                viewModel.startVoiceCall(currentFriend.peerId) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onStartVideoCall = {
                                viewModel.startVideoCall(currentFriend.peerId) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onClearChat = {
                                viewModel.clearChatHistory(currentFriend.peerId) {
                                    showQuickSnackbar("Chat with ${currentFriend.displayName} cleared")
                                }
                            },
                            onExchangeEncryptionKey = {
                                viewModel.exchangeKeyWithFriend(currentFriend.peerId) { ok ->
                                    showQuickSnackbar(
                                        if (ok) "End-to-End Encryption keys verified!"
                                        else "Could not reach ${currentFriend.displayName} right now"
                                    )
                                }
                            },
                            onPickPhotoOrVideo = {
                                pendingMediaTargetGroupId = null
                                pendingMediaTargetPeerId = currentFriend.peerId
                                chatVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onPickDocumentFile = {
                                pendingMediaTargetGroupId = null
                                pendingMediaTargetPeerId = currentFriend.peerId
                                chatDocumentLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenMediaFile = { localPath, mimeType ->
                                val opened = ChatMediaStorage.openFileExternally(context, localPath, mimeType)
                                if (!opened) {
                                    showQuickSnackbar("No app installed to open this file type")
                                }
                            },
                            onSaveMediaFile = { localPath, fileName, mimeType ->
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        ChatMediaStorage.saveToDeviceMediaOrDownloads(context, localPath, fileName, mimeType)
                                    }
                                    showQuickSnackbar(
                                        if (saved) "Saved $fileName to device"
                                        else "Could not save file"
                                    )
                                }
                            },
                            onShareTask = { task ->
                                viewModel.shareTaskWithFriend(currentFriend.peerId, task)
                                showQuickSnackbar(
                                    if (currentFriend.isVip) "Shared task • Auto-adds to ${currentFriend.displayName}'s calendar"
                                    else "Shared task with ${currentFriend.displayName}"
                                )
                            },
                            onShareNote = { note ->
                                viewModel.shareNoteWithFriend(currentFriend.peerId, note)
                                showQuickSnackbar("Shared note with ${currentFriend.displayName}")
                            },
                            onSendFriendReminder = { payload ->
                                viewModel.sendFriendReminder(currentFriend.peerId, payload)
                                showQuickSnackbar(
                                    if (currentFriend.isVip) "VIP reminder • Auto-scheduled for ${currentFriend.displayName}"
                                    else "Reminder sent to ${currentFriend.displayName}"
                                )
                            },
                            onShareLocationMarker = { payload ->
                                viewModel.shareLocationMarker(currentFriend.peerId, payload)
                                showQuickSnackbar("Shared location pin with ${currentFriend.displayName}")
                            },
                            onStartLiveLocation = { label, durationMin, lat, lng ->
                                viewModel.startLiveLocationSharing(
                                    targetId = currentFriend.peerId,
                                    isGroup = false,
                                    label = label,
                                    durationMinutes = durationMin,
                                    initialLat = lat,
                                    initialLng = lng
                                ) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onStopLiveLocation = {
                                viewModel.stopLiveLocationSharing(currentFriend.peerId) {
                                    showQuickSnackbar("Stopped sharing live location")
                                }
                            },
                            onImportSharedTask = { msg ->
                                viewModel.importSharedTask(msg) { ok ->
                                    showQuickSnackbar(if (ok) "Task imported to your schedule" else "Could not import task")
                                }
                            },
                            onImportSharedNote = { msg ->
                                viewModel.importSharedNote(msg) { ok ->
                                    showQuickSnackbar(if (ok) "Note saved to your library" else "Could not save note")
                                }
                            },
                            onAcceptFriendReminder = { msg ->
                                onEnsureNotificationPermission()
                                viewModel.acceptFriendReminder(msg, currentFriend.displayName) { ok ->
                                    showQuickSnackbar(if (ok) "Friend reminder scheduled!" else "Could not schedule reminder")
                                }
                            },
                            onDeclineMessageAction = { msgId ->
                                viewModel.declineMessageAction(msgId)
                            },
                            onSendVipRequest = {
                                viewModel.sendVipRequest(currentFriend.peerId) { delivered ->
                                    showQuickSnackbar(
                                        if (delivered) "VIP Partner request sent to ${currentFriend.displayName}"
                                        else "VIP Partner request queued for ${currentFriend.displayName}"
                                    )
                                }
                            },
                            onAcceptVipRequest = {
                                onEnsureNotificationPermission()
                                viewModel.acceptVipRequest(currentFriend.peerId)
                                showQuickSnackbar("VIP Partner active with ${currentFriend.displayName}!")
                            },
                            onDeclineVipRequest = {
                                viewModel.declineVipRequest(currentFriend.peerId)
                                showQuickSnackbar("VIP Partner request declined")
                            },
                            onRevokeVipStatus = {
                                viewModel.revokeVipStatus(currentFriend.peerId)
                                showQuickSnackbar("VIP Partner status removed")
                            },
                            onSelectVipWallpaperPreset = { presetId ->
                                viewModel.updateVipChatWallpaperPreset(currentFriend.peerId, presetId) { msg ->
                                    showQuickSnackbar(msg)
                                }
                            },
                            onPickVipWallpaperPhoto = {
                                pendingVipWallpaperPeerId = currentFriend.peerId
                                vipWallpaperLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }

                    !hasLoadedFriend -> {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    else -> {
                        LaunchedEffect(overlay.peerId) {
                            activeOverlay = ActiveOverlay.None
                        }
                    }
                }
            }

            is ActiveOverlay.GroupChat -> {
                val initialGroup = remember(overlay.groupId) {
                    groups.firstOrNull { it.groupId == overlay.groupId }
                }
                val groupLookupFlow = remember(overlay.groupId) {
                    viewModel.observeGroup(overlay.groupId).map { it to true }
                }
                val groupMessagesFlow = remember(overlay.groupId) {
                    viewModel.observeMessagesForGroup(overlay.groupId)
                }
                val groupLookup by groupLookupFlow.collectAsStateWithLifecycle(
                    initialValue = initialGroup to (initialGroup != null)
                )
                val groupMessages by groupMessagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                        val onlinePeerIds = remember(discoveredPeers, cloudOnlinePeerIds) {
                            discoveredPeers.map { it.peerId }.toSet() + cloudOnlinePeerIds
                        }

                DisposableEffect(overlay.groupId) {
                    viewModel.setActiveGroup(overlay.groupId)
                    onDispose { viewModel.setActiveGroup(null) }
                }

                val (currentGroup, hasLoadedGroup) = groupLookup
                when {
                    currentGroup != null -> {
                        GroupChatThreadScreen(
                            group = currentGroup,
                            myUserId = userSettings.account.userId,
                            onlinePeerIds = onlinePeerIds,
                            allFriends = friends,
                            allGroups = groups,
                            messages = groupMessages,
                            transferProgress = transferProgress,
                            myActiveLiveShare = activeLiveShares[currentGroup.groupId],
                            chatWallpaper = userSettings.chatWallpaper,
                            readReceiptsEnabled = userSettings.chatPrivacy.readReceiptsEnabled,
                            myTasks = allTasks,
                            myNotes = notes,
                            onBack = {
                                dismissSnackbar()
                                activeOverlay = ActiveOverlay.None
                            },
                            onSendText = { text -> viewModel.sendGroupTextMessage(currentGroup.groupId, text) },
                            onSendRichMedia = { staged ->
                                viewModel.sendGroupStagedRichMedia(currentGroup.groupId, staged) { msg ->
                                    showQuickSnackbar(msg)
                                }
                            },
                            onSendBuiltInSticker = { sticker ->
                                viewModel.sendGroupBuiltInSticker(currentGroup.groupId, sticker)
                            },
                            onEditText = { msgId, newText ->
                                viewModel.editGroupTextMessage(currentGroup.groupId, msgId, newText) { res ->
                                    res.onFailure { err ->
                                        showQuickSnackbar(err.message ?: "Could not edit message")
                                    }
                                }
                            },
                            onForwardText = { forwardedText, peerIds, groupIds ->
                                peerIds.forEach { pid -> viewModel.sendTextMessage(pid, forwardedText) }
                                groupIds.forEach { gid -> viewModel.sendGroupTextMessage(gid, forwardedText) }
                                val total = peerIds.size + groupIds.size
                                val label = if (total == 1) {
                                    peerIds.firstOrNull()?.let { pid -> friends.firstOrNull { it.peerId == pid }?.displayName }
                                        ?: groupIds.firstOrNull()?.let { gid -> groups.firstOrNull { it.groupId == gid }?.name }
                                        ?: "1 chat"
                                } else "$total chats"
                                showQuickSnackbar("Forwarded to $label")
                            },
                            onSendVoiceNote = { file, durMs ->
                                viewModel.sendGroupVoiceNote(currentGroup.groupId, file, durMs) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onVoiceNoteFeedback = { msg -> showQuickSnackbar(msg) },
                            onPickPhotoOrVideo = {
                                pendingMediaTargetPeerId = null
                                pendingMediaTargetGroupId = currentGroup.groupId
                                chatVisualMediaLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            onPickDocumentFile = {
                                pendingMediaTargetPeerId = null
                                pendingMediaTargetGroupId = currentGroup.groupId
                                chatDocumentLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenMediaFile = { localPath, mimeType ->
                                val opened = ChatMediaStorage.openFileExternally(context, localPath, mimeType)
                                if (!opened) {
                                    showQuickSnackbar("No app installed to open this file type")
                                }
                            },
                            onSaveMediaFile = { localPath, fileName, mimeType ->
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        ChatMediaStorage.saveToDeviceMediaOrDownloads(context, localPath, fileName, mimeType)
                                    }
                                    showQuickSnackbar(
                                        if (saved) "Saved $fileName to device"
                                        else "Could not save file"
                                    )
                                }
                            },
                            onShareTask = { task ->
                                viewModel.shareTaskToGroup(currentGroup.groupId, task)
                                showQuickSnackbar("Shared task with ${currentGroup.name}")
                            },
                            onShareNote = { note ->
                                viewModel.shareNoteToGroup(currentGroup.groupId, note)
                                showQuickSnackbar("Shared note with ${currentGroup.name}")
                            },
                            onSendGroupReminder = { payload ->
                                viewModel.sendGroupReminder(currentGroup.groupId, payload)
                                showQuickSnackbar("Reminder sent to ${currentGroup.name}")
                            },
                            onOpenTripPlanner = {
                                dismissSnackbar()
                                activeOverlay = ActiveOverlay.GroupTripPlanner(currentGroup.groupId)
                            },
                            onShareLocationMarker = { payload ->
                                viewModel.shareGroupLocationMarker(currentGroup.groupId, payload)
                                showQuickSnackbar("Shared location marker with ${currentGroup.name}")
                            },
                            onStartLiveLocation = { label, durationMin, lat, lng ->
                                viewModel.startLiveLocationSharing(
                                    targetId = currentGroup.groupId,
                                    isGroup = true,
                                    label = label,
                                    durationMinutes = durationMin,
                                    initialLat = lat,
                                    initialLng = lng
                                ) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onStopLiveLocation = {
                                viewModel.stopLiveLocationSharing(currentGroup.groupId) {
                                    showQuickSnackbar("Stopped sharing live location in ${currentGroup.name}")
                                }
                            },
                            onImportSharedTask = { msg ->
                                viewModel.importGroupSharedTask(msg) { ok ->
                                    showQuickSnackbar(if (ok) "Task added to your schedule" else "Could not import task")
                                }
                            },
                            onImportSharedNote = { msg ->
                                viewModel.importGroupSharedNote(msg) { ok ->
                                    showQuickSnackbar(if (ok) "Note saved to your Notes" else "Could not import note")
                                }
                            },
                            onAcceptReminder = { msg ->
                                onEnsureNotificationPermission()
                                viewModel.acceptGroupReminder(msg) { ok ->
                                    showQuickSnackbar(if (ok) "Reminder scheduled!" else "Could not schedule reminder")
                                }
                            },
                            onDeclineAction = { msgId -> viewModel.declineGroupMessageAction(msgId) },
                            onRenameGroup = { newName ->
                                viewModel.renameGroup(currentGroup.groupId, newName) { ok ->
                                    if (ok) showQuickSnackbar("Group renamed to $newName")
                                }
                            },
                            onAddMembers = { ids ->
                                viewModel.addMembersToGroup(currentGroup.groupId, ids) { count ->
                                    if (count > 0) showQuickSnackbar("Added $count member${if (count > 1) "s" else ""}")
                                }
                            },
                            onClearChat = {
                                viewModel.clearGroupChat(currentGroup.groupId) {
                                    showQuickSnackbar("Group chat cleared")
                                }
                            },
                            onLeaveGroup = {
                                viewModel.leaveGroup(currentGroup.groupId) {
                                    activeOverlay = ActiveOverlay.None
                                    showQuickSnackbar("Left ${currentGroup.name}")
                                }
                            }
                        )
                    }

                    hasLoadedGroup -> {
                        LaunchedEffect(overlay.groupId) {
                            activeOverlay = ActiveOverlay.None
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }

            is ActiveOverlay.GroupTripPlanner -> {
                val initialGroup = remember(overlay.groupId) {
                    groups.firstOrNull { it.groupId == overlay.groupId }
                }
                val groupLookupFlow = remember(overlay.groupId) {
                    viewModel.observeGroup(overlay.groupId).map { it to true }
                }
                val groupMessagesFlow = remember(overlay.groupId) {
                    viewModel.observeMessagesForGroup(overlay.groupId)
                }
                val groupLookup by groupLookupFlow.collectAsStateWithLifecycle(
                    initialValue = initialGroup to (initialGroup != null)
                )
                val groupMessages by groupMessagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                val (currentGroup, hasLoadedGroup) = groupLookup

                when {
                    currentGroup != null -> {
                        TripPlannerMapScreen(
                            group = currentGroup,
                            groupMessages = groupMessages,
                            myActiveLiveShare = activeLiveShares[currentGroup.groupId],
                            myDisplayName = userSettings.account.effectiveDisplayName,
                            onBack = {
                                dismissSnackbar()
                                activeOverlay = ActiveOverlay.GroupChat(currentGroup.groupId)
                            },
                            onSaveTripPlan = { updatedPlan, shareCard ->
                                viewModel.updateGroupTripPlan(currentGroup.groupId, updatedPlan, shareCardToChat = shareCard)
                                showQuickSnackbar(
                                    if (shareCard) "Trip Map synced & shared to ${currentGroup.name}!"
                                    else "Trip Map updated for ${currentGroup.name}"
                                )
                            },
                            onStartLiveLocationOnTrip = { label, durationMin, lat, lng ->
                                viewModel.startLiveLocationSharing(
                                    targetId = currentGroup.groupId,
                                    isGroup = true,
                                    label = label,
                                    durationMinutes = durationMin,
                                    initialLat = lat,
                                    initialLng = lng
                                ) { status ->
                                    showQuickSnackbar(status)
                                }
                            },
                            onStopLiveLocationOnTrip = {
                                viewModel.stopLiveLocationSharing(currentGroup.groupId) {
                                    showQuickSnackbar("Stopped live location on trip map")
                                }
                            }
                        )
                    }

                    hasLoadedGroup -> {
                        LaunchedEffect(overlay.groupId) {
                            activeOverlay = ActiveOverlay.None
                        }
                    }

                    else -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }

            ActiveOverlay.ChatSettings -> {
                ChatSettingsScreen(
                    account = userSettings.account,
                    userPhotoPath = userSettings.profile.photoPath,
                    userInitials = userSettings.profile.initials,
                    wallpaper = userSettings.chatWallpaper,
                    vipWallpaperSyncEnabled = userSettings.vipWallpaperSyncEnabled,
                    vipFriends = friends.filter { it.isVip },
                    acceptedFriends = friends.filter { it.status == FriendStatus.ACCEPTED },
                    appLock = userSettings.appLock,
                    chatPrivacy = userSettings.chatPrivacy,
                    cloudRelay = userSettings.cloudRelay,
                    meshStatus = meshStatus,
                    notificationSounds = userSettings.notificationSounds,
                    onBack = {
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.None
                    },
                    onSaveAccount = { displayName, handle ->
                        viewModel.saveAccount(context, displayName, handle)
                        showQuickSnackbar("Local account updated")
                    },
                    onToggleLocalMesh = { enabled ->
                        if (enabled) onEnsureNotificationPermission()
                        viewModel.setLocalMeshEnabled(context, enabled)
                        showQuickSnackbar(if (enabled) "Nearby Wi-Fi & BT mesh active" else "Nearby mesh paused")
                    },
                    onTestCloudRelay = { url, pass, cb ->
                        viewModel.testCloudRelayConnection(url, pass, cb)
                    },
                    onSaveCloudRelay = { enabled, url, backupUrl, pass ->
                        if (enabled) onEnsureNotificationPermission()
                        viewModel.saveCloudRelayConfig(enabled, url, pass, backupUrl)
                        showQuickSnackbar(
                            if (enabled) {
                                if (backupUrl.isNotBlank()) "Primary & Backup Cloud Servers saved"
                                else "Personal Cloud Server saved & connecting..."
                            } else "Personal Cloud Server turned off"
                        )
                    },
                    onSelectWallpaperPreset = { presetId ->
                        viewModel.selectChatWallpaperPreset(presetId)
                        val name = com.daypulse.app.data.model.ChatWallpaperSettings.findPreset(presetId)?.name
                        showQuickSnackbar(if (name != null) "Default wallpaper set to $name" else "Default chat background restored")
                    },
                    onPickCustomWallpaper = {
                        chatWallpaperLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearCustomWallpaper = {
                        ChatWallpaperStorage.deleteWallpaperFile(userSettings.chatWallpaper.customImagePath)
                        viewModel.clearCustomChatWallpaper()
                        showQuickSnackbar("Custom wallpaper removed")
                    },
                    onToggleVipWallpaperSync = { enabled ->
                        viewModel.setVipWallpaperSyncEnabled(enabled)
                        showQuickSnackbar(
                            if (enabled) "VIP Wallpaper Sync ON (requires both users ON)"
                            else "VIP Wallpaper Sync OFF"
                        )
                    },
                    onSelectVipWallpaperPreset = { peerId, presetId ->
                        viewModel.updateVipChatWallpaperPreset(peerId, presetId) { msg ->
                            showQuickSnackbar(msg)
                        }
                    },
                    onPickVipWallpaperPhoto = { peerId ->
                        pendingVipWallpaperPeerId = peerId
                        vipWallpaperLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onToggleAndroidChatSound = { enabled ->
                        viewModel.updateChatNotificationSound(useAndroidSound = enabled)
                        showQuickSnackbar(if (enabled) "Chats now use Android notification sound" else "Chats now use DayPulse Chat Pop")
                    },
                    onPickAndroidChatSound = { launchAndroidSoundPicker("CHAT") },
                    onPreviewChatSound = {
                        NotificationSoundManager.previewSound(
                            context,
                            NotificationSoundManager.resolveChatSoundUri(context, userSettings.notificationSounds),
                            isRingtone = false
                        )
                    },
                    onToggleAndroidCallSound = { enabled ->
                        viewModel.updateCallRingtoneSound(useAndroidSound = enabled)
                        showQuickSnackbar(if (enabled) "Calls now use Android ringtone" else "Calls now use DayPulse Tone")
                    },
                    onPickAndroidCallSound = { launchAndroidSoundPicker("CALL") },
                    onPreviewCallSound = {
                        NotificationSoundManager.previewSound(
                            context,
                            NotificationSoundManager.resolveCallRingtoneUri(context, userSettings.notificationSounds),
                            isRingtone = true
                        )
                    },
                    onSetAppLockPin = { pin ->
                        viewModel.updateAppLockPin(pin)
                        showQuickSnackbar("Backup PIN saved")
                    },
                    onVerifyAppLockPin = { pin -> viewModel.verifyAppLockPin(pin) },
                    onSetChatLocked = { peerId, locked ->
                        viewModel.setChatLocked(peerId, locked)
                        val name = friends.firstOrNull { it.peerId == peerId }?.displayName ?: "Chat"
                        showQuickSnackbar(if (locked) "$name locked (Biometrics & PIN)" else "$name unlocked")
                    },
                    onToggleShareLastSeen = { enabled ->
                        viewModel.setShareLastSeen(enabled)
                        showQuickSnackbar(
                            if (enabled) "Last Seen sharing ON"
                            else "Last Seen hidden (reciprocal)"
                        )
                    },
                    onToggleReadReceipts = { enabled ->
                        viewModel.setReadReceiptsEnabled(enabled)
                        showQuickSnackbar(
                            if (enabled) "Read receipts ON"
                            else "Read receipts OFF (Sent & Delivered only)"
                        )
                    },
                    onSignOutAccount = {
                        viewModel.signOutAccount(context)
                        activeOverlay = ActiveOverlay.None
                        showQuickSnackbar("Signed out of local account")
                    }
                )
            }

            is ActiveOverlay.AddTask -> {
                AddTaskScreen(
                    initialDate = overlay.prefillDate,
                    availableLabels = labels,
                    onBack = {
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.None
                    },
                    onCreateCustomLabel = { name, colorIdx ->
                        viewModel.addCustomLabel(name, colorIdx)
                    },
                    onSaveTask = { title, description, date, startMin, endMin, repeatType, repeatMask, colorIdx, taskType, label, reminders ->
                        if (reminders.isNotEmpty()) {
                            onEnsureNotificationPermission()
                        }
                        viewModel.addTask(
                            title = title,
                            description = description,
                            scheduledDate = date,
                            startTimeMinutes = startMin,
                            endTimeMinutes = endMin,
                            repeatType = repeatType,
                            repeatDaysMask = repeatMask,
                            accentColorIndex = colorIdx,
                            taskType = taskType,
                            label = label,
                            reminderTimesMinutes = reminders
                        ) {
                            val remNote = if (reminders.isNotEmpty()) {
                                " (${reminders.size} reminder${if (reminders.size > 1) "s" else ""} set)"
                            } else ""
                            activeOverlay = ActiveOverlay.None
                            if (date == todayDate) {
                                viewModel.selectTab(AppTab.TODAY)
                            } else {
                                viewModel.selectTab(AppTab.CALENDAR)
                            }
                            showQuickSnackbar("Task saved$remNote & synced")
                        }
                    }
                )
            }

            is ActiveOverlay.NoteEditor -> {
                NoteEditorScreen(
                    existingNote = overlay.note,
                    totalNotesCount = notes.size,
                    availableLabels = labels,
                    onBack = {
                        dismissSnackbar()
                        activeOverlay = if (overlay.returnToList) ActiveOverlay.NotesList else ActiveOverlay.None
                    },
                    onOpenNotesList = {
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.NotesList
                    },
                    onSaveNote = { existingId, title, contentText, spansJson, label, accentColorIndex, isPinned, createdAt ->
                        viewModel.saveNote(
                            existingId = existingId,
                            title = title,
                            contentText = contentText,
                            spansJson = spansJson,
                            label = label,
                            accentColorIndex = accentColorIndex,
                            isPinned = isPinned,
                            createdAtEpochMs = createdAt
                        ) {
                            activeOverlay = if (overlay.returnToList) ActiveOverlay.NotesList else ActiveOverlay.None
                            showQuickSnackbar("Note saved")
                        }
                    },
                    onDeleteNote = if (overlay.note != null) { id ->
                        viewModel.deleteNote(id)
                        activeOverlay = if (overlay.returnToList) ActiveOverlay.NotesList else ActiveOverlay.None
                        showQuickSnackbar("Note deleted")
                    } else null
                )
            }

            ActiveOverlay.NotesList -> {
                NotesListScreen(
                    notes = notes,
                    onBack = {
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.None
                    },
                    onCreateNewNote = {
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.NoteEditor(note = null, returnToList = true)
                    },
                    onOpenNote = { note ->
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.NoteEditor(note = note, returnToList = true)
                    },
                    onTogglePin = { id, pinned -> viewModel.togglePinNote(id, pinned) },
                    onDeleteNote = { id ->
                        viewModel.deleteNote(id)
                        showQuickSnackbar("Note deleted")
                    }
                )
            }

            ActiveOverlay.None -> {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == AppTab.CHAT,
                                onClick = {
                                    fabExpanded = false
                                    dismissSnackbar()
                                    viewModel.selectTab(AppTab.CHAT)
                                },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (totalChatBadgeCount > 0) {
                                                Badge { Text(totalChatBadgeCount.coerceAtMost(99).toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selectedTab == AppTab.CHAT) {
                                                Icons.Filled.Forum
                                            } else {
                                                Icons.Outlined.Forum
                                            },
                                            contentDescription = "Chat"
                                        )
                                    }
                                },
                                label = { Text("Chat") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.CALENDAR,
                                onClick = {
                                    fabExpanded = false
                                    dismissSnackbar()
                                    viewModel.selectTab(AppTab.CALENDAR)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == AppTab.CALENDAR) {
                                            Icons.Filled.CalendarMonth
                                        } else {
                                            Icons.Outlined.CalendarMonth
                                        },
                                        contentDescription = "Calendar"
                                    )
                                },
                                label = { Text("Calendar") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.TODAY,
                                onClick = {
                                    fabExpanded = false
                                    dismissSnackbar()
                                    viewModel.selectTab(AppTab.TODAY)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == AppTab.TODAY) {
                                            Icons.Filled.CheckCircle
                                        } else {
                                            Icons.Outlined.CheckCircle
                                        },
                                        contentDescription = "Today's Tasks"
                                    )
                                },
                                label = { Text("Today") }
                            )
                            NavigationBarItem(
                                selected = selectedTab == AppTab.SETTINGS,
                                onClick = {
                                    fabExpanded = false
                                    dismissSnackbar()
                                    viewModel.selectTab(AppTab.SETTINGS)
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selectedTab == AppTab.SETTINGS) {
                                            Icons.Filled.Settings
                                        } else {
                                            Icons.Outlined.Settings
                                        },
                                        contentDescription = "Settings"
                                    )
                                },
                                label = { Text("Settings") }
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            AppTab.CALENDAR -> CalendarScreen(
                                displayedMonth = displayedMonth,
                                selectedDate = selectedDate,
                                todayDate = todayDate,
                                monthIndicators = monthIndicators,
                                selectedDateTasks = selectedDateTasks,
                                userFirstName = userSettings.profile.firstName,
                                userInitials = userSettings.profile.initials,
                                userPhotoPath = userSettings.profile.photoPath,
                                onEditProfilePhoto = { showPhotoPickerDialog = true },
                                onSelectDate = viewModel::selectDate,
                                onPreviousMonth = viewModel::previousMonth,
                                onNextMonth = viewModel::nextMonth,
                                onJumpToToday = viewModel::jumpToToday,
                                onAddTaskForDate = viewModel::openAddTaskForDate,
                                onOpenTodayTab = {
                                    dismissSnackbar()
                                    viewModel.selectTab(AppTab.TODAY)
                                },
                                onToggleSimpleDone = { viewModel.toggleSimpleTaskDone(it, selectedDate) },
                                onStartTask = { viewModel.startTask(it, selectedDate) },
                                onPauseTask = { viewModel.pauseTask(it, selectedDate) },
                                onResumeTask = { viewModel.resumeTask(it, selectedDate) },
                                onEndTask = { viewModel.endTask(it, selectedDate) },
                                onSeedSamples = {
                                    onEnsureNotificationPermission()
                                    viewModel.seedSampleTasks()
                                    showQuickSnackbar("Sample Simple & Complex tasks added")
                                }
                            )

                            AppTab.TODAY -> TodayTasksScreen(
                                todayDate = todayDate,
                                tasks = todayTasks,
                                notes = notes,
                                selectedLabelFilter = selectedLabelFilter,
                                groupByLabel = groupByLabel,
                                onSelectLabelFilter = viewModel::selectLabelFilter,
                                onToggleGroupByLabel = viewModel::toggleGroupByLabel,
                                onToggleSimpleDone = { viewModel.toggleSimpleTaskDone(it, todayDate) },
                                onStartTask = { viewModel.startTask(it, todayDate) },
                                onPauseTask = { viewModel.pauseTask(it, todayDate) },
                                onResumeTask = { viewModel.resumeTask(it, todayDate) },
                                onEndTask = { viewModel.endTask(it, todayDate) },
                                onLogComplexTime = { id, prodMin, idleMin ->
                                    viewModel.logComplexTaskTime(id, todayDate, prodMin, idleMin)
                                    showQuickSnackbar("Logged ${prodMin}m productive, ${idleMin}m idle")
                                },
                                onDeleteTask = { id ->
                                    viewModel.deleteTask(id)
                                    showQuickSnackbar("Task deleted")
                                },
                                onAddTaskClick = { viewModel.openAddTaskForDate(todayDate) },
                                onSeedSamples = {
                                    onEnsureNotificationPermission()
                                    viewModel.seedSampleTasks()
                                    showQuickSnackbar("Sample Simple & Complex tasks added")
                                },
                                onOpenNote = { note ->
                                    dismissSnackbar()
                                    activeOverlay = ActiveOverlay.NoteEditor(note, returnToList = false)
                                },
                                onCreateNewNote = {
                                    dismissSnackbar()
                                    activeOverlay = ActiveOverlay.NoteEditor(null, returnToList = false)
                                },
                                onTogglePinNote = { id, pinned -> viewModel.togglePinNote(id, pinned) },
                                onDeleteNote = { id ->
                                    viewModel.deleteNote(id)
                                    showQuickSnackbar("Note deleted")
                                }
                            )

                            AppTab.CHAT -> MessagesScreen(
                                account = userSettings.account,
                                userPhotoPath = userSettings.profile.photoPath,
                                userInitials = userSettings.profile.initials,
                                defaultProfileName = userSettings.profile.name,
                                meshStatus = meshStatus,
                                discoveredPeers = discoveredPeers,
                                friends = friends,
                                unreadByPeer = unreadByPeer,
                                lockedPeerIds = if (userSettings.appLock.hasPin) userSettings.appLock.lockedPeerIds else emptySet(),
                                cloudOnlinePeerIds = cloudOnlinePeerIds,
                                shareLastSeen = userSettings.chatPrivacy.shareLastSeen,
                                groups = groups,
                                unreadByGroup = unreadByGroup,
                                tilePopupsByPeer = tilePopupsByPeer,
                                tilePopupsByGroup = tilePopupsByGroup,
                                onEditProfilePhoto = { showPhotoPickerDialog = true },
                                onSaveAccount = { displayName, handle ->
                                    onEnsureNotificationPermission()
                                    viewModel.saveAccount(context, displayName, handle)
                                    if (!meshStatus.bluetoothPermissionGranted) {
                                        requestBluetoothEnableOrPermissions()
                                    }
                                    showQuickSnackbar("Local account active • Searchable on Wi-Fi & Bluetooth")
                                },
                                onOpenChatSettings = {
                                    dismissSnackbar()
                                    activeOverlay = ActiveOverlay.ChatSettings
                                },
                                onToggleLocalMesh = { enabled ->
                                    if (enabled) onEnsureNotificationPermission()
                                    viewModel.setLocalMeshEnabled(context, enabled)
                                    showQuickSnackbar(if (enabled) "Nearby Wi-Fi & BT mesh active" else "Nearby mesh paused")
                                },
                                onScanNearby = {
                                    viewModel.scanNearbyPeers(context)
                                    showQuickSnackbar("Scanning Wi-Fi & Bluetooth peers...")
                                },
                                onRequestBluetoothPermission = ::requestBluetoothEnableOrPermissions,
                                onConnectPeer = { peer ->
                                    viewModel.sendFriendRequest(peer) { sent ->
                                        showQuickSnackbar(
                                            if (sent) "Friend request sent to ${peer.handle}"
                                            else "Request queued for ${peer.handle}"
                                        )
                                    }
                                },
                                onConnectByIp = { host, port ->
                                    viewModel.connectByManualIp(host, port) { result ->
                                        result.onSuccess { friend ->
                                            showQuickSnackbar("Connected with ${friend.handle}")
                                        }.onFailure { err ->
                                            showQuickSnackbar(err.message ?: "Connection failed")
                                        }
                                    }
                                },
                                onAcceptFriend = { peerId ->
                                    viewModel.acceptFriendRequest(peerId)
                                    showQuickSnackbar("Friend request accepted")
                                },
                                onDeclineFriend = { peerId ->
                                    viewModel.declineFriendRequest(peerId)
                                    showQuickSnackbar("Request declined")
                                },
                                onClearChat = { friend ->
                                    viewModel.clearChatHistory(friend.peerId) {
                                        showQuickSnackbar("Chat with ${friend.displayName} cleared")
                                    }
                                },
                                onRemoveFriend = { peerId ->
                                    viewModel.removeFriend(peerId)
                                    showQuickSnackbar("Friend removed")
                                },
                                onOpenChat = { friend ->
                                    openChatThreadWithLockCheck(friend.peerId)
                                },
                                onCreateGroup = { name, memberIds ->
                                    viewModel.createGroup(name, memberIds) { result ->
                                        result.onSuccess { created ->
                                            showQuickSnackbar("Group \"${created.name}\" created!")
                                            activeOverlay = ActiveOverlay.GroupChat(created.groupId)
                                        }.onFailure { err ->
                                            showQuickSnackbar(err.message ?: "Could not create group")
                                        }
                                    }
                                },
                                onOpenGroup = { group ->
                                    dismissSnackbar()
                                    activeOverlay = ActiveOverlay.GroupChat(group.groupId)
                                },
                                onSearchCloudDirectory = { query, cb ->
                                    viewModel.searchCloudDirectory(query, cb)
                                },
                                onConnectCloudUser = { cloudUser ->
                                    viewModel.sendFriendRequestToCloudUser(cloudUser) { delivered ->
                                        showQuickSnackbar(
                                            if (delivered) "Friend request sent to ${cloudUser.handle} via PC Cloud"
                                            else "Request queued for ${cloudUser.handle}"
                                        )
                                    }
                                }
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                userSettings = userSettings,
                                onEditProfilePhoto = { showPhotoPickerDialog = true },
                                onSaveProfile = { profile ->
                                    viewModel.updateProfile(profile)
                                    showQuickSnackbar("Profile saved")
                                },
                                onSelectThemeMode = { mode ->
                                    viewModel.setThemeMode(mode)
                                },
                                onUpdateDailySummary = { enabled, timeMinutes ->
                                    if (enabled) {
                                        onEnsureNotificationPermission()
                                    }
                                    viewModel.updateDailySummary(enabled, timeMinutes)
                                    val msg = if (enabled) {
                                        "Daily summary set for ${TaskScheduleEngine.formatTime(timeMinutes)}"
                                    } else {
                                        "Daily summary turned off"
                                    }
                                    showQuickSnackbar(msg)
                                },
                                onSendDailySummaryPreview = {
                                    onEnsureNotificationPermission()
                                    viewModel.sendDailySummaryPreview(context) { sent ->
                                        showQuickSnackbar(
                                            if (sent) "Preview summary sent"
                                            else "Please allow notifications first"
                                        )
                                    }
                                },
                                onCreateCustomTheme = { name, primary, secondary, tertiary, saveAsDefault ->
                                    val created = viewModel.createAndApplyCustomTheme(
                                        name = name,
                                        primaryArgb = primary,
                                        secondaryArgb = secondary,
                                        tertiaryArgb = tertiary,
                                        saveAsDefault = saveAsDefault
                                    )
                                    if (created) {
                                        val suffix = if (saveAsDefault) " & set as default" else ""
                                        showQuickSnackbar("Custom theme applied$suffix")
                                    } else {
                                        showQuickSnackbar("Max 4 custom themes reached")
                                    }
                                },
                                onSelectTheme = { themeId ->
                                    viewModel.selectTheme(themeId)
                                    showQuickSnackbar("Theme applied")
                                },
                                onSetDefaultTheme = { themeId ->
                                    viewModel.setDefaultTheme(themeId)
                                    showQuickSnackbar("Saved as default theme")
                                },
                                onDeleteUserTheme = { themeId ->
                                    viewModel.deleteUserTheme(themeId)
                                    showQuickSnackbar("Custom theme deleted")
                                },
                                onToggleAndroidChatSound = { enabled ->
                                    viewModel.updateChatNotificationSound(useAndroidSound = enabled)
                                    showQuickSnackbar(if (enabled) "Chats now use Android notification sound" else "Chats now use DayPulse Chat Pop")
                                },
                                onPickAndroidChatSound = { launchAndroidSoundPicker("CHAT") },
                                onPreviewChatSound = {
                                    NotificationSoundManager.previewSound(
                                        context,
                                        NotificationSoundManager.resolveChatSoundUri(context, userSettings.notificationSounds),
                                        isRingtone = false
                                    )
                                },
                                onToggleAndroidCallSound = { enabled ->
                                    viewModel.updateCallRingtoneSound(useAndroidSound = enabled)
                                    showQuickSnackbar(if (enabled) "Calls now use Android ringtone" else "Calls now use DayPulse Tone")
                                },
                                onPickAndroidCallSound = { launchAndroidSoundPicker("CALL") },
                                onPreviewCallSound = {
                                    NotificationSoundManager.previewSound(
                                        context,
                                        NotificationSoundManager.resolveCallRingtoneUri(context, userSettings.notificationSounds),
                                        isRingtone = true
                                    )
                                },
                                onToggleAndroidActivitySound = { enabled ->
                                    viewModel.updateActivityNotificationSound(useAndroidSound = enabled)
                                    showQuickSnackbar(if (enabled) "Activities now use Android notification sound" else "Activities now use DayPulse Calm Bell")
                                },
                                onPickAndroidActivitySound = { launchAndroidSoundPicker("ACTIVITY") },
                                onPreviewActivitySound = {
                                    NotificationSoundManager.previewSound(
                                        context,
                                        NotificationSoundManager.resolveActivitySoundUri(context, userSettings.notificationSounds),
                                        isRingtone = false
                                    )
                                },
                                onSetAppLockPin = { pin ->
                                    viewModel.updateAppLockPin(pin)
                                    showQuickSnackbar("Backup PIN saved")
                                },
                                onVerifyAppLockPin = { pin -> viewModel.verifyAppLockPin(pin) },
                                onSetAppLockEnabled = { enabled ->
                                    viewModel.setAppLockEnabled(enabled)
                                    showQuickSnackbar(if (enabled) "App Lock enabled" else "App Lock turned off")
                                },
                                onSetBiometricUnlockEnabled = { enabled ->
                                    viewModel.setBiometricUnlockEnabled(enabled)
                                    showQuickSnackbar(if (enabled) "Biometric unlock enabled" else "Biometric unlock turned off")
                                },
                                onSetAutoLockTimeoutSeconds = { sec ->
                                    viewModel.setAutoLockTimeoutSeconds(sec)
                                }
                            )
                        }
                    }
                }

                // Translucent backdrop when speed-dial FAB is expanded
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.30f))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { fabExpanded = false }
                    )
                }

                // Expandable Speed-Dial "+" Floating Action Button across all tabs
                ExpandableAddFabMenu(
                    expanded = fabExpanded,
                    onToggleExpanded = { fabExpanded = !fabExpanded },
                    onNewNoteClick = {
                        fabExpanded = false
                        dismissSnackbar()
                        activeOverlay = ActiveOverlay.NoteEditor(note = null, returnToList = false)
                    },
                    onNewTaskClick = {
                        fabExpanded = false
                        dismissSnackbar()
                        val targetDate = if (selectedTab == AppTab.CALENDAR) selectedDate else todayDate
                        activeOverlay = ActiveOverlay.AddTask(targetDate)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 18.dp, bottom = 96.dp)
                )
            }
        }

        // Main App Lock Overlay (covers app when locked; incoming calls still render above)
        if (appLockRequired) {
            LockUnlockOverlay(
                title = "DayPulse Locked",
                subtitle = "Unlock with Biometrics or your backup PIN",
                biometricEnabled = userSettings.appLock.biometricEnabled,
                allowCancel = false,
                onVerifyPin = { pin -> viewModel.verifyAppLockPin(pin) },
                onUnlocked = onAppUnlocked
            )
        } else if (pendingUnlockPeerId != null) {
            val targetPeerId = pendingUnlockPeerId!!
            val targetName = friends.firstOrNull { it.peerId == targetPeerId }?.displayName ?: "Locked Chat"
            LockUnlockOverlay(
                title = "Unlock $targetName",
                subtitle = "This conversation is locked with Biometrics & PIN",
                biometricEnabled = userSettings.appLock.biometricEnabled,
                allowCancel = true,
                onVerifyPin = { pin -> viewModel.verifyAppLockPin(pin) },
                onUnlocked = {
                    pendingUnlockPeerId = null
                    activeOverlay = ActiveOverlay.ChatThread(targetPeerId)
                },
                onCancel = { pendingUnlockPeerId = null }
            )
        }

        // Full-screen Incoming / Active E2EE Voice & Video Call Overlay (visible over any tab)
        if (activeCall.isVisible) {
            VoiceCallOverlay(
                callState = activeCall,
                onAccept = {
                    val missing = buildList {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            add(Manifest.permission.RECORD_AUDIO)
                        }
                        if (activeCall.isVideoCall &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                        ) {
                            add(Manifest.permission.CAMERA)
                        }
                    }
                    if (missing.isEmpty()) {
                        viewModel.acceptIncomingCall()
                    } else {
                        acceptCallPermissionsLauncher.launch(missing.toTypedArray())
                    }
                },
                onDecline = { viewModel.declineIncomingCall() },
                onEndCall = { viewModel.endActiveCall() },
                onToggleMute = { viewModel.toggleCallMute() },
                onToggleSpeaker = { viewModel.toggleCallSpeaker() },
                onToggleCamera = { viewModel.toggleCallCamera() },
                onFlipCamera = { viewModel.flipCallCamera() },
                onToggleScreenShare = {
                    if (activeCall.isScreenSharing) {
                        viewModel.stopCallScreenShare()
                        showQuickSnackbar("Screen sharing stopped")
                    } else {
                        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                        if (mpm != null) {
                            runCatching {
                                screenShareConsentLauncher.launch(mpm.createScreenCaptureIntent())
                            }.onFailure {
                                showQuickSnackbar("Screen sharing is unavailable on this device")
                            }
                        } else {
                            showQuickSnackbar("Screen sharing is unavailable on this device")
                        }
                    }
                },
                onAttachLocalPreview = { tv -> viewModel.attachLocalVideoPreview(tv) },
                onAttachRemoteSurface = { st -> viewModel.attachRemoteVideoSurface(st) }
            )
        }

        // Auto-dismiss in-app foreground popup banner after 4.5s
        LaunchedEffect(foregroundBannerPopup?.id) {
            val popupId = foregroundBannerPopup?.id ?: return@LaunchedEffect
            delay(4_500L)
            viewModel.dismissForegroundBanner(popupId)
        }

        // Compact floating in-app chat popup when on another tab or another chat thread
        val showTopBanner = foregroundBannerPopup != null &&
            !appLockRequired &&
            !activeCall.isVisible &&
            (selectedTab != AppTab.CHAT || activeOverlay !is ActiveOverlay.None)
        AnimatedVisibility(
            visible = showTopBanner,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            foregroundBannerPopup?.let { popup ->
                val accent = Color(popup.accentColorArgb)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.dismissForegroundBanner(popup.id)
                            when {
                                !popup.groupId.isNullOrBlank() -> {
                                    viewModel.selectTab(AppTab.CHAT)
                                    activeOverlay = ActiveOverlay.GroupChat(popup.groupId)
                                }
                                !popup.peerId.isNullOrBlank() -> {
                                    viewModel.selectTab(AppTab.CHAT)
                                    openChatThreadWithLockCheck(popup.peerId)
                                }
                            }
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(36.dp),
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.16f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = popup.senderName.take(2).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${popup.senderName} • ${popup.categoryBadge}",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = popup.previewText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissForegroundBanner(popup.id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss notification",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Always-mounted SnackbarHost so transitions never orphan or freeze toasts
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = if (activeOverlay is ActiveOverlay.None) 88.dp else 16.dp,
                    start = 16.dp,
                    end = 16.dp
                )
        )
    }

    if (showPhotoPickerDialog) {
        ProfilePhotoPickerDialog(
            hasExistingPhoto = !userSettings.profile.photoPath.isNullOrBlank(),
            onPickFromGallery = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = {
                runCatching {
                    val (file, uri) = ProfilePhotoStorage.createCameraCaptureFile(context)
                    pendingCameraFile = file
                    cameraLauncher.launch(uri)
                }.onFailure {
                    pendingCameraFile = null
                    showQuickSnackbar("Camera is not available on this device")
                }
            },
            onRemovePhoto = {
                ProfilePhotoStorage.deleteAvatarFile(userSettings.profile.photoPath)
                viewModel.updateProfilePhoto(null)
                showQuickSnackbar("Display photo removed")
            },
            onDismiss = { showPhotoPickerDialog = false }
        )
    }
}

@Composable
private fun ExpandableAddFabMenu(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onNewNoteClick: () -> Unit,
    onNewTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val iconRotation by animateFloatAsState(
        targetValue = if (expanded) 45f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "fab_plus_rotation"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + scaleIn(
                initialScale = 0.7f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ) + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + scaleOut(targetScale = 0.7f) + slideOutVertically(targetOffsetY = { it / 2 })
        ) {
            SpeedDialActionRow(
                label = "New Note",
                icon = Icons.Filled.Edit,
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                onClick = onNewNoteClick
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + scaleIn(
                initialScale = 0.7f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ) + slideInVertically(initialOffsetY = { it / 3 }),
            exit = fadeOut() + scaleOut(targetScale = 0.7f) + slideOutVertically(targetOffsetY = { it / 3 })
        ) {
            SpeedDialActionRow(
                label = "New Task",
                icon = Icons.Filled.AddTask,
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                onClick = onNewTaskClick
            )
        }

        FloatingActionButton(
            onClick = onToggleExpanded,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = if (expanded) "Close quick actions" else "Open quick actions",
                modifier = Modifier
                    .size(26.dp)
                    .rotate(iconRotation)
            )
        }
    }
}

@Composable
private fun SpeedDialActionRow(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            shape = CircleShape,
            containerColor = containerColor,
            contentColor = contentColor,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
