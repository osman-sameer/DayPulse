package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.daypulse.app.data.model.GroupMember
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.TripPlanPayload

@Entity(tableName = "chat_groups")
data class ChatGroupEntity(
    @PrimaryKey
    val groupId: String,
    val name: String,
    val creatorId: String,
    val membersJson: String = "[]",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis(),
    val tripPlanJson: String = ""
) {
    val members: List<GroupMember>
        get() = MeshProtocol.decodeGroupMembers(membersJson)

    val tripPlan: TripPlanPayload
        get() = MeshProtocol.decodeTripPlan(tripPlanJson)
            ?: TripPlanPayload(groupId = groupId, tripTitle = "$name Trip")

    val initials: String
        get() {
            val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return when {
                parts.isEmpty() -> "GR"
                parts.size == 1 -> parts[0].take(2).uppercase()
                else -> "${parts.first().first()}${parts.last().first()}".uppercase()
            }
        }
}
