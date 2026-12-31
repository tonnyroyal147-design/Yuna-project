package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.CallAssistantMode
import com.example.model.CallAssistantState
import com.example.model.CallDirection
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.model.DetectedLanguage
import com.example.model.VoiceSettingsState
import com.example.model.YunaExpression
import com.example.voice.CallerLanguageResolver
import com.example.voice.LanguageDetector
import com.example.voice.YunaTtsRouter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Coordinates Yuna's Android Call Assistant:
 * - Tracks CallScreeningService role & runtime phone permissions.
 * - Resolves the caller's target language from country code or spoken text.
 * - Answers ringing calls via TelecomManager.acceptRingingCall() when explicitly authorized.
 * - Speaks multilingual greetings using the user's selected/cloned voice over speakerphone
 *   (Android blocks direct synthetic audio injection into cellular uplink streams on consumer devices).
 */
object CallAssistantManager {

    private const val TAG = "YunaCallAssistant"
    const val CHANNEL_ID = "yuna_call_assistant_channel"
    private const val NOTIFICATION_ID = 7401

    const val ACTION_SPEAK_GREETING = "com.example.action.CALL_SPEAK_GREETING"
    const val ACTION_ANSWER_CALL = "com.example.action.CALL_ANSWER"
    const val EXTRA_CALLER_NUMBER = "extra_caller_number"
    const val EXTRA_GREETING_TEXT = "extra_greeting_text"
    const val EXTRA_LANGUAGE_TAG = "extra_language_tag"

    private val _state = MutableStateFlow(CallAssistantState())
    val state: StateFlow<CallAssistantState> = _state.asStateFlow()

    @Volatile
    private var cachedVoiceSettings: VoiceSettingsState = VoiceSettingsState()
    private var onStateChangedListener: ((CallAssistantState) -> Unit)? = null

    fun bindPersistenceListener(listener: ((CallAssistantState) -> Unit)?) {
        onStateChangedListener = listener
    }

    fun updateVoiceSettings(settings: VoiceSettingsState) {
        cachedVoiceSettings = settings
    }

    fun currentVoiceSettings(): VoiceSettingsState = cachedVoiceSettings

    fun applyPersistedState(persisted: CallAssistantState, context: Context) {
        val snap = CallJournalDocumentStore.loadSnapshot(context)
        val mergedLogs = if (snap.entries.isNotEmpty()) snap.entries else persisted.callLogs
        _state.value = withSystemPermissionState(
            persisted.copy(
                callLogs = mergedLogs,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            ),
            context
        )
    }

    fun syncJournalSnapshot(context: Context) {
        val snap = CallJournalDocumentStore.loadSnapshot(context)
        updateState(context) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    fun updateState(context: Context, transform: (CallAssistantState) -> CallAssistantState) {
        var next = _state.value
        _state.update { current ->
            next = withSystemPermissionState(transform(current), context)
            next
        }
        onStateChangedListener?.invoke(next)
    }

    fun refreshPermissions(context: Context) {
        _state.update { withSystemPermissionState(it, context) }
    }

    fun withSystemPermissionState(state: CallAssistantState, context: Context): CallAssistantState {
        val roleGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        } else {
            false
        }
        val answerGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
        val phoneStateGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        return state.copy(
            hasScreeningRole = roleGranted,
            hasAnswerPermission = answerGranted,
            hasPhoneStatePermission = phoneStateGranted
        )
    }

    fun shouldHandleIncomingCall(
        state: CallAssistantState,
        contactDisplayName: String?
    ): Boolean {
        if (!state.enabled || state.mode == CallAssistantMode.OFF) return false
        return when (state.mode) {
            CallAssistantMode.ALL -> true
            CallAssistantMode.UNKNOWN_ONLY -> contactDisplayName.isNullOrBlank()
            CallAssistantMode.OFF -> false
        }
    }

    fun buildGreetingForCaller(
        state: CallAssistantState,
        callerNumber: String?,
        spokenSample: String? = null
    ): Pair<DetectedLanguage, String> {
        val targetLang = CallerLanguageResolver.resolveTargetLanguage(
            overrideTag = state.targetLanguageOverride,
            autoSwitch = state.autoSwitchLanguage,
            callerNumber = callerNumber,
            spokenOrTextSample = spokenSample
        )
        val greeting = if (targetLang.iso639 == "en" && state.defaultGreeting.isNotBlank()) {
            state.defaultGreeting.trim()
        } else {
            LanguageDetector.localizedGreeting(targetLang.bcp47Tag)
        }
        return targetLang to greeting
    }

    fun logCallEvent(
        context: Context,
        callerNumber: String,
        callerName: String?,
        language: DetectedLanguage,
        actionTaken: String,
        greetingUsed: String,
        platform: String = CallPlatform.PHONE.displayName,
        direction: String = CallDirection.INCOMING.label,
        relationship: String = "",
        notes: String = "",
        memoAudioPath: String = ""
    ) {
        val matchedPerson = CallJournalDocumentStore.findMatchingPerson(
            context,
            callerNumber.ifBlank { callerName.orEmpty() }
        ) ?: callerName?.takeIf { it.isNotBlank() }?.let { CallJournalDocumentStore.findMatchingPerson(context, it) }

        val label = callerName?.takeIf { it.isNotBlank() }
            ?: matchedPerson?.displayName?.takeIf { it.isNotBlank() }
            ?: callerNumber.ifBlank { "Private Caller" }
        val resolvedRelationship = relationship.trim().ifBlank { matchedPerson?.relationship.orEmpty() }

        val entry = CallEventLog(
            id = "call_${UUID.randomUUID().toString().take(8)}",
            timestampMs = System.currentTimeMillis(),
            callerLabel = label,
            phoneNumber = callerNumber.ifBlank { matchedPerson?.phoneOrHandle.orEmpty() },
            languageCode = language.bcp47Tag,
            languageName = language.displayName,
            actionTaken = actionTaken,
            greetingUsed = greetingUsed,
            platform = platform,
            direction = direction,
            relationship = resolvedRelationship,
            notes = notes,
            memoAudioPath = memoAudioPath
        )
        val snap = CallJournalDocumentStore.appendCallEntry(context, entry)
        updateState(context) { current ->
            current.copy(
                activeCallerNumber = entry.phoneNumber,
                activeCallerLanguage = language.displayName,
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    fun placeCallAndLog(
        context: Context,
        platform: CallPlatform,
        targetInput: String,
        relationship: String = "",
        notes: String = ""
    ): SocialCallLaunchResult {
        val result = SocialCallLauncher.placeCall(
            context = context,
            platform = platform,
            targetInput = targetInput,
            relationshipInput = relationship
        )
        val (lang, _) = buildGreetingForCaller(_state.value, result.resolvedTarget)
        logCallEvent(
            context = context,
            callerNumber = result.resolvedTarget,
            callerName = result.resolvedName,
            language = lang,
            actionTaken = if (result.opened) "Opened ${platform.displayName} call" else "Attempted ${platform.displayName} call",
            greetingUsed = "",
            platform = platform.displayName,
            direction = CallDirection.OUTGOING.label,
            relationship = result.relationship,
            notes = notes
        )
        return result
    }

    fun savePersonProfile(context: Context, profile: CallerPersonProfile) {
        val snap = CallJournalDocumentStore.upsertPersonProfile(context, profile)
        updateState(context) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    fun deletePersonProfile(context: Context, personId: String) {
        val snap = CallJournalDocumentStore.deletePersonProfile(context, personId)
        updateState(context) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    fun updateCallEntryDetails(
        context: Context,
        entryId: String,
        callerName: String? = null,
        relationship: String? = null,
        notes: String? = null,
        memoAudioPath: String? = null
    ) {
        val snap = CallJournalDocumentStore.updateEntryDetails(
            context = context,
            entryId = entryId,
            callerName = callerName,
            relationship = relationship,
            notes = notes,
            memoAudioPath = memoAudioPath
        )
        updateState(context) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    fun logManualCallMemo(
        context: Context,
        platform: CallPlatform,
        callerNameOrHandle: String,
        relationship: String = "",
        notes: String = "",
        direction: String = CallDirection.INCOMING.label
    ): CallEventLog {
        val appCtx = context.applicationContext
        val lang = CallerLanguageResolver.resolveTargetLanguage(
            overrideTag = cachedVoiceSettings.preferredLanguageTag,
            autoSwitch = cachedVoiceSettings.autoSwitchLanguage,
            callerNumber = callerNameOrHandle,
            spokenOrTextSample = notes
        )
        val entry = CallEventLog(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            callerLabel = callerNameOrHandle.trim().ifBlank { "Unknown caller" }.take(80),
            phoneNumber = callerNameOrHandle.trim().take(60),
            languageCode = lang.bcp47Tag,
            languageName = lang.displayName,
            actionTaken = "Logged from memo",
            greetingUsed = "",
            platform = platform.displayName,
            direction = direction,
            relationship = relationship.trim().take(60),
            notes = notes.trim().take(500)
        )
        val snap = CallJournalDocumentStore.appendCallEntry(appCtx, entry)
        updateState(appCtx) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText,
                statusNotice = "Logged ${entry.callerLabel} (${platform.displayName}) to Call Journal."
            )
        }
        return entry
    }

    fun clearCallJournal(context: Context) {
        val snap = CallJournalDocumentStore.clearAll(context)
        updateState(context) { current ->
            current.copy(
                callLogs = snap.entries,
                knownPeople = snap.people,
                journalFilePath = snap.filePath,
                journalFileSizeBytes = snap.fileSizeBytes,
                journalPreviewText = snap.documentText
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun answerIncomingCall(context: Context): Result<Unit> = runCatching {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            throw SecurityException("Grant Answer Phone Calls permission first.")
        }
        val telecom = context.getSystemService(TelecomManager::class.java)
            ?: throw IllegalStateException("Telecom service unavailable.")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            telecom.acceptRingingCall()
        } else {
            throw UnsupportedOperationException("Auto-answer requires Android 8.0+.")
        }
    }

    fun enableSpeakerphone(context: Context, enabled: Boolean) {
        runCatching {
            val audio = context.getSystemService(AudioManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speaker = audio.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) audio.setCommunicationDevice(speaker)
                } else {
                    audio.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                audio.isSpeakerphoneOn = enabled
            }
        }.onFailure { Log.w(TAG, "Speakerphone toggle failed", it) }
    }

    fun speakGreetingWithRouter(
        context: Context,
        greetingText: String,
        languageTag: String,
        useSpeakerphone: Boolean
    ) {
        if (useSpeakerphone) enableSpeakerphone(context, true)
        val router = YunaTtsRouter(context.applicationContext)
        router.updateSettings(cachedVoiceSettings)
        router.speak(
            text = greetingText,
            expression = YunaExpression.TALKING,
            overrideLanguageTag = languageTag,
            awaitCompletion = true,
            onComplete = {
                router.release()
            }
        )
    }

    fun createSmsIntent(phoneNumber: String, body: String): Intent {
        val clean = phoneNumber.replace(Regex("[^+0-9*#]"), "")
        return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$clean")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun postIncomingCallNotification(
        context: Context,
        callerNumber: String,
        callerName: String?,
        language: DetectedLanguage,
        greetingText: String
    ) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannel(nm)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            7410,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val greetIntent = Intent(context, CallAssistantActionReceiver::class.java).apply {
            action = ACTION_SPEAK_GREETING
            putExtra(EXTRA_CALLER_NUMBER, callerNumber)
            putExtra(EXTRA_GREETING_TEXT, greetingText)
            putExtra(EXTRA_LANGUAGE_TAG, language.bcp47Tag)
        }
        val greetPending = PendingIntent.getBroadcast(
            context,
            7411,
            greetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, CallAssistantActionReceiver::class.java).apply {
            action = ACTION_ANSWER_CALL
            putExtra(EXTRA_CALLER_NUMBER, callerNumber)
            putExtra(EXTRA_GREETING_TEXT, greetingText)
            putExtra(EXTRA_LANGUAGE_TAG, language.bcp47Tag)
        }
        val answerPending = PendingIntent.getBroadcast(
            context,
            7412,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val matched = CallJournalDocumentStore.findMatchingPerson(context, callerNumber.ifBlank { callerName.orEmpty() })
        val title = buildString {
            append(callerName?.takeIf { it.isNotBlank() } ?: matched?.displayName ?: callerNumber.ifBlank { "Incoming Call" })
            if (!matched?.relationship.isNullOrBlank()) {
                append(" (${matched?.relationship})")
            }
        }
        val text = "Target language: ${language.displayName} · Logged to Call Journal"
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_talk)
            .setContentTitle("Yuna Call Assistant: $title")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$text\n\"$greetingText\""))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "Speak Greeting", greetPending)

        if (_state.value.hasAnswerPermission) {
            builder.addAction(0, "Answer", answerPending)
        }

        if (callerNumber.isNotBlank()) {
            val smsPending = PendingIntent.getActivity(
                context,
                7413,
                createSmsIntent(callerNumber, _state.value.smsFallbackTemplate),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Text", smsPending)
        }

        runCatching { nm.notify(NOTIFICATION_ID, builder.build()) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yuna Call Assistant",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts and quick actions for incoming calls answered or greeted by Yuna."
            }
            nm.createNotificationChannel(channel)
        }
    }
}
