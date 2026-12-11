package com.daypulse.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.VipStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface FriendDao {
    @Query("SELECT * FROM friends ORDER BY status ASC, CASE WHEN vipStatus = 'VIP' THEN 0 ELSE 1 END, lastSeenEpochMs DESC")
    fun observeAllFriends(): Flow<List<FriendEntity>>

    @Query("SELECT * FROM friends")
    suspend fun getAllFriends(): List<FriendEntity>

    @Query("SELECT * FROM friends WHERE peerId = :peerId LIMIT 1")
    suspend fun getFriend(peerId: String): FriendEntity?

    @Query("SELECT * FROM friends WHERE peerId = :peerId LIMIT 1")
    fun observeFriend(peerId: String): Flow<FriendEntity?>

    @Upsert
    suspend fun upsertFriend(friend: FriendEntity)

    @Query("UPDATE friends SET status = :status, lastSeenEpochMs = :seenAt WHERE peerId = :peerId")
    suspend fun updateFriendStatus(peerId: String, status: FriendStatus, seenAt: Long = System.currentTimeMillis())

    @Query("UPDATE friends SET vipStatus = :vipStatus, lastSeenEpochMs = :seenAt WHERE peerId = :peerId")
    suspend fun updateVipStatus(peerId: String, vipStatus: VipStatus, seenAt: Long = System.currentTimeMillis())

    @Query("UPDATE friends SET publicKeyBase64 = :publicKey WHERE peerId = :peerId")
    suspend fun updatePeerPublicKey(peerId: String, publicKey: String)

    @Query("UPDATE friends SET wallpaperPresetId = :presetId, wallpaperCustomPath = :customPath WHERE peerId = :peerId")
    suspend fun updateFriendWallpaper(peerId: String, presetId: String, customPath: String?)

    @Query("UPDATE friends SET peerVipWallpaperSyncEnabled = :enabled WHERE peerId = :peerId")
    suspend fun updatePeerVipWallpaperSyncEnabled(peerId: String, enabled: Boolean)

    @Query("UPDATE friends SET peerShareLastSeen = :enabled WHERE peerId = :peerId")
    suspend fun updatePeerShareLastSeen(peerId: String, enabled: Boolean)

    @Query("UPDATE friends SET lastSeenEpochMs = :seenAt, peerShareLastSeen = :shareLastSeen WHERE peerId = :peerId")
    suspend fun updatePeerPresence(peerId: String, seenAt: Long, shareLastSeen: Boolean)

    @Query("UPDATE friends SET lastSeenEpochMs = :seenAt WHERE peerId = :peerId")
    suspend fun updatePeerLastSeen(peerId: String, seenAt: Long)

    @Query(
        "UPDATE friends SET lastTransport = :transport, lastHost = :host, lastPort = :port, bluetoothAddress = COALESCE(:btAddress, bluetoothAddress), lastSeenEpochMs = :seenAt WHERE peerId = :peerId"
    )
    suspend fun updatePeerEndpoint(
        peerId: String,
        transport: String,
        host: String?,
        port: Int?,
        btAddress: String?,
        seenAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM friends WHERE peerId = :peerId")
    suspend fun deleteFriend(peerId: String)

    @Query("SELECT COUNT(*) FROM friends WHERE status = 'PENDING_INCOMING' OR (status = 'ACCEPTED' AND vipStatus = 'PENDING_INCOMING')")
    fun observePendingIncomingCount(): Flow<Int>
}
