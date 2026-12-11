package com.daypulse.app.data.model

import java.time.DayOfWeek

enum class RepeatType(val displayName: String) {
    NONE("No Repeat"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays"),
    WEEKENDS("Weekends"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

object RepeatDaysMask {
    const val MONDAY = 1 shl 0
    const val TUESDAY = 1 shl 1
    const val WEDNESDAY = 1 shl 2
    const val THURSDAY = 1 shl 3
    const val FRIDAY = 1 shl 4
    const val SATURDAY = 1 shl 5
    const val SUNDAY = 1 shl 6

    const val ALL_WEEKDAYS = MONDAY or TUESDAY or WEDNESDAY or THURSDAY or FRIDAY
    const val ALL_WEEKENDS = SATURDAY or SUNDAY
    const val ALL_DAYS = ALL_WEEKDAYS or ALL_WEEKENDS

    fun bitFor(dayOfWeek: DayOfWeek): Int = when (dayOfWeek) {
        DayOfWeek.MONDAY -> MONDAY
        DayOfWeek.TUESDAY -> TUESDAY
        DayOfWeek.WEDNESDAY -> WEDNESDAY
        DayOfWeek.THURSDAY -> THURSDAY
        DayOfWeek.FRIDAY -> FRIDAY
        DayOfWeek.SATURDAY -> SATURDAY
        DayOfWeek.SUNDAY -> SUNDAY
    }

    fun contains(mask: Int, dayOfWeek: DayOfWeek): Boolean = (mask and bitFor(dayOfWeek)) != 0

    fun toggle(mask: Int, dayOfWeek: DayOfWeek): Int = mask xor bitFor(dayOfWeek)

    fun formatDays(mask: Int): String {
        val labels = listOf(
            MONDAY to "Mon",
            TUESDAY to "Tue",
            WEDNESDAY to "Wed",
            THURSDAY to "Thu",
            FRIDAY to "Fri",
            SATURDAY to "Sat",
            SUNDAY to "Sun"
        ).filter { (bit, _) -> (mask and bit) != 0 }.map { it.second }

        return when {
            labels.isEmpty() -> "Weekly"
            labels.size == 7 -> "Every day"
            else -> labels.joinToString(", ")
        }
    }
}
