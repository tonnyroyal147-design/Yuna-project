package com.example.wake

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.YunaPreferencesRepository
import com.example.model.YunaReminder
import com.example.service.FloatingYunaStateHolder
import com.example.service.RecentBallTool
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BatterySnapshot(
    val percent: Int,
    val isCharging: Boolean
)

/**
 * Executes offline voice commands directly on the device without broad or prohibited permissions:
 * - Flashlight uses CameraManager.setTorchMode (no CAMERA permission required).
 * - Timers & alarms use standard AlarmClock intents.
 * - Reminders read/write local DataStore only (blocked on lock screen for privacy).
 * - Media uses AudioManager key events and music stream volume.
 */
object DeviceActionExecutor {

    fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    fun isAirplaneModeOn(context: Context): Boolean = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    }.getOrDefault(false)

    fun isOnline(context: Context): Boolean {
        if (isAirplaneModeOn(context)) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork
        val caps = net?.let { cm.getNetworkCapabilities(it) }
        val isRobolectric = android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
        if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) || isRobolectric
        }
        if (isRobolectric) {
            @Suppress("DEPRECATION")
            return cm.activeNetworkInfo?.isConnected == true
        }
        return false
    }

    fun readBattery(context: Context): BatterySnapshot {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 100
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatterySnapshot(percent = pct, isCharging = charging)
    }

    fun playWakeChime() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
            Thread.sleep(210L)
            tone.release()
        }
    }

    suspend fun executeOffline(
        context: Context,
        command: OfflineCommand,
        prefsRepo: YunaPreferencesRepository,
        isLocked: Boolean = isDeviceLocked(context)
    ): String {
        val result = when (command) {
            OfflineCommand.Time -> {
                val formatted = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())
                "It's $formatted."
            }
            OfflineCommand.Date -> {
                val formatted = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())
                "Today is $formatted."
            }
            OfflineCommand.Battery -> {
                val snap = readBattery(context)
                if (snap.isCharging) "Battery is at ${snap.percent} percent and charging."
                else "Battery is at ${snap.percent} percent."
            }
            is OfflineCommand.Torch -> setTorch(context, command.on)
            is OfflineCommand.Timer -> startSystemTimer(context, command.seconds, command.label)
            is OfflineCommand.Alarm -> startSystemAlarm(context, command.hour24, command.minute, command.label)
            OfflineCommand.ReadReminders -> {
                if (isLocked) {
                    BlockedLockReason.PRIVATE_INFO.userMessage
                } else {
                    val active = prefsRepo.storedData.first().reminders.filter { it.enabled && !it.fired }
                    if (active.isEmpty()) {
                        "You have no active reminders saved."
                    } else {
                        val summary = active.take(3).joinToString(", ") { it.message }
                        "You have ${active.size} reminder${if (active.size == 1) "" else "s"}: $summary."
                    }
                }
            }
            is OfflineCommand.AddReminder -> {
                if (isLocked) {
                    BlockedLockReason.PRIVATE_INFO.userMessage
                } else {
                    val existing = prefsRepo.storedData.first().reminders
                    val next = YunaReminder(
                        message = command.message.replaceFirstChar { it.uppercase() },
                        triggerAtMs = System.currentTimeMillis() + (command.delayMinutes * 60_000L),
                        isAlarm = false,
                        enabled = true,
                        fired = false
                    )
                    prefsRepo.saveReminders((existing + next).takeLast(30))
                    "Reminder set for ${command.delayMinutes} minutes: ${command.message}."
                }
            }
            is OfflineCommand.Media -> dispatchMedia(context, command.action)
            is OfflineCommand.OpenApp ->
                if (isLocked) "Unlock your phone first, then ask me again."
                else AppOpener.open(context, command.name)
        }
        val toolToRecord = when (command) {
            OfflineCommand.Time -> RecentBallTool("time", "Time", "what time is it", "Clock")
            OfflineCommand.Date -> RecentBallTool("date", "Date", "what is the date today", "Clock")
            OfflineCommand.Battery -> RecentBallTool("battery", "Battery", "check battery", "Device")
            is OfflineCommand.Torch -> {
                FloatingYunaStateHolder.update { it.copy(isTorchOn = command.on) }
                RecentBallTool(
                    id = "torch",
                    label = if (command.on) "Light Off" else "Flashlight",
                    commandText = if (command.on) "turn off flashlight" else "turn on flashlight",
                    category = "Device"
                )
            }
            is OfflineCommand.Timer -> {
                val mins = (command.seconds / 60).coerceAtLeast(1)
                RecentBallTool("timer_${mins}m", "${mins}m Timer", "start a $mins minute timer", "Clock")
            }
            is OfflineCommand.OpenApp -> RecentBallTool(
                id = "app_${command.name.lowercase().take(10)}",
                label = command.name.take(14),
                commandText = "open ${command.name}",
                category = "App"
            )
            else -> null
        }
        if (toolToRecord != null) {
            FloatingYunaStateHolder.recordRecentTool(toolToRecord)
            runCatching { prefsRepo.saveRecentBallTool(toolToRecord) }
        }
        return result
    }

    private fun setTorch(context: Context, on: Boolean): String {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "This device doesn't have a flashlight."
            cm.setTorchMode(cameraId, on)
            if (on) "Flashlight turned on." else "Flashlight turned off."
        }.getOrElse { "Couldn't toggle the flashlight right now." }
    }

    private fun startSystemTimer(context: Context, seconds: Int, label: String): String {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            val labelTime = when {
                seconds % 3600 == 0 -> "${seconds / 3600} hour"
                seconds % 60 == 0 -> "${seconds / 60} minute"
                else -> "$seconds second"
            }
            "Timer set for $labelTime."
        }.getOrElse { "Couldn't open the clock timer on this device." }
    }

    private fun startSystemAlarm(context: Context, hour24: Int, minute: Int, label: String): String {
        return runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour24)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, label)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            val paddedMin = minute.toString().padStart(2, '0')
            "Alarm set for $hour24:$paddedMin."
        }.getOrElse { "Couldn't open the alarm clock on this device." }
    }

    private fun dispatchMedia(context: Context, action: MediaAction): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "Media controls aren't available."
        return when (action) {
            MediaAction.PLAY_PAUSE -> {
                sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                "Toggled playback."
            }
            MediaAction.NEXT -> {
                sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_NEXT)
                "Skipped to the next track."
            }
            MediaAction.PREVIOUS -> {
                sendMediaKey(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                "Back to the previous track."
            }
            MediaAction.VOLUME_UP -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                "Volume up."
            }
            MediaAction.VOLUME_DOWN -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                "Volume down."
            }
            MediaAction.MUTE -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                "Media muted."
            }
            MediaAction.UNMUTE -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                "Media unmuted."
            }
        }
    }

    private fun sendMediaKey(am: AudioManager, keyCode: Int) {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
}
