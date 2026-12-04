package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LeafCoachDao {
    @Query("SELECT * FROM plants ORDER BY nextCheckAt ASC")
    fun observeAllPlants(): Flow<List<PlantEntity>>

    @Query("SELECT * FROM plants WHERE id = :plantId")
    fun observePlantById(plantId: Long): Flow<PlantEntity?>

    @Query("SELECT * FROM plants WHERE id = :plantId")
    suspend fun getPlantById(plantId: Long): PlantEntity?

    @Query("SELECT * FROM plants WHERE nfcTagId = :tagId LIMIT 1")
    suspend fun findPlantByNfcTag(tagId: String): PlantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlant(plant: PlantEntity): Long

    @Update
    suspend fun updatePlant(plant: PlantEntity)

    @Query("DELETE FROM plants WHERE id = :plantId")
    suspend fun deletePlantById(plantId: Long)

    @Query("SELECT * FROM care_logs WHERE plantId = :plantId ORDER BY timestamp DESC")
    fun observeCareLogsForPlant(plantId: Long): Flow<List<CareLogEntity>>

    @Query("SELECT * FROM care_logs ORDER BY timestamp DESC LIMIT 25")
    fun observeRecentCareLogs(): Flow<List<CareLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCareLog(log: CareLogEntity)

    @Query("DELETE FROM care_logs WHERE plantId = :plantId")
    suspend fun deleteCareLogsForPlant(plantId: Long)

    @Query("SELECT * FROM diagnoses ORDER BY createdAt DESC")
    fun observeAllDiagnoses(): Flow<List<DiagnosisEntity>>

    @Query("SELECT * FROM diagnoses WHERE plantId = :plantId ORDER BY createdAt DESC")
    fun observeDiagnosesForPlant(plantId: Long): Flow<List<DiagnosisEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiagnosis(diagnosis: DiagnosisEntity): Long

    @Query("DELETE FROM diagnoses WHERE id = :diagnosisId")
    suspend fun deleteDiagnosisById(diagnosisId: Long)

    @Query("UPDATE diagnoses SET plantId = NULL WHERE plantId = :plantId")
    suspend fun unlinkDiagnosesForPlant(plantId: Long)

    @Query("SELECT * FROM pending_triage_drafts ORDER BY createdAt DESC")
    fun observePendingDrafts(): Flow<List<PendingTriageDraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingDraft(draft: PendingTriageDraftEntity): Long

    @Query("DELETE FROM pending_triage_drafts WHERE id = :draftId")
    suspend fun deletePendingDraftById(draftId: Long)

    @Query("DELETE FROM pending_triage_drafts WHERE plantId = :plantId")
    suspend fun deletePendingDraftsForPlant(plantId: Long)

    @Query("SELECT * FROM app_events ORDER BY timestamp DESC LIMIT 120")
    fun observeRecentAppEvents(): Flow<List<AppEventEntity>>

    @Query("SELECT COUNT(*) FROM app_events")
    suspend fun countAppEvents(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppEvent(event: AppEventEntity): Long

    @Query(
        """
        DELETE FROM app_events WHERE id NOT IN (
            SELECT id FROM app_events ORDER BY timestamp DESC LIMIT :keepCount
        )
        """
    )
    suspend fun pruneOldAppEvents(keepCount: Int = 400)

    @Query("SELECT * FROM plants ORDER BY nextCheckAt ASC")
    suspend fun getAllPlantsSnapshot(): List<PlantEntity>

    @Query("SELECT * FROM care_logs ORDER BY timestamp ASC")
    suspend fun getAllCareLogsSnapshot(): List<CareLogEntity>

    @Query("SELECT * FROM diagnoses ORDER BY createdAt ASC")
    suspend fun getAllDiagnosesSnapshot(): List<DiagnosisEntity>

    @Query("SELECT * FROM room_microclimates ORDER BY roomName ASC")
    fun observeRoomMicroclimates(): Flow<List<RoomMicroclimateEntity>>

    @Query("SELECT * FROM room_microclimates ORDER BY roomName ASC")
    suspend fun getAllRoomMicroclimatesSnapshot(): List<RoomMicroclimateEntity>

    @Query("SELECT * FROM room_microclimates WHERE LOWER(TRIM(roomName)) = LOWER(TRIM(:roomName)) LIMIT 1")
    suspend fun getRoomMicroclimate(roomName: String): RoomMicroclimateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRoomMicroclimate(microclimate: RoomMicroclimateEntity)

    @Query("DELETE FROM room_microclimates WHERE roomName = :roomName")
    suspend fun deleteRoomMicroclimate(roomName: String)

    @Query("DELETE FROM plants")
    suspend fun deleteAllPlants()

    @Query("DELETE FROM care_logs")
    suspend fun deleteAllCareLogs()

    @Query("DELETE FROM diagnoses")
    suspend fun deleteAllDiagnoses()

    @Query("DELETE FROM room_microclimates")
    suspend fun deleteAllRoomMicroclimates()

    @Query("DELETE FROM app_events")
    suspend fun clearAppEvents()
}
