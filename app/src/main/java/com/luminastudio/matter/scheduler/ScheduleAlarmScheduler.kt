package com.luminastudio.matter.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.luminastudio.matter.domain.model.LightingSchedule

class ScheduleAlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleNext(schedule: LightingSchedule) {
        cancel(schedule.id)
        val triggerAt = ScheduleCalculator.nextTriggerEpochMs(schedule) ?: return
        val pendingIntent = buildPendingIntent(schedule.id)

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(scheduleId: Long) {
        alarmManager.cancel(buildPendingIntent(scheduleId))
    }

    fun rescheduleAll(schedules: List<LightingSchedule>) {
        schedules.forEach { schedule ->
            if (schedule.enabled) scheduleNext(schedule) else cancel(schedule.id)
        }
    }

    private fun buildPendingIntent(scheduleId: Long): PendingIntent {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
        }
        return PendingIntent.getBroadcast(
            context,
            scheduleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    }
}
