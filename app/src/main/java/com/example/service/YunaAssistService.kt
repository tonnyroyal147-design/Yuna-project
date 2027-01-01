package com.example.service

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.text.InputType
import com.example.MainActivity
import com.example.model.ActionLogSanitizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class AssistContextSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val capturedAtMs: Long = System.currentTimeMillis(),
    val sourcePackage: String = "",
    val title: String = "",
    val extractedText: String = "",
    val webUri: String = "",
    val hasScreenshot: Boolean = false
) {
    val hasUsableContext: Boolean
        get() = extractedText.isNotBlank() || webUri.isNotBlank() || hasScreenshot || title.isNotBlank()

    fun displaySourceLabel(): String = when {
        title.isNotBlank() -> title
        sourcePackage.isNotBlank() -> sourcePackage.substringAfterLast('.')
        webUri.isNotBlank() -> webUri
        else -> "Current screen"
    }
}

object AssistContextHolder {
    private val _snapshot = MutableStateFlow<AssistContextSnapshot?>(null)
    val snapshot: StateFlow<AssistContextSnapshot?> = _snapshot.asStateFlow()

    @Volatile
    private var screenshotBitmap: Bitmap? = null

    fun setSnapshot(context: AssistContextSnapshot?, bitmap: Bitmap? = screenshotBitmap) {
        if (bitmap !== screenshotBitmap) {
            screenshotBitmap?.let { if (!it.isRecycled) it.recycle() }
            screenshotBitmap = bitmap
        }
        _snapshot.value = context?.copy(
            hasScreenshot = bitmap != null && !bitmap.isRecycled
        )
    }

    fun updateScreenshot(bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        val scaled = scaleBitmapForAssist(bitmap, maxDim = 1080)
        screenshotBitmap?.let { if (!it.isRecycled && it !== scaled) it.recycle() }
        screenshotBitmap = scaled
        val existing = _snapshot.value
        _snapshot.value = (existing ?: AssistContextSnapshot(title = "Screen capture")).copy(
            hasScreenshot = true,
            capturedAtMs = System.currentTimeMillis()
        )
    }

    fun getScreenshotCopy(): Bitmap? {
        val bmp = screenshotBitmap ?: return null
        if (bmp.isRecycled) return null
        return runCatching { bmp.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    fun clear() {
        screenshotBitmap?.let { if (!it.isRecycled) it.recycle() }
        screenshotBitmap = null
        _snapshot.value = null
    }

    private fun scaleBitmapForAssist(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) {
            return source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        }
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        val dstW = (w * ratio).toInt().coerceAtLeast(1)
        val dstH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, dstW, dstH, true)
    }
}

object AssistStructureExtractor {
    private const val MAX_COLLECTED_CHARS = 2400

    fun extract(
        structure: AssistStructure?,
        content: AssistContent? = null
    ): AssistContextSnapshot? {
        val webUri = content?.webUri?.toString().orEmpty().trim()
        val pkg = structure?.activityComponent?.packageName.orEmpty().trim()
        var title = ""
        val lines = LinkedHashSet<String>()
        var totalChars = 0

        if (structure != null) {
            val count = structure.windowNodeCount
            for (i in 0 until count) {
                if (totalChars >= MAX_COLLECTED_CHARS) break
                val window = structure.getWindowNodeAt(i) ?: continue
                if (title.isBlank()) {
                    val winTitle = window.title?.toString().orEmpty().trim()
                    if (winTitle.isNotBlank()) {
                        title = ActionLogSanitizer.sanitize(winTitle).take(80)
                    }
                }
                val root = window.rootViewNode ?: continue
                totalChars = traverseViewNode(root, lines, totalChars)
            }
        }

        val combinedText = lines.joinToString("\n").take(MAX_COLLECTED_CHARS)
        val sanitizedUri = if (webUri.isNotBlank()) ActionLogSanitizer.sanitize(webUri) else ""
        if (title.isBlank() && combinedText.isBlank() && sanitizedUri.isBlank() && pkg.isBlank()) {
            return null
        }
        return AssistContextSnapshot(
            sourcePackage = pkg,
            title = title,
            extractedText = combinedText,
            webUri = sanitizedUri,
            hasScreenshot = false
        )
    }

    private fun traverseViewNode(
        node: AssistStructure.ViewNode,
        out: MutableSet<String>,
        currentChars: Int
    ): Int {
        var total = currentChars
        if (total >= MAX_COLLECTED_CHARS) return total

        if (!isSensitivePasswordNode(node)) {
            val rawText = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val candidate = when {
                rawText.length >= 2 -> rawText
                rawDesc.length >= 3 -> rawDesc
                else -> ""
            }
            if (candidate.isNotBlank()) {
                val safe = ActionLogSanitizer.sanitize(candidate.replace(Regex("\\s+"), " "))
                if (safe.length >= 2 && out.add(safe)) {
                    total += safe.length + 1
                }
            }
        }

        for (i in 0 until node.childCount) {
            if (total >= MAX_COLLECTED_CHARS) break
            val child = node.getChildAt(i) ?: continue
            total = traverseViewNode(child, out, total)
        }
        return total
    }

    private fun isSensitivePasswordNode(node: AssistStructure.ViewNode): Boolean {
        val variation = node.inputType and InputType.TYPE_MASK_VARIATION
        val cls = node.inputType and InputType.TYPE_MASK_CLASS
        if (cls == InputType.TYPE_CLASS_TEXT) {
            if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            ) {
                return true
            }
        }
        if (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
            return true
        }
        val hintLower = node.hint.orEmpty().lowercase()
        return hintLower.contains("password") || hintLower.contains("passcode") || hintLower.contains("pin")
    }
}

object DigitalAssistantHelper {
    const val EXTRA_FROM_DIGITAL_ASSISTANT = "com.example.extra.FROM_DIGITAL_ASSISTANT"

    fun isYunaDefaultAssistant(context: Context): Boolean {
        val pkg = context.packageName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleMatched = runCatching {
                val rm = context.getSystemService(RoleManager::class.java)
                rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                    rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }.getOrDefault(false)
            if (roleMatched) return true
        }
        return runCatching {
            val assistSetting = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
            val voiceSetting = Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
            assistSetting.contains(pkg, ignoreCase = true) || voiceSetting.contains(pkg, ignoreCase = true)
        }.getOrDefault(false)
    }

    fun buildAssistantPickerIntent(): Intent =
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)

    fun launchAssistantSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleOpened = runCatching {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) &&
                    !rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
                ) {
                    val intent = rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT).apply {
                        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
            if (roleOpened) return true
        }
        return runCatching {
            val intent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                    if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}

class YunaVoiceInteractionService : VoiceInteractionService()

class YunaVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession =
        YunaVoiceInteractionSession(this)
}

class YunaVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    @Suppress("DEPRECATION")
    override fun onHandleAssist(
        data: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?
    ) {
        super.onHandleAssist(data, structure, content)
        val extracted = AssistStructureExtractor.extract(structure, content)
        AssistContextHolder.setSnapshot(
            extracted ?: AssistContextSnapshot(title = "Assistant gesture")
        )
        launchMainAssistActivity()
    }

    override fun onHandleAssist(state: AssistState) {
        super.onHandleAssist(state)
        val extracted = AssistStructureExtractor.extract(state.assistStructure, state.assistContent)
        AssistContextHolder.setSnapshot(
            extracted ?: AssistContextSnapshot(title = "Assistant gesture")
        )
        launchMainAssistActivity()
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        if (screenshot != null && !screenshot.isRecycled) {
            AssistContextHolder.updateScreenshot(screenshot)
        }
    }

    private fun launchMainAssistActivity() {
        runCatching {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_ASSIST
                putExtra(DigitalAssistantHelper.EXTRA_FROM_DIGITAL_ASSISTANT, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            }
            context.startActivity(launchIntent)
        }
        runCatching { finish() }
    }
}
