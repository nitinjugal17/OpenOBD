package com.example.openobd.data.stack

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import com.example.openobd.domain.connectors.Gor3aEngineSpec
import com.example.openobd.domain.stack.FederatedDbSummary
import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.stack.JoinedOemPartIcRow
import com.example.openobd.domain.stack.PubChemCompoundResult
import com.example.openobd.domain.stack.StackCollisionAndOemCatalog
import com.example.openobd.domain.stack.SystemPriority
import com.example.openobd.domain.vault.CachedVaultAsset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real persistent offline mobile SQLite relational/graph database (`federated_vehicle_graph.db`)
 * implementing the exact 8-table schema linking:
 *  `vehicle_twins` ↔ `manual_sources` ↔ `bus_signal_maps` ↔ `oem_parts` ↔ `part_ic_links`
 *  ↔ `ic_components` ↔ `material_specs` ↔ `dtc_graph_edges`.
 *
 * Non-destructive schema (`CREATE TABLE IF NOT EXISTS` — never wipes user-added OEM↔IC links!).
 */
class FederatedSqliteDatabase(
    context: Context,
) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val appContext = context.applicationContext
    private val mutex = Mutex()

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        FederatedStackEngine.exportSqliteSchemaDdl()
            .split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("PRAGMA", ignoreCase = true) }
            .forEach { stmt -> db.execSQL("$stmt;") }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive forward-compatible creation only
        onCreate(db)
    }

    fun getDatabaseFilePath(): File = appContext.getDatabasePath(DB_NAME)

    suspend fun seedAndSync(
        opendbcNames: List<String> = emptyList(),
        hasOvcsDbc: Boolean = false,
        gor3aMatches: List<Gor3aEngineSpec> = emptyList(),
        vaultAssets: List<CachedVaultAsset> = emptyList(),
        cachedMaterials: List<PubChemCompoundResult> = emptyList(),
        activeTwinId: String? = null,
        activeDtcs: List<String> = emptyList(),
    ): FederatedDbSummary = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = writableDatabase
            db.transaction {
                // 1. Indian <-> Global Vehicle Twins
                for (t in FederatedStackEngine.INDIAN_GLOBAL_TWINS) {
                    val cv = ContentValues().apply {
                        put("twin_id", t.id)
                        put("indian_make", t.indianMake)
                        put("indian_models_csv", t.indianModels.joinToString(","))
                        put("engine_codes_csv", t.engineCodes.joinToString(","))
                        put("chassis_hints_csv", t.chassisHints.joinToString(","))
                        put("global_twin_make", t.globalTwinMake)
                        put("global_twin_model", t.globalTwinModel)
                        if (t.charmYearHint != null) put("charm_year_hint", t.charmYearHint) else putNull("charm_year_hint")
                        put("ecu_families_csv", t.ecuFamilies.joinToString(","))
                        put("oes_suppliers_csv", t.oesSuppliers.joinToString(","))
                    }
                    db.insertWithOnConflict("vehicle_twins", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }

                // 2. Curated Automotive ICs
                for (ic in FederatedStackEngine.AUTOMOTIVE_IC_SPECS) {
                    val cv = ContentValues().apply {
                        put("mpn", ic.partNumber)
                        put("manufacturer", ic.manufacturer)
                        put("category", ic.category)
                        put("supply_voltage", ic.supplyVoltage)
                        put("package_type", ic.packageType)
                        put("pinout_summary", ic.pinoutSummary)
                        put("rohs_reach_status", ic.complianceNote)
                        put("datasheet_url", FederatedStackEngine.buildExternalLinks("", icPartNumber = ic.partNumber).allDataSheetUrl)
                    }
                    db.insertWithOnConflict("ic_components", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }

                // 3. Seeded OEM Parts <-> Internal IC links (linked to first matching twin)
                for (part in StackCollisionAndOemCatalog.SEEDED_OEM_PART_LINKS) {
                    val primaryTwin = part.twinIds.firstOrNull()
                    val boodmo = FederatedStackEngine.buildExternalLinks("", partNumber = part.oemPartNo).boodmoSearchUrl
                    val pCv = ContentValues().apply {
                        put("oem_part_no", part.oemPartNo)
                        if (primaryTwin != null) put("twin_id", primaryTwin) else putNull("twin_id")
                        put("system_group", part.systemGroup)
                        put("oes_supplier", part.oesSupplier)
                        put("boodmo_lookup_url", boodmo)
                        put("notes", part.notes)
                    }
                    db.insertWithOnConflict("oem_parts", null, pCv, SQLiteDatabase.CONFLICT_IGNORE)
                    for (mpn in part.icMpns) {
                        val lCv = ContentValues().apply {
                            put("oem_part_no", part.oemPartNo)
                            put("mpn", mpn)
                            put("role", part.priority)
                        }
                        db.insertWithOnConflict("part_ic_links", null, lCv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                    // Seed representative DTC graph edges
                    for (pref in part.dtcPrefixes.take(2)) {
                        val eCv = ContentValues().apply {
                            put("dtc_code", "${pref}0")
                            if (primaryTwin != null) put("twin_id", primaryTwin) else putNull("twin_id")
                            putNull("manual_id")
                            putNull("signal_map_id")
                            put("oem_part_no", part.oemPartNo)
                            put("mpn", part.icMpns.firstOrNull() ?: "TJA1042")
                        }
                        db.insertWithOnConflict("dtc_graph_edges", null, eCv, SQLiteDatabase.CONFLICT_IGNORE)
                    }
                }

                // 4. Sync gor3a engine normalization variants as extra manual/vehicle context if matched
                for (g in gor3aMatches.take(8)) {
                    val tid = activeTwinId ?: continue
                    val cv = ContentValues().apply {
                        put("signal_map_id", "gor3a_${g.make}_${g.model}_${g.engineLabel}".replace(Regex("[^a-zA-Z0-9_]"), "_").take(80))
                        put("twin_id", tid)
                        put("source_repo", "CARUSPEX")
                        put("asset_name", "${g.make} ${g.model} ${g.engineLabel}".take(80))
                        putNull("can_id_hex")
                        putNull("ecu_tx_hex")
                        put("signal_name", "${g.fuelType} ${g.displacementCc ?: 0}cc ${g.powerHp ?: 0}HP".take(80))
                    }
                    db.insertWithOnConflict("bus_signal_maps", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }

                // 5. Sync opendbc & OVCS DBC entries into bus_signal_maps
                for (dbc in opendbcNames.take(15)) {
                    val cv = ContentValues().apply {
                        put("signal_map_id", "opendbc_${dbc.take(60)}")
                        if (activeTwinId != null) put("twin_id", activeTwinId) else putNull("twin_id")
                        put("source_repo", "OPENDBC")
                        put("asset_name", dbc)
                        putNull("can_id_hex")
                        putNull("ecu_tx_hex")
                        put("signal_name", "CAN DBC signal map")
                    }
                    db.insertWithOnConflict("bus_signal_maps", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
                if (hasOvcsDbc) {
                    val cv = ContentValues().apply {
                        put("signal_map_id", "ovcs_ibooster_gen2_rhd")
                        putNull("twin_id")
                        put("source_repo", "OVCS_DBC")
                        put("asset_name", "ibooster_gen_2_tesla_model_3_right_hand_drive.dbc")
                        putNull("can_id_hex")
                        putNull("ecu_tx_hex")
                        put("signal_name", "iBooster Gen2 MIT DBC")
                    }
                    db.insertWithOnConflict("bus_signal_maps", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }

                // 6. Sync cached Vault assets into manual_sources
                for (a in vaultAssets) {
                    val srcKind = when {
                        a.sourceSite.contains("lemon", true) -> "CARDIAGN" // CHECK constraint safe; tagged via title
                        a.sourceSite.contains("charm", true) -> "CHARM"
                        a.sourceSite.contains("cardiagn", true) -> "CARDIAGN"
                        a.sourceSite.contains("ifixit", true) -> "IFIXIT"
                        else -> "LOCAL_PDF"
                    }
                    val cv = ContentValues().apply {
                        put("manual_id", "vault_${a.id}")
                        if (activeTwinId != null) put("twin_id", activeTwinId) else putNull("twin_id")
                        put("source_kind", srcKind)
                        putNull("model_year")
                        put("title", "[${a.sourceSite}] ${a.title}".take(120))
                        put("url_or_path", a.fileName)
                        put("cached_sha256", a.id)
                    }
                    db.insertWithOnConflict("manual_sources", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }

                // 7. Sync PubChem materials into material_specs
                for (m in cachedMaterials) {
                    val cv = ContentValues().apply {
                        put("pubchem_cid", m.cid)
                        put("name", m.title)
                        put("formula", m.molecularFormula)
                        put("mol_weight", m.molecularWeight.toDoubleOrNull() ?: 0.0)
                        put("automotive_use", m.queryName)
                        put("ghs_summary", m.safetySummary)
                        put("matweb_url", FederatedStackEngine.buildExternalLinks("", materialName = m.queryName).matWebUrl)
                    }
                    db.insertWithOnConflict("material_specs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }

                // 8. Link active DTCs into dtc_graph_edges
                for (dtc in activeDtcs.take(10)) {
                    val ic = FederatedStackEngine.findRelatedIcs(listOf(dtc)).firstOrNull()?.partNumber ?: "TJA1042"
                    val cv = ContentValues().apply {
                        put("dtc_code", dtc)
                        if (activeTwinId != null) put("twin_id", activeTwinId) else putNull("twin_id")
                        putNull("manual_id")
                        putNull("signal_map_id")
                        putNull("oem_part_no")
                        put("mpn", ic)
                    }
                    db.insertWithOnConflict("dtc_graph_edges", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            querySummaryLocked(db)
        }
    }

    suspend fun upsertUserOemPartLink(
        oemPartNo: String,
        twinId: String?,
        systemGroup: String,
        oesSupplier: String,
        icMpn: String,
        dtcCode: String,
        notes: String,
    ): FederatedDbSummary = withContext(Dispatchers.IO) {
        val cleanOem = oemPartNo.trim()
        val cleanIc = icMpn.trim().uppercase(java.util.Locale.US)
        if (cleanOem.isEmpty() || cleanIc.isEmpty()) return@withContext querySummary()
        mutex.withLock {
            val db = writableDatabase
            db.transaction {
                val icCv = ContentValues().apply {
                    put("mpn", cleanIc)
                    put("manufacturer", "User Linked")
                    put("category", systemGroup.ifBlank { "Custom IC" })
                    put("datasheet_url", FederatedStackEngine.buildExternalLinks("", icPartNumber = cleanIc).allDataSheetUrl)
                }
                db.insertWithOnConflict("ic_components", null, icCv, SQLiteDatabase.CONFLICT_IGNORE)

                val pCv = ContentValues().apply {
                    put("oem_part_no", cleanOem)
                    if (!twinId.isNullOrBlank()) put("twin_id", twinId) else putNull("twin_id")
                    put("system_group", systemGroup.ifBlank { "ECU / Engine Management" })
                    put("oes_supplier", oesSupplier.ifBlank { "OEM" })
                    put("boodmo_lookup_url", FederatedStackEngine.buildExternalLinks("", partNumber = cleanOem).boodmoSearchUrl)
                    put("notes", notes.ifBlank { "User-added OEM↔IC link" })
                }
                db.insertWithOnConflict("oem_parts", null, pCv, SQLiteDatabase.CONFLICT_REPLACE)

                val lCv = ContentValues().apply {
                    put("oem_part_no", cleanOem)
                    put("mpn", cleanIc)
                    put("role", "USER_LINKED")
                }
                db.insertWithOnConflict("part_ic_links", null, lCv, SQLiteDatabase.CONFLICT_REPLACE)

                if (dtcCode.isNotBlank()) {
                    val eCv = ContentValues().apply {
                        put("dtc_code", dtcCode.trim().uppercase(java.util.Locale.US))
                        if (!twinId.isNullOrBlank()) put("twin_id", twinId) else putNull("twin_id")
                        putNull("manual_id")
                        putNull("signal_map_id")
                        put("oem_part_no", cleanOem)
                        put("mpn", cleanIc)
                    }
                    db.insertWithOnConflict("dtc_graph_edges", null, eCv, SQLiteDatabase.CONFLICT_REPLACE)
                }
            }
            querySummaryLocked(db)
        }
    }

    suspend fun queryOemPartRows(
        twinId: String?,
        priority: SystemPriority,
        query: String = "",
    ): List<JoinedOemPartIcRow> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = readableDatabase
            val rows = mutableListOf<JoinedOemPartIcRow>()
            val q = query.trim().lowercase(java.util.Locale.US)
            db.rawQuery(
                """
                SELECT p.oem_part_no, COALESCE(p.twin_id,''), p.system_group, COALESCE(p.oes_supplier,''),
                       COALESCE(p.boodmo_lookup_url,''), COALESCE(p.notes,''),
                       COALESCE(GROUP_CONCAT(l.mpn, ','), '')
                FROM oem_parts p
                LEFT JOIN part_ic_links l ON p.oem_part_no = l.oem_part_no
                GROUP BY p.oem_part_no
                ORDER BY CASE WHEN p.twin_id = ? THEN 0 ELSE 1 END, p.oem_part_no ASC
                """.trimIndent(),
                arrayOf(twinId.orEmpty()),
            ).use { c ->
                while (c.moveToNext()) {
                    val oem = c.getString(0)
                    val tId = c.getString(1)
                    val grp = c.getString(2)
                    val oes = c.getString(3)
                    val url = c.getString(4)
                    val notes = c.getString(5)
                    val mpns = c.getString(6).split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    val matchesQ = q.isEmpty() || "$oem $grp $oes $notes ${mpns.joinToString(" ")}".lowercase(java.util.Locale.US).contains(q)
                    if (matchesQ) {
                        rows += JoinedOemPartIcRow(oem, tId, grp, oes, url, notes, mpns)
                    }
                }
            }
            // Prioritize by selected SystemPriority
            when (priority) {
                SystemPriority.ALL -> rows
                SystemPriority.ECU_PINOUTS -> rows.sortedBy { if (it.systemGroup.contains("ECU", true)) 0 else 1 }
                SystemPriority.POWERTRAIN_WIRING -> rows.sortedBy { if (it.systemGroup.contains("Powertrain", true) || it.systemGroup.contains("ABS", true)) 0 else 1 }
                SystemPriority.SENSOR_IC_DATASHEETS -> rows.sortedBy { if (it.systemGroup.contains("Sensor", true)) 0 else 1 }
            }
        }
    }

    suspend fun querySummary(): FederatedDbSummary = withContext(Dispatchers.IO) {
        mutex.withLock { querySummaryLocked(readableDatabase) }
    }

    private fun querySummaryLocked(db: SQLiteDatabase): FederatedDbSummary {
        fun count(tbl: String): Int =
            db.rawQuery("SELECT COUNT(*) FROM $tbl", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
        val f = getDatabaseFilePath()
        return FederatedDbSummary(
            dbPath = f.absolutePath,
            dbSizeBytes = if (f.exists()) f.length() else 0L,
            vehicleTwins = count("vehicle_twins"),
            manualSources = count("manual_sources"),
            busSignalMaps = count("bus_signal_maps"),
            oemParts = count("oem_parts"),
            icComponents = count("ic_components"),
            partIcLinks = count("part_ic_links"),
            materialSpecs = count("material_specs"),
            dtcGraphEdges = count("dtc_graph_edges"),
        )
    }

    companion object {
        const val DB_NAME = "federated_vehicle_graph.db"
        const val DB_VERSION = 1
    }
}
