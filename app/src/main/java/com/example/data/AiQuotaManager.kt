package com.example.data

import android.content.Context
import com.example.ai.AiFeatureType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AiQuotaSnapshot(
    val dateIso: String,
    val visionUsed: Int,
    val chatUsed: Int,
    val bonusVisionCredits: Int,
    val bonusChatCredits: Int,
    val graceClaimedToday: Boolean,
    val ecoLiteMode: Boolean,
    val fallbackCascadeCount: Int,
    val lifetimeTriages: Int,
    val lifetimeChats: Int,
    val lifetimeSnapAdds: Int,
    val lifetimeRecoveryChecks: Int,
    val byokEnabled: Boolean,
    val hasByokKey: Boolean
) {
    val totalVisionAllowance: Int get() = AiQuotaManager.DAILY_VISION_LIMIT + bonusVisionCredits
    val totalChatAllowance: Int get() = AiQuotaManager.DAILY_CHAT_LIMIT + bonusChatCredits

    val visionRemaining: Int get() = (totalVisionAllowance - visionUsed).coerceAtLeast(0)
    val chatRemaining: Int get() = (totalChatAllowance - chatUsed).coerceAtLeast(0)

    val visionUsageFraction: Float
        get() = if (totalVisionAllowance <= 0) 1f else (visionUsed.toFloat() / totalVisionAllowance).coerceIn(0f, 1f)

    val chatUsageFraction: Float
        get() = if (totalChatAllowance <= 0) 1f else (chatUsed.toFloat() / totalChatAllowance).coerceIn(0f, 1f)

    val isUsingByok: Boolean get() = byokEnabled && hasByokKey

    val isVisionSoftNudge: Boolean
        get() = !isUsingByok && visionUsageFraction >= 0.80f && visionRemaining > 0

    val isVisionExhausted: Boolean
        get() = !isUsingByok && visionRemaining <= 0

    val isChatExhausted: Boolean
        get() = !isUsingByok && chatRemaining <= 0

    val shouldPreferEcoLite: Boolean
        get() = !isUsingByok && (ecoLiteMode || visionUsageFraction >= 0.80f)
}

/**
 * Offline-first Hybrid Quota Ledger with midnight rollover,
 * atomic deduct-with-refund, grace credits, Eco Lite mode, and optional BYOK pass-through.
 */
class AiQuotaManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _snapshot = MutableStateFlow(loadAndRollover())
    val snapshot: StateFlow<AiQuotaSnapshot> = _snapshot.asStateFlow()

    fun refreshIfNewDay(): AiQuotaSnapshot {
        val fresh = loadAndRollover()
        _snapshot.value = fresh
        return fresh
    }

    fun tryConsumeCredit(feature: AiFeatureType): Boolean {
        val cur = refreshIfNewDay()
        if (cur.isUsingByok) {
            recordLifetimeOnly(feature)
            return true
        }
        return when (feature) {
            AiFeatureType.VISION_TRIAGE,
            AiFeatureType.SNAP_TO_ADD,
            AiFeatureType.RECOVERY_COMPARE -> {
                if (cur.visionRemaining <= 0) return false
                val updated = cur.copy(
                    visionUsed = cur.visionUsed + 1,
                    lifetimeTriages = cur.lifetimeTriages + if (feature == AiFeatureType.VISION_TRIAGE) 1 else 0,
                    lifetimeSnapAdds = cur.lifetimeSnapAdds + if (feature == AiFeatureType.SNAP_TO_ADD) 1 else 0,
                    lifetimeRecoveryChecks = cur.lifetimeRecoveryChecks + if (feature == AiFeatureType.RECOVERY_COMPARE) 1 else 0
                )
                persist(updated)
                true
            }
            AiFeatureType.COACH_CHAT -> {
                if (cur.chatRemaining <= 0) return false
                val updated = cur.copy(
                    chatUsed = cur.chatUsed + 1,
                    lifetimeChats = cur.lifetimeChats + 1
                )
                persist(updated)
                true
            }
        }
    }

    /**
     * Refund credit automatically if a network timeout or runtime error occurs.
     */
    fun refundCredit(feature: AiFeatureType) {
        val cur = refreshIfNewDay()
        if (cur.isUsingByok) return
        val updated = when (feature) {
            AiFeatureType.VISION_TRIAGE,
            AiFeatureType.SNAP_TO_ADD,
            AiFeatureType.RECOVERY_COMPARE -> cur.copy(
                visionUsed = (cur.visionUsed - 1).coerceAtLeast(0),
                lifetimeTriages = (cur.lifetimeTriages - if (feature == AiFeatureType.VISION_TRIAGE) 1 else 0).coerceAtLeast(0),
                lifetimeSnapAdds = (cur.lifetimeSnapAdds - if (feature == AiFeatureType.SNAP_TO_ADD) 1 else 0).coerceAtLeast(0),
                lifetimeRecoveryChecks = (cur.lifetimeRecoveryChecks - if (feature == AiFeatureType.RECOVERY_COMPARE) 1 else 0).coerceAtLeast(0)
            )
            AiFeatureType.COACH_CHAT -> cur.copy(
                chatUsed = (cur.chatUsed - 1).coerceAtLeast(0),
                lifetimeChats = (cur.lifetimeChats - 1).coerceAtLeast(0)
            )
        }
        persist(updated)
    }

    fun recordFallbackCascade() {
        val cur = refreshIfNewDay()
        persist(cur.copy(fallbackCascadeCount = cur.fallbackCascadeCount + 1))
    }

    fun claimDailyGraceCredits(): Boolean {
        val cur = refreshIfNewDay()
        if (cur.graceClaimedToday) return false
        val updated = cur.copy(
            bonusVisionCredits = cur.bonusVisionCredits + GRACE_VISION_BONUS,
            bonusChatCredits = cur.bonusChatCredits + GRACE_CHAT_BONUS,
            graceClaimedToday = true
        )
        persist(updated)
        return true
    }

    fun setEcoLiteMode(enabled: Boolean) {
        val cur = refreshIfNewDay()
        persist(cur.copy(ecoLiteMode = enabled))
    }

    fun saveByokKey(rawKey: String) {
        val trimmed = rawKey.trim()
        prefs.edit()
            .putString(KEY_BYOK_SECRET, trimmed)
            .putBoolean(KEY_BYOK_ENABLED, trimmed.isNotEmpty())
            .apply()
        val cur = refreshIfNewDay()
        _snapshot.value = cur.copy(
            byokEnabled = trimmed.isNotEmpty(),
            hasByokKey = trimmed.isNotEmpty()
        )
    }

    fun setByokEnabled(enabled: Boolean) {
        val hasKey = !prefs.getString(KEY_BYOK_SECRET, null).isNullOrBlank()
        val actual = enabled && hasKey
        prefs.edit().putBoolean(KEY_BYOK_ENABLED, actual).apply()
        val cur = refreshIfNewDay()
        _snapshot.value = cur.copy(byokEnabled = actual, hasByokKey = hasKey)
    }

    fun clearByokKey() {
        prefs.edit()
            .remove(KEY_BYOK_SECRET)
            .putBoolean(KEY_BYOK_ENABLED, false)
            .apply()
        val cur = refreshIfNewDay()
        _snapshot.value = cur.copy(byokEnabled = false, hasByokKey = false)
    }

    fun getByokKey(): String? {
        val enabled = prefs.getBoolean(KEY_BYOK_ENABLED, false)
        val key = prefs.getString(KEY_BYOK_SECRET, null)?.trim()
        return if (enabled && !key.isNullOrEmpty()) key else null
    }

    fun formattedResetCountdown(): String {
        val now = Calendar.getInstance()
        val midnight = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMin = ((midnight.timeInMillis - now.timeInMillis) / 60_000L).coerceAtLeast(1L)
        val hours = diffMin / 60L
        val mins = diffMin % 60L
        return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }

    private fun recordLifetimeOnly(feature: AiFeatureType) {
        val cur = _snapshot.value
        val updated = when (feature) {
            AiFeatureType.VISION_TRIAGE -> cur.copy(lifetimeTriages = cur.lifetimeTriages + 1)
            AiFeatureType.SNAP_TO_ADD -> cur.copy(lifetimeSnapAdds = cur.lifetimeSnapAdds + 1)
            AiFeatureType.RECOVERY_COMPARE -> cur.copy(lifetimeRecoveryChecks = cur.lifetimeRecoveryChecks + 1)
            AiFeatureType.COACH_CHAT -> cur.copy(lifetimeChats = cur.lifetimeChats + 1)
        }
        persist(updated)
    }

    private fun loadAndRollover(): AiQuotaSnapshot {
        val today = currentDateIso()
        val savedDate = prefs.getString(KEY_DATE_ISO, today) ?: today
        val ecoLite = prefs.getBoolean(KEY_ECO_LITE, false)
        val byokEnabled = prefs.getBoolean(KEY_BYOK_ENABLED, false)
        val hasByok = !prefs.getString(KEY_BYOK_SECRET, null).isNullOrBlank()
        val lifetimeTriages = prefs.getInt(KEY_LIFETIME_TRIAGES, 0)
        val lifetimeChats = prefs.getInt(KEY_LIFETIME_CHATS, 0)
        val lifetimeSnapAdds = prefs.getInt(KEY_LIFETIME_SNAPS, 0)
        val lifetimeRecovery = prefs.getInt(KEY_LIFETIME_RECOVERY, 0)

        return if (savedDate != today) {
            val reset = AiQuotaSnapshot(
                dateIso = today,
                visionUsed = 0,
                chatUsed = 0,
                bonusVisionCredits = 0,
                bonusChatCredits = 0,
                graceClaimedToday = false,
                ecoLiteMode = ecoLite,
                fallbackCascadeCount = 0,
                lifetimeTriages = lifetimeTriages,
                lifetimeChats = lifetimeChats,
                lifetimeSnapAdds = lifetimeSnapAdds,
                lifetimeRecoveryChecks = lifetimeRecovery,
                byokEnabled = byokEnabled && hasByok,
                hasByokKey = hasByok
            )
            persist(reset)
            reset
        } else {
            AiQuotaSnapshot(
                dateIso = savedDate,
                visionUsed = prefs.getInt(KEY_VISION_USED, 0),
                chatUsed = prefs.getInt(KEY_CHAT_USED, 0),
                bonusVisionCredits = prefs.getInt(KEY_BONUS_VISION, 0),
                bonusChatCredits = prefs.getInt(KEY_BONUS_CHAT, 0),
                graceClaimedToday = prefs.getBoolean(KEY_GRACE_CLAIMED, false),
                ecoLiteMode = ecoLite,
                fallbackCascadeCount = prefs.getInt(KEY_FALLBACK_COUNT, 0),
                lifetimeTriages = lifetimeTriages,
                lifetimeChats = lifetimeChats,
                lifetimeSnapAdds = lifetimeSnapAdds,
                lifetimeRecoveryChecks = lifetimeRecovery,
                byokEnabled = byokEnabled && hasByok,
                hasByokKey = hasByok
            )
        }
    }

    private fun persist(state: AiQuotaSnapshot) {
        prefs.edit()
            .putString(KEY_DATE_ISO, state.dateIso)
            .putInt(KEY_VISION_USED, state.visionUsed)
            .putInt(KEY_CHAT_USED, state.chatUsed)
            .putInt(KEY_BONUS_VISION, state.bonusVisionCredits)
            .putInt(KEY_BONUS_CHAT, state.bonusChatCredits)
            .putBoolean(KEY_GRACE_CLAIMED, state.graceClaimedToday)
            .putBoolean(KEY_ECO_LITE, state.ecoLiteMode)
            .putInt(KEY_FALLBACK_COUNT, state.fallbackCascadeCount)
            .putInt(KEY_LIFETIME_TRIAGES, state.lifetimeTriages)
            .putInt(KEY_LIFETIME_CHATS, state.lifetimeChats)
            .putInt(KEY_LIFETIME_SNAPS, state.lifetimeSnapAdds)
            .putInt(KEY_LIFETIME_RECOVERY, state.lifetimeRecoveryChecks)
            .apply()
        _snapshot.value = state
    }

    private fun currentDateIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    companion object {
        private const val PREFS_NAME = "leafcoach_ai_quota_ledger"
        private const val KEY_DATE_ISO = "date_iso"
        private const val KEY_VISION_USED = "vision_used"
        private const val KEY_CHAT_USED = "chat_used"
        private const val KEY_BONUS_VISION = "bonus_vision"
        private const val KEY_BONUS_CHAT = "bonus_chat"
        private const val KEY_GRACE_CLAIMED = "grace_claimed"
        private const val KEY_ECO_LITE = "eco_lite"
        private const val KEY_FALLBACK_COUNT = "fallback_count"
        private const val KEY_LIFETIME_TRIAGES = "lifetime_triages"
        private const val KEY_LIFETIME_CHATS = "lifetime_chats"
        private const val KEY_LIFETIME_SNAPS = "lifetime_snaps"
        private const val KEY_LIFETIME_RECOVERY = "lifetime_recovery"
        private const val KEY_BYOK_ENABLED = "byok_enabled"
        private const val KEY_BYOK_SECRET = "byok_secret"

        const val DAILY_VISION_LIMIT = 5
        const val DAILY_CHAT_LIMIT = 15
        const val GRACE_VISION_BONUS = 2
        const val GRACE_CHAT_BONUS = 5
    }
}
