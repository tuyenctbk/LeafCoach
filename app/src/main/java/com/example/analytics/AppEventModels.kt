package com.example.analytics

enum class AppEventCategory(val label: String) {
    LIFECYCLE("Lifecycle"),
    CARE("Care"),
    AI("AI Doctor"),
    PROMPT("Smart Prompts"),
    SUPPORT("Support"),
    SYSTEM("System")
}

enum class AppEventType(
    val category: AppEventCategory,
    val displayLabel: String,
    val isPositiveAction: Boolean = false,
    val isFrustrationSignal: Boolean = false
) {
    APP_OPEN(AppEventCategory.LIFECYCLE, "App session started"),
    PLANT_ADDED(AppEventCategory.CARE, "Plant added to greenhouse", isPositiveAction = true),
    CARE_LOGGED(AppEventCategory.CARE, "Moisture check-in logged", isPositiveAction = true),
    QUEUE_CLEARED(AppEventCategory.CARE, "Daily care queue completed", isPositiveAction = true),
    VOICE_CHECKIN(AppEventCategory.CARE, "Hands-free voice check-in", isPositiveAction = true),
    LIGHT_SAVED(AppEventCategory.CARE, "Lux light reading saved", isPositiveAction = true),
    NFC_LINKED(AppEventCategory.CARE, "NFC pot tag linked", isPositiveAction = true),
    TRIAGE_COMPLETED(AppEventCategory.AI, "Leaf triage plan completed", isPositiveAction = true),
    RECOVERY_IMPROVED(AppEventCategory.AI, "Day-7 recovery improving", isPositiveAction = true),
    AI_FRUSTRATION(AppEventCategory.AI, "AI error or quota limit hit", isFrustrationSignal = true),
    PLANT_DELETED(AppEventCategory.CARE, "Plant removed from garden", isFrustrationSignal = true),
    PROMPT_SHOWN(AppEventCategory.PROMPT, "Auto-suggestion displayed"),
    PROMPT_ACCEPTED(AppEventCategory.PROMPT, "Suggestion accepted"),
    PROMPT_SNOOZED(AppEventCategory.PROMPT, "Suggestion snoozed (Later)"),
    PROMPT_OPT_OUT(AppEventCategory.PROMPT, "Suggestion muted (Don't ask)"),
    DONATION_OPENED(AppEventCategory.SUPPORT, "Support options opened"),
    DONATION_METHOD_CLICKED(AppEventCategory.SUPPORT, "Support channel launched"),
    DONATION_LINK_COPIED(AppEventCategory.SUPPORT, "Support link copied"),
    DONATION_LINK_SHARED(AppEventCategory.SUPPORT, "Support link shared"),
    DONATION_BANNER_DISMISSED(AppEventCategory.SUPPORT, "Support banner snoozed (14d)"),
    SUPPORTER_ACTIVATED(AppEventCategory.SUPPORT, "Active Supporter badge unlocked"),
    MANUAL_SHARE_CLICKED(AppEventCategory.SYSTEM, "Manual Share opened"),
    MANUAL_RATE_CLICKED(AppEventCategory.SYSTEM, "Manual Rate opened"),
    MANUAL_UPDATE_CHECKED(AppEventCategory.SYSTEM, "Manual Update check run")
}

enum class PromptType(val title: String) {
    UPDATE_APP("App Update Available"),
    RATE_APP("Rate LeafCoach"),
    DONATE_APP("Support LeafCoach"),
    SHARE_APP("Share LeafCoach")
}

enum class TriggerMoment {
    APP_START,          // Strictly blocked for unsolicited auto-popups
    CARE_ACTION,        // Routine single care check
    POSITIVE_MILESTONE, // Triage success, recovery improving, queue cleared, multi-plant add
    POST_TASK_IDLE      // Settled on screen after browsing/tools
}

enum class PromptUserAction {
    ACCEPTED,
    SNOOZED,
    OPT_OUT
}

data class PromptUserState(
    val firstInstallAtMs: Long,
    val totalSessions: Int,
    val positiveActionCount: Int,
    val plantCount: Int,
    val successfulTriageOrRecoveryCount: Int,
    val currentVersionCode: Int,
    val availableUpdateVersionCode: Int? = null,
    val availableUpdateNotes: String = "",
    val skippedUpdateVersionCode: Int? = null,
    val updatePromptsShownForVersion: Int = 0,
    val lastUpdatePromptAtMs: Long = 0L,
    val lastAnyPromptAtMs: Long = 0L,
    val sessionsSinceLastPrompt: Int = 0,
    val promptShownThisSession: Boolean = false,
    val lastFrustrationAtMs: Long = 0L,
    val frustrationCountThisSession: Int = 0,
    val rateAccepted: Boolean = false,
    val rateOptedOut: Boolean = false,
    val rateDismissCount: Int = 0,
    val lastRatePromptAtMs: Long = 0L,
    val shareAccepted: Boolean = false,
    val shareOptedOut: Boolean = false,
    val shareDismissCount: Int = 0,
    val lastSharePromptAtMs: Long = 0L,
    val isActiveSupporter: Boolean = false,
    val donateOptedOut: Boolean = false,
    val donateDismissCount: Int = 0,
    val lastDonatePromptAtMs: Long = 0L,
    val lastDonateBannerDismissedAtMs: Long = 0L
)

data class PromptContext(
    val moment: TriggerMoment,
    val sessionElapsedMs: Long,
    val isBusyInActiveFlow: Boolean = false,
    val isHighDelightMilestone: Boolean = false
)

data class PromptDecision(
    val chosenPrompt: PromptType?,
    val reason: String,
    val updateStatusReason: String,
    val rateStatusReason: String,
    val shareStatusReason: String,
    val donateStatusReason: String = "",
    val showHomeDonateBanner: Boolean = false
)

data class ActivePromptUi(
    val type: PromptType,
    val availableVersionName: String? = null,
    val updateNotes: String = "",
    val triggerReason: String = ""
)
