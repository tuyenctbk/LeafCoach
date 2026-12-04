package com.example.analytics

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.data.local.AppEventEntity
import com.example.data.local.LeafCoachDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class AppEventTracker(
    context: Context,
    private val dao: LeafCoachDao
) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val sessionId: String = UUID.randomUUID().toString().take(8)
    private val sessionStartedAtMs: Long = System.currentTimeMillis()
    private var sessionOpenedRecorded = false
    private var promptShownThisSession = false
    private var frustrationThisSession = 0

    private val _activeAutoPrompt = MutableStateFlow<ActivePromptUi?>(null)
    val activeAutoPrompt: StateFlow<ActivePromptUi?> = _activeAutoPrompt.asStateFlow()

    private val _decisionSnapshot = MutableStateFlow(evaluateCurrent(TriggerMoment.APP_START, isBusy = true))
    val decisionSnapshot: StateFlow<PromptDecision> = _decisionSnapshot.asStateFlow()

    private val _userStateSnapshot = MutableStateFlow(readState())
    val userStateSnapshot: StateFlow<PromptUserState> = _userStateSnapshot.asStateFlow()

    private val _milestoneReached = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val milestoneReached: SharedFlow<Int> = _milestoneReached.asSharedFlow()

    val recentEvents: Flow<List<AppEventEntity>> = dao.observeRecentAppEvents()

    init {
        ensureFirstInstallRecorded()
    }

    private fun ensureFirstInstallRecorded() {
        if (!prefs.contains(KEY_FIRST_INSTALL_AT)) {
            prefs.edit().putLong(KEY_FIRST_INSTALL_AT, System.currentTimeMillis()).apply()
        }
    }

    fun startSessionIfNeeded() {
        if (sessionOpenedRecorded) return
        sessionOpenedRecorded = true
        val prevSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0) + 1
        val lastPromptAt = prefs.getLong(KEY_LAST_ANY_PROMPT_AT, 0L)
        val sessionsSince = if (lastPromptAt > 0L) {
            prefs.getInt(KEY_SESSIONS_SINCE_LAST_PROMPT, 0) + 1
        } else {
            0
        }
        prefs.edit()
            .putInt(KEY_TOTAL_SESSIONS, prevSessions)
            .putInt(KEY_SESSIONS_SINCE_LAST_PROMPT, sessionsSince)
            .apply()

        recordEvent(
            type = AppEventType.APP_OPEN,
            metadata = "session=$prevSessions",
            moment = TriggerMoment.APP_START,
            isBusy = true
        )
    }

    fun updatePlantCount(count: Int) {
        if (prefs.getInt(KEY_PLANT_COUNT, 0) != count) {
            prefs.edit().putInt(KEY_PLANT_COUNT, count).apply()
            refreshDecisionPreview()
        }
    }

    fun recordAvailableUpdate(versionCode: Int, versionName: String, releaseNotes: String) {
        val prevAvail = prefs.getInt(KEY_AVAILABLE_UPDATE_CODE, -1)
        val editor = prefs.edit()
            .putInt(KEY_AVAILABLE_UPDATE_CODE, versionCode)
            .putString(KEY_AVAILABLE_UPDATE_NAME, versionName)
            .putString(KEY_AVAILABLE_UPDATE_NOTES, releaseNotes)
        if (prevAvail != versionCode) {
            editor.putInt(KEY_UPDATE_PROMPTS_SHOWN_FOR_VERSION, 0)
        }
        editor.apply()
        refreshDecisionPreview()
    }

    fun recordEvent(
        type: AppEventType,
        metadata: String = "",
        moment: TriggerMoment = TriggerMoment.CARE_ACTION,
        isHighDelightMilestone: Boolean = false,
        isBusy: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        val editor = prefs.edit()

        if (type.isPositiveAction) {
            val nextPos = prefs.getInt(KEY_POSITIVE_ACTIONS, 0) + 1
            editor.putInt(KEY_POSITIVE_ACTIONS, nextPos)
            if (nextPos in PromptDecisionEngine.MILESTONE_THRESHOLDS &&
                !prefs.getBoolean(KEY_IS_ACTIVE_SUPPORTER, false) &&
                !prefs.getBoolean(KEY_DONATE_OPTED_OUT, false)
            ) {
                _milestoneReached.tryEmit(nextPos)
            }
        }
        if (type == AppEventType.TRIAGE_COMPLETED || type == AppEventType.RECOVERY_IMPROVED) {
            val nextAi = prefs.getInt(KEY_AI_SUCCESS_COUNT, 0) + 1
            editor.putInt(KEY_AI_SUCCESS_COUNT, nextAi)
        }
        if (type.isFrustrationSignal) {
            frustrationThisSession++
            editor.putLong(KEY_LAST_FRUSTRATION_AT, now)
        }
        editor.apply()

        scope.launch {
            dao.insertAppEvent(
                AppEventEntity(
                    eventName = type.name,
                    category = type.category.name,
                    metadata = metadata,
                    sessionId = sessionId,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    timestamp = now
                )
            )
            val total = dao.countAppEvents()
            if (total > 450) {
                dao.pruneOldAppEvents(keepCount = 350)
            }
        }

        val decision = evaluateCurrent(
            moment = moment,
            isHighDelight = isHighDelightMilestone,
            isBusy = isBusy,
            nowMs = now
        )
        _decisionSnapshot.value = decision
        _userStateSnapshot.value = readState()

        if (decision.chosenPrompt != null && _activeAutoPrompt.value == null) {
            showAutoPrompt(decision.chosenPrompt, decision.reason, now)
        }
    }

    fun refreshDecisionPreview() {
        _decisionSnapshot.value = evaluateCurrent(
            moment = TriggerMoment.POST_TASK_IDLE,
            isHighDelight = false,
            isBusy = false
        )
        _userStateSnapshot.value = readState()
    }

    private fun showAutoPrompt(type: PromptType, reason: String, nowMs: Long) {
        promptShownThisSession = true
        val editor = prefs.edit()
            .putLong(KEY_LAST_ANY_PROMPT_AT, nowMs)
            .putInt(KEY_SESSIONS_SINCE_LAST_PROMPT, 0)

        when (type) {
            PromptType.UPDATE_APP -> {
                val count = prefs.getInt(KEY_UPDATE_PROMPTS_SHOWN_FOR_VERSION, 0) + 1
                editor.putInt(KEY_UPDATE_PROMPTS_SHOWN_FOR_VERSION, count)
                    .putLong(KEY_LAST_UPDATE_PROMPT_AT, nowMs)
            }
            PromptType.RATE_APP -> {
                editor.putLong(KEY_LAST_RATE_PROMPT_AT, nowMs)
            }
            PromptType.DONATE_APP -> {
                editor.putLong(KEY_LAST_DONATE_PROMPT_AT, nowMs)
            }
            PromptType.SHARE_APP -> {
                editor.putLong(KEY_LAST_SHARE_PROMPT_AT, nowMs)
            }
        }
        editor.apply()

        _activeAutoPrompt.value = ActivePromptUi(
            type = type,
            availableVersionName = prefs.getString(KEY_AVAILABLE_UPDATE_NAME, null),
            updateNotes = prefs.getString(KEY_AVAILABLE_UPDATE_NOTES, "") ?: "",
            triggerReason = reason
        )

        recordEvent(
            type = AppEventType.PROMPT_SHOWN,
            metadata = "prompt=${type.name} reason=$reason",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
    }

    fun openManualPrompt(type: PromptType, source: String = "tools") {
        _activeAutoPrompt.value = ActivePromptUi(
            type = type,
            availableVersionName = prefs.getString(KEY_AVAILABLE_UPDATE_NAME, null),
            updateNotes = prefs.getString(KEY_AVAILABLE_UPDATE_NOTES, "") ?: "",
            triggerReason = "Opened manually ($source)"
        )
        if (type == PromptType.DONATE_APP) {
            recordEvent(
                type = AppEventType.DONATION_OPENED,
                metadata = "source=$source",
                moment = TriggerMoment.POST_TASK_IDLE,
                isBusy = true
            )
        }
    }

    fun dismissDonationBanner(source: String = "home_banner") {
        val now = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_DONATE_BANNER_DISMISSED_AT, now).apply()
        recordEvent(
            type = AppEventType.DONATION_BANNER_DISMISSED,
            metadata = "source=$source cooldown=14d",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
    }

    fun activateSupporterBadge(channel: String) {
        prefs.edit()
            .putBoolean(KEY_IS_ACTIVE_SUPPORTER, true)
            .apply()
        _activeAutoPrompt.value = null
        recordEvent(
            type = AppEventType.SUPPORTER_ACTIVATED,
            metadata = "channel=$channel",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
    }

    fun handlePromptOutcome(type: PromptType, action: PromptUserAction) {
        val now = System.currentTimeMillis()
        val editor = prefs.edit()
        when (type) {
            PromptType.UPDATE_APP -> {
                val availCode = prefs.getInt(KEY_AVAILABLE_UPDATE_CODE, BuildConfig.VERSION_CODE)
                when (action) {
                    PromptUserAction.ACCEPTED -> editor.putLong(KEY_LAST_UPDATE_PROMPT_AT, now)
                    PromptUserAction.SNOOZED -> editor.putLong(KEY_LAST_UPDATE_PROMPT_AT, now)
                    PromptUserAction.OPT_OUT -> editor.putInt(KEY_SKIPPED_UPDATE_CODE, availCode)
                }
            }
            PromptType.RATE_APP -> {
                when (action) {
                    PromptUserAction.ACCEPTED -> editor.putBoolean(KEY_RATE_ACCEPTED, true)
                    PromptUserAction.SNOOZED -> {
                        val nextDismiss = prefs.getInt(KEY_RATE_DISMISS_COUNT, 0) + 1
                        editor.putInt(KEY_RATE_DISMISS_COUNT, nextDismiss)
                            .putLong(KEY_LAST_RATE_PROMPT_AT, now)
                    }
                    PromptUserAction.OPT_OUT -> editor.putBoolean(KEY_RATE_OPTED_OUT, true)
                }
            }
            PromptType.DONATE_APP -> {
                when (action) {
                    PromptUserAction.ACCEPTED -> {
                        editor.putBoolean(KEY_IS_ACTIVE_SUPPORTER, true)
                    }
                    PromptUserAction.SNOOZED -> {
                        val nextDismiss = prefs.getInt(KEY_DONATE_DISMISS_COUNT, 0) + 1
                        editor.putInt(KEY_DONATE_DISMISS_COUNT, nextDismiss)
                            .putLong(KEY_LAST_DONATE_PROMPT_AT, now)
                            .putLong(KEY_LAST_DONATE_BANNER_DISMISSED_AT, now)
                    }
                    PromptUserAction.OPT_OUT -> editor.putBoolean(KEY_DONATE_OPTED_OUT, true)
                }
            }
            PromptType.SHARE_APP -> {
                when (action) {
                    PromptUserAction.ACCEPTED -> editor.putBoolean(KEY_SHARE_ACCEPTED, true)
                    PromptUserAction.SNOOZED -> {
                        val nextDismiss = prefs.getInt(KEY_SHARE_DISMISS_COUNT, 0) + 1
                        editor.putInt(KEY_SHARE_DISMISS_COUNT, nextDismiss)
                            .putLong(KEY_LAST_SHARE_PROMPT_AT, now)
                    }
                    PromptUserAction.OPT_OUT -> editor.putBoolean(KEY_SHARE_OPTED_OUT, true)
                }
            }
        }
        editor.apply()
        _activeAutoPrompt.value = null

        val eventType = when (action) {
            PromptUserAction.ACCEPTED -> AppEventType.PROMPT_ACCEPTED
            PromptUserAction.SNOOZED -> AppEventType.PROMPT_SNOOZED
            PromptUserAction.OPT_OUT -> AppEventType.PROMPT_OPT_OUT
        }
        recordEvent(
            type = eventType,
            metadata = "prompt=${type.name}",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
    }

    fun clearEventLog() {
        scope.launch {
            dao.clearAppEvents()
        }
    }

    private fun evaluateCurrent(
        moment: TriggerMoment,
        isHighDelight: Boolean = false,
        isBusy: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): PromptDecision {
        val state = readState()
        val ctx = PromptContext(
            moment = moment,
            sessionElapsedMs = (nowMs - sessionStartedAtMs).coerceAtLeast(0L),
            isBusyInActiveFlow = isBusy,
            isHighDelightMilestone = isHighDelight
        )
        return PromptDecisionEngine.evaluate(state, ctx, nowMs)
    }

    private fun readState(): PromptUserState {
        ensureFirstInstallRecorded()
        val availCode = prefs.getInt(KEY_AVAILABLE_UPDATE_CODE, -1).takeIf { it > 0 }
        val skippedCode = prefs.getInt(KEY_SKIPPED_UPDATE_CODE, -1).takeIf { it > 0 }
        return PromptUserState(
            firstInstallAtMs = prefs.getLong(KEY_FIRST_INSTALL_AT, System.currentTimeMillis()),
            totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0),
            positiveActionCount = prefs.getInt(KEY_POSITIVE_ACTIONS, 0),
            plantCount = prefs.getInt(KEY_PLANT_COUNT, 0),
            successfulTriageOrRecoveryCount = prefs.getInt(KEY_AI_SUCCESS_COUNT, 0),
            currentVersionCode = BuildConfig.VERSION_CODE,
            availableUpdateVersionCode = availCode,
            availableUpdateNotes = prefs.getString(KEY_AVAILABLE_UPDATE_NOTES, "") ?: "",
            skippedUpdateVersionCode = skippedCode,
            updatePromptsShownForVersion = prefs.getInt(KEY_UPDATE_PROMPTS_SHOWN_FOR_VERSION, 0),
            lastUpdatePromptAtMs = prefs.getLong(KEY_LAST_UPDATE_PROMPT_AT, 0L),
            lastAnyPromptAtMs = prefs.getLong(KEY_LAST_ANY_PROMPT_AT, 0L),
            sessionsSinceLastPrompt = prefs.getInt(KEY_SESSIONS_SINCE_LAST_PROMPT, 0),
            promptShownThisSession = promptShownThisSession,
            lastFrustrationAtMs = prefs.getLong(KEY_LAST_FRUSTRATION_AT, 0L),
            frustrationCountThisSession = frustrationThisSession,
            rateAccepted = prefs.getBoolean(KEY_RATE_ACCEPTED, false),
            rateOptedOut = prefs.getBoolean(KEY_RATE_OPTED_OUT, false),
            rateDismissCount = prefs.getInt(KEY_RATE_DISMISS_COUNT, 0),
            lastRatePromptAtMs = prefs.getLong(KEY_LAST_RATE_PROMPT_AT, 0L),
            shareAccepted = prefs.getBoolean(KEY_SHARE_ACCEPTED, false),
            shareOptedOut = prefs.getBoolean(KEY_SHARE_OPTED_OUT, false),
            shareDismissCount = prefs.getInt(KEY_SHARE_DISMISS_COUNT, 0),
            lastSharePromptAtMs = prefs.getLong(KEY_LAST_SHARE_PROMPT_AT, 0L),
            isActiveSupporter = prefs.getBoolean(KEY_IS_ACTIVE_SUPPORTER, false),
            donateOptedOut = prefs.getBoolean(KEY_DONATE_OPTED_OUT, false),
            donateDismissCount = prefs.getInt(KEY_DONATE_DISMISS_COUNT, 0),
            lastDonatePromptAtMs = prefs.getLong(KEY_LAST_DONATE_PROMPT_AT, 0L),
            lastDonateBannerDismissedAtMs = prefs.getLong(KEY_LAST_DONATE_BANNER_DISMISSED_AT, 0L)
        )
    }

    companion object {
        private const val PREFS_NAME = "leafcoach_engagement_prefs"
        private const val KEY_FIRST_INSTALL_AT = "first_install_at"
        private const val KEY_TOTAL_SESSIONS = "total_sessions"
        private const val KEY_POSITIVE_ACTIONS = "positive_actions"
        private const val KEY_PLANT_COUNT = "plant_count"
        private const val KEY_AI_SUCCESS_COUNT = "ai_success_count"
        private const val KEY_LAST_ANY_PROMPT_AT = "last_any_prompt_at"
        private const val KEY_SESSIONS_SINCE_LAST_PROMPT = "sessions_since_last_prompt"
        private const val KEY_LAST_FRUSTRATION_AT = "last_frustration_at"

        private const val KEY_AVAILABLE_UPDATE_CODE = "available_update_code"
        private const val KEY_AVAILABLE_UPDATE_NAME = "available_update_name"
        private const val KEY_AVAILABLE_UPDATE_NOTES = "available_update_notes"
        private const val KEY_SKIPPED_UPDATE_CODE = "skipped_update_code"
        private const val KEY_UPDATE_PROMPTS_SHOWN_FOR_VERSION = "update_prompts_shown_for_version"
        private const val KEY_LAST_UPDATE_PROMPT_AT = "last_update_prompt_at"

        private const val KEY_RATE_ACCEPTED = "rate_accepted"
        private const val KEY_RATE_OPTED_OUT = "rate_opted_out"
        private const val KEY_RATE_DISMISS_COUNT = "rate_dismiss_count"
        private const val KEY_LAST_RATE_PROMPT_AT = "last_rate_prompt_at"

        private const val KEY_SHARE_ACCEPTED = "share_accepted"
        private const val KEY_SHARE_OPTED_OUT = "share_opted_out"
        private const val KEY_SHARE_DISMISS_COUNT = "share_dismiss_count"
        private const val KEY_LAST_SHARE_PROMPT_AT = "last_share_prompt_at"

        private const val KEY_IS_ACTIVE_SUPPORTER = "is_active_supporter"
        private const val KEY_DONATE_OPTED_OUT = "donate_opted_out"
        private const val KEY_DONATE_DISMISS_COUNT = "donate_dismiss_count"
        private const val KEY_LAST_DONATE_PROMPT_AT = "last_donate_prompt_at"
        private const val KEY_LAST_DONATE_BANNER_DISMISSED_AT = "last_donate_banner_dismissed_at"
    }
}
