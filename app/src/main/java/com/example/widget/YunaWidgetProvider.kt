package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import java.util.Calendar

enum class WidgetSizeBucket {
    SMALL,
    MEDIUM,
    WIDE
}

enum class WidgetTimePose {
    MORNING,
    DAY,
    EVENING,
    NIGHT,
    CHARGING
}

/**
 * Pure, testable resolver for Yuna's home-screen widget sizing, greeting, and pose.
 */
object YunaWidgetResolver {
    fun resolveSizeBucket(minWidthDp: Int): WidgetSizeBucket = when {
        minWidthDp <= 0 -> WidgetSizeBucket.MEDIUM
        minWidthDp < 190 -> WidgetSizeBucket.SMALL
        minWidthDp >= 310 -> WidgetSizeBucket.WIDE
        else -> WidgetSizeBucket.MEDIUM
    }

    fun resolvePose(hourOfDay: Int, isCharging: Boolean): WidgetTimePose {
        if (isCharging) return WidgetTimePose.CHARGING
        return when (hourOfDay) {
            in 5..11 -> WidgetTimePose.MORNING
            in 12..16 -> WidgetTimePose.DAY
            in 17..20 -> WidgetTimePose.EVENING
            else -> WidgetTimePose.NIGHT
        }
    }

    fun resolveGreeting(hourOfDay: Int, isCharging: Boolean, userName: String = ""): String {
        val nameSuffix = userName.trim().takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty()
        if (isCharging) return "Powering up$nameSuffix!"
        return when (hourOfDay) {
            in 5..11 -> "Good morning$nameSuffix~"
            in 12..16 -> "Good afternoon$nameSuffix!"
            in 17..20 -> "Good evening$nameSuffix~"
            else -> "Sweet night$nameSuffix"
        }
    }

    fun poseDrawableRes(pose: WidgetTimePose): Int = when (pose) {
        WidgetTimePose.CHARGING -> R.drawable.yuna_pose_cheering
        WidgetTimePose.MORNING -> R.drawable.yuna_pose_waving
        WidgetTimePose.DAY -> R.drawable.yuna_widget_happy
        WidgetTimePose.EVENING -> R.drawable.yuna_pose_sitting
        WidgetTimePose.NIGHT -> R.drawable.yuna_pose_sleeping
    }
}

/**
 * Battery-friendly frosted home-screen widget for Yuna.
 * - Uses system TextClock (zero polling timers).
 * - Switches pose automatically for morning, day, evening, night, and charging.
 * - Resizes cleanly between small (Yuna only), medium, and wide layouts.
 * - Three round quick buttons: Talk, Type, Reminders.
 */
class YunaWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TAP_YUNA = "com.example.widget.ACTION_TAP_YUNA"
        const val EXTRA_OPEN_VOICE = "extra_open_voice"
        const val EXTRA_OPEN_TYPE = "extra_open_type"
        const val EXTRA_OPEN_REMINDERS = "extra_open_reminders"

        private const val PREFS_NAME = "yuna_widget_state"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_MODE_LABEL = "mode_label"
        private const val KEY_MOOD = "mood"

        const val MOOD_IDLE = 0
        const val MOOD_HAPPY = 1
        const val MOOD_SLEEPY = 2

        fun syncFromApp(
            context: Context,
            userName: String? = null,
            modeLabel: String? = null,
            mood: Int? = null
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            if (userName != null) editor.putString(KEY_USER_NAME, userName.trim())
            if (modeLabel != null) editor.putString(KEY_MODE_LABEL, modeLabel)
            if (mood != null) editor.putInt(KEY_MOOD, mood)
            editor.apply()
            updateAll(context)
        }

        fun updateAll(context: Context, chargingOverride: Boolean? = null) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, YunaWidgetProvider::class.java)
            )
            for (id in ids) {
                updateWidget(context, manager, id, manager.getAppWidgetOptions(id), chargingOverride)
            }
        }

        private fun isDeviceCharging(context: Context): Boolean {
            return runCatching {
                val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                    ?: return false
                val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }.getOrDefault(false)
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
            options: Bundle?,
            chargingOverride: Boolean? = null
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val userName = prefs.getString(KEY_USER_NAME, "").orEmpty()
            val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
            val bucket = YunaWidgetResolver.resolveSizeBucket(minWidthDp)

            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val isCharging = chargingOverride ?: isDeviceCharging(context)
            val pose = YunaWidgetResolver.resolvePose(hour, isCharging)
            val avatarRes = YunaWidgetResolver.poseDrawableRes(pose)
            val greeting = YunaWidgetResolver.resolveGreeting(hour, isCharging, userName)

            val layoutRes = when (bucket) {
                WidgetSizeBucket.SMALL -> R.layout.widget_yuna_small
                WidgetSizeBucket.MEDIUM -> R.layout.widget_yuna
                WidgetSizeBucket.WIDE -> R.layout.widget_yuna_wide
            }

            val openAppIntent = activityPendingIntent(context, 201) { }
            val views = RemoteViews(context.packageName, layoutRes).apply {
                setImageViewResource(R.id.widget_avatar, avatarRes)
                setViewVisibility(R.id.widget_charging_badge, if (isCharging) View.VISIBLE else View.GONE)
                setOnClickPendingIntent(R.id.widget_root, openAppIntent)
                setOnClickPendingIntent(R.id.widget_avatar, openAppIntent)

                if (bucket != WidgetSizeBucket.SMALL) {
                    setTextViewText(R.id.widget_greeting, greeting)
                    setOnClickPendingIntent(
                        R.id.widget_btn_voice,
                        activityPendingIntent(context, 202) { putExtra(EXTRA_OPEN_VOICE, true) }
                    )
                    setOnClickPendingIntent(
                        R.id.widget_btn_type,
                        activityPendingIntent(context, 203) { putExtra(EXTRA_OPEN_TYPE, true) }
                    )
                    setOnClickPendingIntent(
                        R.id.widget_btn_reminders,
                        activityPendingIntent(context, 204) { putExtra(EXTRA_OPEN_REMINDERS, true) }
                    )
                }
            }
            manager.updateAppWidget(appWidgetId, views)
        }

        private fun activityPendingIntent(
            context: Context,
            requestCode: Int,
            configure: Intent.() -> Unit
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                configure()
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            updateWidget(context, appWidgetManager, id, appWidgetManager.getAppWidgetOptions(id))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> updateAll(context, chargingOverride = true)
            Intent.ACTION_POWER_DISCONNECTED -> updateAll(context, chargingOverride = false)
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            ACTION_TAP_YUNA -> updateAll(context)
        }
    }
}
