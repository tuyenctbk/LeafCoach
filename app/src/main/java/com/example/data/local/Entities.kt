package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PotMaterial(val label: String, val multiplier: Double, val explanation: String) {
    TERRACOTTA("Terracotta Clay", 0.82, "Porous clay wicks moisture out faster (-18%)"),
    CERAMIC("Glazed Ceramic", 1.00, "Balanced moisture retention (baseline)"),
    PLASTIC("Plastic / Nursery", 1.15, "Non-porous walls retain moisture longer (+15%)"),
    SELF_WATERING("Self-Watering", 1.35, "Built-in reservoir extends check window (+35%)")
}

enum class SoilMix(val label: String, val multiplier: Double, val explanation: String) {
    AROID_CHUNKY("Chunky Aroid Mix", 0.88, "Bark & perlite drain quickly (-12%)"),
    STANDARD("Standard Potting", 1.00, "Standard indoor potting mix (baseline)"),
    SUCCULENT("Cactus & Succulent", 0.85, "Gritty sandy mix dries fast (-15%)"),
    ORCHID_BARK("Orchid Bark", 0.80, "Coarse bark aerates rapidly (-20%)"),
    PEAT_HEAVY("Moisture-Retentive Peat", 1.15, "Dense peat/coir stays damp longer (+15%)")
}

enum class HealthStatus(val label: String) {
    THRIVING("Thriving"),
    WATCH("Keep Watch"),
    NEEDS_CARE("Needs Care")
}

enum class SoilMoistureState(val label: String) {
    BONE_DRY("Bone Dry"),
    SLIGHTLY_DAMP("Slightly Damp"),
    SOGGY_WET("Soggy & Wet")
}

enum class CareActionType(val label: String) {
    WATERED("Watered"),
    STILL_DAMP("Still Damp (+3d)"),
    DRY_EARLY("Dry Early (-2d)"),
    FERTILIZED("Fertilized"),
    REPOTTED("Repotted"),
    LIGHT_MEASURED("Light Measured"),
    DIAGNOSED("AI Diagnosis"),
    RECOVERY_CHECK("Recovery Check"),
    NOTE("Care Note")
}

@Entity(tableName = "plants")
data class PlantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val species: String,
    val roomLocation: String,
    val potMaterial: String = PotMaterial.CERAMIC.name,
    val potDiameterInches: Int = 6,
    val hasDrainage: Boolean = true,
    val soilMix: String = SoilMix.STANDARD.name,
    val baseWaterDays: Int = 8,
    val learnedDriftDays: Int = 0,
    val computedIntervalDays: Int = 8,
    val lastWateredAt: Long = System.currentTimeMillis(),
    val nextCheckAt: Long = System.currentTimeMillis() + 8L * 86_400_000L,
    val lastLuxReading: Int? = null,
    val photoUri: String? = null,
    val nfcTagId: String? = null,
    val healthStatus: String = HealthStatus.THRIVING.name,
    val notes: String = "",
    val lastFertilizedAt: Long? = null,
    val fertilizeIntervalDays: Int = 30,
    val lastRepottedAt: Long? = null,
    val repotIntervalMonths: Int = 18,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "room_microclimates")
data class RoomMicroclimateEntity(
    @PrimaryKey val roomName: String,
    val measuredLux: Int? = null,
    val luxZoneLabel: String? = null,
    val hasRadiatorOrDryHeat: Boolean = false,
    val hasHumidifier: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "care_logs")
data class CareLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long,
    val actionType: String,
    val deltaDays: Int = 0,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "diagnoses")
data class DiagnosisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long? = null,
    val plantName: String,
    val suspectedSpecies: String,
    val primaryIssue: String,
    val category: String,
    val confidence: String,
    val severity: String,
    val whyItHappened: String,
    val immediateStepsSerialized: String,
    val preventionTip: String,
    val recommendedIntervalDays: Int,
    val soilState: String,
    val drainageState: String,
    val photoUri: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_triage_drafts")
data class PendingTriageDraftEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plantId: Long? = null,
    val plantName: String,
    val leafPhotoUri: String,
    val potPhotoUri: String? = null,
    val soilState: String,
    val hasDrainage: Boolean,
    val potMaterial: String,
    val soilMix: String,
    val daysSinceLastWater: Int,
    val symptomsCsv: String = "",
    val customNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "app_events")
data class AppEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventName: String,
    val category: String,
    val metadata: String = "",
    val sessionId: String = "",
    val appVersionCode: Int = 1,
    val timestamp: Long = System.currentTimeMillis()
)
