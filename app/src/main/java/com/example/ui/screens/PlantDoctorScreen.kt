package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.analytics.PromptDecisionEngine
import com.example.analytics.PromptUserState
import com.example.data.local.DiagnosisEntity
import com.example.data.local.PendingTriageDraftEntity
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.SoilMix
import com.example.data.local.SoilMoistureState
import com.example.ui.components.AiTierBadgeChip
import com.example.ui.components.BotanicalSectionHeader
import com.example.ui.components.PetSafetyCard
import com.example.ui.components.PostOperationSupportCard
import com.example.ui.components.QueuedDraftsCard
import com.example.ui.components.SmartQuotaRecoveryCard
import com.example.ui.components.SoftQuotaNudgeBanner
import com.example.ui.components.VoiceEqualizerBars
import com.example.ui.components.categoryDisplayColor
import com.example.ui.theme.StatusThriving
import com.example.util.ImageUtils
import com.example.util.VoiceAssistantHelper
import com.example.viewmodel.CoachChatMessage
import com.example.viewmodel.PlantDoctorViewModel
import com.example.viewmodel.TriageAiUiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SYMPTOM_CHIP_RES = listOf(
    R.string.symptom_1,
    R.string.symptom_2,
    R.string.symptom_3,
    R.string.symptom_4,
    R.string.symptom_5,
    R.string.symptom_6,
    R.string.symptom_7
)

private val COACH_QUICK_PROMPT_RES = listOf(
    R.string.coach_prompt_1,
    R.string.coach_prompt_2,
    R.string.coach_prompt_3
)

private val ANALYZING_PHASE_RES = listOf(
    R.string.scan_phase_1,
    R.string.scan_phase_2,
    R.string.scan_phase_3,
    R.string.scan_phase_4
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlantDoctorScreen(
    plants: List<PlantEntity>,
    pastDiagnoses: List<DiagnosisEntity>,
    pendingDrafts: List<PendingTriageDraftEntity>,
    doctorViewModel: PlantDoctorViewModel,
    promptUserState: PromptUserState,
    onOpenDonation: () -> Unit = {},
    onDismissDonationBanner: () -> Unit = {},
    onDeleteDiagnosis: (Long) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onClaimGraceCredits: () -> Unit,
    onEnableEcoLite: () -> Unit,
    onOpenQuotaSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val form by doctorViewModel.formState.collectAsStateWithLifecycle()
    val triageState by doctorViewModel.triageState.collectAsStateWithLifecycle()
    val quota by doctorViewModel.quotaSnapshot.collectAsStateWithLifecycle()
    val chatMessages by doctorViewModel.chatMessages.collectAsStateWithLifecycle()
    val chatError by doctorViewModel.chatError.collectAsStateWithLifecycle()
    val isChatStreaming by doctorViewModel.isChatStreaming.collectAsStateWithLifecycle()

    val voiceHelper = remember(context) { VoiceAssistantHelper(context) }
    DisposableEffect(voiceHelper) {
        onDispose { voiceHelper.release() }
    }
    val isListeningCoach by voiceHelper.isListening.collectAsStateWithLifecycle()
    val isSpeakingCoach by voiceHelper.isSpeaking.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    var pendingCameraTarget by remember { mutableStateOf("leaf") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraPermissionDeniedMsg by remember { mutableStateOf(false) }
    var coachQuestionInput by remember { mutableStateOf("") }

    val coachAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceHelper.startListening { spoken ->
                coachQuestionInput = spoken
                doctorViewModel.sendCoachQuestion(spoken)
            }
        } else {
            onShowMessage(context.getString(R.string.doctor_mic_denied))
        }
    }

    // Smooth auto-scroll to result/analyzing/quota card after LazyColumn composes the new status item
    LaunchedEffect(triageState, quota.isVisionSoftNudge, pendingDrafts.size, plants.size) {
        if (triageState !is TriageAiUiState.Idle) {
            delay(80)
            var targetIndex = 4 // 0:Hero, 1:Stepper, 2:Photos, 3:Context -> 4:StatusCard
            if (quota.isVisionSoftNudge) targetIndex++
            if (pendingDrafts.isNotEmpty()) targetIndex++
            if (plants.isNotEmpty()) targetIndex++
            runCatching { listState.animateScrollToItem(targetIndex) }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            if (pendingCameraTarget == "leaf") doctorViewModel.setLeafPhoto(uri)
            else doctorViewModel.setPotPhoto(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDeniedMsg = false
            val uri = ImageUtils.createCameraPhotoUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionDeniedMsg = true
        }
    }

    val leafPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) doctorViewModel.setLeafPhoto(uri)
    }

    val potPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) doctorViewModel.setPotPhoto(uri)
    }

    fun launchCameraFor(target: String) {
        pendingCameraTarget = target
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            cameraPermissionDeniedMsg = false
            val uri = ImageUtils.createCameraPhotoUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Triage Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 156.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_triage_banner_1796210896512),
                        contentDescription = "Botanical loupe inspecting a leaf",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                    0.60f to MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                            .fillMaxWidth(0.74f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.doctor_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.doctor_clinic_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.doctor_clinic_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 3-Step Visual Triage Progress Stepper
        item {
            val hasExtraContext = form.leafPhotoUri != null && (
                form.selectedSymptoms.isNotEmpty() ||
                    form.customNote.isNotBlank() ||
                    form.potPhotoUri != null ||
                    form.linkedPlant != null
                )
            TriageProgressStepper(
                photoReady = form.leafPhotoUri != null,
                contextReady = hasExtraContext,
                diagnosisDone = triageState is TriageAiUiState.Success
            )
        }

        // Stage 1 Soft Quota Nudge Banner (visible at >= 80% daily quota usage)
        if (quota.isVisionSoftNudge) {
            item {
                SoftQuotaNudgeBanner(
                    quota = quota,
                    resetCountdown = doctorViewModel.formattedResetCountdown(),
                    onEnableEcoLite = onEnableEcoLite
                )
            }
        }

        // Queued Offline Drafts (saved when user hit daily quota or was offline)
        if (pendingDrafts.isNotEmpty()) {
            item {
                QueuedDraftsCard(
                    drafts = pendingDrafts,
                    onLoadDraft = { draft ->
                        doctorViewModel.loadDraftIntoForm(draft, plants)
                        onShowMessage(context.getString(R.string.doctor_draft_loaded, draft.plantName))
                    },
                    onDeleteDraft = onDeleteDraft
                )
            }
        }

        // Optional: Link to existing plant in greenhouse
        if (plants.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.doctor_link_prompt),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = form.linkedPlant == null,
                            onClick = { doctorViewModel.selectLinkedPlant(null) },
                            label = { Text(stringResource(R.string.doctor_standalone)) },
                            modifier = Modifier.testTag("triage_standalone_chip")
                        )
                        plants.forEach { plant ->
                            FilterChip(
                                selected = form.linkedPlant?.id == plant.id,
                                onClick = { doctorViewModel.selectLinkedPlant(plant) },
                                label = { Text(plant.name) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Eco,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("triage_link_plant_${plant.id}")
                            )
                        }
                    }
                    AnimatedVisibility(visible = form.linkedPlant != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.doctor_prefilled, form.linkedPlant?.name.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        // STEP 1: Leaf & Pot Photos
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.triage_step_photos),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AnimatedVisibility(visible = cameraPermissionDeniedMsg) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.recovery_cam_denied),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PhotoCaptureSlot(
                            title = stringResource(R.string.photo_leaf_title),
                            subtitle = stringResource(R.string.photo_leaf_sub),
                            photoUri = form.leafPhotoUri,
                            onCamera = { launchCameraFor("leaf") },
                            onGallery = {
                                leafPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClear = { doctorViewModel.setLeafPhoto(null) },
                            testTagPrefix = "leaf_photo",
                            modifier = Modifier.weight(1f)
                        )
                        PhotoCaptureSlot(
                            title = stringResource(R.string.photo_pot_title),
                            subtitle = stringResource(R.string.photo_pot_sub),
                            photoUri = form.potPhotoUri,
                            onCamera = { launchCameraFor("pot") },
                            onGallery = {
                                potPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClear = { doctorViewModel.setPotPhoto(null) },
                            testTagPrefix = "pot_photo",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // STEP 2: 15-Second Context Triage
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.triage_step_context),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(stringResource(R.string.doctor_soil_q), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SoilMoistureState.entries.forEach { state ->
                            val isSelected = form.soilState == state
                            val chipBg by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                else MaterialTheme.colorScheme.surface,
                                animationSpec = tween(200),
                                label = "soil_chip_bg"
                            )
                            val chipBorder by animateColorAsState(
                                targetValue = if (isSelected) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.outlineVariant,
                                animationSpec = tween(200),
                                label = "soil_chip_border"
                            )
                            Surface(
                                onClick = { doctorViewModel.setSoilState(state) },
                                shape = RoundedCornerShape(12.dp),
                                color = chipBg,
                                border = BorderStroke(1.dp, chipBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("soil_chip_${state.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = state.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.doctor_drainage_q), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = form.hasDrainage,
                                onClick = { doctorViewModel.setHasDrainage(true) },
                                label = { Text(stringResource(R.string.action_yes)) },
                                modifier = Modifier.testTag("drainage_yes_chip")
                            )
                            FilterChip(
                                selected = !form.hasDrainage,
                                onClick = { doctorViewModel.setHasDrainage(false) },
                                label = { Text(stringResource(R.string.action_no)) },
                                modifier = Modifier.testTag("drainage_no_chip")
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.label_last_watered), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (form.daysSinceLastWater == 0) {
                                    stringResource(R.string.value_today)
                                } else {
                                    stringResource(R.string.value_days_ago, form.daysSinceLastWater)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = form.daysSinceLastWater.toFloat(),
                            onValueChange = { doctorViewModel.setDaysSinceWater(it.roundToInt()) },
                            valueRange = 0f..30f,
                            modifier = Modifier.testTag("days_since_water_slider")
                        )
                    }

                    Text(stringResource(R.string.label_pot_material), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PotMaterial.entries.forEach { mat ->
                            FilterChip(
                                selected = form.potMaterial == mat,
                                onClick = { doctorViewModel.setPotMaterial(mat) },
                                label = { Text(mat.label) }
                            )
                        }
                    }

                    Text(stringResource(R.string.label_soil_mix), style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SoilMix.entries.forEach { mix ->
                            FilterChip(
                                selected = form.soilMix == mix,
                                onClick = { doctorViewModel.setSoilMix(mix) },
                                label = { Text(mix.label) }
                            )
                        }
                    }

                    Text(stringResource(R.string.doctor_clues_q), style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SYMPTOM_CHIP_RES.forEach { resId ->
                            val symptom = stringResource(resId)
                            FilterChip(
                                selected = symptom in form.selectedSymptoms,
                                onClick = { doctorViewModel.toggleSymptom(symptom) },
                                label = { Text(symptom, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = form.customNote,
                        onValueChange = { doctorViewModel.setCustomNote(it) },
                        label = { Text(stringResource(R.string.doctor_note_label)) },
                        placeholder = { Text(stringResource(R.string.doctor_note_hint)) },
                        singleLine = false,
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("triage_note_input")
                    )

                    Button(
                        onClick = { doctorViewModel.runDiagnosis(context) },
                        enabled = form.leafPhotoUri != null && triageState !is TriageAiUiState.Analyzing,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("run_triage_button")
                    ) {
                        if (triageState is TriageAiUiState.Analyzing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.btn_analyzing))
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            val modeTag = when {
                                quota.isUsingByok -> stringResource(R.string.btn_run_triage_byok)
                                quota.shouldPreferEcoLite -> stringResource(R.string.btn_run_triage_eco, quota.visionRemaining)
                                else -> stringResource(R.string.btn_run_triage_count, quota.visionRemaining, quota.totalVisionAllowance)
                            }
                            Text(modeTag, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    OutlinedButton(
                        onClick = { doctorViewModel.runOfflineRuleTriage(context) },
                        enabled = triageState !is TriageAiUiState.Analyzing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("instant_offline_triage_button")
                    ) {
                        Icon(Icons.Filled.OfflineBolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.btn_offline_triage))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.doctor_safety_disclaimer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // STEP 3: Animated Botanical Scanning Card, Diagnosis Result, or Error
        when (val state = triageState) {
            is TriageAiUiState.Analyzing -> {
                item(key = "triage_status_card") {
                    BotanicalScanningCard()
                }
            }

            is TriageAiUiState.QuotaLimitReached -> {
                item(key = "triage_status_card") {
                    SmartQuotaRecoveryCard(
                        quota = quota,
                        resetCountdown = doctorViewModel.formattedResetCountdown(),
                        message = state.message,
                        isRateLimit = state.isRateLimit,
                        hasLeafPhoto = form.leafPhotoUri != null,
                        onClaimGrace = {
                            onClaimGraceCredits()
                            doctorViewModel.runDiagnosis(context, forceEcoLite = true)
                        },
                        onRetryEcoLite = {
                            doctorViewModel.runDiagnosis(context, forceEcoLite = true)
                        },
                        onRunOfflineTriage = {
                            doctorViewModel.runOfflineRuleTriage(context)
                        },
                        onQueueDraft = {
                            doctorViewModel.queueCurrentDraft(context, onShowMessage)
                        },
                        onOpenQuotaSettings = onOpenQuotaSettings
                    )
                }
            }

            is TriageAiUiState.Error -> {
                item(key = "triage_status_card") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("triage_error_card")
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.doctor_error_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { doctorViewModel.runDiagnosis(context, forceEcoLite = true) },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("triage_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.btn_retry_eco))
                                }
                                OutlinedButton(
                                    onClick = { doctorViewModel.runOfflineRuleTriage(context) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(stringResource(R.string.btn_offline_short))
                                }
                            }
                        }
                    }
                }
            }

            is TriageAiUiState.Success -> {
                item(key = "triage_status_card") {
                    val res = state.result
                    val catColor = categoryDisplayColor(res.category)
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.5.dp, catColor.copy(alpha = 0.45f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth().testTag("triage_result_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = catColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Text(
                                        text = "${res.category.replace('_', ' ')} · ${res.confidence.uppercase()} CONFIDENCE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = catColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = { doctorViewModel.resetTriage() }) {
                                    Text(stringResource(R.string.btn_new_scan))
                                }
                            }

                            AiTierBadgeChip(tier = res.tierUsed)

                            Text(
                                text = res.primaryIssue,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.label_suspected_species, res.suspectedSpecies),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = res.whyItHappened,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            if (!res.isSafetyBlocked) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = stringResource(R.string.plan_7day_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                res.immediateSteps.forEachIndexed { idx, step ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = step,
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = stringResource(R.string.plan_prevention),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = res.preventionTip,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }

                                PetSafetyCard(
                                    species = state.verifiedPetSafety,
                                    suspectedName = res.suspectedSpecies
                                )

                                if (form.linkedPlant != null) {
                                    Button(
                                        onClick = { doctorViewModel.applyRecommendedScheduleToLinkedPlant() },
                                        enabled = !state.appliedScheduleToPlant,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("apply_schedule_button")
                                    ) {
                                        if (state.appliedScheduleToPlant) {
                                            Icon(Icons.Filled.Check, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text(stringResource(R.string.btn_updated_cadence))
                                        } else {
                                            Text(stringResource(R.string.btn_update_cadence, res.recommendedCheckIntervalDays))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (PromptDecisionEngine.shouldShowPostOpSupportCard(
                        state = promptUserState,
                        isSafetyBlocked = state.result.isSafetyBlocked
                    )
                ) {
                    item(key = "post_op_support_card") {
                        PostOperationSupportCard(
                            onOpenDonationDialog = onOpenDonation,
                            onDismiss = onDismissDonationBanner
                        )
                    }
                }

                item {
                    CareCoachChatCard(
                        messages = chatMessages,
                        chatError = chatError,
                        isStreaming = isChatStreaming,
                        isListening = isListeningCoach,
                        isSpeaking = isSpeakingCoach,
                        questionInput = coachQuestionInput,
                        onQuestionChange = { coachQuestionInput = it },
                        onSend = { prompt ->
                            doctorViewModel.sendCoachQuestion(prompt)
                            coachQuestionInput = ""
                        },
                        onToggleMic = {
                            if (isListeningCoach) {
                                voiceHelper.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceHelper.startListening { spoken ->
                                        coachQuestionInput = spoken
                                        doctorViewModel.sendCoachQuestion(spoken)
                                    }
                                } else {
                                    coachAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        onSpeakMessage = { text ->
                            if (isSpeakingCoach) voiceHelper.stopSpeaking()
                            else voiceHelper.speak(text)
                        }
                    )
                }
            }

            else -> Unit
        }

        // Past Saved Diagnoses
        if (pastDiagnoses.isNotEmpty()) {
            item {
                BotanicalSectionHeader(
                    title = stringResource(R.string.doctor_history_title),
                    subtitle = stringResource(R.string.doctor_history_sub)
                )
            }
            items(pastDiagnoses, key = { it.id }) { item ->
                PastDiagnosisCard(
                    diagnosis = item,
                    onDelete = { onDeleteDiagnosis(item.id) },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun TriageProgressStepper(
    photoReady: Boolean,
    contextReady: Boolean,
    diagnosisDone: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepPill(number = "1", label = stringResource(R.string.step_photos), done = photoReady, active = !photoReady, modifier = Modifier.weight(1f))
        StepPill(number = "2", label = stringResource(R.string.step_context), done = diagnosisDone || contextReady, active = photoReady && !contextReady && !diagnosisDone, modifier = Modifier.weight(1f))
        StepPill(number = "3", label = stringResource(R.string.step_plan), done = diagnosisDone, active = photoReady && !diagnosisDone && contextReady, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun StepPill(
    number: String,
    label: String,
    done: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val targetBg = when {
        done -> StatusThriving.copy(alpha = 0.14f)
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val targetFg = when {
        done -> StatusThriving
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg by animateColorAsState(targetValue = targetBg, animationSpec = tween(260), label = "step_pill_bg")
    val fg by animateColorAsState(targetValue = targetFg, animationSpec = tween(260), label = "step_pill_fg")
    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = fg.copy(alpha = 0.18f),
                modifier = Modifier.size(20.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (done) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(13.dp)
                        )
                    } else {
                        Text(number, style = MaterialTheme.typography.labelSmall, color = fg)
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}

@Composable
private fun BotanicalScanningCard() {
    val transition = rememberInfiniteTransition(label = "triage_scan")
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_ring"
    )
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_dots"
    )
    var phaseIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2100)
            phaseIndex = (phaseIndex + 1) % ANALYZING_PHASE_RES.size
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("triage_analyzing_card")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(92.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.35f
                    val r = baseR * pulse
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.14f),
                        radius = r * 1.25f
                    )
                    drawCircle(
                        color = tertiaryColor.copy(alpha = 0.45f),
                        radius = r,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    val orbitR = baseR * 1.18f
                    for (i in 0 until 3) {
                        val a = orbitAngle + i * (2.0 * Math.PI / 3.0)
                        val ox = cx + cos(a).toFloat() * orbitR
                        val oy = cy + sin(a).toFloat() * orbitR
                        drawCircle(
                            color = if (i == 0) primaryColor else tertiaryColor,
                            radius = (if (i == 0) 3.8.dp else 2.8.dp).toPx(),
                            center = Offset(ox, oy)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.Eco,
                    contentDescription = stringResource(R.string.scanning_title),
                    tint = primaryColor,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = stringResource(R.string.scanning_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            AnimatedContent(
                targetState = ANALYZING_PHASE_RES[phaseIndex],
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
                label = "analyzing_phase_text"
            ) { phaseRes ->
                Text(
                    text = stringResource(phaseRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PhotoCaptureSlot(
    title: String,
    subtitle: String,
    photoUri: Uri?,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onClear: () -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (photoUri != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                if (photoUri != null) {
                    AsyncImage(
                        model = photoUri,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(48.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .background(
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    CircleShape
                                )
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_remove),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Eco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onCamera,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_camera_button")
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = stringResource(R.string.action_camera), modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onGallery,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${testTagPrefix}_picker_button")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = stringResource(R.string.action_gallery), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun CareCoachChatCard(
    messages: List<CoachChatMessage>,
    chatError: String?,
    isStreaming: Boolean,
    isListening: Boolean,
    isSpeaking: Boolean,
    questionInput: String,
    onQuestionChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onToggleMic: () -> Unit,
    onSpeakMessage: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.coach_title),
                    style = MaterialTheme.typography.titleLarge
                )
                if (isListening) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VoiceEqualizerBars(barColor = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.voice_listening),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (messages.isEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COACH_QUICK_PROMPT_RES.forEach { resId ->
                        val prompt = stringResource(resId)
                        FilterChip(
                            selected = false,
                            onClick = { onSend(prompt) },
                            label = { Text(prompt, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            } else {
                messages.forEach { msg ->
                    val align = if (msg.isUser) Alignment.End else Alignment.Start
                    val bg = if (msg.isUser) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(0.92f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!msg.isUser && msg.isOfflineReply) {
                                    Text(
                                        text = stringResource(R.string.coach_offline_tag),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                Text(
                                    text = if (msg.text.isBlank() && msg.isStreaming) stringResource(R.string.coach_thinking) else msg.text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (!msg.isUser && !msg.isStreaming && msg.text.isNotBlank()) {
                                    IconButton(
                                        onClick = { onSpeakMessage(msg.text) },
                                        modifier = Modifier.align(Alignment.End).size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = if (isSpeaking) stringResource(R.string.action_stop) else stringResource(R.string.action_speak),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!chatError.isNullOrBlank()) {
                Text(
                    text = chatError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = questionInput,
                    onValueChange = onQuestionChange,
                    placeholder = { Text(stringResource(R.string.coach_input_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("coach_question_input")
                )
                IconButton(
                    onClick = onToggleMic,
                    enabled = !isStreaming,
                    modifier = Modifier.size(48.dp).testTag("coach_mic_button")
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (isListening) stringResource(R.string.action_stop) else stringResource(R.string.action_speak),
                        tint = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { onSend(questionInput) },
                    enabled = questionInput.isNotBlank() && !isStreaming,
                    modifier = Modifier.size(48.dp).testTag("coach_send_button")
                ) {
                    if (isStreaming) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.coach_title),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PastDiagnosisCard(
    diagnosis: DiagnosisEntity,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateLabel = remember(diagnosis.createdAt) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(diagnosis.createdAt))
    }
    var expanded by remember { mutableStateOf(false) }

    Card(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!diagnosis.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = diagnosis.photoUri,
                        contentDescription = diagnosis.plantName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = diagnosis.primaryIssue,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${diagnosis.plantName} · $dateLabel · ${diagnosis.soilState}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.action_remove),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(diagnosis.whyItHappened, style = MaterialTheme.typography.bodyMedium)
                    diagnosis.immediateStepsSerialized
                        .split("\n")
                        .filter { it.isNotBlank() }
                        .forEachIndexed { idx, step ->
                            Text(
                                text = "${idx + 1}. $step",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                }
            }
        }
    }
}
