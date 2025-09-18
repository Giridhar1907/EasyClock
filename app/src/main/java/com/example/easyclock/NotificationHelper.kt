package com.example.easyclock

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.easyclock.R // Make sure you have an icon in res/drawable

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createNotificationChannel() {
        // Notification channels are only required on API 26+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Clock Out Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reminders to clock out after a set time"
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showClockOutReminderNotification() {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Clock Out Reminder")
            .setContentText("You've been clocked in for a while. Don't forget to clock out!")
            .setSmallIcon(R.drawable.ic_launcher_foreground) // IMPORTANT: Replace with your app's icon
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "clock_out_reminder_channel"
        const val NOTIFICATION_ID = 1
    }
}