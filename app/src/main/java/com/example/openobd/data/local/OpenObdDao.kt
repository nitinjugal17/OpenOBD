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
}
