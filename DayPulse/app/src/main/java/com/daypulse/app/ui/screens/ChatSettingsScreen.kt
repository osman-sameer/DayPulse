/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daypulse.app.data.local.FriendEntity
import com.daypulse.app.data.model.AppLockSettings
import com.daypulse.app.data.model.ChatPrivacySettings
import com.daypulse.app.data.model.ChatWallpaperPreset
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.CloudRelayConfig
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.NotificationSoundSettings
import com.daypulse.app.data.model.UserAccount
import com.daypulse.app.messaging.MeshRuntimeStatus
import com.daypulse.app.ui.components.ChatWallpaperBackground
import com.daypulse.app.ui.components.NotificationSoundsCard
import com.daypulse.app.ui.components.PresetWallpaperLayer
import com.daypulse.app.ui.components.ProfileAvatar
import com.daypulse.app.ui.components.SetPinDialog
import com.daypulse.app.ui.components.VerifyLockDialog
import com.daypulse.app.ui.components.VipWallpaperPickerDialog
import com.daypulse.app.ui.theme.AmberPaused
import com.daypulse.app.ui.theme.EmeraldCompleted
import com.daypulse.app.ui.theme.RoseEnd

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatSettingsScreen(
    account: UserAccount,
    userPhotoPath: String?,
    userInitials: String,
    wallpaper: ChatWallpaperSettings,
    vipWallpaperSyncEnabled: Boolean,
    vipFriends: List<FriendEntity>,
    acceptedFriends: List<FriendEntity> = emptyList(),
    appLock: AppLockSettings = AppLockSettings(),
    chatPrivacy: ChatPrivacySettings = ChatPrivacySettings(),
    cloudRelay: CloudRelayConfig = CloudRelayConfig(),
    meshStatus: MeshRuntimeStatus = MeshRuntimeStatus(),
    notificationSounds: NotificationSoundSettings = NotificationSoundSettings(),
    onBack: () -> Unit,
    onSaveAccount: (displayName: String, handle: String) -> Unit,
    onToggleLocalMesh: (Boolean) -> Unit,
    onTestCloudRelay: (serverUrl: String, passcode: String, onResult: (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onSaveCloudRelay: (enabled: Boolean, serverUrl: String, backupServerUrl: String, passcode: String) -> Unit = { _, _, _, _ -> },
    onSelectWallpaperPreset: (String) -> Unit,
    onPickCustomWallpaper: () -> Unit,
    onClearCustomWallpaper: () -> Unit,
    onToggleVipWallpaperSync: (Boolean) -> Unit,
    onSelectVipWallpaperPreset: (peerId: String, presetId: String) -> Unit,
    onPickVipWallpaperPhoto: (peerId: String) -> Unit,
    onToggleAndroidChatSound: (Boolean) -> Unit = {},
    onPickAndroidChatSound: () -> Unit = {},
    onPreviewChatSound: () -> Unit = {},
    onToggleAndroidCallSound: (Boolean) -> Unit = {},
    onPickAndroidCallSound: () -> Unit = {},
    onPreviewCallSound: () -> Unit = {},
    onSetAppLockPin: (String) -> Unit = {},
    onVerifyAppLockPin: (String) -> Boolean = { false },
    onSetChatLocked: (peerId: String, locked: Boolean) -> Unit = { _, _ -> },
    onToggleShareLastSeen: (Boolean) -> Unit = {},
    onToggleReadReceipts: (Boolean) -> Unit = {},
    onSignOutAccount: () -> Unit
) {
    var nameInput by remember(account.displayName) { mutableStateOf(account.displayName) }
    var handleInput by remember(account.handle) { mutableStateOf(account.handle.removePrefix("@")) }
    var accountError by remember { mutableStateOf<String?>(null) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var editingVipWallpaperPeerId by remember { mutableStateOf<String?>(null) }
    val editingVipFriend = editingVipWallpaperPeerId?.let { id -> vipFriends.firstOrNull { it.peerId == id } }
    var pendingPinSetupPeerId by remember { mutableStateOf<String?>(null) }
    var pendingUnlockToggleFriend by remember { mutableStateOf<FriendEntity?>(null) }

    var cloudEnabledInput by remember(cloudRelay.enabled) { mutableStateOf(cloudRelay.enabled) }
    var cloudUrlInput by remember(cloudRelay.serverUrl) { mutableStateOf(cloudRelay.serverUrl) }
    var cloudBackupUrlInput by remember(cloudRelay.backupServerUrl) { mutableStateOf(cloudRelay.backupServerUrl) }
    var cloudPassInput by remember(cloudRelay.passcode) { mutableStateOf(cloudRelay.passcode) }
    var cloudTesting by remember { mutableStateOf(false) }
    var cloudTestFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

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
                        text = "Chat Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Local Account Editing + Nearby Mesh Toggle
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProfileAvatar(
                                photoPath = userPhotoPath,
                                initials = userInitials,
                                size = 50.dp,
                                showEditBadge = false
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Account",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${account.handle} • Code ${account.connectCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = {
                                nameInput = it
                                accountError = null
                            },
                            label = { Text("Display Name") },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = handleInput,
                            onValueChange = {
                                handleInput = it
                                accountError = null
                            },
                            label = { Text("Username Handle") },
                            prefix = { Text("@") },
                            leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                            supportingText = {
                                val normalized = MeshProtocol.normalizeHandle(handleInput)
                                Text(
                                    accountError
                                        ?: if (normalized.isNotEmpty()) "Nearby peers see you as $normalized"
                                        else "Letters, numbers, underscores, or dots"
                                )
                            },
                            isError = accountError != null,
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                if (nameInput.isBlank()) {
                                    accountError = "Please enter your display name"
                                    return@Button
                                }
                                if (MeshProtocol.normalizeHandle(handleInput).isBlank()) {
                                    accountError = "Please choose a valid handle"
                                    return@Button
                                }
                                onSaveAccount(nameInput.trim(), handleInput.trim())
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Save Local Account", fontWeight = FontWeight.SemiBold)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Nearby Wi-Fi & Bluetooth Mesh",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Keep device searchable and receive local push notifications",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = account.localMeshEnabled,
                                onCheckedChange = onToggleLocalMesh
                            )
                        }
                    }
                }
            }

            // Section 2: Personal Cloud Server (Self-Hosted PC Relay)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cloud,
                                    contentDescription = null,
                                    tint = if (meshStatus.cloudConnected) EmeraldCompleted else MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Personal Cloud Server",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val liveStatus = when {
                                        meshStatus.cloudConnected && meshStatus.cloudUsingBackup -> "Connected (Backup Failover) • Checking Primary..."
                                        meshStatus.cloudConnected -> "Connected (Primary) • Offline queue & remote chat active"
                                        meshStatus.cloudEnabled -> meshStatus.cloudStatusNote.ifBlank { "Connecting to server..." }
                                        else -> "Use your PC or AWS container (DayPulseServer) for remote & offline messaging"
                                    }
                                    Text(
                                        text = liveStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (meshStatus.cloudConnected) EmeraldCompleted else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = cloudEnabledInput,
                                onCheckedChange = { enabled ->
                                    cloudEnabledInput = enabled
                                    if (!enabled) {
                                        onSaveCloudRelay(false, cloudUrlInput, cloudBackupUrlInput, cloudPassInput)
                                    } else if (cloudUrlInput.isNotBlank() || cloudBackupUrlInput.isNotBlank()) {
                                        onSaveCloudRelay(true, cloudUrlInput, cloudBackupUrlInput, cloudPassInput)
                                    }
                                }
                            )
                        }

                        OutlinedTextField(
                            value = cloudUrlInput,
                            onValueChange = {
                                cloudUrlInput = it
                                cloudTestFeedback = null
                            },
                            label = { Text("Primary Server URL") },
                            placeholder = { Text("https://your-pc.tailnet.ts.net or http://192.168.1.50:8787") },
                            leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = cloudBackupUrlInput,
                            onValueChange = {
                                cloudBackupUrlInput = it
                                cloudTestFeedback = null
                            },
                            label = { Text("Backup / Failover URL (Optional — AWS or 2nd PC)") },
                            placeholder = { Text("https://backup.yourdomain.com (auto-takes over if Primary is down)") },
                            leadingIcon = { Icon(Icons.Filled.Cloud, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = cloudPassInput,
                            onValueChange = {
                                cloudPassInput = it
                                cloudTestFeedback = null
                            },
                            label = { Text("Server Passcode (from start-server.bat)") },
                            placeholder = { Text("e.g., A1B2C3") },
                            leadingIcon = { Icon(Icons.Filled.Key, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        cloudTestFeedback?.let { (ok, msg) ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (ok) EmeraldCompleted else RoseEnd,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                enabled = !cloudTesting && cloudUrlInput.isNotBlank(),
                                onClick = {
                                    cloudTesting = true
                                    cloudTestFeedback = null
                                    onTestCloudRelay(cloudUrlInput, cloudPassInput) { res ->
                                        cloudTesting = false
                                        cloudTestFeedback = res.fold(
                                            onSuccess = { true to "Primary: $it" },
                                            onFailure = { false to "Primary: ${it.message ?: "Unreachable"}" }
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (cloudTesting) "..." else "Test Primary", maxLines = 1)
                            }
                            if (cloudBackupUrlInput.isNotBlank()) {
                                OutlinedButton(
                                    enabled = !cloudTesting,
                                    onClick = {
                                        cloudTesting = true
                                        cloudTestFeedback = null
                                        onTestCloudRelay(cloudBackupUrlInput, cloudPassInput) { res ->
                                            cloudTesting = false
                                            cloudTestFeedback = res.fold(
                                                onSuccess = { true to "Backup: $it" },
                                                onFailure = { false to "Backup: ${it.message ?: "Unreachable"}" }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (cloudTesting) "..." else "Test Backup", maxLines = 1)
                                }
                            }
                        }

                        Button(
                            enabled = cloudUrlInput.isNotBlank() || cloudBackupUrlInput.isNotBlank() || !cloudEnabledInput,
                            onClick = {
                                val shouldEnable = cloudUrlInput.isNotBlank() || cloudBackupUrlInput.isNotBlank()
                                cloudEnabledInput = shouldEnable
                                onSaveCloudRelay(shouldEnable, cloudUrlInput, cloudBackupUrlInput, cloudPassInput)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Save & Connect", maxLines = 1)
                        }

                        Text(
                            text = "All messages, media, voice notes & group chats stay End-to-End Encrypted on your phones — your PC only forwards encrypted data.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Section 3: Chat Wallpaper (Live Preview + Device Media + 4 Light + 4 Dark Defaults)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Wallpaper,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "Default Chat Wallpaper (All Chats)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        wallpaper.isCustomImage -> "Custom photo from your device"
                                        wallpaper.activePreset != null -> wallpaper.activePreset!!.name
                                        else -> "Default theme background"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Live Mini Chat Preview
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                                .clip(RoundedCornerShape(18.dp))
                        ) {
                            ChatWallpaperBackground(
                                wallpaper = wallpaper,
                                modifier = Modifier.fillMaxSize()
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 14.dp,
                                        topEnd = 14.dp,
                                        bottomEnd = 14.dp,
                                        bottomStart = 4.dp
                                    ),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                                    shadowElevation = 2.dp
                                ) {
                                    Text(
                                        text = "Ready for today's habits?",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(
                                            topStart = 14.dp,
                                            topEnd = 14.dp,
                                            bottomStart = 14.dp,
                                            bottomEnd = 4.dp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        shadowElevation = 2.dp
                                    ) {
                                        Text(
                                            text = "On it! Love the new wallpaper ✨",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Device Media Picker & Default Reset Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onPickCustomWallpaper,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Device Photo", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (wallpaper.isCustomImage) {
                                        onClearCustomWallpaper()
                                    } else {
                                        onSelectWallpaperPreset(ChatWallpaperSettings.DEFAULT_NONE_ID)
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (wallpaper.isCustomImage) Icons.Filled.DeleteOutline else Icons.Filled.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (wallpaper.isCustomImage) "Remove Photo" else "Default",
                                    maxLines = 1
                                )
                            }
                        }

                        // Light Default Wallpapers (4)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Light Backgrounds",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        WallpaperPresetGrid(
                            presets = ChatWallpaperSettings.LIGHT_PRESETS,
                            selectedPresetId = wallpaper.presetId,
                            onSelect = onSelectWallpaperPreset
                        )

                        // Dark Default Wallpapers (4)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DarkMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Dark Backgrounds",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        WallpaperPresetGrid(
                            presets = ChatWallpaperSettings.DARK_PRESETS,
                            selectedPresetId = wallpaper.presetId,
                            onSelect = onSelectWallpaperPreset
                        )
                    }
                }
            }

            // Section 3: VIP Partner Wallpaper Sync (Per-VIP-Chat Only, Mutual Toggle)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Sync,
                                    contentDescription = null,
                                    tint = AmberPaused
                                )
                                Column {
                                    Text(
                                        text = "VIP Wallpaper Sync",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "When ON for both VIP users, changing a VIP chat's wallpaper syncs to both phones — only for that VIP chat.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = vipWallpaperSyncEnabled,
                                onCheckedChange = onToggleVipWallpaperSync
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (vipFriends.isEmpty()) {
                            Text(
                                text = "No VIP Partners yet. Tap the ★ star inside a friend's chat to become VIP Partners and unlock synced wallpapers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "VIP Partner Chats (${vipFriends.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            vipFriends.forEach { vip ->
                                val wpLabel = when {
                                    vip.wallpaperPresetId == ChatWallpaperSettings.CUSTOM_IMAGE_ID -> "Custom Photo"
                                    vip.wallpaperPresetId.isBlank() || vip.wallpaperPresetId == ChatWallpaperSettings.DEFAULT_NONE_ID -> "Default"
                                    else -> ChatWallpaperSettings.findPreset(vip.wallpaperPresetId)?.name ?: "Custom"
                                }
                                val bothOn = vipWallpaperSyncEnabled && vip.peerVipWallpaperSyncEnabled
                                val badgeColor = when {
                                    bothOn -> EmeraldCompleted
                                    vipWallpaperSyncEnabled -> AmberPaused
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                val badgeText = when {
                                    bothOn -> "Both ON • Syncs"
                                    vipWallpaperSyncEnabled -> "Partner OFF"
                                    else -> "Sync OFF"
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = null,
                                            tint = AmberPaused,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = vip.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$wpLabel • $badgeText",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { editingVipWallpaperPeerId = vip.peerId },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Wallpaper", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3.5: Chat & Call Notification Sounds
            item {
                NotificationSoundsCard(
                    sounds = notificationSounds,
                    showActivitiesSection = false,
                    onToggleAndroidChatSound = onToggleAndroidChatSound,
                    onPickAndroidChatSound = onPickAndroidChatSound,
                    onPreviewChatSound = onPreviewChatSound,
                    onToggleAndroidCallSound = onToggleAndroidCallSound,
                    onPickAndroidCallSound = onPickAndroidCallSound,
                    onPreviewCallSound = onPreviewCallSound
                )
            }

            // Section 3.55: Last Seen & Read Receipts Privacy
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Last Seen & Read Receipts",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Last Seen / Last Active",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "If turned off, others cannot see your last active time, and you cannot see theirs.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = chatPrivacy.shareLastSeen,
                                onCheckedChange = onToggleShareLastSeen
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Message Read Receipts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "If turned off, only Sent & Delivered ticks are shown, and you cannot see if others read your messages.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = chatPrivacy.readReceiptsEnabled,
                                onCheckedChange = onToggleReadReceipts
                            )
                        }

                        // Color-coded tick legend
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                                    Text("Sent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Filled.DoneAll, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(15.dp))
                                    Text("Delivered", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(
                                        Icons.Filled.DoneAll,
                                        contentDescription = null,
                                        tint = if (chatPrivacy.readReceiptsEnabled) Color(0xFF0EA5E9) else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (chatPrivacy.readReceiptsEnabled) "Read" else "Read (Off)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 3.6: Individual Chat Lock (OFF by default)
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Individual Chat Lock",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Off by default. Lock individual contacts using Biometrics & your backup PIN. Locked chats require authentication to open and hide message previews in notifications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (acceptedFriends.isEmpty()) {
                            Text(
                                text = "Connect with friends first to lock individual conversations.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            acceptedFriends.forEach { contact ->
                                val isLocked = appLock.isChatLocked(contact.peerId)
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = contact.displayName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isLocked) "${contact.handle} • Locked" else contact.handle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isLocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Switch(
                                            checked = isLocked,
                                            onCheckedChange = { wantLocked ->
                                                if (wantLocked) {
                                                    if (appLock.hasPin) {
                                                        onSetChatLocked(contact.peerId, true)
                                                    } else {
                                                        pendingPinSetupPeerId = contact.peerId
                                                    }
                                                } else {
                                                    pendingUnlockToggleFriend = contact
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 4: Sign Out
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Account Session",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Signing out pauses local Wi-Fi & Bluetooth discovery until you sign back in. Your encrypted chats stay safely stored on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showSignOutConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, RoseEnd.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseEnd)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out of Local Account", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    pendingPinSetupPeerId?.let { peerId ->
        val friendName = acceptedFriends.firstOrNull { it.peerId == peerId }?.displayName ?: "this chat"
        SetPinDialog(
            title = "Set Backup PIN to Lock Chat",
            subtitle = "Create a 4–6 digit backup PIN to lock $friendName (Biometrics will also unlock whenever available).",
            onConfirmPin = { newPin ->
                pendingPinSetupPeerId = null
                onSetAppLockPin(newPin)
                onSetChatLocked(peerId, true)
            },
            onDismiss = { pendingPinSetupPeerId = null }
        )
    }

    pendingUnlockToggleFriend?.let { contact ->
        VerifyLockDialog(
            title = "Remove Lock on ${contact.displayName}?",
            subtitle = "Confirm with your PIN or Biometrics to unlock this conversation.",
            biometricEnabled = appLock.biometricEnabled,
            onVerifyPin = onVerifyAppLockPin,
            onVerified = {
                pendingUnlockToggleFriend = null
                onSetChatLocked(contact.peerId, false)
            },
            onDismiss = { pendingUnlockToggleFriend = null }
        )
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    tint = RoseEnd
                )
            },
            title = { Text("Sign Out of Local Account?") },
            text = {
                Text(
                    text = "Nearby Wi-Fi & Bluetooth messaging will pause until you sign back in as ${account.handle}. Your saved friends and encrypted messages will remain on this device.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutConfirm = false
                        onSignOutAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoseEnd,
                        contentColor = Color.White
                    )
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (editingVipFriend != null) {
        VipWallpaperPickerDialog(
            friend = editingVipFriend,
            globalWallpaper = wallpaper,
            myVipSyncEnabled = vipWallpaperSyncEnabled,
            onSelectPreset = { presetId ->
                onSelectVipWallpaperPreset(editingVipFriend.peerId, presetId)
            },
            onPickDevicePhoto = {
                onPickVipWallpaperPhoto(editingVipFriend.peerId)
            },
            onDismiss = { editingVipWallpaperPeerId = null }
        )
    }
}

@Composable
private fun WallpaperPresetGrid(
    presets: List<ChatWallpaperPreset>,
    selectedPresetId: String,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        presets.chunked(2).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowPresets.forEach { preset ->
                    val isSelected = selectedPresetId == preset.id
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(104.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(preset.id) },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        shadowElevation = if (isSelected) 4.dp else 1.dp
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PresetWallpaperLayer(
                                preset = preset,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Mini sample bubble accents for immediate visual feel
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(46.dp)
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (preset.isDark) Color.White.copy(alpha = 0.2f)
                                                else Color.White.copy(alpha = 0.85f)
                                            )
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldCompleted),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Selected",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    color = if (preset.isDark) {
                                        Color.Black.copy(alpha = 0.45f)
                                    } else {
                                        Color.White.copy(alpha = 0.78f)
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (preset.isDark) Color.White else Color(0xFF0F172A),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
