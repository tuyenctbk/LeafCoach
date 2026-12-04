package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.R
import com.example.data.BotanicalCatalog
import com.example.data.CareScheduleEngine
import com.example.data.local.CareLogEntity
import com.example.data.local.DiagnosisEntity
import com.example.data.local.HealthStatus
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import com.example.ui.components.BotanicalSectionHeader
import com.example.ui.components.CheckBackActionBar
import com.example.ui.components.HealthStatusBadge
import com.example.ui.components.HydrationCycleProgressBar
import com.example.ui.components.PetSafetyCard
import com.example.ui.components.PlantAvatarThumbnail
import com.example.ui.components.RecoveryComparisonCard
import com.example.ui.components.SeasonalNutritionRepotCard
import com.example.ui.theme.StatusWatch
import com.example.viewmodel.RecoveryCompareUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantDetailScreen(
    plant: PlantEntity?,
    roomMicroclimate: RoomMicroclimateEntity? = null,
    careLogs: List<CareLogEntity>,
    diagnoses: List<DiagnosisEntity>,
    recoveryState: RecoveryCompareUiState,
    onRunAiRecoveryCompare: (PlantEntity, DiagnosisEntity, Uri) -> Unit,
    onOfflineRecoveryCheck: (PlantEntity, String, HealthStatus) -> Unit,
    onClearRecoveryState: () -> Unit,
    onBack: () -> Unit,
    onWatered: (PlantEntity) -> Unit,
    onStillDamp: (PlantEntity) -> Unit,
    onDryEarly: (PlantEntity) -> Unit,
    onLogFertilized: (PlantEntity) -> Unit = {},
    onLogRepotted: (PlantEntity) -> Unit = {},
    onDiagnosePlant: (PlantEntity) -> Unit,
    onEditPlant: (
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
    ) -> Unit,
    onDeletePlant: (PlantEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showEditSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = plant?.name ?: stringResource(R.string.detail_fallback_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (plant != null) {
                        IconButton(
                            onClick = { showEditSheet = true },
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.action_edit),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.testTag("detail_delete_button")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.action_remove),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (plant == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.detail_not_found), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.detail_back_garden)) }
            }
            return@Scaffold
        }

        val breakdown = remember(plant, roomMicroclimate) {
            CareScheduleEngine.calculateForPlant(plant, roomMicroclimate)
        }
        val verifiedSpecies = remember(plant.species) { BotanicalCatalog.lookupByQuery(plant.species) }
        val checkStatus = CareScheduleEngine.formatCompactCheckStatus(plant.nextCheckAt)
        val effectiveLux = plant.lastLuxReading ?: roomMicroclimate?.measuredLux

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Plant Profile Card
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlantAvatarThumbnail(
                                photoUri = plant.photoUri,
                                plantName = plant.name,
                                size = 76.dp
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                HealthStatusBadge(statusName = plant.healthStatus)
                                Spacer(Modifier.height(6.dp))
                                Text(text = plant.name, style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    text = "${plant.species} · ${plant.roomLocation}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MetricPill(
                                label = stringResource(R.string.metric_next_check),
                                value = checkStatus,
                                modifier = Modifier.weight(1f)
                            )
                            MetricPill(
                                label = stringResource(R.string.metric_cadence),
                                value = stringResource(R.string.every_days, breakdown.computedDays),
                                modifier = Modifier.weight(1f)
                            )
                            if (effectiveLux != null) {
                                MetricPill(
                                    label = if (plant.lastLuxReading != null) stringResource(R.string.metric_light) else stringResource(R.string.metric_room_light),
                                    value = "$effectiveLux lx",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        HydrationCycleProgressBar(
                            lastWateredAt = plant.lastWateredAt,
                            nextCheckAt = plant.nextCheckAt
                        )

                        if (plant.notes.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.StickyNote2,
                                        contentDescription = "Care notes",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = plant.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        if (!plant.nfcTagId.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Nfc,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.nfc_linked, plant.nfcTagId),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        CheckBackActionBar(
                            plantId = plant.id,
                            onWatered = { onWatered(plant) },
                            onStillDamp = { onStillDamp(plant) },
                            onDryEarly = { onDryEarly(plant) }
                        )

                        FilledTonalButton(
                            onClick = { onDiagnosePlant(plant) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("detail_diagnose_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.btn_triage_plant, plant.name))
                        }
                    }
                }
            }

            // Transparent Schedule Breakdown ("Why this schedule?")
            item {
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
                        Text(
                            text = stringResource(R.string.why_cadence_title, breakdown.computedDays),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stringResource(R.string.why_cadence_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        breakdown.factors.forEachIndexed { idx, factor ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = factor.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (factor.isWarning) StatusWatch else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(0.45f)
                                )
                                Text(
                                    text = factor.impact,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (factor.isWarning) StatusWatch else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.55f)
                                )
                            }
                            if (idx < breakdown.factors.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            // Seasonal Fertilizer & Repotting Tracker
            item {
                SeasonalNutritionRepotCard(
                    plant = plant,
                    onLogFertilized = { onLogFertilized(plant) },
                    onLogRepotted = { onLogRepotted(plant) }
                )
            }

            // Verified Pet Safety & Ideal Light
            item {
                PetSafetyCard(species = verifiedSpecies, suspectedName = plant.species)
            }

            if (verifiedSpecies != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.WbSunny,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(
                                        R.string.ideal_light_range,
                                        verifiedSpecies.idealMinLux,
                                        verifiedSpecies.idealMaxLux
                                    ),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = verifiedSpecies.humidityNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Day-7 Before/After Recovery Comparison (shown when a prior diagnosis has a photo)
            val latestPhotoDiagnosis = diagnoses.firstOrNull { !it.photoUri.isNullOrBlank() }
            if (latestPhotoDiagnosis != null) {
                item {
                    RecoveryComparisonCard(
                        plant = plant,
                        beforeDiagnosis = latestPhotoDiagnosis,
                        recoveryState = recoveryState,
                        onRunAiCompare = { afterUri ->
                            onRunAiRecoveryCompare(plant, latestPhotoDiagnosis, afterUri)
                        },
                        onOfflineSelfCheck = { verdict, health ->
                            onOfflineRecoveryCheck(plant, verdict, health)
                        },
                        onClearResult = onClearRecoveryState
                    )
                }
            }

            // Past AI Diagnoses for this Plant
            if (diagnoses.isNotEmpty()) {
                item {
                    BotanicalSectionHeader(
                        title = stringResource(R.string.history_doctor_title),
                        subtitle = stringResource(R.string.history_doctor_sub, diagnoses.size)
                    )
                }
                items(diagnoses, key = { "diag_${it.id}" }) { diag ->
                    val dateStr = remember(diag.createdAt) {
                        SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(diag.createdAt))
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().animateItem()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = diag.primaryIssue,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Text(dateStr, style = MaterialTheme.typography.labelSmall)
                            }
                            Text(
                                text = diag.whyItHappened,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Care Activity Timeline
            item {
                BotanicalSectionHeader(
                    title = stringResource(R.string.timeline_title),
                    subtitle = stringResource(R.string.timeline_sub)
                )
            }
            if (careLogs.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.timeline_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(careLogs, key = { "log_${it.id}" }) { log ->
                    val timeLabel = remember(log.timestamp) {
                        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(log.timestamp))
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().animateItem()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = log.actionType.replace('_', ' '),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(text = log.note, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showEditSheet && plant != null) {
        PlantFormBottomSheet(
            existingPlant = plant,
            roomMicroclimates = listOfNotNull(roomMicroclimate),
            onDismiss = { showEditSheet = false },
            onSaveEdit = { existing, name, species, room, potMat, diameter, drainage, soil, baseDays, photoUri, notes ->
                onEditPlant(existing, name, species, room, potMat, diameter, drainage, soil, baseDays, photoUri, notes)
                showEditSheet = false
            }
        )
    }

    if (showDeleteDialog && plant != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.dialog_remove_title, plant.name)) },
            text = { Text(stringResource(R.string.dialog_remove_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeletePlant(plant)
                    }
                ) {
                    Text(stringResource(R.string.action_remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            AnimatedContent(
                targetState = value,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                label = "metric_pill_val"
            ) { targetValue ->
                Text(
                    text = targetValue,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
