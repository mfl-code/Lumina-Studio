package com.luminastudio.matter.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.luminastudio.matter.LuminaApplication

class ScheduleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(ScheduleAlarmScheduler.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val work = OneTimeWorkRequestBuilder<ScheduleExecutionWorker>()
            .setInputData(Data.Builder().putLong(KEY_SCHEDULE_ID, scheduleId).build())
            .build()
        WorkManager.getInstance(context.applicationContext).enqueue(work)
    }

    companion object {
        const val KEY_SCHEDULE_ID = "key_schedule_id"
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val work = OneTimeWorkRequestBuilder<RescheduleAllWorker>().build()
            WorkManager.getInstance(context.applicationContext).enqueue(work)
        }
    }
}

class ScheduleExecutionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val scheduleId = inputData.getLong(ScheduleAlarmReceiver.KEY_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return Result.failure()

        val container = (applicationContext as LuminaApplication).container
        container.repository.initialize()
        container.repository.executeSchedule(scheduleId)
        container.repository.rescheduleAllEnabled()
        return Result.success()
    }
}

class RescheduleAllWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as LuminaApplication).container
        container.repository.rescheduleAllEnabled()
        return Result.success()
    }
}
