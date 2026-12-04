package com.example.analytics

import java.util.concurrent.TimeUnit

/**
 * Frequency-minimizing, zero-spam prompt decision engine.
 *
 * Core guarantees:
 * 1. NEVER triggers unsolicited popups on app cold start ([TriggerMoment.APP_START]) or within the first 45s.
 * 2. Max 1 auto-suggestion per session; minimum 7 days AND 4 sessions between any two auto-prompts.
 * 3. Suppresses Rate, Share, and Donate for 24h after any error, quota block, or destructive action.
 * 4. Applies exponential backoff (14d -> 30d) and strict lifetime caps (Rate <= 3, Share <= 2, Donate <= 2).
 * 5. Active Supporters permanently disable all donation banners, post-op cards, and auto-prompts.
 * 6. Home compact banner only appears after >= 3 core operations, >= 3 launches, >= 2d install age, and respects a 14d dismiss cooldown.
 */
object PromptDecisionEngine {

    val MIN_SESSION_ELAPSED_MS: Long = TimeUnit.SECONDS.toMillis(45)
    val GLOBAL_MIN_COOLDOWN_MS: Long = TimeUnit.DAYS.toMillis(7)
    const val GLOBAL_MIN_SESSIONS_BETWEEN_PROMPTS: Int = 4
    val FRUSTRATION_COOLDOWN_MS: Long = TimeUnit.HOURS.toMillis(24)

    val RATE_MIN_INSTALL_AGE_MS: Long = TimeUnit.DAYS.toMillis(3)
    const val RATE_MIN_SESSIONS: Int = 5
    const val RATE_MIN_POSITIVE_ACTIONS: Int = 8
    const val RATE_MAX_LIFETIME_SHOWS: Int = 3
    val RATE_BACKOFF_1_MS: Long = TimeUnit.DAYS.toMillis(14)
    val RATE_BACKOFF_2_MS: Long = TimeUnit.DAYS.toMillis(30)

    val SHARE_MIN_INSTALL_AGE_MS: Long = TimeUnit.DAYS.toMillis(5)
    const val SHARE_MIN_SESSIONS: Int = 6
    const val SHARE_MIN_PLANTS: Int = 2
    const val SHARE_MIN_AI_SUCCESSES: Int = 1
    const val SHARE_MAX_LIFETIME_SHOWS: Int = 2
    val SHARE_BACKOFF_MS: Long = TimeUnit.DAYS.toMillis(21)

    val DONATE_MIN_INSTALL_AGE_MS: Long = TimeUnit.DAYS.toMillis(2)
    const val DONATE_BANNER_MIN_SESSIONS: Int = 3
    const val DONATE_BANNER_MIN_OPERATIONS: Int = 3
    val DONATE_BANNER_DISMISS_COOLDOWN_MS: Long = TimeUnit.DAYS.toMillis(14)
    const val DONATE_AUTO_MIN_SESSIONS: Int = 3
    const val DONATE_AUTO_MIN_OPERATIONS: Int = 7
    const val DONATE_MAX_LIFETIME_SHOWS: Int = 2
    val DONATE_AUTO_COOLDOWN_MS: Long = TimeUnit.DAYS.toMillis(30)
    val MILESTONE_THRESHOLDS: Set<Int> = setOf(10, 25, 50, 100)

    const val UPDATE_MIN_SESSIONS: Int = 2
    const val UPDATE_MAX_SHOWS_PER_VERSION: Int = 2
    val UPDATE_SNOOZE_MS: Long = TimeUnit.DAYS.toMillis(14)

    fun evaluate(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long = System.currentTimeMillis()
    ): PromptDecision {
        val updateCheck = checkUpdateEligibility(state, context, nowMs)
        val rateCheck = checkRateEligibility(state, context, nowMs)
        val donateCheck = checkDonateEligibility(state, context, nowMs)
        val shareCheck = checkShareEligibility(state, context, nowMs)
        val showBanner = shouldShowHomeDonationBanner(state, nowMs)

        val globalBlocker = checkGlobalBlocker(state, context, nowMs)
        if (globalBlocker != null) {
            return PromptDecision(
                chosenPrompt = null,
                reason = globalBlocker,
                updateStatusReason = updateCheck.second,
                rateStatusReason = rateCheck.second,
                shareStatusReason = shareCheck.second,
                donateStatusReason = donateCheck.second,
                showHomeDonateBanner = showBanner
            )
        }

        // Priority arbitration: Update (when newer version exists) > Milestone Donate (10/25/50) > Rate > Donate (7+) > Share
        val hitCelebrationMilestone = state.positiveActionCount in MILESTONE_THRESHOLDS
        val chosen = when {
            updateCheck.first -> PromptType.UPDATE_APP to updateCheck.second
            hitCelebrationMilestone && donateCheck.first -> PromptType.DONATE_APP to donateCheck.second
            rateCheck.first -> PromptType.RATE_APP to rateCheck.second
            donateCheck.first -> PromptType.DONATE_APP to donateCheck.second
            shareCheck.first -> PromptType.SHARE_APP to shareCheck.second
            else -> null to "Guardrails holding — no auto-prompt needed right now"
        }

        return PromptDecision(
            chosenPrompt = chosen.first,
            reason = chosen.second,
            updateStatusReason = updateCheck.second,
            rateStatusReason = rateCheck.second,
            shareStatusReason = shareCheck.second,
            donateStatusReason = donateCheck.second,
            showHomeDonateBanner = showBanner && chosen.first != PromptType.DONATE_APP
        )
    }

    fun shouldShowHomeDonationBanner(
        state: PromptUserState,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (state.isActiveSupporter || state.donateOptedOut) return false
        if (state.promptShownThisSession) return false
        if (hasRecentFrustration(state, nowMs)) return false
        val installAge = nowMs - state.firstInstallAtMs
        if (installAge < DONATE_MIN_INSTALL_AGE_MS) return false
        if (state.totalSessions < DONATE_BANNER_MIN_SESSIONS) return false
        if (state.positiveActionCount < DONATE_BANNER_MIN_OPERATIONS) return false
        if (state.lastDonateBannerDismissedAtMs > 0L &&
            (nowMs - state.lastDonateBannerDismissedAtMs) < DONATE_BANNER_DISMISS_COOLDOWN_MS
        ) {
            return false
        }
        return true
    }

    fun shouldShowPostOpSupportCard(
        state: PromptUserState,
        isSafetyBlocked: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isSafetyBlocked) return false
        if (state.isActiveSupporter || state.donateOptedOut) return false
        if (hasRecentFrustration(state, nowMs)) return false
        if (state.positiveActionCount < DONATE_BANNER_MIN_OPERATIONS) return false
        if (state.lastDonateBannerDismissedAtMs > 0L &&
            (nowMs - state.lastDonateBannerDismissedAtMs) < DONATE_BANNER_DISMISS_COOLDOWN_MS
        ) {
            return false
        }
        return true
    }

    private fun checkGlobalBlocker(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long
    ): String? {
        if (context.moment == TriggerMoment.APP_START) {
            return "Blocked: never auto-prompt on app start"
        }
        if (context.isBusyInActiveFlow) {
            return "Blocked: active user flow in progress"
        }
        if (state.promptShownThisSession) {
            return "Blocked: max 1 auto-suggestion per session reached"
        }
        if (context.sessionElapsedMs < MIN_SESSION_ELAPSED_MS) {
            val remainingSec = ((MIN_SESSION_ELAPSED_MS - context.sessionElapsedMs) / 1000L).coerceAtLeast(1L)
            return "Cooling down: ${remainingSec}s left in warm-up window"
        }
        if (state.lastAnyPromptAtMs > 0L) {
            val elapsedSinceLast = nowMs - state.lastAnyPromptAtMs
            if (elapsedSinceLast < GLOBAL_MIN_COOLDOWN_MS) {
                val daysLeft = TimeUnit.MILLISECONDS.toDays(GLOBAL_MIN_COOLDOWN_MS - elapsedSinceLast) + 1
                return "Global cooldown active (${daysLeft}d remaining before next suggestion)"
            }
            if (state.sessionsSinceLastPrompt < GLOBAL_MIN_SESSIONS_BETWEEN_PROMPTS) {
                val needed = GLOBAL_MIN_SESSIONS_BETWEEN_PROMPTS - state.sessionsSinceLastPrompt
                return "Need $needed more session(s) since last suggestion"
            }
        }
        return null
    }

    private fun hasRecentFrustration(state: PromptUserState, nowMs: Long): Boolean {
        if (state.frustrationCountThisSession > 0) return true
        return state.lastFrustrationAtMs > 0L && (nowMs - state.lastFrustrationAtMs) < FRUSTRATION_COOLDOWN_MS
    }

    private fun checkUpdateEligibility(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long
    ): Pair<Boolean, String> {
        val avail = state.availableUpdateVersionCode
        if (avail == null || avail <= state.currentVersionCode) {
            return false to "Up to date (v${state.currentVersionCode})"
        }
        if (state.skippedUpdateVersionCode == avail) {
            return false to "Version $avail skipped by user"
        }
        if (state.totalSessions < UPDATE_MIN_SESSIONS) {
            return false to "Waiting for session $UPDATE_MIN_SESSIONS+ (${state.totalSessions}/$UPDATE_MIN_SESSIONS)"
        }
        if (state.updatePromptsShownForVersion >= UPDATE_MAX_SHOWS_PER_VERSION) {
            return false to "Max update notices reached for v$avail"
        }
        if (state.lastUpdatePromptAtMs > 0L && (nowMs - state.lastUpdatePromptAtMs) < UPDATE_SNOOZE_MS) {
            val daysLeft = TimeUnit.MILLISECONDS.toDays(UPDATE_SNOOZE_MS - (nowMs - state.lastUpdatePromptAtMs)) + 1
            return false to "Update snoozed (${daysLeft}d left)"
        }
        if (context.moment == TriggerMoment.APP_START || context.isBusyInActiveFlow) {
            return false to "Update ready — waiting for natural pause"
        }
        return true to "Newer version ($avail) verified ready to suggest"
    }

    private fun checkRateEligibility(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long
    ): Pair<Boolean, String> {
        if (state.rateAccepted) return false to "Already rated — permanently silenced"
        if (state.rateOptedOut) return false to "Opted out — permanently silenced"
        if (state.rateDismissCount >= RATE_MAX_LIFETIME_SHOWS) {
            return false to "Lifetime limit reached ($RATE_MAX_LIFETIME_SHOWS/$RATE_MAX_LIFETIME_SHOWS)"
        }
        if (hasRecentFrustration(state, nowMs)) {
            return false to "Paused for 24h after an error or deletion"
        }
        val installAge = nowMs - state.firstInstallAtMs
        if (installAge < RATE_MIN_INSTALL_AGE_MS) {
            val daysHave = TimeUnit.MILLISECONDS.toDays(installAge.coerceAtLeast(0L))
            return false to "Waiting for 3d install age (${daysHave}/3d)"
        }
        if (state.totalSessions < RATE_MIN_SESSIONS) {
            return false to "Waiting for $RATE_MIN_SESSIONS sessions (${state.totalSessions}/$RATE_MIN_SESSIONS)"
        }
        if (state.positiveActionCount < RATE_MIN_POSITIVE_ACTIONS) {
            return false to "Waiting for $RATE_MIN_POSITIVE_ACTIONS care/AI wins (${state.positiveActionCount}/$RATE_MIN_POSITIVE_ACTIONS)"
        }
        if (state.rateDismissCount > 0 && state.lastRatePromptAtMs > 0L) {
            val requiredBackoff = if (state.rateDismissCount == 1) RATE_BACKOFF_1_MS else RATE_BACKOFF_2_MS
            val elapsed = nowMs - state.lastRatePromptAtMs
            if (elapsed < requiredBackoff) {
                val daysLeft = TimeUnit.MILLISECONDS.toDays(requiredBackoff - elapsed) + 1
                return false to "Exponential backoff active (${daysLeft}d remaining)"
            }
        }
        if (context.moment != TriggerMoment.POSITIVE_MILESTONE) {
            return false to "Eligible — waiting for a positive care or AI milestone"
        }
        return true to "Eligible at positive milestone (${state.positiveActionCount} wins, ${state.totalSessions} sessions)"
    }

    private fun checkDonateEligibility(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long
    ): Pair<Boolean, String> {
        if (state.isActiveSupporter) return false to "Active Supporter — banners & prompts disabled"
        if (state.donateOptedOut) return false to "Opted out — permanently silenced"
        if (state.donateDismissCount >= DONATE_MAX_LIFETIME_SHOWS) {
            return false to "Lifetime limit reached ($DONATE_MAX_LIFETIME_SHOWS/$DONATE_MAX_LIFETIME_SHOWS)"
        }
        if (hasRecentFrustration(state, nowMs)) {
            return false to "Paused for 24h after an error or deletion"
        }
        val installAge = nowMs - state.firstInstallAtMs
        if (installAge < DONATE_MIN_INSTALL_AGE_MS) {
            val daysHave = TimeUnit.MILLISECONDS.toDays(installAge.coerceAtLeast(0L))
            return false to "Waiting for 2d install age (${daysHave}/2d)"
        }
        if (state.totalSessions < DONATE_AUTO_MIN_SESSIONS) {
            return false to "Waiting for $DONATE_AUTO_MIN_SESSIONS sessions (${state.totalSessions}/$DONATE_AUTO_MIN_SESSIONS)"
        }
        if (state.positiveActionCount < DONATE_AUTO_MIN_OPERATIONS) {
            return false to "Waiting for $DONATE_AUTO_MIN_OPERATIONS core wins (${state.positiveActionCount}/$DONATE_AUTO_MIN_OPERATIONS)"
        }
        if (state.donateDismissCount > 0 && state.lastDonatePromptAtMs > 0L) {
            val elapsed = nowMs - state.lastDonatePromptAtMs
            if (elapsed < DONATE_AUTO_COOLDOWN_MS) {
                val daysLeft = TimeUnit.MILLISECONDS.toDays(DONATE_AUTO_COOLDOWN_MS - elapsed) + 1
                return false to "Support cooldown active (${daysLeft}d remaining)"
            }
        }
        if (context.moment != TriggerMoment.POSITIVE_MILESTONE) {
            return false to "Eligible — waiting for a value realization milestone"
        }
        return true to "Eligible at value milestone (${state.positiveActionCount} core wins)"
    }

    private fun checkShareEligibility(
        state: PromptUserState,
        context: PromptContext,
        nowMs: Long
    ): Pair<Boolean, String> {
        if (state.shareAccepted) return false to "Already shared — permanently silenced"
        if (state.shareOptedOut) return false to "Opted out — permanently silenced"
        if (state.shareDismissCount >= SHARE_MAX_LIFETIME_SHOWS) {
            return false to "Lifetime limit reached ($SHARE_MAX_LIFETIME_SHOWS/$SHARE_MAX_LIFETIME_SHOWS)"
        }
        if (hasRecentFrustration(state, nowMs)) {
            return false to "Paused for 24h after an error or deletion"
        }
        val installAge = nowMs - state.firstInstallAtMs
        if (installAge < SHARE_MIN_INSTALL_AGE_MS) {
            val daysHave = TimeUnit.MILLISECONDS.toDays(installAge.coerceAtLeast(0L))
            return false to "Waiting for 5d install age (${daysHave}/5d)"
        }
        if (state.totalSessions < SHARE_MIN_SESSIONS) {
            return false to "Waiting for $SHARE_MIN_SESSIONS sessions (${state.totalSessions}/$SHARE_MIN_SESSIONS)"
        }
        if (state.plantCount < SHARE_MIN_PLANTS) {
            return false to "Waiting for $SHARE_MIN_PLANTS+ plants (${state.plantCount}/$SHARE_MIN_PLANTS)"
        }
        if (state.successfulTriageOrRecoveryCount < SHARE_MIN_AI_SUCCESSES) {
            return false to "Waiting for first completed triage or recovery check"
        }
        if (state.shareDismissCount > 0 && state.lastSharePromptAtMs > 0L) {
            val elapsed = nowMs - state.lastSharePromptAtMs
            if (elapsed < SHARE_BACKOFF_MS) {
                val daysLeft = TimeUnit.MILLISECONDS.toDays(SHARE_BACKOFF_MS - elapsed) + 1
                return false to "Share backoff active (${daysLeft}d remaining)"
            }
        }
        if (context.moment != TriggerMoment.POSITIVE_MILESTONE || !context.isHighDelightMilestone) {
            return false to "Eligible — waiting for a high-delight milestone"
        }
        return true to "Eligible at high-delight milestone"
    }
}
