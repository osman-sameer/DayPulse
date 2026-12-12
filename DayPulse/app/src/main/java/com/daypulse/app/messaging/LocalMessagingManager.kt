/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.SurfaceTexture
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.view.TextureView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daypulse.app.MainActivity
import com.daypulse.app.R
import com.daypulse.app.data.local.ChatGroupDao
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.local.ChatWallpaperStorage
import com.daypulse.app.data.local.ChatMessageDao
import com.daypulse.app.data.local.ChatMessageEntity
import com.daypulse.app.data.local.FriendDao
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.local.GroupMessageDao
import com.daypulse.app.data.local.GroupMessageEntity
import com.daypulse.app.data.local.NoteEntity
import com.daypulse.app.data.local.TaskEntity
import com.daypulse.app.data.local.TripMediaStorage
import com.daypulse.app.data.model.ActiveCallState
import com.daypulse.app.data.model.ActiveLiveLocationShare
import com.daypulse.app.data.model.CallPhase
import com.daypulse.app.data.model.CallSignalPayload
import com.daypulse.app.data.model.ChatEditPayload
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.FriendReminderPayload
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.GroupMember
import com.daypulse.app.data.model.GroupMessageInnerPayload
import com.daypulse.app.data.model.GroupMetaPayload
import com.daypulse.app.data.model.LiveLocationUpdatePayload
import com.daypulse.app.data.model.MeshEnvelope
import com.daypulse.app.data.model.MeshEnvelopeType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.MeshTransportType
import com.daypulse.app.data.model.MessageActionState
import com.daypulse.app.data.model.MessageDirection
import com.daypulse.app.data.model.NearbyPeer
import com.daypulse.app.data.model.SharedLocationPayload
import com.daypulse.app.data.model.SharedNotePayload
import com.daypulse.app.data.model.SharedTaskPayload
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.data.model.TripPlanPayload
import com.daypulse.app.data.model.VipStatus
import com.daypulse.app.data.model.VipWallpaperSyncPayload
import com.daypulse.app.data.repository.NoteRepository
import com.daypulse.app.data.repository.TaskRepository
import com.daypulse.app.data.repository.UserPreferencesRepository
import com.daypulse.app.domain.TaskScheduleEngine
import com.daypulse.app.reminder.NotificationSoundManager
import com.daypulse.app.reminder.TaskReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ForegroundChatPopup(
    val id: String = UUID.randomUUID().toString(),
    val peerId: String? = null,
    val groupId: String? = null,
    val senderName: String,
    val categoryBadge: String,
    val previewText: String,
    val accentColorArgb: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

data class MeshRuntimeStatus(
    val wifiActive: Boolean = false,
    val wifiConnected: Boolean = false,
    val wifiEndpoint: String = "",
    val bluetoothActive: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val bluetoothAdvertising: Boolean = false,
    val bluetoothPermissionGranted: Boolean = false,
    val cloudEnabled: Boolean = false,
    val cloudConnected: Boolean = false,
    val cloudUsingBackup: Boolean = false,
    val cloudStatusNote: String = "",
    val isScanning: Boolean = false
) {
    val bluetoothOnlyMode: Boolean
        get() = !wifiConnected && !cloudConnected && bluetoothActive && bluetoothEnabled
}

class LocalMessagingManager(
    private val appContext: Context,
    private val appScope: CoroutineScope,
    private val friendDao: FriendDao,
    private val chatMessageDao: ChatMessageDao,
    private val chatGroupDao: ChatGroupDao,
    private val groupMessageDao: GroupMessageDao,
    private val taskRepository: TaskRepository,
    private val noteRepository: NoteRepository,
    private val userPreferences: UserPreferencesRepository
) {

    private val _discoveredPeers = MutableStateFlow<Map<String, NearbyPeer>>(emptyMap())
    val discoveredPeers: StateFlow<Map<String, NearbyPeer>> = _discoveredPeers.asStateFlow()

    private val _meshStatus = MutableStateFlow(MeshRuntimeStatus())
    val meshStatus: StateFlow<MeshRuntimeStatus> = _meshStatus.asStateFlow()

    private val _transferProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val transferProgress: StateFlow<Map<String, Float>> = _transferProgress.asStateFlow()

    private val _activeCall = MutableStateFlow(ActiveCallState())
    val activeCall: StateFlow<ActiveCallState> = _activeCall.asStateFlow()

    private val _activeLiveShares = MutableStateFlow<Map<String, ActiveLiveLocationShare>>(emptyMap())
    val activeLiveShares: StateFlow<Map<String, ActiveLiveLocationShare>> = _activeLiveShares.asStateFlow()

    private val liveShareJobs = ConcurrentHashMap<String, Job>()
    private val liveShareStopCallbacks = ConcurrentHashMap<String, () -> Unit>()

    private val voiceCallEngine = LocalVoiceCallEngine(appContext, appScope)
    private val videoCallEngine: LocalVideoCallEngine = LocalVideoCallEngine(
        context = appContext,
        scope = appScope,
        onRemoteVideoMetaChanged = { meta ->
            val cur = _activeCall.value
            if (cur.isVideoCall && cur.phase != CallPhase.IDLE) {
                _activeCall.value = cur.copy(
                    remoteCameraActive = meta.active,
                    remoteScreenSharing = meta.isScreenShare,
                    remoteVideoWidth = meta.width,
                    remoteVideoHeight = meta.height,
                    remoteVideoRotation = meta.rotationDegrees,
                    remoteVideoMirrored = meta.mirrored
                )
            }
        },
        onScreenShareStoppedBySystem = {
            ScreenShareService.stop(appContext)
            val cur = _activeCall.value
            if (cur.phase != CallPhase.IDLE) {
                _activeCall.value = cur.copy(
                    isScreenSharing = false,
                    isCameraEnabled = videoCallEngine.isCameraEnabled,
                    statusNote = "Connected"
                )
            }
        }
    )
    private var callTimeoutJob: Job? = null
    private var pendingIncomingHost: String? = null
    private var pendingIncomingUdpPort: Int = 0
    private var pendingIncomingTransport: String = "WIFI"
    private var pendingIncomingBtAddress: String? = null
    private var pendingIncomingPeerPubKey: String = ""
    private var pendingIncomingIsVideo: Boolean = false
    private var pendingIncomingVideoPort: Int = 0

    @Volatile
    var activeChatPeerId: String? = null

    @Volatile
    var activeGroupId: String? = null

    @Volatile
    var isAppInForeground: Boolean = false
        private set

    private val _tilePopupsByPeer = MutableStateFlow<Map<String, ForegroundChatPopup>>(emptyMap())
    val tilePopupsByPeer: StateFlow<Map<String, ForegroundChatPopup>> = _tilePopupsByPeer.asStateFlow()

    private val _tilePopupsByGroup = MutableStateFlow<Map<String, ForegroundChatPopup>>(emptyMap())
    val tilePopupsByGroup: StateFlow<Map<String, ForegroundChatPopup>> = _tilePopupsByGroup.asStateFlow()

    private val _foregroundBannerPopup = MutableStateFlow<ForegroundChatPopup?>(null)
    val foregroundBannerPopup: StateFlow<ForegroundChatPopup?> = _foregroundBannerPopup.asStateFlow()

    fun setAppInForeground(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            DayPulseNotificationHelper.cancelAllChatNotifications(appContext)
        }
    }

    fun dismissForegroundBanner(popupId: String? = null) {
        val current = _foregroundBannerPopup.value ?: return
        if (popupId == null || current.id == popupId) {
            _foregroundBannerPopup.value = null
        }
    }

    fun clearPeerPopupAndTray(peerId: String) {
        DayPulseNotificationHelper.cancelPeerNotification(appContext, peerId)
        if (_tilePopupsByPeer.value.containsKey(peerId)) {
            _tilePopupsByPeer.value = _tilePopupsByPeer.value - peerId
        }
        if (_foregroundBannerPopup.value?.peerId == peerId) {
            _foregroundBannerPopup.value = null
        }
    }

    fun clearGroupPopupAndTray(groupId: String) {
        DayPulseNotificationHelper.cancelGroupNotification(appContext, groupId)
        if (_tilePopupsByGroup.value.containsKey(groupId)) {
            _tilePopupsByGroup.value = _tilePopupsByGroup.value - groupId
        }
        if (_foregroundBannerPopup.value?.groupId == groupId) {
            _foregroundBannerPopup.value = null
        }
    }

    @Volatile
    private var scanningActive: Boolean = false

    private val _cloudOnlinePeerIds = MutableStateFlow<Set<String>>(emptySet())
    val cloudOnlinePeerIds: StateFlow<Set<String>> = _cloudOnlinePeerIds.asStateFlow()

    private val cloudRelayTransport: CloudRelayTransport = CloudRelayTransport(
        context = appContext,
        scope = appScope,
        onEnvelopeReceived = { envelope -> handleIncomingEnvelope(envelope, null, null, viaCloudRelay = true) },
        onMediaReceived = { envelope, savedFile -> handleIncomingMediaEnvelope(envelope, savedFile, null, null, viaCloudRelay = true) },
        onStatusChanged = {
            refreshStatus()
            if (cloudRelayTransport.isConnected) {
                appScope.launch(Dispatchers.IO) { refreshFriendsPresence() }
            }
        }
    )

    private val wifiTransport = WifiLanMeshTransport(
        context = appContext,
        scope = appScope,
        onPeerDiscovered = { peer -> handleDiscoveredPeer(peer) },
        onPeerLost = { peerId -> handleLostPeer(peerId) },
        onEnvelopeReceived = { envelope, host -> handleIncomingEnvelope(envelope, host, null) },
        onMediaReceived = { envelope, savedFile, host -> handleIncomingMediaEnvelope(envelope, savedFile, host, null) },
        isCloudConnectedProvider = { cloudRelayTransport.isConnected }
    )

    private val bluetoothTransport = BluetoothMeshTransport(
        context = appContext,
        scope = appScope,
        onPeerDiscovered = { peer -> handleDiscoveredPeer(peer) },
        onEnvelopeReceived = { envelope, btAddr -> handleIncomingEnvelope(envelope, null, btAddr, viaCloudRelay = false) },
        onMediaReceived = { envelope, savedFile, btAddr -> handleIncomingMediaEnvelope(envelope, savedFile, null, btAddr, viaCloudRelay = false) },
        onBleTagSpotted = { peerTag, freshBtAddr -> handleBleTagSpotted(peerTag, freshBtAddr) },
        onStatusChanged = { refreshStatus() }
    )

    init {
        voiceCallEngine.onAudioRouteChanged = { routeLabel, speakerOn ->
            val cur = _activeCall.value
            if (cur.phase != CallPhase.IDLE) {
                _activeCall.value = cur.copy(
                    audioRouteLabel = routeLabel,
                    isSpeakerOn = speakerOn
                )
            }
        }
    }

    fun observeAllFriends(): Flow<List<FriendEntity>> = friendDao.observeAllFriends()

    fun observeFriend(peerId: String): Flow<FriendEntity?> = friendDao.observeFriend(peerId)

    fun observeMessagesForPeer(peerId: String): Flow<List<ChatMessageEntity>> =
        chatMessageDao.observeMessagesForPeer(peerId).map { list ->
            list.map(::decryptMessageFromStorage)
        }

    fun getMyPublicKeyBase64(): String = userPreferences.getOrCreateIdentityKeys().publicKeyBase64

    fun computeSafetyCode(peerPublicKeyBase64: String): String =
        MeshCryptoEngine.computeSafetyCode(getMyPublicKeyBase64(), peerPublicKeyBase64)

    suspend fun exchangeKeyWithFriend(peerId: String): Boolean {
        val hello = buildEnvelope(
            type = MeshEnvelopeType.HELLO,
            targetPeerId = peerId,
            bodyText = wifiTransport.getLocalWifiIpAddress().orEmpty()
        )
        val reply = deliverToFriend(peerId, hello) ?: return false
        if (reply.senderPublicKey.isNotBlank()) {
            friendDao.updatePeerPublicKey(peerId, reply.senderPublicKey)
            return true
        }
        return false
    }

    fun observeTotalUnreadCount(): Flow<Int> = combine(
        chatMessageDao.observeTotalUnreadCount(),
        groupMessageDao.observeTotalUnreadCount()
    ) { directUnread, groupUnread -> directUnread + groupUnread }

    fun observePendingIncomingCount(): Flow<Int> = friendDao.observePendingIncomingCount()

    fun observeUnreadCountsByPeer() = chatMessageDao.observeUnreadCountsByPeer()

    fun observeAllGroups(): Flow<List<ChatGroupEntity>> = chatGroupDao.observeAllGroups()

    fun observeGroup(groupId: String): Flow<ChatGroupEntity?> = chatGroupDao.observeGroup(groupId)

    fun observeMessagesForGroup(groupId: String): Flow<List<GroupMessageEntity>> =
        groupMessageDao.observeMessagesForGroup(groupId).map { list ->
            list.map(::decryptGroupMessageFromStorage)
        }

    fun observeUnreadCountsByGroup() = groupMessageDao.observeUnreadCountsByGroup()

    suspend fun markGroupRead(groupId: String) {
        clearGroupPopupAndTray(groupId)
        groupMessageDao.markGroupRead(groupId)
        if (!userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) return
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return
        val group = chatGroupDao.getGroup(groupId) ?: return
        val now = System.currentTimeMillis()
        val peerIds = group.members.map { it.peerId }.filter { it != account.userId }
        if (peerIds.isEmpty()) return
        appScope.launch(Dispatchers.IO) {
            peerIds.forEach { pid ->
                sendLightweightReceipt(
                    peerId = pid,
                    type = MeshEnvelopeType.READ_RECEIPT,
                    messageId = "",
                    bodyText = now.toString(),
                    payloadJson = groupId
                )
            }
        }
    }

    suspend fun refreshFriendsPresence() {
        val settings = userPreferences.settings.value
        val account = settings.account
        if (!account.isSignedIn || !cloudRelayTransport.isConfigured) return
        val accepted = friendDao.getAllFriends().filter { it.status == FriendStatus.ACCEPTED }
        if (accepted.isEmpty()) {
            _cloudOnlinePeerIds.value = emptySet()
            return
        }
        val presenceMap = cloudRelayTransport.fetchPresence(
            requesterUserId = account.userId,
            peerIds = accepted.map { it.peerId }
        )
        if (presenceMap.isEmpty()) return
        val onlineSet = mutableSetOf<String>()
        presenceMap.forEach { (pid, pres) ->
            if (pres.online) onlineSet.add(pid)
            val existing = accepted.firstOrNull { it.peerId == pid }
            val resolvedSeen = when {
                !pres.shareLastSeen || !settings.chatPrivacy.shareLastSeen -> existing?.lastSeenEpochMs ?: 0L
                pres.lastSeenMs > 0L -> maxOf(pres.lastSeenMs, existing?.lastSeenEpochMs ?: 0L)
                else -> existing?.lastSeenEpochMs ?: 0L
            }
            friendDao.updatePeerPresence(
                peerId = pid,
                seenAt = resolvedSeen,
                shareLastSeen = pres.shareLastSeen
            )
        }
        _cloudOnlinePeerIds.value = onlineSet
    }

    fun updateShareLastSeen(enabled: Boolean) {
        userPreferences.setShareLastSeen(enabled)
        cloudRelayTransport.updateShareLastSeen(enabled)
        appScope.launch(Dispatchers.IO) {
            val accepted = friendDao.getAllFriends().filter { it.status == FriendStatus.ACCEPTED }
            accepted.forEach { friend ->
                sendLightweightReceipt(
                    peerId = friend.peerId,
                    type = MeshEnvelopeType.PRIVACY_PREF,
                    messageId = "priv_${System.currentTimeMillis()}",
                    bodyText = if (enabled) "1" else "0",
                    payloadJson = ""
                )
            }
            if (enabled) {
                refreshFriendsPresence()
            }
        }
    }

    fun updateReadReceiptsEnabled(enabled: Boolean) {
        userPreferences.setReadReceiptsEnabled(enabled)
    }

    private suspend fun sendLightweightReceipt(
        peerId: String,
        type: MeshEnvelopeType,
        messageId: String,
        bodyText: String,
        payloadJson: String
    ) {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn || peerId.isBlank() || peerId == account.userId) return
        val env = buildEnvelope(
            type = type,
            messageId = messageId.ifBlank { UUID.randomUUID().toString() },
            targetPeerId = peerId,
            bodyText = bodyText,
            payloadJson = payloadJson
        )
        runCatching {
            deliverToFriend(peerId, env)
        }
    }

    // --- Zero-Server E2EE P2P Group Chat ---

    suspend fun createGroup(name: String, memberPeerIds: List<String>): Result<ChatGroupEntity> {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return Result.failure(IllegalStateException("Sign in to create a group"))
        val cleanName = name.trim()
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Enter a group name"))

        val selectedFriends = memberPeerIds.distinct()
            .mapNotNull { friendDao.getFriend(it) }
            .filter { it.status == FriendStatus.ACCEPTED }
        if (selectedFriends.size < 2) {
            return Result.failure(IllegalArgumentException("Select at least 2 friends for a group chat"))
        }

        val myPubKey = getMyPublicKeyBase64()
        val myMember = GroupMember(
            peerId = account.userId,
            handle = account.handle,
            displayName = account.effectiveDisplayName,
            publicKeyBase64 = myPubKey
        )
        val allMembers = listOf(myMember) + selectedFriends.map { f ->
            GroupMember(
                peerId = f.peerId,
                handle = f.handle,
                displayName = f.displayName,
                publicKeyBase64 = f.publicKeyBase64
            )
        }

        val groupId = "grp_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val group = ChatGroupEntity(
            groupId = groupId,
            name = cleanName,
            creatorId = account.userId,
            membersJson = MeshProtocol.encodeGroupMembers(allMembers),
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        chatGroupDao.upsertGroup(group)

        val metaPayload = GroupMetaPayload(
            groupId = groupId,
            name = cleanName,
            creatorId = account.userId,
            members = allMembers,
            action = "CREATE"
        )
        val env = buildEnvelope(
            type = MeshEnvelopeType.GROUP_META,
            targetPeerId = groupId,
            payloadJson = MeshProtocol.encodeGroupMeta(metaPayload)
        )
        fanOutEnvelopeToMembers(
            memberIds = selectedFriends.map { it.peerId },
            envelopeFactory = { env }
        )
        return Result.success(group)
    }

    suspend fun renameGroup(groupId: String, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isBlank()) return false
        val group = chatGroupDao.getGroup(groupId) ?: return false
        val account = userPreferences.settings.value.account
        chatGroupDao.updateGroupName(groupId, clean)

        val meta = GroupMetaPayload(
            groupId = groupId,
            name = clean,
            creatorId = group.creatorId,
            members = group.members,
            action = "RENAME"
        )
        val env = buildEnvelope(
            type = MeshEnvelopeType.GROUP_META,
            targetPeerId = groupId,
            payloadJson = MeshProtocol.encodeGroupMeta(meta)
        )
        val others = group.members.map { it.peerId }.filter { it != account.userId }
        fanOutEnvelopeToMembers(others) { env }
        return true
    }

    suspend fun addMembersToGroup(groupId: String, newPeerIds: List<String>): Int {
        val group = chatGroupDao.getGroup(groupId) ?: return 0
        val account = userPreferences.settings.value.account
        val existingIds = group.members.map { it.peerId }.toSet()
        val addedFriends = newPeerIds.distinct()
            .filter { it !in existingIds }
            .mapNotNull { friendDao.getFriend(it) }
            .filter { it.status == FriendStatus.ACCEPTED }
        if (addedFriends.isEmpty()) return 0

        val updatedMembers = group.members + addedFriends.map { f ->
            GroupMember(
                peerId = f.peerId,
                handle = f.handle,
                displayName = f.displayName,
                publicKeyBase64 = f.publicKeyBase64
            )
        }
        chatGroupDao.updateGroupMembers(groupId, MeshProtocol.encodeGroupMembers(updatedMembers))

        val meta = GroupMetaPayload(
            groupId = groupId,
            name = group.name,
            creatorId = group.creatorId,
            members = updatedMembers,
            action = "ADD_MEMBERS"
        )
        val env = buildEnvelope(
            type = MeshEnvelopeType.GROUP_META,
            targetPeerId = groupId,
            payloadJson = MeshProtocol.encodeGroupMeta(meta)
        )
        val others = updatedMembers.map { it.peerId }.filter { it != account.userId }
        fanOutEnvelopeToMembers(others) { env }
        return addedFriends.size
    }

    suspend fun clearGroupChat(groupId: String) {
        deleteLocalGroupMediaFiles(groupId)
        groupMessageDao.deleteMessagesForGroup(groupId)
        ChatMediaStorage.clearDecryptedViewCache(appContext)
    }

    suspend fun leaveGroup(groupId: String) {
        val group = chatGroupDao.getGroup(groupId)
        val account = userPreferences.settings.value.account
        if (group != null && account.isSignedIn) {
            val remaining = group.members.filterNot { it.peerId == account.userId }
            val meta = GroupMetaPayload(
                groupId = groupId,
                name = group.name,
                creatorId = group.creatorId,
                members = remaining,
                action = "LEAVE"
            )
            val env = buildEnvelope(
                type = MeshEnvelopeType.GROUP_META,
                targetPeerId = groupId,
                payloadJson = MeshProtocol.encodeGroupMeta(meta)
            )
            fanOutEnvelopeToMembers(remaining.map { it.peerId }) { env }
        }
        deleteLocalGroupMediaFiles(groupId)
        chatGroupDao.deleteGroup(groupId)
        ChatMediaStorage.clearDecryptedViewCache(appContext)
    }

    suspend fun sendGroupTextMessage(groupId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (GifAndStickerHelper.isStandaloneGifOrStickerUrl(clean)) {
            val downloaded = GifAndStickerHelper.downloadGifFromUrl(appContext, clean)
            if (downloaded != null) {
                sendGroupStagedRichMedia(groupId, downloaded)
                return
            }
        }
        queueAndFanOutGroupMessage(
            groupId = groupId,
            type = ChatMessageType.TEXT,
            bodyText = clean,
            payloadJson = ""
        )
    }

    suspend fun editGroupTextMessage(groupId: String, messageId: String, newText: String): Result<Unit> {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return Result.failure(IllegalStateException("Not signed in"))
        val clean = newText.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty"))

        val stored = groupMessageDao.getMessageById(messageId)?.let(::decryptGroupMessageFromStorage)
            ?: return Result.failure(IllegalStateException("Message not found"))
        if (stored.groupId != groupId || !MeshProtocol.canEditMessage(stored.direction, stored.messageType, stored.createdAtEpochMs)) {
            return Result.failure(IllegalStateException("Edit window (5 min) expired"))
        }
        if (stored.bodyText == clean) return Result.success(Unit)

        val editedAt = System.currentTimeMillis()
        groupMessageDao.updateEditedBody(
            messageId = messageId,
            bodyText = ChatAtRestCrypto.encryptField(clean),
            editedAtEpochMs = editedAt
        )

        val group = chatGroupDao.getGroup(groupId) ?: return Result.success(Unit)
        val members = MeshProtocol.decodeGroupMembers(group.membersJson)
            .filter { it.peerId != account.userId }
        val editPayloadJson = MeshProtocol.encodeChatEdit(
            ChatEditPayload(
                targetMessageId = messageId,
                newBodyText = clean,
                editedAtEpochMs = editedAt,
                groupId = groupId
            )
        )
        val editMsgId = "gedit_${messageId}_${editedAt}"

        appScope.launch(Dispatchers.IO) {
            for (member in members) {
                val friend = friendDao.getFriend(member.peerId)
                val peerPubKey = friend?.publicKeyBase64?.ifBlank { member.publicKeyBase64 } ?: member.publicKeyBase64
                val sharedKey = deriveSharedKeyForPeer(member.peerId, peerPubKey)
                val aad = "gedit|$messageId|${account.userId}"
                val (wireBody, wirePayload, isEnc) = if (sharedKey != null) {
                    val enc = MeshCryptoEngine.encryptText(editPayloadJson, sharedKey, aad)
                    Triple(enc, "", true)
                } else {
                    Triple("", editPayloadJson, false)
                }
                val env = buildEnvelope(
                    type = MeshEnvelopeType.GROUP_MESSAGE_EDIT,
                    messageId = editMsgId,
                    targetPeerId = member.peerId,
                    bodyText = wireBody,
                    payloadJson = wirePayload,
                    isEncrypted = isEnc
                )
                deliverToFriend(member.peerId, env)
            }
        }
        return Result.success(Unit)
    }

    suspend fun shareTaskToGroup(groupId: String, task: TaskEntity) {
        val payload = SharedTaskPayload.fromEntity(task)
        queueAndFanOutGroupMessage(
            groupId = groupId,
            type = ChatMessageType.SHARED_TASK,
            bodyText = "Shared task: ${task.title}",
            payloadJson = MeshProtocol.encodeSharedTask(payload)
        )
    }

    suspend fun shareNoteToGroup(groupId: String, note: NoteEntity) {
        val payload = SharedNotePayload.fromEntity(note)
        queueAndFanOutGroupMessage(
            groupId = groupId,
            type = ChatMessageType.SHARED_NOTE,
            bodyText = "Shared note: ${note.title}",
            payloadJson = MeshProtocol.encodeSharedNote(payload)
        )
    }

    suspend fun sendGroupReminder(groupId: String, payload: FriendReminderPayload) {
        queueAndFanOutGroupMessage(
            groupId = groupId,
            type = ChatMessageType.FRIEND_REMINDER,
            bodyText = "Reminder: ${payload.title} (${MeshProtocol.summarizeReminder(payload)})",
            payloadJson = MeshProtocol.encodeFriendReminder(payload)
        )
    }

    suspend fun shareGroupLocationMarker(groupId: String, payload: SharedLocationPayload) {
        val label = payload.label.ifBlank { "Location Marker" }
        queueAndFanOutGroupMessage(
            groupId = groupId,
            type = ChatMessageType.SHARED_LOCATION,
            bodyText = "📍 $label (${MeshProtocol.formatCoordinates(payload.latitude, payload.longitude)})",
            payloadJson = MeshProtocol.encodeSharedLocation(payload.copy(isLive = false))
        )
    }

    suspend fun updateGroupTripPlan(
        groupId: String,
        updatedPlan: TripPlanPayload,
        shareCardToChat: Boolean = false
    ) {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return
        val group = chatGroupDao.getGroup(groupId) ?: return
        val now = System.currentTimeMillis()
        val stampedLocal = TripMediaStorage.materializePlanMedia(
            appContext,
            updatedPlan.copy(
                groupId = groupId,
                updatedAtEpochMs = now,
                updatedByName = account.effectiveDisplayName
            )
        )
        val localPlanJson = MeshProtocol.encodeTripPlan(stampedLocal)
        chatGroupDao.updateGroupTripPlan(groupId, localPlanJson, now)

        val wirePlanJson = MeshProtocol.encodeTripPlan(TripMediaStorage.preparePlanForWire(stampedLocal))
        val members = MeshProtocol.decodeGroupMembers(group.membersJson)
            .filter { it.peerId != account.userId }
        val syncMsgId = "trip_${groupId.take(8)}_$now"
        appScope.launch(Dispatchers.IO) {
            for (member in members) {
                val friend = friendDao.getFriend(member.peerId)
                val peerPubKey = friend?.publicKeyBase64?.ifBlank { member.publicKeyBase64 } ?: member.publicKeyBase64
                val sharedKey = deriveSharedKeyForPeer(member.peerId, peerPubKey)
                val aad = "trip|$groupId|${account.userId}"
                val (wireBody, wirePayload, isEnc) = if (sharedKey != null) {
                    Triple(MeshCryptoEngine.encryptText(wirePlanJson, sharedKey, aad), "", true)
                } else {
                    Triple("", wirePlanJson, false)
                }
                val env = buildEnvelope(
                    type = MeshEnvelopeType.GROUP_TRIP_UPDATE,
                    messageId = syncMsgId,
                    targetPeerId = member.peerId,
                    bodyText = wireBody,
                    payloadJson = wirePayload,
                    isEncrypted = isEnc
                )
                deliverToFriend(member.peerId, env)
            }
        }

        if (shareCardToChat) {
            val stopCount = stampedLocal.stops.size
            val notesCount = stampedLocal.stops.sumOf { it.notes.size + if (it.note.isNotBlank()) 1 else 0 }
            val mediaCount = stampedLocal.stops.sumOf { it.media.size }
            val linksCount = stampedLocal.stops.sumOf { it.links.size }
            val extras = buildList {
                if (stopCount >= 2) add(MeshProtocol.formatDistance(MeshProtocol.totalTripDistanceKm(stampedLocal.stops)))
                if (mediaCount > 0) add("$mediaCount photo${if (mediaCount == 1) "" else "s"}")
                if (notesCount > 0) add("$notesCount note${if (notesCount == 1) "" else "s"}")
                if (linksCount > 0) add("$linksCount link${if (linksCount == 1) "" else "s"}")
            }.joinToString(" • ")
            val suffix = if (extras.isNotBlank()) " • $extras" else ""
            queueAndFanOutGroupMessage(
                groupId = groupId,
                type = ChatMessageType.SHARED_TRIP,
                bodyText = "🗺️ ${stampedLocal.tripTitle} ($stopCount stop${if (stopCount == 1) "" else "s"}$suffix)",
                payloadJson = wirePlanJson
            )
        }
    }

    suspend fun sendGroupMediaAttachment(groupId: String, sourceUri: Uri): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return "Sign in to send attachments"
        val group = chatGroupDao.getGroup(groupId) ?: return "Group not found"
        val recipientIds = group.members.map { it.peerId }.filter { it != account.userId }
        if (recipientIds.isEmpty()) return "No other members in this group"

        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.copyUriToChatMedia(appContext, sourceUri, msgId)
        } ?: return "Could not read file (max 150 MB)"

        val bodyLabel = when (prepared.messageType) {
            ChatMessageType.SHARED_IMAGE -> when {
                prepared.payload.isSticker -> "Sticker: ${prepared.payload.fileName}"
                prepared.payload.isGif -> "GIF: ${prepared.payload.fileName}"
                else -> "Photo: ${prepared.payload.fileName}"
            }
            ChatMessageType.SHARED_VIDEO -> "Video: ${prepared.payload.fileName}"
            ChatMessageType.SHARED_VOICE_NOTE -> "Voice Note (${MeshProtocol.formatDuration(prepared.payload.durationMs)})"
            else -> "File: ${prepared.payload.fileName}"
        }
        return saveAndFanOutGroupMedia(
            group = group,
            recipientIds = recipientIds,
            msgId = msgId,
            messageType = prepared.messageType,
            bodyLabel = bodyLabel,
            mediaPayload = prepared.payload,
            storedAtRestFile = prepared.file
        )
    }

    suspend fun sendGroupStagedRichMedia(groupId: String, staged: StagedRichMedia): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) {
            runCatching { staged.file.delete() }
            return "Sign in to send GIFs or stickers"
        }
        val group = chatGroupDao.getGroup(groupId) ?: run {
            runCatching { staged.file.delete() }
            return "Group not found"
        }
        val recipientIds = group.members.map { it.peerId }.filter { it != account.userId }
        if (recipientIds.isEmpty()) {
            runCatching { staged.file.delete() }
            return "No other members in this group"
        }
        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.sealLocalPlainFileToChatMedia(
                context = appContext,
                plainTempFile = staged.file,
                messageId = msgId,
                originalFileName = staged.fileName,
                mimeType = staged.mimeType,
                isSticker = staged.isSticker
            )
        } ?: return "Could not prepare GIF or sticker"

        val bodyLabel = when {
            prepared.payload.isSticker -> "Sticker"
            prepared.payload.isGif -> "GIF: ${prepared.payload.fileName}"
            else -> "Photo: ${prepared.payload.fileName}"
        }
        return saveAndFanOutGroupMedia(
            group = group,
            recipientIds = recipientIds,
            msgId = msgId,
            messageType = ChatMessageType.SHARED_IMAGE,
            bodyLabel = bodyLabel,
            mediaPayload = prepared.payload,
            storedAtRestFile = prepared.file
        )
    }

    suspend fun sendGroupBuiltInSticker(groupId: String, sticker: DayPulseSticker): String {
        val staged = withContext(Dispatchers.IO) {
            GifAndStickerHelper.renderBuiltInStickerFile(appContext, sticker)
        } ?: return "Could not render sticker"
        return sendGroupStagedRichMedia(groupId, staged)
    }

    suspend fun sendGroupVoiceNote(groupId: String, rawAudioFile: File, durationMs: Long): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) {
            runCatching { rawAudioFile.delete() }
            return "Sign in to send voice notes"
        }
        val group = chatGroupDao.getGroup(groupId) ?: run {
            runCatching { rawAudioFile.delete() }
            return "Group not found"
        }
        val recipientIds = group.members.map { it.peerId }.filter { it != account.userId }
        if (recipientIds.isEmpty()) {
            runCatching { rawAudioFile.delete() }
            return "No other members in this group"
        }

        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.sealRecordedVoiceNote(appContext, rawAudioFile, msgId, durationMs)
        } ?: return "Could not save voice note"

        val durLabel = MeshProtocol.formatDuration(prepared.payload.durationMs)
        return saveAndFanOutGroupMedia(
            group = group,
            recipientIds = recipientIds,
            msgId = msgId,
            messageType = ChatMessageType.SHARED_VOICE_NOTE,
            bodyLabel = "Voice Note ($durLabel)",
            mediaPayload = prepared.payload,
            storedAtRestFile = prepared.file
        )
    }

    private suspend fun saveAndFanOutGroupMedia(
        group: ChatGroupEntity,
        recipientIds: List<String>,
        msgId: String,
        messageType: ChatMessageType,
        bodyLabel: String,
        mediaPayload: com.daypulse.app.data.model.SharedMediaPayload,
        storedAtRestFile: File
    ): String {
        val account = userPreferences.settings.value.account
        val now = System.currentTimeMillis()
        val entity = GroupMessageEntity(
            id = msgId,
            groupId = group.groupId,
            senderId = account.userId,
            senderName = account.effectiveDisplayName,
            senderHandle = account.handle,
            direction = MessageDirection.OUTGOING,
            messageType = messageType,
            bodyText = bodyLabel,
            payloadJson = MeshProtocol.encodeSharedMedia(mediaPayload),
            pendingRecipientIdsCsv = recipientIds.joinToString(","),
            deliveryStatus = DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = now
        )
        groupMessageDao.upsertMessage(encryptGroupMessageForStorage(entity))
        chatGroupDao.touchGroup(group.groupId, now)

        val memberPubKeys = group.members.associate { it.peerId to it.publicKeyBase64 }
        val wireMetaJson = MeshProtocol.encodeSharedMedia(mediaPayload.copy(localPath = "", thumbnailPath = ""))
        updateTransferProgress(msgId, 0.05f)
        val deliveredTo = mutableSetOf<String>()
        try {
            val results = coroutineScope {
                recipientIds.map { targetPeerId ->
                    async(Dispatchers.IO) {
                        val reply = deliverMediaToFriend(
                            peerId = targetPeerId,
                            messageId = msgId,
                            chatType = messageType,
                            bodyLabel = bodyLabel,
                            realWireMetaJson = wireMetaJson,
                            storedAtRestFile = storedAtRestFile,
                            envelopeType = MeshEnvelopeType.GROUP_MEDIA_TRANSFER,
                            overrideTargetId = group.groupId,
                            fallbackPeerPublicKey = memberPubKeys[targetPeerId].orEmpty()
                        ) { p ->
                            updateTransferProgress(msgId, p)
                        }
                        if (reply != null) targetPeerId else null
                    }
                }.awaitAll()
            }
            deliveredTo.addAll(results.filterNotNull())
        } finally {
            clearTransferProgress(msgId)
        }

        val remaining = recipientIds.filterNot { it in deliveredTo }
        val status = when {
            remaining.isEmpty() -> DeliveryStatus.DELIVERED
            deliveredTo.isNotEmpty() -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING
        }
        groupMessageDao.updateDeliveryProgress(msgId, remaining.joinToString(","), status)

        return when (status) {
            DeliveryStatus.DELIVERED -> "Sent to all ${recipientIds.size} members"
            DeliveryStatus.SENT -> "Sent to ${deliveredTo.size}/${recipientIds.size} • Queued for offline members"
            else -> "Queued • Will auto-send when group members reconnect"
        }
    }

    private suspend fun queueAndFanOutGroupMessage(
        groupId: String,
        type: ChatMessageType,
        bodyText: String,
        payloadJson: String
    ) {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return
        val group = chatGroupDao.getGroup(groupId) ?: return
        val recipientIds = group.members.map { it.peerId }.filter { it != account.userId }
        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val entity = GroupMessageEntity(
            id = msgId,
            groupId = groupId,
            senderId = account.userId,
            senderName = account.effectiveDisplayName,
            senderHandle = account.handle,
            direction = MessageDirection.OUTGOING,
            messageType = type,
            bodyText = bodyText,
            payloadJson = payloadJson,
            pendingRecipientIdsCsv = recipientIds.joinToString(","),
            deliveryStatus = if (recipientIds.isEmpty()) DeliveryStatus.DELIVERED else DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = now
        )
        groupMessageDao.upsertMessage(encryptGroupMessageForStorage(entity))
        chatGroupDao.touchGroup(groupId, now)

        if (recipientIds.isEmpty()) return
        val memberPubKeys = group.members.associate { it.peerId to it.publicKeyBase64 }
        val deliveredTo = coroutineScope {
            recipientIds.map { targetPeerId ->
                async(Dispatchers.IO) {
                    val env = buildEncryptedGroupMessageEnvelope(
                        targetPeerId = targetPeerId,
                        fallbackPeerPubKey = memberPubKeys[targetPeerId].orEmpty(),
                        messageId = msgId,
                        group = group,
                        type = type,
                        bodyText = bodyText,
                        payloadJson = payloadJson
                    )
                    val reply = deliverToFriend(targetPeerId, env)
                    if (reply != null) targetPeerId else null
                }
            }.awaitAll()
        }.filterNotNull().toSet()

        val remaining = recipientIds.filterNot { it in deliveredTo }
        val finalStatus = when {
            remaining.isEmpty() -> DeliveryStatus.DELIVERED
            deliveredTo.isNotEmpty() -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING
        }
        groupMessageDao.updateDeliveryProgress(msgId, remaining.joinToString(","), finalStatus)
    }

    private suspend fun buildEncryptedGroupMessageEnvelope(
        targetPeerId: String,
        fallbackPeerPubKey: String,
        messageId: String,
        group: ChatGroupEntity,
        type: ChatMessageType,
        bodyText: String,
        payloadJson: String
    ): MeshEnvelope {
        val account = userPreferences.settings.value.account
        val friend = friendDao.getFriend(targetPeerId)
        val peerPubKey = friend?.publicKeyBase64?.takeIf { it.isNotBlank() } ?: fallbackPeerPubKey
        val sharedKey = deriveSharedKeyForPeer(targetPeerId, peerPubKey)
        val innerJson = MeshProtocol.encodeGroupMessageInner(
            GroupMessageInnerPayload(
                groupId = group.groupId,
                groupName = group.name,
                bodyText = bodyText,
                payloadJson = payloadJson,
                membersJson = group.membersJson
            )
        )
        return if (sharedKey != null) {
            val aad = "$messageId|${account.userId}"
            val cipher = MeshCryptoEngine.encryptText(innerJson, sharedKey, aad)
            buildEnvelope(
                type = MeshEnvelopeType.GROUP_MESSAGE,
                messageId = messageId,
                targetPeerId = group.groupId,
                chatType = type,
                bodyText = cipher,
                payloadJson = "",
                isEncrypted = true
            )
        } else {
            buildEnvelope(
                type = MeshEnvelopeType.GROUP_MESSAGE,
                messageId = messageId,
                targetPeerId = group.groupId,
                chatType = type,
                bodyText = innerJson,
                payloadJson = "",
                isEncrypted = false
            )
        }
    }

    private suspend fun fanOutEnvelopeToMembers(
        memberIds: List<String>,
        envelopeFactory: suspend (String) -> MeshEnvelope
    ) {
        if (memberIds.isEmpty()) return
        coroutineScope {
            memberIds.map { peerId ->
                async(Dispatchers.IO) {
                    deliverToFriend(peerId, envelopeFactory(peerId))
                }
            }.awaitAll()
        }
    }

    suspend fun importGroupSharedTask(message: GroupMessageEntity): Boolean {
        if (!importTaskFromPayloadJson(message.payloadJson)) return false
        groupMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    suspend fun importGroupSharedNote(message: GroupMessageEntity): Boolean {
        val payload = MeshProtocol.decodeSharedNote(message.payloadJson) ?: return false
        noteRepository.saveNote(
            title = payload.title,
            contentText = payload.contentText,
            spansJson = payload.spansJson,
            label = payload.label,
            accentColorIndex = payload.accentColorIndex,
            isPinned = false
        )
        groupMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    suspend fun acceptGroupReminder(message: GroupMessageEntity): Boolean {
        if (!scheduleFriendReminderFromPayloadJson(message.payloadJson, message.senderName)) return false
        groupMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    suspend fun declineGroupMessageAction(messageId: String) {
        groupMessageDao.updateActionState(messageId, MessageActionState.DECLINED)
    }

    private suspend fun deleteLocalGroupMediaFiles(groupId: String) {
        val messages = groupMessageDao.getMessagesForGroupSnapshot(groupId).map(::decryptGroupMessageFromStorage)
        messages.forEach { msg ->
            val isMedia = msg.messageType == ChatMessageType.SHARED_IMAGE ||
                msg.messageType == ChatMessageType.SHARED_VIDEO ||
                msg.messageType == ChatMessageType.SHARED_FILE ||
                msg.messageType == ChatMessageType.SHARED_VOICE_NOTE
            if (isMedia && msg.payloadJson.isNotBlank()) {
                val meta = MeshProtocol.decodeSharedMedia(msg.payloadJson)
                if (meta != null) {
                    if (meta.localPath.isNotBlank()) runCatching { File(meta.localPath).delete() }
                    if (meta.thumbnailPath.isNotBlank()) runCatching { File(meta.thumbnailPath).delete() }
                }
            }
        }
    }

    private fun encryptGroupMessageForStorage(entity: GroupMessageEntity): GroupMessageEntity = entity.copy(
        bodyText = ChatAtRestCrypto.encryptField(entity.bodyText),
        payloadJson = if (entity.payloadJson.isNotEmpty()) {
            ChatAtRestCrypto.encryptField(entity.payloadJson)
        } else {
            ""
        }
    )

    private fun decryptGroupMessageFromStorage(entity: GroupMessageEntity): GroupMessageEntity = entity.copy(
        bodyText = ChatAtRestCrypto.decryptField(entity.bodyText),
        payloadJson = if (entity.payloadJson.isNotEmpty()) {
            ChatAtRestCrypto.decryptField(entity.payloadJson)
        } else {
            ""
        }
    )

    fun ensureMessageNotificationChannel() {
        NotificationSoundManager.ensureChannels(
            context = appContext,
            sounds = userPreferences.settings.value.notificationSounds
        )
    }

    fun startMesh(forceRestart: Boolean = false) {
        ensureMessageNotificationChannel()
        val account = userPreferences.settings.value.account
        val cloudCfg = userPreferences.settings.value.cloudRelay
        if (!account.isSignedIn) {
            stopMesh()
            return
        }
        if (account.localMeshEnabled) {
            wifiTransport.start(account, forceRestart = forceRestart)
            if (forceRestart) {
                bluetoothTransport.stop()
            }
            bluetoothTransport.start(
                account = account,
                wifiPortProvider = { wifiTransport.listeningPort },
                wifiIpProvider = { wifiTransport.getLocalWifiIpAddress() }
            )
            appScope.launch(Dispatchers.IO) {
                bluetoothTransport.probeBondedDevices(
                    account = account,
                    localWifiPort = wifiTransport.listeningPort,
                    localWifiIp = wifiTransport.getLocalWifiIpAddress()
                )
                refreshStatus()
            }
        } else {
            wifiTransport.stop()
            bluetoothTransport.stop()
        }
        val shareLastSeen = userPreferences.settings.value.chatPrivacy.shareLastSeen
        if (cloudCfg.isConfigured) {
            if (forceRestart) {
                cloudRelayTransport.restart(account, getMyPublicKeyBase64(), cloudCfg, shareLastSeen)
            } else {
                cloudRelayTransport.start(account, getMyPublicKeyBase64(), cloudCfg, shareLastSeen)
            }
        } else {
            cloudRelayTransport.stop()
        }
        refreshStatus()
    }

    fun restartMesh() {
        startMesh(forceRestart = true)
    }

    fun stopMesh() {
        scanningActive = false
        resetCallImmediately()
        wifiTransport.stop()
        bluetoothTransport.stop()
        cloudRelayTransport.stop()
        _discoveredPeers.value = emptyMap()
        refreshStatus()
    }

    suspend fun testCloudRelayConnection(serverUrl: String, passcode: String): Result<String> =
        cloudRelayTransport.testConnection(serverUrl, passcode)

    fun updateCloudRelayConfig(
        enabled: Boolean,
        serverUrl: String,
        passcode: String,
        backupServerUrl: String = userPreferences.settings.value.cloudRelay.backupServerUrl
    ) {
        userPreferences.updateCloudRelayConfig(enabled, serverUrl, passcode, backupServerUrl)
        val settings = userPreferences.settings.value
        if (settings.account.isSignedIn && settings.cloudRelay.isConfigured) {
            cloudRelayTransport.restart(
                settings.account,
                getMyPublicKeyBase64(),
                settings.cloudRelay,
                settings.chatPrivacy.shareLastSeen
            )
        } else {
            cloudRelayTransport.stop()
        }
        refreshStatus()
    }

    suspend fun searchCloudDirectory(query: String): Result<List<CloudDirectoryUser>> {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return Result.failure(IllegalStateException("Sign in first"))
        return cloudRelayTransport.searchDirectory(query, account.userId)
    }

    suspend fun sendFriendRequestToCloudUser(user: CloudDirectoryUser): Boolean {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn || user.userId == account.userId) return false
        val existing = friendDao.getFriend(user.userId)
        if (existing == null || existing.status != FriendStatus.ACCEPTED) {
            friendDao.upsertFriend(
                FriendEntity(
                    peerId = user.userId,
                    handle = user.handle.ifBlank { "@peer" },
                    displayName = user.displayName.ifBlank { user.handle.removePrefix("@") },
                    status = FriendStatus.PENDING_OUTGOING,
                    publicKeyBase64 = user.publicKeyBase64,
                    lastTransport = MeshTransportType.CLOUD_RELAY.name
                )
            )
        } else if (user.publicKeyBase64.isNotBlank()) {
            friendDao.updatePeerPublicKey(user.userId, user.publicKeyBase64)
        }
        val req = buildEnvelope(
            type = MeshEnvelopeType.FRIEND_REQUEST,
            targetPeerId = user.userId
        )
        val reply = deliverToFriend(user.userId, req)
        if (reply?.envelopeType == MeshEnvelopeType.FRIEND_ACCEPT) {
            friendDao.updateFriendStatus(user.userId, FriendStatus.ACCEPTED)
        }
        return reply != null
    }

    fun scanNearbyNow() {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return
        wifiTransport.start(account, forceRestart = false)
        bluetoothTransport.start(
            account = account,
            wifiPortProvider = { wifiTransport.listeningPort },
            wifiIpProvider = { wifiTransport.getLocalWifiIpAddress() }
        )
        scanningActive = true
        refreshStatus()

        appScope.launch(Dispatchers.IO) {
            try {
                coroutineScope {
                    val wifiConnected = wifiTransport.isWifiConnected()
                    val wifiScanJob = async {
                        if (wifiConnected) {
                            wifiTransport.scanNow(account)
                        }
                    }
                    val btScanJob = async {
                        bluetoothTransport.scanNow(
                            account = account,
                            localWifiPort = wifiTransport.listeningPort,
                            localWifiIp = wifiTransport.getLocalWifiIpAddress()
                        )
                    }
                    val friendsPingJob = async {
                        val friends = friendDao.getAllFriends()
                        friends.map { friend ->
                            async {
                                val host = friend.lastHost
                                val port = friend.lastPort
                                val btAddr = friend.bluetoothAddress
                                val hello = buildEnvelope(
                                    type = MeshEnvelopeType.HELLO,
                                    targetPeerId = friend.peerId,
                                    bodyText = wifiTransport.getLocalWifiIpAddress().orEmpty()
                                )
                                var reached = false
                                if (wifiConnected && !host.isNullOrBlank() && port != null && port > 0) {
                                    val reply = withTimeoutOrNull(3_500L) {
                                        wifiTransport.sendEnvelope(host, port, hello)
                                    }
                                    if (reply != null && reply.senderId == friend.peerId) {
                                        reached = true
                                        if (reply.senderPublicKey.isNotBlank()) {
                                            friendDao.updatePeerPublicKey(friend.peerId, reply.senderPublicKey)
                                        }
                                        handleDiscoveredPeer(
                                            NearbyPeer(
                                                peerId = friend.peerId,
                                                handle = reply.senderHandle.ifBlank { friend.handle },
                                                displayName = reply.senderName.ifBlank { friend.displayName },
                                                transport = MeshTransportType.WIFI,
                                                host = host,
                                                port = port,
                                                bluetoothAddress = btAddr
                                            )
                                        )
                                    }
                                }
                                if (!reached && bluetoothTransport.isBluetoothEnabled()) {
                                    val reply = withTimeoutOrNull(7_000L) {
                                        bluetoothTransport.sendEnvelopeToPeer(
                                            peerId = friend.peerId,
                                            fallbackBtAddress = btAddr,
                                            envelope = hello
                                        )
                                    }
                                    if (reply != null && reply.senderId == friend.peerId) {
                                        if (reply.senderPublicKey.isNotBlank()) {
                                            friendDao.updatePeerPublicKey(friend.peerId, reply.senderPublicKey)
                                        }
                                        handleDiscoveredPeer(
                                            NearbyPeer(
                                                peerId = friend.peerId,
                                                handle = reply.senderHandle.ifBlank { friend.handle },
                                                displayName = reply.senderName.ifBlank { friend.displayName },
                                                transport = MeshTransportType.BLUETOOTH,
                                                host = if (wifiConnected) parseValidIpv4(reply.bodyText) ?: host else null,
                                                port = if (wifiConnected) reply.senderPort.takeIf { it > 0 } ?: port else null,
                                                bluetoothAddress = btAddr
                                            )
                                        )
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                    wifiScanJob.await()
                    btScanJob.await()
                    friendsPingJob.await()
                }
            } finally {
                scanningActive = false
                refreshStatus()
            }
        }
    }

    fun refreshMeshStatus() {
        refreshStatus()
    }

    fun hasBluetoothPermissions(): Boolean = bluetoothTransport.hasBluetoothPermissions()

    suspend fun sendFriendRequest(peer: NearbyPeer): Boolean {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return false

        val existing = friendDao.getFriend(peer.peerId)
        val status = if (existing?.status == FriendStatus.ACCEPTED) FriendStatus.ACCEPTED else FriendStatus.PENDING_OUTGOING
        friendDao.upsertFriend(
            FriendEntity(
                peerId = peer.peerId,
                handle = peer.handle,
                displayName = peer.displayName,
                status = status,
                vipStatus = existing?.vipStatus ?: VipStatus.NONE,
                publicKeyBase64 = existing?.publicKeyBase64.orEmpty(),
                lastTransport = peer.transport.name,
                lastHost = peer.host ?: existing?.lastHost,
                lastPort = peer.port ?: existing?.lastPort,
                bluetoothAddress = peer.bluetoothAddress ?: existing?.bluetoothAddress,
                lastSeenEpochMs = System.currentTimeMillis()
            )
        )

        val envelope = buildEnvelope(
            type = MeshEnvelopeType.FRIEND_REQUEST,
            targetPeerId = peer.peerId
        )
        val reply = deliverToEndpoint(
            peerId = peer.peerId,
            host = peer.host,
            port = peer.port,
            btAddress = peer.bluetoothAddress,
            envelope = envelope
        )
        if (reply != null && reply.senderPublicKey.isNotBlank()) {
            friendDao.updatePeerPublicKey(peer.peerId, reply.senderPublicKey)
        }
        return reply != null
    }

    suspend fun connectByManualIp(host: String, port: Int): Result<FriendEntity> {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return Result.failure(IllegalStateException("Create an account first"))

        val envelope = buildEnvelope(type = MeshEnvelopeType.FRIEND_REQUEST)
        val reply = wifiTransport.sendEnvelope(host.trim(), port, envelope)
            ?: return Result.failure(IllegalStateException("Could not reach DayPulse at $host:$port"))

        if (reply.senderId.isBlank() || reply.senderId == account.userId) {
            return Result.failure(IllegalStateException("Invalid peer response"))
        }

        val existing = friendDao.getFriend(reply.senderId)
        val friend = FriendEntity(
            peerId = reply.senderId,
            handle = reply.senderHandle.ifBlank { "@peer" },
            displayName = reply.senderName.ifBlank { reply.senderHandle.removePrefix("@") },
            status = if (reply.envelopeType == MeshEnvelopeType.FRIEND_ACCEPT || existing?.status == FriendStatus.ACCEPTED) {
                FriendStatus.ACCEPTED
            } else {
                FriendStatus.PENDING_OUTGOING
            },
            vipStatus = existing?.vipStatus ?: VipStatus.NONE,
            publicKeyBase64 = reply.senderPublicKey.ifBlank { existing?.publicKeyBase64.orEmpty() },
            lastTransport = MeshTransportType.WIFI.name,
            lastHost = host.trim(),
            lastPort = port,
            lastSeenEpochMs = System.currentTimeMillis()
        )
        friendDao.upsertFriend(friend)
        handleDiscoveredPeer(
            NearbyPeer(
                peerId = friend.peerId,
                handle = friend.handle,
                displayName = friend.displayName,
                transport = MeshTransportType.WIFI,
                host = host.trim(),
                port = port
            )
        )
        return Result.success(friend)
    }

    suspend fun acceptFriendRequest(peerId: String) {
        friendDao.updateFriendStatus(peerId, FriendStatus.ACCEPTED)
        val envelope = buildEnvelope(MeshEnvelopeType.FRIEND_ACCEPT, targetPeerId = peerId)
        deliverToFriend(peerId, envelope)
        flushPendingForPeer(peerId)
    }

    suspend fun declineFriendRequest(peerId: String) {
        val envelope = buildEnvelope(MeshEnvelopeType.FRIEND_DECLINE, targetPeerId = peerId)
        deliverToFriend(peerId, envelope)
        friendDao.deleteFriend(peerId)
    }

    suspend fun removeFriend(peerId: String) {
        deleteLocalMediaFilesForPeer(peerId)
        friendDao.deleteFriend(peerId)
    }

    /**
     * Clears all local chat messages, voice notes, photos, videos, and files for [peerId]
     * without removing the friend, VIP partner status, or E2EE keys.
     */
    suspend fun clearChatHistory(peerId: String) = withContext(Dispatchers.IO) {
        deleteLocalMediaFilesForPeer(peerId)
        chatMessageDao.deleteMessagesForPeer(peerId)
        ChatMediaStorage.clearDecryptedViewCache(appContext)
    }

    private suspend fun deleteLocalMediaFilesForPeer(peerId: String) {
        val messages = chatMessageDao.getMessagesForPeerSnapshot(peerId).map(::decryptMessageFromStorage)
        messages.forEach { msg ->
            val isMedia = msg.messageType == ChatMessageType.SHARED_IMAGE ||
                msg.messageType == ChatMessageType.SHARED_VIDEO ||
                msg.messageType == ChatMessageType.SHARED_FILE ||
                msg.messageType == ChatMessageType.SHARED_VOICE_NOTE
            if (isMedia && msg.payloadJson.isNotBlank()) {
                val meta = MeshProtocol.decodeSharedMedia(msg.payloadJson)
                if (meta != null) {
                    if (meta.localPath.isNotBlank()) runCatching { File(meta.localPath).delete() }
                    if (meta.thumbnailPath.isNotBlank()) runCatching { File(meta.thumbnailPath).delete() }
                }
            }
        }
    }

    suspend fun sendVipRequest(peerId: String): Boolean {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return false
        val friend = friendDao.getFriend(peerId) ?: return false
        if (friend.status != FriendStatus.ACCEPTED) return false
        if (friend.vipStatus == VipStatus.VIP) return true

        // If the other user already sent us a VIP request, mutually accept right away
        if (friend.vipStatus == VipStatus.PENDING_INCOMING) {
            acceptVipRequest(peerId)
            return true
        }

        friendDao.updateVipStatus(peerId, VipStatus.PENDING_OUTGOING)
        val envelope = buildEnvelope(MeshEnvelopeType.VIP_REQUEST, targetPeerId = peerId)
        val reply = deliverToFriend(peerId, envelope)
        if (reply?.envelopeType == MeshEnvelopeType.VIP_ACCEPT) {
            friendDao.updateVipStatus(peerId, VipStatus.VIP)
        }
        return reply != null
    }

    suspend fun acceptVipRequest(peerId: String) {
        val friend = friendDao.getFriend(peerId) ?: return
        if (friend.status != FriendStatus.ACCEPTED) return
        friendDao.updateVipStatus(peerId, VipStatus.VIP)
        val envelope = buildEnvelope(MeshEnvelopeType.VIP_ACCEPT, targetPeerId = peerId)
        deliverToFriend(peerId, envelope)
        syncVipWallpaperPrefWithPeer(peerId)
    }

    suspend fun declineVipRequest(peerId: String) {
        friendDao.updateVipStatus(peerId, VipStatus.NONE)
        val envelope = buildEnvelope(MeshEnvelopeType.VIP_DECLINE, targetPeerId = peerId)
        deliverToFriend(peerId, envelope)
    }

    suspend fun revokeVipStatus(peerId: String) {
        friendDao.updateVipStatus(peerId, VipStatus.NONE)
        friendDao.updatePeerVipWallpaperSyncEnabled(peerId, false)
        val envelope = buildEnvelope(MeshEnvelopeType.VIP_REVOKE, targetPeerId = peerId)
        deliverToFriend(peerId, envelope)
    }

    // --- Mutual-Consent VIP Chat Wallpaper Sync (Per-VIP-Chat Only) ---

    suspend fun setVipWallpaperSyncEnabled(enabled: Boolean) {
        userPreferences.setVipWallpaperSyncEnabled(enabled)
        val vipFriends = friendDao.getAllFriends().filter { it.isVip }
        if (vipFriends.isEmpty()) return
        coroutineScope {
            vipFriends.map { friend ->
                async(Dispatchers.IO) {
                    syncVipWallpaperPrefWithPeer(friend.peerId)
                }
            }.awaitAll()
        }
    }

    private suspend fun syncVipWallpaperPrefWithPeer(peerId: String) {
        val myEnabled = userPreferences.settings.value.vipWallpaperSyncEnabled
        val prefEnv = buildEnvelope(
            type = MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF,
            targetPeerId = peerId,
            bodyText = if (myEnabled) "1" else "0"
        )
        val reply = deliverToFriend(peerId, prefEnv)
        if (reply?.envelopeType == MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF) {
            friendDao.updatePeerVipWallpaperSyncEnabled(peerId, reply.bodyText == "1")
        }
    }

    suspend fun updateVipChatWallpaperPreset(peerId: String, presetId: String): String {
        val friend = friendDao.getFriend(peerId) ?: return "Friend not found"
        val cleanPreset = when {
            presetId.isBlank() -> ""
            presetId == ChatWallpaperSettings.DEFAULT_NONE_ID -> ChatWallpaperSettings.DEFAULT_NONE_ID
            ChatWallpaperSettings.findPreset(presetId) != null -> presetId
            else -> ""
        }
        ChatWallpaperStorage.deleteWallpaperFile(friend.wallpaperCustomPath)
        friendDao.updateFriendWallpaper(peerId, cleanPreset, null)

        if (!friend.isVip) {
            return "Wallpaper updated for ${friend.displayName}'s chat"
        }
        if (!userPreferences.settings.value.vipWallpaperSyncEnabled) {
            return "Applied locally • VIP Wallpaper Sync is OFF"
        }
        return pushVipWallpaperToPeer(
            peerId = peerId,
            friendName = friend.displayName,
            payload = VipWallpaperSyncPayload(presetId = cleanPreset, imageBase64 = "")
        )
    }

    suspend fun updateVipChatWallpaperCustomPhoto(peerId: String, sourceUri: Uri): String {
        val friend = friendDao.getFriend(peerId) ?: return "Friend not found"
        val savedPath = withContext(Dispatchers.IO) {
            ChatWallpaperStorage.saveWallpaperFromUri(
                context = appContext,
                sourceUri = sourceUri,
                previousPath = friend.wallpaperCustomPath,
                filePrefix = "vip_${peerId.take(8)}"
            )
        } ?: return "Could not load selected image"

        friendDao.updateFriendWallpaper(peerId, ChatWallpaperSettings.CUSTOM_IMAGE_ID, savedPath)

        if (!friend.isVip) {
            return "Photo wallpaper set for ${friend.displayName}'s chat"
        }
        if (!userPreferences.settings.value.vipWallpaperSyncEnabled) {
            return "Applied locally • VIP Wallpaper Sync is OFF"
        }

        val jpegBytes = withContext(Dispatchers.IO) {
            ChatWallpaperStorage.encodeSyncableWallpaperBytes(savedPath)
        } ?: return "Applied locally • Could not prepare photo for sync"

        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        return pushVipWallpaperToPeer(
            peerId = peerId,
            friendName = friend.displayName,
            payload = VipWallpaperSyncPayload(
                presetId = ChatWallpaperSettings.CUSTOM_IMAGE_ID,
                imageBase64 = b64
            )
        )
    }

    private suspend fun pushVipWallpaperToPeer(
        peerId: String,
        friendName: String,
        payload: VipWallpaperSyncPayload
    ): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return "Applied locally"

        var friend = friendDao.getFriend(peerId)
        if (friend?.publicKeyBase64.isNullOrBlank()) {
            exchangeKeyWithFriend(peerId)
            friend = friendDao.getFriend(peerId)
        }

        val msgId = UUID.randomUUID().toString()
        val rawJson = MeshProtocol.encodeVipWallpaperSync(payload)
        val sharedKey = deriveSharedKeyForPeer(peerId, friend?.publicKeyBase64.orEmpty())

        val envelope = if (sharedKey != null) {
            val aad = "$msgId|${account.userId}"
            val cipher = MeshCryptoEngine.encryptText(rawJson, sharedKey, aad)
            buildEnvelope(
                type = MeshEnvelopeType.VIP_WALLPAPER_SYNC,
                messageId = msgId,
                targetPeerId = peerId,
                bodyText = cipher,
                isEncrypted = true
            )
        } else {
            buildEnvelope(
                type = MeshEnvelopeType.VIP_WALLPAPER_SYNC,
                messageId = msgId,
                targetPeerId = peerId,
                bodyText = rawJson,
                isEncrypted = false
            )
        }

        val reply = deliverToFriend(peerId, envelope)
        return when {
            reply?.envelopeType == MeshEnvelopeType.ACK && reply.bodyText == "SYNCED" -> {
                friendDao.updatePeerVipWallpaperSyncEnabled(peerId, true)
                "VIP wallpaper synced with $friendName!"
            }
            reply?.envelopeType == MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF && reply.bodyText == "0" -> {
                friendDao.updatePeerVipWallpaperSyncEnabled(peerId, false)
                "Saved locally • $friendName has VIP Wallpaper Sync OFF"
            }
            reply == null -> {
                "Saved locally • $friendName is offline"
            }
            else -> "Saved for $friendName's chat"
        }
    }

    suspend fun markConversationRead(peerId: String) {
        clearPeerPopupAndTray(peerId)
        chatMessageDao.markConversationRead(peerId)
        if (!userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) return
        val now = System.currentTimeMillis()
        appScope.launch(Dispatchers.IO) {
            sendLightweightReceipt(
                peerId = peerId,
                type = MeshEnvelopeType.READ_RECEIPT,
                messageId = "",
                bodyText = now.toString(),
                payloadJson = ""
            )
        }
    }

    suspend fun sendTextMessage(peerId: String, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (GifAndStickerHelper.isStandaloneGifOrStickerUrl(clean)) {
            val downloaded = GifAndStickerHelper.downloadGifFromUrl(appContext, clean)
            if (downloaded != null) {
                sendStagedRichMedia(peerId, downloaded)
                return
            }
        }
        queueAndSendChatMessage(
            peerId = peerId,
            type = ChatMessageType.TEXT,
            bodyText = clean,
            payloadJson = ""
        )
    }

    suspend fun editTextMessage(peerId: String, messageId: String, newText: String): Result<Unit> {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return Result.failure(IllegalStateException("Not signed in"))
        val clean = newText.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Message cannot be empty"))

        val stored = chatMessageDao.getMessageById(messageId)?.let(::decryptMessageFromStorage)
            ?: return Result.failure(IllegalStateException("Message not found"))
        if (stored.peerId != peerId || !MeshProtocol.canEditMessage(stored.direction, stored.messageType, stored.createdAtEpochMs)) {
            return Result.failure(IllegalStateException("Edit window (5 min) expired"))
        }
        if (stored.bodyText == clean) return Result.success(Unit)

        val editedAt = System.currentTimeMillis()
        chatMessageDao.updateEditedBody(
            messageId = messageId,
            bodyText = ChatAtRestCrypto.encryptField(clean),
            editedAtEpochMs = editedAt
        )

        val editPayloadJson = MeshProtocol.encodeChatEdit(
            ChatEditPayload(
                targetMessageId = messageId,
                newBodyText = clean,
                editedAtEpochMs = editedAt
            )
        )
        val editMsgId = "edit_${messageId}_${editedAt}"
        val friend = friendDao.getFriend(peerId)
        val peerPubKey = friend?.publicKeyBase64.orEmpty()
        val sharedKey = deriveSharedKeyForPeer(peerId, peerPubKey)
        val aad = "edit|$messageId|${account.userId}"
        val (wireBody, wirePayload, isEnc) = if (sharedKey != null) {
            val enc = MeshCryptoEngine.encryptText(editPayloadJson, sharedKey, aad)
            Triple(enc, "", true)
        } else {
            Triple("", editPayloadJson, false)
        }
        val env = buildEnvelope(
            type = MeshEnvelopeType.CHAT_EDIT,
            messageId = editMsgId,
            targetPeerId = peerId,
            bodyText = wireBody,
            payloadJson = wirePayload,
            isEncrypted = isEnc
        )
        appScope.launch(Dispatchers.IO) {
            deliverToFriend(peerId, env)
        }
        return Result.success(Unit)
    }

    suspend fun shareLocationMarker(peerId: String, payload: SharedLocationPayload) {
        val label = payload.label.ifBlank { "Location Marker" }
        queueAndSendChatMessage(
            peerId = peerId,
            type = ChatMessageType.SHARED_LOCATION,
            bodyText = "📍 $label (${MeshProtocol.formatCoordinates(payload.latitude, payload.longitude)})",
            payloadJson = MeshProtocol.encodeSharedLocation(payload.copy(isLive = false))
        )
    }

    suspend fun startLiveLocationSharing(
        targetId: String,
        isGroup: Boolean,
        label: String,
        durationMinutes: Int,
        initialLat: Double,
        initialLng: Double
    ): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return "Sign in to share live location"
        stopLiveLocationSharing(targetId, sendStopSignal = false)

        val now = System.currentTimeMillis()
        val expiresAt = now + durationMinutes.coerceIn(5, 180) * 60_000L
        val cleanLabel = label.trim().ifBlank { "Live Location (${durationMinutes}m)" }
        val messageId = UUID.randomUUID().toString()
        val initialPayload = SharedLocationPayload(
            latitude = initialLat,
            longitude = initialLng,
            label = cleanLabel,
            note = "Live for $durationMinutes min",
            isLive = true,
            expiresAtEpochMs = expiresAt,
            lastUpdatedEpochMs = now,
            isStopped = false
        )
        val payloadJson = MeshProtocol.encodeSharedLocation(initialPayload)
        val summaryBody = "🔴 Live Location: $cleanLabel (${MeshProtocol.formatCoordinates(initialLat, initialLng)})"

        if (isGroup) {
            val group = chatGroupDao.getGroup(targetId) ?: return "Group not found"
            val otherMembers = MeshProtocol.decodeGroupMembers(group.membersJson).filter { it.peerId != account.userId }
            val pendingSet = otherMembers.map { it.peerId }.toMutableSet()
            groupMessageDao.upsertMessage(
                encryptGroupMessageForStorage(
                    GroupMessageEntity(
                        id = messageId,
                        groupId = targetId,
                        senderId = account.userId,
                        senderName = account.effectiveDisplayName,
                        senderHandle = account.handle,
                        direction = MessageDirection.OUTGOING,
                        messageType = ChatMessageType.SHARED_LOCATION,
                        bodyText = summaryBody,
                        payloadJson = payloadJson,
                        pendingRecipientIdsCsv = pendingSet.joinToString(","),
                        deliveryStatus = if (pendingSet.isEmpty()) DeliveryStatus.DELIVERED else DeliveryStatus.PENDING,
                        isRead = true,
                        createdAtEpochMs = now
                    )
                )
            )
            chatGroupDao.touchGroup(targetId, now)
            appScope.launch(Dispatchers.IO) {
                val remaining = pendingSet.toMutableSet()
                for (member in otherMembers) {
                    val env = buildEncryptedGroupMessageEnvelope(
                        targetPeerId = member.peerId,
                        fallbackPeerPubKey = member.publicKeyBase64,
                        messageId = messageId,
                        group = group,
                        type = ChatMessageType.SHARED_LOCATION,
                        bodyText = summaryBody,
                        payloadJson = payloadJson
                    )
                    if (deliverToFriend(member.peerId, env) != null) remaining.remove(member.peerId)
                }
                val finalStatus = if (remaining.isEmpty()) DeliveryStatus.DELIVERED else DeliveryStatus.SENT
                groupMessageDao.updateDeliveryProgress(messageId, remaining.joinToString(","), finalStatus)
            }
        } else {
            chatMessageDao.upsertMessage(
                encryptMessageForStorage(
                    ChatMessageEntity(
                        id = messageId,
                        peerId = targetId,
                        senderId = account.userId,
                        direction = MessageDirection.OUTGOING,
                        messageType = ChatMessageType.SHARED_LOCATION,
                        bodyText = summaryBody,
                        payloadJson = payloadJson,
                        deliveryStatus = DeliveryStatus.PENDING,
                        isRead = true,
                        createdAtEpochMs = now
                    )
                )
            )
            appScope.launch(Dispatchers.IO) {
                val friend = friendDao.getFriend(targetId)
                val sharedKey = deriveSharedKeyForPeer(targetId, friend?.publicKeyBase64.orEmpty())
                val aad = "$messageId|${account.userId}"
                val (wireBody, wirePayload, isEnc) = if (sharedKey != null) {
                    val inner = MeshProtocol.encodeInnerChatPayload(summaryBody, payloadJson)
                    Triple(MeshCryptoEngine.encryptText(inner, sharedKey, aad), "", true)
                } else {
                    Triple(summaryBody, payloadJson, false)
                }
                val env = buildEnvelope(
                    type = MeshEnvelopeType.CHAT_MESSAGE,
                    messageId = messageId,
                    targetPeerId = targetId,
                    chatType = ChatMessageType.SHARED_LOCATION,
                    bodyText = wireBody,
                    payloadJson = wirePayload,
                    isEncrypted = isEnc
                )
                val reply = deliverToFriend(targetId, env)
                val status = when {
                    reply == null -> DeliveryStatus.PENDING
                    reply.envelopeType == MeshEnvelopeType.ACK -> DeliveryStatus.DELIVERED
                    else -> DeliveryStatus.SENT
                }
                chatMessageDao.updateDeliveryStatus(messageId, status)
            }
        }

        val share = ActiveLiveLocationShare(
            messageId = messageId,
            targetId = targetId,
            isGroup = isGroup,
            label = cleanLabel,
            startedAtEpochMs = now,
            expiresAtEpochMs = expiresAt,
            lastLat = initialLat,
            lastLng = initialLng,
            lastUpdatedEpochMs = now
        )
        _activeLiveShares.value = _activeLiveShares.value + (targetId to share)

        // Register battery-friendly native GPS/Network updates (every 12s or 15m moved)
        val stopGps = DeviceLocationHelper.registerLiveListener(appContext, minTimeMs = 12_000L, minDistanceMeters = 15f) { lat, lng ->
            appScope.launch(Dispatchers.IO) {
                broadcastLiveLocationTick(targetId, lat, lng, isStopped = false)
            }
        }
        liveShareStopCallbacks[targetId] = stopGps

        // Auto-stop when timer expires + periodic fallback poll every 25s in case provider is quiet
        liveShareJobs[targetId] = appScope.launch(Dispatchers.IO) {
            while (true) {
                val cur = _activeLiveShares.value[targetId] ?: break
                val remaining = cur.expiresAtEpochMs - System.currentTimeMillis()
                if (remaining <= 0L) {
                    stopLiveLocationSharing(targetId, sendStopSignal = true)
                    break
                }
                delay(minOf(remaining, 25_000L))
                val fresh = DeviceLocationHelper.getBestLastKnownLocation(appContext)
                if (fresh != null) {
                    broadcastLiveLocationTick(targetId, fresh.first, fresh.second, isStopped = false)
                }
            }
        }
        return "Sharing live location for $durationMinutes min"
    }

    suspend fun stopLiveLocationSharing(targetId: String, sendStopSignal: Boolean = true) {
        liveShareJobs.remove(targetId)?.cancel()
        liveShareStopCallbacks.remove(targetId)?.invoke()
        val existing = _activeLiveShares.value[targetId] ?: return
        if (sendStopSignal) {
            broadcastLiveLocationTick(targetId, existing.lastLat, existing.lastLng, isStopped = true)
        }
        _activeLiveShares.value = _activeLiveShares.value - targetId
    }

    private suspend fun broadcastLiveLocationTick(
        targetId: String,
        lat: Double,
        lng: Double,
        isStopped: Boolean
    ) {
        val account = userPreferences.settings.value.account
        val share = _activeLiveShares.value[targetId] ?: return
        val now = System.currentTimeMillis()

        val updatedShare = share.copy(lastLat = lat, lastLng = lng, lastUpdatedEpochMs = now)
        if (!isStopped) {
            _activeLiveShares.value = _activeLiveShares.value + (targetId to updatedShare)
        }

        val updatedLoc = SharedLocationPayload(
            latitude = lat,
            longitude = lng,
            label = share.label,
            note = if (isStopped) "Live sharing ended" else "Updated live",
            isLive = true,
            expiresAtEpochMs = if (isStopped) now else share.expiresAtEpochMs,
            lastUpdatedEpochMs = now,
            isStopped = isStopped
        )
        val newBody = if (isStopped) {
            "📍 ${share.label} (Live sharing ended)"
        } else {
            "🔴 Live Location: ${share.label} (${MeshProtocol.formatCoordinates(lat, lng)})"
        }
        val newLocJson = MeshProtocol.encodeSharedLocation(updatedLoc)

        if (share.isGroup) {
            groupMessageDao.updateMessagePayload(
                messageId = share.messageId,
                bodyText = ChatAtRestCrypto.encryptField(newBody),
                payloadJson = ChatAtRestCrypto.encryptField(newLocJson)
            )
        } else {
            chatMessageDao.updateMessagePayload(
                messageId = share.messageId,
                bodyText = ChatAtRestCrypto.encryptField(newBody),
                payloadJson = ChatAtRestCrypto.encryptField(newLocJson)
            )
        }

        val updatePayloadJson = MeshProtocol.encodeLiveLocationUpdate(
            LiveLocationUpdatePayload(
                targetMessageId = share.messageId,
                latitude = lat,
                longitude = lng,
                updatedAtEpochMs = now,
                isStopped = isStopped,
                groupId = if (share.isGroup) targetId else ""
            )
        )
        val updateMsgId = "locupd_${share.messageId}_$now"
        val recipientIds: List<Pair<String, String>> = if (share.isGroup) {
            val group = chatGroupDao.getGroup(targetId)
            MeshProtocol.decodeGroupMembers(group?.membersJson.orEmpty())
                .filter { it.peerId != account.userId }
                .map { m ->
                    val pub = friendDao.getFriend(m.peerId)?.publicKeyBase64?.ifBlank { m.publicKeyBase64 } ?: m.publicKeyBase64
                    m.peerId to pub
                }
        } else {
            listOf(targetId to (friendDao.getFriend(targetId)?.publicKeyBase64.orEmpty()))
        }

        for ((rid, pubKey) in recipientIds) {
            val sharedKey = deriveSharedKeyForPeer(rid, pubKey)
            val aad = "locupd|${share.messageId}|${account.userId}"
            val (wireBody, wirePayload, isEnc) = if (sharedKey != null) {
                Triple(MeshCryptoEngine.encryptText(updatePayloadJson, sharedKey, aad), "", true)
            } else {
                Triple("", updatePayloadJson, false)
            }
            val env = buildEnvelope(
                type = MeshEnvelopeType.LIVE_LOCATION_UPDATE,
                messageId = updateMsgId,
                targetPeerId = rid,
                bodyText = wireBody,
                payloadJson = wirePayload,
                isEncrypted = isEnc
            )
            deliverToFriend(rid, env)
        }
    }

    suspend fun shareTask(peerId: String, task: TaskEntity) {
        val payload = SharedTaskPayload.fromEntity(task)
        val json = MeshProtocol.encodeSharedTask(payload)
        queueAndSendChatMessage(
            peerId = peerId,
            type = ChatMessageType.SHARED_TASK,
            bodyText = "Shared ${task.taskType.displayName}: ${task.title}",
            payloadJson = json
        )
    }

    suspend fun shareNote(peerId: String, note: NoteEntity) {
        val payload = SharedNotePayload.fromEntity(note)
        val json = MeshProtocol.encodeSharedNote(payload)
        queueAndSendChatMessage(
            peerId = peerId,
            type = ChatMessageType.SHARED_NOTE,
            bodyText = "Shared Note: ${note.title}",
            payloadJson = json
        )
    }

    suspend fun sendFriendReminder(peerId: String, payload: FriendReminderPayload) {
        val json = MeshProtocol.encodeFriendReminder(payload)
        val summary = "Reminder: ${payload.title} (${MeshProtocol.summarizeReminder(payload)})"
        queueAndSendChatMessage(
            peerId = peerId,
            type = ChatMessageType.FRIEND_REMINDER,
            bodyText = summary,
            payloadJson = json
        )
    }

    /**
     * Copies a user-selected image, GIF, video, PDF, or document into app-private chat media storage,
     * inserts the outgoing bubble immediately, and streams it over Wi-Fi TCP, Classic RFCOMM, or BLE GATT.
     */
    suspend fun sendMediaAttachment(peerId: String, uri: Uri): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return "Sign in to send attachments"

        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.copyUriToChatMedia(appContext, uri, msgId)
        } ?: return "Could not read file (max 150 MB)"

        val bodyLabel = when (prepared.messageType) {
            ChatMessageType.SHARED_IMAGE -> if (prepared.payload.isGif) "GIF: ${prepared.payload.fileName}" else "Photo: ${prepared.payload.fileName}"
            ChatMessageType.SHARED_VIDEO -> "Video: ${prepared.payload.fileName}"
            else -> "File: ${prepared.payload.fileName}"
        }
        val localPayloadJson = MeshProtocol.encodeSharedMedia(prepared.payload)
        val wirePayloadJson = MeshProtocol.encodeSharedMedia(
            prepared.payload.copy(localPath = "", thumbnailPath = "")
        )

        val entity = ChatMessageEntity(
            id = msgId,
            peerId = peerId,
            senderId = account.userId,
            direction = MessageDirection.OUTGOING,
            messageType = prepared.messageType,
            bodyText = bodyLabel,
            payloadJson = localPayloadJson,
            deliveryStatus = DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = System.currentTimeMillis()
        )
        chatMessageDao.upsertMessage(encryptMessageForStorage(entity))

        updateTransferProgress(msgId, 0.02f)
        val reply = try {
            deliverMediaToFriend(
                peerId = peerId,
                messageId = msgId,
                chatType = prepared.messageType,
                bodyLabel = bodyLabel,
                realWireMetaJson = wirePayloadJson,
                storedAtRestFile = prepared.file
            ) { progress ->
                updateTransferProgress(msgId, progress)
            }
        } finally {
            clearTransferProgress(msgId)
        }

        val finalStatus = when {
            reply?.envelopeType == MeshEnvelopeType.ACK -> DeliveryStatus.DELIVERED
            reply != null -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING
        }
        chatMessageDao.updateDeliveryStatus(msgId, finalStatus)

        return when {
            finalStatus == DeliveryStatus.DELIVERED || finalStatus == DeliveryStatus.SENT ->
                "${prepared.payload.fileName} sent"
            !wifiTransport.isWifiConnected() && prepared.file.length() > ChatMediaStorage.MAX_BLE_FILE_BYTES ->
                "Queued (${MeshProtocol.formatFileSize(prepared.file.length())}) • Connect Wi-Fi or pair Bluetooth to send large files"
            else ->
                "${prepared.payload.fileName} queued • Will auto-send on reconnect"
        }
    }

    suspend fun sendStagedRichMedia(peerId: String, staged: StagedRichMedia): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) {
            runCatching { staged.file.delete() }
            return "Sign in to send GIFs or stickers"
        }
        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.sealLocalPlainFileToChatMedia(
                context = appContext,
                plainTempFile = staged.file,
                messageId = msgId,
                originalFileName = staged.fileName,
                mimeType = staged.mimeType,
                isSticker = staged.isSticker
            )
        } ?: return "Could not prepare GIF or sticker"

        val bodyLabel = when {
            prepared.payload.isSticker -> "Sticker"
            prepared.payload.isGif -> "GIF: ${prepared.payload.fileName}"
            else -> "Photo: ${prepared.payload.fileName}"
        }
        val localPayloadJson = MeshProtocol.encodeSharedMedia(prepared.payload)
        val wirePayloadJson = MeshProtocol.encodeSharedMedia(
            prepared.payload.copy(localPath = "", thumbnailPath = "")
        )
        val entity = ChatMessageEntity(
            id = msgId,
            peerId = peerId,
            senderId = account.userId,
            direction = MessageDirection.OUTGOING,
            messageType = ChatMessageType.SHARED_IMAGE,
            bodyText = bodyLabel,
            payloadJson = localPayloadJson,
            deliveryStatus = DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = System.currentTimeMillis()
        )
        chatMessageDao.upsertMessage(encryptMessageForStorage(entity))

        updateTransferProgress(msgId, 0.02f)
        val reply = try {
            deliverMediaToFriend(
                peerId = peerId,
                messageId = msgId,
                chatType = ChatMessageType.SHARED_IMAGE,
                bodyLabel = bodyLabel,
                realWireMetaJson = wirePayloadJson,
                storedAtRestFile = prepared.file
            ) { progress ->
                updateTransferProgress(msgId, progress)
            }
        } finally {
            clearTransferProgress(msgId)
        }

        val finalStatus = when {
            reply?.envelopeType == MeshEnvelopeType.ACK -> DeliveryStatus.DELIVERED
            reply != null -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING
        }
        chatMessageDao.updateDeliveryStatus(msgId, finalStatus)
        val kind = when {
            prepared.payload.isSticker -> "Sticker"
            prepared.payload.isGif -> "GIF"
            else -> "Image"
        }
        return if (finalStatus == DeliveryStatus.DELIVERED || finalStatus == DeliveryStatus.SENT) {
            "$kind sent"
        } else {
            "$kind queued • Will auto-send on reconnect"
        }
    }

    suspend fun sendBuiltInSticker(peerId: String, sticker: DayPulseSticker): String {
        val staged = withContext(Dispatchers.IO) {
            GifAndStickerHelper.renderBuiltInStickerFile(appContext, sticker)
        } ?: return "Could not render sticker"
        return sendStagedRichMedia(peerId, staged)
    }

    /**
     * Seals a freshly recorded AAC voice note encrypted at rest and streams it end-to-end encrypted
     * over Wi-Fi or Bluetooth (including unpaired BLE-only mode!).
     */
    suspend fun sendVoiceNote(peerId: String, rawAudioFile: File, durationMs: Long): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) {
            runCatching { rawAudioFile.delete() }
            return "Sign in to send voice notes"
        }

        val msgId = UUID.randomUUID().toString()
        val prepared = withContext(Dispatchers.IO) {
            ChatMediaStorage.sealRecordedVoiceNote(appContext, rawAudioFile, msgId, durationMs)
        } ?: return "Could not save voice note"

        val durLabel = MeshProtocol.formatDuration(prepared.payload.durationMs)
        val bodyLabel = "Voice Note ($durLabel)"
        val localPayloadJson = MeshProtocol.encodeSharedMedia(prepared.payload)
        val wirePayloadJson = MeshProtocol.encodeSharedMedia(
            prepared.payload.copy(localPath = "", thumbnailPath = "")
        )

        val entity = ChatMessageEntity(
            id = msgId,
            peerId = peerId,
            senderId = account.userId,
            direction = MessageDirection.OUTGOING,
            messageType = ChatMessageType.SHARED_VOICE_NOTE,
            bodyText = bodyLabel,
            payloadJson = localPayloadJson,
            deliveryStatus = DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = System.currentTimeMillis()
        )
        chatMessageDao.upsertMessage(encryptMessageForStorage(entity))

        updateTransferProgress(msgId, 0.05f)
        val reply = try {
            deliverMediaToFriend(
                peerId = peerId,
                messageId = msgId,
                chatType = ChatMessageType.SHARED_VOICE_NOTE,
                bodyLabel = bodyLabel,
                realWireMetaJson = wirePayloadJson,
                storedAtRestFile = prepared.file
            ) { progress ->
                updateTransferProgress(msgId, progress)
            }
        } finally {
            clearTransferProgress(msgId)
        }

        val finalStatus = when {
            reply?.envelopeType == MeshEnvelopeType.ACK -> DeliveryStatus.DELIVERED
            reply != null -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING
        }
        chatMessageDao.updateDeliveryStatus(msgId, finalStatus)

        return if (finalStatus == DeliveryStatus.DELIVERED || finalStatus == DeliveryStatus.SENT) {
            "Voice note ($durLabel) sent"
        } else {
            "Voice note ($durLabel) queued • Will auto-send on reconnect"
        }
    }

    private fun hasActiveInternetConnection(): Boolean {
        if (cloudRelayTransport.isConnected) return true
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
    }

    // --- Real-Time E2EE Voice & Video Calling (Wi-Fi UDP/TCP -> Personal Cloud 4G/5G -> Bluetooth) ---

    suspend fun startVoiceCall(peerId: String, isVideo: Boolean = false): String {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return "Sign in to place calls"
        if (_activeCall.value.phase != CallPhase.IDLE) return "Already in a call"
        if (!voiceCallEngine.hasRecordAudioPermission()) return "Microphone permission is required"

        var friend = friendDao.getFriend(peerId) ?: return "Friend not found"
        if (friend.publicKeyBase64.isBlank()) {
            exchangeKeyWithFriend(peerId)
            friend = friendDao.getFriend(peerId) ?: friend
        }

        val livePeer = _discoveredPeers.value[peerId]
        val wifiConnected = wifiTransport.isWifiConnected()
        val wifiHost = if (wifiConnected) (livePeer?.host ?: friend.lastHost)?.takeIf { it.isNotBlank() } else null
        val wifiPort = if (wifiConnected) (livePeer?.port ?: friend.lastPort ?: 0) else 0
        val wifiReady = wifiConnected && !wifiHost.isNullOrBlank() && wifiPort > 0
        // Shift immediately to Wi-Fi / Bluetooth when mobile internet is absent (avoid wasting time on unreachable cloud)
        val hasInternet = hasActiveInternetConnection()
        val cloudReady = cloudRelayTransport.isConfigured && (cloudRelayTransport.isConnected || hasInternet)
        val btReady = bluetoothTransport.isBluetoothEnabled() && bluetoothTransport.hasScanAndConnectPermissions()
        val btFallback = livePeer?.bluetoothAddress ?: friend.bluetoothAddress

        val chosenTransport = when {
            wifiReady -> "WIFI"
            cloudReady -> "CLOUD"
            btReady -> "BLUETOOTH"
            bluetoothTransport.isBluetoothEnabled() -> {
                return "Enable Bluetooth permissions in Messages (or connect Wi-Fi / mobile data) to call"
            }
            cloudRelayTransport.isConfigured && !hasInternet -> {
                return "No mobile data or Wi-Fi • Turn on Wi-Fi or Bluetooth to place offline calls"
            }
            else -> {
                return "Connect to Wi-Fi, 4G/5G Personal Cloud, or Bluetooth to place calls"
            }
        }

        // Both Wi-Fi LAN and Personal Cloud Server support full Voice, Video & Screen Sharing
        val effectiveVideo = isVideo && (chosenTransport == "WIFI" || chosenTransport == "CLOUD")
        if (effectiveVideo && !videoCallEngine.hasCameraPermission()) {
            return "Camera permission is required for video calls"
        }

        if (chosenTransport == "BLUETOOTH") {
            if (!bluetoothTransport.isRunning) {
                startMesh(forceRestart = false)
            }
            bluetoothTransport.ensureAdvertisingActive()
        }

        val localUdpPort = if (chosenTransport == "WIFI") voiceCallEngine.prepareUdpPort() else 0
        val localVideoPort = if (chosenTransport == "WIFI" && effectiveVideo) videoCallEngine.prepareVideoServerSocket() else 0
        val callId = UUID.randomUUID().toString()
        val encrypted = friend.publicKeyBase64.isNotBlank()

        val defaultSpeaker = effectiveVideo && !voiceCallEngine.hasExternalHeadsetConnected()
        voiceCallEngine.setSpeakerphone(defaultSpeaker)

        _activeCall.value = ActiveCallState(
            callId = callId,
            peerId = peerId,
            peerName = friend.displayName,
            peerHandle = friend.handle,
            phase = CallPhase.OUTGOING_RINGING,
            isVideoCall = effectiveVideo,
            transportLabel = when {
                chosenTransport == "WIFI" && effectiveVideo -> "Wi-Fi Video"
                chosenTransport == "WIFI" -> "Wi-Fi UDP"
                chosenTransport == "CLOUD" && effectiveVideo -> "PC Cloud Video"
                chosenTransport == "CLOUD" -> "PC Cloud Audio"
                else -> "Bluetooth Audio"
            },
            isEncrypted = encrypted,
            isSpeakerOn = defaultSpeaker,
            audioRouteLabel = voiceCallEngine.activeAudioRouteLabel,
            isCameraEnabled = effectiveVideo,
            isFrontCamera = videoCallEngine.isFrontCamera,
            statusNote = when {
                chosenTransport == "WIFI" && effectiveVideo -> "Video calling over Wi-Fi..."
                chosenTransport == "WIFI" -> "Calling over Wi-Fi..."
                chosenTransport == "CLOUD" && effectiveVideo -> "Video calling via PC Cloud..."
                chosenTransport == "CLOUD" -> "Calling via PC Cloud..."
                else -> "Calling over Bluetooth..."
            }
        )
        scheduleCallTimeout(callId, "No answer")

        var usedTransport = chosenTransport
        var reply: MeshEnvelope? = null
        var cloudFailureReason: String? = null

        // Tier 1: Direct Wi-Fi LAN
        if (chosenTransport == "WIFI" && !wifiHost.isNullOrBlank() && wifiPort > 0) {
            val wifiSignal = CallSignalPayload(
                callId = callId,
                udpAudioPort = localUdpPort,
                transport = "WIFI",
                isVideo = effectiveVideo,
                tcpVideoPort = localVideoPort
            )
            val wifiEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_OFFER,
                messageId = callId,
                targetPeerId = peerId,
                payloadJson = MeshProtocol.encodeCallSignal(wifiSignal)
            )
            reply = wifiTransport.sendEnvelope(wifiHost, wifiPort, wifiEnv)
        }

        // Tier 2: Personal Cloud Server (4G/5G Mobile Data / Tailscale / Remote Wi-Fi)
        if (reply == null && cloudReady) {
            if (chosenTransport == "WIFI") {
                voiceCallEngine.stopAll()
                videoCallEngine.stopAll()
            }
            usedTransport = "CLOUD"
            val cloudVideo = isVideo && videoCallEngine.hasCameraPermission()
            if (cloudVideo) {
                voiceCallEngine.setSpeakerphone(true)
            }
            _activeCall.value = _activeCall.value.copy(
                isVideoCall = cloudVideo,
                isCameraEnabled = cloudVideo,
                isSpeakerOn = cloudVideo,
                transportLabel = if (cloudVideo) "PC Cloud Video" else "PC Cloud Audio",
                statusNote = if (cloudVideo) "Video calling via PC Cloud..." else "Calling via PC Cloud..."
            )
            val cloudSignal = CallSignalPayload(
                callId = callId,
                udpAudioPort = 0,
                transport = "CLOUD",
                isVideo = cloudVideo,
                tcpVideoPort = 0
            )
            val cloudEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_OFFER,
                messageId = callId,
                targetPeerId = peerId,
                payloadJson = MeshProtocol.encodeCallSignal(cloudSignal)
            )
            val cloudRes = cloudRelayTransport.sendCallSignal(peerId, cloudEnv)
            if (cloudRes.ok && cloudRes.deliveredLive) {
                reply = MeshEnvelope(
                    envelopeType = MeshEnvelopeType.ACK,
                    messageId = callId,
                    senderId = peerId,
                    senderHandle = friend.handle,
                    senderName = friend.displayName,
                    targetPeerId = account.userId
                )
            } else {
                cloudFailureReason = if (!cloudRes.ok) {
                    "Personal Cloud Server unreachable"
                } else {
                    "${friend.displayName} is offline on PC Cloud"
                }
            }
        }

        // Tier 3: Local Bluetooth Fallback (when Wi-Fi & PC Cloud did not reach peer)
        if (reply == null && btReady) {
            voiceCallEngine.stopAll()
            videoCallEngine.stopAll()
            if (!bluetoothTransport.isRunning) {
                startMesh(forceRestart = false)
            }
            bluetoothTransport.ensureAdvertisingActive()
            usedTransport = "BLUETOOTH"
            _activeCall.value = _activeCall.value.copy(
                isVideoCall = false,
                isCameraEnabled = false,
                isSpeakerOn = false,
                transportLabel = "Bluetooth Audio",
                statusNote = "Calling over Bluetooth..."
            )
            val btSignal = CallSignalPayload(
                callId = callId,
                udpAudioPort = 0,
                transport = "BLUETOOTH",
                isVideo = false,
                tcpVideoPort = 0
            )
            val btEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_OFFER,
                messageId = callId,
                targetPeerId = peerId,
                payloadJson = MeshProtocol.encodeCallSignal(btSignal)
            )
            reply = bluetoothTransport.sendEnvelopeToPeer(
                peerId = peerId,
                fallbackBtAddress = btFallback,
                envelope = btEnv
            )
        }

        return when {
            reply == null -> {
                val msg = cloudFailureReason ?: "Could not reach ${friend.displayName}"
                finishCallWithBanner(msg)
                msg
            }
            reply.envelopeType == MeshEnvelopeType.CALL_BUSY -> {
                finishCallWithBanner("${friend.displayName} is busy")
                "${friend.displayName} is on another call"
            }
            usedTransport == "BLUETOOTH" && isVideo && !hasInternet -> "No internet or Wi-Fi • Calling ${friend.displayName} over Bluetooth..."
            usedTransport == "BLUETOOTH" && isVideo -> "Calling ${friend.displayName} over Bluetooth..."
            usedTransport == "BLUETOOTH" -> "Calling ${friend.displayName} over Bluetooth..."
            usedTransport == "CLOUD" && isVideo -> "Video calling ${friend.displayName} via PC Cloud..."
            usedTransport == "CLOUD" -> "Calling ${friend.displayName} via PC Cloud..."
            effectiveVideo -> "Video calling ${friend.displayName}..."
            else -> "Calling ${friend.displayName}..."
        }
    }

    suspend fun acceptIncomingCall(): Boolean {
        val current = _activeCall.value
        if (current.phase != CallPhase.INCOMING_RINGING) return false
        if (!voiceCallEngine.hasRecordAudioPermission()) {
            declineIncomingCall()
            return false
        }

        cancelCallTimeout()
        cancelIncomingCallNotification()
        voiceCallEngine.stopRingtone()

        val account = userPreferences.settings.value.account
        val friend = friendDao.getFriend(current.peerId)
        val peerPubKey = pendingIncomingPeerPubKey.ifBlank { friend?.publicKeyBase64.orEmpty() }
        val sharedKey = deriveSharedKeyForPeer(current.peerId, peerPubKey)
        val useWifi = pendingIncomingTransport == "WIFI" &&
            wifiTransport.isWifiConnected() &&
            !pendingIncomingHost.isNullOrBlank() &&
            pendingIncomingUdpPort > 0
        val useCloud = pendingIncomingTransport == "CLOUD" && cloudRelayTransport.isConfigured
        val isVideo = pendingIncomingIsVideo && (
            (useWifi && pendingIncomingVideoPort > 0) || useCloud
        )

        if (useWifi) {
            val defaultSpeaker = isVideo && !voiceCallEngine.hasExternalHeadsetConnected()
            voiceCallEngine.setSpeakerphone(defaultSpeaker)
            val myUdpPort = voiceCallEngine.prepareUdpPort()
            val started = voiceCallEngine.startWifiUdpAudio(
                callId = current.callId,
                remoteHost = pendingIncomingHost!!,
                remotePort = pendingIncomingUdpPort,
                aesKey = sharedKey,
                onFatalError = { reason -> finishCallWithBanner(reason) }
            )
            if (!started) return false

            _activeCall.value = current.copy(
                phase = CallPhase.ACTIVE,
                isVideoCall = isVideo,
                transportLabel = if (isVideo) "Wi-Fi Video" else "Wi-Fi UDP",
                isEncrypted = sharedKey != null,
                isSpeakerOn = voiceCallEngine.isSpeakerOn,
                audioRouteLabel = voiceCallEngine.activeAudioRouteLabel,
                isCameraEnabled = isVideo && videoCallEngine.hasCameraPermission(),
                isFrontCamera = videoCallEngine.isFrontCamera,
                connectedAtEpochMs = System.currentTimeMillis(),
                statusNote = "Connected"
            )
            val acceptEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_ACCEPT,
                messageId = current.callId,
                targetPeerId = current.peerId,
                payloadJson = MeshProtocol.encodeCallSignal(
                    CallSignalPayload(
                        callId = current.callId,
                        udpAudioPort = myUdpPort,
                        transport = "WIFI",
                        isVideo = isVideo
                    )
                )
            )
            deliverToFriend(current.peerId, acceptEnv)

            if (isVideo) {
                videoCallEngine.startAsClient(
                    callId = current.callId,
                    remoteHost = pendingIncomingHost!!,
                    remoteVideoPort = pendingIncomingVideoPort,
                    aesKey = sharedKey
                )
            }
            return true
        } else if (useCloud) {
            val defaultSpeaker = isVideo && !voiceCallEngine.hasExternalHeadsetConnected()
            voiceCallEngine.setSpeakerphone(defaultSpeaker)
            val baseUrl = cloudRelayTransport.activeServerBaseUrl
            val passcode = cloudRelayTransport.activePasscode
            val myUserId = account.userId.ifBlank { "callee" }

            _activeCall.value = current.copy(
                phase = CallPhase.CONNECTING,
                isVideoCall = isVideo,
                transportLabel = if (isVideo) "PC Cloud Video" else "PC Cloud Audio",
                isEncrypted = sharedKey != null,
                isSpeakerOn = defaultSpeaker,
                audioRouteLabel = voiceCallEngine.activeAudioRouteLabel,
                isCameraEnabled = isVideo && videoCallEngine.hasCameraPermission(),
                isFrontCamera = videoCallEngine.isFrontCamera,
                statusNote = "Connecting via PC Cloud..."
            )

            val started = voiceCallEngine.startCloudRelayAudio(
                callId = current.callId,
                serverBaseUrl = baseUrl,
                passcode = passcode,
                userId = myUserId,
                aesKey = sharedKey,
                onConnected = { connectedLabel ->
                    val cur = _activeCall.value
                    if (cur.callId == current.callId) {
                        _activeCall.value = cur.copy(
                            phase = CallPhase.ACTIVE,
                            transportLabel = if (isVideo) "PC Cloud Video" else connectedLabel,
                            connectedAtEpochMs = System.currentTimeMillis(),
                            statusNote = "Connected"
                        )
                    }
                },
                onDisconnected = { reason ->
                    if (_activeCall.value.callId == current.callId) {
                        finishCallWithBanner(reason)
                    }
                }
            )
            if (!started) return false

            val acceptEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_ACCEPT,
                messageId = current.callId,
                targetPeerId = current.peerId,
                payloadJson = MeshProtocol.encodeCallSignal(
                    CallSignalPayload(
                        callId = current.callId,
                        udpAudioPort = 0,
                        transport = "CLOUD",
                        isVideo = isVideo
                    )
                )
            )
            cloudRelayTransport.sendCallSignal(current.peerId, acceptEnv)

            if (isVideo) {
                videoCallEngine.startCloudRelayVideo(
                    callId = current.callId,
                    serverBaseUrl = baseUrl,
                    passcode = passcode,
                    userId = myUserId,
                    aesKey = sharedKey
                )
            }
            return true
        } else {
            if (!bluetoothTransport.isRunning) {
                startMesh(forceRestart = false)
            }
            bluetoothTransport.ensureAdvertisingActive()

            _activeCall.value = current.copy(
                phase = CallPhase.CONNECTING,
                isVideoCall = false,
                transportLabel = "Bluetooth Audio",
                isEncrypted = sharedKey != null,
                statusNote = "Connecting Bluetooth audio..."
            )
            val serverHandle = voiceCallEngine.startBluetoothAudioServer(
                callId = current.callId,
                aesKey = sharedKey,
                onConnected = { connectedLabel ->
                    val cur = _activeCall.value
                    if (cur.callId == current.callId) {
                        _activeCall.value = cur.copy(
                            phase = CallPhase.ACTIVE,
                            transportLabel = connectedLabel,
                            connectedAtEpochMs = System.currentTimeMillis(),
                            statusNote = "Connected"
                        )
                    }
                },
                onDisconnected = { reason ->
                    if (_activeCall.value.callId == current.callId) {
                        finishCallWithBanner(reason)
                    }
                }
            )
            if (!serverHandle.started) return false

            val acceptEnv = buildEnvelope(
                type = MeshEnvelopeType.CALL_ACCEPT,
                messageId = current.callId,
                targetPeerId = current.peerId,
                payloadJson = MeshProtocol.encodeCallSignal(
                    CallSignalPayload(
                        callId = current.callId,
                        udpAudioPort = 0,
                        transport = "BLUETOOTH",
                        isVideo = false,
                        btL2capPsm = serverHandle.l2capPsm
                    )
                )
            )
            val btFallback = pendingIncomingBtAddress
                ?: _discoveredPeers.value[current.peerId]?.bluetoothAddress
                ?: friend?.bluetoothAddress
            val btReply = bluetoothTransport.sendEnvelopeToPeer(
                peerId = current.peerId,
                fallbackBtAddress = btFallback,
                envelope = acceptEnv
            )
            if (btReply == null) {
                deliverToFriend(current.peerId, acceptEnv)
            }
            return true
        }
    }

    suspend fun declineIncomingCall() {
        val current = _activeCall.value
        if (current.phase != CallPhase.INCOMING_RINGING) return
        val peerId = current.peerId
        val callId = current.callId
        val isBtCall = current.transportLabel.contains("Bluetooth", ignoreCase = true)
        val isCloudCall = current.transportLabel.contains("Cloud", ignoreCase = true)
        resetCallImmediately()
        val env = buildEnvelope(
            type = MeshEnvelopeType.CALL_DECLINE,
            messageId = callId,
            targetPeerId = peerId,
            payloadJson = MeshProtocol.encodeCallSignal(CallSignalPayload(callId = callId))
        )
        deliverCallControlEnvelope(peerId, env, preferBluetooth = isBtCall, preferCloud = isCloudCall)
    }

    suspend fun endActiveCall() {
        val current = _activeCall.value
        if (current.phase == CallPhase.IDLE) return
        val peerId = current.peerId
        val callId = current.callId
        val isBtCall = current.transportLabel.contains("Bluetooth", ignoreCase = true)
        val isCloudCall = current.transportLabel.contains("Cloud", ignoreCase = true)
        finishCallWithBanner("Call ended")
        val env = buildEnvelope(
            type = MeshEnvelopeType.CALL_END,
            messageId = callId,
            targetPeerId = peerId,
            payloadJson = MeshProtocol.encodeCallSignal(CallSignalPayload(callId = callId))
        )
        deliverCallControlEnvelope(peerId, env, preferBluetooth = isBtCall, preferCloud = isCloudCall)
    }

    private suspend fun deliverCallControlEnvelope(
        peerId: String,
        envelope: MeshEnvelope,
        preferBluetooth: Boolean,
        preferCloud: Boolean = false
    ) {
        if (preferCloud && cloudRelayTransport.isConfigured) {
            val res = cloudRelayTransport.sendCallSignal(peerId, envelope)
            if (res.ok) return
        }
        if (preferBluetooth && bluetoothTransport.isBluetoothEnabled()) {
            val btFallback = _discoveredPeers.value[peerId]?.bluetoothAddress
                ?: friendDao.getFriend(peerId)?.bluetoothAddress
            val btReply = bluetoothTransport.sendEnvelopeToPeer(
                peerId = peerId,
                fallbackBtAddress = btFallback,
                envelope = envelope
            )
            if (btReply != null) return
        }
        deliverToFriend(peerId, envelope)
    }

    fun toggleCallMute() {
        val next = !voiceCallEngine.isMuted
        voiceCallEngine.setMuted(next)
        _activeCall.value = _activeCall.value.copy(isMuted = next)
    }

    fun toggleCallSpeaker() {
        val next = !voiceCallEngine.isSpeakerOn
        voiceCallEngine.setSpeakerphone(next)
        _activeCall.value = _activeCall.value.copy(
            isSpeakerOn = next,
            audioRouteLabel = voiceCallEngine.activeAudioRouteLabel
        )
    }

    fun toggleCallCamera() {
        if (videoCallEngine.isScreenSharing) {
            stopScreenShare()
            return
        }
        val next = !videoCallEngine.isCameraEnabled
        videoCallEngine.setCameraEnabled(next)
        _activeCall.value = _activeCall.value.copy(isCameraEnabled = videoCallEngine.isCameraEnabled)
    }

    fun flipCallCamera() {
        if (videoCallEngine.isScreenSharing) return
        val isFront = videoCallEngine.flipCamera()
        _activeCall.value = _activeCall.value.copy(isFrontCamera = isFront)
    }

    fun startScreenShare(resultCode: Int, resultData: Intent) {
        val cur = _activeCall.value
        if (cur.phase != CallPhase.ACTIVE || !cur.isVideoCall) return
        ScreenShareService.start(
            context = appContext,
            resultCode = resultCode,
            resultData = resultData,
            peerName = cur.peerName.ifBlank { "Friend" }
        )
    }

    /**
     * Invoked by [ScreenShareService] immediately after entering foreground with `mediaProjection`.
     */
    fun onScreenShareServiceReady(resultCode: Int, resultData: Intent): Boolean {
        val cur = _activeCall.value
        if (cur.phase != CallPhase.ACTIVE || !cur.isVideoCall) return false
        val started = videoCallEngine.startScreenShare(resultCode, resultData)
        if (started) {
            _activeCall.value = cur.copy(
                isScreenSharing = true,
                statusNote = "Sharing screen"
            )
        }
        return started
    }

    fun stopScreenShare() {
        ScreenShareService.stop(appContext)
        videoCallEngine.stopScreenShare(resumeCamera = videoCallEngine.hasCameraPermission())
        val cur = _activeCall.value
        if (cur.phase != CallPhase.IDLE) {
            _activeCall.value = cur.copy(
                isScreenSharing = false,
                isCameraEnabled = videoCallEngine.isCameraEnabled,
                statusNote = "Connected"
            )
        }
    }

    fun attachLocalVideoPreview(textureView: TextureView?) {
        videoCallEngine.attachLocalPreview(textureView)
    }

    fun attachRemoteVideoSurface(surfaceTexture: SurfaceTexture?) {
        videoCallEngine.attachRemoteSurface(surfaceTexture)
    }

    private fun scheduleCallTimeout(callId: String, note: String) {
        cancelCallTimeout()
        callTimeoutJob = appScope.launch(Dispatchers.IO) {
            delay(35_000L)
            val cur = _activeCall.value
            if (cur.callId == callId &&
                (cur.phase == CallPhase.OUTGOING_RINGING || cur.phase == CallPhase.INCOMING_RINGING)
            ) {
                finishCallWithBanner(note)
            }
        }
    }

    private fun cancelCallTimeout() {
        callTimeoutJob?.cancel()
        callTimeoutJob = null
    }

    private fun finishCallWithBanner(note: String) {
        cancelCallTimeout()
        cancelIncomingCallNotification()
        ScreenShareService.stop(appContext)
        videoCallEngine.stopAll()
        voiceCallEngine.stopAll()
        val prev = _activeCall.value
        if (prev.phase == CallPhase.IDLE) return
        _activeCall.value = prev.copy(phase = CallPhase.ENDED, isScreenSharing = false, statusNote = note)
        appScope.launch(Dispatchers.IO) {
            delay(1_400L)
            if (_activeCall.value.phase == CallPhase.ENDED) {
                _activeCall.value = ActiveCallState()
            }
        }
    }

    private fun resetCallImmediately() {
        cancelCallTimeout()
        cancelIncomingCallNotification()
        ScreenShareService.stop(appContext)
        videoCallEngine.stopAll()
        voiceCallEngine.stopAll()
        _activeCall.value = ActiveCallState()
    }

    private fun updateTransferProgress(messageId: String, progress: Float) {
        val copy = _transferProgress.value.toMutableMap()
        copy[messageId] = progress.coerceIn(0f, 1f)
        _transferProgress.value = copy
    }

    private fun clearTransferProgress(messageId: String) {
        val copy = _transferProgress.value.toMutableMap()
        copy.remove(messageId)
        _transferProgress.value = copy
    }

    suspend fun importSharedTask(message: ChatMessageEntity): Boolean {
        if (!importTaskFromPayloadJson(message.payloadJson)) return false
        chatMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    private suspend fun importTaskFromPayloadJson(payloadJson: String): Boolean {
        val payload = MeshProtocol.decodeSharedTask(payloadJson) ?: return false
        taskRepository.addTask(
            title = payload.title,
            description = payload.description,
            scheduledDate = LocalDate.ofEpochDay(payload.scheduledDateEpochDay),
            startTimeMinutes = payload.startTimeMinutes,
            endTimeMinutes = payload.endTimeMinutes,
            repeatType = payload.repeatType,
            repeatDaysMask = payload.repeatDaysMask,
            accentColorIndex = payload.accentColorIndex,
            taskType = payload.taskType,
            label = payload.label,
            reminderTimesMinutes = TaskScheduleEngine.parseReminderMinutes(payload.reminderTimesCsv)
        )
        return true
    }

    suspend fun importSharedNote(message: ChatMessageEntity): Boolean {
        val payload = MeshProtocol.decodeSharedNote(message.payloadJson) ?: return false
        noteRepository.saveNote(
            title = payload.title,
            contentText = payload.contentText,
            spansJson = payload.spansJson,
            label = payload.label,
            accentColorIndex = payload.accentColorIndex,
            isPinned = false
        )
        chatMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    suspend fun acceptFriendReminder(message: ChatMessageEntity, friendName: String): Boolean {
        if (!scheduleFriendReminderFromPayloadJson(message.payloadJson, friendName)) return false
        chatMessageDao.updateActionState(message.id, MessageActionState.ACCEPTED)
        return true
    }

    private suspend fun scheduleFriendReminderFromPayloadJson(payloadJson: String, friendName: String): Boolean {
        val payload = MeshProtocol.decodeFriendReminder(payloadJson) ?: return false
        val desc = buildString {
            append("Reminder from $friendName")
            if (payload.note.isNotBlank()) {
                append(": ")
                append(payload.note)
            }
        }
        taskRepository.addTask(
            title = payload.title,
            description = desc,
            scheduledDate = LocalDate.ofEpochDay(payload.dateEpochDay),
            startTimeMinutes = payload.reminderTimeMinutes,
            endTimeMinutes = (payload.reminderTimeMinutes + 15) % (24 * 60),
            repeatType = payload.repeatType,
            repeatDaysMask = 0,
            accentColorIndex = 1,
            taskType = TaskType.SIMPLE,
            label = payload.label,
            reminderTimesMinutes = listOf(payload.reminderTimeMinutes)
        )
        return true
    }

    suspend fun declineMessageAction(messageId: String) {
        chatMessageDao.updateActionState(messageId, MessageActionState.DECLINED)
    }

    private suspend fun queueAndSendChatMessage(
        peerId: String,
        type: ChatMessageType,
        bodyText: String,
        payloadJson: String
    ) {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn) return

        val msgId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val entity = ChatMessageEntity(
            id = msgId,
            peerId = peerId,
            senderId = account.userId,
            direction = MessageDirection.OUTGOING,
            messageType = type,
            bodyText = bodyText,
            payloadJson = payloadJson,
            deliveryStatus = DeliveryStatus.PENDING,
            isRead = true,
            createdAtEpochMs = now
        )
        chatMessageDao.upsertMessage(encryptMessageForStorage(entity))

        val envelope = buildEncryptedChatEnvelope(
            peerId = peerId,
            messageId = msgId,
            type = type,
            bodyText = bodyText,
            payloadJson = payloadJson
        )
        val reply = deliverToFriend(peerId, envelope)
        val finalStatus = when {
            reply?.envelopeType == MeshEnvelopeType.ACK -> DeliveryStatus.DELIVERED
            reply != null -> DeliveryStatus.SENT
            else -> DeliveryStatus.PENDING // Stays queued until friend reconnects on Wi-Fi or BT
        }
        chatMessageDao.updateDeliveryStatus(msgId, finalStatus)
    }

    private fun mergePeer(existing: NearbyPeer?, incoming: NearbyPeer): NearbyPeer {
        val mergedHost = incoming.host ?: existing?.host
        val mergedPort = incoming.port ?: existing?.port
        val mergedBt = incoming.bluetoothAddress ?: existing?.bluetoothAddress
        val hasWifi = !mergedHost.isNullOrBlank() && mergedPort != null && mergedPort > 0
        val hasBt = !mergedBt.isNullOrBlank()
        val combinedTransport = when {
            hasWifi && hasBt -> MeshTransportType.WIFI_AND_BLUETOOTH
            hasWifi -> MeshTransportType.WIFI
            hasBt -> MeshTransportType.BLUETOOTH
            else -> incoming.transport
        }
        return NearbyPeer(
            peerId = incoming.peerId,
            handle = incoming.handle.ifBlank { existing?.handle ?: "@peer" },
            displayName = incoming.displayName.ifBlank { existing?.displayName ?: "DayPulse User" },
            transport = combinedTransport,
            host = mergedHost,
            port = mergedPort,
            bluetoothAddress = mergedBt,
            bluetoothIsBle = incoming.bluetoothIsBle || (existing?.bluetoothIsBle == true),
            discoveredAtEpochMs = System.currentTimeMillis()
        )
    }

    private fun handleDiscoveredPeer(peer: NearbyPeer) {
        val currentMap = _discoveredPeers.value.toMutableMap()
        val merged = mergePeer(currentMap[peer.peerId], peer)
        currentMap[merged.peerId] = merged
        _discoveredPeers.value = currentMap

        appScope.launch(Dispatchers.IO) {
            val existing = friendDao.getFriend(merged.peerId)
            if (existing != null) {
                friendDao.updatePeerEndpoint(
                    peerId = merged.peerId,
                    transport = merged.transport.name,
                    host = merged.host ?: existing.lastHost,
                    port = merged.port ?: existing.lastPort,
                    btAddress = merged.bluetoothAddress ?: existing.bluetoothAddress
                )
                if (existing.status == FriendStatus.ACCEPTED) {
                    flushPendingForPeer(merged.peerId)
                    if (existing.vipStatus == VipStatus.PENDING_OUTGOING) {
                        val vipReq = buildEnvelope(MeshEnvelopeType.VIP_REQUEST, targetPeerId = merged.peerId)
                        val reply = deliverToEndpoint(
                            peerId = merged.peerId,
                            host = merged.host,
                            port = merged.port,
                            btAddress = merged.bluetoothAddress,
                            envelope = vipReq
                        )
                        if (reply?.envelopeType == MeshEnvelopeType.VIP_ACCEPT) {
                            friendDao.updateVipStatus(merged.peerId, VipStatus.VIP)
                        }
                    }
                } else if (existing.status == FriendStatus.PENDING_OUTGOING) {
                    val req = buildEnvelope(MeshEnvelopeType.FRIEND_REQUEST, targetPeerId = merged.peerId)
                    deliverToEndpoint(
                        peerId = merged.peerId,
                        host = merged.host,
                        port = merged.port,
                        btAddress = merged.bluetoothAddress,
                        envelope = req
                    )
                }
            }
        }
    }

    /**
     * Called whenever a DayPulse BLE advertisement with a 10-char `peerTag` is spotted nearby.
     * Automatically updates rotated BLE RPAs for existing friends and flushes queued messages
     * the instant two phones come back into Bluetooth range (even with Wi-Fi completely off!).
     */
    private fun handleBleTagSpotted(peerTag: String, freshBtAddress: String) {
        appScope.launch(Dispatchers.IO) {
            val matchedFriend = friendDao.getAllFriends().firstOrNull { it.peerId.startsWith(peerTag) }
                ?: return@launch

            val wifiConnected = wifiTransport.isWifiConnected()
            val currentMap = _discoveredPeers.value.toMutableMap()
            val existingPeer = currentMap[matchedFriend.peerId]
            val incoming = NearbyPeer(
                peerId = matchedFriend.peerId,
                handle = matchedFriend.handle,
                displayName = matchedFriend.displayName,
                transport = MeshTransportType.BLUETOOTH,
                host = if (wifiConnected) existingPeer?.host else null,
                port = if (wifiConnected) existingPeer?.port else null,
                bluetoothAddress = freshBtAddress,
                bluetoothIsBle = true
            )
            val merged = mergePeer(
                existing = if (wifiConnected) existingPeer else existingPeer?.copy(host = null, port = null),
                incoming = incoming
            )
            currentMap[merged.peerId] = merged
            _discoveredPeers.value = currentMap

            friendDao.updatePeerEndpoint(
                peerId = matchedFriend.peerId,
                transport = merged.transport.name,
                host = merged.host ?: matchedFriend.lastHost,
                port = merged.port ?: matchedFriend.lastPort,
                btAddress = freshBtAddress
            )

            if (matchedFriend.status == FriendStatus.ACCEPTED) {
                flushPendingForPeer(matchedFriend.peerId)
                if (matchedFriend.vipStatus == VipStatus.PENDING_OUTGOING) {
                    val vipReq = buildEnvelope(MeshEnvelopeType.VIP_REQUEST, targetPeerId = matchedFriend.peerId)
                    val reply = deliverToEndpoint(
                        peerId = matchedFriend.peerId,
                        host = merged.host,
                        port = merged.port,
                        btAddress = freshBtAddress,
                        envelope = vipReq
                    )
                    if (reply?.envelopeType == MeshEnvelopeType.VIP_ACCEPT) {
                        friendDao.updateVipStatus(matchedFriend.peerId, VipStatus.VIP)
                    }
                }
            } else if (matchedFriend.status == FriendStatus.PENDING_OUTGOING) {
                val req = buildEnvelope(MeshEnvelopeType.FRIEND_REQUEST, targetPeerId = matchedFriend.peerId)
                deliverToEndpoint(
                    peerId = matchedFriend.peerId,
                    host = merged.host,
                    port = merged.port,
                    btAddress = freshBtAddress,
                    envelope = req
                )
            }
        }
    }

    private fun handleLostPeer(peerId: String) {
        val currentMap = _discoveredPeers.value.toMutableMap()
        val prev = currentMap[peerId]
        if (prev != null && !prev.bluetoothAddress.isNullOrBlank()) {
            // Wi-Fi NSD dropped, but Bluetooth endpoint is still known -> downgrade instead of removing
            currentMap[peerId] = prev.copy(
                transport = MeshTransportType.BLUETOOTH,
                host = null,
                port = null
            )
            _discoveredPeers.value = currentMap
            return
        }
        currentMap.remove(peerId)
        _discoveredPeers.value = currentMap

        appScope.launch(Dispatchers.IO) {
            val existing = friendDao.getFriend(peerId)
            if (existing != null) {
                friendDao.updatePeerEndpoint(
                    peerId = peerId,
                    transport = MeshTransportType.OFFLINE.name,
                    host = existing.lastHost,
                    port = existing.lastPort,
                    btAddress = existing.bluetoothAddress
                )
            }
        }
    }

    private suspend fun handleIncomingEnvelope(
        envelope: MeshEnvelope,
        remoteHost: String?,
        btAddress: String?,
        viaCloudRelay: Boolean = false
    ): MeshEnvelope? {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn || envelope.senderId == account.userId) return null

        val transport = when {
            viaCloudRelay -> MeshTransportType.CLOUD_RELAY
            !btAddress.isNullOrBlank() -> MeshTransportType.BLUETOOTH
            else -> MeshTransportType.WIFI
        }
        val senderPort = envelope.senderPort.takeIf { it > 0 }
        val hintedWifiIp = if (envelope.envelopeType == MeshEnvelopeType.HELLO) parseValidIpv4(envelope.bodyText) else null
        val senderHandle = envelope.senderHandle.ifBlank { "@peer" }
        val senderName = envelope.senderName.ifBlank { senderHandle.removePrefix("@") }

        // Keep discoveredPeers up to date with merged Wi-Fi + Bluetooth endpoints
        val existingDiscovered = _discoveredPeers.value[envelope.senderId]
        val incomingPeer = NearbyPeer(
            peerId = envelope.senderId,
            handle = senderHandle,
            displayName = senderName,
            transport = transport,
            host = remoteHost ?: hintedWifiIp,
            port = senderPort,
            bluetoothAddress = btAddress
        )
        val peer = mergePeer(existingDiscovered, incomingPeer)
        val mapCopy = _discoveredPeers.value.toMutableMap()
        mapCopy[peer.peerId] = peer
        _discoveredPeers.value = mapCopy

        // Automatically store/refresh peer's ECDH P-256 public key from any incoming envelope
        if (envelope.senderPublicKey.isNotBlank()) {
            friendDao.updatePeerPublicKey(envelope.senderId, envelope.senderPublicKey)
        }

        when (envelope.envelopeType) {
            MeshEnvelopeType.HELLO -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null) {
                    friendDao.updatePeerEndpoint(
                        peerId = existing.peerId,
                        transport = peer.transport.name,
                        host = peer.host ?: existing.lastHost,
                        port = peer.port ?: existing.lastPort,
                        btAddress = peer.bluetoothAddress ?: existing.bluetoothAddress
                    )
                    if (existing.status == FriendStatus.ACCEPTED) {
                        appScope.launch(Dispatchers.IO) { flushPendingForPeer(existing.peerId) }
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.HELLO,
                    targetPeerId = envelope.senderId,
                    bodyText = wifiTransport.getLocalWifiIpAddress().orEmpty()
                )
            }

            MeshEnvelopeType.FRIEND_REQUEST -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing?.status == FriendStatus.ACCEPTED) {
                    return buildEnvelope(MeshEnvelopeType.FRIEND_ACCEPT, targetPeerId = envelope.senderId)
                }
                if (existing?.status == FriendStatus.PENDING_OUTGOING) {
                    // Mutual connect -> auto-accept!
                    friendDao.updateFriendStatus(existing.peerId, FriendStatus.ACCEPTED)
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "Connected with $senderName",
                        body = "$senderHandle is now in your DayPulse friends list!"
                    )
                    return buildEnvelope(MeshEnvelopeType.FRIEND_ACCEPT, targetPeerId = envelope.senderId)
                }
                friendDao.upsertFriend(
                    FriendEntity(
                        peerId = envelope.senderId,
                        handle = senderHandle,
                        displayName = senderName,
                        status = FriendStatus.PENDING_INCOMING,
                        publicKeyBase64 = envelope.senderPublicKey.ifBlank { existing?.publicKeyBase64.orEmpty() },
                        lastTransport = transport.name,
                        lastHost = peer.host,
                        lastPort = peer.port,
                        bluetoothAddress = peer.bluetoothAddress
                    )
                )
                postLocalPushNotification(
                    peerId = envelope.senderId,
                    title = "Friend Request • $senderName",
                    body = "$senderHandle wants to connect via ${transport.label}. Tap to accept."
                )
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.FRIEND_ACCEPT -> {
                val existing = friendDao.getFriend(envelope.senderId)
                friendDao.upsertFriend(
                    FriendEntity(
                        peerId = envelope.senderId,
                        handle = senderHandle,
                        displayName = senderName,
                        status = FriendStatus.ACCEPTED,
                        vipStatus = existing?.vipStatus ?: VipStatus.NONE,
                        publicKeyBase64 = envelope.senderPublicKey.ifBlank { existing?.publicKeyBase64.orEmpty() },
                        lastTransport = transport.name,
                        lastHost = peer.host ?: existing?.lastHost,
                        lastPort = peer.port ?: existing?.lastPort,
                        bluetoothAddress = peer.bluetoothAddress ?: existing?.bluetoothAddress,
                        wallpaperPresetId = existing?.wallpaperPresetId.orEmpty(),
                        wallpaperCustomPath = existing?.wallpaperCustomPath,
                        peerVipWallpaperSyncEnabled = existing?.peerVipWallpaperSyncEnabled ?: false
                    )
                )
                postLocalPushNotification(
                    peerId = envelope.senderId,
                    title = "$senderName accepted your request",
                    body = "You can now chat, share tasks/notes, and send reminders over ${transport.label}."
                )
                appScope.launch(Dispatchers.IO) { flushPendingForPeer(envelope.senderId) }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.FRIEND_DECLINE -> {
                friendDao.deleteFriend(envelope.senderId)
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.VIP_REQUEST -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing == null || existing.status != FriendStatus.ACCEPTED) {
                    return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
                }
                if (existing.vipStatus == VipStatus.VIP) {
                    return buildEnvelope(MeshEnvelopeType.VIP_ACCEPT, targetPeerId = envelope.senderId)
                }
                if (existing.vipStatus == VipStatus.PENDING_OUTGOING) {
                    // Mutual VIP request -> auto-upgrade both partners!
                    friendDao.updateVipStatus(existing.peerId, VipStatus.VIP)
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "★ VIP Partner Connected • $senderName",
                        body = "Shared tasks & reminders with $senderName now auto-add to your calendar."
                    )
                    return buildEnvelope(MeshEnvelopeType.VIP_ACCEPT, targetPeerId = envelope.senderId)
                }
                friendDao.updateVipStatus(existing.peerId, VipStatus.PENDING_INCOMING)
                postLocalPushNotification(
                    peerId = existing.peerId,
                    title = "★ VIP Partner Request • $senderName",
                    body = "$senderName wants to become VIP Partners so tasks & reminders auto-add to your calendar. Tap to review."
                )
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.VIP_ACCEPT -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && existing.status == FriendStatus.ACCEPTED) {
                    friendDao.updateVipStatus(existing.peerId, VipStatus.VIP)
                    appScope.launch(Dispatchers.IO) { syncVipWallpaperPrefWithPeer(existing.peerId) }
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "★ $senderName accepted VIP Partner",
                        body = "Tasks & reminders shared between you and $senderName now auto-add to both calendars."
                    )
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.VIP_DECLINE -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && existing.vipStatus == VipStatus.PENDING_OUTGOING) {
                    friendDao.updateVipStatus(existing.peerId, VipStatus.NONE)
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "VIP Request Declined • $senderName",
                        body = "$senderName stayed as a regular friend. Shared tasks & reminders will ask before adding."
                    )
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.VIP_REVOKE -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && existing.vipStatus != VipStatus.NONE) {
                    friendDao.updateVipStatus(existing.peerId, VipStatus.NONE)
                    friendDao.updatePeerVipWallpaperSyncEnabled(existing.peerId, false)
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "$senderName ended VIP Partner mode",
                        body = "You remain connected as friends. Future shared tasks & reminders will require approval."
                    )
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF -> {
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && existing.isVip) {
                    friendDao.updatePeerVipWallpaperSyncEnabled(existing.peerId, envelope.bodyText == "1")
                }
                val myEnabled = userPreferences.settings.value.vipWallpaperSyncEnabled
                return buildEnvelope(
                    type = MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId,
                    bodyText = if (myEnabled) "1" else "0"
                )
            }

            MeshEnvelopeType.VIP_WALLPAPER_SYNC -> {
                val existing = friendDao.getFriend(envelope.senderId)
                val mySyncEnabled = userPreferences.settings.value.vipWallpaperSyncEnabled
                // Strict mutual-consent gate: BOTH must be VIP AND receiver's toggle must be ON
                if (existing == null || !existing.isVip || !mySyncEnabled) {
                    return buildEnvelope(
                        type = MeshEnvelopeType.VIP_WALLPAPER_SYNC_PREF,
                        messageId = envelope.messageId,
                        targetPeerId = envelope.senderId,
                        bodyText = "0"
                    )
                }

                val plainJson = if (envelope.isEncrypted) {
                    val peerPubKey = envelope.senderPublicKey.ifBlank { existing.publicKeyBase64 }
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                    val aad = "${envelope.messageId}|${envelope.senderId}"
                    sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) }
                        ?: return null
                } else {
                    envelope.bodyText
                }

                val payload = MeshProtocol.decodeVipWallpaperSync(plainJson) ?: return null
                val applied = if (payload.presetId == ChatWallpaperSettings.CUSTOM_IMAGE_ID && payload.imageBase64.isNotBlank()) {
                    val jpegBytes = runCatching { Base64.decode(payload.imageBase64, Base64.DEFAULT) }.getOrNull()
                    val savedPath = jpegBytes?.let {
                        ChatWallpaperStorage.saveSyncedWallpaperBytes(
                            context = appContext,
                            peerId = existing.peerId,
                            jpegBytes = it,
                            previousPath = existing.wallpaperCustomPath
                        )
                    }
                    if (savedPath != null) {
                        friendDao.updateFriendWallpaper(existing.peerId, ChatWallpaperSettings.CUSTOM_IMAGE_ID, savedPath)
                        true
                    } else {
                        false
                    }
                } else {
                    val validPreset = when {
                        payload.presetId.isBlank() -> ""
                        payload.presetId == ChatWallpaperSettings.DEFAULT_NONE_ID -> ChatWallpaperSettings.DEFAULT_NONE_ID
                        ChatWallpaperSettings.findPreset(payload.presetId) != null -> payload.presetId
                        else -> null
                    }
                    if (validPreset != null) {
                        ChatWallpaperStorage.deleteWallpaperFile(existing.wallpaperCustomPath)
                        friendDao.updateFriendWallpaper(existing.peerId, validPreset, null)
                        true
                    } else {
                        false
                    }
                }

                if (!applied) return null

                friendDao.updatePeerVipWallpaperSyncEnabled(existing.peerId, true)
                if (activeChatPeerId != existing.peerId) {
                    val wpLabel = when {
                        payload.presetId == ChatWallpaperSettings.CUSTOM_IMAGE_ID -> "a custom photo"
                        payload.presetId.isBlank() || payload.presetId == ChatWallpaperSettings.DEFAULT_NONE_ID -> "the default background"
                        else -> ChatWallpaperSettings.findPreset(payload.presetId)?.name ?: "a new wallpaper"
                    }
                    postLocalPushNotification(
                        peerId = existing.peerId,
                        title = "★ VIP Wallpaper Synced • $senderName",
                        body = "$senderName updated your chat wallpaper to $wpLabel."
                    )
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId,
                    bodyText = "SYNCED"
                )
            }

            MeshEnvelopeType.GROUP_META -> {
                val meta = MeshProtocol.decodeGroupMeta(envelope.payloadJson)
                    ?: return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
                val existingGroup = chatGroupDao.getGroup(meta.groupId)
                val membersJson = MeshProtocol.encodeGroupMembers(meta.members)
                val now = System.currentTimeMillis()

                when (meta.action) {
                    "LEAVE" -> {
                        if (existingGroup != null) {
                            chatGroupDao.updateGroupMembers(meta.groupId, membersJson, now)
                        }
                    }
                    "RENAME" -> {
                        if (existingGroup != null) {
                            chatGroupDao.updateGroupName(meta.groupId, meta.name, now)
                        }
                    }
                    else -> {
                        // CREATE or ADD_MEMBERS
                        chatGroupDao.upsertGroup(
                            ChatGroupEntity(
                                groupId = meta.groupId,
                                name = meta.name,
                                creatorId = meta.creatorId.ifBlank { existingGroup?.creatorId ?: envelope.senderId },
                                membersJson = membersJson,
                                createdAtEpochMs = existingGroup?.createdAtEpochMs ?: now,
                                updatedAtEpochMs = now
                            )
                        )
                        if (existingGroup == null) {
                            postGroupPushNotification(
                                groupId = meta.groupId,
                                title = "New Group • ${meta.name}",
                                body = "$senderName added you to ${meta.name} (${meta.members.size} members)."
                            )
                        }
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.GROUP_MESSAGE -> {
                val existingFriend = friendDao.getFriend(envelope.senderId)
                val groupIdHint = envelope.targetPeerId.takeIf { it.isNotBlank() }
                val existingGroup = groupIdHint?.let { chatGroupDao.getGroup(it) }
                val memberPubKey = existingGroup?.members
                    ?.firstOrNull { it.peerId == envelope.senderId }
                    ?.publicKeyBase64.orEmpty()
                val senderPubKey = envelope.senderPublicKey
                    .ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                    .ifBlank { memberPubKey }

                val plainInnerJson = if (envelope.isEncrypted) {
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, senderPubKey)
                    val aad = "${envelope.messageId}|${envelope.senderId}"
                    sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) }
                        ?: return null
                } else {
                    envelope.bodyText
                }

                val inner = MeshProtocol.decodeGroupMessageInner(plainInnerJson) ?: return null
                val now = envelope.timestampEpochMs
                val targetGroup = chatGroupDao.getGroup(inner.groupId)
                if (targetGroup == null) {
                    val fallbackMembers = inner.membersJson.takeIf { it.isNotBlank() } ?: MeshProtocol.encodeGroupMembers(
                        listOf(
                            GroupMember(account.userId, account.handle, account.effectiveDisplayName, getMyPublicKeyBase64()),
                            GroupMember(envelope.senderId, senderHandle, senderName, senderPubKey)
                        )
                    )
                    chatGroupDao.upsertGroup(
                        ChatGroupEntity(
                            groupId = inner.groupId,
                            name = inner.groupName,
                            creatorId = envelope.senderId,
                            membersJson = fallbackMembers,
                            createdAtEpochMs = now,
                            updatedAtEpochMs = now
                        )
                    )
                } else {
                    if (inner.membersJson.isNotBlank() && inner.membersJson != targetGroup.membersJson) {
                        chatGroupDao.updateGroupMembers(inner.groupId, inner.membersJson, now)
                    } else {
                        chatGroupDao.touchGroup(inner.groupId, now)
                    }
                }

                if (envelope.chatType == ChatMessageType.SHARED_TRIP && inner.payloadJson.isNotBlank()) {
                    val incomingPlan = MeshProtocol.decodeTripPlan(inner.payloadJson)
                    if (incomingPlan != null &&
                        (targetGroup == null || incomingPlan.updatedAtEpochMs >= targetGroup.tripPlan.updatedAtEpochMs)
                    ) {
                        val materialized = TripMediaStorage.materializePlanMedia(
                            appContext,
                            incomingPlan.copy(groupId = inner.groupId)
                        )
                        chatGroupDao.updateGroupTripPlan(
                            groupId = inner.groupId,
                            tripPlanJson = MeshProtocol.encodeTripPlan(materialized),
                            updatedAt = materialized.updatedAtEpochMs.coerceAtLeast(now)
                        )
                    }
                }

                val msgId = envelope.messageId.ifBlank { UUID.randomUUID().toString() }
                if (groupMessageDao.getMessageById(msgId) == null) {
                    val isCurrentlyOpen = activeGroupId == inner.groupId
                    groupMessageDao.upsertMessage(
                        encryptGroupMessageForStorage(
                            GroupMessageEntity(
                                id = msgId,
                                groupId = inner.groupId,
                                senderId = envelope.senderId,
                                senderName = senderName,
                                senderHandle = senderHandle,
                                direction = MessageDirection.INCOMING,
                                messageType = envelope.chatType,
                                bodyText = inner.bodyText,
                                payloadJson = inner.payloadJson,
                                deliveryStatus = DeliveryStatus.DELIVERED,
                                isRead = isCurrentlyOpen,
                                createdAtEpochMs = now
                            )
                        )
                    )
                    if (!isCurrentlyOpen) {
                        val groupTitle = targetGroup?.name ?: inner.groupName
                        val desc = DayPulseNotificationHelper.describeIncomingChatMessage(
                            senderName = senderName,
                            chatType = envelope.chatType,
                            plainBodyText = inner.bodyText,
                            plainPayloadJson = inner.payloadJson,
                            groupName = groupTitle
                        )
                        val isActivityPayload = envelope.chatType == ChatMessageType.SHARED_TASK ||
                            envelope.chatType == ChatMessageType.SHARED_NOTE ||
                            envelope.chatType == ChatMessageType.FRIEND_REMINDER
                        postRichGroupNotification(
                            groupId = inner.groupId,
                            senderName = senderName,
                            descriptor = desc,
                            useActivitySound = isActivityPayload
                        )
                    } else if (userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) {
                        appScope.launch(Dispatchers.IO) {
                            sendLightweightReceipt(
                                peerId = envelope.senderId,
                                type = MeshEnvelopeType.READ_RECEIPT,
                                messageId = msgId,
                                bodyText = System.currentTimeMillis().toString(),
                                payloadJson = inner.groupId
                            )
                        }
                    }
                    if (viaCloudRelay && !isCurrentlyOpen) {
                        appScope.launch(Dispatchers.IO) {
                            sendLightweightReceipt(
                                peerId = envelope.senderId,
                                type = MeshEnvelopeType.DELIVERY_RECEIPT,
                                messageId = msgId,
                                bodyText = "",
                                payloadJson = inner.groupId
                            )
                        }
                    }
                }

                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = msgId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.GROUP_MESSAGE_EDIT -> {
                val existingFriend = friendDao.getFriend(envelope.senderId)
                val peerPubKey = envelope.senderPublicKey.ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                val rawPayload = if (envelope.isEncrypted) {
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                    val targetIdHint = envelope.messageId.removePrefix("gedit_").substringBeforeLast('_')
                    val aad = "gedit|$targetIdHint|${envelope.senderId}"
                    sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) } ?: return null
                } else {
                    envelope.payloadJson
                }
                val edit = MeshProtocol.decodeChatEdit(rawPayload) ?: return null
                val cleanNew = edit.newBodyText.trim()
                if (cleanNew.isNotEmpty()) {
                    val existingMsg = groupMessageDao.getMessageById(edit.targetMessageId)
                    if (existingMsg != null &&
                        existingMsg.senderId == envelope.senderId &&
                        existingMsg.messageType == ChatMessageType.TEXT
                    ) {
                        groupMessageDao.updateEditedBody(
                            messageId = existingMsg.id,
                            bodyText = ChatAtRestCrypto.encryptField(cleanNew),
                            editedAtEpochMs = edit.editedAtEpochMs
                        )
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.CHAT_EDIT -> {
                val existingFriend = friendDao.getFriend(envelope.senderId)
                val peerPubKey = envelope.senderPublicKey.ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                val rawPayload = if (envelope.isEncrypted) {
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                    val targetIdHint = envelope.messageId.removePrefix("edit_").substringBeforeLast('_')
                    val aad = "edit|$targetIdHint|${envelope.senderId}"
                    sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) } ?: return null
                } else {
                    envelope.payloadJson
                }
                val edit = MeshProtocol.decodeChatEdit(rawPayload) ?: return null
                val cleanNew = edit.newBodyText.trim()
                if (cleanNew.isNotEmpty()) {
                    val existingMsg = chatMessageDao.getMessageById(edit.targetMessageId)
                    if (existingMsg != null &&
                        existingMsg.senderId == envelope.senderId &&
                        existingMsg.messageType == ChatMessageType.TEXT
                    ) {
                        chatMessageDao.updateEditedBody(
                            messageId = existingMsg.id,
                            bodyText = ChatAtRestCrypto.encryptField(cleanNew),
                            editedAtEpochMs = edit.editedAtEpochMs
                        )
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.GROUP_TRIP_UPDATE -> {
                val existingFriend = friendDao.getFriend(envelope.senderId)
                val peerPubKey = envelope.senderPublicKey.ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                val rawPlan = if (envelope.isEncrypted) {
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                    val decoded = sharedKey?.let { key ->
                        // Try matching groupId from existing groups for AAD verification
                        chatGroupDao.getAllGroups().firstNotNullOfOrNull { g ->
                            MeshCryptoEngine.decryptText(envelope.bodyText, key, "trip|${g.groupId}|${envelope.senderId}")
                        }
                    }
                    decoded ?: return null
                } else {
                    envelope.payloadJson
                }
                val trip = MeshProtocol.decodeTripPlan(rawPlan) ?: return null
                val existingGroup = chatGroupDao.getGroup(trip.groupId)
                if (existingGroup != null) {
                    val materialized = TripMediaStorage.materializePlanMedia(appContext, trip)
                    chatGroupDao.updateGroupTripPlan(
                        trip.groupId,
                        MeshProtocol.encodeTripPlan(materialized),
                        materialized.updatedAtEpochMs
                    )
                    if (activeGroupId != trip.groupId) {
                        postGroupPushNotification(
                            groupId = trip.groupId,
                            title = "🗺️ ${materialized.tripTitle} • ${existingGroup.name}",
                            body = "$senderName updated the trip plan (${materialized.stops.size} stops). Tap to view & collaborate."
                        )
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.LIVE_LOCATION_UPDATE -> {
                val existingFriend = friendDao.getFriend(envelope.senderId)
                val peerPubKey = envelope.senderPublicKey.ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                val rawUpdate = if (envelope.isEncrypted) {
                    val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                    val targetIdHint = envelope.messageId.removePrefix("locupd_").substringBeforeLast('_')
                    val aad = "locupd|$targetIdHint|${envelope.senderId}"
                    sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) } ?: return null
                } else {
                    envelope.payloadJson
                }
                val upd = MeshProtocol.decodeLiveLocationUpdate(rawUpdate) ?: return null
                if (upd.groupId.isNotBlank()) {
                    val existing = groupMessageDao.getMessageById(upd.targetMessageId)?.let(::decryptGroupMessageFromStorage)
                    if (existing != null && existing.senderId == envelope.senderId && existing.messageType == ChatMessageType.SHARED_LOCATION) {
                        val oldLoc = MeshProtocol.decodeSharedLocation(existing.payloadJson)
                        val updatedLoc = (oldLoc ?: SharedLocationPayload(upd.latitude, upd.longitude, isLive = true)).copy(
                            latitude = upd.latitude,
                            longitude = upd.longitude,
                            lastUpdatedEpochMs = upd.updatedAtEpochMs,
                            isStopped = upd.isStopped,
                            expiresAtEpochMs = if (upd.isStopped) upd.updatedAtEpochMs else (oldLoc?.expiresAtEpochMs ?: 0L)
                        )
                        val newBody = if (upd.isStopped) {
                            "📍 ${updatedLoc.label.ifBlank { "Live Location" }} (Live sharing ended)"
                        } else {
                            "🔴 Live Location: ${updatedLoc.label.ifBlank { "Live Location" }} (${MeshProtocol.formatCoordinates(upd.latitude, upd.longitude)})"
                        }
                        groupMessageDao.updateMessagePayload(
                            messageId = existing.id,
                            bodyText = ChatAtRestCrypto.encryptField(newBody),
                            payloadJson = ChatAtRestCrypto.encryptField(MeshProtocol.encodeSharedLocation(updatedLoc))
                        )
                    }
                } else {
                    val existing = chatMessageDao.getMessageById(upd.targetMessageId)?.let(::decryptMessageFromStorage)
                    if (existing != null && existing.senderId == envelope.senderId && existing.messageType == ChatMessageType.SHARED_LOCATION) {
                        val oldLoc = MeshProtocol.decodeSharedLocation(existing.payloadJson)
                        val updatedLoc = (oldLoc ?: SharedLocationPayload(upd.latitude, upd.longitude, isLive = true)).copy(
                            latitude = upd.latitude,
                            longitude = upd.longitude,
                            lastUpdatedEpochMs = upd.updatedAtEpochMs,
                            isStopped = upd.isStopped,
                            expiresAtEpochMs = if (upd.isStopped) upd.updatedAtEpochMs else (oldLoc?.expiresAtEpochMs ?: 0L)
                        )
                        val newBody = if (upd.isStopped) {
                            "📍 ${updatedLoc.label.ifBlank { "Live Location" }} (Live sharing ended)"
                        } else {
                            "🔴 Live Location: ${updatedLoc.label.ifBlank { "Live Location" }} (${MeshProtocol.formatCoordinates(upd.latitude, upd.longitude)})"
                        }
                        chatMessageDao.updateMessagePayload(
                            messageId = existing.id,
                            bodyText = ChatAtRestCrypto.encryptField(newBody),
                            payloadJson = ChatAtRestCrypto.encryptField(MeshProtocol.encodeSharedLocation(updatedLoc))
                        )
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.GROUP_MEDIA_TRANSFER -> {
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.CHAT_MESSAGE -> {
                // Ensure sender exists in friends table to satisfy FK
                val existingFriend = friendDao.getFriend(envelope.senderId)
                if (existingFriend == null) {
                    friendDao.upsertFriend(
                        FriendEntity(
                            peerId = envelope.senderId,
                            handle = senderHandle,
                            displayName = senderName,
                            status = FriendStatus.ACCEPTED,
                            publicKeyBase64 = envelope.senderPublicKey,
                            lastTransport = transport.name,
                            lastHost = peer.host,
                            lastPort = peer.port,
                            bluetoothAddress = peer.bluetoothAddress
                        )
                    )
                } else {
                    friendDao.updatePeerEndpoint(
                        peerId = existingFriend.peerId,
                        transport = transport.name,
                        host = peer.host ?: existingFriend.lastHost,
                        port = peer.port ?: existingFriend.lastPort,
                        btAddress = peer.bluetoothAddress ?: existingFriend.bluetoothAddress
                    )
                    if (envelope.senderPublicKey.isNotBlank()) {
                        friendDao.updatePeerPublicKey(existingFriend.peerId, envelope.senderPublicKey)
                    }
                }

                // Deduplicate by messageId
                if (chatMessageDao.getMessageById(envelope.messageId) == null) {
                    // Decrypt in-transit E2EE envelope if encrypted
                    val (plainBodyText, plainPayloadJson) = if (envelope.isEncrypted) {
                        val peerPubKey = envelope.senderPublicKey.ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                        val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
                        val aad = "${envelope.messageId}|${envelope.senderId}"
                        val decryptedInner = sharedKey?.let { MeshCryptoEngine.decryptText(envelope.bodyText, it, aad) }
                        val decodedPair = decryptedInner?.let { MeshProtocol.decodeInnerChatPayload(it) }
                            ?: return null // Reject tampered / unauthenticated ciphertext
                        decodedPair
                    } else {
                        envelope.bodyText to envelope.payloadJson
                    }

                    val isCurrentlyOpen = activeChatPeerId == envelope.senderId
                    val isVipPartner = existingFriend?.isVip == true
                    var resolvedActionState = MessageActionState.NONE

                    if (isVipPartner) {
                        when (envelope.chatType) {
                            ChatMessageType.SHARED_TASK -> {
                                if (importTaskFromPayloadJson(plainPayloadJson)) {
                                    resolvedActionState = MessageActionState.AUTO_ADDED
                                }
                            }
                            ChatMessageType.FRIEND_REMINDER -> {
                                if (scheduleFriendReminderFromPayloadJson(plainPayloadJson, senderName)) {
                                    resolvedActionState = MessageActionState.AUTO_ADDED
                                }
                            }
                            else -> Unit
                        }
                    }

                    chatMessageDao.upsertMessage(
                        encryptMessageForStorage(
                            ChatMessageEntity(
                                id = envelope.messageId.ifBlank { UUID.randomUUID().toString() },
                                peerId = envelope.senderId,
                                senderId = envelope.senderId,
                                direction = MessageDirection.INCOMING,
                                messageType = envelope.chatType,
                                bodyText = plainBodyText,
                                payloadJson = plainPayloadJson,
                                deliveryStatus = DeliveryStatus.DELIVERED,
                                actionState = resolvedActionState,
                                isRead = isCurrentlyOpen,
                                createdAtEpochMs = envelope.timestampEpochMs
                            )
                        )
                    )

                    if (!isCurrentlyOpen) {
                        val desc = DayPulseNotificationHelper.describeIncomingChatMessage(
                            senderName = senderName,
                            chatType = envelope.chatType,
                            plainBodyText = plainBodyText,
                            plainPayloadJson = plainPayloadJson,
                            actionState = resolvedActionState
                        )
                        val isActivityPayload = envelope.chatType == ChatMessageType.SHARED_TASK ||
                            envelope.chatType == ChatMessageType.SHARED_NOTE ||
                            envelope.chatType == ChatMessageType.FRIEND_REMINDER
                        postRichPeerNotification(
                            peerId = envelope.senderId,
                            senderName = senderName,
                            descriptor = desc,
                            useActivitySound = isActivityPayload
                        )
                        if (viaCloudRelay) {
                            val deliveredMsgId = envelope.messageId
                            appScope.launch(Dispatchers.IO) {
                                sendLightweightReceipt(
                                    peerId = envelope.senderId,
                                    type = MeshEnvelopeType.DELIVERY_RECEIPT,
                                    messageId = deliveredMsgId,
                                    bodyText = "",
                                    payloadJson = ""
                                )
                            }
                        }
                    } else if (userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) {
                        val readMsgId = envelope.messageId
                        appScope.launch(Dispatchers.IO) {
                            sendLightweightReceipt(
                                peerId = envelope.senderId,
                                type = MeshEnvelopeType.READ_RECEIPT,
                                messageId = readMsgId,
                                bodyText = System.currentTimeMillis().toString(),
                                payloadJson = ""
                            )
                        }
                    }
                }
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.MEDIA_TRANSFER -> {
                // Binary media transfers arrive via handleIncomingMediaEnvelope; acknowledge cleanly if ever hit directly
                return buildEnvelope(
                    type = MeshEnvelopeType.ACK,
                    messageId = envelope.messageId,
                    targetPeerId = envelope.senderId
                )
            }

            MeshEnvelopeType.CALL_OFFER -> {
                val signal = MeshProtocol.decodeCallSignal(envelope.payloadJson)
                    ?: return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
                if (_activeCall.value.phase != CallPhase.IDLE) {
                    return buildEnvelope(
                        type = MeshEnvelopeType.CALL_BUSY,
                        messageId = signal.callId,
                        targetPeerId = envelope.senderId
                    )
                }
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && envelope.senderPublicKey.isNotBlank() && existing.publicKeyBase64 != envelope.senderPublicKey) {
                    friendDao.updatePeerPublicKey(existing.peerId, envelope.senderPublicKey)
                }
                val peerPubKey = envelope.senderPublicKey.ifBlank { existing?.publicKeyBase64.orEmpty() }
                val arrivedViaWifi = !remoteHost.isNullOrBlank() && btAddress.isNullOrBlank()
                val effectiveTransport = when {
                    signal.transport == "CLOUD" && cloudRelayTransport.isConfigured -> "CLOUD"
                    arrivedViaWifi && signal.transport == "WIFI" && wifiTransport.isWifiConnected() -> "WIFI"
                    else -> "BLUETOOTH"
                }
                val effectiveIsVideo = signal.isVideo && (effectiveTransport == "WIFI" || effectiveTransport == "CLOUD")

                pendingIncomingHost = if (effectiveTransport == "WIFI") remoteHost else null
                pendingIncomingUdpPort = if (effectiveTransport == "WIFI") signal.udpAudioPort else 0
                pendingIncomingTransport = effectiveTransport
                pendingIncomingBtAddress = btAddress ?: peer.bluetoothAddress ?: existing?.bluetoothAddress
                pendingIncomingPeerPubKey = peerPubKey
                pendingIncomingIsVideo = effectiveIsVideo
                pendingIncomingVideoPort = if (effectiveTransport == "WIFI" && effectiveIsVideo) signal.tcpVideoPort else 0

                val transportLabel = when {
                    effectiveTransport == "CLOUD" && effectiveIsVideo -> "PC Cloud Video"
                    effectiveTransport == "CLOUD" -> "PC Cloud Audio"
                    effectiveIsVideo -> "Wi-Fi Video"
                    effectiveTransport == "WIFI" -> "Wi-Fi UDP"
                    else -> "Bluetooth Audio"
                }
                _activeCall.value = ActiveCallState(
                    callId = signal.callId,
                    peerId = envelope.senderId,
                    peerName = existing?.displayName ?: senderName,
                    peerHandle = existing?.handle ?: senderHandle,
                    phase = CallPhase.INCOMING_RINGING,
                    isVideoCall = effectiveIsVideo,
                    transportLabel = transportLabel,
                    isEncrypted = peerPubKey.isNotBlank(),
                    statusNote = if (effectiveIsVideo) "Incoming video call ($transportLabel)" else "Incoming voice call ($transportLabel)"
                )
                val sounds = userPreferences.settings.value.notificationSounds
                val callToneUri = NotificationSoundManager.resolveCallRingtoneUri(appContext, sounds)
                voiceCallEngine.startIncomingRingtone(
                    customRingtoneUri = callToneUri,
                    silent = callToneUri == null
                )
                postIncomingCallNotification(
                    peerId = envelope.senderId,
                    callerName = existing?.displayName ?: senderName,
                    transportLabel = transportLabel,
                    isVideo = effectiveIsVideo
                )
                scheduleCallTimeout(signal.callId, "Missed call")
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = signal.callId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.CALL_ACCEPT -> {
                val signal = MeshProtocol.decodeCallSignal(envelope.payloadJson)
                    ?: return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
                val current = _activeCall.value
                if (current.callId != signal.callId || current.phase != CallPhase.OUTGOING_RINGING) {
                    return buildEnvelope(MeshEnvelopeType.ACK, messageId = signal.callId, targetPeerId = envelope.senderId)
                }
                cancelCallTimeout()
                val existing = friendDao.getFriend(envelope.senderId)
                if (existing != null && envelope.senderPublicKey.isNotBlank() && existing.publicKeyBase64 != envelope.senderPublicKey) {
                    friendDao.updatePeerPublicKey(existing.peerId, envelope.senderPublicKey)
                }
                val peerPubKey = envelope.senderPublicKey.ifBlank { existing?.publicKeyBase64.orEmpty() }
                val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)

                if (signal.transport == "WIFI" && signal.udpAudioPort > 0 && !remoteHost.isNullOrBlank()) {
                    val targetHost = remoteHost
                    val isVideo = current.isVideoCall && signal.isVideo
                    val defaultSpeaker = isVideo && !voiceCallEngine.hasExternalHeadsetConnected()
                    voiceCallEngine.setSpeakerphone(defaultSpeaker)
                    val started = voiceCallEngine.startWifiUdpAudio(
                        callId = signal.callId,
                        remoteHost = targetHost,
                        remotePort = signal.udpAudioPort,
                        aesKey = sharedKey,
                        onFatalError = { reason -> finishCallWithBanner(reason) }
                    )
                    if (started) {
                        _activeCall.value = current.copy(
                            phase = CallPhase.ACTIVE,
                            isVideoCall = isVideo,
                            transportLabel = if (isVideo) "Wi-Fi Video" else "Wi-Fi UDP",
                            isEncrypted = sharedKey != null,
                            isSpeakerOn = voiceCallEngine.isSpeakerOn,
                            audioRouteLabel = voiceCallEngine.activeAudioRouteLabel,
                            connectedAtEpochMs = System.currentTimeMillis(),
                            statusNote = "Connected"
                        )
                        if (isVideo) {
                            videoCallEngine.startAsServer(signal.callId, sharedKey)
                        }
                    }
                } else if (signal.transport == "CLOUD" && cloudRelayTransport.isConfigured) {
                    val isVideo = current.isVideoCall && signal.isVideo
                    val baseUrl = cloudRelayTransport.activeServerBaseUrl
                    val passcode = cloudRelayTransport.activePasscode
                    val myUserId = userPreferences.settings.value.account.userId.ifBlank { "caller" }
                    val defaultSpeaker = isVideo && !voiceCallEngine.hasExternalHeadsetConnected()
                    voiceCallEngine.setSpeakerphone(defaultSpeaker)
                    _activeCall.value = current.copy(
                        phase = CallPhase.CONNECTING,
                        isVideoCall = isVideo,
                        transportLabel = if (isVideo) "PC Cloud Video" else "PC Cloud Audio",
                        isEncrypted = sharedKey != null,
                        isSpeakerOn = voiceCallEngine.isSpeakerOn,
                        audioRouteLabel = voiceCallEngine.activeAudioRouteLabel,
                        statusNote = "Connecting via PC Cloud..."
                    )
                    val started = voiceCallEngine.startCloudRelayAudio(
                        callId = signal.callId,
                        serverBaseUrl = baseUrl,
                        passcode = passcode,
                        userId = myUserId,
                        aesKey = sharedKey,
                        onConnected = { connectedLabel ->
                            val cur = _activeCall.value
                            if (cur.callId == signal.callId) {
                                _activeCall.value = cur.copy(
                                    phase = CallPhase.ACTIVE,
                                    transportLabel = if (isVideo) "PC Cloud Video" else connectedLabel,
                                    connectedAtEpochMs = System.currentTimeMillis(),
                                    statusNote = "Connected"
                                )
                            }
                        },
                        onDisconnected = { reason ->
                            if (_activeCall.value.callId == signal.callId) {
                                finishCallWithBanner(reason)
                            }
                        }
                    )
                    if (started && isVideo) {
                        videoCallEngine.startCloudRelayVideo(
                            callId = signal.callId,
                            serverBaseUrl = baseUrl,
                            passcode = passcode,
                            userId = myUserId,
                            aesKey = sharedKey
                        )
                    }
                } else {
                    val fallbackBt = btAddress ?: peer.bluetoothAddress ?: existing?.bluetoothAddress
                    val initialLabel = if (signal.btL2capPsm > 0) "Bluetooth LE Audio" else "Bluetooth RFCOMM"
                    _activeCall.value = current.copy(
                        phase = CallPhase.CONNECTING,
                        isVideoCall = false,
                        transportLabel = initialLabel,
                        isEncrypted = sharedKey != null,
                        statusNote = "Connecting Bluetooth audio..."
                    )
                    // Launch async so CALL_ACCEPT ACK finishes over BLE GATT before L2CAP opens
                    appScope.launch(Dispatchers.IO) {
                        val bleDevice = bluetoothTransport.resolveLiveBleDeviceForPeer(
                            peerId = envelope.senderId,
                            fallbackBtAddress = fallbackBt,
                            forceFreshScan = false
                        )
                        val classicAddr = bluetoothTransport.resolveClassicAddressForPeer(
                            peerId = envelope.senderId,
                            fallbackBtAddress = fallbackBt
                        )
                        if (_activeCall.value.callId != signal.callId) return@launch
                        voiceCallEngine.startBluetoothAudioClient(
                            callId = signal.callId,
                            bleDevice = bleDevice,
                            l2capPsm = signal.btL2capPsm,
                            classicAddress = classicAddr,
                            aesKey = sharedKey,
                            refreshBleDevice = {
                                bluetoothTransport.resolveLiveBleDeviceForPeer(
                                    peerId = envelope.senderId,
                                    fallbackBtAddress = fallbackBt,
                                    forceFreshScan = true
                                )
                            },
                            onConnected = { connectedLabel ->
                                val cur = _activeCall.value
                                if (cur.callId == signal.callId) {
                                    _activeCall.value = cur.copy(
                                        phase = CallPhase.ACTIVE,
                                        transportLabel = connectedLabel,
                                        connectedAtEpochMs = System.currentTimeMillis(),
                                        statusNote = "Connected"
                                    )
                                }
                            },
                            onDisconnected = { reason ->
                                if (_activeCall.value.callId == signal.callId) {
                                    finishCallWithBanner(reason)
                                }
                            }
                        )
                    }
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = signal.callId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.CALL_DECLINE -> {
                val signal = MeshProtocol.decodeCallSignal(envelope.payloadJson)
                if (signal == null || _activeCall.value.callId == signal.callId) {
                    finishCallWithBanner("Call declined")
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.CALL_END -> {
                val signal = MeshProtocol.decodeCallSignal(envelope.payloadJson)
                if (signal == null || _activeCall.value.callId == signal.callId) {
                    finishCallWithBanner("Call ended")
                }
                return buildEnvelope(MeshEnvelopeType.ACK, messageId = envelope.messageId, targetPeerId = envelope.senderId)
            }

            MeshEnvelopeType.CALL_BUSY -> {
                if (_activeCall.value.peerId == envelope.senderId) {
                    finishCallWithBanner("User is busy")
                }
                return null
            }

            MeshEnvelopeType.DELIVERY_RECEIPT -> {
                val targetMid = envelope.messageId
                val targetGid = envelope.payloadJson.trim()
                if (targetMid.isNotBlank()) {
                    if (targetGid.isNotBlank()) {
                        groupMessageDao.markGroupMessageDeliveredIfNotRead(targetMid)
                    } else {
                        chatMessageDao.markMessageDeliveredIfNotRead(targetMid)
                    }
                }
                return null
            }

            MeshEnvelopeType.READ_RECEIPT -> {
                // Reciprocal privacy: only record read receipts if I also have Read Receipts enabled
                if (userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) {
                    val upToMs = envelope.bodyText.toLongOrNull() ?: envelope.timestampEpochMs
                    val targetGid = envelope.payloadJson.trim()
                    if (targetGid.isNotBlank()) {
                        groupMessageDao.markOutgoingGroupReadUpTo(targetGid, upToMs)
                    } else {
                        chatMessageDao.markOutgoingReadUpTo(envelope.senderId, upToMs)
                        if (envelope.messageId.isNotBlank()) {
                            chatMessageDao.markMessageRead(envelope.messageId)
                        }
                    }
                }
                return null
            }

            MeshEnvelopeType.PRIVACY_PREF -> {
                val peerAllowsLastSeen = envelope.bodyText.trim() != "0"
                friendDao.updatePeerShareLastSeen(envelope.senderId, peerAllowsLastSeen)
                return null
            }

            MeshEnvelopeType.ACK -> {
                if (envelope.messageId.isNotBlank()) {
                    chatMessageDao.markMessageDeliveredIfNotRead(envelope.messageId)
                }
                return null
            }
        }
    }

    private suspend fun handleIncomingMediaEnvelope(
        envelope: MeshEnvelope,
        tempWireFile: File,
        remoteHost: String?,
        btAddress: String?,
        viaCloudRelay: Boolean = false
    ): MeshEnvelope? {
        val account = userPreferences.settings.value.account
        if (!account.isSignedIn || envelope.senderId == account.userId) {
            runCatching { tempWireFile.delete() }
            return null
        }

        val transport = when {
            viaCloudRelay -> MeshTransportType.CLOUD_RELAY
            !btAddress.isNullOrBlank() -> MeshTransportType.BLUETOOTH
            else -> MeshTransportType.WIFI
        }
        val senderPort = envelope.senderPort.takeIf { it > 0 }
        val senderHandle = envelope.senderHandle.ifBlank { "@peer" }
        val senderName = envelope.senderName.ifBlank { senderHandle.removePrefix("@") }

        val existingDiscovered = _discoveredPeers.value[envelope.senderId]
        val peer = mergePeer(
            existingDiscovered,
            NearbyPeer(
                peerId = envelope.senderId,
                handle = senderHandle,
                displayName = senderName,
                transport = transport,
                host = remoteHost,
                port = senderPort,
                bluetoothAddress = btAddress
            )
        )
        val mapCopy = _discoveredPeers.value.toMutableMap()
        mapCopy[peer.peerId] = peer
        _discoveredPeers.value = mapCopy

        val isGroupMedia = envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER
        val targetGroupId = if (isGroupMedia) envelope.targetPeerId else ""
        val existingGroup = if (isGroupMedia && targetGroupId.isNotBlank()) {
            chatGroupDao.getGroup(targetGroupId)
        } else null

        val existingFriend = friendDao.getFriend(envelope.senderId)
        if (!isGroupMedia) {
            if (existingFriend == null) {
                friendDao.upsertFriend(
                    FriendEntity(
                        peerId = envelope.senderId,
                        handle = senderHandle,
                        displayName = senderName,
                        status = FriendStatus.ACCEPTED,
                        publicKeyBase64 = envelope.senderPublicKey,
                        lastTransport = peer.transport.name,
                        lastHost = peer.host,
                        lastPort = peer.port,
                        bluetoothAddress = peer.bluetoothAddress
                    )
                )
            } else {
                friendDao.updatePeerEndpoint(
                    peerId = existingFriend.peerId,
                    transport = peer.transport.name,
                    host = peer.host ?: existingFriend.lastHost,
                    port = peer.port ?: existingFriend.lastPort,
                    btAddress = peer.bluetoothAddress ?: existingFriend.bluetoothAddress
                )
                if (envelope.senderPublicKey.isNotBlank()) {
                    friendDao.updatePeerPublicKey(existingFriend.peerId, envelope.senderPublicKey)
                }
            }
        }

        val msgId = envelope.messageId.ifBlank { UUID.randomUUID().toString() }
        val alreadyStored = if (isGroupMedia) {
            groupMessageDao.getMessageById(msgId) != null
        } else {
            chatMessageDao.getMessageById(msgId) != null
        }
        if (alreadyStored) {
            runCatching { tempWireFile.delete() }
            return buildEnvelope(MeshEnvelopeType.ACK, messageId = msgId, targetPeerId = envelope.senderId)
        }

        val outerMeta = MeshProtocol.decodeSharedMedia(envelope.payloadJson)
        var plainTempFile: File = tempWireFile
        var realMeta = outerMeta

        if (envelope.isEncrypted) {
            val memberPubKey = existingGroup?.members
                ?.firstOrNull { it.peerId == envelope.senderId }
                ?.publicKeyBase64.orEmpty()
            val peerPubKey = envelope.senderPublicKey
                .ifBlank { existingFriend?.publicKeyBase64.orEmpty() }
                .ifBlank { memberPubKey }
            val sharedKey = deriveSharedKeyForPeer(envelope.senderId, peerPubKey)
            if (sharedKey == null) {
                runCatching { tempWireFile.delete() }
                return null
            }
            val aad = "${envelope.messageId}|${envelope.senderId}"
            val decryptedMetaJson = outerMeta?.caption
                ?.takeIf { it.isNotBlank() }
                ?.let { MeshCryptoEngine.decryptText(it, sharedKey, aad) }
            val fallbackBodyMeta: com.daypulse.app.data.model.SharedMediaPayload? =
                if (decryptedMetaJson == null && envelope.bodyText.isNotBlank()) {
                    val plainBody = MeshCryptoEngine.decryptText(envelope.bodyText, sharedKey, aad)
                    val inner = plainBody?.let { MeshProtocol.decodeInnerChatPayload(it) }
                    inner?.second?.let { MeshProtocol.decodeSharedMedia(it) }
                        ?: plainBody?.let { MeshProtocol.decodeSharedMedia(it) }
                } else {
                    null
                }
            realMeta = decryptedMetaJson?.let { MeshProtocol.decodeSharedMedia(it) }
                ?: fallbackBodyMeta
                ?: outerMeta

            val decryptedFile = ChatMediaStorage.createTempTransferFile(appContext, "dec_${msgId.take(8)}")
            val decOk = runCatching {
                FileInputStream(tempWireFile).use { input ->
                    FileOutputStream(decryptedFile).use { out ->
                        MeshCryptoEngine.decryptStream(input, out, sharedKey)
                    }
                }
            }.getOrDefault(false)
            runCatching { tempWireFile.delete() }
            if (!decOk) {
                runCatching { decryptedFile.delete() }
                return null
            }
            plainTempFile = decryptedFile
        }

        val fileName = realMeta?.fileName?.takeIf { it.isNotBlank() && it != "encrypted.dpe" } ?: "attachment.bin"
        val rawMime = realMeta?.mimeType.orEmpty()
        val mimeType = if (rawMime.isBlank() || rawMime.equals("application/octet-stream", ignoreCase = true)) {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: rawMime.ifBlank { "application/octet-stream" }
        } else {
            rawMime
        }
        val sealedPair = ChatMediaStorage.sealIncomingPlainFileAtRest(
            context = appContext,
            plainTempFile = plainTempFile,
            messageId = msgId,
            originalFileName = fileName
        ) ?: return null
        val (encryptedAtRestFile, plainByteSize) = sealedPair

        val resolvedType = when (envelope.chatType) {
            ChatMessageType.SHARED_IMAGE,
            ChatMessageType.SHARED_VIDEO,
            ChatMessageType.SHARED_FILE,
            ChatMessageType.SHARED_VOICE_NOTE -> envelope.chatType
            else -> ChatMediaStorage.classifyMessageType(mimeType, fileName)
        }

        var thumbPath = ""
        var durationMs = realMeta?.durationMs ?: 0L
        if (resolvedType == ChatMessageType.SHARED_VIDEO) {
            val (tPath, dur) = ChatMediaStorage.generateVideoThumbnailAndDuration(appContext, encryptedAtRestFile, msgId)
            thumbPath = tPath
            if (dur > 0L) durationMs = dur
        } else if (resolvedType == ChatMessageType.SHARED_VOICE_NOTE && durationMs <= 0L) {
            durationMs = ChatMediaStorage.extractMediaDurationMs(appContext, encryptedAtRestFile)
        }

        val finalMeta = (realMeta ?: com.daypulse.app.data.model.SharedMediaPayload(
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = plainByteSize
        )).copy(
            fileName = fileName,
            mimeType = mimeType,
            fileSizeBytes = plainByteSize,
            localPath = encryptedAtRestFile.absolutePath,
            thumbnailPath = thumbPath,
            durationMs = durationMs
        )

        val bodySummary = when (resolvedType) {
            ChatMessageType.SHARED_IMAGE -> if (finalMeta.isGif) "GIF: $fileName" else "Photo: $fileName"
            ChatMessageType.SHARED_VIDEO -> "Video: $fileName"
            ChatMessageType.SHARED_VOICE_NOTE -> "Voice Note (${MeshProtocol.formatDuration(durationMs)})"
            else -> "File: $fileName"
        }

        if (isGroupMedia && targetGroupId.isNotBlank()) {
            if (existingGroup == null) {
                chatGroupDao.upsertGroup(
                    ChatGroupEntity(
                        groupId = targetGroupId,
                        name = "Group Chat",
                        creatorId = envelope.senderId,
                        membersJson = MeshProtocol.encodeGroupMembers(
                            listOf(
                                GroupMember(account.userId, account.handle, account.effectiveDisplayName, getMyPublicKeyBase64()),
                                GroupMember(envelope.senderId, senderHandle, senderName, envelope.senderPublicKey)
                            )
                        ),
                        createdAtEpochMs = envelope.timestampEpochMs,
                        updatedAtEpochMs = envelope.timestampEpochMs
                    )
                )
            } else {
                chatGroupDao.touchGroup(targetGroupId, envelope.timestampEpochMs)
            }
            val isCurrentlyOpen = activeGroupId == targetGroupId
            groupMessageDao.upsertMessage(
                encryptGroupMessageForStorage(
                    GroupMessageEntity(
                        id = msgId,
                        groupId = targetGroupId,
                        senderId = envelope.senderId,
                        senderName = senderName,
                        senderHandle = senderHandle,
                        direction = MessageDirection.INCOMING,
                        messageType = resolvedType,
                        bodyText = bodySummary,
                        payloadJson = MeshProtocol.encodeSharedMedia(finalMeta),
                        deliveryStatus = DeliveryStatus.DELIVERED,
                        isRead = isCurrentlyOpen,
                        createdAtEpochMs = envelope.timestampEpochMs
                    )
                )
            )
            if (!isCurrentlyOpen) {
                val groupName = existingGroup?.name ?: "Group Chat"
                val desc = DayPulseNotificationHelper.describeIncomingMedia(
                    senderName = senderName,
                    mediaType = resolvedType,
                    meta = finalMeta,
                    groupName = groupName
                )
                postRichGroupNotification(
                    groupId = targetGroupId,
                    senderName = senderName,
                    descriptor = desc
                )
            }
            return buildEnvelope(
                type = MeshEnvelopeType.ACK,
                messageId = msgId,
                targetPeerId = envelope.senderId
            )
        }

        val isCurrentlyOpen = activeChatPeerId == envelope.senderId
        chatMessageDao.upsertMessage(
            encryptMessageForStorage(
                ChatMessageEntity(
                    id = msgId,
                    peerId = envelope.senderId,
                    senderId = envelope.senderId,
                    direction = MessageDirection.INCOMING,
                    messageType = resolvedType,
                    bodyText = bodySummary,
                    payloadJson = MeshProtocol.encodeSharedMedia(finalMeta),
                    deliveryStatus = DeliveryStatus.DELIVERED,
                    isRead = isCurrentlyOpen,
                    createdAtEpochMs = envelope.timestampEpochMs
                )
            )
        )

        if (!isCurrentlyOpen) {
            val desc = DayPulseNotificationHelper.describeIncomingMedia(
                senderName = senderName,
                mediaType = resolvedType,
                meta = finalMeta
            )
            postRichPeerNotification(
                peerId = envelope.senderId,
                senderName = senderName,
                descriptor = desc
            )
            if (viaCloudRelay) {
                appScope.launch(Dispatchers.IO) {
                    sendLightweightReceipt(
                        peerId = envelope.senderId,
                        type = MeshEnvelopeType.DELIVERY_RECEIPT,
                        messageId = msgId,
                        bodyText = "",
                        payloadJson = ""
                    )
                }
            }
        } else if (userPreferences.settings.value.chatPrivacy.readReceiptsEnabled) {
            appScope.launch(Dispatchers.IO) {
                sendLightweightReceipt(
                    peerId = envelope.senderId,
                    type = MeshEnvelopeType.READ_RECEIPT,
                    messageId = msgId,
                    bodyText = System.currentTimeMillis().toString(),
                    payloadJson = ""
                )
            }
        }

        return buildEnvelope(
            type = MeshEnvelopeType.ACK,
            messageId = msgId,
            targetPeerId = envelope.senderId
        )
    }

    private suspend fun flushPendingForPeer(peerId: String) {
        val pending = chatMessageDao.getPendingOutgoingForPeer(peerId).map(::decryptMessageFromStorage)
        for (msg in pending) {
            val isMedia = msg.messageType == ChatMessageType.SHARED_IMAGE ||
                msg.messageType == ChatMessageType.SHARED_VIDEO ||
                msg.messageType == ChatMessageType.SHARED_FILE ||
                msg.messageType == ChatMessageType.SHARED_VOICE_NOTE
            val reply = if (isMedia) {
                val meta = MeshProtocol.decodeSharedMedia(msg.payloadJson)
                val file = meta?.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                if (meta != null && file != null && file.exists()) {
                    val wireMeta = MeshProtocol.encodeSharedMedia(meta.copy(localPath = "", thumbnailPath = ""))
                    updateTransferProgress(msg.id, 0.02f)
                    try {
                        deliverMediaToFriend(
                            peerId = peerId,
                            messageId = msg.id,
                            chatType = msg.messageType,
                            bodyLabel = msg.bodyText,
                            realWireMetaJson = wireMeta,
                            storedAtRestFile = file
                        ) { p -> updateTransferProgress(msg.id, p) }
                    } finally {
                        clearTransferProgress(msg.id)
                    }
                } else null
            } else {
                val env = buildEncryptedChatEnvelope(
                    peerId = peerId,
                    messageId = msg.id,
                    type = msg.messageType,
                    bodyText = msg.bodyText,
                    payloadJson = msg.payloadJson
                )
                deliverToFriend(peerId, env)
            }
            if (reply?.envelopeType == MeshEnvelopeType.ACK) {
                chatMessageDao.updateDeliveryStatus(msg.id, DeliveryStatus.DELIVERED)
            } else if (reply != null) {
                chatMessageDao.updateDeliveryStatus(msg.id, DeliveryStatus.SENT)
            }
        }

        // Also flush any pending outgoing group messages waiting for this peer to reconnect!
        flushPendingGroupMessagesForPeer(peerId)
    }

    private suspend fun flushPendingGroupMessagesForPeer(peerId: String) {
        val pendingGroupMsgs = groupMessageDao.getAllPendingOutgoingGroupMessages()
            .map(::decryptGroupMessageFromStorage)
            .filter { peerId in it.pendingRecipients }
        if (pendingGroupMsgs.isEmpty()) return

        for (msg in pendingGroupMsgs) {
            val group = chatGroupDao.getGroup(msg.groupId) ?: continue
            val memberPubKey = group.members.firstOrNull { it.peerId == peerId }?.publicKeyBase64.orEmpty()
            val isMedia = msg.messageType == ChatMessageType.SHARED_IMAGE ||
                msg.messageType == ChatMessageType.SHARED_VIDEO ||
                msg.messageType == ChatMessageType.SHARED_FILE ||
                msg.messageType == ChatMessageType.SHARED_VOICE_NOTE

            val reply = if (isMedia) {
                val meta = MeshProtocol.decodeSharedMedia(msg.payloadJson)
                val file = meta?.localPath?.takeIf { it.isNotBlank() }?.let { File(it) }
                if (meta != null && file != null && file.exists()) {
                    val wireMeta = MeshProtocol.encodeSharedMedia(meta.copy(localPath = "", thumbnailPath = ""))
                    deliverMediaToFriend(
                        peerId = peerId,
                        messageId = msg.id,
                        chatType = msg.messageType,
                        bodyLabel = msg.bodyText,
                        realWireMetaJson = wireMeta,
                        storedAtRestFile = file,
                        envelopeType = MeshEnvelopeType.GROUP_MEDIA_TRANSFER,
                        overrideTargetId = group.groupId,
                        fallbackPeerPublicKey = memberPubKey,
                        onProgress = {}
                    )
                } else null
            } else {
                val env = buildEncryptedGroupMessageEnvelope(
                    targetPeerId = peerId,
                    fallbackPeerPubKey = memberPubKey,
                    messageId = msg.id,
                    group = group,
                    type = msg.messageType,
                    bodyText = msg.bodyText,
                    payloadJson = msg.payloadJson
                )
                deliverToFriend(peerId, env)
            }

            if (reply != null) {
                val remaining = msg.pendingRecipients - peerId
                val nextStatus = if (remaining.isEmpty()) DeliveryStatus.DELIVERED else DeliveryStatus.SENT
                groupMessageDao.updateDeliveryProgress(msg.id, remaining.joinToString(","), nextStatus)
            }
        }
    }

    private suspend fun deliverMediaToFriend(
        peerId: String,
        messageId: String,
        chatType: ChatMessageType,
        bodyLabel: String,
        realWireMetaJson: String,
        storedAtRestFile: File,
        envelopeType: MeshEnvelopeType = MeshEnvelopeType.MEDIA_TRANSFER,
        overrideTargetId: String? = null,
        fallbackPeerPublicKey: String = "",
        onProgress: (Float) -> Unit
    ): MeshEnvelope? {
        val account = userPreferences.settings.value.account
        val livePeer = _discoveredPeers.value[peerId]
        var friend = friendDao.getFriend(peerId)
        if (friend?.publicKeyBase64.isNullOrBlank() && fallbackPeerPublicKey.isBlank()) {
            exchangeKeyWithFriend(peerId)
            friend = friendDao.getFriend(peerId)
        }

        val host = livePeer?.host ?: friend?.lastHost
        val port = livePeer?.port ?: friend?.lastPort
        val btAddr = livePeer?.bluetoothAddress ?: friend?.bluetoothAddress

        val readablePlain = ChatMediaStorage.obtainReadableFile(appContext, storedAtRestFile.absolutePath)
            ?: return null

        val peerPubKey = friend?.publicKeyBase64?.takeIf { it.isNotBlank() } ?: fallbackPeerPublicKey
        val sharedKey = deriveSharedKeyForPeer(peerId, peerPubKey)
        val effectiveTargetId = overrideTargetId ?: peerId
        var tempE2eeFile: File? = null

        return try {
            val wireFile: File
            val envelope: MeshEnvelope
            if (sharedKey != null) {
                val encTemp = ChatMediaStorage.createTempTransferFile(appContext, "tx_e2ee_${messageId.take(8)}")
                val encOk = FileInputStream(readablePlain).use { input ->
                    FileOutputStream(encTemp).use { out ->
                        MeshCryptoEngine.encryptStream(input, out, sharedKey)
                    }
                }
                if (!encOk) {
                    runCatching { encTemp.delete() }
                    return null
                }
                tempE2eeFile = encTemp
                wireFile = encTemp
                val aad = "$messageId|${account.userId}"
                val encMetaStr = MeshCryptoEngine.encryptText(realWireMetaJson, sharedKey, aad)
                val outerMeta = com.daypulse.app.data.model.SharedMediaPayload(
                    fileName = "encrypted.dpe",
                    mimeType = "application/octet-stream",
                    fileSizeBytes = encTemp.length(),
                    caption = encMetaStr
                )
                envelope = buildEnvelope(
                    type = envelopeType,
                    messageId = messageId,
                    targetPeerId = effectiveTargetId,
                    chatType = chatType,
                    bodyText = "",
                    payloadJson = MeshProtocol.encodeSharedMedia(outerMeta),
                    isEncrypted = true
                )
            } else {
                wireFile = readablePlain
                envelope = buildEnvelope(
                    type = envelopeType,
                    messageId = messageId,
                    targetPeerId = effectiveTargetId,
                    chatType = chatType,
                    bodyText = bodyLabel,
                    payloadJson = realWireMetaJson,
                    isEncrypted = false
                )
            }

            if (wifiTransport.isWifiConnected() && !host.isNullOrBlank() && port != null && port > 0) {
                val wifiReply = wifiTransport.sendMediaEnvelope(host, port, envelope, wireFile, onProgress)
                if (wifiReply != null) return wifiReply
            }
            if (userPreferences.settings.value.cloudRelay.isConfigured) {
                val cloudReply = cloudRelayTransport.sendMediaEnvelope(peerId, envelope, wireFile, onProgress)
                if (cloudReply != null) return cloudReply
            }
            if (bluetoothTransport.isBluetoothEnabled()) {
                val btReply = bluetoothTransport.sendMediaToPeer(
                    peerId = peerId,
                    fallbackBtAddress = btAddr,
                    envelope = envelope,
                    plainReadableFile = readablePlain,
                    e2eeWireFile = wireFile,
                    realMediaPayloadJson = realWireMetaJson,
                    e2eeSharedKey = sharedKey,
                    onProgress = onProgress
                )
                if (btReply != null) return btReply
            }
            null
        } finally {
            runCatching { tempE2eeFile?.delete() }
        }
    }

    private suspend fun deliverToFriend(peerId: String, envelope: MeshEnvelope): MeshEnvelope? {
        val livePeer = _discoveredPeers.value[peerId]
        val friend = friendDao.getFriend(peerId)
        val host = livePeer?.host ?: friend?.lastHost
        val port = livePeer?.port ?: friend?.lastPort
        val btAddr = livePeer?.bluetoothAddress ?: friend?.bluetoothAddress
        return deliverToEndpoint(
            peerId = peerId,
            host = host,
            port = port,
            btAddress = btAddr,
            envelope = envelope
        )
    }

    private suspend fun deliverToEndpoint(
        peerId: String?,
        host: String?,
        port: Int?,
        btAddress: String?,
        envelope: MeshEnvelope
    ): MeshEnvelope? {
        // Priority 1: Direct local Wi-Fi LAN TCP (instant when on same Wi-Fi)
        if (wifiTransport.isWifiConnected() && !host.isNullOrBlank() && port != null && port > 0) {
            val wifiReply = wifiTransport.sendEnvelope(host, port, envelope)
            if (wifiReply != null) return wifiReply
        }
        // Priority 2: Self-hosted Personal Cloud Server (works over 4G/5G, remote Wi-Fi, & offline queuing!)
        val cloudTargetId = peerId ?: envelope.targetPeerId.takeIf { it.isNotBlank() }
        if (userPreferences.settings.value.cloudRelay.isConfigured && !cloudTargetId.isNullOrBlank()) {
            val cloudReply = cloudRelayTransport.sendEnvelope(cloudTargetId, envelope)
            if (cloudReply != null) return cloudReply
        }
        // Priority 3: Local Bluetooth (works completely offline with zero Wi-Fi & zero internet!)
        if (bluetoothTransport.isBluetoothEnabled() && (!btAddress.isNullOrBlank() || !peerId.isNullOrBlank())) {
            val btReply = bluetoothTransport.sendEnvelopeToPeer(
                peerId = peerId ?: envelope.targetPeerId.takeIf { it.isNotBlank() },
                fallbackBtAddress = btAddress,
                envelope = envelope
            )
            if (btReply != null) return btReply
        }
        return null
    }

    private suspend fun buildEncryptedChatEnvelope(
        peerId: String,
        messageId: String,
        type: ChatMessageType,
        bodyText: String,
        payloadJson: String
    ): MeshEnvelope {
        val account = userPreferences.settings.value.account
        var friend = friendDao.getFriend(peerId)
        if (friend?.publicKeyBase64.isNullOrBlank()) {
            exchangeKeyWithFriend(peerId)
            friend = friendDao.getFriend(peerId)
        }
        val sharedKey = deriveSharedKeyForPeer(peerId, friend?.publicKeyBase64.orEmpty())
        if (sharedKey != null) {
            val innerJson = MeshProtocol.encodeInnerChatPayload(bodyText, payloadJson)
            val aad = "$messageId|${account.userId}"
            val cipherText = MeshCryptoEngine.encryptText(innerJson, sharedKey, aad)
            return buildEnvelope(
                type = MeshEnvelopeType.CHAT_MESSAGE,
                messageId = messageId,
                targetPeerId = peerId,
                chatType = type,
                bodyText = cipherText,
                payloadJson = "",
                isEncrypted = true
            )
        }
        return buildEnvelope(
            type = MeshEnvelopeType.CHAT_MESSAGE,
            messageId = messageId,
            targetPeerId = peerId,
            chatType = type,
            bodyText = bodyText,
            payloadJson = payloadJson,
            isEncrypted = false
        )
    }

    private fun deriveSharedKeyForPeer(peerId: String, peerPublicKeyBase64: String): ByteArray? {
        if (peerPublicKeyBase64.isBlank()) return null
        val account = userPreferences.settings.value.account
        if (account.userId.isBlank()) return null
        val myKeys = userPreferences.getOrCreateIdentityKeys()
        return MeshCryptoEngine.deriveSharedKey(
            myPrivateKeyBase64 = myKeys.privateKeyBase64,
            peerPublicKeyBase64 = peerPublicKeyBase64,
            myUserId = account.userId,
            peerUserId = peerId
        )
    }

    private fun encryptMessageForStorage(entity: ChatMessageEntity): ChatMessageEntity = entity.copy(
        bodyText = ChatAtRestCrypto.encryptField(entity.bodyText),
        payloadJson = if (entity.payloadJson.isNotEmpty()) {
            ChatAtRestCrypto.encryptField(entity.payloadJson)
        } else {
            ""
        }
    )

    private fun decryptMessageFromStorage(entity: ChatMessageEntity): ChatMessageEntity = entity.copy(
        bodyText = ChatAtRestCrypto.decryptField(entity.bodyText),
        payloadJson = if (entity.payloadJson.isNotEmpty()) {
            ChatAtRestCrypto.decryptField(entity.payloadJson)
        } else {
            ""
        }
    )

    private fun buildEnvelope(
        type: MeshEnvelopeType,
        messageId: String = UUID.randomUUID().toString(),
        targetPeerId: String = "",
        chatType: ChatMessageType = ChatMessageType.TEXT,
        bodyText: String = "",
        payloadJson: String = "",
        isEncrypted: Boolean = false
    ): MeshEnvelope {
        val account = userPreferences.settings.value.account
        val myPublicKey = userPreferences.getOrCreateIdentityKeys().publicKeyBase64
        return MeshEnvelope(
            envelopeType = type,
            messageId = messageId,
            senderId = account.userId,
            senderHandle = account.handle,
            senderName = account.effectiveDisplayName,
            targetPeerId = targetPeerId,
            chatType = chatType,
            bodyText = bodyText,
            payloadJson = payloadJson,
            senderPort = wifiTransport.listeningPort,
            senderPublicKey = myPublicKey,
            isEncrypted = isEncrypted
        )
    }

    private fun postRichPeerNotification(
        peerId: String,
        senderName: String,
        descriptor: DayPulseNotificationHelper.RichContentDescriptor,
        useActivitySound: Boolean = false
    ) {
        if (isAppInForeground) {
            DayPulseNotificationHelper.cancelPeerNotification(appContext, peerId)
            if (activeChatPeerId == peerId) return
            val appLock = userPreferences.settings.value.appLock
            val hideContent = appLock.isChatLocked(peerId)
            val popup = ForegroundChatPopup(
                peerId = peerId,
                senderName = if (hideContent) "Locked Chat" else senderName,
                categoryBadge = if (hideContent) "🔒 Locked Chat" else descriptor.categoryBadge,
                previewText = if (hideContent) "New encrypted message • Tap to unlock" else descriptor.shortPreview,
                accentColorArgb = descriptor.accentColorArgb
            )
            _tilePopupsByPeer.value = _tilePopupsByPeer.value + (peerId to popup)
            _foregroundBannerPopup.value = popup
            return
        }
        val sounds = userPreferences.settings.value.notificationSounds
        NotificationSoundManager.ensureChannels(appContext, sounds)
        val channelId = if (useActivitySound) {
            NotificationSoundManager.activityChannelId(sounds)
        } else {
            NotificationSoundManager.chatChannelId(sounds)
        }
        val notifId = DayPulseNotificationHelper.peerNotificationId(peerId)
        DayPulseNotificationHelper.postChatNotification(
            context = appContext,
            channelId = channelId,
            notifId = notifId,
            senderName = senderName,
            descriptor = descriptor,
            peerId = peerId
        )
    }

    private fun postRichGroupNotification(
        groupId: String,
        senderName: String,
        descriptor: DayPulseNotificationHelper.RichContentDescriptor,
        useActivitySound: Boolean = false
    ) {
        if (isAppInForeground) {
            DayPulseNotificationHelper.cancelGroupNotification(appContext, groupId)
            if (activeGroupId == groupId) return
            val popup = ForegroundChatPopup(
                groupId = groupId,
                senderName = senderName,
                categoryBadge = descriptor.categoryBadge,
                previewText = descriptor.shortPreview,
                accentColorArgb = descriptor.accentColorArgb
            )
            _tilePopupsByGroup.value = _tilePopupsByGroup.value + (groupId to popup)
            _foregroundBannerPopup.value = popup
            return
        }
        val sounds = userPreferences.settings.value.notificationSounds
        NotificationSoundManager.ensureChannels(appContext, sounds)
        val channelId = if (useActivitySound) {
            NotificationSoundManager.activityChannelId(sounds)
        } else {
            NotificationSoundManager.chatChannelId(sounds)
        }
        val notifId = DayPulseNotificationHelper.groupNotificationId(groupId)
        DayPulseNotificationHelper.postChatNotification(
            context = appContext,
            channelId = channelId,
            notifId = notifId,
            senderName = senderName,
            descriptor = descriptor,
            groupId = groupId
        )
    }

    private fun postLocalPushNotification(peerId: String, title: String, body: String) {
        ensureMessageNotificationChannel()
        val senderGuess = title.substringAfter("•", title).trim().ifBlank { "DayPulse" }
        val isVipEvent = title.contains("VIP", ignoreCase = true)
        val badge = when {
            title.contains("Wallpaper", ignoreCase = true) -> "🎨 VIP Wallpaper Sync"
            isVipEvent -> "★ VIP Partner Update"
            title.contains("Request", ignoreCase = true) -> "👋 Friend Request"
            else -> "🔔 Chat Update"
        }
        val accent = if (isVipEvent) 0xFFF59F00.toInt() else 0xFF3B5BDB.toInt()
        postRichPeerNotification(
            peerId = peerId,
            senderName = senderGuess,
            descriptor = DayPulseNotificationHelper.RichContentDescriptor(
                categoryBadge = badge,
                headline = title,
                shortPreview = body,
                expandedPreview = body,
                accentColorArgb = accent
            )
        )
    }

    private fun postGroupPushNotification(groupId: String, title: String, body: String) {
        ensureMessageNotificationChannel()
        val senderGuess = title.substringAfter("•", title).trim().ifBlank { "Group" }
        postRichGroupNotification(
            groupId = groupId,
            senderName = senderGuess,
            descriptor = DayPulseNotificationHelper.RichContentDescriptor(
                categoryBadge = "👥 Group Update",
                headline = title,
                shortPreview = body,
                expandedPreview = body,
                accentColorArgb = 0xFF7950F2.toInt()
            )
        )
    }

    private fun postIncomingCallNotification(
        peerId: String,
        callerName: String,
        transportLabel: String,
        isVideo: Boolean = false
    ) {
        if (!TaskReminderScheduler.canPostNotifications(appContext)) return
        ensureMessageNotificationChannel()

        val openCallIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_INITIAL_TAB, MainActivity.TAB_CHAT)
            putExtra(MainActivity.EXTRA_OPEN_PEER_ID, peerId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            INCOMING_CALL_NOTIF_ID,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val titlePrefix = if (isVideo) "📹 Incoming Video Call" else "📞 Incoming Voice Call"
        val avatar = DayPulseNotificationHelper.createInitialsAvatar(callerName, 0xFF0CA678.toInt())
        val callSounds = userPreferences.settings.value.notificationSounds
        NotificationSoundManager.ensureChannels(appContext, callSounds)
        val callChannelId = NotificationSoundManager.callChannelId(callSounds)
        val notification = NotificationCompat.Builder(appContext, callChannelId)
            .setSmallIcon(R.drawable.ic_notif_daypulse)
            .setLargeIcon(avatar)
            .setColor(0xFF0CA678.toInt())
            .setSubText("🔒 E2EE Call • $transportLabel")
            .setContentTitle("$titlePrefix • $callerName")
            .setContentText("Tap to answer ($transportLabel)")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .build()

        NotificationManagerCompat.from(appContext).notify(INCOMING_CALL_NOTIF_ID, notification)
    }

    private fun cancelIncomingCallNotification() {
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(INCOMING_CALL_NOTIF_ID)
        }
    }

    private fun parseValidIpv4(candidate: String): String? {
        val trimmed = candidate.trim()
        if (trimmed.isBlank()) return null
        val parts = trimmed.split('.')
        if (parts.size != 4) return null
        return if (parts.all { it.toIntOrNull() in 0..255 }) trimmed else null
    }

    private fun refreshStatus() {
        val ip = wifiTransport.getLocalWifiIpAddress()
        val port = wifiTransport.listeningPort
        val wifiConnected = wifiTransport.isRunning && !ip.isNullOrBlank() && port > 0
        val endpoint = if (wifiConnected) "$ip:$port" else ""
        val cloudCfg = userPreferences.settings.value.cloudRelay
        _meshStatus.value = MeshRuntimeStatus(
            wifiActive = wifiTransport.isRunning,
            wifiConnected = wifiConnected,
            wifiEndpoint = endpoint,
            bluetoothActive = bluetoothTransport.isRunning,
            bluetoothEnabled = bluetoothTransport.isBluetoothEnabled(),
            bluetoothAdvertising = bluetoothTransport.isAdvertising,
            bluetoothPermissionGranted = bluetoothTransport.hasBluetoothPermissions(),
            cloudEnabled = cloudCfg.isConfigured,
            cloudConnected = cloudRelayTransport.isConnected,
            cloudUsingBackup = cloudRelayTransport.usingBackupServer,
            cloudStatusNote = cloudRelayTransport.lastError,
            isScanning = scanningActive
        )
    }

    companion object {
        const val CHANNEL_LOCAL_MESSAGES = "daypulse_local_messages"
        private const val INCOMING_CALL_NOTIF_ID = 39_991
    }
}
