package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiFeatureType
import com.example.ai.AiModelConfig
import com.example.ai.AiTierUsed
import com.example.ai.OfflineBotanicalEngine
import com.example.ai.PlantDoctorService
import com.example.ai.RecoveryComparisonResult
import com.example.ai.SnapToAddResult
import com.example.ai.VoiceActionResult
import com.example.analytics.ActivePromptUi
import com.example.analytics.AppEventTracker
import com.example.analytics.AppEventType
import com.example.analytics.AppFeedbackActions
import com.example.analytics.DonationConfig
import com.example.analytics.PromptDecision
import com.example.analytics.PromptType
import com.example.analytics.PromptUserAction
import com.example.analytics.PromptUserState
import com.example.analytics.TriggerMoment
import com.example.analytics.UrlLaunchOutcome
import com.example.data.AiQuotaManager
import com.example.data.AiQuotaSnapshot
import com.example.data.CareScheduleEngine
import com.example.data.LocalBackupManager
import com.example.data.PlantRepository
import com.example.data.local.AppEventEntity
import com.example.data.local.CareLogEntity
import com.example.data.local.DiagnosisEntity
import com.example.data.local.HealthStatus
import com.example.data.local.LeafCoachDatabase
import com.example.data.local.PendingTriageDraftEntity
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import com.example.util.ImageUtils
import com.example.util.NotificationHelper
import com.example.widget.LeafCoachWidget
import com.example.worker.PlantReminderScheduler
import com.example.worker.ReminderPreferences
import com.example.worker.ReminderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "GardenViewModel"

data class GardenSummaryUiState(
    val allPlants: List<PlantEntity> = emptyList(),
    val dueTodayOrOverdue: List<PlantEntity> = emptyList(),
    val upcomingPlants: List<PlantEntity> = emptyList(),
    val needsCareCount: Int = 0
)

sealed interface SnapToAddUiState {
    data object Idle : SnapToAddUiState
    data object Identifying : SnapToAddUiState
    data class Success(
        val result: SnapToAddResult,
        val localPhotoUri: String?
    ) : SnapToAddUiState
    data class QuotaExhausted(val message: String) : SnapToAddUiState
    data class Error(val message: String) : SnapToAddUiState
}

sealed interface RecoveryCompareUiState {
    data object Idle : RecoveryCompareUiState
    data object Comparing : RecoveryCompareUiState
    data class Success(
        val result: RecoveryComparisonResult,
        val loggedToTimeline: Boolean = true
    ) : RecoveryCompareUiState
    data class QuotaExhausted(val message: String) : RecoveryCompareUiState
    data class Error(val message: String) : RecoveryCompareUiState
}

sealed interface VoiceCoachUiState {
    data object Idle : VoiceCoachUiState
    data class Thinking(val transcript: String) : VoiceCoachUiState
    data class Result(
        val spokenCommand: String,
        val replyText: String,
        val tierUsed: AiTierUsed,
        val wasLocalLogAction: Boolean
    ) : VoiceCoachUiState
}

class GardenViewModel(
    private val appContext: Context,
    private val database: LeafCoachDatabase,
    private val repository: PlantRepository,
    private val doctorService: PlantDoctorService,
    private val quotaManager: AiQuotaManager,
    private val eventTracker: AppEventTracker
) : ViewModel() {

    val gardenState: StateFlow<GardenSummaryUiState> = repository.allPlants
        .map { plants ->
            eventTracker.updatePlantCount(plants.size)
            val now = System.currentTimeMillis()
            val due = plants.filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) <= 0 }
            val upcoming = plants.filter { CareScheduleEngine.daysUntilCheck(it.nextCheckAt, now) > 0 }
            val needsCare = plants.count { it.healthStatus != "THRIVING" }
            GardenSummaryUiState(
                allPlants = plants,
                dueTodayOrOverdue = due,
                upcomingPlants = upcoming,
                needsCareCount = needsCare
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = GardenSummaryUiState()
        )

    val allDiagnoses: StateFlow<List<DiagnosisEntity>> = repository.allDiagnoses
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val pendingDrafts: StateFlow<List<PendingTriageDraftEntity>> = repository.pendingDrafts
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val recentAppEvents: StateFlow<List<AppEventEntity>> = eventTracker.recentEvents
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val activeAutoPrompt: StateFlow<ActivePromptUi?> = eventTracker.activeAutoPrompt
    val promptDecisionSnapshot: StateFlow<PromptDecision> = eventTracker.decisionSnapshot
    val promptUserStateSnapshot: StateFlow<PromptUserState> = eventTracker.userStateSnapshot
    val milestoneReached: SharedFlow<Int> = eventTracker.milestoneReached

    val roomMicroclimates: StateFlow<List<RoomMicroclimateEntity>> = repository.roomMicroclimates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _reminderSettings = MutableStateFlow(ReminderPreferences.load(appContext))
    val reminderSettings: StateFlow<ReminderSettings> = _reminderSettings.asStateFlow()

    private val _lastBackupAtMillis = MutableStateFlow(LocalBackupManager.getLastBackupTimestamp(appContext))
    val lastBackupAtMillis: StateFlow<Long?> = _lastBackupAtMillis.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    val quotaSnapshot: StateFlow<AiQuotaSnapshot> = quotaManager.snapshot

    private val _snapToAddState = MutableStateFlow<SnapToAddUiState>(SnapToAddUiState.Idle)
    val snapToAddState: StateFlow<SnapToAddUiState> = _snapToAddState.asStateFlow()

    private val _recoveryState = MutableStateFlow<RecoveryCompareUiState>(RecoveryCompareUiState.Idle)
    val recoveryState: StateFlow<RecoveryCompareUiState> = _recoveryState.asStateFlow()

    private val _voiceCoachState = MutableStateFlow<VoiceCoachUiState>(VoiceCoachUiState.Idle)
    val voiceCoachState: StateFlow<VoiceCoachUiState> = _voiceCoachState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _nfcMatchedPlantId = MutableSharedFlow<Long>(extraBufferCapacity = 2)
    val nfcMatchedPlantId: SharedFlow<Long> = _nfcMatchedPlantId.asSharedFlow()

    fun observePlant(plantId: Long): Flow<PlantEntity?> = repository.observePlant(plantId)
    fun observeCareLogs(plantId: Long): Flow<List<CareLogEntity>> = repository.observeCareLogs(plantId)
    fun observeDiagnoses(plantId: Long): Flow<List<DiagnosisEntity>> = repository.observeDiagnosesForPlant(plantId)

    fun formattedQuotaResetCountdown(): String = quotaManager.formattedResetCountdown()

    fun refreshQuota() {
        quotaManager.refreshIfNewDay()
    }

    init {
        viewModelScope.launch {
            val plants = runCatching { database.dao().getAllPlantsSnapshot() }.getOrDefault(emptyList())
            PlantReminderScheduler.syncAll(appContext, plants, _reminderSettings.value)
        }
    }

    private fun refreshHomeWidgets() {
        viewModelScope.launch {
            val plants = runCatching { database.dao().getAllPlantsSnapshot() }.getOrDefault(emptyList())
            PlantReminderScheduler.syncAll(appContext, plants, _reminderSettings.value)
            LeafCoachWidget.refreshAll(appContext)
        }
    }

    // --- WorkManager Watering-Schedule Reminders ---

    fun updateMorningReminder(
        enabled: Boolean = _reminderSettings.value.enabled,
        hourOfDay: Int = _reminderSettings.value.hourOfDay,
        minute: Int = _reminderSettings.value.minute,
        quietWhenNoneDue: Boolean = _reminderSettings.value.quietWhenNoneDue,
        perPlantScheduleEnabled: Boolean = _reminderSettings.value.perPlantScheduleEnabled
    ) {
        val updated = ReminderSettings(
            enabled = enabled,
            hourOfDay = hourOfDay,
            minute = minute,
            quietWhenNoneDue = quietWhenNoneDue,
            perPlantScheduleEnabled = perPlantScheduleEnabled
        )
        ReminderPreferences.save(appContext, updated)
        _reminderSettings.value = updated
        viewModelScope.launch {
            val plants = runCatching { database.dao().getAllPlantsSnapshot() }.getOrDefault(emptyList())
            PlantReminderScheduler.syncAll(appContext, plants, updated)
        }
        _snackbarMessage.tryEmit(
            when {
                !updated.enabled -> "Plant check reminders paused"
                updated.perPlantScheduleEnabled -> "Per-plant schedule reminders synced for ${updated.formattedTime}"
                else -> "Daily morning digest set for ${updated.formattedTime}"
            }
        )
    }

    // --- Zero-Permission Local JSON Backup & Restore ---

    fun exportGardenBackup(destinationUri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val summary = LocalBackupManager.exportToUri(appContext, database, destinationUri)
                _lastBackupAtMillis.value = summary.exportedAtMillis
                _snackbarMessage.tryEmit(
                    "Backed up ${summary.plantCount} plants, ${summary.careLogCount} logs & ${summary.roomCount} rooms!"
                )
            } catch (e: Exception) {
                Log.e(TAG, "Backup export failed", e)
                _snackbarMessage.tryEmit(e.localizedMessage ?: "Could not export backup file.")
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun importGardenBackup(sourceUri: Uri, replaceExisting: Boolean) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val summary = LocalBackupManager.importFromUri(
                    context = appContext,
                    database = database,
                    sourceUri = sourceUri,
                    replaceExisting = replaceExisting
                )
                refreshHomeWidgets()
                val verb = if (summary.replacedExisting) "Restored" else "Merged"
                _snackbarMessage.tryEmit(
                    "$verb ${summary.plantCount} plants, ${summary.careLogCount} logs & ${summary.diagnosisCount} diagnoses."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Backup import failed", e)
                _snackbarMessage.tryEmit(e.localizedMessage ?: "Could not restore selected backup file.")
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    // --- Room Microclimates & Seasonal Fertilizer / Repot Logging ---

    fun saveRoomLightReading(roomName: String, lux: Int, zoneLabel: String) {
        viewModelScope.launch {
            val updatedCount = repository.saveRoomMicroclimate(
                roomName = roomName,
                measuredLux = lux,
                luxZoneLabel = zoneLabel
            )
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = AppEventType.LIGHT_SAVED,
                metadata = "room=$roomName lux=$lux plants=$updatedCount",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit(
                "Calibrated $roomName ($lux lx) across $updatedCount plant${if (updatedCount == 1) "" else "s"}"
            )
        }
    }

    fun toggleRoomRadiator(roomName: String, enabled: Boolean) {
        viewModelScope.launch {
            val count = repository.saveRoomMicroclimate(
                roomName = roomName,
                hasRadiatorOrDryHeat = enabled
            )
            refreshHomeWidgets()
            _snackbarMessage.tryEmit(
                if (enabled) "$roomName dry heat on (-15% interval for $count plants)"
                else "$roomName dry heat off ($count plants recalibrated)"
            )
        }
    }

    fun toggleRoomHumidifier(roomName: String, enabled: Boolean) {
        viewModelScope.launch {
            val count = repository.saveRoomMicroclimate(
                roomName = roomName,
                hasHumidifier = enabled
            )
            refreshHomeWidgets()
            _snackbarMessage.tryEmit(
                if (enabled) "$roomName humidifier on (+10% interval for $count plants)"
                else "$roomName humidifier off ($count plants recalibrated)"
            )
        }
    }

    fun logFertilized(plant: PlantEntity) {
        viewModelScope.launch {
            repository.logFertilized(plant)
            eventTracker.recordEvent(
                type = AppEventType.CARE_LOGGED,
                metadata = "action=fertilized plant=${plant.name}",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit("Logged fertilizing for ${plant.name}")
        }
    }

    fun logRepotted(plant: PlantEntity) {
        viewModelScope.launch {
            repository.logRepotted(plant)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = AppEventType.CARE_LOGGED,
                metadata = "action=repotted plant=${plant.name}",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit("Logged repotting for ${plant.name}")
        }
    }

    // --- Event Logging, Update Checks & Engagement Prompt Actions ---

    fun handlePromptAction(context: Context, type: PromptType, action: PromptUserAction) {
        eventTracker.handlePromptOutcome(type, action)
        if (action == PromptUserAction.ACCEPTED) {
            when (type) {
                PromptType.RATE_APP, PromptType.UPDATE_APP -> {
                    val opened = AppFeedbackActions.openPlayStoreListing(context)
                    if (!opened) {
                        _snackbarMessage.tryEmit("Google Play Store app not available on this device.")
                    }
                }
                PromptType.SHARE_APP -> {
                    val opened = AppFeedbackActions.shareApp(context)
                    if (!opened) {
                        _snackbarMessage.tryEmit("No sharing app found on this device.")
                    }
                }
                PromptType.DONATE_APP -> {
                    _snackbarMessage.tryEmit("Thank you for supporting independent development!")
                }
            }
        }
    }

    fun openDonationDialog(source: String = "header_bar") {
        eventTracker.openManualPrompt(PromptType.DONATE_APP, source)
    }

    fun dismissDonationBanner(source: String = "home_banner") {
        eventTracker.dismissDonationBanner(source)
        _snackbarMessage.tryEmit("Support banner hidden for 14 days.")
    }

    fun openPayPalDonation(context: Context, url: String) {
        eventTracker.recordEvent(
            type = AppEventType.DONATION_METHOD_CLICKED,
            metadata = "channel=paypal url=$url",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        when (AppFeedbackActions.openExternalUrlWithFallback(context, url, "PayPal link")) {
            UrlLaunchOutcome.OPENED_EXTERNAL -> Unit
            UrlLaunchOutcome.COPIED_CLIPBOARD_FALLBACK ->
                _snackbarMessage.tryEmit("PayPal link copied — paste in browser or PayPal app.")
            UrlLaunchOutcome.FAILED ->
                _snackbarMessage.tryEmit("Could not open PayPal link on this device.")
        }
    }

    fun openKofiDonation(context: Context, url: String = DonationConfig.buildKofiUrl()) {
        eventTracker.recordEvent(
            type = AppEventType.DONATION_METHOD_CLICKED,
            metadata = "channel=kofi url=$url",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        when (AppFeedbackActions.openExternalUrlWithFallback(context, url, "Ko-fi link")) {
            UrlLaunchOutcome.OPENED_EXTERNAL -> Unit
            UrlLaunchOutcome.COPIED_CLIPBOARD_FALLBACK ->
                _snackbarMessage.tryEmit("Ko-fi link copied to clipboard — paste in your browser.")
            UrlLaunchOutcome.FAILED ->
                _snackbarMessage.tryEmit("Could not open Ko-fi link on this device.")
        }
    }

    fun copyDonationLink(context: Context, label: String, url: String) {
        val copied = AppFeedbackActions.copyToClipboard(context, label, url)
        eventTracker.recordEvent(
            type = AppEventType.DONATION_LINK_COPIED,
            metadata = "label=$label",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        _snackbarMessage.tryEmit(
            if (copied) "$label copied to clipboard."
            else "Unable to access clipboard on this device."
        )
    }

    fun shareDonationLink(context: Context, url: String) {
        eventTracker.recordEvent(
            type = AppEventType.DONATION_LINK_SHARED,
            metadata = "url=$url",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        val opened = AppFeedbackActions.shareDonationLink(context, url)
        if (!opened) {
            AppFeedbackActions.copyToClipboard(context, "Support link", url)
            _snackbarMessage.tryEmit("No share sheet found — support link copied instead.")
        }
    }

    fun activateSupporterBadge(channel: String) {
        eventTracker.activateSupporterBadge(channel)
        _snackbarMessage.tryEmit("Thank you! Active Supporter badge unlocked.")
    }

    fun onManualShareClicked(context: Context) {
        eventTracker.recordEvent(
            type = AppEventType.MANUAL_SHARE_CLICKED,
            metadata = "source=tools",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        val opened = AppFeedbackActions.shareApp(context)
        if (!opened) {
            _snackbarMessage.tryEmit("No sharing app found on this device.")
        }
    }

    fun onManualRateClicked(context: Context) {
        eventTracker.recordEvent(
            type = AppEventType.MANUAL_RATE_CLICKED,
            metadata = "source=tools",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        eventTracker.openManualPrompt(PromptType.RATE_APP)
    }

    fun onManualCheckUpdatesClicked(context: Context) {
        eventTracker.recordEvent(
            type = AppEventType.MANUAL_UPDATE_CHECKED,
            metadata = "source=tools",
            moment = TriggerMoment.POST_TASK_IDLE,
            isBusy = true
        )
        viewModelScope.launch {
            val result = AppFeedbackActions.checkForAppUpdate(context)
            _updateStatusMessage.value = result.statusMessage
            if (result.isUpdateAvailable) {
                eventTracker.recordAvailableUpdate(
                    versionCode = result.latestVersionCode,
                    versionName = result.latestVersionName,
                    releaseNotes = result.releaseNotes
                )
                eventTracker.openManualPrompt(PromptType.UPDATE_APP)
            }
        }
    }

    fun refreshDecisionPreview() {
        eventTracker.refreshDecisionPreview()
    }

    fun clearEventLog() {
        eventTracker.clearEventLog()
        _snackbarMessage.tryEmit("Cleared local activity log")
    }

    // --- Quota, Eco Lite & Optional BYOK Controls ---

    fun setEcoLiteMode(enabled: Boolean) {
        quotaManager.setEcoLiteMode(enabled)
        _snackbarMessage.tryEmit(
            if (enabled) "Eco Lite AI enabled — faster, lower-quota scans"
            else "Standard AI mode restored"
        )
    }

    fun claimDailyGraceCredits() {
        val claimed = quotaManager.claimDailyGraceCredits()
        if (claimed) {
            _snackbarMessage.tryEmit(
                "+${AiQuotaManager.GRACE_VISION_BONUS} Vision scans & +${AiQuotaManager.GRACE_CHAT_BONUS} Coach replies unlocked for today!"
            )
        } else {
            _snackbarMessage.tryEmit("Daily grace bonus already claimed today. Resets in ${quotaManager.formattedResetCountdown()}.")
        }
    }

    fun saveByokKey(rawKey: String) {
        quotaManager.saveByokKey(rawKey)
        if (rawKey.isNotBlank()) {
            _snackbarMessage.tryEmit("Personal Gemini key saved locally & active (BYOK)")
        }
    }

    fun setByokEnabled(enabled: Boolean) {
        quotaManager.setByokEnabled(enabled)
        _snackbarMessage.tryEmit(
            if (enabled) "Using your personal Gemini API key (BYOK)"
            else "Switched back to built-in free Firebase AI Logic"
        )
    }

    fun clearByokKey() {
        quotaManager.clearByokKey()
        _snackbarMessage.tryEmit("Removed personal Gemini API key")
    }

    fun deletePendingDraft(draftId: Long) {
        viewModelScope.launch {
            repository.deletePendingDraft(draftId)
            _snackbarMessage.tryEmit("Removed queued triage draft")
        }
    }

    // --- Snap-to-Add Plant Onboarding (Eco Lite Vision AI) ---

    fun clearSnapToAddState() {
        _snapToAddState.value = SnapToAddUiState.Idle
    }

    fun runSnapToAdd(context: Context, photoUri: Uri) {
        viewModelScope.launch {
            if (!quotaManager.tryConsumeCredit(AiFeatureType.SNAP_TO_ADD)) {
                _snapToAddState.value = SnapToAddUiState.QuotaExhausted(
                    "Daily Vision scans used up (resets in ${quotaManager.formattedResetCountdown()}). You can still fill the form manually or claim +2 grace scans in Tools."
                )
                return@launch
            }

            _snapToAddState.value = SnapToAddUiState.Identifying
            var consumed = true
            try {
                val bitmap = ImageUtils.decodeScaledBitmap(
                    context = context,
                    uri = photoUri,
                    maxDimension = AiModelConfig.ECO_LITE_IMAGE_MAX_PX
                ) ?: throw IllegalStateException("Could not read selected photo.")

                val savedLocalUri = ImageUtils.copyToAppStorage(context, photoUri)
                val result = try {
                    withTimeout(45_000L) {
                        doctorService.identifyPlantForAdd(
                            plantBitmap = bitmap,
                            byokKey = quotaManager.getByokKey()
                        )
                    }
                } finally {
                    bitmap.recycle()
                }
                consumed = false
                _snapToAddState.value = SnapToAddUiState.Success(result, savedLocalUri)
            } catch (e: TimeoutCancellationException) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.SNAP_TO_ADD)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=snap_to_add reason=timeout",
                    moment = TriggerMoment.CARE_ACTION,
                    isBusy = true
                )
                _snapToAddState.value = SnapToAddUiState.Error("Plant ID timed out. Credit refunded — try again or enter manually.")
            } catch (e: CancellationException) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.SNAP_TO_ADD)
                throw e
            } catch (e: Exception) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.SNAP_TO_ADD)
                Log.e(TAG, "Snap-to-Add failed", e)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=snap_to_add reason=${e.javaClass.simpleName}",
                    moment = TriggerMoment.CARE_ACTION,
                    isBusy = true
                )
                if (AiModelConfig.isRateLimitOrQuotaError(e)) {
                    _snapToAddState.value = SnapToAddUiState.QuotaExhausted(
                        "Cloud AI is busy right now. Credit refunded — fill fields manually or retry shortly."
                    )
                } else {
                    _snapToAddState.value = SnapToAddUiState.Error(
                        e.localizedMessage ?: "Couldn't identify plant from photo. Credit refunded."
                    )
                }
            }
        }
    }

    // --- Day-7 Before/After Recovery Comparison ---

    fun clearRecoveryState() {
        _recoveryState.value = RecoveryCompareUiState.Idle
    }

    fun runAiRecoveryComparison(
        context: Context,
        plant: PlantEntity,
        beforeDiagnosis: DiagnosisEntity,
        afterPhotoUri: Uri
    ) {
        val beforeUriStr = beforeDiagnosis.photoUri
        if (beforeUriStr.isNullOrBlank()) {
            _recoveryState.value = RecoveryCompareUiState.Error("Original diagnosis has no saved photo to compare against.")
            return
        }

        viewModelScope.launch {
            if (!quotaManager.tryConsumeCredit(AiFeatureType.RECOVERY_COMPARE)) {
                _recoveryState.value = RecoveryCompareUiState.QuotaExhausted(
                    "Daily Vision scans reached (resets in ${quotaManager.formattedResetCountdown()}). Use the instant 0-credit visual self-check below!"
                )
                return@launch
            }

            _recoveryState.value = RecoveryCompareUiState.Comparing
            var consumed = true
            try {
                val snap = quotaManager.refreshIfNewDay()
                val maxPx = if (snap.shouldPreferEcoLite) {
                    AiModelConfig.ECO_LITE_IMAGE_MAX_PX
                } else {
                    AiModelConfig.STANDARD_IMAGE_MAX_PX
                }
                val beforeBmp = ImageUtils.decodeScaledBitmap(context, Uri.parse(beforeUriStr), maxPx)
                    ?: throw IllegalStateException("Could not load Day-1 diagnosis photo.")
                val afterBmp = ImageUtils.decodeScaledBitmap(context, afterPhotoUri, maxPx)
                    ?: run {
                        beforeBmp.recycle()
                        throw IllegalStateException("Could not read follow-up photo.")
                    }

                val result = try {
                    withTimeout(60_000L) {
                        doctorService.compareRecovery(
                            beforeBitmap = beforeBmp,
                            afterBitmap = afterBmp,
                            plantName = plant.name,
                            originalIssue = beforeDiagnosis.primaryIssue,
                            preferEcoLite = snap.shouldPreferEcoLite,
                            byokKey = quotaManager.getByokKey(),
                            onAutoCascade = { quotaManager.recordFallbackCascade() }
                        )
                    }
                } finally {
                    beforeBmp.recycle()
                    afterBmp.recycle()
                }
                consumed = false

                val mappedHealth = runCatching {
                    HealthStatus.valueOf(result.recommendedHealthStatus)
                }.getOrDefault(HealthStatus.WATCH)

                repository.logRecoveryCheck(
                    plant = plant,
                    verdict = result.verdict,
                    summary = result.headline,
                    healthStatus = mappedHealth,
                    recommendedIntervalDays = result.recommendedCheckIntervalDays
                )
                refreshHomeWidgets()

                _recoveryState.value = RecoveryCompareUiState.Success(result, loggedToTimeline = true)
                _snackbarMessage.tryEmit("Recovery check logged for ${plant.name}")
                if (result.verdict == "IMPROVING") {
                    eventTracker.recordEvent(
                        type = AppEventType.RECOVERY_IMPROVED,
                        metadata = "plant=${plant.name} tier=${result.tierUsed.name}",
                        moment = TriggerMoment.POSITIVE_MILESTONE,
                        isHighDelightMilestone = true
                    )
                } else {
                    eventTracker.recordEvent(
                        type = AppEventType.CARE_LOGGED,
                        metadata = "recovery=${result.verdict}",
                        moment = TriggerMoment.CARE_ACTION
                    )
                }
            } catch (e: TimeoutCancellationException) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.RECOVERY_COMPARE)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=recovery_compare reason=timeout",
                    moment = TriggerMoment.CARE_ACTION
                )
                _recoveryState.value = RecoveryCompareUiState.Error("Comparison timed out. Credit refunded — try again or use offline self-check.")
            } catch (e: CancellationException) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.RECOVERY_COMPARE)
                throw e
            } catch (e: Exception) {
                if (consumed) quotaManager.refundCredit(AiFeatureType.RECOVERY_COMPARE)
                Log.e(TAG, "Recovery compare failed", e)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=recovery_compare reason=${e.javaClass.simpleName}",
                    moment = TriggerMoment.CARE_ACTION
                )
                if (AiModelConfig.isRateLimitOrQuotaError(e)) {
                    _recoveryState.value = RecoveryCompareUiState.QuotaExhausted(
                        "Cloud AI rate-limited. Credit refunded — log an instant 0-credit self-check below!"
                    )
                } else {
                    _recoveryState.value = RecoveryCompareUiState.Error(
                        e.localizedMessage ?: "Recovery comparison failed. Credit refunded."
                    )
                }
            }
        }
    }

    fun logOfflineRecoverySelfCheck(
        plant: PlantEntity,
        verdict: String,
        healthStatus: HealthStatus
    ) {
        viewModelScope.launch {
            val nextInterval = when (verdict) {
                "IMPROVING" -> plant.baseWaterDays
                "WORSENING" -> (plant.baseWaterDays + 2).coerceIn(3, 24)
                else -> plant.baseWaterDays
            }
            val summary = when (verdict) {
                "IMPROVING" -> "Owner visual self-check: Foliage looking healthier & recovering"
                "WORSENING" -> "Owner visual self-check: Symptoms still spreading — monitoring closely"
                else -> "Owner visual self-check: Holding steady, keeping current care plan"
            }
            repository.logRecoveryCheck(
                plant = plant,
                verdict = verdict,
                summary = summary,
                healthStatus = healthStatus,
                recommendedIntervalDays = nextInterval
            )
            refreshHomeWidgets()
            _recoveryState.value = RecoveryCompareUiState.Success(
                result = RecoveryComparisonResult(
                    verdict = verdict,
                    headline = summary,
                    visualChanges = "Logged locally with 0 cloud tokens. Your care timeline and health status have been updated.",
                    nextSteps = listOf(
                        if (verdict == "WORSENING") "Run a fresh AI Leaf Triage scan or inspect roots & leaf undersides."
                        else "Continue soil check-backs every ${nextInterval}d and tap 'Still Damp' if moist."
                    ),
                    recommendedHealthStatus = healthStatus.name,
                    recommendedCheckIntervalDays = nextInterval,
                    tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE
                ),
                loggedToTimeline = true
            )
            _snackbarMessage.tryEmit("Offline recovery check saved for ${plant.name}")
        }
    }

    // --- Muddy-Hands Voice Check-In & Spoken Care Coach ---

    fun dismissVoiceReply() {
        _voiceCoachState.value = VoiceCoachUiState.Idle
    }

    fun handleVoiceTranscript(transcript: String, onSpeakReply: (String) -> Unit) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) return

        viewModelScope.launch {
            val plants = gardenState.value.allPlants
            when (val parsed = OfflineBotanicalEngine.parseVoiceCommand(cleaned, plants)) {
                is VoiceActionResult.LogWatered -> {
                    val updated = repository.logWatered(parsed.plant)
                    NotificationHelper.cancelPlantNotification(appContext, parsed.plant.id)
                    refreshHomeWidgets()
                    eventTracker.recordEvent(
                        type = AppEventType.VOICE_CHECKIN,
                        metadata = "action=watered plant=${parsed.plant.name}",
                        moment = TriggerMoment.CARE_ACTION
                    )
                    val reply = "Logged watering for ${parsed.plant.name}. Next soil check in ${updated.computedIntervalDays} days."
                    _voiceCoachState.value = VoiceCoachUiState.Result(
                        spokenCommand = cleaned,
                        replyText = reply,
                        tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE,
                        wasLocalLogAction = true
                    )
                    onSpeakReply(reply)
                }

                is VoiceActionResult.LogStillDamp -> {
                    repository.logStillDamp(parsed.plant)
                    NotificationHelper.cancelPlantNotification(appContext, parsed.plant.id)
                    refreshHomeWidgets()
                    eventTracker.recordEvent(
                        type = AppEventType.VOICE_CHECKIN,
                        metadata = "action=still_damp plant=${parsed.plant.name}",
                        moment = TriggerMoment.CARE_ACTION
                    )
                    val reply = "Got it — ${parsed.plant.name} is still damp. Snoozed 3 days and lengthened future cadence."
                    _voiceCoachState.value = VoiceCoachUiState.Result(
                        spokenCommand = cleaned,
                        replyText = reply,
                        tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE,
                        wasLocalLogAction = true
                    )
                    onSpeakReply(reply)
                }

                is VoiceActionResult.LogDryEarly -> {
                    val updated = repository.logDryEarly(parsed.plant)
                    NotificationHelper.cancelPlantNotification(appContext, parsed.plant.id)
                    refreshHomeWidgets()
                    eventTracker.recordEvent(
                        type = AppEventType.VOICE_CHECKIN,
                        metadata = "action=dry_early plant=${parsed.plant.name}",
                        moment = TriggerMoment.CARE_ACTION
                    )
                    val reply = "Logged dry early for ${parsed.plant.name}. Watered now and shortened cadence to every ${updated.computedIntervalDays} days."
                    _voiceCoachState.value = VoiceCoachUiState.Result(
                        spokenCommand = cleaned,
                        replyText = reply,
                        tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE,
                        wasLocalLogAction = true
                    )
                    onSpeakReply(reply)
                }

                is VoiceActionResult.AskCoach -> {
                    _voiceCoachState.value = VoiceCoachUiState.Thinking(cleaned)
                    val targetPlant = parsed.matchedPlant ?: gardenState.value.dueTodayOrOverdue.firstOrNull()
                    val potMat = targetPlant?.let {
                        runCatching { PotMaterial.valueOf(it.potMaterial) }.getOrDefault(PotMaterial.CERAMIC)
                    } ?: PotMaterial.CERAMIC
                    val hasDrain = targetPlant?.hasDrainage ?: true

                    if (!quotaManager.tryConsumeCredit(AiFeatureType.COACH_CHAT)) {
                        val offlineReply = OfflineBotanicalEngine.buildOfflineCoachReply(
                            question = cleaned,
                            plant = targetPlant,
                            potMaterial = potMat,
                            hasDrainage = hasDrain
                        )
                        _voiceCoachState.value = VoiceCoachUiState.Result(
                            spokenCommand = cleaned,
                            replyText = offlineReply,
                            tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE,
                            wasLocalLogAction = false
                        )
                        onSpeakReply(offlineReply)
                        return@launch
                    }

                    val summary = plants.take(6).joinToString("\n") { p ->
                        "${p.name} (${p.species}), ${p.potMaterial}, drainage=${p.hasDrainage}, check every ${p.computedIntervalDays}d, health=${p.healthStatus}"
                    }.ifBlank { "No plants added yet." }

                    var consumed = true
                    try {
                        val (reply, tier) = withTimeout(30_000L) {
                            doctorService.askVoiceCoachQuestion(
                                greenhouseSummary = summary,
                                spokenQuestion = cleaned,
                                byokKey = quotaManager.getByokKey()
                            )
                        }
                        consumed = false
                        _voiceCoachState.value = VoiceCoachUiState.Result(
                            spokenCommand = cleaned,
                            replyText = reply,
                            tierUsed = tier,
                            wasLocalLogAction = false
                        )
                        onSpeakReply(reply)
                    } catch (e: CancellationException) {
                        if (consumed) quotaManager.refundCredit(AiFeatureType.COACH_CHAT)
                        throw e
                    } catch (e: Exception) {
                        if (consumed) quotaManager.refundCredit(AiFeatureType.COACH_CHAT)
                        Log.w(TAG, "Voice coach cloud fallback to offline reflex", e)
                        val offlineReply = OfflineBotanicalEngine.buildOfflineCoachReply(
                            question = cleaned,
                            plant = targetPlant,
                            potMaterial = potMat,
                            hasDrainage = hasDrain
                        )
                        _voiceCoachState.value = VoiceCoachUiState.Result(
                            spokenCommand = cleaned,
                            replyText = offlineReply,
                            tierUsed = AiTierUsed.LOCAL_OFFLINE_ENGINE,
                            wasLocalLogAction = false
                        )
                        onSpeakReply(offlineReply)
                    }
                }
            }
        }
    }

    // --- Core Greenhouse CRUD & Check-Back Actions ---

    fun addPlant(
        name: String,
        species: String,
        roomLocation: String,
        potMaterial: PotMaterial,
        potDiameterInches: Int,
        hasDrainage: Boolean,
        soilMix: SoilMix,
        baseWaterDays: Int,
        daysSinceLastWatered: Int,
        photoUri: String?,
        notes: String
    ) {
        viewModelScope.launch {
            repository.addPlant(
                name = name,
                species = species,
                roomLocation = roomLocation,
                potMaterial = potMaterial,
                potDiameterInches = potDiameterInches,
                hasDrainage = hasDrainage,
                soilMix = soilMix,
                baseWaterDays = baseWaterDays,
                daysSinceLastWatered = daysSinceLastWatered,
                photoUri = photoUri,
                notes = notes
            )
            val totalPlants = repository.getAllPlantsSnapshot().size
            refreshHomeWidgets()
            eventTracker.updatePlantCount(totalPlants)
            eventTracker.recordEvent(
                type = AppEventType.PLANT_ADDED,
                metadata = "species=$species pot=${potMaterial.name}",
                moment = if (totalPlants >= 2) TriggerMoment.POSITIVE_MILESTONE else TriggerMoment.CARE_ACTION,
                isHighDelightMilestone = totalPlants >= 3
            )
            _snackbarMessage.tryEmit("Added $name to your offline greenhouse")
        }
    }

    fun updatePlant(
        existing: PlantEntity,
        name: String,
        species: String,
        roomLocation: String,
        potMaterial: PotMaterial,
        potDiameterInches: Int,
        hasDrainage: Boolean,
        soilMix: SoilMix,
        baseWaterDays: Int,
        photoUri: String?,
        notes: String
    ) {
        viewModelScope.launch {
            val cleanRoom = roomLocation.trim().ifBlank { "Living Room" }
            val updated = existing.copy(
                name = name.trim(),
                species = species.trim(),
                roomLocation = cleanRoom,
                potMaterial = potMaterial.name,
                potDiameterInches = potDiameterInches,
                hasDrainage = hasDrainage,
                soilMix = soilMix.name,
                baseWaterDays = baseWaterDays,
                photoUri = photoUri ?: existing.photoUri,
                notes = notes.trim()
            )
            val microclimate = repository.getRoomMicroclimate(cleanRoom)
            val breakdown = CareScheduleEngine.calculateForPlant(updated, microclimate)
            repository.updatePlant(
                updated.copy(
                    computedIntervalDays = breakdown.computedDays,
                    nextCheckAt = updated.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
                )
            )
            refreshHomeWidgets()
            _snackbarMessage.tryEmit("Updated ${updated.name} (check every ${breakdown.computedDays}d)")
        }
    }

    fun onWatered(plant: PlantEntity) {
        viewModelScope.launch {
            val wasLastDue = gardenState.value.dueTodayOrOverdue.size == 1 &&
                gardenState.value.dueTodayOrOverdue.firstOrNull()?.id == plant.id
            repository.logWatered(plant)
            NotificationHelper.cancelPlantNotification(appContext, plant.id)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = if (wasLastDue) AppEventType.QUEUE_CLEARED else AppEventType.CARE_LOGGED,
                metadata = "action=watered plant=${plant.name}",
                moment = if (wasLastDue) TriggerMoment.POSITIVE_MILESTONE else TriggerMoment.CARE_ACTION,
                isHighDelightMilestone = false
            )
            _snackbarMessage.tryEmit("Logged watering for ${plant.name}")
        }
    }

    fun onStillDamp(plant: PlantEntity) {
        viewModelScope.launch {
            val wasLastDue = gardenState.value.dueTodayOrOverdue.size == 1 &&
                gardenState.value.dueTodayOrOverdue.firstOrNull()?.id == plant.id
            repository.logStillDamp(plant)
            NotificationHelper.cancelPlantNotification(appContext, plant.id)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = if (wasLastDue) AppEventType.QUEUE_CLEARED else AppEventType.CARE_LOGGED,
                metadata = "action=still_damp plant=${plant.name}",
                moment = if (wasLastDue) TriggerMoment.POSITIVE_MILESTONE else TriggerMoment.CARE_ACTION,
                isHighDelightMilestone = false
            )
            _snackbarMessage.tryEmit("${plant.name} snoozed +3d — cadence gently lengthened")
        }
    }

    fun onDryEarly(plant: PlantEntity) {
        viewModelScope.launch {
            val wasLastDue = gardenState.value.dueTodayOrOverdue.size == 1 &&
                gardenState.value.dueTodayOrOverdue.firstOrNull()?.id == plant.id
            repository.logDryEarly(plant)
            NotificationHelper.cancelPlantNotification(appContext, plant.id)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = if (wasLastDue) AppEventType.QUEUE_CLEARED else AppEventType.CARE_LOGGED,
                metadata = "action=dry_early plant=${plant.name}",
                moment = if (wasLastDue) TriggerMoment.POSITIVE_MILESTONE else TriggerMoment.CARE_ACTION,
                isHighDelightMilestone = false
            )
            _snackbarMessage.tryEmit("${plant.name} watered — cadence tightened to prevent wilting")
        }
    }

    fun saveLightReading(plant: PlantEntity, lux: Int, zoneLabel: String) {
        viewModelScope.launch {
            repository.saveLightReading(plant, lux, zoneLabel)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = AppEventType.LIGHT_SAVED,
                metadata = "lux=$lux zone=$zoneLabel",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit("Saved $lux lx to ${plant.name} & updated cadence")
        }
    }

    fun bindNfcTagToPlant(plant: PlantEntity, tagId: String) {
        viewModelScope.launch {
            repository.bindNfcTag(plant, tagId)
            eventTracker.recordEvent(
                type = AppEventType.NFC_LINKED,
                metadata = "plant=${plant.name}",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit("Linked NFC tag $tagId to ${plant.name}")
        }
    }

    fun handleScannedNfcTag(tagId: String) {
        viewModelScope.launch {
            val matched = repository.findPlantByNfcTag(tagId)
            if (matched != null) {
                _nfcMatchedPlantId.tryEmit(matched.id)
                _snackbarMessage.tryEmit("NFC Tag matched: ${matched.name}")
            } else {
                _snackbarMessage.tryEmit("Unlinked NFC tag ($tagId). Link it to a plant in Tools.")
            }
        }
    }

    fun deletePlant(plantId: Long, plantName: String) {
        viewModelScope.launch {
            repository.deletePlant(plantId)
            PlantReminderScheduler.cancelForPlant(appContext, plantId)
            refreshHomeWidgets()
            eventTracker.recordEvent(
                type = AppEventType.PLANT_DELETED,
                metadata = "plant=$plantName",
                moment = TriggerMoment.CARE_ACTION
            )
            _snackbarMessage.tryEmit("Removed $plantName from your garden")
        }
    }

    fun deleteDiagnosis(diagnosisId: Long) {
        viewModelScope.launch {
            repository.deleteDiagnosis(diagnosisId)
        }
    }

    class Factory(
        private val appContext: Context,
        private val database: LeafCoachDatabase,
        private val repository: PlantRepository,
        private val doctorService: PlantDoctorService,
        private val quotaManager: AiQuotaManager,
        private val eventTracker: AppEventTracker
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GardenViewModel(
                appContext = appContext.applicationContext,
                database = database,
                repository = repository,
                doctorService = doctorService,
                quotaManager = quotaManager,
                eventTracker = eventTracker
            ) as T
        }
    }
}
