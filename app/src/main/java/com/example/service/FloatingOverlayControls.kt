package com.example.service

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import com.example.R
import com.example.data.AiKeyStore
import com.example.data.AiProviderClient
import com.example.data.OnDeviceLiteRtRepository
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainRouter
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
import com.example.wake.DeviceActionExecutor
import com.example.wake.OfflineCommandRouter
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

/**
 * Pure Kotlin sizing and anchor geometry for floating Yuna and her compact floating keyboard icon.
 */
object FloatingOverlayGeometry {
    const val BASE_HEIGHT_DP = 148f
    const val NORMAL_ASPECT = 2f / 3f
    const val CHIBI_HEIGHT_FACTOR = 0.78f
    const val CHIBI_ASPECT = 0.76f
    const val KEYBOARD_SIZE_DP = 48f

    fun computeAvatarSizePx(
        sizeScale: Float,
        chibiMode: Boolean,
        density: Float
    ): Pair<Int, Int> {
        val safeScale = sizeScale.coerceIn(0.6f, 1.4f)
        val safeDensity = density.coerceAtLeast(0.5f)
        val heightFactor = if (chibiMode) CHIBI_HEIGHT_FACTOR else 1.0f
        val aspect = if (chibiMode) CHIBI_ASPECT else NORMAL_ASPECT
        val minHeightPx = (68f * safeDensity).roundToInt()
        val minWidthPx = (52f * safeDensity).roundToInt()
        val heightPx = (BASE_HEIGHT_DP * safeScale * heightFactor * safeDensity).roundToInt()
            .coerceAtLeast(minHeightPx)
        val widthPx = (heightPx * aspect).roundToInt().coerceAtLeast(minWidthPx)
        return widthPx to heightPx
    }

    fun computeKeyboardAnchor(
        avatarX: Int,
        avatarY: Int,
        avatarW: Int,
        avatarH: Int,
        buttonSizePx: Int,
        gapPx: Int,
        screenW: Int,
        screenH: Int,
        marginPx: Int
    ): Pair<Int, Int> {
        val placeLeft = avatarX + avatarW / 2 > screenW / 2
        val rawX = if (placeLeft) {
            avatarX - buttonSizePx - gapPx
        } else {
            avatarX + avatarW + gapPx
        }
        val rawY = avatarY + avatarH - buttonSizePx
        val maxX = (screenW - buttonSizePx - marginPx).coerceAtLeast(marginPx)
        val maxY = (screenH - buttonSizePx - marginPx).coerceAtLeast(marginPx)
        return rawX.coerceIn(marginPx, maxX) to rawY.coerceIn(marginPx, maxY)
    }
}

/**
 * Circular 48dp floating keyboard icon tucked beside floating Yuna so the user can type
 * over any app without switching back to Yuna.
 */
class FloatingKeyboardButtonView(
    context: Context,
    contentDesc: String,
    onClick: () -> Unit
) : ImageButton(context) {
    init {
        setImageResource(android.R.drawable.ic_menu_edit)
        setColorFilter(Color.WHITE)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        val pad = dp(12f)
        setPadding(pad, pad, pad, pad)
        contentDescription = contentDesc
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(228, 72, 54, 108))
            setStroke(dp(1.2f), Color.argb(165, 224, 210, 255))
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(90, 255, 255, 255)),
            circle,
            mask
        )
        elevation = dp(4f).toFloat()
        setOnClickListener { onClick() }
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}

/**
 * Compact floating input bar for typing to Yuna directly over another app.
 * Hosted in its own focusable WindowManager overlay only while open.
 */
class FloatingChatInputBar(
    context: Context,
    hint: String,
    sendCd: String,
    closeCd: String,
    onSend: (String) -> Unit,
    onClose: () -> Unit
) : LinearLayout(context) {

    val input: EditText

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10f), dp(6f), dp(6f), dp(6f))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(26f).toFloat()
            setColor(Color.argb(246, 38, 30, 56))
            setStroke(dp(1.2f), Color.argb(130, 206, 186, 255))
        }

        input = EditText(context).apply {
            this.hint = hint
            setHintTextColor(Color.argb(175, 220, 210, 240))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            background = null
            maxLines = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    submit(onSend)
                    true
                } else {
                    false
                }
            }
        }
        addView(input, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(4f)
            marginEnd = dp(4f)
        })

        val btnSize = dp(48f)
        val sendBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_send)
            setColorFilter(Color.WHITE)
            contentDescription = sendCd
            setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
            background = circleRipple(Color.argb(245, 134, 96, 224))
            setOnClickListener { submit(onSend) }
        }
        addView(sendBtn, LayoutParams(btnSize, btnSize))

        val closeBtn = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.argb(225, 240, 232, 255))
            contentDescription = closeCd
            setPadding(dp(13f), dp(13f), dp(13f), dp(13f))
            background = circleRipple(Color.argb(80, 255, 255, 255))
            setOnClickListener { onClose() }
        }
        addView(closeBtn, LayoutParams(btnSize, btnSize).apply {
            marginStart = dp(2f)
        })
    }

    private fun submit(onSend: (String) -> Unit) {
        val text = input.text?.toString()?.trim().orEmpty()
        if (text.isNotEmpty()) {
            input.setText("")
            onSend(text)
        }
    }

    private fun circleRipple(color: Int): RippleDrawable {
        val oval = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(90, 255, 255, 255)),
            oval,
            mask
        )
    }

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()
}

/**
 * Handles messages typed directly into floating Yuna's inline keyboard bar over other apps.
 * Reuses offline commands, on-device LiteRT-LM, and configured provider routing with zero
 * silent cloud fallbacks.
 */
object FloatingQuickReplyRouter {
    suspend fun reply(
        context: Context,
        message: String,
        prefsRepo: YunaPreferencesRepository,
        aiKeyStore: AiKeyStore,
        aiClient: AiProviderClient,
        aiRepo: YunaAiRepository
    ): String {
        val offlineCmd = OfflineCommandRouter.parse(message)
        if (offlineCmd != null) {
            val out = DeviceActionExecutor.executeOffline(
                context = context,
                command = offlineCmd,
                prefsRepo = prefsRepo,
                isLocked = false
            )
            return "$out\n— On-device · Local command"
        }

        val stored = prefsRepo.storedData.first()
        val aiModels = stored.aiModels
        val isOnline = DeviceActionExecutor.isOnline(context)
        val decision = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = isOnline,
            startedOfflineInAuto = stored.startedOfflineInAuto,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )

        return when (decision) {
            is BrainRouteDecision.Blocked -> decision.message
            is BrainRouteDecision.AskOnlineConfirmation -> {
                if (decision.startedOfflineWarning) {
                    "This chat started offline — open Yuna to confirm before sending online."
                } else {
                    "Quick chat is on-device — open Yuna to approve sending online."
                }
            }
            is BrainRouteDecision.AskGeminiFallback -> {
                "That request needs Gemini features — open Yuna to approve."
            }
            is BrainRouteDecision.ExecuteOnDevice -> {
                val modelPath = aiModels.onDevice.filePath
                val localRepo = OnDeviceLiteRtRepository(context.applicationContext)
                if (!localRepo.hasExistingModel(modelPath)) {
                    return "No on-device model imported yet. Open AI Models in Yuna to add a .litertlm file."
                }
                if (decision.markStartedOffline) {
                    prefsRepo.saveStartedOfflineInAuto(true)
                }
                try {
                    val raw = localRepo.streamReply(
                        modelPath = modelPath,
                        mode = stored.selectedMode,
                        memory = stored.memory,
                        history = stored.messages.takeLast(4),
                        userMessage = message,
                        onPartial = {}
                    )
                    val clean = aiRepo.parseReplyTags(raw).cleanText.ifBlank {
                        "I didn't get a reply. Try again in a moment."
                    }
                    val badge = AiBrainRouter.formatModelBadge(
                        context.getString(AiProvider.ON_DEVICE.labelRes),
                        aiModels.onDevice.fileName.ifBlank { AiProvider.ON_DEVICE.defaultQuickModel }
                    )
                    "$clean\n— $badge"
                } catch (_: Exception) {
                    "I couldn't run your on-device model right now. Open Yuna to check it."
                } finally {
                    localRepo.unloadBlocking()
                }
            }
            is BrainRouteDecision.ExecuteCloud -> {
                val provider = decision.provider
                val model = decision.modelName
                runCatching {
                    val (raw, actualModel) = if (provider == AiProvider.GEMINI && !aiKeyStore.hasKey(AiProvider.GEMINI)) {
                        val res = aiRepo.streamReplyWithModel(
                            history = stored.messages.takeLast(6),
                            userMessage = message,
                            mode = stored.selectedMode,
                            memory = stored.memory,
                            screenFrame = null,
                            onPartial = {}
                        )
                        res.rawText to res.usedModel
                    } else {
                        val key = aiKeyStore.getKey(provider).orEmpty()
                        if (key.isBlank()) {
                            return "No API key saved for ${context.getString(provider.labelRes)}. Open AI Models in Yuna to add one."
                        }
                        val out = aiClient.generateReply(
                            provider = provider,
                            rawBaseUrl = aiModels.effectiveBaseUrl(provider),
                            modelName = model,
                            apiKey = key,
                            mode = stored.selectedMode,
                            memory = stored.memory,
                            history = stored.messages.takeLast(6),
                            userMessage = message,
                            screenFrame = null
                        )
                        out to model
                    }
                    val clean = aiRepo.parseReplyTags(raw).cleanText
                    if (clean.isBlank()) {
                        "I didn't get a reply. Try again."
                    } else {
                        val badge = AiBrainRouter.formatModelBadge(
                            context.getString(provider.labelRes),
                            actualModel
                        )
                        "$clean\n— $badge"
                    }
                }.getOrElse {
                    "Couldn't reach ${context.getString(provider.labelRes)} right now."
                }
            }
        }
    }
}
