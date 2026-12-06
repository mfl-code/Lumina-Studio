package com.luminastudio.matter.scheduler

import com.luminastudio.matter.domain.model.LightingSchedule
import com.luminastudio.matter.domain.model.Weekday
import java.util.Calendar
import java.util.Locale

object ScheduleCalculator {

    fun nextTriggerEpochMs(schedule: LightingSchedule, nowMillis: Long = System.currentTimeMillis()): Long? {
        if (!schedule.enabled || schedule.daysMask == 0) return null

        val activeDays = Weekday.fromBitmask(schedule.daysMask).map { it.calendarDay }.toSet()
        if (activeDays.isEmpty()) return null

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
            set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
        }

        if (candidate.timeInMillis <= nowMillis) {
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }

        for (offset in 0..7) {
            val dow = candidate.get(Calendar.DAY_OF_WEEK)
            if (dow in activeDays) {
                return candidate.timeInMillis
            }
            candidate.add(Calendar.DAY_OF_YEAR, 1)
        }
        return null
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formatDaysSummary(daysMask: Int): String {
        return when (daysMask) {
            Weekday.ALL_DAYS_MASK -> "Every day"
            Weekday.WEEKDAYS_MASK -> "Weekdays"
            Weekday.WEEKENDS_MASK -> "Weekends"
            0 -> "No days"
            else -> Weekday.entries
                .filter { (daysMask and it.bit) != 0 }
                .joinToString(" ") { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
        }
    }
}
