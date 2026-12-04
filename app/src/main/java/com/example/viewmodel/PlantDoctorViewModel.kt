package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiFeatureType
import com.example.ai.AiModelConfig
import com.example.ai.OfflineBotanicalEngine
import com.example.ai.PlantDoctorService
import com.example.ai.TriageDiagnosisResult
import com.example.ai.TriageRequest
import com.example.analytics.AppEventTracker
import com.example.analytics.AppEventType
import com.example.analytics.TriggerMoment
import com.example.data.AiQuotaManager
import com.example.data.AiQuotaSnapshot
import com.example.data.BotanicalCatalog
import com.example.data.BotanicalSpecies
import com.example.data.PlantRepository
import com.example.data.local.DiagnosisEntity
import com.example.data.local.HealthStatus
import com.example.data.local.PendingTriageDraftEntity
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.SoilMix
import com.example.data.local.SoilMoistureState
import com.example.util.ImageUtils
import com.example.widget.LeafCoachWidget
import com.example.worker.PlantReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private const val TAG = "PlantDoctorViewModel"

sealed interface TriageAiUiState {
    data object Idle : TriageAiUiState
    data object Analyzing : TriageAiUiState
    data class Success(
        val result: TriageDiagnosisResult,
        val verifiedPetSafety: BotanicalSpecies?,
        val savedDiagnosisId: Long?,
        val appliedScheduleToPlant: Boolean = false
    ) : TriageAiUiState
    data class QuotaLimitReached(
        val message: String,
        val isRateLimit: Boolean = false
    ) : TriageAiUiState
    data class Error(val message: String) : TriageAiUiState
}

data class CoachChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val isOfflineReply: Boolean = false
)

data class TriageFormState(
    val linkedPlant: PlantEntity? = null,
    val leafPhotoUri: Uri? = null,
    val potPhotoUri: Uri? = null,
    val soilState: SoilMoistureState = SoilMoistureState.SLIGHTLY_DAMP,
    val hasDrainage: Boolean = true,
    val potMaterial: PotMaterial = PotMaterial.CERAMIC,
    val soilMix: SoilMix = SoilMix.STANDARD,
    val daysSinceLastWater: Int = 6,
    val selectedSymptoms: Set<String> = emptySet(),
    val customNote: String = "",
    val activeDraftId: Long? = null
)

class PlantDoctorViewModel(
    private val appContext: Context,
    private val doctorService: PlantDoctorService,
    private val repository: PlantRepository,
    private val quotaManager: AiQuotaManager,
    private val eventTracker: AppEventTracker
) : ViewModel() {

    val quotaSnapshot: StateFlow<AiQuotaSnapshot> = quotaManager.snapshot

    private val _formState = MutableStateFlow(TriageFormState())
    val formState: StateFlow<TriageFormState> = _formState.asStateFlow()

    private val _triageState = MutableStateFlow<TriageAiUiState>(TriageAiUiState.Idle)
    val triageState: StateFlow<TriageAiUiState> = _triageState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<CoachChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<CoachChatMessage>> = _chatMessages.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    fun formattedResetCountdown(): String = quotaManager.formattedResetCountdown()

    fun selectLinkedPlant(plant: PlantEntity?) {
        val previousId = _formState.value.linkedPlant?.id
        val switchingPlant = previousId != plant?.id
        if (switchingPlant && _triageState.value !is TriageAiUiState.Analyzing) {
            _triageState.value = TriageAiUiState.Idle
            _chatMessages.value = emptyList()
            _chatError.value = null
        }
        if (plant == null) {
            _formState.update { it.copy(linkedPlant = null) }
            return
        }
        val pot = runCatching { PotMaterial.valueOf(plant.potMaterial) }.getOrDefault(PotMaterial.CERAMIC)
        val soil = runCatching { SoilMix.valueOf(plant.soilMix) }.getOrDefault(SoilMix.STANDARD)
        val daysSince = ((System.currentTimeMillis() - plant.lastWateredAt) / 86_400_000L)
            .toInt()
            .coerceIn(0, 30)
        _formState.update {
            it.copy(
                linkedPlant = plant,
                potMaterial = pot,
                soilMix = soil,
                hasDrainage = plant.hasDrainage,
                daysSinceLastWater = daysSince
            )
        }
    }

    fun setLeafPhoto(uri: Uri?) = _formState.update { it.copy(leafPhotoUri = uri) }
    fun setPotPhoto(uri: Uri?) = _formState.update { it.copy(potPhotoUri = uri) }
    fun setSoilState(state: SoilMoistureState) = _formState.update { it.copy(soilState = state) }
    fun setHasDrainage(hasDrainage: Boolean) = _formState.update { it.copy(hasDrainage = hasDrainage) }
    fun setPotMaterial(material: PotMaterial) = _formState.update { it.copy(potMaterial = material) }
    fun setSoilMix(mix: SoilMix) = _formState.update { it.copy(soilMix = mix) }
    fun setDaysSinceWater(days: Int) = _formState.update { it.copy(daysSinceLastWater = days.coerceIn(0, 30)) }
    fun setCustomNote(note: String) = _formState.update { it.copy(customNote = note) }

    fun toggleSymptom(symptom: String) {
        _formState.update { state ->
            val updated = state.selectedSymptoms.toMutableSet()
            if (!updated.add(symptom)) updated.remove(symptom)
            state.copy(selectedSymptoms = updated)
        }
    }

    fun resetTriage() {
        _formState.value = TriageFormState()
        _triageState.value = TriageAiUiState.Idle
        _chatMessages.value = emptyList()
        _chatError.value = null
    }

    fun loadDraftIntoForm(draft: PendingTriageDraftEntity, allPlants: List<PlantEntity>) {
        val linked = draft.plantId?.let { id -> allPlants.firstOrNull { it.id == id } }
        val soil = runCatching { SoilMoistureState.valueOf(draft.soilState) }
            .getOrDefault(SoilMoistureState.SLIGHTLY_DAMP)
        val pot = runCatching { PotMaterial.valueOf(draft.potMaterial) }
            .getOrDefault(PotMaterial.CERAMIC)
        val mix = runCatching { SoilMix.valueOf(draft.soilMix) }
            .getOrDefault(SoilMix.STANDARD)
        val symptoms = draft.symptomsCsv
            .split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        _formState.value = TriageFormState(
            linkedPlant = linked,
            leafPhotoUri = Uri.parse(draft.leafPhotoUri),
            potPhotoUri = draft.potPhotoUri?.let { Uri.parse(it) },
            soilState = soil,
            hasDrainage = draft.hasDrainage,
            potMaterial = pot,
            soilMix = mix,
            daysSinceLastWater = draft.daysSinceLastWater,
            selectedSymptoms = symptoms,
            customNote = draft.customNote,
            activeDraftId = draft.id
        )
        _triageState.value = TriageAiUiState.Idle
        _chatMessages.value = emptyList()
        _chatError.value = null
    }

    fun queueCurrentDraft(context: Context, onQueued: (String) -> Unit) {
        val currentForm = _formState.value
        val leafUri = currentForm.leafPhotoUri
        if (leafUri == null) {
            onQueued("Add a leaf photo first before queuing for later.")
            return
        }
        viewModelScope.launch {
            val savedLeaf = ImageUtils.copyToAppStorage(context, leafUri) ?: leafUri.toString()
            val savedPot = currentForm.potPhotoUri?.let {
                ImageUtils.copyToAppStorage(context, it) ?: it.toString()
            }
            repository.savePendingDraft(
                PendingTriageDraftEntity(
                    plantId = currentForm.linkedPlant?.id,
                    plantName = currentForm.linkedPlant?.name ?: "Queued Leaf Scan",
                    leafPhotoUri = savedLeaf,
                    potPhotoUri = savedPot,
                    soilState = currentForm.soilState.name,
                    hasDrainage = currentForm.hasDrainage,
                    potMaterial = currentForm.potMaterial.name,
                    soilMix = currentForm.soilMix.name,
                    daysSinceLastWater = currentForm.daysSinceLastWater,
                    symptomsCsv = currentForm.selectedSymptoms.joinToString("|"),
                    customNote = currentForm.customNote
                )
            )
            onQueued("Photo & soil context saved locally! Run it with 1 tap once quota resets.")
        }
    }

    /**
     * Tier 3 Zero-Cost Local Rule Triage: works 100% offline with 0 cloud tokens.
     */
    fun runOfflineRuleTriage(context: Context) {
        val currentForm = _formState.value
        viewModelScope.launch {
            _triageState.value = TriageAiUiState.Analyzing
            _chatMessages.value = emptyList()
            _chatError.value = null

            val savedLocalPhoto = currentForm.leafPhotoUri?.let {
                ImageUtils.copyToAppStorage(context, it)
            }
            val result = OfflineBotanicalEngine.diagnoseFromContext(
                knownSpecies = currentForm.linkedPlant?.species,
                soilState = currentForm.soilState,
                hasDrainage = currentForm.hasDrainage,
                potMaterial = currentForm.potMaterial,
                soilMix = currentForm.soilMix,
                daysSinceLastWater = currentForm.daysSinceLastWater,
                symptoms = currentForm.selectedSymptoms
            )
            val petMatch = currentForm.linkedPlant?.species?.let { BotanicalCatalog.lookupByQuery(it) }
                ?: BotanicalCatalog.lookupByQuery(result.suspectedSpecies)

            val savedId = repository.saveDiagnosis(
                DiagnosisEntity(
                    plantId = currentForm.linkedPlant?.id,
                    plantName = currentForm.linkedPlant?.name ?: result.suspectedSpecies,
                    suspectedSpecies = result.suspectedSpecies,
                    primaryIssue = result.primaryIssue,
                    category = result.category,
                    confidence = result.confidence,
                    severity = result.severity,
                    whyItHappened = result.whyItHappened,
                    immediateStepsSerialized = result.immediateSteps.joinToString("\n"),
                    preventionTip = result.preventionTip,
                    recommendedIntervalDays = result.recommendedCheckIntervalDays,
                    soilState = currentForm.soilState.label,
                    drainageState = if (currentForm.hasDrainage) "With Drainage" else "No Drainage",
                    photoUri = savedLocalPhoto
                )
            )

            _triageState.value = TriageAiUiState.Success(
                result = result,
                verifiedPetSafety = petMatch,
                savedDiagnosisId = savedId,
                appliedScheduleToPlant = false
            )
            eventTracker.recordEvent(
                type = AppEventType.TRIAGE_COMPLETED,
                metadata = "tier=LOCAL_OFFLINE category=${result.category}",
                moment = TriggerMoment.POSITIVE_MILESTONE,
                isHighDelightMilestone = !result.isSafetyBlocked
            )
        }
    }

    fun runDiagnosis(context: Context, forceEcoLite: Boolean = false) {
        val currentForm = _formState.value
        val leafUri = currentForm.leafPhotoUri
        if (leafUri == null) {
            _triageState.value = TriageAiUiState.Error("Please add at least one photo of the leaf you want diagnosed.")
            return
        }

        viewModelScope.launch {
            _triageState.value = TriageAiUiState.Analyzing
            _chatMessages.value = emptyList()
            _chatError.value = null

            val snap = quotaManager.refreshIfNewDay()
            val useEcoLite = forceEcoLite || snap.shouldPreferEcoLite
            val maxPx = if (useEcoLite) {
                AiModelConfig.ECO_LITE_IMAGE_MAX_PX
            } else {
                AiModelConfig.STANDARD_IMAGE_MAX_PX
            }

            var creditConsumed = false
            try {
                val leafBitmap = ImageUtils.decodeScaledBitmap(context, leafUri, maxDimension = maxPx)
                    ?: throw IllegalStateException("Could not read the selected leaf photo. Please try another photo.")
                val potBitmap = currentForm.potPhotoUri?.let {
                    ImageUtils.decodeScaledBitmap(context, it, maxDimension = maxPx)
                }

                val request = TriageRequest(
                    leafBitmap = leafBitmap,
                    potBitmap = potBitmap,
                    linkedPlantName = currentForm.linkedPlant?.name,
                    knownSpecies = currentForm.linkedPlant?.species,
                    soilState = currentForm.soilState,
                    hasDrainage = currentForm.hasDrainage,
                    potMaterial = currentForm.potMaterial,
                    soilMix = currentForm.soilMix,
                    daysSinceLastWater = currentForm.daysSinceLastWater,
                    recentChanges = currentForm.selectedSymptoms.toList(),
                    userNote = currentForm.customNote
                )

                val fingerprint = doctorService.buildTriageFingerprint(request)
                val cached = doctorService.getCachedTriageIfFresh(fingerprint)

                if (cached == null) {
                    val allowed = quotaManager.tryConsumeCredit(AiFeatureType.VISION_TRIAGE)
                    if (!allowed) {
                        leafBitmap.recycle()
                        potBitmap?.recycle()
                        _triageState.value = TriageAiUiState.QuotaLimitReached(
                            message = "You've used all daily cloud Vision scans. Your quota resets in ${quotaManager.formattedResetCountdown()} — or unlock grace scans, run instant Offline Rule Triage, or queue this photo below.",
                            isRateLimit = false
                        )
                        eventTracker.recordEvent(
                            type = AppEventType.AI_FRUSTRATION,
                            metadata = "feature=vision_triage reason=quota_exhausted",
                            moment = TriggerMoment.CARE_ACTION
                        )
                        return@launch
                    }
                    creditConsumed = true
                }

                val savedLocalPhoto = ImageUtils.copyToAppStorage(context, leafUri)

                val result = try {
                    cached ?: withTimeout(60_000L) {
                        doctorService.runTriage(
                            request = request,
                            preferEcoLite = useEcoLite,
                            byokKey = quotaManager.getByokKey(),
                            onAutoCascade = { quotaManager.recordFallbackCascade() }
                        )
                    }
                } finally {
                    leafBitmap.recycle()
                    potBitmap?.recycle()
                }
                creditConsumed = false

                currentForm.activeDraftId?.let { draftId ->
                    repository.deletePendingDraft(draftId)
                    _formState.update { it.copy(activeDraftId = null) }
                }

                val petMatch = BotanicalCatalog.lookupByQuery(result.suspectedSpecies)
                    ?: currentForm.linkedPlant?.species?.let { BotanicalCatalog.lookupByQuery(it) }

                val entity = DiagnosisEntity(
                    plantId = currentForm.linkedPlant?.id,
                    plantName = currentForm.linkedPlant?.name ?: result.suspectedSpecies,
                    suspectedSpecies = result.suspectedSpecies,
                    primaryIssue = result.primaryIssue,
                    category = result.category,
                    confidence = result.confidence,
                    severity = result.severity,
                    whyItHappened = result.whyItHappened,
                    immediateStepsSerialized = result.immediateSteps.joinToString("\n"),
                    preventionTip = result.preventionTip,
                    recommendedIntervalDays = result.recommendedCheckIntervalDays,
                    soilState = currentForm.soilState.label,
                    drainageState = if (currentForm.hasDrainage) "With Drainage" else "No Drainage",
                    photoUri = savedLocalPhoto
                )
                val savedId = repository.saveDiagnosis(entity)

                _triageState.value = TriageAiUiState.Success(
                    result = result,
                    verifiedPetSafety = petMatch,
                    savedDiagnosisId = savedId,
                    appliedScheduleToPlant = false
                )
                eventTracker.recordEvent(
                    type = AppEventType.TRIAGE_COMPLETED,
                    metadata = "tier=${result.tierUsed.name} category=${result.category}",
                    moment = TriggerMoment.POSITIVE_MILESTONE,
                    isHighDelightMilestone = !result.isSafetyBlocked
                )
            } catch (e: TimeoutCancellationException) {
                if (creditConsumed) quotaManager.refundCredit(AiFeatureType.VISION_TRIAGE)
                Log.e(TAG, "Plant triage timed out", e)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=vision_triage reason=timeout",
                    moment = TriggerMoment.CARE_ACTION
                )
                _triageState.value = TriageAiUiState.Error(
                    "Diagnosis timed out after 60 seconds (credit refunded). Check your connection or try Eco Lite / Offline Triage."
                )
            } catch (e: CancellationException) {
                if (creditConsumed) quotaManager.refundCredit(AiFeatureType.VISION_TRIAGE)
                throw e
            } catch (e: Exception) {
                if (creditConsumed) quotaManager.refundCredit(AiFeatureType.VISION_TRIAGE)
                Log.e(TAG, "Plant triage failed", e)
                eventTracker.recordEvent(
                    type = AppEventType.AI_FRUSTRATION,
                    metadata = "feature=vision_triage reason=${e.javaClass.simpleName}",
                    moment = TriggerMoment.CARE_ACTION
                )
                if (AiModelConfig.isRateLimitOrQuotaError(e)) {
                    _triageState.value = TriageAiUiState.QuotaLimitReached(
                        message = "Cloud AI is temporarily busy (rate limit hit — your scan credit was refunded). Try Eco Lite AI, run Offline Rule Triage, or queue this photo for later.",
                        isRateLimit = true
                    )
                } else {
                    _triageState.value = TriageAiUiState.Error(
                        (e.localizedMessage ?: "AI diagnosis failed.") + " (Scan credit refunded.)"
                    )
                }
            }
        }
    }

    fun applyRecommendedScheduleToLinkedPlant() {
        val currentSuccess = _triageState.value as? TriageAiUiState.Success ?: return
        val plant = _formState.value.linkedPlant ?: return
        viewModelScope.launch {
            val status = when (currentSuccess.result.severity.uppercase()) {
                "HIGH" -> HealthStatus.NEEDS_CARE
                "MODERATE" -> HealthStatus.WATCH
                else -> if (currentSuccess.result.category.equals("HEALTHY", ignoreCase = true)) {
                    HealthStatus.THRIVING
                } else {
                    HealthStatus.WATCH
                }
            }
            val updated = repository.updatePlantHealthAndInterval(
                plant = plant,
                healthStatus = status,
                recommendedBaseDays = currentSuccess.result.recommendedCheckIntervalDays
            )
            _formState.update { it.copy(linkedPlant = updated) }
            PlantReminderScheduler.scheduleForPlant(appContext, updated)
            LeafCoachWidget.refreshAll(appContext)
            _triageState.value = currentSuccess.copy(appliedScheduleToPlant = true)
        }
    }

    fun sendCoachQuestion(question: String) {
        val trimmed = question.trim()
        if (trimmed.isEmpty() || _isChatStreaming.value) return

        val form = _formState.value
        val diagnosisSummary = (_triageState.value as? TriageAiUiState.Success)?.result?.let {
            "Recent diagnosis: ${it.primaryIssue} (${it.category}, ${it.confidence} confidence). Species: ${it.suspectedSpecies}. Reasoning: ${it.whyItHappened}"
        } ?: "General houseplant care question."

        val contextBlock = buildString {
            appendLine(diagnosisSummary)
            appendLine("Pot: ${form.potMaterial.label}, Drainage: ${if (form.hasDrainage) "Yes" else "No"}, Soil: ${form.soilMix.label}, Soil right now: ${form.soilState.label}")
        }

        val priorPairs = _chatMessages.value.map { (if (it.isUser) "User" else "Coach") to it.text }
        val userMsg = CoachChatMessage(isUser = true, text = trimmed)

        // If daily chat quota is exhausted, serve immediate zero-cost offline Care Coach reflex!
        if (!quotaManager.tryConsumeCredit(AiFeatureType.COACH_CHAT)) {
            val offlineText = OfflineBotanicalEngine.buildOfflineCoachReply(
                question = trimmed,
                plant = form.linkedPlant,
                potMaterial = form.potMaterial,
                hasDrainage = form.hasDrainage
            )
            _chatMessages.update {
                it + userMsg + CoachChatMessage(
                    isUser = false,
                    text = offlineText,
                    isStreaming = false,
                    isOfflineReply = true
                )
            }
            _chatError.value = null
            return
        }

        val botPlaceholder = CoachChatMessage(isUser = false, text = "", isStreaming = true)
        _chatMessages.update { it + userMsg + botPlaceholder }
        _chatError.value = null
        _isChatStreaming.value = true

        viewModelScope.launch {
            val accumulated = StringBuilder()
            var creditConsumed = true
            try {
                val snap = quotaManager.refreshIfNewDay()
                withTimeout(60_000L) {
                    doctorService.streamCareCoachReply(
                        plantContext = contextBlock,
                        historyPairs = priorPairs,
                        userQuestion = trimmed,
                        preferEcoLite = snap.shouldPreferEcoLite || snap.chatUsageFraction >= 0.70f,
                        byokKey = quotaManager.getByokKey()
                    ).collect { chunk ->
                        accumulated.append(chunk)
                        _chatMessages.update { list ->
                            list.map { msg ->
                                if (msg.id == botPlaceholder.id) {
                                    msg.copy(text = accumulated.toString(), isStreaming = true)
                                } else msg
                            }
                        }
                    }
                }
                creditConsumed = false
                val finalText = accumulated.toString().trim()
                if (finalText.isEmpty()) {
                    quotaManager.refundCredit(AiFeatureType.COACH_CHAT)
                    val fallback = OfflineBotanicalEngine.buildOfflineCoachReply(
                        question = trimmed,
                        plant = form.linkedPlant,
                        potMaterial = form.potMaterial,
                        hasDrainage = form.hasDrainage
                    )
                    _chatMessages.update { list ->
                        list.map { msg ->
                            if (msg.id == botPlaceholder.id) {
                                msg.copy(text = fallback, isStreaming = false, isOfflineReply = true)
                            } else msg
                        }
                    }
                } else {
                    _chatMessages.update { list ->
                        list.map { msg ->
                            if (msg.id == botPlaceholder.id) {
                                msg.copy(text = finalText, isStreaming = false)
                            } else msg
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (creditConsumed) quotaManager.refundCredit(AiFeatureType.COACH_CHAT)
                throw e
            } catch (e: Exception) {
                if (creditConsumed) quotaManager.refundCredit(AiFeatureType.COACH_CHAT)
                Log.w(TAG, "Care Coach cloud error; falling back to offline reflex", e)
                val fallback = OfflineBotanicalEngine.buildOfflineCoachReply(
                    question = trimmed,
                    plant = form.linkedPlant,
                    potMaterial = form.potMaterial,
                    hasDrainage = form.hasDrainage
                )
                _chatMessages.update { list ->
                    list.map { msg ->
                        if (msg.id == botPlaceholder.id) {
                            msg.copy(text = fallback, isStreaming = false, isOfflineReply = true)
                        } else msg
                    }
                }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    class Factory(
        private val appContext: Context,
        private val doctorService: PlantDoctorService,
        private val repository: PlantRepository,
        private val quotaManager: AiQuotaManager,
        private val eventTracker: AppEventTracker
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PlantDoctorViewModel(
                appContext = appContext.applicationContext,
                doctorService = doctorService,
                repository = repository,
                quotaManager = quotaManager,
                eventTracker = eventTracker
            ) as T
        }
    }
}
