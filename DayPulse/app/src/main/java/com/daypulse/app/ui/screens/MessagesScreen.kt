/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.local.ChatGroupEntity
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.NearbyPeer
import com.daypulse.app.data.model.UserAccount
import com.daypulse.app.data.model.VipStatus
import com.daypulse.app.messaging.CloudDirectoryUser
import com.daypulse.app.messaging.ForegroundChatPopup
import com.daypulse.app.messaging.MeshRuntimeStatus
import com.daypulse.app.ui.components.ProfileAvatar
import com.daypulse.app.ui.theme.AmberPaused
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.IndigoPrimary
import com.daypulse.app.ui.theme.RoseEnd
import com.daypulse.app.ui.theme.TealActive

private enum class ChatInternalTab(val label: String) {
    CHATS("Chats"),
    GROUPS("Groups"),
    DISCOVER("Discover")
}

@Composable
fun MessagesScreen(
    account: UserAccount,
    userPhotoPath: String?,
    userInitials: String,
    defaultProfileName: String,
    meshStatus: MeshRuntimeStatus,
    discoveredPeers: List<NearbyPeer>,
    friends: List<FriendEntity>,
    unreadByPeer: Map<String, Int>,
    lockedPeerIds: Set<String> = emptySet(),
    cloudOnlinePeerIds: Set<String> = emptySet(),
    shareLastSeen: Boolean = true,
    groups: List<ChatGroupEntity> = emptyList(),
    unreadByGroup: Map<String, Int> = emptyMap(),
    tilePopupsByPeer: Map<String, ForegroundChatPopup> = emptyMap(),
    tilePopupsByGroup: Map<String, ForegroundChatPopup> = emptyMap(),
    onEditProfilePhoto: () -> Unit = {},
    onSaveAccount: (displayName: String, handle: String) -> Unit,
    onOpenChatSettings: () -> Unit,
    onToggleLocalMesh: (Boolean) -> Unit,
    onScanNearby: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onConnectPeer: (NearbyPeer) -> Unit,
    onConnectByIp: (host: String, port: Int) -> Unit,
    onAcceptFriend: (String) -> Unit,
    onDeclineFriend: (String) -> Unit,
    onClearChat: (FriendEntity) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onOpenChat: (FriendEntity) -> Unit,
    onCreateGroup: (name: String, memberPeerIds: List<String>) -> Unit = { _, _ -> },
    onOpenGroup: (ChatGroupEntity) -> Unit = {},
    onSearchCloudDirectory: (query: String, onResult: (Result<List<CloudDirectoryUser>>) -> Unit) -> Unit = { _, _ -> },
    onConnectCloudUser: (CloudDirectoryUser) -> Unit = {}
) {
    var activeInternalTab by rememberSaveable { mutableStateOf(ChatInternalTab.CHATS) }
    var showManualIpDialog by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showCloudSearchDialog by remember { mutableStateOf(false) }
    var showEnableCloudHintDialog by remember { mutableStateOf(false) }
    var pendingRemoveFriend by remember { mutableStateOf<FriendEntity?>(null) }

    if (!account.isSignedIn) {
        AccountOnboardingView(
            initialName = defaultProfileName,
            initialHandle = account.handle,
            onCreateAccount = onSaveAccount
        )
        return
    }

    val incomingRequests = remember(friends) {
        friends.filter { it.status == FriendStatus.PENDING_INCOMING }
    }
    val acceptedFriends = remember(friends) {
        friends.filter { it.status == FriendStatus.ACCEPTED }
    }
    val outgoingPending = remember(friends) {
        friends.filter { it.status == FriendStatus.PENDING_OUTGOING }
    }
    val knownPeerIds = remember(friends) { friends.map { it.peerId }.toSet() }
    val newNearbyPeers = remember(discoveredPeers, knownPeerIds) {
        discoveredPeers.filter { it.peerId !in knownPeerIds }
    }
    val livePeerMap = remember(discoveredPeers) {
        discoveredPeers.associateBy { it.peerId }
    }

    val directUnreadTotal = remember(acceptedFriends, unreadByPeer) {
        acceptedFriends.sumOf { unreadByPeer[it.peerId] ?: 0 }
    }
    val groupUnreadTotal = remember(groups, unreadByGroup) {
        groups.sumOf { unreadByGroup[it.groupId] ?: 0 }
    }
    val canCreateGroup = acceptedFriends.size >= 2

    val connectionSummary = remember(meshStatus) {
        when {
            meshStatus.cloudEnabled && meshStatus.cloudConnected && meshStatus.cloudUsingBackup -> "Cloud (Backup)" to EmeraldCompleted
            meshStatus.cloudEnabled && meshStatus.cloudConnected -> "PC Cloud" to EmeraldCompleted
            meshStatus.wifiConnected -> "Wi-Fi Ready" to EmeraldCompleted
            meshStatus.bluetoothOnlyMode -> "Bluetooth Ready" to TealActive
            meshStatus.bluetoothActive && meshStatus.bluetoothEnabled -> "BT Ready" to TealActive
            else -> "Offline" to Color(0xFF94A3B8)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean compact header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ProfileAvatar(
                photoPath = userPhotoPath,
                initials = userInitials,
                size = 42.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                showEditBadge = false,
                onClick = onEditProfilePhoto
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DayPulse",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.clickable { activeInternalTab = ChatInternalTab.DISCOVER },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = account.handle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(connectionSummary.second)
                    )
                    Text(
                        text = connectionSummary.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = connectionSummary.second,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
            FilledTonalIconButton(
                onClick = onOpenChatSettings,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Chat settings",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Clean 3-tab internal switcher: Chats | Groups | Discover
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ChatInternalTabButton(
                    label = ChatInternalTab.CHATS.label,
                    selected = activeInternalTab == ChatInternalTab.CHATS,
                    badgeCount = directUnreadTotal,
                    showSubtleDot = false,
                    onClick = { activeInternalTab = ChatInternalTab.CHATS },
                    modifier = Modifier.weight(1f)
                )
                ChatInternalTabButton(
                    label = ChatInternalTab.GROUPS.label,
                    selected = activeInternalTab == ChatInternalTab.GROUPS,
                    badgeCount = groupUnreadTotal,
                    showSubtleDot = false,
                    onClick = { activeInternalTab = ChatInternalTab.GROUPS },
                    modifier = Modifier.weight(1f)
                )
                ChatInternalTabButton(
                    label = ChatInternalTab.DISCOVER.label,
                    selected = activeInternalTab == ChatInternalTab.DISCOVER,
                    badgeCount = incomingRequests.size,
                    showSubtleDot = incomingRequests.isEmpty() && newNearbyPeers.isNotEmpty(),
                    onClick = { activeInternalTab = ChatInternalTab.DISCOVER },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Internal Tab Content
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (activeInternalTab) {
                ChatInternalTab.CHATS -> {
                    if (incomingRequests.isNotEmpty()) {
                        item(key = "pending_req_banner") {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { activeInternalTab = ChatInternalTab.DISCOVER },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PersonAdd,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${incomingRequests.size} new friend request${if (incomingRequests.size > 1) "s" else ""}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "Review",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    if (acceptedFriends.isEmpty()) {
                        item(key = "empty_chats") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forum,
                                        contentDescription = null,
                                        modifier = Modifier.size(38.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "No conversations yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Connect with nearby friends over Wi-Fi, Bluetooth, or PC Cloud to start chatting.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FilledTonalButton(
                                        onClick = { activeInternalTab = ChatInternalTab.DISCOVER },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Find People")
                                    }
                                }
                            }
                        }
                    } else {
                        items(acceptedFriends, key = { "friend_${it.peerId}" }) { friend ->
                            val live = livePeerMap[friend.peerId]
                            val isCloudOnline = friend.peerId in cloudOnlinePeerIds
                            val isOnline = live != null || isCloudOnline
                            val transportLabel = live?.transport?.label ?: if (isCloudOnline) "PC Cloud" else friend.lastTransport
                            val unread = unreadByPeer[friend.peerId] ?: 0
                            val tilePopup = tilePopupsByPeer[friend.peerId]
                            val isLockedChat = friend.peerId in lockedPeerIds
                            val lastSeenLabel = remember(friend.lastSeenEpochMs, friend.peerShareLastSeen, shareLastSeen, isOnline) {
                                if (!isOnline && shareLastSeen && friend.peerShareLastSeen && friend.lastSeenEpochMs > 0L) {
                                    MeshProtocol.formatLastSeen(friend.lastSeenEpochMs)
                                } else ""
                            }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenChat(friend) },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (tilePopup != null) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                                border = BorderStroke(
                                    width = if (tilePopup != null) 1.5.dp else 1.dp,
                                    color = if (tilePopup != null) {
                                        Color(tilePopup.accentColorArgb).copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FriendInitialsCircle(initials = friend.initials, online = isOnline)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = friend.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (friend.isEncrypted) {
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Icon(
                                                        imageVector = Icons.Filled.Lock,
                                                        contentDescription = "End-to-End Encrypted",
                                                        tint = EmeraldCompleted,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = buildString {
                                                    append(friend.handle)
                                                    append(" • ")
                                                    when {
                                                        isLockedChat -> append("Locked chat")
                                                        friend.vipStatus == VipStatus.PENDING_INCOMING -> append("VIP invite pending")
                                                        isOnline -> append("Online ($transportLabel)")
                                                        lastSeenLabel.isNotBlank() -> append(lastSeenLabel)
                                                        else -> append("Offline")
                                                    }
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = when {
                                                    isLockedChat -> MaterialTheme.colorScheme.primary
                                                    friend.vipStatus == VipStatus.PENDING_INCOMING -> AmberPaused
                                                    isOnline -> TealActive
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (tilePopup != null) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = Color(tilePopup.accentColorArgb),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {
                                                Text(
                                                    text = "NEW",
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (unread > 0) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = if (unread > 99) "99+" else unread.toString(),
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { pendingRemoveFriend = friend },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.MoreVert,
                                                contentDescription = "Manage ${friend.displayName}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = tilePopup != null,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        tilePopup?.let { popup ->
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(popup.accentColorArgb).copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, Color(popup.accentColorArgb).copy(alpha = 0.35f))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(popup.accentColorArgb))
                                                    )
                                                    Text(
                                                        text = popup.previewText,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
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

                ChatInternalTab.GROUPS -> {
                    if (canCreateGroup) {
                        item(key = "groups_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${groups.size} group${if (groups.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FilledTonalButton(
                                    onClick = { showCreateGroupDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.GroupAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("New Group", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    if (groups.isEmpty()) {
                        item(key = "empty_groups") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Groups,
                                        contentDescription = null,
                                        tint = TealActive,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "No group chats yet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (canCreateGroup) {
                                            "Start an encrypted group chat to message, share media, and collaborate on a live Trip Planner Map."
                                        } else {
                                            "Connect with at least 2 friends to create an encrypted group chat and shared Trip Planner."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FilledTonalButton(
                                        onClick = {
                                            if (canCreateGroup) showCreateGroupDialog = true
                                            else activeInternalTab = ChatInternalTab.DISCOVER
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (canCreateGroup) Icons.Filled.GroupAdd else Icons.Filled.Radar,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (canCreateGroup) "Create Group" else "Find Friends")
                                    }
                                }
                            }
                        }
                    } else {
                        items(groups, key = { "group_${it.groupId}" }) { group ->
                            val unread = unreadByGroup[group.groupId] ?: 0
                            val tilePopup = tilePopupsByGroup[group.groupId]
                            val members = remember(group.membersJson) { group.members }
                            val onlineCount = remember(members, livePeerMap, account.userId) {
                                members.count { it.peerId != account.userId && livePeerMap.containsKey(it.peerId) }
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenGroup(group) },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (tilePopup != null) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ),
                                border = BorderStroke(
                                    width = if (tilePopup != null) 1.5.dp else 1.dp,
                                    color = if (tilePopup != null) {
                                        Color(tilePopup.accentColorArgb).copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                    }
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(TealActive.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Groups,
                                                contentDescription = null,
                                                tint = TealActive,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = group.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Icon(
                                                    imageVector = Icons.Filled.Lock,
                                                    contentDescription = "End-to-End Encrypted",
                                                    tint = EmeraldCompleted,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${members.size} members" + if (onlineCount > 0) " • $onlineCount online" else " • Encrypted",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (onlineCount > 0) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (tilePopup != null) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = Color(tilePopup.accentColorArgb),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {
                                                Text(
                                                    text = "NEW",
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        if (unread > 0) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = if (unread > 99) "99+" else unread.toString(),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = tilePopup != null,
                                        enter = expandVertically() + fadeIn(),
                                        exit = shrinkVertically() + fadeOut()
                                    ) {
                                        tilePopup?.let { popup ->
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 8.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                color = Color(popup.accentColorArgb).copy(alpha = 0.12f),
                                                border = BorderStroke(1.dp, Color(popup.accentColorArgb).copy(alpha = 0.35f))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(popup.accentColorArgb))
                                                    )
                                                    Text(
                                                        text = "${popup.senderName}: ${popup.previewText}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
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

                ChatInternalTab.DISCOVER -> {
                    // Compact Discovery Action Bar: Scan Nearby | Connect IP | @Find
                    item(key = "discover_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onScanNearby,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                if (meshStatus.isScanning) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (meshStatus.isScanning) "Scanning" else "Scan",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            OutlinedButton(
                                onClick = { showManualIpDialog = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.Lan, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Connect IP", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (meshStatus.cloudEnabled) showCloudSearchDialog = true
                                    else showEnableCloudHintDialog = true
                                },
                                modifier = Modifier.weight(0.9f),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = "Find by @handle", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("@Find", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    // Compact Device Reachability & Mesh Card
                    item(key = "discover_status_card") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Nearby Discovery",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Code ${account.connectCode} • ${account.effectiveDisplayName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Switch(
                                        checked = account.localMeshEnabled,
                                        onCheckedChange = onToggleLocalMesh
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactTransportChip(
                                        icon = Icons.Filled.Wifi,
                                        label = if (meshStatus.wifiConnected) meshStatus.wifiEndpoint else "Wi-Fi Off",
                                        active = meshStatus.wifiConnected
                                    )
                                    CompactTransportChip(
                                        icon = Icons.Filled.Bluetooth,
                                        label = when {
                                            !meshStatus.bluetoothPermissionGranted -> "Grant BT"
                                            !meshStatus.bluetoothEnabled -> "Turn On BT"
                                            meshStatus.bluetoothOnlyMode -> "BT-Only"
                                            meshStatus.bluetoothActive -> "BT Ready"
                                            else -> "BT Idle"
                                        },
                                        active = meshStatus.bluetoothActive && meshStatus.bluetoothEnabled,
                                        onClick = if (!meshStatus.bluetoothPermissionGranted || !meshStatus.bluetoothEnabled) {
                                            onRequestBluetoothPermission
                                        } else null
                                    )
                                    if (meshStatus.cloudEnabled) {
                                        CompactTransportChip(
                                            icon = Icons.Filled.Cloud,
                                            label = if (meshStatus.cloudConnected) "Cloud" else "Cloud...",
                                            active = meshStatus.cloudConnected,
                                            onClick = onOpenChatSettings
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Incoming Friend Requests
                    if (incomingRequests.isNotEmpty()) {
                        item(key = "incoming_req_header") {
                            Text(
                                text = "Friend Requests (${incomingRequests.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(incomingRequests, key = { "req_${it.peerId}" }) { friend ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendInitialsCircle(initials = friend.initials, online = true)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${friend.handle} • via ${friend.lastTransport}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeclineFriend(friend.peerId) }) {
                                        Icon(Icons.Filled.Close, contentDescription = "Decline", tint = RoseEnd)
                                    }
                                    Button(
                                        onClick = { onAcceptFriend(friend.peerId) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Accept")
                                    }
                                }
                            }
                        }
                    }

                    // Nearby DayPulse Users
                    item(key = "nearby_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Nearby DayPulse Users (${newNearbyPeers.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                fontWeight = FontWeight.Bold
                            )
                            if (meshStatus.isScanning) {
                                Text(
                                    text = "Searching Wi-Fi & BT...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealActive
                                )
                            }
                        }
                    }

                    if (newNearbyPeers.isEmpty()) {
                        item(key = "nearby_empty") {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            !account.localMeshEnabled ->
                                                "Nearby discovery is paused. Turn on the switch above to discover nearby Wi-Fi & Bluetooth DayPulse users."
                                            !meshStatus.bluetoothPermissionGranted ->
                                                if (meshStatus.wifiConnected) {
                                                    "Searching on Wi-Fi. Grant Bluetooth permission so nearby phones can also connect over Bluetooth without Wi-Fi."
                                                } else {
                                                    "Wi-Fi is off. Grant Bluetooth permission to discover and chat with nearby DayPulse phones using Bluetooth alone."
                                                }
                                            !meshStatus.bluetoothEnabled ->
                                                if (meshStatus.wifiConnected) {
                                                    "Searching on Wi-Fi. Turn on Bluetooth to discover nearby DayPulse phones when Wi-Fi is unavailable."
                                                } else {
                                                    "Wi-Fi is off. Turn on Bluetooth to discover and chat with nearby DayPulse phones over Bluetooth."
                                                }
                                            meshStatus.bluetoothOnlyMode ->
                                                "Bluetooth-Only Mode active. Open DayPulse on another nearby phone and tap Scan."
                                            else ->
                                                "Your device is searchable on Wi-Fi & Bluetooth. Open DayPulse on another phone and tap Scan, or use @Find for PC Cloud."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (account.localMeshEnabled && (!meshStatus.bluetoothPermissionGranted || !meshStatus.bluetoothEnabled)) {
                                        FilledTonalButton(
                                            onClick = onRequestBluetoothPermission,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                if (!meshStatus.bluetoothPermissionGranted) "Enable Bluetooth Search"
                                                else "Turn On Bluetooth"
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(newNearbyPeers, key = { "peer_${it.peerId}" }) { peer ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendInitialsCircle(
                                        initials = peer.displayName.take(2).uppercase(),
                                        online = true
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${peer.handle} • ${peer.transport.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TealActive
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = { onConnectPeer(peer) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text("Connect")
                                    }
                                }
                            }
                        }
                    }

                    // Pending Outgoing Requests
                    if (outgoingPending.isNotEmpty()) {
                        item(key = "outgoing_header") {
                            Text(
                                text = "Pending Requests Sent (${outgoingPending.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(outgoingPending, key = { "out_${it.peerId}" }) { friend ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendInitialsCircle(initials = friend.initials, online = false)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = friend.displayName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${friend.handle} • Waiting for acceptance",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberPaused
                                        )
                                    }
                                    TextButton(onClick = { onRemoveFriend(friend.peerId) }) {
                                        Text("Cancel", color = RoseEnd)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }

    if (showEnableCloudHintDialog) {
        AlertDialog(
            onDismissRequest = { showEnableCloudHintDialog = false },
            icon = { Icon(Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Enable PC Cloud for @Find") },
            text = {
                Text(
                    text = "Connect to your DayPulse Personal Cloud Server in Chat Settings to search and add friends anywhere by @handle or connect code.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableCloudHintDialog = false
                        onOpenChatSettings()
                    }
                ) {
                    Text("Open Chat Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableCloudHintDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateGroupDialog) {
        var groupName by remember { mutableStateOf("") }
        var selectedPeerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
        var groupError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            },
            title = { Text("Create Group Chat") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = {
                            groupName = it
                            groupError = null
                        },
                        label = { Text("Group Name *") },
                        placeholder = { Text("e.g., Family, Study Squad, Gym") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Select at least 2 friends (${selectedPeerIds.size} selected):",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        acceptedFriends.forEach { friend ->
                            val checked = friend.peerId in selectedPeerIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedPeerIds = if (checked) {
                                            selectedPeerIds - friend.peerId
                                        } else {
                                            selectedPeerIds + friend.peerId
                                        }
                                        groupError = null
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isNowChecked ->
                                        selectedPeerIds = if (isNowChecked) {
                                            selectedPeerIds + friend.peerId
                                        } else {
                                            selectedPeerIds - friend.peerId
                                        }
                                        groupError = null
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = friend.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = friend.handle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (groupError != null) {
                        Text(
                            text = groupError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = RoseEnd
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (groupName.isBlank()) {
                            groupError = "Please enter a group name"
                            return@Button
                        }
                        if (selectedPeerIds.size < 2) {
                            groupError = "Select at least 2 friends"
                            return@Button
                        }
                        showCreateGroupDialog = false
                        onCreateGroup(groupName.trim(), selectedPeerIds.toList())
                    }
                ) {
                    Text("Create Group")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCloudSearchDialog) {
        var searchQuery by remember { mutableStateOf("") }
        var searching by remember { mutableStateOf(false) }
        var results by remember { mutableStateOf<List<CloudDirectoryUser>>(emptyList()) }
        var searchError by remember { mutableStateOf<String?>(null) }
        var hasSearched by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCloudSearchDialog = false },
            icon = { Icon(Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Find Friends on PC Cloud") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("@handle or DP-XXXX") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !searching,
                            onClick = {
                                searching = true
                                searchError = null
                                onSearchCloudDirectory(searchQuery) { res ->
                                    searching = false
                                    hasSearched = true
                                    res.onSuccess { results = it }
                                        .onFailure { searchError = it.message ?: "Search failed" }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (searching) "..." else "Go")
                        }
                    }

                    if (searchError != null) {
                        Text(searchError!!, style = MaterialTheme.typography.bodySmall, color = RoseEnd)
                    } else if (hasSearched && results.isEmpty()) {
                        Text(
                            "No matching accounts registered on your PC server yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        results.forEach { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${user.handle} • ${if (user.online) "Online" else "Offline"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (user.online) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        onConnectCloudUser(user)
                                        showCloudSearchDialog = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("Connect", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCloudSearchDialog = false }) { Text("Close") }
            }
        )
    }

    if (showManualIpDialog) {
        var hostInput by remember { mutableStateOf("") }
        var portInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualIpDialog = false },
            title = { Text("Connect by Local Wi-Fi IP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the Wi-Fi endpoint shown on your friend's Discover card (e.g., 192.168.1.42 and port).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = hostInput,
                        onValueChange = { hostInput = it },
                        label = { Text("Friend's Local IP") },
                        placeholder = { Text("192.168.1.42") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = portInput,
                        onValueChange = { v -> portInput = v.filter { it.isDigit() } },
                        label = { Text("Port") },
                        placeholder = { Text("e.g., 45123") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val port = portInput.toIntOrNull() ?: 0
                        if (hostInput.isNotBlank() && port > 0) {
                            showManualIpDialog = false
                            onConnectByIp(hostInput.trim(), port)
                        }
                    }
                ) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualIpDialog = false }) { Text("Cancel") }
            }
        )
    }

    pendingRemoveFriend?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingRemoveFriend = null },
            title = { Text("Manage ${target.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose whether to clear only the local chat messages & media with ${target.displayName} (${target.handle}), or remove them from your friends list completely.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedButton(
                        onClick = {
                            onClearChat(target)
                            pendingRemoveFriend = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear Chat Only (Keep Friend)")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveFriend(target.peerId)
                        pendingRemoveFriend = null
                    }
                ) {
                    Text("Remove Friend", color = RoseEnd)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveFriend = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChatInternalTabButton(
    label: String,
    selected: Boolean,
    badgeCount: Int,
    showSubtleDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        shadowElevation = if (selected) 1.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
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
            if (badgeCount > 0) {
                Spacer(modifier = Modifier.width(5.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            } else if (showSubtleDot) {
                Spacer(modifier = Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(TealActive)
                )
            }
        }
    }
}

@Composable
private fun CompactTransportChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: (() -> Unit)? = null
) {
    Surface(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        },
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AccountOnboardingView(
    initialName: String,
    initialHandle: String,
    onCreateAccount: (displayName: String, handle: String) -> Unit
) {
    var nameInput by remember { mutableStateOf(initialName) }
    var handleInput by remember { mutableStateOf(initialHandle.removePrefix("@")) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(42.dp)
                )
                Text(
                    text = "Create Your Local Account",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Connect directly with nearby friends over the same Wi-Fi, Bluetooth, or your PC Cloud Server — share tasks, habits, rich-text notes, and send friend reminders.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        errorText = null
                    },
                    label = { Text("Display Name *") },
                    placeholder = { Text("e.g., Alex Morgan") },
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = handleInput,
                    onValueChange = {
                        handleInput = it
                        errorText = null
                    },
                    label = { Text("Username Handle *") },
                    placeholder = { Text("alex") },
                    leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                    supportingText = {
                        val preview = MeshProtocol.normalizeHandle(handleInput)
                        Text(errorText ?: if (preview.isNotEmpty()) "Visible to nearby peers as $preview" else "Letters, numbers, underscores")
                    },
                    isError = errorText != null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (nameInput.isBlank()) {
                            errorText = "Please enter your display name"
                            return@Button
                        }
                        if (MeshProtocol.normalizeHandle(handleInput).isBlank()) {
                            errorText = "Please choose a valid handle"
                            return@Button
                        }
                        onCreateAccount(nameInput.trim(), handleInput.trim())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = "Create Account & Enable Nearby",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FriendInitialsCircle(initials: String, online: Boolean) {
    Box(modifier = Modifier.size(44.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(IndigoPrimary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium,
                color = IndigoPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(12.dp)
                .clip(CircleShape)
                .background(if (online) EmeraldCompleted else Color(0xFF94A3B8))
        )
    }
}

@Composable
internal fun VipPartnerDialog(
    friend: FriendEntity,
    onDismiss: () -> Unit,
    onSendRequest: () -> Unit,
    onAcceptRequest: () -> Unit,
    onDeclineRequest: () -> Unit,
    onRevokeVip: () -> Unit
) {
    when (friend.vipStatus) {
        VipStatus.NONE -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AmberPaused,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("Request VIP Partner?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Send a 2nd-level VIP Partner request to ${friend.displayName} (${friend.handle}).",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Once ${friend.displayName} accepts, tasks and reminders shared between you two will bypass manual acceptance and automatically be added straight to each other's calendar & alerts.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onSendRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPaused,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Send VIP Request", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }

        VipStatus.PENDING_OUTGOING -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.StarBorder,
                        contentDescription = null,
                        tint = AmberPaused,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("VIP Request Pending") },
                text = {
                    Text(
                        text = "Waiting for ${friend.displayName} to accept your VIP Partner request. Once accepted, shared tasks and reminders will auto-add to both calendars.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("OK") }
                },
                dismissButton = {
                    TextButton(onClick = onRevokeVip) {
                        Text("Cancel Request", color = RoseEnd)
                    }
                }
            )
        }

        VipStatus.PENDING_INCOMING -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AmberPaused,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("VIP Partner Request") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${friend.displayName} (${friend.handle}) wants to become VIP Partners with you.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "If you accept, tasks and reminders sent between you and ${friend.displayName} will automatically be added to your calendars without needing manual approval.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onAcceptRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AmberPaused,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("Accept VIP", fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDeclineRequest) {
                        Text("Decline", color = RoseEnd)
                    }
                }
            )
        }

        VipStatus.VIP -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = AmberPaused,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = { Text("VIP Partner Active") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "You and ${friend.displayName} are verified VIP Partners.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Any task or reminder shared between you automatically bypasses approval and is added straight to each other's calendar & reminder schedule.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Done") }
                },
                dismissButton = {
                    TextButton(onClick = onRevokeVip) {
                        Text("Remove VIP Status", color = RoseEnd)
                    }
                }
            )
        }
    }
}
