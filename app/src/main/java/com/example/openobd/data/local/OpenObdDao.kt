package com.example.openobd.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OpenObdDao {
    // --- Scan History ---
    @Query("SELECT * FROM scan_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeScanHistory(): Flow<List<ScanHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(scan: ScanHistoryEntity): Long

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun deleteScan(id: Long)

    @Query("DELETE FROM scan_history")
    suspend fun clearScanHistory()

    // --- AI Chat History ---
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAtMs DESC")
    fun observeChatSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET updatedAtMs = :updatedAtMs, backendLabel = :backendLabel WHERE id = :sessionId")
    suspend fun touchChatSession(sessionId: Long, updatedAtMs: Long, backendLabel: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET checklistJson = :checklistJson WHERE id = :messageId")
    suspend fun updateMessageChecklist(messageId: Long, checklistJson: String)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteChatSession(sessionId: Long)

    // --- Vehicle Profile ---
    @Query("SELECT * FROM vehicle_profile WHERE id = 1 LIMIT 1")
    fun observeVehicleProfile(): Flow<VehicleProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVehicleProfile(profile: VehicleProfileEntity)

    // --- Technical Manuals ---
    @Query("SELECT * FROM manual_documents ORDER BY importedAtMs DESC")
    fun observeManualDocuments(): Flow<List<ManualDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManualDocument(doc: ManualDocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManualChunks(chunks: List<ManualChunkEntity>)

    @androidx.room.Transaction
    suspend fun insertManualWithChunks(
        doc: ManualDocumentEntity,
        chunksBuilder: (Long) -> List<ManualChunkEntity>,
    ): Long {
        val docId = insertManualDocument(doc)
        val chunks = chunksBuilder(docId)
        chunks.chunked(500).forEach { batch ->
            insertManualChunks(batch)
        }
        return docId
    }

    @Query("SELECT * FROM manual_chunks")
    suspend fun getAllManualChunks(): List<ManualChunkEntity>

    @Query("SELECT * FROM manual_chunks WHERE documentId = :docId ORDER BY pageNumber ASC, id ASC")
    suspend fun getChunksForDocument(docId: Long): List<ManualChunkEntity>

    @Query("DELETE FROM manual_documents WHERE id = :docId")
    suspend fun deleteManualDocument(docId: Long)

    // --- Drag Timing Runs ---
    @Query("SELECT * FROM drag_runs ORDER BY timestampMs DESC LIMIT 100")
    fun observeDragRuns(): Flow<List<DragRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDragRun(run: DragRunEntity): Long

    @Query("DELETE FROM drag_runs WHERE id = :runId")
    suspend fun deleteDragRun(runId: Long)

    @Query("DELETE FROM drag_runs")
    suspend fun clearDragRuns()

    // --- Battery Tester History ---
    @Query("SELECT * FROM battery_tests ORDER BY timestampMs DESC LIMIT 200")
    fun observeBatteryTests(): Flow<List<BatteryTestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBatteryTest(test: BatteryTestEntity): Long

    @Query("DELETE FROM battery_tests WHERE id = :testId")
    suspend fun deleteBatteryTest(testId: Long)

    @Query("DELETE FROM battery_tests")
    suspend fun clearBatteryTests()

    // --- Saved External AI Research Results ---
    @Query("SELECT * FROM external_ai_results ORDER BY timestampMs DESC LIMIT 200")
    fun observeExternalAiResults(): Flow<List<ExternalAiResultEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExternalAiResult(entity: ExternalAiResultEntity): Long

    @Query("UPDATE external_ai_results SET checkedStepsJson = :checkedStepsJson WHERE id = :id")
    suspend fun updateExternalAiChecklist(id: Long, checkedStepsJson: String)

    @Query("DELETE FROM external_ai_results WHERE id = :id")
    suspend fun deleteExternalAiResult(id: Long)

    @Query("DELETE FROM external_ai_results")
    suspend fun clearExternalAiResults()

    // --- Custom Manufacturer OBD-II PIDs ---
    @Query("SELECT * FROM custom_pids ORDER BY createdAtMs ASC, id ASC")
    fun observeCustomPids(): Flow<List<CustomPidEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomPid(entity: CustomPidEntity): Long

    @Query("UPDATE custom_pids SET enabled = :enabled WHERE id = :id")
    suspend fun setCustomPidEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM custom_pids WHERE id = :id")
    suspend fun deleteCustomPid(id: Long)

    @Query("DELETE FROM custom_pids")
    suspend fun clearCustomPids()

    // --- Multi-Trip Vehicle Vital Snapshots ---
    @Query("SELECT * FROM vital_trips ORDER BY startedAtMs DESC LIMIT 200")
    fun observeVitalTrips(): Flow<List<VitalTripEntity>>

    @Query("SELECT * FROM vital_trips ORDER BY startedAtMs DESC LIMIT 200")
    suspend fun getAllVitalTrips(): List<VitalTripEntity>

    @Query("SELECT * FROM vital_trips WHERE id = :tripId LIMIT 1")
    suspend fun getVitalTripById(tripId: Long): VitalTripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVitalTrip(trip: VitalTripEntity): Long

    @androidx.room.Update
    suspend fun updateVitalTrip(trip: VitalTripEntity)

    @Query("DELETE FROM vital_trips WHERE id = :tripId")
    suspend fun deleteVitalTrip(tripId: Long)

    @Query("DELETE FROM vital_trips")
    suspend fun clearAllVitalTrips()

    @Query("SELECT * FROM vital_snapshots WHERE tripId = :tripId ORDER BY timestampMs ASC")
    fun observeSnapshotsForTrip(tripId: Long): Flow<List<VitalSnapshotEntity>>

    @Query("SELECT * FROM vital_snapshots WHERE tripId = :tripId ORDER BY timestampMs ASC")
    suspend fun getSnapshotsForTrip(tripId: Long): List<VitalSnapshotEntity>

    @Query("SELECT * FROM vital_snapshots ORDER BY timestampMs ASC")
    suspend fun getAllVitalSnapshots(): List<VitalSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVitalSnapshot(snapshot: VitalSnapshotEntity): Long

    @Query("SELECT COUNT(*) FROM vital_snapshots")
    suspend fun countVitalSnapshots(): Int

    @Query("SELECT COUNT(*) FROM vital_trips")
    suspend fun countVitalTrips(): Int

    @Query("SELECT COALESCE(SUM(payloadBytes), 0) FROM vital_snapshots")
    suspend fun sumVitalSnapshotBytes(): Long

    @Query("SELECT COALESCE(SUM(estimatedBytes), 0) FROM vital_trips")
    suspend fun sumVitalTripBytes(): Long

    @Query("SELECT MIN(timestampMs) FROM vital_snapshots")
    suspend fun getOldestVitalSnapshotTimestamp(): Long?

    @Query("SELECT MAX(timestampMs) FROM vital_snapshots")
    suspend fun getNewestVitalSnapshotTimestamp(): Long?

    @Query("DELETE FROM vital_snapshots WHERE id IN (SELECT id FROM vital_snapshots ORDER BY timestampMs ASC LIMIT :deleteCount)")
    suspend fun deleteOldestVitalSnapshots(deleteCount: Int)

    @Query("DELETE FROM vital_trips WHERE id IN (SELECT id FROM vital_trips WHERE endedAtMs IS NOT NULL ORDER BY startedAtMs ASC LIMIT :deleteCount)")
    suspend fun deleteOldestCompletedVitalTrips(deleteCount: Int)

    @Query("SELECT vehicleKey, COUNT(*) AS snapCount, COALESCE(SUM(payloadBytes), 0) AS snapBytes FROM vital_snapshots GROUP BY vehicleKey")
    suspend fun getVitalSnapshotUsageByVehicle(): List<VehicleVitalUsageRow>

    @Query("DELETE FROM vital_trips WHERE endedAtMs IS NOT NULL AND (sampleCount = 0 OR NOT EXISTS (SELECT 1 FROM vital_snapshots s WHERE s.tripId = vital_trips.id))")
    suspend fun deleteEmptyCompletedVitalTrips()

    // --- Electrical Crank Breakout Events & Trip Amp Summaries ---
    @Query("SELECT * FROM electrical_crank_events ORDER BY startedAtMs DESC LIMIT 200")
    fun observeElectricalCrankEvents(): Flow<List<ElectricalCrankEventEntity>>

    @Query("SELECT * FROM electrical_crank_events ORDER BY startedAtMs DESC LIMIT 200")
    suspend fun getAllElectricalCrankEvents(): List<ElectricalCrankEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertElectricalCrankEvent(event: ElectricalCrankEventEntity): Long

    @Query("DELETE FROM electrical_crank_events WHERE id = :id")
    suspend fun deleteElectricalCrankEvent(id: Long)

    @Query("DELETE FROM electrical_crank_events")
    suspend fun clearElectricalCrankEvents()

    @Query("DELETE FROM electrical_crank_events WHERE id NOT IN (SELECT id FROM electrical_crank_events ORDER BY startedAtMs DESC LIMIT :keep)")
    suspend fun trimElectricalCrankEvents(keep: Int)

    @Query("SELECT * FROM electrical_trip_summaries ORDER BY startedAtMs DESC LIMIT 200")
    fun observeElectricalTripSummaries(): Flow<List<ElectricalTripSummaryEntity>>

    @Query("SELECT * FROM electrical_trip_summaries ORDER BY startedAtMs DESC LIMIT 200")
    suspend fun getAllElectricalTripSummaries(): List<ElectricalTripSummaryEntity>

    @Query("SELECT * FROM electrical_trip_summaries WHERE sessionKey = :sessionKey LIMIT 1")
    suspend fun getElectricalTripSummaryByKey(sessionKey: String): ElectricalTripSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertElectricalTripSummary(summary: ElectricalTripSummaryEntity): Long

    @Query("DELETE FROM electrical_trip_summaries WHERE id = :id")
    suspend fun deleteElectricalTripSummary(id: Long)

    @Query("DELETE FROM electrical_trip_summaries")
    suspend fun clearElectricalTripSummaries()

    @Query("DELETE FROM electrical_trip_summaries WHERE id NOT IN (SELECT id FROM electrical_trip_summaries ORDER BY startedAtMs DESC LIMIT :keep)")
    suspend fun trimElectricalTripSummaries(keep: Int)
}

data class VehicleVitalUsageRow(
    val vehicleKey: String,
    val snapCount: Int,
    val snapBytes: Long,
)
