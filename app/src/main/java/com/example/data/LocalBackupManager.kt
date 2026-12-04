package com.example.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.data.local.CareLogEntity
import com.example.data.local.DiagnosisEntity
import com.example.data.local.LeafCoachDatabase
import com.example.data.local.PlantEntity
import com.example.data.local.RoomMicroclimateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupExportSummary(
    val plantCount: Int,
    val careLogCount: Int,
    val diagnosisCount: Int,
    val roomCount: Int,
    val exportedAtMillis: Long
)

data class BackupImportSummary(
    val plantCount: Int,
    val careLogCount: Int,
    val diagnosisCount: Int,
    val roomCount: Int,
    val replacedExisting: Boolean
)

/**
 * Zero-permission Storage Access Framework (SAF) local JSON backup & restore engine.
 * Preserves plants, care timelines, AI diagnoses, and room microclimates across device switches
 * with zero cloud hosting cost.
 */
object LocalBackupManager {

    private const val PREFS_NAME = "leafcoach_backup_prefs"
    private const val KEY_LAST_BACKUP_AT = "last_backup_at"
    private const val SCHEMA_VERSION = 1

    fun suggestedBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        return "leafcoach-backup-$dateStr.json"
    }

    fun getLastBackupTimestamp(context: Context): Long? {
        val ts = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_BACKUP_AT, 0L)
        return ts.takeIf { it > 0L }
    }

    private fun saveLastBackupTimestamp(context: Context, timestamp: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_BACKUP_AT, timestamp)
            .apply()
    }

    suspend fun exportToUri(
        context: Context,
        database: LeafCoachDatabase,
        destinationUri: Uri
    ): BackupExportSummary = withContext(Dispatchers.IO) {
        val dao = database.dao()
        val plants = dao.getAllPlantsSnapshot()
        val careLogs = dao.getAllCareLogsSnapshot()
        val diagnoses = dao.getAllDiagnosesSnapshot()
        val rooms = dao.getAllRoomMicroclimatesSnapshot()
        val now = System.currentTimeMillis()

        val root = JSONObject().apply {
            put("app", "LeafCoach")
            put("schemaVersion", SCHEMA_VERSION)
            put("appVersionName", BuildConfig.VERSION_NAME)
            put("exportedAt", now)
            put("plants", JSONArray().apply {
                plants.forEach { p ->
                    put(
                        JSONObject().apply {
                            put("id", p.id)
                            put("name", p.name)
                            put("species", p.species)
                            put("roomLocation", p.roomLocation)
                            put("potMaterial", p.potMaterial)
                            put("potDiameterInches", p.potDiameterInches)
                            put("hasDrainage", p.hasDrainage)
                            put("soilMix", p.soilMix)
                            put("baseWaterDays", p.baseWaterDays)
                            put("learnedDriftDays", p.learnedDriftDays)
                            put("computedIntervalDays", p.computedIntervalDays)
                            put("lastWateredAt", p.lastWateredAt)
                            put("nextCheckAt", p.nextCheckAt)
                            if (p.lastLuxReading != null) put("lastLuxReading", p.lastLuxReading)
                            if (p.photoUri != null) put("photoUri", p.photoUri)
                            if (p.nfcTagId != null) put("nfcTagId", p.nfcTagId)
                            put("healthStatus", p.healthStatus)
                            put("notes", p.notes)
                            if (p.lastFertilizedAt != null) put("lastFertilizedAt", p.lastFertilizedAt)
                            put("fertilizeIntervalDays", p.fertilizeIntervalDays)
                            if (p.lastRepottedAt != null) put("lastRepottedAt", p.lastRepottedAt)
                            put("repotIntervalMonths", p.repotIntervalMonths)
                            put("createdAt", p.createdAt)
                        }
                    )
                }
            })
            put("careLogs", JSONArray().apply {
                careLogs.forEach { log ->
                    put(
                        JSONObject().apply {
                            put("plantId", log.plantId)
                            put("actionType", log.actionType)
                            put("deltaDays", log.deltaDays)
                            put("note", log.note)
                            put("timestamp", log.timestamp)
                        }
                    )
                }
            })
            put("diagnoses", JSONArray().apply {
                diagnoses.forEach { d ->
                    put(
                        JSONObject().apply {
                            if (d.plantId != null) put("plantId", d.plantId)
                            put("plantName", d.plantName)
                            put("suspectedSpecies", d.suspectedSpecies)
                            put("primaryIssue", d.primaryIssue)
                            put("category", d.category)
                            put("confidence", d.confidence)
                            put("severity", d.severity)
                            put("whyItHappened", d.whyItHappened)
                            put("immediateStepsSerialized", d.immediateStepsSerialized)
                            put("preventionTip", d.preventionTip)
                            put("recommendedIntervalDays", d.recommendedIntervalDays)
                            put("soilState", d.soilState)
                            put("drainageState", d.drainageState)
                            if (d.photoUri != null) put("photoUri", d.photoUri)
                            put("createdAt", d.createdAt)
                        }
                    )
                }
            })
            put("roomMicroclimates", JSONArray().apply {
                rooms.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("roomName", r.roomName)
                            if (r.measuredLux != null) put("measuredLux", r.measuredLux)
                            if (r.luxZoneLabel != null) put("luxZoneLabel", r.luxZoneLabel)
                            put("hasRadiatorOrDryHeat", r.hasRadiatorOrDryHeat)
                            put("hasHumidifier", r.hasHumidifier)
                            put("updatedAt", r.updatedAt)
                        }
                    )
                }
            })
        }

        val jsonText = root.toString(2)
        context.contentResolver.openOutputStream(destinationUri, "wt")?.use { out ->
            out.write(jsonText.toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Could not open backup destination for writing.")

        saveLastBackupTimestamp(context, now)
        BackupExportSummary(
            plantCount = plants.size,
            careLogCount = careLogs.size,
            diagnosisCount = diagnoses.size,
            roomCount = rooms.size,
            exportedAtMillis = now
        )
    }

    suspend fun importFromUri(
        context: Context,
        database: LeafCoachDatabase,
        sourceUri: Uri,
        replaceExisting: Boolean
    ): BackupImportSummary = withContext(Dispatchers.IO) {
        val rawJson = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: throw IllegalStateException("Could not read selected backup file.")

        if (rawJson.isBlank()) {
            throw IllegalArgumentException("Selected backup file is empty.")
        }

        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            throw IllegalArgumentException("File is not a valid LeafCoach JSON backup.")
        }

        if (root.optString("app") != "LeafCoach" && !root.has("plants")) {
            throw IllegalArgumentException("This JSON file does not appear to be a LeafCoach backup.")
        }

        val plantsJson = root.optJSONArray("plants") ?: JSONArray()
        val careLogsJson = root.optJSONArray("careLogs") ?: JSONArray()
        val diagnosesJson = root.optJSONArray("diagnoses") ?: JSONArray()
        val roomsJson = root.optJSONArray("roomMicroclimates") ?: JSONArray()

        val dao = database.dao()
        var importedPlants = 0
        var importedLogs = 0
        var importedDiagnoses = 0
        var importedRooms = 0

        database.withTransaction {
            if (replaceExisting) {
                dao.deleteAllCareLogs()
                dao.deleteAllDiagnoses()
                dao.deleteAllPlants()
                dao.deleteAllRoomMicroclimates()
            }

            // 1. Restore room microclimates
            for (i in 0 until roomsJson.length()) {
                val obj = roomsJson.optJSONObject(i) ?: continue
                val roomName = obj.optString("roomName").trim()
                if (roomName.isEmpty()) continue
                dao.upsertRoomMicroclimate(
                    RoomMicroclimateEntity(
                        roomName = roomName,
                        measuredLux = obj.optNullableInt("measuredLux"),
                        luxZoneLabel = obj.optNullableString("luxZoneLabel"),
                        hasRadiatorOrDryHeat = obj.optBoolean("hasRadiatorOrDryHeat", false),
                        hasHumidifier = obj.optBoolean("hasHumidifier", false),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                importedRooms++
            }

            // 2. Restore plants and build oldId -> newId mapping so care logs/diagnoses stay linked
            val plantIdMap = mutableMapOf<Long, Long>()
            val now = System.currentTimeMillis()
            for (i in 0 until plantsJson.length()) {
                val obj = plantsJson.optJSONObject(i) ?: continue
                val oldId = obj.optLong("id", -1L)
                val name = obj.optString("name").trim()
                if (name.isEmpty()) continue

                val entity = PlantEntity(
                    id = 0L,
                    name = name,
                    species = obj.optString("species", name).trim(),
                    roomLocation = obj.optString("roomLocation", "Living Room").trim().ifBlank { "Living Room" },
                    potMaterial = obj.optString("potMaterial", "CERAMIC"),
                    potDiameterInches = obj.optInt("potDiameterInches", 6).coerceIn(2, 24),
                    hasDrainage = obj.optBoolean("hasDrainage", true),
                    soilMix = obj.optString("soilMix", "STANDARD"),
                    baseWaterDays = obj.optInt("baseWaterDays", 8).coerceIn(2, 35),
                    learnedDriftDays = obj.optInt("learnedDriftDays", 0).coerceIn(-5, 7),
                    computedIntervalDays = obj.optInt("computedIntervalDays", 8).coerceIn(2, 35),
                    lastWateredAt = obj.optLong("lastWateredAt", now),
                    nextCheckAt = obj.optLong("nextCheckAt", now + 8L * CareScheduleEngine.DAY_MILLIS),
                    lastLuxReading = obj.optNullableInt("lastLuxReading"),
                    photoUri = obj.optNullableString("photoUri"),
                    nfcTagId = obj.optNullableString("nfcTagId"),
                    healthStatus = obj.optString("healthStatus", "THRIVING"),
                    notes = obj.optString("notes", ""),
                    lastFertilizedAt = obj.optNullableLong("lastFertilizedAt"),
                    fertilizeIntervalDays = obj.optInt("fertilizeIntervalDays", 30).coerceIn(14, 90),
                    lastRepottedAt = obj.optNullableLong("lastRepottedAt"),
                    repotIntervalMonths = obj.optInt("repotIntervalMonths", 18).coerceIn(6, 48),
                    createdAt = obj.optLong("createdAt", now)
                )
                val newId = dao.insertPlant(entity)
                if (oldId > 0L) {
                    plantIdMap[oldId] = newId
                }
                importedPlants++
            }

            // 3. Restore care logs linked to remapped plants
            for (i in 0 until careLogsJson.length()) {
                val obj = careLogsJson.optJSONObject(i) ?: continue
                val oldPlantId = obj.optLong("plantId", -1L)
                val mappedPlantId = plantIdMap[oldPlantId] ?: continue
                dao.insertCareLog(
                    CareLogEntity(
                        id = 0L,
                        plantId = mappedPlantId,
                        actionType = obj.optString("actionType", "NOTE"),
                        deltaDays = obj.optInt("deltaDays", 0),
                        note = obj.optString("note", ""),
                        timestamp = obj.optLong("timestamp", now)
                    )
                )
                importedLogs++
            }

            // 4. Restore diagnoses linked to remapped plants (or standalone)
            for (i in 0 until diagnosesJson.length()) {
                val obj = diagnosesJson.optJSONObject(i) ?: continue
                val oldPlantId = obj.optNullableLong("plantId")
                val mappedPlantId = oldPlantId?.let { plantIdMap[it] }
                dao.insertDiagnosis(
                    DiagnosisEntity(
                        id = 0L,
                        plantId = mappedPlantId,
                        plantName = obj.optString("plantName", "Houseplant"),
                        suspectedSpecies = obj.optString("suspectedSpecies", "Houseplant"),
                        primaryIssue = obj.optString("primaryIssue", "Diagnosis"),
                        category = obj.optString("category", "OTHER"),
                        confidence = obj.optString("confidence", "MEDIUM"),
                        severity = obj.optString("severity", "LOW"),
                        whyItHappened = obj.optString("whyItHappened", ""),
                        immediateStepsSerialized = obj.optString("immediateStepsSerialized", ""),
                        preventionTip = obj.optString("preventionTip", ""),
                        recommendedIntervalDays = obj.optInt("recommendedIntervalDays", 8),
                        soilState = obj.optString("soilState", "SLIGHTLY_DAMP"),
                        drainageState = obj.optString("drainageState", "Has drainage"),
                        photoUri = obj.optNullableString("photoUri"),
                        createdAt = obj.optLong("createdAt", now)
                    )
                )
                importedDiagnoses++
            }
        }

        BackupImportSummary(
            plantCount = importedPlants,
            careLogCount = importedLogs,
            diagnosisCount = importedDiagnoses,
            roomCount = importedRooms,
            replacedExisting = replaceExisting
        )
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() }
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getInt(key) }.getOrNull()
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getLong(key) }.getOrNull()
    }
}
