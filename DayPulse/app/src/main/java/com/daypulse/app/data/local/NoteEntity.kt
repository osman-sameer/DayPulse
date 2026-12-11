package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val contentText: String,
    val spansJson: String = "[]",
    val label: String = "General",
    val accentColorIndex: Int = 0,
    val isPinned: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val normalizedLabel: String
        get() = label.trim().ifEmpty { "General" }
}
