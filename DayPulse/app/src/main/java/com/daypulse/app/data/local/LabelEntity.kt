package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "labels",
    indices = [Index(value = ["name"], unique = true)]
)
data class LabelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val colorIndex: Int = 0
) {
    companion object {
        val DEFAULT_LABELS = listOf(
            LabelEntity(name = "Health", colorIndex = 1),
            LabelEntity(name = "Work", colorIndex = 0),
            LabelEntity(name = "Groceries / Errands", colorIndex = 3),
            LabelEntity(name = "Personal", colorIndex = 4),
            LabelEntity(name = "Fitness", colorIndex = 5),
            LabelEntity(name = "Study", colorIndex = 2)
        )
    }
}
