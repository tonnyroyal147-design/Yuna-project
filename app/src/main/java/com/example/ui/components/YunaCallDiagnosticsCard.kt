package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.CallAssistantState

/**
 * Built-in Call Assistant readiness check with 1-tap fixes and a live greeting voice test.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YunaCallDiagnosticsCard(
    state: CallAssistantState,
    activeVoiceName: String,
    resolvedLanguageName: String,
    onRequestScreeningRole: () -> Unit,
    onRequestCallPermissions: () -> Unit,
    onTestGreeting: () -> Unit,
    onOpenVoiceStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionsOk = state.hasAnswerPermission && state.hasPhoneStatePermission
    val greetingOk = state.defaultGreeting.isNotBlank()
    val checksPassed = listOf(
        state.enabled,
        state.hasScreeningRole,
        permissionsOk,
        greetingOk
    ).count { it }
    val allReady = checksPassed == 4

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            if (allReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("call_diagnostics_card")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = null,
                    tint = if (allReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Call Diagnostics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$checksPassed/4 checks ready · $resolvedLanguageName · $activeVoiceName",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            DiagnosticRow(
                label = "Call Assistant enabled",
                detail = if (state.enabled) "Active for incoming screening" else "Turn on in Setup & Rules",
                ok = state.enabled
            )
            DiagnosticRow(
                label = "Caller Screening role",
                detail = if (state.hasScreeningRole) "Granted" else "Tap Fix Role below to enable detection",
                ok = state.hasScreeningRole
            )
            DiagnosticRow(
                label = "Phone & answer permissions",
                detail = if (permissionsOk) "Granted" else "Tap Fix Permissions to allow call actions",
                ok = permissionsOk
            )
            DiagnosticRow(
                label = "Greeting script",
                detail = if (greetingOk) state.defaultGreeting.take(42) else "Add a greeting message in Scripts",
                ok = greetingOk
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onTestGreeting,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_diagnostics_test_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Voice Call")
                }
                if (!state.hasScreeningRole) {
                    OutlinedButton(
                        onClick = onRequestScreeningRole,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("call_diagnostics_fix_role")
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Fix Role")
                    }
                }
                if (!permissionsOk) {
                    OutlinedButton(
                        onClick = onRequestCallPermissions,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("call_diagnostics_fix_perms")
                    ) {
                        Text("Fix Permissions")
                    }
                }
                OutlinedButton(
                    onClick = onOpenVoiceStudio,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("call_diagnostics_voice_button")
                ) {
                    Text("Voice Studio")
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    detail: String,
    ok: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = if (ok) "Ready" else "Needs attention",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
