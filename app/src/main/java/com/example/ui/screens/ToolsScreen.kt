package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.analytics.PromptDecision
import com.example.analytics.PromptUserState
import com.example.data.AiQuotaSnapshot
import com.example.data.BotanicalCatalog
import com.example.data.PetSafetyLevel
import com.example.data.local.AppEventEntity
import com.example.data.local.PlantEntity
import com.example.data.local.RoomMicroclimateEntity
import com.example.ui.components.AiQuotaAndByokCard
import com.example.ui.components.AmbientLightMeterCard
import com.example.ui.components.BotanicalSectionHeader
import com.example.ui.components.CommunityAndAnalyticsCard
import com.example.ui.components.HomeWidgetPromoCard
import com.example.ui.components.LocalBackupRestoreCard
import com.example.ui.components.MorningReminderCard
import com.example.ui.components.SupportDevelopmentCard
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusUrgent
import com.example.ui.theme.StatusWatch
import com.example.util.NotificationHelper
import com.example.worker.ReminderSettings

@Composable
fun ToolsScreen(
    plants: List<PlantEntity>,
    duePlants: List<PlantEntity>,
    roomMicroclimates: List<RoomMicroclimateEntity>,
    reminderSettings: ReminderSettings,
    lastBackupAtMillis: Long?,
    isBackupBusy: Boolean,
    lastScannedNfcTagId: String?,
    quotaSnapshot: AiQuotaSnapshot,
    quotaResetCountdown: String,
    promptUserState: PromptUserState,
    promptDecision: PromptDecision,
    recentAppEvents: List<AppEventEntity>,
    updateStatusMessage: String?,
    onToggleEcoLite: (Boolean) -> Unit,
    onClaimGraceCredits: () -> Unit,
    onSaveByokKey: (String) -> Unit,
    onToggleByok: (Boolean) -> Unit,
    onClearByokKey: () -> Unit,
    onSaveLightToPlant: (PlantEntity, Int, String) -> Unit,
    onSaveRoomLightToMicroclimate: (String, Int, String) -> Unit,
    onBindNfcTag: (PlantEntity, String) -> Unit,
    onUpdateMorningReminder: (Boolean, Int, Int, Boolean, Boolean) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri, Boolean) -> Unit,
    onShowSnackbar: (String) -> Unit,
    onShareApp: () -> Unit,
    onRateApp: () -> Unit,
    onCheckAppUpdates: () -> Unit,
    onClearAppEventLog: () -> Unit,
    onOpenDonationDialog: () -> Unit,
    onOpenKofiDirect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var selectedPlantIdForNfc by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedPlantForNfc = plants.firstOrNull { it.id == selectedPlantIdForNfc } ?: plants.firstOrNull()

    val nfcAdapter = remember { NfcAdapter.getDefaultAdapter(context) }

    var notificationStatusMsg by remember { mutableStateOf<String?>(null) }
    var pendingNotificationAction by remember { mutableStateOf<String?>(null) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotificationAction
        pendingNotificationAction = null
        if (granted) {
            if (action == "ENABLE_DIGEST") {
                onUpdateMorningReminder(
                    true,
                    reminderSettings.hourOfDay,
                    reminderSettings.minute,
                    reminderSettings.quietWhenNoneDue,
                    reminderSettings.perPlantScheduleEnabled
                )
                notificationStatusMsg = context.getString(R.string.reminders_synced, reminderSettings.formattedTime)
            } else {
                val previewPlant = duePlants.firstOrNull() ?: plants.firstOrNull()
                val sent = if (reminderSettings.perPlantScheduleEnabled && previewPlant != null) {
                    NotificationHelper.showPlantCheckNotification(
                        context = context,
                        plant = previewPlant,
                        totalDueCount = duePlants.size.coerceAtLeast(1)
                    )
                } else {
                    NotificationHelper.showCheckInSummaryNotification(
                        context = context,
                        duePlantNames = duePlants.map { it.name }
                    )
                }
                notificationStatusMsg = if (sent) context.getString(R.string.reminders_sent) else context.getString(R.string.reminders_disabled)
            }
        } else {
            notificationStatusMsg = context.getString(R.string.reminders_denied)
        }
    }

    var petSearchQuery by rememberSaveable { mutableStateOf("") }
    var petSafetyFilter by rememberSaveable { mutableStateOf("ALL") }
    val filteredCatalog = remember(petSearchQuery, petSafetyFilter) {
        BotanicalCatalog.search(petSearchQuery).filter { sp ->
            when (petSafetyFilter) {
                "SAFE" -> sp.petSafety == PetSafetyLevel.PET_SAFE
                "TOXIC" -> sp.petSafety == PetSafetyLevel.TOXIC_IRRITANT
                "SEVERE" -> sp.petSafety == PetSafetyLevel.HIGHLY_TOXIC
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            BotanicalSectionHeader(
                title = stringResource(R.string.tools_section_title),
                subtitle = stringResource(R.string.tools_section_sub)
            )
        }

        // 1. Camera-Powered Ambient Light Meter & Plant Suitability Component
        item {
            AmbientLightMeterCard(
                plants = plants,
                roomMicroclimates = roomMicroclimates,
                onSaveLightToPlant = onSaveLightToPlant,
                onSaveRoomLightToMicroclimate = onSaveRoomLightToMicroclimate
            )
        }

        // 2. AI Quota, Eco Lite & Optional BYOK Dashboard
        item {
            AiQuotaAndByokCard(
                quota = quotaSnapshot,
                resetCountdown = quotaResetCountdown,
                onToggleEcoLite = onToggleEcoLite,
                onClaimGrace = onClaimGraceCredits,
                onSaveByokKey = onSaveByokKey,
                onToggleByok = onToggleByok,
                onClearByokKey = onClearByokKey
            )
        }

        // 2. Android-Native NFC Pot Tags
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("nfc_pot_tag_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(stringResource(R.string.nfc_title), style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = when {
                                    nfcAdapter == null -> stringResource(R.string.nfc_unavailable)
                                    !nfcAdapter.isEnabled -> stringResource(R.string.nfc_disabled)
                                    else -> stringResource(R.string.nfc_ready)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.nfc_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!lastScannedNfcTagId.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.nfc_last_uid, lastScannedNfcTagId),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        if (plants.isNotEmpty()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                plants.forEach { plant ->
                                    FilterChip(
                                        selected = selectedPlantForNfc?.id == plant.id,
                                        onClick = { selectedPlantIdForNfc = plant.id },
                                        label = { Text(plant.name) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    selectedPlantForNfc?.let { onBindNfcTag(it, lastScannedNfcTagId) }
                                },
                                enabled = selectedPlantForNfc != null,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.nfc_btn_link, selectedPlantForNfc?.name ?: ""))
                            }
                        }
                    }
                }
            }
        }

        // 3. WorkManager Watering-Schedule Check-In Reminder Card
        item {
            MorningReminderCard(
                plants = plants,
                settings = reminderSettings,
                statusMessage = notificationStatusMsg,
                onToggleEnabled = { shouldEnable ->
                    if (shouldEnable &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !NotificationHelper.hasNotificationPermission(context)
                    ) {
                        pendingNotificationAction = "ENABLE_DIGEST"
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onUpdateMorningReminder(
                            shouldEnable,
                            reminderSettings.hourOfDay,
                            reminderSettings.minute,
                            reminderSettings.quietWhenNoneDue,
                            reminderSettings.perPlantScheduleEnabled
                        )
                        notificationStatusMsg = null
                    }
                },
                onSelectTime = { hour, minute ->
                    onUpdateMorningReminder(
                        reminderSettings.enabled,
                        hour,
                        minute,
                        reminderSettings.quietWhenNoneDue,
                        reminderSettings.perPlantScheduleEnabled
                    )
                },
                onToggleQuietMode = { quiet ->
                    onUpdateMorningReminder(
                        reminderSettings.enabled,
                        reminderSettings.hourOfDay,
                        reminderSettings.minute,
                        quiet,
                        reminderSettings.perPlantScheduleEnabled
                    )
                },
                onTogglePerPlantSchedule = { perPlant ->
                    onUpdateMorningReminder(
                        reminderSettings.enabled,
                        reminderSettings.hourOfDay,
                        reminderSettings.minute,
                        reminderSettings.quietWhenNoneDue,
                        perPlant
                    )
                },
                onSendPreviewNow = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !NotificationHelper.hasNotificationPermission(context)
                    ) {
                        pendingNotificationAction = "PREVIEW"
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val previewPlant = duePlants.firstOrNull() ?: plants.firstOrNull()
                        val sent = if (reminderSettings.perPlantScheduleEnabled && previewPlant != null) {
                            NotificationHelper.showPlantCheckNotification(
                                context = context,
                                plant = previewPlant,
                                totalDueCount = duePlants.size.coerceAtLeast(1)
                            )
                        } else {
                            NotificationHelper.showCheckInSummaryNotification(
                                context = context,
                                duePlantNames = duePlants.map { it.name }
                            )
                        }
                        notificationStatusMsg = if (sent) {
                            if (reminderSettings.perPlantScheduleEnabled && previewPlant != null) {
                                context.getString(R.string.reminders_sent_plant, previewPlant.name)
                            } else {
                                context.getString(R.string.reminders_sent_summary)
                            }
                        } else {
                            context.getString(R.string.reminders_disabled)
                        }
                    }
                }
            )
        }

        // 3a. Home Screen Check-In Widget (Glance)
        item {
            HomeWidgetPromoCard(
                dueCount = duePlants.size,
                onShowStatus = onShowSnackbar
            )
        }

        // 3a2. Zero-Permission Local JSON Backup & Restore (SAF)
        item {
            LocalBackupRestoreCard(
                plantCount = plants.size,
                lastBackupAtMillis = lastBackupAtMillis,
                isBusy = isBackupBusy,
                onExportToUri = onExportBackup,
                onImportFromUri = onImportBackup
            )
        }

        // 3b. Free $0 Nearby Nurseries & Garden Centers Maps Intent
        item {
            var mapsFallbackMsg by remember { mutableStateOf<String?>(null) }
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("nearby_nurseries_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(stringResource(R.string.nursery_title), style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = stringResource(R.string.nursery_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val geoIntent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("geo:0,0?q=plant+nursery+garden+center")
                            )
                            val opened = runCatching {
                                context.startActivity(geoIntent)
                                true
                            }.getOrDefault(false)
                            if (!opened) {
                                val webIntent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://www.google.com/maps/search/plant+nursery+garden+center")
                                )
                                val webOk = runCatching {
                                    context.startActivity(webIntent)
                                    true
                                }.getOrDefault(false)
                                if (!webOk) {
                                    mapsFallbackMsg = context.getString(R.string.nursery_no_app)
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("find_nurseries_button")
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.nursery_btn))
                    }
                    if (!mapsFallbackMsg.isNullOrBlank()) {
                        Text(
                            text = mapsFallbackMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // 3c. Static Permanent Support Development Section (PayPal QR + Ko-fi)
        item {
            SupportDevelopmentCard(
                isActiveSupporter = promptUserState.isActiveSupporter,
                positiveActionCount = promptUserState.positiveActionCount,
                onOpenDonationDialog = onOpenDonationDialog,
                onOpenKofiDirect = onOpenKofiDirect
            )
        }

        // 3d. Share App, Rate LeafCoach, Update Check & Local Event / Prompt Inspector
        item {
            CommunityAndAnalyticsCard(
                userState = promptUserState,
                decision = promptDecision,
                recentEvents = recentAppEvents,
                updateStatusMessage = updateStatusMessage,
                onShareClick = onShareApp,
                onRateClick = onRateApp,
                onCheckUpdateClick = onCheckAppUpdates,
                onClearEventLog = onClearAppEventLog
            )
        }

        // 4. Verified Offline ASPCA Pet Safety Directory
        item {
            BotanicalSectionHeader(
                title = stringResource(R.string.pet_guide_title),
                subtitle = stringResource(R.string.pet_guide_sub)
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = petSearchQuery,
                    onValueChange = { petSearchQuery = it },
                    placeholder = { Text(stringResource(R.string.pet_search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (petSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { petSearchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("pet_safety_search_input")
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = petSafetyFilter == "ALL",
                        onClick = { petSafetyFilter = "ALL" },
                        label = { Text(stringResource(R.string.filter_all, BotanicalCatalog.speciesList.size)) }
                    )
                    FilterChip(
                        selected = petSafetyFilter == "SAFE",
                        onClick = { petSafetyFilter = "SAFE" },
                        label = { Text(stringResource(R.string.pet_safe)) }
                    )
                    FilterChip(
                        selected = petSafetyFilter == "TOXIC",
                        onClick = { petSafetyFilter = "TOXIC" },
                        label = { Text(stringResource(R.string.pet_filter_irritant)) }
                    )
                    FilterChip(
                        selected = petSafetyFilter == "SEVERE",
                        onClick = { petSafetyFilter = "SEVERE" },
                        label = { Text(stringResource(R.string.pet_filter_emergency)) }
                    )
                }
            }
        }

        items(filteredCatalog, key = { it.id }) { species ->
            val accent = when (species.petSafety) {
                PetSafetyLevel.PET_SAFE -> StatusThriving
                PetSafetyLevel.TOXIC_IRRITANT -> StatusWatch
                PetSafetyLevel.HIGHLY_TOXIC -> StatusUrgent
                PetSafetyLevel.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().animateItem()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(species.commonName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = species.scientificName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Pets,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = when (species.petSafety) {
                                        PetSafetyLevel.PET_SAFE -> stringResource(R.string.pet_safe)
                                        PetSafetyLevel.TOXIC_IRRITANT -> stringResource(R.string.pet_toxic)
                                        PetSafetyLevel.HIGHLY_TOXIC -> stringResource(R.string.pet_severe)
                                        PetSafetyLevel.UNKNOWN -> stringResource(R.string.pet_check)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                    }
                    Text(
                        text = species.clinicalSigns,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
