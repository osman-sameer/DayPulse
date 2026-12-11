package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.MessageActionState
import com.daypulse.app.data.model.MessageDirection

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = FriendEntity::class,
            parentColumns = ["peerId"],
            childColumns = ["peerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["peerId", "createdAtEpochMs"])]
)
data class ChatMessageEntity(
    @PrimaryKey
    val id: String,
    val peerId: String,
    val senderId: String,
    val direction: MessageDirection,
    val messageType: ChatMessageType = ChatMessageType.TEXT,
    val bodyText: String,
    val payloadJson: String = "",
    val deliveryStatus: DeliveryStatus = DeliveryStatus.PENDING,
    val actionState: MessageActionState = MessageActionState.NONE,
    val isRead: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val editedAtEpochMs: Long? = null
) {
    val isEdited: Boolean
        get() = editedAtEpochMs != null
}
