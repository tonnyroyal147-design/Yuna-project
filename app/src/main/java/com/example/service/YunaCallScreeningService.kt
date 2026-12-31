package com.example.service

import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log

/**
 * Official Android CallScreeningService (API 29+, requires zero READ_CALL_LOG permission).
 * Detects incoming calls matching the user's mode (All / Unknown callers), resolves the caller's
 * target language from E.164 prefix, posts actionable Call Assistant controls, and optionally
 * auto-answers + speaks the localized greeting over speakerphone when explicitly enabled.
 */
class YunaCallScreeningService : CallScreeningService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onScreenCall(callDetails: Call.Details) {
        // Never block, reject, or hide the call from the user's dialer
        respondToCall(callDetails, CallResponse.Builder().build())

        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return

        val ctx = applicationContext
        CallAssistantManager.refreshPermissions(ctx)
        val state = CallAssistantManager.state.value
        val contactName = callDetails.contactDisplayName?.toString()
        val callerNumber = callDetails.handle?.schemeSpecificPart.orEmpty()

        if (!CallAssistantManager.shouldHandleIncomingCall(state, contactName)) return

        val (language, greeting) = CallAssistantManager.buildGreetingForCaller(
            state = state,
            callerNumber = callerNumber
        )

        CallAssistantManager.postIncomingCallNotification(
            context = ctx,
            callerNumber = callerNumber,
            callerName = contactName,
            language = language,
            greetingText = greeting
        )

        if (state.isReadyForAutoAnswer) {
            CallAssistantManager.logCallEvent(
                context = ctx,
                callerNumber = callerNumber,
                callerName = contactName,
                language = language,
                actionTaken = "Auto-answered · Speaker greeting",
                greetingUsed = greeting,
                platform = com.example.model.CallPlatform.PHONE.displayName,
                direction = com.example.model.CallDirection.ANSWERED.label
            )
            // Short natural delay so the audio path finishes routing before answering & speaking
            mainHandler.postDelayed({
                val answered = CallAssistantManager.answerIncomingCall(ctx)
                if (answered.isSuccess) {
                    mainHandler.postDelayed({
                        CallAssistantManager.speakGreetingWithRouter(
                            context = ctx,
                            greetingText = greeting,
                            languageTag = language.bcp47Tag,
                            useSpeakerphone = state.autoSpeakerphoneEnabled
                        )
                    }, 900L)
                } else {
                    Log.w("YunaCallScreening", "Auto-answer failed: ${answered.exceptionOrNull()?.message}")
                }
            }, 1_600L)
        } else {
            CallAssistantManager.logCallEvent(
                context = ctx,
                callerNumber = callerNumber,
                callerName = contactName,
                language = language,
                actionTaken = "Notified · Ready to greet",
                greetingUsed = greeting,
                platform = com.example.model.CallPlatform.PHONE.displayName,
                direction = com.example.model.CallDirection.INCOMING.label
            )
        }
    }
}
