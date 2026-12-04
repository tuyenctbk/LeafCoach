package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.BotanicalCatalog
import com.example.data.BotanicalSpecies
import com.example.data.CareScheduleEngine
import com.example.data.PetSafetyLevel
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import com.example.ui.components.AiTierBadgeChip
import com.example.ui.components.BotanicalSectionHeader
import com.example.ui.components.HealthStatusBadge
import com.example.ui.components.PetSafetyCard
import com.example.ui.components.PlantAvatarThumbnail
import com.example.ui.components.RoomMicroclimatesSection
import com.example.ui.theme.StatusThriving
import com.example.ui.theme.StatusUrgent
import com.example.ui.theme.StatusWatch
import com.example.util.ImageUtils
import com.example.viewmodel.SnapToAddUiState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun GardenScreen(
    plants: List<PlantEntity>,
    roomMicroclimates: List<RoomMicroclimateEntity> = emptyList(),
    onToggleRoomRadiator: (String, Boolean) -> Unit = { _, _ -> },
    onToggleRoomHumidifier: (String, Boolean) -> Unit = { _, _ -> },
    onOpenPlantDetail: (Long) -> Unit,
    onOpenAddPlant: (BotanicalSpecies?) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterMode by rememberSaveable { mutableStateOf("ALL") }
    var selectedRoomFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val filteredPlants = remember(plants, searchQuery, filterMode, selectedRoomFilter) {
        plants.filter { plant ->
            val matchesQuery = searchQuery.isBlank() ||
                plant.name.contains(searchQuery, ignoreCase = true) ||
                plant.species.contains(searchQuery, ignoreCase = true) ||
                plant.roomLocation.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (filterMode) {
                "WATCH" -> plant.healthStatus != "THRIVING"
                "PET_SAFE" -> BotanicalCatalog.lookupByQuery(plant.species)?.petSafety == PetSafetyLevel.PET_SAFE
                else -> true
            }

            val plantRoom = plant.roomLocation.trim().ifBlank { "Living Room" }
            val matchesRoom = selectedRoomFilter == null ||
                plantRoom.equals(selectedRoomFilter, ignoreCase = true)

            matchesQuery && matchesFilter && matchesRoom
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            BotanicalSectionHeader(
                title = stringResource(R.string.garden_title),
                subtitle = stringResource(R.string.garden_subtitle, plants.size),
                trailing = {
                    Button(
                        onClick = { onOpenAddPlant(null) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("garden_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_add))
                    }
                }
            )
        }

        if (plants.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.search_garden_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().testTag("garden_search_input")
                )
            }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    FilterChip(
                        selected = filterMode == "ALL",
                        onClick = { filterMode = "ALL" },
                        label = { Text(stringResource(R.string.filter_all, plants.size)) }
                    )
                    FilterChip(
                        selected = filterMode == "WATCH",
                        onClick = { filterMode = "WATCH" },
                        label = { Text(stringResource(R.string.filter_needs_care)) }
                    )
                    FilterChip(
                        selected = filterMode == "PET_SAFE",
                        onClick = { filterMode = "PET_SAFE" },
                        label = { Text(stringResource(R.string.filter_pet_safe)) }
                    )
                }
            }
            item {
                RoomMicroclimatesSection(
                    plants = plants,
                    microclimates = roomMicroclimates,
                    selectedRoomFilter = selectedRoomFilter,
                    onSelectRoomFilter = { selectedRoomFilter = it },
                    onToggleRadiator = onToggleRoomRadiator,
                    onToggleHumidifier = onToggleRoomHumidifier
                )
            }
        }

        if (filteredPlants.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (plants.isEmpty()) stringResource(R.string.empty_no_plants) else stringResource(R.string.empty_no_matches),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (plants.isEmpty()) {
                                stringResource(R.string.empty_add_hint)
                            } else {
                                stringResource(R.string.empty_clear_filter)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredPlants, key = { it.id }) { plant ->
                GardenPlantCard(
                    plant = plant,
                    onClick = { onOpenPlantDetail(plant.id) },
                    modifier = Modifier.animateItem()
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun GardenPlantCard(
    plant: PlantEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val potLabel = runCatching { PotMaterial.valueOf(plant.potMaterial).label }.getOrDefault("Ceramic")
    val soilLabel = runCatching { SoilMix.valueOf(plant.soilMix).label }.getOrDefault("Standard")
    val checkText = CareScheduleEngine.formatCheckStatus(plant.nextCheckAt)
    val speciesMatch = remember(plant.species) { BotanicalCatalog.lookupByQuery(plant.species) }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth().testTag("garden_plant_card_${plant.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlantAvatarThumbnail(
                photoUri = plant.photoUri,
                plantName = plant.name,
                size = 66.dp
            )
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = plant.name,
                        style = MaterialTheme.typography.titleLarge,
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
                Text(
                    text = "${plant.potDiameterInches}\" $potLabel · $soilLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "$checkText · ${plant.computedIntervalDays}d",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (speciesMatch != null) {
                        val (petColor, petLabel) = when (speciesMatch.petSafety) {
                            PetSafetyLevel.PET_SAFE -> StatusThriving to stringResource(R.string.pet_safe)
                            PetSafetyLevel.TOXIC_IRRITANT -> StatusWatch to stringResource(R.string.pet_toxic)
                            PetSafetyLevel.HIGHLY_TOXIC -> StatusUrgent to stringResource(R.string.pet_severe)
                            PetSafetyLevel.UNKNOWN -> MaterialTheme.colorScheme.outline to stringResource(R.string.pet_check)
                        }
                        Surface(
                            color = petColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Pets,
                                    contentDescription = petLabel,
                                    tint = petColor,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = petLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = petColor
                                )
                            }
                        }
                    }
                    if (plant.lastLuxReading != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.WbSunny,
                                contentDescription = "Measured light",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "${plant.lastLuxReading}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!plant.nfcTagId.isNullOrBlank()) {
                        Icon(
                            Icons.Filled.Nfc,
                            contentDescription = "NFC tag linked",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlantFormBottomSheet(
    existingPlant: PlantEntity? = null,
    prefillSpecies: BotanicalSpecies? = null,
    roomMicroclimates: List<RoomMicroclimateEntity> = emptyList(),
    snapToAddState: SnapToAddUiState = SnapToAddUiState.Idle,
    onSnapToAddPhoto: (Uri) -> Unit = {},
    onClearSnapToAdd: () -> Unit = {},
    onDismiss: () -> Unit,
    onSaveNew: (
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    onSaveEdit: (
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = existingPlant != null

    var name by remember(existingPlant, prefillSpecies) {
        mutableStateOf(existingPlant?.name ?: prefillSpecies?.commonName ?: "")
    }
    var nameAutoFilled by remember(existingPlant, prefillSpecies) {
        mutableStateOf(existingPlant == null)
    }
    var speciesText by remember(existingPlant, prefillSpecies) {
        mutableStateOf(existingPlant?.species ?: prefillSpecies?.commonName ?: "")
    }
    var roomLocation by remember(existingPlant) {
        mutableStateOf(existingPlant?.roomLocation ?: "")
    }
    var potMaterial by remember(existingPlant) {
        mutableStateOf(
            existingPlant?.let { runCatching { PotMaterial.valueOf(it.potMaterial) }.getOrNull() }
                ?: PotMaterial.TERRACOTTA
        )
    }
    var potDiameter by remember(existingPlant) {
        mutableIntStateOf(existingPlant?.potDiameterInches ?: 6)
    }
    var hasDrainage by remember(existingPlant) {
        mutableStateOf(existingPlant?.hasDrainage ?: true)
    }
    var soilMix by remember(existingPlant, prefillSpecies) {
        val suggested = existingPlant?.let { runCatching { SoilMix.valueOf(it.soilMix) }.getOrNull() }
            ?: when {
                prefillSpecies?.recommendedSoil?.contains("Aroid", true) == true -> SoilMix.AROID_CHUNKY
                prefillSpecies?.recommendedSoil?.contains("Cactus", true) == true -> SoilMix.SUCCULENT
                prefillSpecies?.recommendedSoil?.contains("Orchid", true) == true -> SoilMix.ORCHID_BARK
                prefillSpecies?.recommendedSoil?.contains("Peat", true) == true -> SoilMix.PEAT_HEAVY
                else -> SoilMix.STANDARD
            }
        mutableStateOf(suggested)
    }
    var baseWaterDays by remember(existingPlant, prefillSpecies) {
        mutableIntStateOf(existingPlant?.baseWaterDays ?: prefillSpecies?.baseWaterDays ?: 8)
    }
    var daysSinceLastWatered by remember(existingPlant?.id, prefillSpecies?.id) { mutableIntStateOf(2) }
    var pickedPhotoUri by remember(existingPlant?.id, prefillSpecies?.id) { mutableStateOf<Uri?>(null) }
    var notes by remember(existingPlant) { mutableStateOf(existingPlant?.notes ?: "") }
    var isSaving by remember { mutableStateOf(false) }

    val matchedSpecies = remember(speciesText) { BotanicalCatalog.lookupByQuery(speciesText) }
    val filteredSuggestions = remember(speciesText) {
        if (speciesText.isBlank()) BotanicalCatalog.speciesList.take(12)
        else BotanicalCatalog.search(speciesText).take(8)
    }

    val matchedMicroclimate = remember(roomLocation, roomMicroclimates) {
        val cleanRoom = roomLocation.trim().ifBlank { context.getString(R.string.default_room_living) }
        roomMicroclimates.firstOrNull { it.roomName.trim().equals(cleanRoom, ignoreCase = true) }
    }

    val liveSchedule = remember(
        baseWaterDays,
        potMaterial,
        potDiameter,
        hasDrainage,
        soilMix,
        existingPlant,
        matchedMicroclimate
    ) {
        CareScheduleEngine.calculateSchedule(
            baseWaterDays = baseWaterDays,
            potMaterial = potMaterial,
            potDiameterInches = potDiameter,
            hasDrainage = hasDrainage,
            soilMix = soilMix,
            lastLuxReading = existingPlant?.lastLuxReading,
            learnedDriftDays = existingPlant?.learnedDriftDays ?: 0,
            microclimate = matchedMicroclimate
        )
    }

    var savedSnapPhotoUri by remember(existingPlant?.id, prefillSpecies?.id) { mutableStateOf<String?>(null) }
    var pendingSnapCameraUri by remember(existingPlant?.id, prefillSpecies?.id) { mutableStateOf<Uri?>(null) }
    var snapCameraDenied by remember { mutableStateOf(false) }

    LaunchedEffect(snapToAddState) {
        if (snapToAddState is SnapToAddUiState.Success) {
            val res = snapToAddState.result
            if (name.isBlank()) name = res.commonName
            speciesText = res.commonName
            potMaterial = res.estimatedPotMaterial
            potDiameter = res.estimatedPotDiameterInches
            soilMix = res.estimatedSoilMix
            baseWaterDays = res.recommendedBaseWaterDays
            if (notes.isBlank() && res.careNote.isNotBlank()) notes = res.careNote
            if (!snapToAddState.localPhotoUri.isNullOrBlank()) {
                savedSnapPhotoUri = snapToAddState.localPhotoUri
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            savedSnapPhotoUri = null
        }
    }

    val snapGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            onSnapToAddPhoto(uri)
        }
    }

    val snapCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingSnapCameraUri
        if (ok && uri != null) {
            pickedPhotoUri = uri
            onSnapToAddPhoto(uri)
        }
    }

    val snapCamPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            snapCameraDenied = false
            val uri = ImageUtils.createCameraPhotoUri(context)
            pendingSnapCameraUri = uri
            snapCameraLauncher.launch(uri)
        } else {
            snapCameraDenied = true
        }
    }

    fun launchSnapCamera() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            snapCameraDenied = false
            val uri = ImageUtils.createCameraPhotoUri(context)
            pendingSnapCameraUri = uri
            snapCameraLauncher.launch(uri)
        } else {
            snapCamPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            onClearSnapToAdd()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (existingPlant != null) stringResource(R.string.form_edit_title, existingPlant.name)
                else stringResource(R.string.form_add_title),
                style = MaterialTheme.typography.headlineMedium
            )

            // Snap-to-Add Magic Onboarding Card (Add mode only)
            if (!isEdit) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth().testTag("snap_to_add_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.snap_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = stringResource(R.string.snap_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { launchSnapCamera() },
                                enabled = snapToAddState !is SnapToAddUiState.Identifying,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("snap_to_add_camera_btn")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.snap_btn_camera))
                            }
                            OutlinedButton(
                                onClick = {
                                    snapGalleryPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = snapToAddState !is SnapToAddUiState.Identifying,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("snap_to_add_gallery_btn")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.snap_btn_gallery))
                            }
                        }

                        AnimatedVisibility(visible = snapCameraDenied) {
                            Text(
                                text = stringResource(R.string.snap_cam_denied),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        when (snapToAddState) {
                            is SnapToAddUiState.Identifying -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = stringResource(R.string.snap_identifying),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            is SnapToAddUiState.Success -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.snap_filled, snapToAddState.result.commonName),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = StatusThriving,
                                        modifier = Modifier.weight(1f)
                                    )
                                    AiTierBadgeChip(tier = snapToAddState.result.tierUsed)
                                }
                            }

                            is SnapToAddUiState.QuotaExhausted -> {
                                Text(
                                    text = snapToAddState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusWatch
                                )
                            }

                            is SnapToAddUiState.Error -> {
                                Text(
                                    text = snapToAddState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            SnapToAddUiState.Idle -> Unit
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PlantAvatarThumbnail(
                    photoUri = savedSnapPhotoUri ?: pickedPhotoUri?.toString() ?: existingPlant?.photoUri,
                    plantName = name.ifBlank { "Plant" },
                    size = 64.dp
                )
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("add_plant_photo_button")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (pickedPhotoUri == null && existingPlant?.photoUri == null) stringResource(R.string.btn_add_photo)
                        else stringResource(R.string.btn_change_photo)
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameAutoFilled = it.isBlank()
                },
                label = { Text(stringResource(R.string.label_nickname)) },
                placeholder = { Text(stringResource(R.string.hint_nickname)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("add_plant_name_input")
            )

            OutlinedTextField(
                value = speciesText,
                onValueChange = { speciesText = it },
                label = { Text(stringResource(R.string.label_species)) },
                placeholder = { Text(stringResource(R.string.hint_species)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("add_plant_species_input")
            )

            // Live Filtered Species Autocomplete Chips
            if (filteredSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredSuggestions.forEach { sp ->
                        FilterChip(
                            selected = speciesText.equals(sp.commonName, ignoreCase = true),
                            onClick = {
                                speciesText = sp.commonName
                                if (name.isBlank() || nameAutoFilled) {
                                    name = sp.commonName
                                    nameAutoFilled = true
                                }
                                baseWaterDays = sp.baseWaterDays
                                soilMix = when {
                                    sp.recommendedSoil.contains("Aroid", true) -> SoilMix.AROID_CHUNKY
                                    sp.recommendedSoil.contains("Cactus", true) -> SoilMix.SUCCULENT
                                    sp.recommendedSoil.contains("Orchid", true) -> SoilMix.ORCHID_BARK
                                    sp.recommendedSoil.contains("Peat", true) -> SoilMix.PEAT_HEAVY
                                    else -> SoilMix.STANDARD
                                }
                            },
                            label = { Text(sp.commonName) }
                        )
                    }
                }
            }

            if (speciesText.isNotBlank()) {
                PetSafetyCard(species = matchedSpecies, suspectedName = speciesText)
            }

            OutlinedTextField(
                value = roomLocation,
                onValueChange = { roomLocation = it },
                label = { Text(stringResource(R.string.label_room)) },
                placeholder = { Text(stringResource(R.string.hint_room)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("add_plant_room_input")
            )

            Text(stringResource(R.string.label_pot_material), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PotMaterial.entries.forEach { mat ->
                    FilterChip(
                        selected = potMaterial == mat,
                        onClick = { potMaterial = mat },
                        label = { Text(mat.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.label_drainage), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (hasDrainage) stringResource(R.string.drainage_yes_hint) else stringResource(R.string.drainage_no_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hasDrainage,
                    onCheckedChange = { hasDrainage = it },
                    modifier = Modifier.testTag("add_plant_drainage_switch")
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.label_pot_diameter), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.value_inches, potDiameter), style = MaterialTheme.typography.labelSmall)
                }
                Slider(
                    value = potDiameter.toFloat(),
                    onValueChange = { potDiameter = it.roundToInt() },
                    valueRange = 3f..14f
                )
            }

            Text(stringResource(R.string.label_soil_mix), style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoilMix.entries.forEach { mix ->
                    FilterChip(
                        selected = soilMix == mix,
                        onClick = { soilMix = mix },
                        label = { Text(mix.label) }
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.label_base_cadence), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.every_days, baseWaterDays), style = MaterialTheme.typography.labelSmall)
                }
                Slider(
                    value = baseWaterDays.toFloat(),
                    onValueChange = { baseWaterDays = it.roundToInt() },
                    valueRange = 2f..25f
                )
            }

            if (!isEdit) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.label_last_watered), style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (daysSinceLastWatered == 0) stringResource(R.string.value_today)
                            else stringResource(R.string.value_days_ago, daysSinceLastWatered),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Slider(
                        value = daysSinceLastWatered.toFloat(),
                        onValueChange = { daysSinceLastWatered = it.roundToInt() },
                        valueRange = 0f..21f
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.cadence_preview, liveSchedule.computedDays),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = stringResource(R.string.cadence_formula),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.label_notes)) },
                placeholder = { Text(stringResource(R.string.hint_notes)) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (name.isBlank() || isSaving) return@Button
                    isSaving = true
                    scope.launch {
                        val savedUri = savedSnapPhotoUri
                            ?: pickedPhotoUri?.let { ImageUtils.copyToAppStorage(context, it) }
                        val defaultRoom = context.getString(R.string.default_room_living)
                        if (existingPlant != null) {
                            onSaveEdit(
                                existingPlant,
                                name.trim(),
                                speciesText.trim().ifBlank { name.trim() },
                                roomLocation.trim().ifBlank { defaultRoom },
                                potMaterial,
                                potDiameter,
                                hasDrainage,
                                soilMix,
                                baseWaterDays,
                                savedUri,
                                notes.trim()
                            )
                        } else {
                            onSaveNew(
                                name.trim(),
                                speciesText.trim().ifBlank { name.trim() },
                                roomLocation.trim().ifBlank { defaultRoom },
                                potMaterial,
                                potDiameter,
                                hasDrainage,
                                soilMix,
                                baseWaterDays,
                                daysSinceLastWatered,
                                savedUri,
                                notes.trim()
                            )
                        }
                        onClearSnapToAdd()
                        isSaving = false
                    }
                },
                enabled = name.isNotBlank() && !isSaving,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("save_plant_button")
            ) {
                Text(
                    when {
                        isSaving -> stringResource(R.string.action_saving)
                        isEdit -> stringResource(R.string.action_save_changes)
                        else -> stringResource(R.string.btn_save_local)
                    }
                )
            }
        }
    }
}
