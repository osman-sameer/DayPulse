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
    tableName = "group_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatGroupEntity::class,
            parentColumns = ["groupId"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["groupId", "createdAtEpochMs"])]
)
data class GroupMessageEntity(
    @PrimaryKey
    val id: String,
    val groupId: String,
    val senderId: String,
    val senderName: String,
    val senderHandle: String = "",
    val direction: MessageDirection,
    val messageType: ChatMessageType = ChatMessageType.TEXT,
    val bodyText: String,
    val payloadJson: String = "",
    val pendingRecipientIdsCsv: String = "",
    val deliveryStatus: DeliveryStatus = DeliveryStatus.PENDING,
    val actionState: MessageActionState = MessageActionState.NONE,
    val isRead: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val editedAtEpochMs: Long? = null
) {
    val isEdited: Boolean
        get() = editedAtEpochMs != null
    val pendingRecipients: Set<String>
        get() = pendingRecipientIdsCsv
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun toChatMessageEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        peerId = groupId,
        senderId = senderId,
        direction = direction,
        messageType = messageType,
        bodyText = bodyText,
        payloadJson = payloadJson,
        deliveryStatus = deliveryStatus,
        actionState = actionState,
        isRead = isRead,
        createdAtEpochMs = createdAtEpochMs,
        editedAtEpochMs = editedAtEpochMs
    )
}
