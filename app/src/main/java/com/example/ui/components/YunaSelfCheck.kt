package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.HandsModeStateHolder
import com.example.service.YunaHandsAccessibilityService
import com.example.service.YunaLedgeAccessibilityService
import com.example.wake.VoskWakeWordEngine

private data class CheckItem(val title: String, val ok: Boolean, val fix: Intent?)

private fun runChecks(context: Context): List<CheckItem> {
    val accessibility = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    val appPage = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    )
    val power = context.getSystemService(PowerManager::class.java)
    return listOf(
        CheckItem("Floating helper is on", YunaLedgeAccessibilityService.instance != null, accessibility),
        CheckItem("Yuna Hands is on", YunaHandsAccessibilityService.instance != null, accessibility),
        CheckItem("Hands mode switch is on", HandsModeStateHolder.state.value.enabled, null),
        CheckItem(
            "Microphone is allowed",
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
            appPage
        ),
        CheckItem(
            "Battery saver will not stop me",
            power?.isIgnoringBatteryOptimizations(context.packageName) == true,
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        ),
        CheckItem("Offline voice model is installed", VoskWakeWordEngine.isModelInstalled(context), null)
    )
}

/** A short list of what still needs switching on. Tap a line with a cross to fix it. */
@Composable
fun YunaSelfCheck() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var results by remember { mutableStateOf<List<CheckItem>?>(null) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && results != null) {
                results = runChecks(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { results = if (results == null) runChecks(context) else null }) {
            Text(if (results == null) "Self-check" else "Hide self-check")
        }
        results?.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(enabled = !item.ok && item.fix != null) {
                        item.fix?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = (if (item.ok) "✅  " else "❌  ") + item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
