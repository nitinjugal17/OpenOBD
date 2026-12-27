package com.example.openobd.data.local

import com.example.openobd.domain.ai.ExternalAiParsedResult
import com.example.openobd.domain.ai.ExternalAiSavedResult
import com.example.openobd.domain.ai.PartIdentificationResult
import com.example.openobd.domain.ai.RepairChecklistStep
import com.example.openobd.domain.anomaly.AnomalyAlert
import com.example.openobd.domain.anomaly.TelemetryTrendSummary
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.battery.BatteryChemistry
import com.example.openobd.domain.battery.BatteryOverallVerdict
import com.example.openobd.domain.battery.BatteryProtocolKind
import com.example.openobd.domain.battery.BatteryRatingStandard
import com.example.openobd.domain.battery.BatteryTestType
import com.example.openobd.domain.battery.SavedBatteryTest
import com.example.openobd.domain.drag.DragRunSnapshot
import com.example.openobd.domain.drag.SavedDragRun
import com.example.openobd.domain.drag.SpeedSourceMode
import com.example.openobd.domain.manual.ImportedManualPayload
import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.ManualCitation
import com.example.openobd.domain.manual.ManualDocumentInfo
import com.example.openobd.domain.manual.OfficialWebCitation
import com.example.openobd.domain.manual.VehicleProfile
import com.example.openobd.domain.obd.CustomPidDefinition
import com.example.openobd.domain.obd.CustomPidProtocolParser
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class UiChatMessage(
    val id: Long,
    val sessionId: Long,
    val role: String,
    val content: String,
    val backendLabel: String,
    val attachedImagePath: String?,
    val manualCitations: List<ManualCitation>,
    val webCitations: List<OfficialWebCitation>,
    val checklistSteps: List<RepairChecklistStep>,
    val partIdentification: PartIdentificationResult? = null,
    val warningBanner: String?,
    val timestampMs: Long,
)

class OpenObdRepository(private val dao: OpenObdDao) {

    private val json = Json { ignoreUnknownKeys = true }

    val scanHistory: Flow<List<ScanHistoryEntity>> = dao.observeScanHistory()
    val chatSessions: Flow<List<ChatSessionEntity>> = dao.observeChatSessions()

    val dragRuns: Flow<List<SavedDragRun>> = dao.observeDragRuns().map { rows ->
        rows.map { r ->
            SavedDragRun(
                id = r.id,
                timestampMs = r.timestampMs,
                vehicleLabel = r.vehicleLabel,
                sourceMode = runCatching { SpeedSourceMode.valueOf(r.sourceMode) }
                    .getOrDefault(SpeedSourceMode.FUSED),
                usedRollout = r.usedRollout,
                isSimulated = r.isSimulated,
                zeroTo60KmhSec = r.zeroTo60KmhSec,
                zeroTo100KmhSec = r.zeroTo100KmhSec,
                zeroTo60MphSec = r.zeroTo60MphSec,
                sixtyFtSec = r.sixtyFtSec,
                eighthMileSec = r.eighthMileSec,
                eighthMileTrapKmh = r.eighthMileTrapKmh,
                quarterMileSec = r.quarterMileSec,
                quarterMileTrapKmh = r.quarterMileTrapKmh,
                peakSpeedKmh = r.peakSpeedKmh,
                peakAccelG = r.peakAccelG,
                maxRpm = r.maxRpm,
                slopePercent = r.slopePercent,
                sampleCount = r.sampleCount,
                samples = decodeList(r.telemetryJson),
            )
        }
    }

    val batteryTests: Flow<List<SavedBatteryTest>> = dao.observeBatteryTests().map { rows ->
        rows.map { r ->
            SavedBatteryTest(
                id = r.id,
                timestampMs = r.timestampMs,
                vehicleLabel = r.vehicleLabel,
                hardwareName = r.hardwareName,
                protocolKind = runCatching { BatteryProtocolKind.valueOf(r.protocolKind) }
                    .getOrDefault(BatteryProtocolKind.OPEN_HW_JSON_CSV),
                testType = runCatching { BatteryTestType.valueOf(r.testType) }
                    .getOrDefault(BatteryTestType.FULL_SUITE),
                chemistry = runCatching { BatteryChemistry.valueOf(r.chemistry) }
                    .getOrDefault(BatteryChemistry.AGM_FLAT),
                standard = runCatching { BatteryRatingStandard.valueOf(r.standard) }
                    .getOrDefault(BatteryRatingStandard.CCA),
                ratedCca = r.ratedCca,
                ambientTempC = r.ambientTempC,
                restingVoltageV = r.restingVoltageV,
                socPct = r.socPct,
                sohPct = r.sohPct,
                measuredCca = r.measuredCca,
                internalResistanceMohm = r.internalResistanceMohm,
                crankingMinV = r.crankingMinV,
                crankingDurationMs = r.crankingDurationMs,
                crankingVerdict = r.crankingVerdict,
                chargingIdleV = r.chargingIdleV,
                chargingLoadedV = r.chargingLoadedV,
                rippleMv = r.rippleMv,
                chargingVerdict = r.chargingVerdict,
                overallVerdict = runCatching { BatteryOverallVerdict.valueOf(r.overallVerdict) }
                    .getOrDefault(BatteryOverallVerdict.PENDING),
                notes = r.notes,
                isSimulated = r.isSimulated,
                waveform = decodeList(r.waveformJson),
            )
        }
    }

    val externalAiResults: Flow<List<ExternalAiSavedResult>> = dao.observeExternalAiResults().map { rows ->
        rows.map { r ->
            val parsed = runCatching {
                json.decodeFromString<ExternalAiParsedResult>(r.structuredJson)
            }.getOrDefault(
                ExternalAiParsedResult(
                    parseFormat = r.parseFormat,
                    headline = r.headline,
                    summary = r.rawResponse.take(500),
                    sourceApp = r.sourceApp,
                )
            )
            ExternalAiSavedResult(
                id = r.id,
                timestampMs = r.timestampMs,
                vehicleLabel = r.vehicleLabel,
                vinPrefix = r.vinPrefix,
                dtcCode = r.dtcCode,
                searchMode = r.searchMode,
                sourceApp = r.sourceApp,
                userQuery = r.userQuery,
                rawResponse = r.rawResponse,
                parsed = parsed,
                checkedSteps = decodeList<Int>(r.checkedStepsJson).toSet(),
                pinnedToVehicle = r.pinnedToVehicle,
            )
        }
    }

    val customPids: Flow<List<CustomPidDefinition>> = dao.observeCustomPids().map { rows ->
        rows.map { r ->
            CustomPidDefinition(
                id = r.id,
                name = r.name,
                shortName = r.shortName,
                manufacturer = r.manufacturer,
                commandHex = r.commandHex,
                headerHex = r.headerHex,
                expectedResponseHeader = r.expectedResponseHeader,
                equation = r.equation,
                unit = r.unit,
                minValue = r.minValue,
                maxValue = r.maxValue,
                pollingIntervalMs = r.pollingIntervalMs,
                enabled = r.enabled,
                notes = r.notes,
                createdAtMs = r.createdAtMs,
            )
        }
    }

    val vehicleProfile: Flow<VehicleProfile> = dao.observeVehicleProfile().map { entity ->
        if (entity == null) VehicleProfile()
        else VehicleProfile(
            id = entity.id,
            year = entity.year,
            make = entity.make,
            model = entity.model,
            engine = entity.engine,
            vin = entity.vin,
            notes = entity.notes,
        )
    }

    val manualDocuments: Flow<List<ManualDocumentInfo>> = dao.observeManualDocuments().map { list ->
        list.map {
            ManualDocumentInfo(
                id = it.id,
                title = it.title,
                fileName = it.fileName,
                mimeType = it.mimeType,
                pageCount = it.pageCount,
                chunkCount = it.chunkCount,
                sizeBytes = it.sizeBytes,
                importedAtMs = it.importedAtMs,
            )
        }
    }

    fun observeMessages(sessionId: Long): Flow<List<UiChatMessage>> =
        dao.observeMessages(sessionId).map { rows ->
            rows.map { r ->
                UiChatMessage(
                    id = r.id,
                    sessionId = r.sessionId,
                    role = r.role,
                    content = r.content,
                    backendLabel = r.backendLabel,
                    attachedImagePath = r.attachedImagePath,
                    manualCitations = decodeList(r.manualCitationsJson),
                    webCitations = decodeList(r.webCitationsJson),
                    checklistSteps = decodeList(r.checklistJson),
                    partIdentification = r.partIdentificationJson?.let { raw ->
                        runCatching { json.decodeFromString<PartIdentificationResult>(raw) }.getOrNull()
                    },
                    warningBanner = r.warningBanner,
                    timestampMs = r.timestampMs,
                )
            }
        }

    suspend fun saveVehicleProfile(profile: VehicleProfile) {
        dao.upsertVehicleProfile(
            VehicleProfileEntity(
                id = 1L,
                year = profile.year.trim(),
                make = profile.make.trim(),
                model = profile.model.trim(),
                engine = profile.engine.trim(),
                vin = profile.vin.trim().uppercase(java.util.Locale.US),
                notes = profile.notes.trim(),
            )
        )
    }

    suspend fun saveScanSnapshot(
        vehicleLabel: String,
        adapterName: String,
        dtcs: List<DtcRecord>,
        anomalies: List<AnomalyAlert>,
        trends: TelemetryTrendSummary?,
        unitSystem: UnitSystem,
    ) {
        dao.insertScan(
            ScanHistoryEntity(
                timestampMs = System.currentTimeMillis(),
                vehicleLabel = vehicleLabel,
                adapterName = adapterName,
                dtcCount = dtcs.size,
                anomalyCount = anomalies.size,
                dtcsJson = json.encodeToString(dtcs),
                anomaliesSummary = anomalies.joinToString(" | ") { "${it.severity}: ${it.title}" },
                trendSummaryText = trends?.toPromptBlock(unitSystem).orEmpty(),
            )
        )
    }

    suspend fun deleteScan(id: Long) = dao.deleteScan(id)
    suspend fun clearScans() = dao.clearScanHistory()

    suspend fun createChatSession(
        title: String,
        vehicleLabel: String,
        backendLabel: String,
        contextBadge: String,
    ): Long {
        val now = System.currentTimeMillis()
        return dao.insertChatSession(
            ChatSessionEntity(
                title = title.take(56).ifBlank { "Diagnostic Session" },
                vehicleLabel = vehicleLabel,
                backendLabel = backendLabel,
                contextBadge = contextBadge,
                createdAtMs = now,
                updatedAtMs = now,
            )
        )
    }

    suspend fun appendMessage(
        sessionId: Long,
        role: String,
        content: String,
        backendLabel: String = "",
        attachedImagePath: String? = null,
        manualCitations: List<ManualCitation> = emptyList(),
        webCitations: List<OfficialWebCitation> = emptyList(),
        checklistSteps: List<RepairChecklistStep> = emptyList(),
        partIdentification: PartIdentificationResult? = null,
        warningBanner: String? = null,
    ): Long {
        val id = dao.insertChatMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                content = content,
                backendLabel = backendLabel,
                attachedImagePath = attachedImagePath,
                manualCitationsJson = json.encodeToString(manualCitations),
                webCitationsJson = json.encodeToString(webCitations),
                checklistJson = json.encodeToString(checklistSteps),
                partIdentificationJson = partIdentification?.let { json.encodeToString(it) },
                warningBanner = warningBanner,
                timestampMs = System.currentTimeMillis(),
            )
        )
        dao.touchChatSession(sessionId, System.currentTimeMillis(), backendLabel)
        return id
    }

    suspend fun updateChecklist(messageId: Long, steps: List<RepairChecklistStep>) {
        dao.updateMessageChecklist(messageId, json.encodeToString(steps))
    }

    suspend fun deleteChatSession(sessionId: Long) = dao.deleteChatSession(sessionId)

    suspend fun saveImportedManual(payload: ImportedManualPayload): Long {
        return dao.insertManualWithChunks(
            doc = ManualDocumentEntity(
                title = payload.title,
                fileName = payload.fileName,
                mimeType = payload.mimeType,
                pageCount = payload.pageCount,
                chunkCount = payload.chunks.size,
                sizeBytes = payload.sizeBytes,
                importedAtMs = System.currentTimeMillis(),
            ),
            chunksBuilder = { docId ->
                payload.chunks.map {
                    ManualChunkEntity(
                        documentId = docId,
                        documentTitle = payload.title,
                        pageNumber = it.pageNumber,
                        text = it.text,
                    )
                }
            },
        )
    }

    suspend fun getAllManualChunks(): List<ManualChunkItem> =
        dao.getAllManualChunks().map {
            ManualChunkItem(
                id = it.id,
                documentId = it.documentId,
                documentTitle = it.documentTitle,
                pageNumber = it.pageNumber,
                text = it.text,
            )
        }

    suspend fun deleteManual(docId: Long) = dao.deleteManualDocument(docId)

    suspend fun saveDragRun(vehicleLabel: String, snapshot: DragRunSnapshot): Long {
        return dao.insertDragRun(
            DragRunEntity(
                timestampMs = System.currentTimeMillis(),
                vehicleLabel = vehicleLabel,
                sourceMode = snapshot.sourceMode.name,
                usedRollout = snapshot.useRollout,
                isSimulated = snapshot.isSimulated,
                zeroTo60KmhSec = snapshot.splits.zeroTo60KmhSec,
                zeroTo100KmhSec = snapshot.splits.zeroTo100KmhSec,
                zeroTo60MphSec = snapshot.splits.zeroTo60MphSec,
                sixtyFtSec = snapshot.splits.sixtyFtSec,
                eighthMileSec = snapshot.splits.eighthMileSec,
                eighthMileTrapKmh = snapshot.splits.eighthMileTrapKmh,
                quarterMileSec = snapshot.splits.quarterMileSec,
                quarterMileTrapKmh = snapshot.splits.quarterMileTrapKmh,
                peakSpeedKmh = snapshot.peakSpeedKmh,
                peakAccelG = snapshot.peakAccelG,
                maxRpm = snapshot.maxRpm,
                slopePercent = snapshot.slopePercent,
                sampleCount = snapshot.samples.size,
                telemetryJson = json.encodeToString(snapshot.samples),
            )
        )
    }

    suspend fun deleteDragRun(runId: Long) = dao.deleteDragRun(runId)
    suspend fun clearDragRuns() = dao.clearDragRuns()

    suspend fun saveBatteryTest(test: SavedBatteryTest): Long {
        return dao.insertBatteryTest(
            BatteryTestEntity(
                timestampMs = test.timestampMs,
                vehicleLabel = test.vehicleLabel,
                hardwareName = test.hardwareName,
                protocolKind = test.protocolKind.name,
                testType = test.testType.name,
                chemistry = test.chemistry.name,
                standard = test.standard.name,
                ratedCca = test.ratedCca,
                ambientTempC = test.ambientTempC,
                restingVoltageV = test.restingVoltageV,
                socPct = test.socPct,
                sohPct = test.sohPct,
                measuredCca = test.measuredCca,
                internalResistanceMohm = test.internalResistanceMohm,
                crankingMinV = test.crankingMinV,
                crankingDurationMs = test.crankingDurationMs,
                crankingVerdict = test.crankingVerdict,
                chargingIdleV = test.chargingIdleV,
                chargingLoadedV = test.chargingLoadedV,
                rippleMv = test.rippleMv,
                chargingVerdict = test.chargingVerdict,
                overallVerdict = test.overallVerdict.name,
                notes = test.notes,
                isSimulated = test.isSimulated,
                waveformJson = json.encodeToString(test.waveform),
            )
        )
    }

    suspend fun deleteBatteryTest(testId: Long) = dao.deleteBatteryTest(testId)
    suspend fun clearBatteryTests() = dao.clearBatteryTests()

    suspend fun saveExternalAiResult(
        vehicleLabel: String,
        vinPrefix: String,
        dtcCode: String,
        searchMode: String,
        sourceApp: String,
        userQuery: String,
        rawResponse: String,
        parsed: ExternalAiParsedResult,
        pinnedToVehicle: Boolean = true,
    ): Long {
        return dao.insertExternalAiResult(
            ExternalAiResultEntity(
                timestampMs = System.currentTimeMillis(),
                vehicleLabel = vehicleLabel.trim(),
                vinPrefix = vinPrefix.trim().uppercase(java.util.Locale.US),
                dtcCode = dtcCode.trim().uppercase(java.util.Locale.US),
                searchMode = searchMode,
                sourceApp = sourceApp.ifBlank { "External AI" },
                userQuery = userQuery.trim(),
                rawResponse = rawResponse.trim(),
                structuredJson = json.encodeToString(parsed),
                parseFormat = parsed.parseFormat,
                verdict = parsed.verdict.name,
                headline = parsed.headline.take(140),
                checkedStepsJson = "[]",
                pinnedToVehicle = pinnedToVehicle,
            )
        )
    }

    suspend fun updateExternalAiChecklist(id: Long, checkedSteps: Set<Int>) {
        dao.updateExternalAiChecklist(id, json.encodeToString(checkedSteps.sorted()))
    }

    suspend fun deleteExternalAiResult(id: Long) = dao.deleteExternalAiResult(id)
    suspend fun clearExternalAiResults() = dao.clearExternalAiResults()

    suspend fun saveCustomPid(def: CustomPidDefinition): Long {
        val clean = CustomPidEntity(
            id = def.id,
            name = def.name.trim(),
            shortName = def.shortName.trim().uppercase(java.util.Locale.US),
            manufacturer = def.manufacturer.trim().ifBlank { "Generic" },
            commandHex = CustomPidProtocolParser.normalizeHex(def.commandHex),
            headerHex = CustomPidProtocolParser.normalizeHex(def.headerHex),
            expectedResponseHeader = CustomPidProtocolParser.normalizeHex(def.expectedResponseHeader),
            equation = def.equation.trim(),
            unit = def.unit.trim(),
            minValue = def.minValue,
            maxValue = def.maxValue,
            pollingIntervalMs = def.pollingIntervalMs.coerceIn(500L, 10_000L),
            enabled = if (CustomPidProtocolParser.isWriteCommand(def.commandHex)) false else def.enabled,
            notes = def.notes.trim(),
            createdAtMs = def.createdAtMs,
        )
        return dao.upsertCustomPid(clean)
    }

    suspend fun setCustomPidEnabled(id: Long, enabled: Boolean) = dao.setCustomPidEnabled(id, enabled)
    suspend fun deleteCustomPid(id: Long) = dao.deleteCustomPid(id)
    suspend fun clearCustomPids() = dao.clearCustomPids()

    fun decodeDtcs(dtcsJson: String): List<DtcRecord> = decodeList(dtcsJson)

    private inline fun <reified T> decodeList(raw: String): List<T> {
        return runCatching { json.decodeFromString<List<T>>(raw) }.getOrDefault(emptyList())
    }
}
