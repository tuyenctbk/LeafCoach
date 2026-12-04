package com.example

import com.example.analytics.DonationConfig
import com.example.analytics.PromptContext
import com.example.analytics.PromptDecisionEngine
import com.example.analytics.PromptType
import com.example.analytics.PromptUserState
import com.example.analytics.TriggerMoment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class PromptDecisionEngineTest {

    private val now = 1_800_000_000_000L

    private fun matureState(
        availableUpdateCode: Int? = null
    ) = PromptUserState(
        firstInstallAtMs = now - TimeUnit.DAYS.toMillis(10),
        totalSessions = 10,
        positiveActionCount = 15,
        plantCount = 4,
        successfulTriageOrRecoveryCount = 3,
        currentVersionCode = 1,
        availableUpdateVersionCode = availableUpdateCode
    )

    @Test
    fun `never shows auto prompt at app start even when user is mature`() {
        val decision = PromptDecisionEngine.evaluate(
            state = matureState(availableUpdateCode = 2),
            context = PromptContext(
                moment = TriggerMoment.APP_START,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(5),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertNull(decision.chosenPrompt)
    }

    @Test
    fun `blocks auto prompt during first 45 seconds of session`() {
        val decision = PromptDecisionEngine.evaluate(
            state = matureState(),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.SECONDS.toMillis(20),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertNull(decision.chosenPrompt)
    }

    @Test
    fun `blocks rate and share during frustration cooldown`() {
        val frustratedState = matureState().copy(
            lastFrustrationAtMs = now - TimeUnit.HOURS.toMillis(2)
        )
        val decision = PromptDecisionEngine.evaluate(
            state = frustratedState,
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(3),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertNull(decision.chosenPrompt)
    }

    @Test
    fun `shows rate prompt only at positive milestone once mature`() {
        val decision = PromptDecisionEngine.evaluate(
            state = matureState(),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(2),
                isHighDelightMilestone = false
            ),
            nowMs = now
        )
        assertEquals(PromptType.RATE_APP, decision.chosenPrompt)
    }

    @Test
    fun `enforces max 1 prompt per session and 7d global cooldown`() {
        val sameSession = PromptDecisionEngine.evaluate(
            state = matureState().copy(promptShownThisSession = true),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(3),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertNull(sameSession.chosenPrompt)

        val tooSoonDays = PromptDecisionEngine.evaluate(
            state = matureState().copy(
                rateAccepted = true,
                lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(3),
                sessionsSinceLastPrompt = 6
            ),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(3),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertNull(tooSoonDays.chosenPrompt)

        val eligibleDonateAfterRate = PromptDecisionEngine.evaluate(
            state = matureState().copy(
                rateAccepted = true,
                lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(9),
                sessionsSinceLastPrompt = 5
            ),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(3),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertEquals(PromptType.DONATE_APP, eligibleDonateAfterRate.chosenPrompt)

        val eligibleShareWhenSupporter = PromptDecisionEngine.evaluate(
            state = matureState().copy(
                rateAccepted = true,
                isActiveSupporter = true,
                lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(9),
                sessionsSinceLastPrompt = 5
            ),
            context = PromptContext(
                moment = TriggerMoment.POSITIVE_MILESTONE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(3),
                isHighDelightMilestone = true
            ),
            nowMs = now
        )
        assertEquals(PromptType.SHARE_APP, eligibleShareWhenSupporter.chosenPrompt)
    }

    @Test
    fun `respects exponential backoff and lifetime cap for rate prompt`() {
        val firstSnoozeRecent = matureState().copy(
            rateDismissCount = 1,
            lastRatePromptAtMs = now - TimeUnit.DAYS.toMillis(10),
            lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(10),
            sessionsSinceLastPrompt = 5
        )
        assertNull(
            PromptDecisionEngine.evaluate(
                firstSnoozeRecent.copy(donateOptedOut = true, shareOptedOut = true),
                PromptContext(TriggerMoment.POSITIVE_MILESTONE, TimeUnit.MINUTES.toMillis(2)),
                now
            ).chosenPrompt
        )

        val lifetimeCapped = matureState().copy(
            rateDismissCount = 3,
            donateOptedOut = true,
            shareOptedOut = true,
            lastRatePromptAtMs = now - TimeUnit.DAYS.toMillis(60),
            lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(60),
            sessionsSinceLastPrompt = 20
        )
        assertNull(
            PromptDecisionEngine.evaluate(
                lifetimeCapped,
                PromptContext(TriggerMoment.POSITIVE_MILESTONE, TimeUnit.MINUTES.toMillis(2)),
                now
            ).chosenPrompt
        )
    }

    @Test
    fun `prioritizes verified update over rate and respects skipped version`() {
        val updateReady = matureState(availableUpdateCode = 2)
        val decision = PromptDecisionEngine.evaluate(
            state = updateReady,
            context = PromptContext(
                moment = TriggerMoment.POST_TASK_IDLE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(2)
            ),
            nowMs = now
        )
        assertEquals(PromptType.UPDATE_APP, decision.chosenPrompt)

        val skippedUpdate = updateReady.copy(skippedUpdateVersionCode = 2)
        val afterSkip = PromptDecisionEngine.evaluate(
            state = skippedUpdate,
            context = PromptContext(
                moment = TriggerMoment.POST_TASK_IDLE,
                sessionElapsedMs = TimeUnit.MINUTES.toMillis(2)
            ),
            nowMs = now
        )
        assertNull(afterSkip.chosenPrompt)
    }

    @Test
    fun `home donation banner requires 3 ops 3 sessions 2d age and 14d dismiss cooldown`() {
        val newUser = matureState().copy(
            firstInstallAtMs = now - TimeUnit.HOURS.toMillis(12),
            totalSessions = 5,
            positiveActionCount = 10
        )
        assertFalse(PromptDecisionEngine.shouldShowHomeDonationBanner(newUser, now))

        val tooFewOps = matureState().copy(positiveActionCount = 2)
        assertFalse(PromptDecisionEngine.shouldShowHomeDonationBanner(tooFewOps, now))

        val eligible = matureState().copy(positiveActionCount = 3, totalSessions = 3)
        assertTrue(PromptDecisionEngine.shouldShowHomeDonationBanner(eligible, now))

        val dismissedRecently = eligible.copy(
            lastDonateBannerDismissedAtMs = now - TimeUnit.DAYS.toMillis(6)
        )
        assertFalse(PromptDecisionEngine.shouldShowHomeDonationBanner(dismissedRecently, now))

        val after14dCooldown = eligible.copy(
            lastDonateBannerDismissedAtMs = now - TimeUnit.DAYS.toMillis(15)
        )
        assertTrue(PromptDecisionEngine.shouldShowHomeDonationBanner(after14dCooldown, now))

        val supporter = eligible.copy(isActiveSupporter = true)
        assertFalse(PromptDecisionEngine.shouldShowHomeDonationBanner(supporter, now))
    }

    @Test
    fun `post op support card suppressed on safety block and after supporter badge`() {
        val eligible = matureState().copy(positiveActionCount = 4)
        assertTrue(PromptDecisionEngine.shouldShowPostOpSupportCard(eligible, isSafetyBlocked = false, nowMs = now))
        assertFalse(PromptDecisionEngine.shouldShowPostOpSupportCard(eligible, isSafetyBlocked = true, nowMs = now))
        assertFalse(
            PromptDecisionEngine.shouldShowPostOpSupportCard(
                eligible.copy(isActiveSupporter = true),
                isSafetyBlocked = false,
                nowMs = now
            )
        )
    }

    @Test
    fun `donation auto prompt obeys 30d cooldown and max 2 cap`() {
        val state = matureState().copy(
            rateAccepted = true,
            donateDismissCount = 1,
            lastDonatePromptAtMs = now - TimeUnit.DAYS.toMillis(15),
            lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(15),
            sessionsSinceLastPrompt = 6
        )
        val during30d = PromptDecisionEngine.evaluate(
            state = state,
            context = PromptContext(TriggerMoment.POSITIVE_MILESTONE, TimeUnit.MINUTES.toMillis(2)),
            nowMs = now
        )
        assertNull(during30d.chosenPrompt)

        val capped = state.copy(
            donateDismissCount = 2,
            lastDonatePromptAtMs = now - TimeUnit.DAYS.toMillis(45),
            lastAnyPromptAtMs = now - TimeUnit.DAYS.toMillis(45)
        )
        val afterCap = PromptDecisionEngine.evaluate(
            state = capped,
            context = PromptContext(TriggerMoment.POSITIVE_MILESTONE, TimeUnit.MINUTES.toMillis(2)),
            nowMs = now
        )
        assertNull(afterCap.chosenPrompt)
    }

    @Test
    fun `donation config builds expected paypal and kofi urls`() {
        assertEquals("https://paypal.me/leafcoach/5USD", DonationConfig.buildPayPalUrl(5))
        assertEquals("https://paypal.me/leafcoach", DonationConfig.buildPayPalUrl(null))
        assertEquals("https://ko-fi.com/leafcoach", DonationConfig.buildKofiUrl())
    }
}
