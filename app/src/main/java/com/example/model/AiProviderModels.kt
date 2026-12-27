package com.example.model

import androidx.annotation.StringRes
import com.example.R
import java.net.URI

enum class AiProvider(
    val id: String,
    @StringRes val labelRes: Int,
    val defaultBaseUrl: String,
    val defaultQuickModel: String,
    val defaultHardModel: String,
    val supportsListModels: Boolean,
    val requiresCustomBaseUrl: Boolean = false
) {
    GEMINI(
        id = "gemini",
        labelRes = R.string.ai_provider_gemini,
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        defaultQuickModel = "gemini-3.5-flash-lite",
        defaultHardModel = "gemini-4-hydrogen",
        supportsListModels = true
    ),
    OPENROUTER(
        id = "openrouter",
        labelRes = R.string.ai_provider_openrouter,
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultQuickModel = "google/gemini-2.5-flash",
        defaultHardModel = "anthropic/claude-sonnet-4",
        supportsListModels = true
    ),
    GROQ(
        id = "groq",
        labelRes = R.string.ai_provider_groq,
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultQuickModel = "llama-3.1-8b-instant",
        defaultHardModel = "llama-3.3-70b-versatile",
        supportsListModels = true
    ),
    OPENAI(
        id = "openai",
        labelRes = R.string.ai_provider_openai,
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultQuickModel = "gpt-4o-mini",
        defaultHardModel = "gpt-4.1",
        supportsListModels = true
    ),
    ANTHROPIC(
        id = "anthropic",
        labelRes = R.string.ai_provider_anthropic,
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultQuickModel = "claude-3-5-haiku-latest",
        defaultHardModel = "claude-sonnet-4-20250514",
        supportsListModels = true
    ),
    CUSTOM(
        id = "custom",
        labelRes = R.string.ai_provider_custom,
        defaultBaseUrl = "",
        defaultQuickModel = "",
        defaultHardModel = "",
        supportsListModels = true,
        requiresCustomBaseUrl = true
    );

    companion object {
        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

enum class AiFeatureCapability(@StringRes val labelRes: Int) {
    VOICE(R.string.ai_cap_voice),
    IMAGES(R.string.ai_cap_images),
    SEARCH(R.string.ai_cap_search),
    TOOLS(R.string.ai_cap_tools)
}

enum class AiTaskSlot {
    QUICK_CHAT,
    HARD_TASKS
}

data class AiProviderConfig(
    val modelName: String = "",
    val customBaseUrl: String = "",
    val hasSavedKey: Boolean = false,
    val availableModels: List<String> = emptyList(),
    val isLoadingModels: Boolean = false,
    val isTesting: Boolean = false,
    val testStatusMessage: String? = null,
    val testSucceeded: Boolean? = null
)

data class AiModelsState(
    val quickProvider: AiProvider = AiProvider.GEMINI,
    val hardProvider: AiProvider = AiProvider.GEMINI,
    val configs: Map<AiProvider, AiProviderConfig> = AiProvider.entries.associateWith { provider ->
        AiProviderConfig(
            modelName = provider.defaultQuickModel,
            customBaseUrl = provider.defaultBaseUrl
        )
    }
) {
    fun configFor(provider: AiProvider): AiProviderConfig =
        configs[provider] ?: AiProviderConfig(
            modelName = provider.defaultQuickModel,
            customBaseUrl = provider.defaultBaseUrl
        )

    fun effectiveModel(slot: AiTaskSlot): String {
        val provider = if (slot == AiTaskSlot.QUICK_CHAT) quickProvider else hardProvider
        val configured = configFor(provider).modelName.trim()
        return configured.ifBlank {
            if (slot == AiTaskSlot.QUICK_CHAT) provider.defaultQuickModel else provider.defaultHardModel
        }
    }

    fun effectiveBaseUrl(provider: AiProvider): String =
        if (provider.requiresCustomBaseUrl) {
            configFor(provider).customBaseUrl.trim()
        } else {
            provider.defaultBaseUrl
        }
}

data class PendingGeminiFallbackPrompt(
    val unsupportedFeatures: List<AiFeatureCapability>,
    val provider: AiProvider,
    val modelName: String,
    val pendingUserMessage: String,
    val pendingIncludeScreenHint: Boolean,
    val isVoiceRequest: Boolean = false
)

object AiUrlValidator {
    /**
     * Enforces strict HTTPS URLs with no embedded credentials, query strings, or fragments.
     * Returns normalized base URL without trailing slash, or a clear error message.
     */
    fun validateHttpsBaseUrl(raw: String): Result<String> {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter an HTTPS base URL (for example, https://api.example.com/v1)."))
        }
        val uri = runCatching { URI(trimmed) }.getOrElse {
            return Result.failure(IllegalArgumentException("That base URL isn't formatted correctly."))
        }
        if (!"https".equals(uri.scheme, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("HTTPS is required. HTTP URLs are blocked to protect your API key."))
        }
        if (uri.host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Base URL must include a valid host name."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Base URL must not contain embedded usernames or passwords."))
        }
        if (!uri.rawQuery.isNullOrBlank() || !uri.rawFragment.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Base URL must not include query parameters or fragments."))
        }
        return Result.success(trimmed)
    }

    fun sanitizeErrorText(message: String?, apiKey: String?): String {
        var clean = message.orEmpty().ifBlank { "Connection failed." }
        if (!apiKey.isNullOrBlank() && apiKey.length >= 6) {
            clean = clean.replace(apiKey, "[REDACTED]")
        }
        return clean.take(220)
    }
}

object AiProviderCapabilities {
    fun supportedCapabilities(provider: AiProvider, modelId: String): Set<AiFeatureCapability> {
        val m = modelId.lowercase()
        return when (provider) {
            AiProvider.GEMINI -> setOf(
                AiFeatureCapability.VOICE,
                AiFeatureCapability.IMAGES,
                AiFeatureCapability.SEARCH,
                AiFeatureCapability.TOOLS
            )
            AiProvider.OPENAI -> buildSet {
                add(AiFeatureCapability.TOOLS)
                if (m.contains("4o") || m.contains("4.1") || m.contains("o3") || m.contains("o4") || m.contains("vision") || m.contains("gpt-5")) {
                    add(AiFeatureCapability.IMAGES)
                }
                if (m.contains("realtime") || m.contains("audio")) {
                    add(AiFeatureCapability.VOICE)
                }
                if (m.contains("search")) {
                    add(AiFeatureCapability.SEARCH)
                }
            }
            AiProvider.ANTHROPIC -> setOf(
                AiFeatureCapability.IMAGES,
                AiFeatureCapability.TOOLS
            )
            AiProvider.OPENROUTER -> buildSet {
                add(AiFeatureCapability.TOOLS)
                if (m.contains("gemini") || m.contains("claude") || m.contains("gpt-4o") || m.contains("gpt-4.1") || m.contains("vision") || m.contains("vl")) {
                    add(AiFeatureCapability.IMAGES)
                }
                if (m.contains("gemini")) {
                    add(AiFeatureCapability.SEARCH)
                }
                if (m.contains("gemini") && m.contains("2.5")) {
                    add(AiFeatureCapability.VOICE)
                }
            }
            AiProvider.GROQ -> buildSet {
                add(AiFeatureCapability.TOOLS)
                if (m.contains("vision") || m.contains("scout") || m.contains("maverick")) {
                    add(AiFeatureCapability.IMAGES)
                }
            }
            AiProvider.CUSTOM -> emptySet()
        }
    }

    fun unsupportedFor(
        provider: AiProvider,
        modelId: String,
        requested: Collection<AiFeatureCapability>
    ): List<AiFeatureCapability> {
        val supported = supportedCapabilities(provider, modelId)
        return requested.filterNot { it in supported }
    }
}
