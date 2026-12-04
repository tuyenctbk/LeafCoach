package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.BotanicalCatalog
import com.example.data.BotanicalSpecies
import com.example.data.CareScheduleEngine
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.ui.components.AiTierBadgeChip
import com.example.ui.components.BotanicalSectionHeader
import com.example.ui.components.CheckBackActionBar
import com.example.ui.components.DonationHomeBanner
import com.example.ui.components.HealthStatusBadge
import com.example.ui.components.PlantAvatarThumbnail
import com.example.ui.components.VoiceEqualizerBars
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusWatch
import com.example.util.VoiceAssistantHelper
import com.example.viewmodel.GardenSummaryUiState
import com.example.viewmodel.VoiceCoachUiState
import java.util.Calendar

@Composable
fun CareQueueScreen(
    state: GardenSummaryUiState,
    voiceCoachState: VoiceCoachUiState,
    showDonationBanner: Boolean = false,
    onOpenDonation: () -> Unit = {},
    onDismissDonationBanner: () -> Unit = {},
    onVoiceTranscript: (String, (String) -> Unit) -> Unit,
    onDismissVoiceReply: () -> Unit,
    onWatered: (PlantEntity) -> Unit,
    onStillDamp: (PlantEntity) -> Unit,
    onDryEarly: (PlantEntity) -> Unit,
    onOpenPlantDetail: (Long) -> Unit,
    onOpenAddPlant: (BotanicalSpecies?) -> Unit,
    onOpenPlantDoctor: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceHelper = remember(context) { VoiceAssistantHelper(context) }
    DisposableEffect(voiceHelper) {
        onDispose { voiceHelper.release() }
    }

    val isListening by voiceHelper.isListening.collectAsStateWithLifecycle()
    val partialTranscript by voiceHelper.partialTranscript.collectAsStateWithLifecycle()
    val isSpeaking by voiceHelper.isSpeaking.collectAsStateWithLifecycle()
    val voiceError by voiceHelper.voiceError.collectAsStateWithLifecycle()
    var micPermissionDenied by remember { mutableStateOf(false) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            voiceHelper.startListening { transcript ->
                onVoiceTranscript(transcript) { replyToSpeak ->
                    voiceHelper.speak(replyToSpeak)
                }
            }
        } else {
            micPermissionDenied = true
        }
    }

    fun toggleVoiceCheckIn() {
        if (isListening) {
            voiceHelper.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micPermissionDenied = false
            voiceHelper.startListening { transcript ->
                onVoiceTranscript(transcript) { replyToSpeak ->
                    voiceHelper.speak(replyToSpeak)
                }
            }
        } else {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val greetingRes = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.greeting_morning
            in 12..17 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    }
    val greeting = stringResource(greetingRes)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Botanical Windowsill Hero Banner
        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 188.dp)) {
                    Image(
                        painter = painterResource(id = R.drawable.img_greenhouse_hero_1796210895219),
                        contentDescription = "Sunlit botanical windowsill with terracotta pots",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.98f),
                                    0.52f to MaterialTheme.colorScheme.background.copy(alpha = 0.90f),
                                    0.74f to MaterialTheme.colorScheme.background.copy(alpha = 0.42f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(18.dp)
                            .fillMaxWidth(0.72f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.badge_offline_no_login),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when {
                                state.allPlants.isEmpty() -> stringResource(R.string.hero_windowsill)
                                state.dueTodayOrOverdue.isEmpty() -> stringResource(R.string.hero_all_hydrated)
                                else -> stringResource(R.string.hero_checks_ready, state.dueTodayOrOverdue.size)
                            },
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (state.allPlants.isEmpty()) {
                                stringResource(R.string.hero_empty_desc)
                            } else if (state.dueTodayOrOverdue.isEmpty()) {
                                stringResource(R.string.hero_hydrated_desc, state.allPlants.size)
                            } else {
                                stringResource(R.string.hero_due_desc, state.dueTodayOrOverdue.size)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Garden Vitality Strip (visible once plants exist)
        if (state.allPlants.isNotEmpty()) {
            item {
                val thrivingCount = state.allPlants.size - state.needsCareCount
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VitalityStatChip(
                        label = stringResource(R.string.stat_plants),
                        value = "${state.allPlants.size}",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    VitalityStatChip(
                        label = stringResource(R.string.stat_due),
                        value = "${state.dueTodayOrOverdue.size}",
                        accent = if (state.dueTodayOrOverdue.isEmpty()) StatusThriving else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    VitalityStatChip(
                        label = stringResource(R.string.stat_thriving),
                        value = "$thrivingCount/${state.allPlants.size}",
                        accent = StatusThriving,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Action Strip (Diagnose Leaf + Add Plant)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOpenPlantDoctor,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("today_diagnose_cta")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cta_diagnose_leaf))
                }
                OutlinedButton(
                    onClick = { onOpenAddPlant(null) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                        .testTag("today_add_plant_cta")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.cta_add_plant))
                }
            }
        }

        // Satisfaction-gated Home Compact Support Banner (>=3 ops, >=3 launches, >=2d age, 14d cooldown)
        if (showDonationBanner) {
            item(key = "home_donation_banner") {
                DonationHomeBanner(
                    onOpenDonationDialog = onOpenDonation,
                    onDismiss = onDismissDonationBanner,
                    modifier = Modifier.animateItem()
                )
            }
        }

        // Muddy-Hands Voice Check-In Bar (Free on-device SpeechRecognizer + TTS)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isListening) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth().testTag("voice_checkin_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isListening) {
                                    VoiceEqualizerBars(barColor = MaterialTheme.colorScheme.onPrimary)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isListening) stringResource(R.string.voice_listening) else stringResource(R.string.voice_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isListening && partialTranscript.isNotBlank()) {
                                    "“$partialTranscript”"
                                } else {
                                    stringResource(R.string.voice_hint)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { toggleVoiceCheckIn() },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("voice_checkin_button")
                        ) {
                            Text(if (isListening) stringResource(R.string.action_stop) else stringResource(R.string.action_speak))
                        }
                    }

                    AnimatedVisibility(visible = micPermissionDenied) {
                        Text(
                            text = stringResource(R.string.voice_mic_denied),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    AnimatedVisibility(visible = !voiceError.isNullOrBlank()) {
                        Text(
                            text = voiceError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    when (voiceCoachState) {
                        is VoiceCoachUiState.Thinking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.voice_answering, voiceCoachState.transcript),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        is VoiceCoachUiState.Result -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().testTag("voice_reply_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AiTierBadgeChip(tier = voiceCoachState.tierUsed)
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    if (isSpeaking) voiceHelper.stopSpeaking()
                                                    else voiceHelper.speak(voiceCoachState.replyText)
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                                    contentDescription = if (isSpeaking) "Stop speaking" else "Read reply aloud",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    voiceHelper.stopSpeaking()
                                                    onDismissVoiceReply()
                                                },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Close,
                                                    contentDescription = "Dismiss voice reply",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.voice_you_said, voiceCoachState.spokenCommand),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = voiceCoachState.replyText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        VoiceCoachUiState.Idle -> Unit
                    }
                }
            }
        }

        if (state.allPlants.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("empty_greenhouse_card")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Eco,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.empty_garden_title),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = stringResource(R.string.empty_garden_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.empty_garden_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.empty_quickstart),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BotanicalCatalog.speciesList.take(6).forEach { sp ->
                                AssistChip(
                                    onClick = { onOpenAddPlant(sp) },
                                    label = { Text(sp.commonName) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("quickstart_${sp.id}")
                                )
                            }
                        }
                    }
                }
            }
        } else {
            item {
                BotanicalSectionHeader(
                    title = stringResource(R.string.today_title),
                    subtitle = stringResource(R.string.today_subtitle)
                )
            }

            if (state.dueTodayOrOverdue.isEmpty()) {
                item {
                    Surface(
                        color = StatusThriving.copy(alpha = 0.11f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, StatusThriving.copy(alpha = 0.30f)),
                        modifier = Modifier.fillMaxWidth().animateItem()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = stringResource(R.string.caught_up_title),
                                tint = StatusThriving,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.caught_up_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StatusThriving
                                )
                                Text(
                                    text = stringResource(R.string.caught_up_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(state.dueTodayOrOverdue, key = { it.id }) { plant ->
                    DuePlantCheckCard(
                        plant = plant,
                        onOpenDetail = { onOpenPlantDetail(plant.id) },
                        onWatered = { onWatered(plant) },
                        onStillDamp = { onStillDamp(plant) },
                        onDryEarly = { onDryEarly(plant) },
                        modifier = Modifier.animateItem()
                    )
                }
            }

            if (state.upcomingPlants.isNotEmpty()) {
                item {
                    BotanicalSectionHeader(
                        title = stringResource(R.string.coming_up_title),
                        subtitle = stringResource(R.string.coming_up_subtitle)
                    )
                }
                items(state.upcomingPlants, key = { "up_${it.id}" }) { plant ->
                    UpcomingPlantRow(
                        plant = plant,
                        onClick = { onOpenPlantDetail(plant.id) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun VitalityStatChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AnimatedContent(
                targetState = value,
                transitionSpec = {
                    (fadeIn(tween(220)) + scaleIn(initialScale = 0.88f, animationSpec = tween(220))) togetherWith
                        fadeOut(tween(140))
                },
                label = "vitality_stat_value"
            ) { targetValue ->
                Text(
                    text = targetValue,
                    style = MaterialTheme.typography.titleLarge,
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun DuePlantCheckCard(
    plant: PlantEntity,
    onOpenDetail: () -> Unit,
    onWatered: () -> Unit,
    onStillDamp: () -> Unit,
    onDryEarly: () -> Unit,
    modifier: Modifier = Modifier
) {
    val potLabel = runCatching { PotMaterial.valueOf(plant.potMaterial).label }.getOrDefault("Ceramic")
    val checkStatus = CareScheduleEngine.formatCheckStatus(plant.nextCheckAt)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth().testTag("due_plant_card_${plant.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetail)
            ) {
                PlantAvatarThumbnail(
                    photoUri = plant.photoUri,
                    plantName = plant.name,
                    size = 58.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = plant.name,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        HealthStatusBadge(statusName = plant.healthStatus)
                    }
                    Text(
                        text = "${plant.species} · ${plant.roomLocation}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = checkStatus,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "· ${plant.potDiameterInches}\" $potLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!plant.hasDrainage) {
                Surface(
                    color = StatusWatch.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = "No drainage warning",
                            tint = StatusWatch,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.warn_no_drainage),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            CheckBackActionBar(
                plantId = plant.id,
                onWatered = onWatered,
                onStillDamp = onStillDamp,
                onDryEarly = onDryEarly
            )
        }
    }
}

@Composable
private fun UpcomingPlantRow(
    plant: PlantEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusText = CareScheduleEngine.formatCheckStatus(plant.nextCheckAt)
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("upcoming_plant_card_${plant.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlantAvatarThumbnail(
                photoUri = plant.photoUri,
                plantName = plant.name,
                size = 48.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plant.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${plant.species} · ${stringResource(R.string.every_days, plant.computedIntervalDays)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
