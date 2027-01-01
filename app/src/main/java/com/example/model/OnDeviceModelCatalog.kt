package com.example.model

/**
 * Curated catalog of real, verified LiteRT-LM (.litertlm) on-device Android models
 * hosted on Hugging Face (`litert-community`).
 *
 * File sizes are exact byte counts verified via the Hugging Face Hub API / HTTP HEAD.
 * Models are downloaded directly into app-specific phone storage (`Android/data/.../files/litertlm`)
 * with no broad storage permissions required.
 */
data class OnDeviceCatalogModel(
    val id: String,
    val displayName: String,
    val publisher: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val recommendedRamGb: Int,
    val tierLabel: String,
    val summary: String,
    val requiresToken: Boolean = false
)

object OnDeviceModelCatalog {
    val models: List<OnDeviceCatalogModel> = listOf(
        OnDeviceCatalogModel(
            id = "smollm2_135m",
            displayName = "SmolLM2 135M Instruct",
            publisher = "Hugging Face",
            fileName = "SmolLM2_135M_Instruct.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM2-135M-Instruct/resolve/main/SmolLM2_135M_Instruct.litertlm",
            sizeBytes = 142_819_328L, // 136.2 MB
            recommendedRamGb = 2,
            tierLabel = "Tiny · Fast test",
            summary = "Smallest instant install for testing offline chat and device tools on any Android phone."
        ),
        OnDeviceCatalogModel(
            id = "lfm25_350m_int4",
            displayName = "LFM 2.5 350M (INT4)",
            publisher = "Liquid AI",
            fileName = "LFM2.5-350M_int4.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/LFM2.5-350M/resolve/main/LFM2.5-350M_int4.litertlm",
            sizeBytes = 248_053_760L, // 236.6 MB
            recommendedRamGb = 3,
            tierLabel = "Compact",
            summary = "Very light INT4 model ideal for older or low-storage Android phones."
        ),
        OnDeviceCatalogModel(
            id = "lfm25_1_2b_int4",
            displayName = "LFM 2.5 1.2B Instruct (INT4)",
            publisher = "Liquid AI",
            fileName = "LFM2.5-1.2B-Instruct_int4.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/LFM2.5-1.2B-Instruct/resolve/main/LFM2.5-1.2B-Instruct_int4.litertlm",
            sizeBytes = 736_015_744L, // 701.9 MB
            recommendedRamGb = 4,
            tierLabel = "Recommended",
            summary = "Great balance of speed, small phone storage footprint, and helpful offline answers."
        ),
        OnDeviceCatalogModel(
            id = "qwen25_1_5b_q8",
            displayName = "Qwen 2.5 1.5B Instruct (Q8)",
            publisher = "Qwen",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            sizeBytes = 1_597_922_856L, // 1.49 GB
            recommendedRamGb = 6,
            tierLabel = "Balanced",
            summary = "Strong multilingual Q8 instruction model with 4K context window."
        ),
        OnDeviceCatalogModel(
            id = "smollm3_3b_q4",
            displayName = "SmolLM3 3B (Q4)",
            publisher = "Hugging Face",
            fileName = "SmolLM3-3B_q4_block32_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/SmolLM3-3B/resolve/main/SmolLM3-3B_q4_block32_ekv4096.litertlm",
            sizeBytes = 2_004_664_320L, // 1.87 GB
            recommendedRamGb = 6,
            tierLabel = "Smart · 3B",
            summary = "Quantized 3B model for richer offline reasoning on mid-range and flagship phones."
        ),
        OnDeviceCatalogModel(
            id = "gemma4_e2b_it",
            displayName = "Gemma 4 E2B Instruct",
            publisher = "Google (Apache-2.0)",
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            sizeBytes = 2_481_831_936L, // 2.31 GB
            recommendedRamGb = 8,
            tierLabel = "Google Flagship",
            summary = "Official open-license Gemma 4 compact model tuned for LiteRT-LM on Android."
        ),
        OnDeviceCatalogModel(
            id = "gemma4_e4b_it",
            displayName = "Gemma 4 E4B Instruct",
            publisher = "Google (Apache-2.0)",
            fileName = "gemma-4-E4B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            sizeBytes = 3_486_040_064L, // 3.25 GB
            recommendedRamGb = 12,
            tierLabel = "High-end",
            summary = "Larger Gemma 4 model with stronger quality for 12 GB+ RAM Android phones."
        ),
        OnDeviceCatalogModel(
            id = "phi4_mini_q8",
            displayName = "Phi-4 Mini Instruct (Q8)",
            publisher = "Microsoft",
            fileName = "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Phi-4-mini-instruct/resolve/main/Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            sizeBytes = 3_910_090_752L, // 3.64 GB
            recommendedRamGb = 12,
            tierLabel = "Pro · 3.8B",
            summary = "High-precision Q8 reasoning and coding model for high-RAM devices."
        ),
        OnDeviceCatalogModel(
            id = "gemma3_1b_it_q4",
            displayName = "Gemma 3 1B Instruct (Q4)",
            publisher = "Google (HF License)",
            fileName = "Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/Gemma3-1B-IT_multi-prefill-seq_q4_ekv4096.litertlm",
            sizeBytes = 584_417_280L, // 557.3 MB
            recommendedRamGb = 4,
            tierLabel = "Needs HF Token",
            summary = "Lightweight 1B Gemma 3 model; requires accepting the license on Hugging Face and pasting a read token.",
            requiresToken = true
        )
    )

    fun findById(id: String): OnDeviceCatalogModel? = models.firstOrNull { it.id == id }
}
