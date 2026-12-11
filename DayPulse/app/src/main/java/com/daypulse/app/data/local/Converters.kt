package com.daypulse.app.data.local

import androidx.room.TypeConverter
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.FriendStatus
import com.daypulse.app.data.model.MessageActionState
import com.daypulse.app.data.model.MessageDirection
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskStatus
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.data.model.VipStatus

class Converters {
    @TypeConverter
    fun fromRepeatType(value: RepeatType): String = value.name

    @TypeConverter
    fun toRepeatType(value: String): RepeatType =
        runCatching { RepeatType.valueOf(value) }.getOrDefault(RepeatType.NONE)

    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus =
        runCatching { TaskStatus.valueOf(value) }.getOrDefault(TaskStatus.NOT_STARTED)

    @TypeConverter
    fun fromTaskType(value: TaskType): String = value.name

    @TypeConverter
    fun toTaskType(value: String): TaskType =
        runCatching { TaskType.valueOf(value) }.getOrDefault(TaskType.COMPLEX)

    @TypeConverter
    fun fromFriendStatus(value: FriendStatus): String = value.name

    @TypeConverter
    fun toFriendStatus(value: String): FriendStatus =
        runCatching { FriendStatus.valueOf(value) }.getOrDefault(FriendStatus.PENDING_OUTGOING)

    @TypeConverter
    fun fromVipStatus(value: VipStatus): String = value.name

    @TypeConverter
    fun toVipStatus(value: String): VipStatus =
        runCatching { VipStatus.valueOf(value) }.getOrDefault(VipStatus.NONE)

    @TypeConverter
    fun fromMessageDirection(value: MessageDirection): String = value.name

    @TypeConverter
    fun toMessageDirection(value: String): MessageDirection =
        runCatching { MessageDirection.valueOf(value) }.getOrDefault(MessageDirection.INCOMING)

    @TypeConverter
    fun fromChatMessageType(value: ChatMessageType): String = value.name

    @TypeConverter
    fun toChatMessageType(value: String): ChatMessageType =
        runCatching { ChatMessageType.valueOf(value) }.getOrDefault(ChatMessageType.TEXT)

    @TypeConverter
    fun fromDeliveryStatus(value: DeliveryStatus): String = value.name

    @TypeConverter
    fun toDeliveryStatus(value: String): DeliveryStatus =
        runCatching { DeliveryStatus.valueOf(value) }.getOrDefault(DeliveryStatus.PENDING)

    @TypeConverter
    fun fromMessageActionState(value: MessageActionState): String = value.name

    @TypeConverter
    fun toMessageActionState(value: String): MessageActionState =
        runCatching { MessageActionState.valueOf(value) }.getOrDefault(MessageActionState.NONE)
}
