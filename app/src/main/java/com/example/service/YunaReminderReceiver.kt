package com.example.service

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * BroadcastReceiver that posts general system reminder/alarm notifications (home screen & over other apps)
 * and handles the notification's Dismiss action button.
 */
class YunaReminderReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DISMISS_REMINDER = "com.example.action.DISMISS_REMINDER"
        const val EXTRA_MESSAGE = "extra_reminder_message"
        const val EXTRA_IS_ALARM = "extra_reminder_is_alarm"
        const val EXTRA_NOTIF_ID = "extra_reminder_notif_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, (System.currentTimeMillis() and 0x7FFF).toInt())
        if (intent.action == ACTION_DISMISS_REMINDER) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notifId)
            return
        }
        val msg = intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() } ?: return
        val isAlarm = intent.getBooleanExtra(EXTRA_IS_ALARM, false)
        YunaNotificationHelper.postReminderNotification(
            context = context,
            message = msg,
            isAlarm = isAlarm,
            notifId = notifId
        )
    }
}
