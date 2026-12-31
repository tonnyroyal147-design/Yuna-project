package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log

/**
 * Handles Call Assistant notification quick actions ("Speak Greeting" and "Answer").
 */
class CallAssistantActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val greeting = intent.getStringExtra(CallAssistantManager.EXTRA_GREETING_TEXT).orEmpty()
        val langTag = intent.getStringExtra(CallAssistantManager.EXTRA_LANGUAGE_TAG).orEmpty().ifBlank { "en-US" }
        val state = CallAssistantManager.state.value

        when (intent.action) {
            CallAssistantManager.ACTION_SPEAK_GREETING -> {
                if (greeting.isNotBlank()) {
                    CallAssistantManager.speakGreetingWithRouter(
                        context = context.applicationContext,
                        greetingText = greeting,
                        languageTag = langTag,
                        useSpeakerphone = state.autoSpeakerphoneEnabled
                    )
                }
            }
            CallAssistantManager.ACTION_ANSWER_CALL -> {
                val callerNumber = intent.getStringExtra(CallAssistantManager.EXTRA_CALLER_NUMBER).orEmpty()
                val res = CallAssistantManager.answerIncomingCall(context.applicationContext)
                if (res.isSuccess) {
                    val (lang, _) = CallAssistantManager.buildGreetingForCaller(state, callerNumber)
                    CallAssistantManager.logCallEvent(
                        context = context.applicationContext,
                        callerNumber = callerNumber,
                        callerName = null,
                        language = lang,
                        actionTaken = "Answered from notification",
                        greetingUsed = greeting,
                        platform = com.example.model.CallPlatform.PHONE.displayName,
                        direction = com.example.model.CallDirection.ANSWERED.label
                    )
                }
                if (res.isSuccess && greeting.isNotBlank()) {
                    val pendingResult = goAsync()
                    val appCtx = context.applicationContext
                    Handler(Looper.getMainLooper()).postDelayed({
                        try {
                            CallAssistantManager.speakGreetingWithRouter(
                                context = appCtx,
                                greetingText = greeting,
                                languageTag = langTag,
                                useSpeakerphone = state.autoSpeakerphoneEnabled
                            )
                        } finally {
                            pendingResult.finish()
                        }
                    }, 900L)
                } else if (res.isFailure) {
                    Log.w("CallActionReceiver", "Answer failed: ${res.exceptionOrNull()?.message}")
                }
            }
        }
    }
}
