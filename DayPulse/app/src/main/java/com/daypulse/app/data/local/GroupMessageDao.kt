package com.daypulse.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.MessageActionState
import kotlinx.coroutines.flow.Flow

data class UnreadCountByGroup(
    val groupId: String,
    val unreadCount: Int
)

@Dao
interface GroupMessageDao {
    @Query("SELECT * FROM group_messages WHERE groupId = :groupId ORDER BY createdAtEpochMs ASC")
    fun observeMessagesForGroup(groupId: String): Flow<List<GroupMessageEntity>>

    @Query("SELECT * FROM group_messages WHERE groupId = :groupId")
    suspend fun getMessagesForGroupSnapshot(groupId: String): List<GroupMessageEntity>

    @Query("DELETE FROM group_messages WHERE groupId = :groupId")
    suspend fun deleteMessagesForGroup(groupId: String)

    @Query("SELECT * FROM group_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): GroupMessageEntity?

    @Query("SELECT * FROM group_messages WHERE direction = 'OUTGOING' AND pendingRecipientIdsCsv != '' ORDER BY createdAtEpochMs ASC")
    suspend fun getAllPendingOutgoingGroupMessages(): List<GroupMessageEntity>

    @Upsert
    suspend fun upsertMessage(message: GroupMessageEntity)

    @Query("UPDATE group_messages SET pendingRecipientIdsCsv = :pendingCsv, deliveryStatus = :status WHERE id = :messageId")
    suspend fun updateDeliveryProgress(messageId: String, pendingCsv: String, status: DeliveryStatus)

    @Query("UPDATE group_messages SET deliveryStatus = 'DELIVERED' WHERE id = :messageId AND direction = 'OUTGOING' AND deliveryStatus IN ('PENDING', 'SENT')")
    suspend fun markGroupMessageDeliveredIfNotRead(messageId: String)

    @Query("UPDATE group_messages SET deliveryStatus = 'READ' WHERE groupId = :groupId AND direction = 'OUTGOING' AND createdAtEpochMs <= :upToEpochMs AND deliveryStatus IN ('PENDING', 'SENT', 'DELIVERED')")
    suspend fun markOutgoingGroupReadUpTo(groupId: String, upToEpochMs: Long)

    @Query("UPDATE group_messages SET actionState = :actionState WHERE id = :messageId")
    suspend fun updateActionState(messageId: String, actionState: MessageActionState)

    @Query("UPDATE group_messages SET bodyText = :bodyText, editedAtEpochMs = :editedAtEpochMs WHERE id = :messageId")
    suspend fun updateEditedBody(messageId: String, bodyText: String, editedAtEpochMs: Long)

    @Query("UPDATE group_messages SET bodyText = :bodyText, payloadJson = :payloadJson WHERE id = :messageId")
    suspend fun updateMessagePayload(messageId: String, bodyText: String, payloadJson: String)

    @Query("UPDATE group_messages SET isRead = 1 WHERE groupId = :groupId AND direction = 'INCOMING' AND isRead = 0")
    suspend fun markGroupRead(groupId: String)

    @Query("SELECT COUNT(*) FROM group_messages WHERE direction = 'INCOMING' AND isRead = 0")
    fun observeTotalUnreadCount(): Flow<Int>

    @Query("SELECT groupId, COUNT(*) as unreadCount FROM group_messages WHERE direction = 'INCOMING' AND isRead = 0 GROUP BY groupId")
    fun observeUnreadCountsByGroup(): Flow<List<UnreadCountByGroup>>
}
