package com.example.ai

import java.security.MessageDigest

enum class AiTierUsed(val badgeLabel: String) {
    PRIMARY_CLOUD("Standard AI"),
    ECO_LITE_CLOUD("Eco Lite AI"),
    BYOK_CLOUD("Your Key (BYOK)"),
    LOCAL_OFFLINE_ENGINE("Offline Rule Engine")
}

enum class AiFeatureType {
    VISION_TRIAGE,
    SNAP_TO_ADD,
    RECOVERY_COMPARE,
    COACH_CHAT
}

/**
 * Centralized model-agnostic capability registry.
 * Updating model IDs in one place upgrades the entire app.
 */
object AiModelConfig {
    const val PRIMARY_VISION_MODEL = "gemini-3.8-flash"
    const val ECO_LITE_VISION_MODEL = "gemini-3.5-flash-lite"

    const val PRIMARY_COACH_MODEL = "gemini-3.8-flash"
    const val ECO_LITE_COACH_MODEL = "gemini-3.5-flash-lite"

    const val STANDARD_IMAGE_MAX_PX = 1024
    const val ECO_LITE_IMAGE_MAX_PX = 768

    const val MAX_CHAT_HISTORY_TURNS = 6
    const val DEDUP_CACHE_TTL_MS = 45_000L

    fun isRateLimitOrQuotaError(error: Throwable): Boolean {
        val msg = (error.message ?: "") + " " + (error.cause?.message ?: "")
        return msg.contains("429", ignoreCase = true) ||
            msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
            msg.contains("quota", ignoreCase = true) ||
            msg.contains("rate limit", ignoreCase = true)
    }

    fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }
}
