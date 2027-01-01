package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Fires a background notification when a Study Pomodoro focus or break round completes
 * while Yuna is minimized or the screen is off.
 */
class PomodoroAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Study Pomodoro"
        val message = intent.getStringExtra(EXTRA_MESSAGE)?.takeIf { it.isNotBlank() }
            ?: "Your round is done! Come back to Yuna for your next step."
        YunaNotificationHelper.postPomodoroNotification(
            context = context,
            title = title,
            message = message,
            notifId = NOTIF_ID
        )
    }

    companion object {
        const val EXTRA_TITLE = "extra_pomodoro_title"
        const val EXTRA_MESSAGE = "extra_pomodoro_message"
        private const val REQUEST_CODE = 44012
        private const val NOTIF_ID = 44012

        fun scheduleRoundAlert(
            context: Context,
            delaySeconds: Int,
            title: String,
            message: String
        ) {
            if (delaySeconds <= 0) return
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = System.currentTimeMillis() + delaySeconds * 1000L
            val pending = buildPendingIntent(context, title, message)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                }
            }
        }

        fun cancelRoundAlert(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val pending = buildPendingIntent(context, "", "")
            runCatching { am.cancel(pending) }
        }

        private fun buildPendingIntent(context: Context, title: String, message: String): PendingIntent {
            val intent = Intent(context, PomodoroAlertReceiver::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_MESSAGE, message)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
            return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags)
        }
    }
}
