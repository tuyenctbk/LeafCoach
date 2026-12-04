package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.BotanicalCatalog
import com.example.data.BotanicalSpecies
import com.example.data.local.PlantEntity
import com.example.data.local.RoomMicroclimateEntity
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusUrgent
import com.example.ui.theme.StatusWatch
import com.example.util.CameraLightMeterEngine
import com.example.util.CameraLightTelemetry
import com.example.util.LightSuitabilityLevel
import com.example.util.PlantLightSuitability
import kotlin.math.roundToInt

/**
 * Full-featured Ambient Light Meter component powered by the device camera (with live
 * CameraX viewfinder + optical exposure/luminance calculation), hardware sensor fallback,
 * interactive plant-type suitability verdicts, spectrum range bar, thriving alternatives,
 * and one-tap greenhouse calibration.
 */
@Composable
fun AmbientLightMeterCard(
    plants: List<PlantEntity>,
    roomMicroclimates: List<RoomMicroclimateEntity>,
    onSaveLightToPlant: (PlantEntity, Int, String) -> Unit,
    onSaveRoomLightToMicroclimate: (String, Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Source mode: CAMERA (primary) or SENSOR (hardware lux sensor / window estimator fallback)
    var meterMode by rememberSaveable { mutableStateOf("CAMERA") }
    var cameraActive by rememberSaveable { mutableStateOf(false) }
    var useFrontCamera by rememberSaveable { mutableStateOf(false) }
    var isReadingLocked by rememberSaveable { mutableStateOf(false) }
    var showFootCandles by rememberSaveable { mutableStateOf(false) }
    var cameraErrorMsg by remember { mutableStateOf<String?>(null) }
    var cameraTelemetry by remember { mutableStateOf(CameraLightTelemetry()) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraErrorMsg = null
            cameraActive = true
        } else {
            cameraActive = false
            cameraErrorMsg = context.getString(R.string.light_cam_denied)
        }
    }

    // Hardware TYPE_LIGHT sensor fallback
    val sensorManager = remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
    val lightSensor = remember { sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT) }
    var sensorLux by remember { mutableFloatStateOf(-1f) }

    DisposableEffect(lightSensor, meterMode, cameraActive, hasCameraPermission) {
        if (lightSensor == null || (meterMode == "CAMERA" && cameraActive && hasCameraPermission)) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.values.isNotEmpty() && !isReadingLocked) {
                        sensorLux = event.values[0].coerceAtLeast(0f)
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_UI)
            onDispose { sensorManager.unregisterListener(listener) }
        }
    }

    var windowDirection by rememberSaveable { mutableStateOf("East") }
    val estimatedLux = remember(windowDirection) {
        when (windowDirection) {
            "North" -> 650
            "East" -> 2800
            "West" -> 4200
            else -> 7800
        }
    }

    val hasLiveCameraReading = meterMode == "CAMERA" && cameraActive && hasCameraPermission && cameraTelemetry.lux > 0
    val hasHardwareSensorReading = meterMode == "SENSOR" && lightSensor != null && sensorLux >= 0f
    val hasAmbientFallbackSensor = meterMode == "CAMERA" && !cameraActive && lightSensor != null && sensorLux > 0f
    val hasMeasurement = hasLiveCameraReading ||
        hasHardwareSensorReading ||
        hasAmbientFallbackSensor ||
        meterMode == "ESTIMATOR"
    val activeLux = when {
        hasLiveCameraReading -> cameraTelemetry.lux
        hasHardwareSensorReading -> sensorLux.roundToInt()
        hasAmbientFallbackSensor -> sensorLux.roundToInt()
        meterMode == "ESTIMATOR" -> estimatedLux
        else -> 0
    }
    val sourceBadge = when {
        hasLiveCameraReading && isReadingLocked -> "CAMERA · LOCKED"
        hasLiveCameraReading && cameraTelemetry.usedExposureMetadata -> "CAMERA OPTICS"
        hasLiveCameraReading -> "CAMERA LUMA"
        hasHardwareSensorReading || hasAmbientFallbackSensor -> "LIGHT SENSOR"
        meterMode == "ESTIMATOR" -> "WINDOW EST"
        meterMode == "SENSOR" -> "SENSOR IDLE"
        else -> "TAP START CAMERA"
    }
    val (zoneTitle, zoneAdvice) = remember(activeLux, hasMeasurement) {
        if (!hasMeasurement) {
            "Ready to Measure" to "Start the camera meter, switch to Lux Sensor, or choose Estimator."
        } else {
            CameraLightMeterEngine.classifyLuxZone(activeLux)
        }
    }

    // Plant Type selector for real-time suitability check
    var speciesQuery by rememberSaveable { mutableStateOf("") }
    var selectedSpeciesId by rememberSaveable {
        val defaultSpecies = plants.firstOrNull()?.let { BotanicalCatalog.lookupByQuery(it.species) }
            ?: BotanicalCatalog.speciesList.first()
        mutableStateOf(defaultSpecies.id)
    }
    val selectedSpecies = remember(selectedSpeciesId) {
        BotanicalCatalog.speciesList.firstOrNull { it.id == selectedSpeciesId }
            ?: BotanicalCatalog.speciesList.first()
    }
    val prioritizedSpecies = remember(plants, speciesQuery) {
        val myPlantSpeciesIds = plants.mapNotNull { BotanicalCatalog.lookupByQuery(it.species)?.id }.toSet()
        val matches = if (speciesQuery.isBlank()) {
            BotanicalCatalog.speciesList
        } else {
            BotanicalCatalog.search(speciesQuery)
        }
        matches.sortedByDescending { it.id in myPlantSpeciesIds }
    }

    val suitability = remember(activeLux, selectedSpecies) {
        CameraLightMeterEngine.evaluatePlantSuitability(activeLux, selectedSpecies)
    }

    // Save calibration target (Single Plant vs Entire Room)
    var lightTargetMode by rememberSaveable { mutableStateOf("PLANT") }
    var selectedPlantIdForLight by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedRoomForLight by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPlantForLight = plants.firstOrNull { it.id == selectedPlantIdForLight } ?: plants.firstOrNull()
    val distinctRooms = remember(plants, roomMicroclimates) {
        (plants.map { it.roomLocation.trim().ifBlank { "Living Room" } } +
            roomMicroclimates.map { it.roomName.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }
    val activeRoomForLight = distinctRooms.firstOrNull { it.equals(selectedRoomForLight, ignoreCase = true) }
        ?: distinctRooms.firstOrNull()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth().testTag("light_meter_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Unit toggle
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
                        Icons.Filled.WbSunny,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(stringResource(R.string.tool_light_meter), style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = stringResource(R.string.light_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    onClick = { showFootCandles = !showFootCandles },
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .widthIn(min = 56.dp)
                        .heightIn(min = 40.dp)
                        .testTag("light_unit_toggle")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (showFootCandles) "FC" else "LUX",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // Source Mode Chips: Camera Meter (Primary), Hardware Sensor (if present), & Window Estimator
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = meterMode == "CAMERA",
                    onClick = {
                        meterMode = "CAMERA"
                        cameraErrorMsg = null
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(stringResource(R.string.light_mode_camera)) },
                    modifier = Modifier.testTag("light_source_camera_chip")
                )
                if (lightSensor != null) {
                    FilterChip(
                        selected = meterMode == "SENSOR",
                        onClick = {
                            meterMode = "SENSOR"
                            cameraActive = false
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Sensors, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text(stringResource(R.string.light_mode_sensor)) },
                        modifier = Modifier.testTag("light_source_sensor_chip")
                    )
                }
                FilterChip(
                    selected = meterMode == "ESTIMATOR",
                    onClick = {
                        meterMode = "ESTIMATOR"
                        cameraActive = false
                    },
                    leadingIcon = {
                        Icon(Icons.Filled.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(stringResource(R.string.light_mode_estimator)) },
                    modifier = Modifier.testTag("light_source_estimator_chip")
                )
            }

            // Camera Viewfinder Section
            if (meterMode == "CAMERA") {
                if (hasCameraPermission && cameraActive) {
                    CameraLightPreviewView(
                        useFrontCamera = useFrontCamera,
                        isReadingLocked = isReadingLocked,
                        telemetry = cameraTelemetry,
                        showFootCandles = showFootCandles,
                        onToggleLens = { useFrontCamera = !useFrontCamera },
                        onToggleLock = { isReadingLocked = !isReadingLocked },
                        onTelemetryUpdate = { cameraTelemetry = it },
                        onCameraError = { msg ->
                            cameraErrorMsg = msg
                            cameraActive = false
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.light_aim_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                cameraActive = false
                                isReadingLocked = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("stop_camera_meter_button")
                        ) {
                            Text(stringResource(R.string.action_stop))
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = stringResource(R.string.light_cta_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.light_cta_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    cameraErrorMsg = null
                                    if (hasCameraPermission) {
                                        cameraActive = true
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("start_camera_meter_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (hasCameraPermission) stringResource(R.string.light_btn_start) else stringResource(R.string.light_btn_allow))
                            }
                            AnimatedVisibility(visible = !cameraErrorMsg.isNullOrBlank()) {
                                Text(
                                    text = cameraErrorMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            } else if (meterMode == "ESTIMATOR" || lightSensor == null) {
                Text(
                    text = stringResource(R.string.light_no_sensor),
                    style = MaterialTheme.typography.labelMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    listOf("North", "East", "West", "South").forEach { dir ->
                        FilterChip(
                            selected = windowDirection == dir,
                            onClick = { windowDirection = dir },
                            label = { Text(stringResource(R.string.light_window, dir)) }
                        )
                    }
                }
            }

            // Animated Lux Arc Gauge
            AmbientLuxArcGauge(
                lux = activeLux,
                hasMeasurement = hasMeasurement,
                zoneTitle = zoneTitle,
                sourceBadge = sourceBadge,
                showFootCandles = showFootCandles
            )

            Text(
                text = zoneAdvice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Plant Type Picker + Live Location Suitability Verdict
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("plant_suitability_section")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Eco,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.light_suitability_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedTextField(
                        value = speciesQuery,
                        onValueChange = { speciesQuery = it },
                        placeholder = { Text(stringResource(R.string.light_filter_hint)) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (speciesQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { speciesQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("suitability_species_search")
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        prioritizedSpecies.take(14).forEach { species ->
                            FilterChip(
                                selected = selectedSpecies.id == species.id,
                                onClick = { selectedSpeciesId = species.id },
                                label = { Text(species.commonName) },
                                modifier = Modifier.testTag("suitability_species_chip_${species.id}")
                            )
                        }
                    }

                    if (hasMeasurement) {
                        PlantSuitabilityVerdictBanner(
                            suitability = suitability,
                            showFootCandles = showFootCandles,
                            onSelectAlternative = { alt -> selectedSpeciesId = alt.id }
                        )
                    } else {
                        val rangeStr = if (showFootCandles) {
                            val minFc = CameraLightMeterEngine.luxToFootCandles(selectedSpecies.idealMinLux)
                            val maxFc = CameraLightMeterEngine.luxToFootCandles(selectedSpecies.idealMaxLux)
                            "$minFc–$maxFc fc"
                        } else {
                            "${selectedSpecies.idealMinLux}–${selectedSpecies.idealMaxLux} lx"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().testTag("suitability_awaiting_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.light_ideal_for, selectedSpecies.commonName, rangeStr),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.light_cta_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Save Calibration to Greenhouse (Single Plant or Entire Room)
            if (plants.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.light_save_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = lightTargetMode == "PLANT",
                        onClick = { lightTargetMode = "PLANT" },
                        label = { Text(stringResource(R.string.light_target_plant)) },
                        modifier = Modifier.testTag("light_mode_plant_chip")
                    )
                    FilterChip(
                        selected = lightTargetMode == "ROOM",
                        onClick = { lightTargetMode = "ROOM" },
                        label = { Text(stringResource(R.string.light_target_room)) },
                        modifier = Modifier.testTag("light_mode_room_chip")
                    )
                }
                if (lightTargetMode == "PLANT") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        plants.forEach { plant ->
                            FilterChip(
                                selected = selectedPlantForLight?.id == plant.id,
                                onClick = {
                                    selectedPlantIdForLight = plant.id
                                    BotanicalCatalog.lookupByQuery(plant.species)?.let {
                                        selectedSpeciesId = it.id
                                    }
                                },
                                label = { Text(plant.name) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            selectedPlantForLight?.let { target ->
                                onSaveLightToPlant(target, activeLux, zoneTitle)
                            }
                        },
                        enabled = selectedPlantForLight != null && activeLux > 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_light_reading_button")
                    ) {
                        Text(stringResource(R.string.light_btn_save_plant, activeLux, selectedPlantForLight?.name ?: ""))
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        distinctRooms.forEach { room ->
                            FilterChip(
                                selected = activeRoomForLight.equals(room, ignoreCase = true),
                                onClick = { selectedRoomForLight = room },
                                label = { Text(room) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            activeRoomForLight?.let { room ->
                                onSaveRoomLightToMicroclimate(room, activeLux, zoneTitle)
                            }
                        },
                        enabled = activeRoomForLight != null && activeLux > 0,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_room_light_button")
                    ) {
                        Text(stringResource(R.string.light_btn_save_room, activeRoomForLight ?: "", activeLux))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlantSuitabilityVerdictBanner(
    suitability: PlantLightSuitability,
    showFootCandles: Boolean,
    onSelectAlternative: (BotanicalSpecies) -> Unit
) {
    val (accent, icon) = when (suitability.level) {
        LightSuitabilityLevel.IDEAL -> StatusThriving to Icons.Filled.CheckCircle
        LightSuitabilityLevel.BORDERLINE_LOW,
        LightSuitabilityLevel.BORDERLINE_BRIGHT -> StatusWatch to Icons.Filled.Info
        LightSuitabilityLevel.TOO_DARK,
        LightSuitabilityLevel.TOO_BRIGHT -> StatusUrgent to Icons.Filled.Warning
    }

    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f)),
        modifier = Modifier.fillMaxWidth().testTag("suitability_verdict_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = suitability.level.badgeLabel,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = suitability.headline,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    color = accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = suitability.level.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Visual Spectrum Bar showing current lux vs species ideal band
            LightTargetSpectrumBar(
                measuredLux = suitability.measuredLux,
                idealMinLux = suitability.idealMinLux,
                idealMaxLux = suitability.idealMaxLux,
                markerColor = accent
            )

            val rangeStr = if (showFootCandles) {
                val minFc = CameraLightMeterEngine.luxToFootCandles(suitability.idealMinLux)
                val maxFc = CameraLightMeterEngine.luxToFootCandles(suitability.idealMaxLux)
                "$minFc–$maxFc fc"
            } else {
                "${suitability.idealMinLux}–${suitability.idealMaxLux} lx"
            }
            Text(
                text = stringResource(R.string.light_ideal_for, suitability.species.commonName, rangeStr),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = suitability.recommendation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (suitability.alternatives.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.light_thrive_here),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        suitability.alternatives.forEach { alt ->
                            Surface(
                                onClick = { onSelectAlternative(alt) },
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, StatusThriving.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("suitability_alt_${alt.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Eco,
                                        contentDescription = null,
                                        tint = StatusThriving,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = alt.commonName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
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

@Composable
private fun LightTargetSpectrumBar(
    measuredLux: Int,
    idealMinLux: Int,
    idealMaxLux: Int,
    markerColor: Color
) {
    val targetPos = remember(measuredLux) {
        CameraLightMeterEngine.normalizeLuxForGauge(measuredLux)
    }
    val animatedPos by animateFloatAsState(
        targetValue = targetPos,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "suitability_marker"
    )
    val minPos = remember(idealMinLux) { CameraLightMeterEngine.normalizeLuxForGauge(idealMinLux) }
    val maxPos = remember(idealMaxLux) { CameraLightMeterEngine.normalizeLuxForGauge(idealMaxLux) }
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val barHeight = 8.dp.toPx()
        val barTop = (size.height - barHeight) / 2f
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Full scale track
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, barTop),
            size = Size(size.width, barHeight),
            cornerRadius = radius
        )

        // Species ideal green band
        val idealLeft = size.width * minPos
        val idealWidth = (size.width * (maxPos - minPos)).coerceAtLeast(8.dp.toPx())
        drawRoundRect(
            color = StatusThriving.copy(alpha = 0.75f),
            topLeft = Offset(idealLeft, barTop),
            size = Size(idealWidth.coerceAtMost(size.width - idealLeft), barHeight),
            cornerRadius = radius
        )

        // Animated current-spot marker dot
        val markerX = (size.width * animatedPos).coerceIn(7.dp.toPx(), size.width - 7.dp.toPx())
        val cy = size.height / 2f
        drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(markerX, cy))
        drawCircle(color = markerColor, radius = 5.5.dp.toPx(), center = Offset(markerX, cy))
    }
}

@Composable
private fun AmbientLuxArcGauge(
    lux: Int,
    hasMeasurement: Boolean,
    zoneTitle: String,
    sourceBadge: String,
    showFootCandles: Boolean
) {
    val targetNormalized = remember(lux, hasMeasurement) {
        if (!hasMeasurement) 0f else CameraLightMeterEngine.normalizeLuxForGauge(lux)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetNormalized,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 220f),
        label = "lux_arc_sweep"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val targetActiveColor: Color = when {
        !hasMeasurement -> MaterialTheme.colorScheme.outline
        lux < 500 -> MaterialTheme.colorScheme.outline
        lux < 2000 -> MaterialTheme.colorScheme.primary
        lux < 10000 -> StatusWatch
        else -> MaterialTheme.colorScheme.secondary
    }
    val activeColor by animateColorAsState(
        targetValue = targetActiveColor,
        animationSpec = tween(320),
        label = "lux_arc_color"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .size(220.dp, 122.dp)
            ) {
                val strokePx = 14.dp.toPx()
                val arcSize = Size(size.width - strokePx, size.width - strokePx)
                val topLeft = Offset(strokePx / 2f, strokePx / 2f)

                drawArc(
                    color = trackColor,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = activeColor,
                    startAngle = 180f,
                    sweepAngle = 180f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                val fc = CameraLightMeterEngine.luxToFootCandles(lux)
                Text(
                    text = when {
                        !hasMeasurement -> if (showFootCandles) "— fc" else "— lx"
                        showFootCandles -> "$fc fc"
                        else -> "$lux lx"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = zoneTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = activeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            color = activeColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = sourceBadge,
                style = MaterialTheme.typography.labelSmall,
                color = activeColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}
