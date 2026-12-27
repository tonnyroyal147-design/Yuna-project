package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

/**
 * Interactive home screen companion widget for Yuna.
 * Lets users tap Yuna to cycle moods & greetings, toggle sleep/wake right on the
 * home screen, or jump straight into text chat or voice chat.
 */
class YunaWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TAP_YUNA = "com.example.widget.ACTION_TAP_YUNA"
        const val ACTION_TOGGLE_SLEEP = "com.example.widget.ACTION_TOGGLE_SLEEP"
        const val EXTRA_OPEN_VOICE = "extra_open_voice"

        private const val PREFS_NAME = "yuna_widget_state"
        private const val KEY_MOOD = "mood" // 0=idle, 1=happy, 2=sleepy
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_MODE_LABEL = "mode_label"
        private const val KEY_LINE_INDEX = "line_index"

        const val MOOD_IDLE = 0
        const val MOOD_HAPPY = 1
        const val MOOD_SLEEPY = 2

        private val HAPPY_LINES = listOf(
            "Hehe, hi! Ready for a quest~",
            "Boop! Missed seeing you!",
            "Sparkle time! Tap Chat to hang out~"
        )

        private val IDLE_LINES = listOf(
            "Hanging out on your home screen~",
            "Need help with a game, study, or code?",
            "Tap me anytime to say hi!"
        )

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

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, YunaWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateWidget(context, manager, id)
                }
            }
        }

        private fun updateWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val mood = prefs.getInt(KEY_MOOD, MOOD_IDLE)
            val userName = prefs.getString(KEY_USER_NAME, "").orEmpty()
            val modeLabel = prefs.getString(KEY_MODE_LABEL, null)
                ?: context.getString(R.string.mode_chat)
            val lineIdx = prefs.getInt(KEY_LINE_INDEX, 0)

            val avatarRes = when (mood) {
                MOOD_HAPPY -> R.drawable.yuna_widget_happy
                MOOD_SLEEPY -> R.drawable.yuna_widget_sleepy
                else -> R.drawable.yuna_widget_idle
            }

            val prefix = if (userName.isNotBlank()) "$userName! " else ""
            val bubbleText = when (mood) {
                MOOD_HAPPY -> prefix + HAPPY_LINES[lineIdx % HAPPY_LINES.size]
                MOOD_SLEEPY -> "Zzz… tap Wake when you need me~"
                else -> prefix + IDLE_LINES[lineIdx % IDLE_LINES.size]
            }

            val sleepLabel = if (mood == MOOD_SLEEPY) {
                context.getString(R.string.widget_action_wake)
            } else {
                context.getString(R.string.widget_action_sleep)
            }

            val views = RemoteViews(context.packageName, R.layout.widget_yuna).apply {
                setImageViewResource(R.id.widget_avatar, avatarRes)
                setTextViewText(R.id.widget_mode, modeLabel)
                setTextViewText(R.id.widget_bubble, bubbleText)
                setTextViewText(R.id.widget_btn_sleep, sleepLabel)

                // Tap Yuna portrait -> cycle mood/greeting
                setOnClickPendingIntent(
                    R.id.widget_avatar,
                    broadcastPendingIntent(context, ACTION_TAP_YUNA, 101)
                )

                // Tap Sleep/Wake -> toggle sleepy mode
                setOnClickPendingIntent(
                    R.id.widget_btn_sleep,
                    broadcastPendingIntent(context, ACTION_TOGGLE_SLEEP, 102)
                )

                // Tap Chat or root -> open app
                val chatIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val chatPending = PendingIntent.getActivity(
                    context,
                    201,
                    chatIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_btn_chat, chatPending)
                setOnClickPendingIntent(R.id.widget_root, chatPending)

                // Tap Voice -> open app and start voice chat
                val voiceIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(EXTRA_OPEN_VOICE, true)
                }
                val voicePending = PendingIntent.getActivity(
                    context,
                    202,
                    voiceIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_btn_voice, voicePending)
            }

            manager.updateAppWidget(appWidgetId, views)
        }

        private fun broadcastPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, YunaWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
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
            updateWidget(context, appWidgetManager, id)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        when (intent.action) {
            ACTION_TAP_YUNA -> {
                val current = prefs.getInt(KEY_MOOD, MOOD_IDLE)
                val nextMood = when (current) {
                    MOOD_SLEEPY -> MOOD_HAPPY
                    MOOD_HAPPY -> MOOD_IDLE
                    else -> MOOD_HAPPY
                }
                val nextIdx = (prefs.getInt(KEY_LINE_INDEX, 0) + 1) % 3
                prefs.edit()
                    .putInt(KEY_MOOD, nextMood)
                    .putInt(KEY_LINE_INDEX, nextIdx)
                    .apply()
                updateAll(context)
            }
            ACTION_TOGGLE_SLEEP -> {
                val current = prefs.getInt(KEY_MOOD, MOOD_IDLE)
                val nextMood = if (current == MOOD_SLEEPY) MOOD_IDLE else MOOD_SLEEPY
                prefs.edit()
                    .putInt(KEY_MOOD, nextMood)
                    .apply()
                updateAll(context)
            }
        }
    }
}
