package com.example.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CareScheduleEngine
import com.example.data.LocalBackupManager
import com.example.data.local.PlantEntity
import com.example.data.local.RoomMicroclimateEntity
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusWatch
import com.example.widget.LeafCoachWidgetReceiver
import com.example.worker.PlantReminderPlanner
import com.example.worker.ReminderSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val REMINDER_PRESETS = listOf(
    Triple("7:30 AM", 7, 30),
    Triple("8:30 AM", 8, 30),
    Triple("9:30 AM", 9, 30),
    Triple("6:00 PM", 18, 0)
)

/**
 * WorkManager Watering-Schedule Notification card in ToolsScreen.
 * Supports both per-plant schedule alerts (synced to each plant's calculated nextCheckAt
 * with 1-tap Watered & Still Damp actions) and a single daily morning digest.
 */
@Composable
fun MorningReminderCard(
    plants: List<PlantEntity>,
    settings: ReminderSettings,
    statusMessage: String?,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTime: (hour: Int, minute: Int) -> Unit,
    onToggleQuietMode: (Boolean) -> Unit,
    onTogglePerPlantSchedule: (Boolean) -> Unit,
    onSendPreviewNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val upcomingPlan = remember(plants, settings) {
        PlantReminderPlanner.planUpcomingSchedule(plants, settings).take(3)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("morning_reminder_card")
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Schedule Check-In Reminders", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (settings.enabled) {
                                if (settings.perPlantScheduleEnabled) {
                                    "WorkManager synced to ${plants.size} plant schedule${if (plants.size == 1) "" else "s"} at ${settings.formattedTime}"
                                } else {
                                    "Daily digest scheduled at ${settings.formattedTime} via WorkManager"
                                }
                            } else {
                                "Background reminders aligned to each plant's watering cadence"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("morning_reminder_switch")
                )
            }

            AnimatedVisibility(visible = settings.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Preferred reminder hour:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        REMINDER_PRESETS.forEach { (label, hour, minute) ->
                            FilterChip(
                                selected = settings.hourOfDay == hour && settings.minute == minute,
                                onClick = { onSelectTime(hour, minute) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("reminder_preset_${hour}_${minute}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Per-plant schedule alerts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Notify on each plant's due date with 1-tap Watered & Still Damp actions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.perPlantScheduleEnabled,
                            onCheckedChange = onTogglePerPlantSchedule,
                            modifier = Modifier.testTag("per_plant_reminder_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stay quiet when all hydrated", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Skip notification when 0 plants are due today",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.quietWhenNoneDue,
                            onCheckedChange = onToggleQuietMode,
                            modifier = Modifier.testTag("morning_reminder_quiet_switch")
                        )
                    }

                    if (upcomingPlan.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("upcoming_reminders_list")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Upcoming WorkManager Queue",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                upcomingPlan.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.plantName,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${item.formattedSchedule()} · every ${item.computedIntervalDays}d",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (item.isDueOrOverdue) {
                                            Surface(
                                                color = StatusWatch.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(999.dp)
                                            ) {
                                                Text(
                                                    text = "Due",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StatusWatch,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onSendPreviewNow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("send_checkin_notification_button")
            ) {
                Text("Send Test Plant Check Notification")
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Home Screen Glance Widget pin card in ToolsScreen.
 */
@Composable
fun HomeWidgetPromoCard(
    dueCount: Int,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pinFeedback by remember { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
        modifier = modifier.fillMaxWidth().testTag("home_widget_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Home Screen Check-In Widget", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "1-tap Watered & Still Damp actions right on your launcher",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (dueCount == 0) "All plants hydrated" else "$dueCount plant${if (dueCount == 1) "" else "s"} ready to check",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Syncs automatically after every check-in & morning digest",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Icon(
                        Icons.Filled.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val manager = AppWidgetManager.getInstance(context)
                        val provider = ComponentName(context, LeafCoachWidgetReceiver::class.java)
                        if (manager.isRequestPinAppWidgetSupported) {
                            val requested = runCatching {
                                manager.requestPinAppWidget(provider, null, null)
                            }.getOrDefault(false)
                            if (requested) {
                                pinFeedback = "Confirm in your launcher popup to place the LeafCoach widget."
                                onShowStatus("Widget pin dialog requested!")
                            } else {
                                pinFeedback = "Long-press your home screen -> Widgets -> LeafCoach to add."
                            }
                        } else {
                            pinFeedback = "Long-press your home screen -> Widgets -> LeafCoach to add."
                        }
                    } else {
                        pinFeedback = "Long-press your home screen -> Widgets -> LeafCoach to add."
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("pin_home_widget_button")
            ) {
                Icon(Icons.Filled.Widgets, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add Widget to Home Screen")
            }

            if (!pinFeedback.isNullOrBlank()) {
                Text(
                    text = pinFeedback!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Zero-permission Storage Access Framework JSON Backup & Restore card in ToolsScreen.
 */
@Composable
fun LocalBackupRestoreCard(
    plantCount: Int,
    lastBackupAtMillis: Long?,
    isBusy: Boolean,
    onExportToUri: (Uri) -> Unit,
    onImportFromUri: (Uri, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportToUri(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImportUri = uri
    }

    val lastBackupLabel = remember(lastBackupAtMillis) {
        lastBackupAtMillis?.let {
            SimpleDateFormat("MMM d, yyyy 'at' h:mm a", Locale.getDefault()).format(Date(it))
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("local_backup_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Local Backup & Restore", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (lastBackupLabel != null) {
                            "Last backup: $lastBackupLabel"
                        } else {
                            "Export your garden JSON before switching phones — 0 cloud cost"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Includes all $plantCount plant${if (plantCount == 1) "" else "s"}, watering timelines, AI diagnoses, and room microclimates. Uses Android's secure document picker with zero storage permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        exportLauncher.launch(LocalBackupManager.suggestedBackupFileName())
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("export_backup_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                }
                OutlinedButton(
                    onClick = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("import_backup_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore JSON")
                }
            }
        }
    }

    val chosenUri = pendingImportUri
    if (chosenUri != null) {
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text("Restore Garden Backup?") },
            text = {
                Text(
                    "Choose whether to merge the backup into your current greenhouse or replace all existing local plants, logs, and diagnoses."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingImportUri = null
                        onImportFromUri(chosenUri, false)
                    },
                    modifier = Modifier.testTag("backup_restore_merge_button")
                ) {
                    Text("Merge")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { pendingImportUri = null }) {
                        Text("Cancel")
                    }
                    TextButton(
                        onClick = {
                            pendingImportUri = null
                            onImportFromUri(chosenUri, true)
                        },
                        modifier = Modifier.testTag("backup_restore_replace_button")
                    ) {
                        Text("Replace All", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
    }
}

/**
 * Room Microclimates card displayed in GardenScreen.
 * Groups plants by roomLocation and lets users toggle Dry Heat/Radiator (-15%)
 * or Humidifier (+10%) to recalibrate every plant in that room at once.
 */
@Composable
fun RoomMicroclimatesSection(
    plants: List<PlantEntity>,
    microclimates: List<RoomMicroclimateEntity>,
    selectedRoomFilter: String?,
    onSelectRoomFilter: (String?) -> Unit,
    onToggleRadiator: (roomName: String, enabled: Boolean) -> Unit,
    onToggleHumidifier: (roomName: String, enabled: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val roomsWithCounts = remember(plants) {
        plants.groupBy { it.roomLocation.trim().ifBlank { "Living Room" } }
            .entries
            .sortedByDescending { it.value.size }
    }
    if (roomsWithCounts.isEmpty()) return

    val microclimateMap = remember(microclimates) {
        microclimates.associateBy { it.roomName.trim().lowercase(Locale.US) }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Home,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Room Microclimates",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (selectedRoomFilter != null) {
                TextButton(
                    onClick = { onSelectRoomFilter(null) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Show All Rooms")
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            roomsWithCounts.forEach { (roomName, roomPlants) ->
                val climate = microclimateMap[roomName.lowercase(Locale.US)]
                val isSelected = selectedRoomFilter.equals(roomName, ignoreCase = true)
                val hasRadiator = climate?.hasRadiatorOrDryHeat == true
                val hasHumidifier = climate?.hasHumidifier == true

                Card(
                    onClick = {
                        onSelectRoomFilter(if (isSelected) null else roomName)
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.width(236.dp).testTag("room_microclimate_card_${roomName.lowercase().replace(' ', '_')}")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = roomName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1
                                )
                                Text(
                                    text = buildString {
                                        append("${roomPlants.size} plant${if (roomPlants.size == 1) "" else "s"}")
                                        if (climate?.measuredLux != null) {
                                            append(" · ${climate.measuredLux} lx")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (climate?.measuredLux != null) {
                                Icon(
                                    Icons.Filled.WbSunny,
                                    contentDescription = "Room lux calibrated",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = hasRadiator,
                                onClick = { onToggleRadiator(roomName, !hasRadiator) },
                                label = { Text("Dry Heat", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.LocalFireDepartment,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                            FilterChip(
                                selected = hasHumidifier,
                                onClick = { onToggleHumidifier(roomName, !hasHumidifier) },
                                label = { Text("Humidifier", style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.WaterDrop,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Seasonal Fertilizer & Repotting Tracker card in PlantDetailScreen.
 */
@Composable
fun SeasonalNutritionRepotCard(
    plant: PlantEntity,
    onLogFertilized: () -> Unit,
    onLogRepotted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fertStatus = remember(plant.lastFertilizedAt, plant.fertilizeIntervalDays) {
        CareScheduleEngine.fertilizerStatus(plant)
    }
    val repotStatus = remember(plant.lastRepottedAt, plant.repotIntervalMonths, plant.createdAt) {
        CareScheduleEngine.repotStatus(plant)
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().testTag("seasonal_nutrition_repot_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Yard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Seasonal Feeding & Repotting", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Low-noise growing-season cadence with winter dormancy guard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Fertilizer Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Science,
                            contentDescription = null,
                            tint = if (fertStatus.isDue) StatusWatch else StatusThriving,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Fertilizer · ${fertStatus.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (fertStatus.isDue) StatusWatch else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = fertStatus.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onLogFertilized,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("log_fertilized_button")
                ) {
                    Text("Log Fed")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Repot Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.Eco,
                            contentDescription = null,
                            tint = if (repotStatus.isDue) StatusWatch else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Repotting · ${repotStatus.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (repotStatus.isDue) StatusWatch else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = repotStatus.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onLogRepotted,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("log_repotted_button")
                ) {
                    Text("Repotted")
                }
            }
        }
    }
}
