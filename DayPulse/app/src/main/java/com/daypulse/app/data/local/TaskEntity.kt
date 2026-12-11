package com.daypulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.TaskType
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val description: String,
    val scheduledDateEpochDay: Long,
    val startTimeMinutes: Int,
    val endTimeMinutes: Int,
    val repeatType: RepeatType = RepeatType.NONE,
    val repeatDaysMask: Int = 0,
    val accentColorIndex: Int = 0,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val taskType: TaskType = TaskType.COMPLEX,
    val label: String = "General",
    val reminderTimesCsv: String = ""
) {
    val scheduledDate: LocalDate
        get() = LocalDate.ofEpochDay(scheduledDateEpochDay)

    val startTime: LocalTime
        get() = LocalTime.of((startTimeMinutes / 60).coerceIn(0, 23), (startTimeMinutes % 60).coerceIn(0, 59))

    val endTime: LocalTime
        get() = LocalTime.of((endTimeMinutes / 60).coerceIn(0, 23), (endTimeMinutes % 60).coerceIn(0, 59))

    val reminderTimesMinutes: List<Int>
        get() = reminderTimesCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0 until 24 * 60 }
            .distinct()
            .sorted()

    val normalizedLabel: String
        get() = label.trim().ifEmpty { "General" }
}
