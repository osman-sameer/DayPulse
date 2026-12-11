package com.daypulse.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatGroupDao {
    @Query("SELECT * FROM chat_groups ORDER BY updatedAtEpochMs DESC")
    fun observeAllGroups(): Flow<List<ChatGroupEntity>>

    @Query("SELECT * FROM chat_groups")
    suspend fun getAllGroups(): List<ChatGroupEntity>

    @Query("SELECT * FROM chat_groups WHERE groupId = :groupId LIMIT 1")
    suspend fun getGroup(groupId: String): ChatGroupEntity?

    @Query("SELECT * FROM chat_groups WHERE groupId = :groupId LIMIT 1")
    fun observeGroup(groupId: String): Flow<ChatGroupEntity?>

    @Upsert
    suspend fun upsertGroup(group: ChatGroupEntity)

    @Query("UPDATE chat_groups SET name = :name, updatedAtEpochMs = :updatedAt WHERE groupId = :groupId")
    suspend fun updateGroupName(groupId: String, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_groups SET membersJson = :membersJson, updatedAtEpochMs = :updatedAt WHERE groupId = :groupId")
    suspend fun updateGroupMembers(groupId: String, membersJson: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_groups SET tripPlanJson = :tripPlanJson, updatedAtEpochMs = :updatedAt WHERE groupId = :groupId")
    suspend fun updateGroupTripPlan(groupId: String, tripPlanJson: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE chat_groups SET updatedAtEpochMs = :updatedAt WHERE groupId = :groupId")
    suspend fun touchGroup(groupId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM chat_groups WHERE groupId = :groupId")
    suspend fun deleteGroup(groupId: String)
}
