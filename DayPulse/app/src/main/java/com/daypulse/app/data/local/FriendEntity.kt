package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.daypulse.app.data.model.ChatWallpaperSettings
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.VipStatus

@Entity(tableName = "friends")
data class FriendEntity(
    @PrimaryKey
    val peerId: String,
    val handle: String,
    val displayName: String,
    val status: FriendStatus = FriendStatus.PENDING_OUTGOING,
    val vipStatus: VipStatus = VipStatus.NONE,
    val publicKeyBase64: String = "",
    val lastTransport: String = "OFFLINE",
    val lastHost: String? = null,
    val lastPort: Int? = null,
    val bluetoothAddress: String? = null,
    val wallpaperPresetId: String = "",
    val wallpaperCustomPath: String? = null,
    val peerVipWallpaperSyncEnabled: Boolean = false,
    val peerShareLastSeen: Boolean = true,
    val lastSeenEpochMs: Long = System.currentTimeMillis(),
    val addedAtEpochMs: Long = System.currentTimeMillis()
) {
    val isVip: Boolean
        get() = status == FriendStatus.ACCEPTED && vipStatus == VipStatus.VIP

    val isEncrypted: Boolean
        get() = publicKeyBase64.isNotBlank()

    val hasCustomChatWallpaper: Boolean
        get() = wallpaperPresetId.isNotBlank()

    fun resolvedChatWallpaper(fallbackGlobal: ChatWallpaperSettings): ChatWallpaperSettings {
        if (wallpaperPresetId.isBlank()) return fallbackGlobal
        return ChatWallpaperSettings(
            presetId = wallpaperPresetId,
            customImagePath = wallpaperCustomPath
        )
    }

    val initials: String
        get() {
            val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> handle.removePrefix("@").take(2).uppercase().ifEmpty { "FR" }
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts.first().first()}${parts.last().first()}".uppercase()
            }
        }
}
