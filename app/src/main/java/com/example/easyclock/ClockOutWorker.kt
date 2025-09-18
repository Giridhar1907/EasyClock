package com.example.easyclock

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.easyclock.data.AttendanceDbHelper
import com.example.easyclock.NotificationHelper

class ClockOutWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val dbHelper = AttendanceDbHelper(applicationContext)
        val lastLog = dbHelper.getLastLog()

        // Only show notification if the last action was one that signifies the user is "working"
        if (lastLog?.action == "Clock In" || lastLog?.action == "Break Out") {
            val notificationHelper = NotificationHelper(applicationContext)
            notificationHelper.createNotificationChannel()
            notificationHelper.showClockOutReminderNotification()
        }

        // Return success regardless, as the work is considered complete
        return Result.success()
    }

    companion object {
        // A unique name for this periodic work
        const val WORK_NAME = "clockOutReminderWork"
    }
}