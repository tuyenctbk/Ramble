package com.example.ai

/**
 * Centralized model-agnostic capability tier configuration.
 * Update model names here (or back with Firebase Remote Config) when new models launch.
 */
object AiModelConfig {
    const val PRIMARY_REASONING_MODEL = "gemini-4-hydrogen"
    const val ECONOMY_LITE_MODEL = "gemini-3.5-flash-lite"

    const val PRIMARY_TIMEOUT_MS = 25_000L
    const val ECONOMY_TIMEOUT_MS = 35_000L

    /** Fingerprint deduplication window to prevent double-tap token waste. */
    const val DEDUP_CACHE_TTL_MS = 45_000L

    /** Usage percentage threshold that activates the Stage 1 Soft Nudge + Eco Lite recommendation. */
    const val SOFT_NUDGE_USAGE_PERCENT = 80

    enum class CapabilityTier(val label: String) {
        PRIMARY("Standard AI"),
        ECONOMY_LITE("Eco Lite AI"),
        LOCAL_FALLBACK("Offline / Free")
    }

    fun resolveTier(
        canUseCloudAi: Boolean,
        ecoLiteMode: Boolean,
        isApproachingLimit: Boolean
    ): CapabilityTier = when {
        !canUseCloudAi -> CapabilityTier.LOCAL_FALLBACK
        ecoLiteMode || isApproachingLimit -> CapabilityTier.ECONOMY_LITE
        else -> CapabilityTier.PRIMARY
    }
}
