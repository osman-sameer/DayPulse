/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.ChatMessageEntity
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.local.GroupMessageEntity
import com.daypulse.app.data.local.LabelEntity
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.model.ActiveCallState
import com.daypulse.app.data.model.ActiveLiveLocationShare
import com.daypulse.app.data.model.FriendReminderPayload
import com.daypulse.app.data.model.NearbyPeer
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.SharedLocationPayload
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.data.model.ThemeMode
import com.daypulse.app.data.model.TripPlanPayload
import com.daypulse.app.data.model.UserProfile
import com.daypulse.app.data.model.UserSettings
import com.daypulse.app.data.repository.NoteRepository
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.CalendarDayIndicator
import com.daypulse.app.domain.TaskOccurrence
import com.daypulse.app.messaging.CloudDirectoryUser
import com.daypulse.app.messaging.DayPulseSticker
import com.daypulse.app.messaging.ForegroundChatPopup
import com.daypulse.app.messaging.LocalMessagingManager
import com.daypulse.app.messaging.MeshRuntimeStatus
import com.daypulse.app.messaging.NearbyMessagingService
import com.daypulse.app.messaging.StagedRichMedia
import com.daypulse.app.reminder.TaskReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

enum class AppTab(val index: Int, val label: String) {
    CHAT(4, "Chat"),
    CALENDAR(0, "Calendar"),
    TODAY(1, "Today"),
    SETTINGS(3, "Settings");

    companion object {
        fun fromIndex(index: Int): AppTab = entries.firstOrNull { it.index == index } ?: CHAT
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DayPulseViewModel(
    private val repository: TaskRepository,
    private val noteRepository: NoteRepository,
    private val userPreferences: UserPreferencesRepository,
    private val messagingManager: LocalMessagingManager
) : ViewModel() {

    val userSettings: StateFlow<UserSettings> = userPreferences.settings

    val notes: StateFlow<List<NoteEntity>> =
        noteRepository.observeAllNotes()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTasks: StateFlow<List<TaskEntity>> =
        repository.observeAllTasks()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val friends: StateFlow<List<FriendEntity>> =
        messagingManager.observeAllFriends()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val discoveredPeers: StateFlow<List<NearbyPeer>> =
        messagingManager.discoveredPeers
            .map { it.values.sortedByDescending { p -> p.discoveredAtEpochMs } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val meshStatus: StateFlow<MeshRuntimeStatus> = messagingManager.meshStatus

    val cloudOnlinePeerIds: StateFlow<Set<String>> = messagingManager.cloudOnlinePeerIds

    val transferProgress: StateFlow<Map<String, Float>> = messagingManager.transferProgress

    val activeCall: StateFlow<ActiveCallState> = messagingManager.activeCall

    val activeLiveShares: StateFlow<Map<String, ActiveLiveLocationShare>> = messagingManager.activeLiveShares

    val tilePopupsByPeer: StateFlow<Map<String, ForegroundChatPopup>> = messagingManager.tilePopupsByPeer

    val tilePopupsByGroup: StateFlow<Map<String, ForegroundChatPopup>> = messagingManager.tilePopupsByGroup

    val foregroundBannerPopup: StateFlow<ForegroundChatPopup?> = messagingManager.foregroundBannerPopup

    fun setAppInForeground(inForeground: Boolean) {
        messagingManager.setAppInForeground(inForeground)
    }

    fun dismissForegroundBanner(popupId: String? = null) {
        messagingManager.dismissForegroundBanner(popupId)
    }

    val unreadByPeer: StateFlow<Map<String, Int>> =
        messagingManager.observeUnreadCountsByPeer()
            .map { list -> list.associate { it.peerId to it.unreadCount } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val groups: StateFlow<List<ChatGroupEntity>> =
        messagingManager.observeAllGroups()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unreadByGroup: StateFlow<Map<String, Int>> =
        messagingManager.observeUnreadCountsByGroup()
            .map { list -> list.associate { it.groupId to it.unreadCount } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val totalChatBadgeCount: StateFlow<Int> =
        combine(
            messagingManager.observeTotalUnreadCount(),
            messagingManager.observePendingIncomingCount()
        ) { unread, pendingReq -> unread + pendingReq }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _selectedTab = MutableStateFlow(AppTab.CHAT)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _displayedMonth = MutableStateFlow(YearMonth.now())
    val displayedMonth: StateFlow<YearMonth> = _displayedMonth.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _todayDate = MutableStateFlow(LocalDate.now())
    val todayDate: StateFlow<LocalDate> = _todayDate.asStateFlow()

    private val _addTaskPrefillDate = MutableStateFlow(LocalDate.now())
    val addTaskPrefillDate: StateFlow<LocalDate> = _addTaskPrefillDate.asStateFlow()

    private val _pendingOpenAddTask = MutableStateFlow(false)
    val pendingOpenAddTask: StateFlow<Boolean> = _pendingOpenAddTask.asStateFlow()

    private val _pendingOpenChatPeerId = MutableStateFlow<String?>(null)
    val pendingOpenChatPeerId: StateFlow<String?> = _pendingOpenChatPeerId.asStateFlow()

    private val _pendingOpenGroupId = MutableStateFlow<String?>(null)
    val pendingOpenGroupId: StateFlow<String?> = _pendingOpenGroupId.asStateFlow()

    private val _selectedLabelFilter = MutableStateFlow<String?>(null)
    val selectedLabelFilter: StateFlow<String?> = _selectedLabelFilter.asStateFlow()

    private val _groupByLabel = MutableStateFlow(true)
    val groupByLabel: StateFlow<Boolean> = _groupByLabel.asStateFlow()

    val labels: StateFlow<List<LabelEntity>> =
        repository.observeAllLabels()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LabelEntity.DEFAULT_LABELS)

    val monthIndicators: StateFlow<Map<LocalDate, CalendarDayIndicator>> =
        _displayedMonth
            .flatMapLatest { month -> repository.observeMonthIndicators(month) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val selectedDateTasks: StateFlow<List<TaskOccurrence>> =
        _selectedDate
            .flatMapLatest { date -> repository.observeTasksForDate(date) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val todayTasks: StateFlow<List<TaskOccurrence>> =
        _todayDate
            .flatMapLatest { date -> repository.observeTasksForDate(date) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(tab: AppTab) {
        refreshTodayIfNeeded()
        _selectedTab.value = tab
    }

    fun openAddTaskForDate(date: LocalDate) {
        _addTaskPrefillDate.value = date
        _pendingOpenAddTask.value = true
    }

    fun consumePendingAddTask() {
        _pendingOpenAddTask.value = false
    }

    fun requestOpenChatWithPeer(peerId: String) {
        _selectedTab.value = AppTab.CHAT
        _pendingOpenChatPeerId.value = peerId
    }

    fun consumePendingOpenChatPeer() {
        _pendingOpenChatPeerId.value = null
    }

    fun requestOpenGroupChat(groupId: String) {
        _selectedTab.value = AppTab.CHAT
        _pendingOpenGroupId.value = groupId
    }

    fun consumePendingOpenGroup() {
        _pendingOpenGroupId.value = null
    }

    fun observeMessagesForPeer(peerId: String): Flow<List<ChatMessageEntity>> =
        messagingManager.observeMessagesForPeer(peerId)

    fun observeFriend(peerId: String): Flow<FriendEntity?> =
        messagingManager.observeFriend(peerId)

    fun observeGroup(groupId: String): Flow<ChatGroupEntity?> =
        messagingManager.observeGroup(groupId)

    fun observeMessagesForGroup(groupId: String): Flow<List<GroupMessageEntity>> =
        messagingManager.observeMessagesForGroup(groupId)

    fun setActiveChatPeer(peerId: String?) {
        messagingManager.activeChatPeerId = peerId
        if (peerId != null) {
            messagingManager.clearPeerPopupAndTray(peerId)
            viewModelScope.launch { messagingManager.markConversationRead(peerId) }
        }
    }

    fun setActiveGroup(groupId: String?) {
        messagingManager.activeGroupId = groupId
        if (groupId != null) {
            messagingManager.clearGroupPopupAndTray(groupId)
            viewModelScope.launch { messagingManager.markGroupRead(groupId) }
        }
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        val month = YearMonth.from(date)
        if (_displayedMonth.value != month) {
            _displayedMonth.value = month
        }
    }

    fun selectLabelFilter(label: String?) {
        _selectedLabelFilter.value = label
    }

    fun toggleGroupByLabel() {
        _groupByLabel.value = !_groupByLabel.value
    }

    fun previousMonth() {
        _displayedMonth.value = _displayedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        _displayedMonth.value = _displayedMonth.value.plusMonths(1)
    }

    fun jumpToToday() {
        val today = LocalDate.now()
        _todayDate.value = today
        _selectedDate.value = today
        _displayedMonth.value = YearMonth.from(today)
    }

    fun refreshTodayIfNeeded() {
        val now = LocalDate.now()
        if (_todayDate.value != now) {
            _todayDate.value = now
        }
    }

    fun addCustomLabel(name: String, colorIndex: Int) {
        viewModelScope.launch {
            repository.addCustomLabel(name, colorIndex)
        }
    }

    fun addTask(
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
        reminderTimesMinutes: List<Int>,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addTask(
                title = title,
                description = description,
                scheduledDate = scheduledDate,
                startTimeMinutes = startTimeMinutes,
                endTimeMinutes = endTimeMinutes,
                repeatType = repeatType,
                repeatDaysMask = repeatDaysMask,
                accentColorIndex = accentColorIndex,
                taskType = taskType,
                label = label,
                reminderTimesMinutes = reminderTimesMinutes
            )
            _selectedDate.value = scheduledDate
            _displayedMonth.value = YearMonth.from(scheduledDate)
            onSaved()
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch { repository.deleteTask(taskId) }
    }

    fun toggleSimpleTaskDone(taskId: Long, date: LocalDate) {
        viewModelScope.launch { repository.toggleSimpleTaskDone(taskId, date) }
    }

    fun startTask(taskId: Long, date: LocalDate) {
        viewModelScope.launch { repository.startTask(taskId, date) }
    }

    fun pauseTask(taskId: Long, date: LocalDate) {
        viewModelScope.launch { repository.pauseTask(taskId, date) }
    }

    fun resumeTask(taskId: Long, date: LocalDate) {
        viewModelScope.launch { repository.resumeTask(taskId, date) }
    }

    fun endTask(taskId: Long, date: LocalDate) {
        viewModelScope.launch { repository.endTask(taskId, date) }
    }

    fun logComplexTaskTime(
        taskId: Long,
        date: LocalDate,
        addProductiveMinutes: Int,
        addIdleMinutes: Int
    ) {
        viewModelScope.launch {
            repository.logComplexTaskTime(taskId, date, addProductiveMinutes, addIdleMinutes)
        }
    }

    fun updateProfile(profile: UserProfile) {
        userPreferences.updateProfile(profile)
    }

    fun updateProfilePhoto(photoPath: String?) {
        userPreferences.updateProfilePhoto(photoPath)
    }

    fun updateDailySummary(enabled: Boolean, timeMinutes: Int) {
        userPreferences.updateDailySummary(enabled, timeMinutes)
    }

    fun sendDailySummaryPreview(
        context: Context,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val todayTasks = repository.getTasksForDateSnapshot(LocalDate.now())
            val firstName = userPreferences.settings.value.profile.firstName
            val sent = TaskReminderScheduler.postDailySummaryNotificationNow(
                context = context,
                tasks = todayTasks,
                userFirstName = firstName
            )
            onResult(sent)
        }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        userPreferences.setThemeMode(themeMode)
    }

    fun createAndApplyCustomTheme(
        name: String,
        primaryArgb: Int,
        secondaryArgb: Int,
        tertiaryArgb: Int,
        saveAsDefault: Boolean
    ): Boolean = userPreferences.createAndApplyCustomTheme(
        name = name,
        primaryArgb = primaryArgb,
        secondaryArgb = secondaryArgb,
        tertiaryArgb = tertiaryArgb,
        saveAsDefault = saveAsDefault
    )

    fun selectTheme(themeId: String) {
        userPreferences.selectTheme(themeId)
    }

    fun setDefaultTheme(themeId: String) {
        userPreferences.setDefaultTheme(themeId)
    }

    fun deleteUserTheme(themeId: String) {
        userPreferences.deleteUserTheme(themeId)
    }

    fun saveNote(
        existingId: Long,
        title: String,
        contentText: String,
        spansJson: String,
        label: String,
        accentColorIndex: Int,
        isPinned: Boolean,
        createdAtEpochMs: Long? = null,
        onSaved: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val savedId = noteRepository.saveNote(
                existingId = existingId,
                title = title,
                contentText = contentText,
                spansJson = spansJson,
                label = label,
                accentColorIndex = accentColorIndex,
                isPinned = isPinned,
                createdAtEpochMs = createdAtEpochMs
            )
            onSaved(savedId)
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch { noteRepository.deleteNote(noteId) }
    }

    fun togglePinNote(noteId: Long, pinned: Boolean) {
        viewModelScope.launch { noteRepository.togglePin(noteId, pinned) }
    }

    // --- Local Account & P2P Messaging ---

    fun saveAccount(context: Context, displayName: String, handle: String) {
        userPreferences.saveAccount(displayName, handle)
        if (userPreferences.settings.value.account.localMeshEnabled) {
            NearbyMessagingService.start(context, forceRestart = true)
        }
    }

    fun signOutAccount(context: Context) {
        NearbyMessagingService.stop(context)
        userPreferences.signOutAccount()
    }

    fun setLocalMeshEnabled(context: Context, enabled: Boolean) {
        userPreferences.setLocalMeshEnabled(enabled)
        if (enabled && userPreferences.settings.value.account.isSignedIn) {
            NearbyMessagingService.start(context, forceRestart = false)
        } else {
            NearbyMessagingService.stop(context)
        }
    }

    fun selectChatWallpaperPreset(presetId: String) {
        userPreferences.selectChatWallpaperPreset(presetId)
    }

    fun setCustomChatWallpaper(imagePath: String) {
        userPreferences.setCustomChatWallpaper(imagePath)
    }

    fun clearCustomChatWallpaper() {
        userPreferences.clearCustomChatWallpaper()
    }

    fun updateChatNotificationSound(useAndroidSound: Boolean, uri: String? = userSettings.value.notificationSounds.chatSoundUri, title: String = userSettings.value.notificationSounds.chatSoundTitle) {
        userPreferences.updateChatNotificationSound(useAndroidSound, uri, title)
    }

    fun updateActivityNotificationSound(useAndroidSound: Boolean, uri: String? = userSettings.value.notificationSounds.activitySoundUri, title: String = userSettings.value.notificationSounds.activitySoundTitle) {
        userPreferences.updateActivityNotificationSound(useAndroidSound, uri, title)
    }

    fun updateCallRingtoneSound(useAndroidSound: Boolean, uri: String? = userSettings.value.notificationSounds.callSoundUri, title: String = userSettings.value.notificationSounds.callSoundTitle) {
        userPreferences.updateCallRingtoneSound(useAndroidSound, uri, title)
    }

    fun setVipWallpaperSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { messagingManager.setVipWallpaperSyncEnabled(enabled) }
    }

    fun updateVipChatWallpaperPreset(peerId: String, presetId: String, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.updateVipChatWallpaperPreset(peerId, presetId))
        }
    }

    fun updateVipChatWallpaperCustomPhoto(peerId: String, sourceUri: Uri, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.updateVipChatWallpaperCustomPhoto(peerId, sourceUri))
        }
    }

    fun scanNearbyPeers(context: Context) {
        if (userPreferences.settings.value.account.localMeshEnabled) {
            NearbyMessagingService.start(context, forceRestart = false)
        }
        messagingManager.scanNearbyNow()
    }

    fun onBluetoothPermissionsOrStateChanged(context: Context) {
        val account = userPreferences.settings.value.account
        if (account.isSignedIn && account.localMeshEnabled) {
            NearbyMessagingService.start(context, forceRestart = false)
            messagingManager.scanNearbyNow()
        } else {
            messagingManager.refreshMeshStatus()
        }
    }

    fun sendFriendRequest(peer: NearbyPeer, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val delivered = messagingManager.sendFriendRequest(peer)
            onResult(delivered)
        }
    }

    fun connectByManualIp(host: String, port: Int, onResult: (Result<FriendEntity>) -> Unit) {
        viewModelScope.launch {
            onResult(messagingManager.connectByManualIp(host, port))
        }
    }

    fun acceptFriendRequest(peerId: String) {
        viewModelScope.launch { messagingManager.acceptFriendRequest(peerId) }
    }

    fun declineFriendRequest(peerId: String) {
        viewModelScope.launch { messagingManager.declineFriendRequest(peerId) }
    }

    fun removeFriend(peerId: String) {
        viewModelScope.launch { messagingManager.removeFriend(peerId) }
    }

    fun clearChatHistory(peerId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            messagingManager.clearChatHistory(peerId)
            onDone()
        }
    }

    fun sendVipRequest(peerId: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val delivered = messagingManager.sendVipRequest(peerId)
            onResult(delivered)
        }
    }

    fun acceptVipRequest(peerId: String) {
        viewModelScope.launch { messagingManager.acceptVipRequest(peerId) }
    }

    fun declineVipRequest(peerId: String) {
        viewModelScope.launch { messagingManager.declineVipRequest(peerId) }
    }

    fun revokeVipStatus(peerId: String) {
        viewModelScope.launch { messagingManager.revokeVipStatus(peerId) }
    }

    fun sendTextMessage(peerId: String, text: String) {
        viewModelScope.launch { messagingManager.sendTextMessage(peerId, text) }
    }

    fun editTextMessage(peerId: String, messageId: String, newText: String, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.editTextMessage(peerId, messageId, newText))
        }
    }

    fun shareTaskWithFriend(peerId: String, task: TaskEntity) {
        viewModelScope.launch { messagingManager.shareTask(peerId, task) }
    }

    fun shareNoteWithFriend(peerId: String, note: NoteEntity) {
        viewModelScope.launch { messagingManager.shareNote(peerId, note) }
    }

    fun sendFriendReminder(peerId: String, payload: FriendReminderPayload) {
        viewModelScope.launch { messagingManager.sendFriendReminder(peerId, payload) }
    }

    fun shareLocationMarker(peerId: String, payload: SharedLocationPayload) {
        viewModelScope.launch { messagingManager.shareLocationMarker(peerId, payload) }
    }

    fun startLiveLocationSharing(
        targetId: String,
        isGroup: Boolean,
        label: String,
        durationMinutes: Int,
        initialLat: Double,
        initialLng: Double,
        onStatus: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            onStatus(
                messagingManager.startLiveLocationSharing(
                    targetId = targetId,
                    isGroup = isGroup,
                    label = label,
                    durationMinutes = durationMinutes,
                    initialLat = initialLat,
                    initialLng = initialLng
                )
            )
        }
    }

    fun stopLiveLocationSharing(targetId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            messagingManager.stopLiveLocationSharing(targetId, sendStopSignal = true)
            onDone()
        }
    }

    fun sendMediaAttachment(peerId: String, uri: Uri, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val status = messagingManager.sendMediaAttachment(peerId, uri)
            onDone(status)
        }
    }

    fun sendStagedRichMedia(peerId: String, staged: StagedRichMedia, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendStagedRichMedia(peerId, staged))
        }
    }

    fun sendBuiltInSticker(peerId: String, sticker: DayPulseSticker, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendBuiltInSticker(peerId, sticker))
        }
    }

    fun sendVoiceNote(peerId: String, rawAudioFile: File, durationMs: Long, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            val status = messagingManager.sendVoiceNote(peerId, rawAudioFile, durationMs)
            onDone(status)
        }
    }

    fun startVoiceCall(peerId: String, onStatus: (String) -> Unit = {}) {
        viewModelScope.launch {
            onStatus(messagingManager.startVoiceCall(peerId, isVideo = false))
        }
    }

    fun startVideoCall(peerId: String, onStatus: (String) -> Unit = {}) {
        viewModelScope.launch {
            onStatus(messagingManager.startVoiceCall(peerId, isVideo = true))
        }
    }

    fun acceptIncomingCall() {
        viewModelScope.launch { messagingManager.acceptIncomingCall() }
    }

    fun declineIncomingCall() {
        viewModelScope.launch { messagingManager.declineIncomingCall() }
    }

    fun endActiveCall() {
        viewModelScope.launch { messagingManager.endActiveCall() }
    }

    fun toggleCallMute() {
        messagingManager.toggleCallMute()
    }

    fun toggleCallSpeaker() {
        messagingManager.toggleCallSpeaker()
    }

    fun toggleCallCamera() {
        messagingManager.toggleCallCamera()
    }

    fun flipCallCamera() {
        messagingManager.flipCallCamera()
    }

    fun startCallScreenShare(resultCode: Int, resultData: Intent) {
        messagingManager.startScreenShare(resultCode, resultData)
    }

    fun stopCallScreenShare() {
        messagingManager.stopScreenShare()
    }

    fun attachLocalVideoPreview(textureView: TextureView?) {
        messagingManager.attachLocalVideoPreview(textureView)
    }

    fun attachRemoteVideoSurface(surfaceTexture: SurfaceTexture?) {
        messagingManager.attachRemoteVideoSurface(surfaceTexture)
    }

    fun computeSafetyCode(peerPublicKeyBase64: String): String =
        messagingManager.computeSafetyCode(peerPublicKeyBase64)

    fun exchangeKeyWithFriend(peerId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.exchangeKeyWithFriend(peerId))
        }
    }

    fun importSharedTask(message: ChatMessageEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.importSharedTask(message)) }
    }

    fun importSharedNote(message: ChatMessageEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.importSharedNote(message)) }
    }

    fun acceptFriendReminder(message: ChatMessageEntity, friendName: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.acceptFriendReminder(message, friendName)) }
    }

    fun declineMessageAction(messageId: String) {
        viewModelScope.launch { messagingManager.declineMessageAction(messageId) }
    }

    // --- Group Chat Actions ---

    fun createGroup(name: String, memberPeerIds: List<String>, onResult: (Result<ChatGroupEntity>) -> Unit) {
        viewModelScope.launch {
            onResult(messagingManager.createGroup(name, memberPeerIds))
        }
    }

    fun renameGroup(groupId: String, newName: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch { onDone(messagingManager.renameGroup(groupId, newName)) }
    }

    fun addMembersToGroup(groupId: String, newPeerIds: List<String>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch { onDone(messagingManager.addMembersToGroup(groupId, newPeerIds)) }
    }

    fun clearGroupChat(groupId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            messagingManager.clearGroupChat(groupId)
            onDone()
        }
    }

    fun leaveGroup(groupId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            messagingManager.leaveGroup(groupId)
            onDone()
        }
    }

    fun sendGroupTextMessage(groupId: String, text: String) {
        viewModelScope.launch { messagingManager.sendGroupTextMessage(groupId, text) }
    }

    fun editGroupTextMessage(groupId: String, messageId: String, newText: String, onDone: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.editGroupTextMessage(groupId, messageId, newText))
        }
    }

    fun shareTaskToGroup(groupId: String, task: TaskEntity) {
        viewModelScope.launch { messagingManager.shareTaskToGroup(groupId, task) }
    }

    fun shareNoteToGroup(groupId: String, note: NoteEntity) {
        viewModelScope.launch { messagingManager.shareNoteToGroup(groupId, note) }
    }

    fun sendGroupReminder(groupId: String, payload: FriendReminderPayload) {
        viewModelScope.launch { messagingManager.sendGroupReminder(groupId, payload) }
    }

    fun shareGroupLocationMarker(groupId: String, payload: SharedLocationPayload) {
        viewModelScope.launch { messagingManager.shareGroupLocationMarker(groupId, payload) }
    }

    fun updateGroupTripPlan(groupId: String, updatedPlan: TripPlanPayload, shareCardToChat: Boolean = false) {
        viewModelScope.launch {
            messagingManager.updateGroupTripPlan(groupId, updatedPlan, shareCardToChat)
        }
    }

    fun sendGroupMediaAttachment(groupId: String, uri: Uri, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendGroupMediaAttachment(groupId, uri))
        }
    }

    fun sendGroupStagedRichMedia(groupId: String, staged: StagedRichMedia, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendGroupStagedRichMedia(groupId, staged))
        }
    }

    fun sendGroupBuiltInSticker(groupId: String, sticker: DayPulseSticker, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendGroupBuiltInSticker(groupId, sticker))
        }
    }

    fun sendGroupVoiceNote(groupId: String, rawAudioFile: File, durationMs: Long, onDone: (String) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendGroupVoiceNote(groupId, rawAudioFile, durationMs))
        }
    }

    fun importGroupSharedTask(message: GroupMessageEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.importGroupSharedTask(message)) }
    }

    fun importGroupSharedNote(message: GroupMessageEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.importGroupSharedNote(message)) }
    }

    fun acceptGroupReminder(message: GroupMessageEntity, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(messagingManager.acceptGroupReminder(message)) }
    }

    fun declineGroupMessageAction(messageId: String) {
        viewModelScope.launch { messagingManager.declineGroupMessageAction(messageId) }
    }

    // --- Personal Cloud Server (Self-Hosted PC Relay) ---

    fun testCloudRelayConnection(serverUrl: String, passcode: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onResult(messagingManager.testCloudRelayConnection(serverUrl, passcode))
        }
    }

    fun saveCloudRelayConfig(enabled: Boolean, serverUrl: String, passcode: String, backupServerUrl: String = "") {
        messagingManager.updateCloudRelayConfig(enabled, serverUrl, passcode, backupServerUrl)
    }

    fun searchCloudDirectory(query: String, onResult: (Result<List<CloudDirectoryUser>>) -> Unit) {
        viewModelScope.launch {
            onResult(messagingManager.searchCloudDirectory(query))
        }
    }

    fun sendFriendRequestToCloudUser(user: CloudDirectoryUser, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            onDone(messagingManager.sendFriendRequestToCloudUser(user))
        }
    }

    // --- App Lock & Individual Chat Lock ---

    fun updateAppLockPin(newPin: String): Boolean = userPreferences.updateAppLockPin(newPin)

    fun verifyAppLockPin(candidatePin: String): Boolean = userPreferences.verifyAppLockPin(candidatePin)

    fun setAppLockEnabled(enabled: Boolean) {
        userPreferences.setAppLockEnabled(enabled)
    }

    fun setBiometricUnlockEnabled(enabled: Boolean) {
        userPreferences.setBiometricUnlockEnabled(enabled)
    }

    fun setAutoLockTimeoutSeconds(seconds: Int) {
        userPreferences.setAutoLockTimeoutSeconds(seconds)
    }

    fun setChatLocked(peerId: String, locked: Boolean) {
        userPreferences.setChatLocked(peerId, locked)
    }

    fun setShareLastSeen(enabled: Boolean) {
        messagingManager.updateShareLastSeen(enabled)
    }

    fun setReadReceiptsEnabled(enabled: Boolean) {
        messagingManager.updateReadReceiptsEnabled(enabled)
    }

    fun refreshFriendsPresence() {
        viewModelScope.launch { messagingManager.refreshFriendsPresence() }
    }

    fun seedSampleTasks() {
        viewModelScope.launch { repository.seedSampleTasks(LocalDate.now()) }
    }

    class Factory(
        private val repository: TaskRepository,
        private val noteRepository: NoteRepository,
        private val userPreferences: UserPreferencesRepository,
        private val messagingManager: LocalMessagingManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DayPulseViewModel(repository, noteRepository, userPreferences, messagingManager) as T
        }
    }
}
