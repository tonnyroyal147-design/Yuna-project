package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Shared notification builder for Yuna reminders and alarms so they always appear
 * as general heads-up system notifications on the home screen and over other apps.
 */
object YunaNotificationHelper {
    const val REMINDER_CHANNEL_ID = "yuna_reminders_general"
    const val POMODORO_CHANNEL_ID = "yuna_pomodoro_alerts"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureReminderChannel(context: Context): NotificationManager? {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                context.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                description = "Spoken reminders and alarms from Yuna"
            }
            nm.createNotificationChannel(channel)
        }
        return nm
    }

    fun postReminderNotification(
        context: Context,
        message: String,
        isAlarm: Boolean,
        notifId: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        val nm = ensureReminderChannel(context) ?: return false

        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE
        } else {
            0
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )

        val dismissIntent = Intent(context, YunaReminderReceiver::class.java).apply {
            action = YunaReminderReceiver.ACTION_DISMISS_REMINDER
            putExtra(YunaReminderReceiver.EXTRA_NOTIF_ID, notifId)
        }
        val dismissPending = PendingIntent.getBroadcast(
            context,
            notifId + 10_000,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )

        val title = context.getString(if (isAlarm) R.string.reminder_alarm_title else R.string.reminder_title)
        val publicFallback = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.reminder_notif_public_title))
            .setContentText(context.getString(R.string.reminder_notif_public_text))
            .build()

        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(if (isAlarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (isAlarm) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicFallback)
            .setContentIntent(openAppPending)
            .addAction(0, context.getString(R.string.reminder_dismiss), dismissPending)
            .setAutoCancel(true)
            .build()

        nm.notify(notifId, notification)
        return true
    }

    fun postPomodoroNotification(
        context: Context,
        title: String,
        message: String,
        notifId: Int
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                POMODORO_CHANNEL_ID,
                "Study Pomodoro",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
                description = "Alerts when a study or break round completes"
            }
            nm.createNotificationChannel(channel)
        }
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )
        val notification = NotificationCompat.Builder(context, POMODORO_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(openAppPending)
            .setAutoCancel(true)
            .build()
        nm.notify(notifId, notification)
        return true
    }
}
