package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R

/**
 * Policy-safe BroadcastReceiver that posts a gentle reminder/alarm notification
 * when a scheduled reminder fires while the app is in the background.
 */
class YunaReminderReceiver : BroadcastReceiver() {
    companion object {
        const val CHANNEL_ID = "yuna_reminders"
        const val EXTRA_MESSAGE = "extra_reminder_message"
        const val EXTRA_IS_ALARM = "extra_reminder_is_alarm"
        const val EXTRA_NOTIF_ID = "extra_reminder_notif_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val msg = intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() } ?: return
        val isAlarm = intent.getBooleanExtra(EXTRA_IS_ALARM, false)
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, (System.currentTimeMillis() and 0x7FFF).toInt())

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)
        }
        val title = context.getString(if (isAlarm) R.string.reminder_alarm_title else R.string.reminder_title)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(msg)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(notifId, notification)
    }
}
