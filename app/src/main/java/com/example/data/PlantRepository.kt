package com.example.data

import com.example.data.local.CareActionType
import com.example.data.local.CareLogEntity
import com.example.data.local.DiagnosisEntity
import com.example.data.local.HealthStatus
import com.example.data.local.LeafCoachDao
import com.example.data.local.PendingTriageDraftEntity
import com.example.data.local.PlantEntity
import com.example.data.local.PotMaterial
import com.example.data.local.RoomMicroclimateEntity
import com.example.data.local.SoilMix
import kotlinx.coroutines.flow.Flow

class PlantRepository(private val dao: LeafCoachDao) {

    val allPlants: Flow<List<PlantEntity>> = dao.observeAllPlants()
    val allDiagnoses: Flow<List<DiagnosisEntity>> = dao.observeAllDiagnoses()
    val recentCareLogs: Flow<List<CareLogEntity>> = dao.observeRecentCareLogs()
    val pendingDrafts: Flow<List<PendingTriageDraftEntity>> = dao.observePendingDrafts()
    val roomMicroclimates: Flow<List<RoomMicroclimateEntity>> = dao.observeRoomMicroclimates()

    fun observePlant(plantId: Long): Flow<PlantEntity?> = dao.observePlantById(plantId)
    fun observeCareLogs(plantId: Long): Flow<List<CareLogEntity>> = dao.observeCareLogsForPlant(plantId)
    fun observeDiagnosesForPlant(plantId: Long): Flow<List<DiagnosisEntity>> = dao.observeDiagnosesForPlant(plantId)

    suspend fun getPlantById(plantId: Long): PlantEntity? = dao.getPlantById(plantId)
    suspend fun getAllPlantsSnapshot(): List<PlantEntity> = dao.getAllPlantsSnapshot()
    suspend fun findPlantByNfcTag(tagId: String): PlantEntity? = dao.findPlantByNfcTag(tagId)
    suspend fun getRoomMicroclimate(roomName: String): RoomMicroclimateEntity? = dao.getRoomMicroclimate(roomName)

    suspend fun addPlant(
        name: String,
        species: String,
        roomLocation: String,
        potMaterial: PotMaterial,
        potDiameterInches: Int,
        hasDrainage: Boolean,
        soilMix: SoilMix,
        baseWaterDays: Int,
        daysSinceLastWatered: Int = 0,
        photoUri: String? = null,
        notes: String = ""
    ): Long {
        val cleanRoom = roomLocation.trim().ifBlank { "Living Room" }
        val microclimate = dao.getRoomMicroclimate(cleanRoom)
        val breakdown = CareScheduleEngine.calculateSchedule(
            baseWaterDays = baseWaterDays,
            potMaterial = potMaterial,
            potDiameterInches = potDiameterInches,
            hasDrainage = hasDrainage,
            soilMix = soilMix,
            lastLuxReading = null,
            learnedDriftDays = 0,
            microclimate = microclimate
        )
        val now = System.currentTimeMillis()
        val lastWatered = now - daysSinceLastWatered * CareScheduleEngine.DAY_MILLIS
        val nextCheck = lastWatered + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS

        val entity = PlantEntity(
            name = name.trim(),
            species = species.trim(),
            roomLocation = cleanRoom,
            potMaterial = potMaterial.name,
            potDiameterInches = potDiameterInches,
            hasDrainage = hasDrainage,
            soilMix = soilMix.name,
            baseWaterDays = baseWaterDays,
            learnedDriftDays = 0,
            computedIntervalDays = breakdown.computedDays,
            lastWateredAt = lastWatered,
            nextCheckAt = nextCheck,
            photoUri = photoUri,
            healthStatus = HealthStatus.THRIVING.name,
            notes = notes.trim(),
            createdAt = now
        )
        val newId = dao.insertPlant(entity)
        dao.insertCareLog(
            CareLogEntity(
                plantId = newId,
                actionType = CareActionType.NOTE.name,
                note = "Added to greenhouse (${potMaterial.label}, ${potDiameterInches}\" pot)"
            )
        )
        return newId
    }

    suspend fun logWatered(plant: PlantEntity): PlantEntity {
        val now = System.currentTimeMillis()
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val breakdown = CareScheduleEngine.calculateForPlant(plant, microclimate)
        val updated = plant.copy(
            computedIntervalDays = breakdown.computedDays,
            lastWateredAt = now,
            nextCheckAt = now + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
        )
        dao.updatePlant(updated)
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.WATERED.name,
                note = "Soil checked & watered. Next check in ${breakdown.computedDays}d.",
                timestamp = now
            )
        )
        return updated
    }

    /**
     * Check-Back Wedge: User felt the soil and it is still damp -> do NOT water!
     * Push next check back +3 days and gently calibrate learned interval (+1 day).
     */
    suspend fun logStillDamp(plant: PlantEntity): PlantEntity {
        val now = System.currentTimeMillis()
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val newDrift = (plant.learnedDriftDays + 1).coerceAtMost(7)
        val withDrift = plant.copy(learnedDriftDays = newDrift)
        val breakdown = CareScheduleEngine.calculateForPlant(withDrift, microclimate)
        val snoozedCheck = maxOf(now, plant.nextCheckAt) + 3L * CareScheduleEngine.DAY_MILLIS
        val updated = withDrift.copy(
            computedIntervalDays = breakdown.computedDays,
            nextCheckAt = snoozedCheck
        )
        dao.updatePlant(updated)
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.STILL_DAMP.name,
                deltaDays = 3,
                note = "Soil still damp — skipped watering, re-checking in 3d (cadence adjusted +1d).",
                timestamp = now
            )
        )
        return updated
    }

    /**
     * Check-Back Wedge: Soil dried earlier than expected -> water now and tighten learned interval (-2 days).
     */
    suspend fun logDryEarly(plant: PlantEntity): PlantEntity {
        val now = System.currentTimeMillis()
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val newDrift = (plant.learnedDriftDays - 2).coerceAtLeast(-6)
        val withDrift = plant.copy(learnedDriftDays = newDrift)
        val breakdown = CareScheduleEngine.calculateForPlant(withDrift, microclimate)
        val updated = withDrift.copy(
            computedIntervalDays = breakdown.computedDays,
            lastWateredAt = now,
            nextCheckAt = now + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
        )
        dao.updatePlant(updated)
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.DRY_EARLY.name,
                deltaDays = -2,
                note = "Dried out early — watered now and shortened check cadence to every ${breakdown.computedDays}d.",
                timestamp = now
            )
        )
        return updated
    }

    suspend fun logFertilized(plant: PlantEntity) {
        val now = System.currentTimeMillis()
        dao.updatePlant(plant.copy(lastFertilizedAt = now))
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.FERTILIZED.name,
                note = "Fed with fertilizer. Next growing-season feed in ~${plant.fertilizeIntervalDays}d.",
                timestamp = now
            )
        )
    }

    suspend fun logRepotted(plant: PlantEntity, newDiameterInches: Int? = null) {
        val now = System.currentTimeMillis()
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val candidate = plant.copy(
            potDiameterInches = newDiameterInches ?: plant.potDiameterInches,
            lastRepottedAt = now
        )
        val breakdown = CareScheduleEngine.calculateForPlant(candidate, microclimate)
        dao.updatePlant(
            candidate.copy(
                computedIntervalDays = breakdown.computedDays,
                nextCheckAt = candidate.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
            )
        )
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.REPOTTED.name,
                note = "Repotted in fresh mix (${candidate.potDiameterInches}\" pot). Next check in ~${candidate.repotIntervalMonths} months.",
                timestamp = now
            )
        )
    }

    suspend fun saveLightReading(plant: PlantEntity, lux: Int, zoneLabel: String) {
        val now = System.currentTimeMillis()
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val withLux = plant.copy(lastLuxReading = lux)
        val breakdown = CareScheduleEngine.calculateForPlant(withLux, microclimate)
        val updated = withLux.copy(
            computedIntervalDays = breakdown.computedDays,
            nextCheckAt = plant.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
        )
        dao.updatePlant(updated)
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.LIGHT_MEASURED.name,
                note = "Measured $lux lx ($zoneLabel). Recalculated cadence: every ${breakdown.computedDays}d.",
                timestamp = now
            )
        )
    }

    /**
     * Saves or updates a room's microclimate (ambient lux, dry radiator heat, or humidifier)
     * and recalibrates every plant assigned to that room automatically.
     */
    suspend fun saveRoomMicroclimate(
        roomName: String,
        measuredLux: Int? = null,
        luxZoneLabel: String? = null,
        hasRadiatorOrDryHeat: Boolean? = null,
        hasHumidifier: Boolean? = null
    ): Int {
        val cleanRoom = roomName.trim().ifBlank { "Living Room" }
        val existing = dao.getRoomMicroclimate(cleanRoom)
        val now = System.currentTimeMillis()
        val updatedRoom = RoomMicroclimateEntity(
            roomName = existing?.roomName ?: cleanRoom,
            measuredLux = measuredLux ?: existing?.measuredLux,
            luxZoneLabel = luxZoneLabel ?: existing?.luxZoneLabel,
            hasRadiatorOrDryHeat = hasRadiatorOrDryHeat ?: existing?.hasRadiatorOrDryHeat ?: false,
            hasHumidifier = hasHumidifier ?: existing?.hasHumidifier ?: false,
            updatedAt = now
        )
        dao.upsertRoomMicroclimate(updatedRoom)

        val allPlants = dao.getAllPlantsSnapshot()
        val matchingPlants = allPlants.filter {
            it.roomLocation.trim().equals(cleanRoom, ignoreCase = true)
        }
        matchingPlants.forEach { plant ->
            val withOptionalLux = if (measuredLux != null) plant.copy(lastLuxReading = measuredLux) else plant
            val breakdown = CareScheduleEngine.calculateForPlant(withOptionalLux, updatedRoom)
            dao.updatePlant(
                withOptionalLux.copy(
                    computedIntervalDays = breakdown.computedDays,
                    nextCheckAt = withOptionalLux.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
                )
            )
        }
        return matchingPlants.size
    }

    suspend fun bindNfcTag(plant: PlantEntity, tagId: String) {
        dao.updatePlant(plant.copy(nfcTagId = tagId))
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.NOTE.name,
                note = "Linked physical NFC pot tag ($tagId)."
            )
        )
    }

    suspend fun updatePlantHealthAndInterval(
        plant: PlantEntity,
        healthStatus: HealthStatus,
        recommendedBaseDays: Int?
    ): PlantEntity {
        val newBase = recommendedBaseDays?.coerceIn(2, 30) ?: plant.baseWaterDays
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val candidate = plant.copy(
            baseWaterDays = newBase,
            healthStatus = healthStatus.name
        )
        val breakdown = CareScheduleEngine.calculateForPlant(candidate, microclimate)
        val updated = candidate.copy(
            computedIntervalDays = breakdown.computedDays,
            nextCheckAt = plant.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
        )
        dao.updatePlant(updated)
        return updated
    }

    suspend fun updatePlant(plant: PlantEntity) {
        val microclimate = dao.getRoomMicroclimate(plant.roomLocation)
        val breakdown = CareScheduleEngine.calculateForPlant(plant, microclimate)
        dao.updatePlant(
            plant.copy(
                computedIntervalDays = breakdown.computedDays,
                nextCheckAt = plant.lastWateredAt + breakdown.computedDays * CareScheduleEngine.DAY_MILLIS
            )
        )
    }

    suspend fun deletePlant(plantId: Long) {
        dao.deleteCareLogsForPlant(plantId)
        dao.deletePendingDraftsForPlant(plantId)
        dao.unlinkDiagnosesForPlant(plantId)
        dao.deletePlantById(plantId)
    }

    suspend fun saveDiagnosis(diagnosis: DiagnosisEntity): Long {
        val id = dao.insertDiagnosis(diagnosis)
        if (diagnosis.plantId != null) {
            val plant = dao.getPlantById(diagnosis.plantId)
            if (plant != null) {
                val newHealth = when (diagnosis.severity.uppercase()) {
                    "HIGH" -> HealthStatus.NEEDS_CARE
                    "MODERATE" -> HealthStatus.WATCH
                    else -> if (diagnosis.category.equals("HEALTHY", ignoreCase = true)) {
                        HealthStatus.THRIVING
                    } else {
                        HealthStatus.WATCH
                    }
                }
                dao.updatePlant(plant.copy(healthStatus = newHealth.name))
                dao.insertCareLog(
                    CareLogEntity(
                        plantId = plant.id,
                        actionType = CareActionType.DIAGNOSED.name,
                        note = "AI Triage: ${diagnosis.primaryIssue} (${diagnosis.confidence})"
                    )
                )
            }
        }
        return id
    }

    suspend fun deleteDiagnosis(diagnosisId: Long) = dao.deleteDiagnosisById(diagnosisId)

    suspend fun savePendingDraft(draft: PendingTriageDraftEntity): Long = dao.insertPendingDraft(draft)

    suspend fun deletePendingDraft(draftId: Long) = dao.deletePendingDraftById(draftId)

    suspend fun logRecoveryCheck(
        plant: PlantEntity,
        verdict: String,
        summary: String,
        healthStatus: HealthStatus,
        recommendedIntervalDays: Int
    ) {
        updatePlantHealthAndInterval(
            plant = plant,
            healthStatus = healthStatus,
            recommendedBaseDays = recommendedIntervalDays
        )
        dao.insertCareLog(
            CareLogEntity(
                plantId = plant.id,
                actionType = CareActionType.RECOVERY_CHECK.name,
                note = "Recovery ($verdict): $summary"
            )
        )
    }
}
