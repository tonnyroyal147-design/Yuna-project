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
    ),
    ON_DEVICE(
        id = "on_device",
        labelRes = R.string.ai_provider_on_device,
        defaultBaseUrl = "",
        defaultQuickModel = "LiteRT-LM (.litertlm)",
        defaultHardModel = "LiteRT-LM (.litertlm)",
        supportsListModels = false,
        requiresCustomBaseUrl = false
    );

    val isOnDevice: Boolean
        get() = this == ON_DEVICE

    companion object {
        const val NVIDIA_NIM_BASE_URL = "https://integrate.api.nvidia.com/v1"
        const val NVIDIA_DEFAULT_MODEL = "meta/llama-3.1-8b-instruct"

        fun fromId(id: String?): AiProvider =
            entries.firstOrNull { it.id == id } ?: GEMINI
    }
}

enum class AiBrainMode(val id: String, @StringRes val labelRes: Int) {
    AUTO("auto", R.string.ai_brain_mode_auto),
    ONLINE("online", R.string.ai_brain_mode_online),
    OFFLINE("offline", R.string.ai_brain_mode_offline);

    companion object {
        fun fromId(id: String?): AiBrainMode =
            entries.firstOrNull { it.id == id } ?: AUTO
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

data class OnDeviceModelState(
    val fileName: String = "",
    val filePath: String = "",
    val fileSizeBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val storageLocationPath: String = "",
    val deviceRamGb: Int = 0,
    val wifiOnlyDownloads: Boolean = true,
    val partialBytesByFileName: Map<String, Long> = emptyMap(),
    val isCopying: Boolean = false,
    val isDownloading: Boolean = false,
    val activeDownloadModelId: String? = null,
    val downloadBytesReceived: Long = 0L,
    val downloadBytesTotal: Long = 0L,
    val copyProgress: Float = 0f,
    val isLoading: Boolean = false,
    val isLoaded: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val hasModel: Boolean
        get() = filePath.isNotBlank() && fileSizeBytes > 0L

    val isBusyTransfer: Boolean
        get() = isCopying || isDownloading
}

data class PendingOnlineSendPrompt(
    val targetProvider: AiProvider,
    val targetModel: String,
    val reasonLabel: String,
    val pendingUserMessage: String,
    val pendingIncludeScreenHint: Boolean = false,
    val isVoiceRequest: Boolean = false,
    val isScreenshot: Boolean = false,
    val isOutreachPolish: Boolean = false,
    val canAnswerOnDevice: Boolean = false,
    val startedOfflineWarning: Boolean = false
)

data class AiModelsState(
    val quickProvider: AiProvider = AiProvider.GEMINI,
    val hardProvider: AiProvider = AiProvider.GEMINI,
    val brainMode: AiBrainMode = AiBrainMode.AUTO,
    val privateModeEnabled: Boolean = false,
    val configs: Map<AiProvider, AiProviderConfig> = AiProvider.entries.associateWith { provider ->
        AiProviderConfig(
            modelName = provider.defaultQuickModel,
            customBaseUrl = provider.defaultBaseUrl
        )
    },
    val onDevice: OnDeviceModelState = OnDeviceModelState()
) {
    fun configFor(provider: AiProvider): AiProviderConfig =
        configs[provider] ?: AiProviderConfig(
            modelName = provider.defaultQuickModel,
            customBaseUrl = provider.defaultBaseUrl
        )

    fun effectiveModel(slot: AiTaskSlot): String {
        val provider = if (slot == AiTaskSlot.QUICK_CHAT) quickProvider else hardProvider
        if (provider.isOnDevice) {
            return onDevice.fileName.ifBlank { provider.defaultQuickModel }
        }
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

sealed interface BrainRouteDecision {
    data class ExecuteOnDevice(
        val markStartedOffline: Boolean
    ) : BrainRouteDecision

    data class ExecuteCloud(
        val provider: AiProvider,
        val modelName: String
    ) : BrainRouteDecision

    data class AskOnlineConfirmation(
        val targetProvider: AiProvider,
        val targetModel: String,
        val reasonLabel: String,
        val canAnswerOnDevice: Boolean,
        val startedOfflineWarning: Boolean
    ) : BrainRouteDecision

    data class AskGeminiFallback(
        val unsupportedFeatures: List<AiFeatureCapability>,
        val provider: AiProvider,
        val modelName: String
    ) : BrainRouteDecision

    data class Blocked(val message: String) : BrainRouteDecision
}

object AiBrainRouter {
    fun resolveRoute(
        aiModels: AiModelsState,
        taskSlot: AiTaskSlot,
        isOnline: Boolean,
        startedOfflineInAuto: Boolean,
        hasImageAttachment: Boolean,
        requestedCapabilities: List<AiFeatureCapability>,
        allowOnlineOnce: Boolean,
        forceGemini: Boolean,
        forceOnDevice: Boolean,
        hasKey: (AiProvider) -> Boolean = { true }
    ): BrainRouteDecision {
        val hasOnDeviceModel = aiModels.onDevice.hasModel

        if (aiModels.privateModeEnabled) {
            if (hasImageAttachment) {
                return BrainRouteDecision.Blocked(
                    "Private mode keeps AI, speech, and screen reading strictly on this device, so images are not sent to any online model."
                )
            }
            if (!hasOnDeviceModel) {
                return BrainRouteDecision.Blocked(
                    "Private mode is active and keeps everything on-device. Import a .litertlm model in Settings → AI Models → On-device first."
                )
            }
            return BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true)
        }

        if (forceOnDevice || aiModels.brainMode == AiBrainMode.OFFLINE) {
            if (hasImageAttachment) {
                return BrainRouteDecision.Blocked(
                    "Offline mode stays on this device and cannot send screen images online. Switch to Auto or Online to analyze screenshots."
                )
            }
            if (!hasOnDeviceModel) {
                return BrainRouteDecision.Blocked(
                    "You're in Offline mode with no .litertlm model imported yet. Open Settings → AI Models → On-device to import one."
                )
            }
            return BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true)
        }

        val requested = when {
            forceGemini -> AiProvider.GEMINI
            taskSlot == AiTaskSlot.HARD_TASKS -> aiModels.hardProvider
            else -> aiModels.quickProvider
        }
        // A provider picked without saving its key would only give an error, so use Gemini
        val missingKey = !requested.isOnDevice && requested != AiProvider.GEMINI &&
            requested != AiProvider.CUSTOM && !hasKey(requested) &&
            (requestedCapabilities.isEmpty() || AiProviderCapabilities.unsupportedFor(
                provider = requested,
                modelId = aiModels.effectiveModel(taskSlot),
                requested = requestedCapabilities
            ).isEmpty())
        val chosenProvider = if (missingKey) AiProvider.GEMINI else requested
        val chosenModel = when {
            forceGemini || missingKey -> aiModels.configFor(AiProvider.GEMINI).modelName
                .ifBlank { AiProvider.GEMINI.defaultQuickModel }
            else -> aiModels.effectiveModel(taskSlot)
        }

        // Auto mode while offline falls back cleanly to on-device and marks offline origin.
        if (aiModels.brainMode == AiBrainMode.AUTO && !isOnline) {
            if (hasImageAttachment) {
                return BrainRouteDecision.Blocked(
                    "You're offline right now, so I can't send this screen image to an online vision model."
                )
            }
            if (!hasOnDeviceModel) {
                return BrainRouteDecision.Blocked(
                    "You're offline right now and no .litertlm on-device model is imported yet. Reconnect or import one under AI Models → On-device."
                )
            }
            return BrainRouteDecision.ExecuteOnDevice(markStartedOffline = true)
        }

        // Online mode with no internet must report honestly (never fake or silently skip).
        if (aiModels.brainMode == AiBrainMode.ONLINE && !chosenProvider.isOnDevice && !isOnline) {
            return BrainRouteDecision.Blocked(
                "You're in Online mode without an internet connection. Reconnect or switch Brain mode to Auto or Offline."
            )
        }

        // Auto mode with an offline-started thread asks before sending online when connectivity returns.
        if (!forceGemini && !allowOnlineOnce && aiModels.brainMode == AiBrainMode.AUTO && startedOfflineInAuto && isOnline && !chosenProvider.isOnDevice) {
            return BrainRouteDecision.AskOnlineConfirmation(
                targetProvider = chosenProvider,
                targetModel = chosenModel,
                reasonLabel = "chat that started offline",
                canAnswerOnDevice = hasOnDeviceModel && !hasImageAttachment,
                startedOfflineWarning = true
            )
        }

        // Quick-chat set to On-device never silently sends a hard task online.
        val quickIsOnDevice = aiModels.quickProvider.isOnDevice
        if (!forceGemini && !allowOnlineOnce && quickIsOnDevice && !chosenProvider.isOnDevice) {
            return BrainRouteDecision.AskOnlineConfirmation(
                targetProvider = chosenProvider,
                targetModel = chosenModel,
                reasonLabel = if (taskSlot == AiTaskSlot.HARD_TASKS) "hard task" else "request",
                canAnswerOnDevice = hasOnDeviceModel && !hasImageAttachment,
                startedOfflineWarning = false
            )
        }

        if (!forceGemini && chosenProvider != AiProvider.GEMINI && requestedCapabilities.isNotEmpty()) {
            val unsupported = AiProviderCapabilities.unsupportedFor(
                provider = chosenProvider,
                modelId = chosenModel,
                requested = requestedCapabilities
            )
            if (unsupported.isNotEmpty()) {
                val hasImageReq = AiFeatureCapability.IMAGES in unsupported
                if (chosenProvider.isOnDevice && !allowOnlineOnce) {
                    return BrainRouteDecision.AskOnlineConfirmation(
                        targetProvider = AiProvider.GEMINI,
                        targetModel = aiModels.configFor(AiProvider.GEMINI).modelName
                            .ifBlank { AiProvider.GEMINI.defaultQuickModel },
                        reasonLabel = "request requiring online capabilities",
                        canAnswerOnDevice = !hasImageReq && hasOnDeviceModel,
                        startedOfflineWarning = false
                    )
                }
                return BrainRouteDecision.AskGeminiFallback(
                    unsupportedFeatures = unsupported,
                    provider = chosenProvider,
                    modelName = chosenModel
                )
            }
        }

        if (chosenProvider.isOnDevice) {
            if (!hasOnDeviceModel) {
                return BrainRouteDecision.Blocked(
                    "No .litertlm model imported yet. Open Settings → AI Models → On-device to import one."
                )
            }
            return BrainRouteDecision.ExecuteOnDevice(markStartedOffline = !isOnline || startedOfflineInAuto)
        }

        return BrainRouteDecision.ExecuteCloud(
            provider = chosenProvider,
            modelName = chosenModel
        )
    }

    fun formatModelBadge(providerLabel: String, modelId: String): String {
        val cleanModel = modelId.trim()
        return if (cleanModel.isBlank()) providerLabel else "$providerLabel · $cleanModel"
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
            AiProvider.ON_DEVICE -> emptySet()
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
