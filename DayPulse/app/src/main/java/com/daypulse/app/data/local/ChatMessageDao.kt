package com.daypulse.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.MessageActionState
import kotlinx.coroutines.flow.Flow

data class UnreadCountByPeer(
    val peerId: String,
    val unreadCount: Int
)

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE peerId = :peerId ORDER BY createdAtEpochMs ASC")
    fun observeMessagesForPeer(peerId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE peerId = :peerId")
    suspend fun getMessagesForPeerSnapshot(peerId: String): List<ChatMessageEntity>

    @Query("DELETE FROM chat_messages WHERE peerId = :peerId")
    suspend fun deleteMessagesForPeer(peerId: String)

    @Query("SELECT * FROM chat_messages ORDER BY createdAtEpochMs DESC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE peerId = :peerId AND direction = 'OUTGOING' AND deliveryStatus IN ('PENDING', 'FAILED') ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingOutgoingForPeer(peerId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): ChatMessageEntity?

    @Upsert
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET deliveryStatus = :status WHERE id = :messageId")
    suspend fun updateDeliveryStatus(messageId: String, status: DeliveryStatus)

    @Query("UPDATE chat_messages SET deliveryStatus = 'DELIVERED' WHERE id = :messageId AND direction = 'OUTGOING' AND deliveryStatus IN ('PENDING', 'SENT')")
    suspend fun markMessageDeliveredIfNotRead(messageId: String)

    @Query("UPDATE chat_messages SET deliveryStatus = 'READ' WHERE peerId = :peerId AND direction = 'OUTGOING' AND createdAtEpochMs <= :upToEpochMs AND deliveryStatus IN ('PENDING', 'SENT', 'DELIVERED')")
    suspend fun markOutgoingReadUpTo(peerId: String, upToEpochMs: Long)

    @Query("UPDATE chat_messages SET deliveryStatus = 'READ' WHERE id = :messageId AND direction = 'OUTGOING' AND deliveryStatus IN ('PENDING', 'SENT', 'DELIVERED')")
    suspend fun markMessageRead(messageId: String)

    @Query("UPDATE chat_messages SET actionState = :actionState WHERE id = :messageId")
    suspend fun updateActionState(messageId: String, actionState: MessageActionState)

    @Query("UPDATE chat_messages SET bodyText = :bodyText, editedAtEpochMs = :editedAtEpochMs WHERE id = :messageId")
    suspend fun updateEditedBody(messageId: String, bodyText: String, editedAtEpochMs: Long)

    @Query("UPDATE chat_messages SET bodyText = :bodyText, payloadJson = :payloadJson WHERE id = :messageId")
    suspend fun updateMessagePayload(messageId: String, bodyText: String, payloadJson: String)

    @Query("UPDATE chat_messages SET isRead = 1 WHERE peerId = :peerId AND direction = 'INCOMING' AND isRead = 0")
    suspend fun markConversationRead(peerId: String)

    @Query("SELECT COUNT(*) FROM chat_messages WHERE direction = 'INCOMING' AND isRead = 0")
    fun observeTotalUnreadCount(): Flow<Int>

    @Query("SELECT peerId, COUNT(*) as unreadCount FROM chat_messages WHERE direction = 'INCOMING' AND isRead = 0 GROUP BY peerId")
    fun observeUnreadCountsByPeer(): Flow<List<UnreadCountByPeer>>
}
