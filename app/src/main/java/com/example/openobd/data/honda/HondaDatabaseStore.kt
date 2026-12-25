package com.example.openobd.data.honda

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.example.openobd.domain.honda.HondaCanRule
import com.example.openobd.domain.honda.HondaConverter
import com.example.openobd.domain.honda.HondaConverterState
import com.example.openobd.domain.honda.HondaDatabaseStats
import com.example.openobd.domain.honda.HondaDiagHDtcBit
import com.example.openobd.domain.honda.HondaDtcInfo
import com.example.openobd.domain.honda.HondaEcuEntry
import com.example.openobd.domain.honda.HondaIdentityDecoder
import com.example.openobd.domain.honda.HondaSignal
import com.example.openobd.domain.honda.HondaSignalHelp
import com.example.openobd.domain.honda.HondaSignalPart
import com.example.openobd.domain.honda.HondaSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Offline read-only SQLite wrapper for the bundled HondaDiagnosticSuite database
 * (`assets/honda/hondascan.db.bin`, gzip-compressed, derived from Honda HDS 3.105.12 diagnostic tables).
 *
 * Lazily decompresses once into `context.filesDir/honda/hondascan.db` using an atomic temp rename
 * and opens read-only with Android's built-in SQLite engine (no extra native libraries).
 *
 * Licensed under GPL-3.0-or-later; see THIRD_PARTY_NOTICES.md.
 */
class HondaDatabaseStore private constructor(
    private val context: Context?,
    private val explicitDbFile: File?,
) : Closeable {

    constructor(context: Context) : this(context.applicationContext, null)

    private val openMutex = Mutex()
    private val queryLock = Any()

    @Volatile
    private var database: SQLiteDatabase? = null

    @Volatile
    private var cachedStats: HondaDatabaseStats? = null

    private val converterCache = HashMap<Int, HondaConverter?>()
    private val signalCache = HashMap<Pair<String, Int>, List<HondaSignal>>()
    private val didCache = HashMap<Pair<String, String>, List<Int>>()
    private val warmedSystems = HashSet<String>()

    val isOpened: Boolean
        get() = database?.isOpen == true

    suspend fun ensureOpen(): SQLiteDatabase = withContext(Dispatchers.IO) {
        database?.takeIf { it.isOpen }?.let { return@withContext it }
        openMutex.withLock {
            database?.takeIf { it.isOpen }?.let { return@withLock it }
            if (explicitDbFile != null) {
                val opened = SQLiteDatabase.openDatabase(
                    explicitDbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                )
                verifyRequiredTables(opened)
                database = opened
                return@withLock opened
            }
            val ctx = requireNotNull(context) { "HondaDatabaseStore requires Context when no explicit File is supplied" }
            var dbFile = extractBundledDatabase(ctx, forceReextract = false)
            val opened = try {
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ).also { verifyRequiredTables(it) }
            } catch (firstErr: Exception) {
                if (firstErr is kotlinx.coroutines.CancellationException) throw firstErr
                runCatching { dbFile.delete() }
                dbFile = extractBundledDatabase(ctx, forceReextract = true)
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                ).also { verifyRequiredTables(it) }
            }
            database = opened
            opened
        }
    }

    private fun verifyRequiredTables(db: SQLiteDatabase) {
        db.rawQuery(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('systems','dtc','can_signal_parts','signal_help','signal_help_links')",
            null,
        ).use { cursor ->
            val count = if (cursor.moveToFirst()) cursor.getInt(0) else 0
            require(count == 5) {
                "Bundled Honda database is incomplete (found $count/5 required tables)"
            }
        }
    }

    private fun extractBundledDatabase(ctx: Context, forceReextract: Boolean = false): File {
        val dir = File(ctx.filesDir, DB_DIR_NAME).apply { mkdirs() }
        val dbFile = File(dir, DB_FILE_NAME)
        val metaFile = File(dir, DB_META_NAME)
        val expectedMeta = "$DB_ASSET_VERSION|$EXPECTED_RAW_BYTES"

        if (!forceReextract && dbFile.exists() && dbFile.length() == EXPECTED_RAW_BYTES && metaFile.exists()) {
            val saved = runCatching { metaFile.readText().trim() }.getOrNull()
            if (saved == expectedMeta) return dbFile
        }

        val tmpFile = File(dir, "$DB_FILE_NAME.tmp")
        if (tmpFile.exists()) tmpFile.delete()

        var extractedBytes = 0L
        ctx.assets.open(ASSET_PATH).use { assetStream ->
            GZIPInputStream(assetStream, 64 * 1024).use { gz ->
                FileOutputStream(tmpFile).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = gz.read(buffer)
                        if (read < 0) break
                        extractedBytes += read
                        require(extractedBytes <= MAX_EXTRACTED_BYTES) {
                            "Honda database exceeded safety extraction limit ($MAX_EXTRACTED_BYTES bytes)"
                        }
                        out.write(buffer, 0, read)
                    }
                    out.fd.sync()
                }
            }
        }
        require(extractedBytes == EXPECTED_RAW_BYTES) {
            tmpFile.delete()
            "Honda database extraction size mismatch: expected $EXPECTED_RAW_BYTES bytes, got $extractedBytes"
        }

        if (dbFile.exists()) dbFile.delete()
        if (!tmpFile.renameTo(dbFile)) {
            tmpFile.copyTo(dbFile, overwrite = true)
            tmpFile.delete()
        }
        metaFile.writeText(expectedMeta)
        return dbFile
    }

    suspend fun stats(): HondaDatabaseStats {
        cachedStats?.let { return it }
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                cachedStats?.let { return@synchronized it }
                fun countOf(table: String): Int =
                    db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                        if (c.moveToFirst()) c.getInt(0) else 0
                    }

                val source = db.rawQuery("SELECT value FROM meta WHERE key='source' LIMIT 1", null).use { c ->
                    if (c.moveToFirst()) c.getString(0) ?: "HDS" else "HDS"
                }
                val result = HondaDatabaseStats(
                    source = source,
                    systems = countOf("systems"),
                    dtcs = countOf("dtc"),
                    helpEntries = countOf("help"),
                    signals = countOf("can_signal_parts"),
                    signalHelpEntries = countOf("signal_help"),
                    converters = countOf("converters"),
                    ecuPatterns = countOf("ecus"),
                    canRules = countOf("can_addresses"),
                    diaghBits = countOf("diagh_dtc_map"),
                )
                cachedStats = result
                result
            }
        }
    }

    suspend fun systems(query: String = "", familyFilter: String? = null): List<HondaSystem> {
        val db = ensureOpen()
        val q = query.trim()
        val fam = familyFilter?.trim()?.takeIf { it.isNotEmpty() && !it.equals("ALL", ignoreCase = true) }
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                val clauses = mutableListOf<String>()
                val args = mutableListOf<String>()
                if (fam != null) {
                    clauses.add("family = ?")
                    args.add(fam)
                }
                if (q.isNotEmpty()) {
                    val like = "%${escapeLike(q)}%"
                    clauses.add("(name LIKE ? ESCAPE '\\' OR display LIKE ? ESCAPE '\\' OR type LIKE ? ESCAPE '\\')")
                    args.add(like)
                    args.add(like)
                    args.add(like)
                }
                val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
                db.rawQuery(
                    "SELECT name, display, family, type, props FROM systems $where ORDER BY name",
                    args.toTypedArray(),
                ).use { c ->
                    val out = ArrayList<HondaSystem>()
                    while (c.moveToNext()) {
                        out.add(
                            HondaSystem(
                                name = c.getString(0) ?: "",
                                display = c.getString(1) ?: "",
                                family = c.getString(2) ?: "",
                                type = c.getString(3) ?: "",
                                propsJson = c.getString(4) ?: "",
                            ),
                        )
                    }
                    out
                }
            }
        }
    }

    suspend fun systemFamilies(): List<String> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery("SELECT DISTINCT family FROM systems WHERE family != '' ORDER BY family", null).use { c ->
                    val out = ArrayList<String>()
                    while (c.moveToNext()) {
                        out.add(c.getString(0))
                    }
                    out
                }
            }
        }
    }

    suspend fun canRules(): Map<Int, List<HondaCanRule>> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                val map = linkedMapOf<Int, MutableList<HondaCanRule>>()
                db.rawQuery(
                    "SELECT address, system_type, rule, db_system_hint FROM can_addresses ORDER BY address, rowid",
                    null,
                ).use { c ->
                    while (c.moveToNext()) {
                        val rule = HondaCanRule(
                            address = c.getInt(0),
                            systemType = c.getString(1) ?: "",
                            ruleText = c.getString(2) ?: "",
                            dbSystemHint = c.getString(3) ?: "",
                        )
                        map.getOrPut(rule.address) { mutableListOf() }.add(rule)
                    }
                }
                map
            }
        }
    }

    suspend fun dtcSystems(): List<String> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery("SELECT DISTINCT system FROM dtc ORDER BY system", null).use { c ->
                    val out = ArrayList<String>()
                    while (c.moveToNext()) out.add(c.getString(0))
                    out
                }
            }
        }
    }

    suspend fun lookupDtc(
        code: String,
        subcode: Int? = null,
        system: String? = null,
        temporary: Boolean? = null,
    ): List<HondaDtcInfo> {
        val db = ensureOpen()
        val normalized = code.trim().uppercase(Locale.US)
        if (normalized.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                val rows = db.rawQuery(
                    "SELECT system, sae, subcode, honda_code, description, help_key, temporary, priority FROM dtc WHERE sae = ?",
                    arrayOf(normalized),
                ).use { c ->
                    val list = ArrayList<HondaDtcInfo>()
                    while (c.moveToNext()) {
                        val hk = c.getString(5) ?: ""
                        list.add(
                            HondaDtcInfo(
                                system = c.getString(0) ?: "",
                                code = c.getString(1) ?: "",
                                subcode = c.getInt(2),
                                hondaCode = c.getString(3) ?: "",
                                description = c.getString(4) ?: "",
                                helpKey = hk,
                                helpText = "",
                                temporary = !c.isNull(6) && c.getInt(6) != 0,
                                priority = if (c.isNull(7)) 0 else c.getInt(7),
                            ),
                        )
                    }
                    list
                }
                val ranked = rows.sortedWith(
                    compareByDescending<HondaDtcInfo> { system != null && it.system == system }
                        .thenByDescending { subcode != null && it.subcode == subcode }
                        .thenByDescending { temporary != null && it.temporary == temporary }
                        .thenByDescending { it.subcode == 0 }
                        .thenByDescending { !it.description.startsWith("Do not diagnose", ignoreCase = true) },
                )
                ranked.map { info ->
                    val help = if (info.helpKey.isNotEmpty()) helpTextLocked(db, info.helpKey) else ""
                    info.copy(helpText = help)
                }
            }
        }
    }

    suspend fun searchDtcs(
        query: String,
        systemFilter: String? = null,
        onlyWithHelp: Boolean = false,
        hideTemporary: Boolean = false,
        limit: Int = 100,
    ): List<HondaDtcInfo> {
        val db = ensureOpen()
        val q = query.trim()
        val sys = systemFilter?.trim()?.takeIf { it.isNotEmpty() && !it.equals("ALL", ignoreCase = true) }
        val safeLimit = limit.coerceIn(1, 250)
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                val clauses = mutableListOf<String>()
                val args = mutableListOf<String>()
                if (sys != null) {
                    clauses.add("system = ?")
                    args.add(sys)
                }
                if (onlyWithHelp) {
                    clauses.add("help_key IS NOT NULL AND help_key != '' AND EXISTS (SELECT 1 FROM help h WHERE h.key = dtc.help_key)")
                }
                if (hideTemporary) {
                    clauses.add("COALESCE(temporary, 0) = 0")
                }
                if (q.isNotEmpty()) {
                    val upper = q.uppercase(Locale.US)
                    val escUpper = escapeLike(upper)
                    val escRaw = escapeLike(q)
                    clauses.add("(sae = ? OR sae LIKE ? ESCAPE '\\' OR honda_code LIKE ? ESCAPE '\\' OR description LIKE ? ESCAPE '\\')")
                    args.add(upper)
                    args.add("$escUpper%")
                    args.add("%$escRaw%")
                    args.add("%$escRaw%")
                }
                val where = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
                val orderBy = if (q.isNotEmpty()) {
                    "ORDER BY (sae = ?) DESC, (sae != '') DESC, (description NOT LIKE 'Do not diagnose%') DESC, COALESCE(temporary, 0) ASC, (system = 'CANFI') DESC, (help_key IS NOT NULL AND help_key != '') DESC, sae ASC, subcode ASC"
                } else {
                    "ORDER BY (sae != '') DESC, (description NOT LIKE 'Do not diagnose%') DESC, COALESCE(temporary, 0) ASC, (system = 'CANFI') DESC, (help_key IS NOT NULL AND help_key != '') DESC, sae ASC, subcode ASC"
                }
                if (q.isNotEmpty()) args.add(q.uppercase(Locale.US))

                val sql = "SELECT system, sae, subcode, honda_code, description, help_key, temporary, priority FROM dtc $where $orderBy LIMIT $safeLimit"
                val rows = db.rawQuery(sql, args.toTypedArray()).use { c ->
                    val list = ArrayList<HondaDtcInfo>()
                    while (c.moveToNext()) {
                        list.add(
                            HondaDtcInfo(
                                system = c.getString(0) ?: "",
                                code = c.getString(1) ?: "",
                                subcode = c.getInt(2),
                                hondaCode = c.getString(3) ?: "",
                                description = c.getString(4) ?: "",
                                helpKey = c.getString(5) ?: "",
                                helpText = "",
                                temporary = !c.isNull(6) && c.getInt(6) != 0,
                                priority = if (c.isNull(7)) 0 else c.getInt(7),
                            ),
                        )
                    }
                    list
                }
                rows.map { info ->
                    val help = if (info.helpKey.isNotEmpty()) helpTextLocked(db, info.helpKey) else ""
                    info.copy(helpText = help)
                }
            }
        }
    }

    suspend fun helpText(key: String): String {
        if (key.isBlank()) return ""
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) { helpTextLocked(db, key) }
        }
    }

    private fun helpTextLocked(db: SQLiteDatabase, key: String): String =
        db.rawQuery("SELECT text FROM help WHERE key = ? LIMIT 1", arrayOf(key)).use { c ->
            if (c.moveToFirst()) c.getString(0) ?: "" else ""
        }

    suspend fun signalSystems(): List<String> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery("SELECT DISTINCT system FROM can_signal_parts ORDER BY system", null).use { c ->
                    val out = ArrayList<String>()
                    while (c.moveToNext()) out.add(c.getString(0))
                    out
                }
            }
        }
    }

    suspend fun didsForSystem(system: String, usage: String = "DataList"): List<Int> {
        val db = ensureOpen()
        val key = system to usage
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                didCache[key]?.let { return@synchronized it }
                val fromUsage = db.rawQuery(
                    "SELECT did FROM can_packet_usage WHERE system = ? AND usage = ? ORDER BY rowid",
                    arrayOf(system, usage),
                ).use { c ->
                    val list = ArrayList<Int>()
                    while (c.moveToNext()) list.add(c.getInt(0))
                    list
                }
                val result = when {
                    fromUsage.isNotEmpty() -> fromUsage
                    else -> {
                        val fromPackets = db.rawQuery(
                            "SELECT did FROM can_packets WHERE system = ? ORDER BY rowid",
                            arrayOf(system),
                        ).use { c ->
                            val list = ArrayList<Int>()
                            while (c.moveToNext()) list.add(c.getInt(0))
                            list
                        }
                        if (fromPackets.isNotEmpty()) {
                            fromPackets
                        } else {
                            db.rawQuery(
                                "SELECT DISTINCT did FROM can_signal_parts WHERE system = ? ORDER BY did",
                                arrayOf(system),
                            ).use { c ->
                                val list = ArrayList<Int>()
                                while (c.moveToNext()) list.add(c.getInt(0))
                                list
                            }
                        }
                    }
                }
                didCache[key] = result
                result
            }
        }
    }

    suspend fun signalsForDid(system: String, did: Int): List<HondaSignal> {
        val db = ensureOpen()
        val key = system to did
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                signalCache[key]?.let { return@synchronized it }
                warmConvertersLocked(db, system)
                val rows = db.rawQuery(
                    "SELECT signal, symbol, description, unit, offset, mask, converters FROM can_signal_parts WHERE system = ? AND did = ? ORDER BY signal, part",
                    arrayOf(system, did.toString()),
                ).use { c ->
                    val list = ArrayList<SignalPartRow>()
                    while (c.moveToNext()) {
                        list.add(
                            SignalPartRow(
                                signalId = c.getInt(0),
                                symbol = c.getString(1) ?: "",
                                description = c.getString(2) ?: "",
                                unit = c.getString(3) ?: "",
                                offset = c.getInt(4),
                                mask = c.getLong(5) and 0xFFFFFFFFL,
                                convertersRaw = c.getString(6) ?: "",
                            ),
                        )
                    }
                    list
                }
                val assembled = assembleSignals(system, did, rows)
                signalCache[key] = assembled
                assembled
            }
        }
    }

    suspend fun searchSignals(
        system: String,
        didFilter: Int? = null,
        query: String = "",
        limit: Int = 80,
    ): List<HondaSignal> {
        val db = ensureOpen()
        val q = query.trim()
        val safeLimit = limit.coerceIn(1, 200)
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                warmConvertersLocked(db, system)
                val clauses = mutableListOf("system = ?")
                val args = mutableListOf(system)
                if (didFilter != null) {
                    clauses.add("did = ?")
                    args.add(didFilter.toString())
                }
                if (q.isNotEmpty()) {
                    val like = "%${escapeLike(q)}%"
                    clauses.add("(symbol LIKE ? ESCAPE '\\' OR description LIKE ? ESCAPE '\\')")
                    args.add(like)
                    args.add(like)
                }
                val whereSql = clauses.joinToString(" AND ")
                // Step 1: Select distinct (did, signal) pairs first so wide multi-part signals (e.g. 62-part IBATMONOUT) are never truncated.
                val keysSql = """
                    SELECT DISTINCT did, signal
                    FROM can_signal_parts
                    WHERE $whereSql
                    ORDER BY did ASC, signal ASC
                    LIMIT $safeLimit
                """.trimIndent()
                val targetPairs = ArrayList<Pair<Int, Int>>()
                db.rawQuery(keysSql, args.toTypedArray()).use { c ->
                    while (c.moveToNext()) {
                        targetPairs.add(c.getInt(0) to c.getInt(1))
                    }
                }
                if (targetPairs.isEmpty()) return@synchronized emptyList()

                val grouped = linkedMapOf<Pair<Int, Int>, MutableList<SignalPartRow>>()
                for (pair in targetPairs) grouped[pair] = mutableListOf()
                val dids = targetPairs.map { it.first }.distinct()
                val didMarks = dids.joinToString(",") { "?" }
                val fetchArgs = (listOf(system) + dids.map { it.toString() }).toTypedArray()
                val partsSql = """
                    SELECT did, signal, symbol, description, unit, offset, mask, converters
                    FROM can_signal_parts
                    WHERE system = ? AND did IN ($didMarks)
                    ORDER BY did ASC, signal ASC, part ASC
                """.trimIndent()
                db.rawQuery(partsSql, fetchArgs).use { c ->
                    while (c.moveToNext()) {
                        val did = c.getInt(0)
                        val sigId = c.getInt(1)
                        val key = did to sigId
                        val bucket = grouped[key] ?: continue
                        bucket.add(
                            SignalPartRow(
                                signalId = sigId,
                                symbol = c.getString(2) ?: "",
                                description = c.getString(3) ?: "",
                                unit = c.getString(4) ?: "",
                                offset = c.getInt(5),
                                mask = c.getLong(6) and 0xFFFFFFFFL,
                                convertersRaw = c.getString(7) ?: "",
                            ),
                        )
                    }
                }
                grouped.entries
                    .filter { it.value.isNotEmpty() }
                    .map { (key, parts) -> assembleSignals(system, key.first, parts).first() }
            }
        }
    }

    private fun assembleSignals(system: String, did: Int, rows: List<SignalPartRow>): List<HondaSignal> {
        val grouped = linkedMapOf<Int, MutableList<SignalPartRow>>()
        for (row in rows) {
            grouped.getOrPut(row.signalId) { mutableListOf() }.add(row)
        }
        return grouped.entries.map { (signalId, partRows) ->
            val head = partRows.first()
            val converters = head.convertersRaw
                .split(Regex("\\s+"))
                .mapNotNull { it.toIntOrNull() }
                .mapNotNull { converterCache[it] }
                .sortedBy { if (it.unit == head.unit) 0 else 1 }
            HondaSignal(
                system = system,
                did = did,
                id = signalId,
                symbol = head.symbol,
                description = head.description,
                unit = head.unit,
                parts = partRows.map { HondaSignalPart(offset = it.offset, mask = it.mask) },
                converters = converters,
            )
        }
    }

    private fun warmConvertersLocked(db: SQLiteDatabase, system: String) {
        if (!warmedSystems.add(system)) return
        val ids = sortedSetOf<Int>()
        db.rawQuery(
            "SELECT DISTINCT converters FROM can_signal_parts WHERE system = ? AND converters != ''",
            arrayOf(system),
        ).use { c ->
            while (c.moveToNext()) {
                val raw = c.getString(0) ?: continue
                for (tok in raw.split(Regex("\\s+"))) {
                    val id = tok.toIntOrNull() ?: continue
                    if (id !in converterCache) ids.add(id)
                }
            }
        }
        if (ids.isEmpty()) return

        for (chunk in ids.chunked(400)) {
            val marks = chunk.joinToString(",") { "?" }
            val args = chunk.map { it.toString() }.toTypedArray()

            val coeffs = HashMap<Int, MutableList<Double>>()
            db.rawQuery(
                "SELECT converter, value FROM converter_coefficients WHERE converter IN ($marks) ORDER BY converter, idx",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    coeffs.getOrPut(c.getInt(0)) { mutableListOf() }.add(c.getDouble(1))
                }
            }

            val points = HashMap<Int, MutableList<Pair<Double, Double>>>()
            db.rawQuery(
                "SELECT converter, x, y FROM converter_map WHERE converter IN ($marks) ORDER BY converter, idx",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    points.getOrPut(c.getInt(0)) { mutableListOf() }.add(c.getDouble(1) to c.getDouble(2))
                }
            }

            val states = HashMap<Int, MutableList<HondaConverterState>>()
            db.rawQuery(
                "SELECT converter, low, high, text, led FROM converter_states WHERE converter IN ($marks) ORDER BY converter, idx",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    states.getOrPut(c.getInt(0)) { mutableListOf() }.add(
                        HondaConverterState(
                            low = c.getDouble(1),
                            high = c.getDouble(2),
                            text = c.getString(3) ?: "",
                            led = if (c.isNull(4)) 0 else c.getInt(4),
                        ),
                    )
                }
            }

            val found = HashSet<Int>()
            db.rawQuery(
                "SELECT c.id, c.equation, c.name, COALESCE(u.name, '') FROM converters c LEFT JOIN units u ON u.id = c.out_unit WHERE c.id IN ($marks)",
                args,
            ).use { c ->
                while (c.moveToNext()) {
                    val id = c.getInt(0)
                    found.add(id)
                    converterCache[id] = HondaConverter(
                        id = id,
                        equation = c.getInt(1),
                        name = c.getString(2) ?: "",
                        unit = c.getString(3) ?: "",
                        coefficients = coeffs[id].orEmpty(),
                        points = points[id].orEmpty(),
                        states = states[id].orEmpty(),
                    )
                }
            }
            for (id in chunk) {
                if (id !in found) converterCache[id] = null
            }
        }
    }

    suspend fun signalHelp(system: String, symbol: String): HondaSignalHelp? {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery(
                    """
                    SELECT h.key, h.body, h.stopped
                    FROM signal_help_links l
                    JOIN signal_help h ON h.key = l.key
                    WHERE l.system = ? AND l.symbol = ?
                    LIMIT 1
                    """.trimIndent(),
                    arrayOf(system, symbol),
                ).use { c ->
                    if (c.moveToFirst()) {
                        HondaSignalHelp(
                            key = c.getString(0) ?: "",
                            body = c.getString(1) ?: "",
                            stopped = !c.isNull(2) && c.getInt(2) != 0,
                        )
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun ecuSystems(): List<String> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery("SELECT DISTINCT system FROM ecus ORDER BY system", null).use { c ->
                    val out = ArrayList<String>()
                    while (c.moveToNext()) out.add(c.getString(0))
                    out
                }
            }
        }
    }

    suspend fun matchEcu(system: String, ecuId: String): HondaEcuEntry? {
        val db = ensureOpen()
        val id = ecuId.trim().uppercase(Locale.US)
        if (id.isEmpty()) return null
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                val entries = db.rawQuery(
                    "SELECT system, id_pattern, name FROM ecus WHERE system = ?",
                    arrayOf(system),
                ).use { c ->
                    val list = ArrayList<HondaEcuEntry>()
                    while (c.moveToNext()) {
                        list.add(
                            HondaEcuEntry(
                                system = c.getString(0) ?: "",
                                idPattern = c.getString(1) ?: "",
                                name = c.getString(2) ?: "",
                            ),
                        )
                    }
                    list
                }
                HondaIdentityDecoder.matchEcuEntry(entries, id)
            }
        }
    }

    suspend fun diaghSystems(): List<String> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery("SELECT DISTINCT system FROM diagh_dtc_map ORDER BY system", null).use { c ->
                    val out = ArrayList<String>()
                    while (c.moveToNext()) out.add(c.getString(0))
                    out
                }
            }
        }
    }

    suspend fun diaghDtcMap(system: String): List<HondaDiagHDtcBit> {
        val db = ensureOpen()
        return withContext(Dispatchers.IO) {
            synchronized(queryLock) {
                db.rawQuery(
                    "SELECT honda_main, honda_sub, symbol, address, mask FROM diagh_dtc_map WHERE system = ? ORDER BY rowid",
                    arrayOf(system),
                ).use { c ->
                    val list = ArrayList<HondaDiagHDtcBit>()
                    while (c.moveToNext()) {
                        list.add(
                            HondaDiagHDtcBit(
                                main = c.getInt(0),
                                sub = c.getInt(1),
                                symbol = c.getString(2) ?: "",
                                address = c.getInt(3),
                                mask = c.getInt(4),
                            ),
                        )
                    }
                    list
                }
            }
        }
    }

    override fun close() {
        synchronized(queryLock) {
            runCatching { database?.close() }
            database = null
            converterCache.clear()
            signalCache.clear()
            didCache.clear()
            warmedSystems.clear()
            cachedStats = null
        }
    }

    private data class SignalPartRow(
        val signalId: Int,
        val symbol: String,
        val description: String,
        val unit: String,
        val offset: Int,
        val mask: Long,
        val convertersRaw: String,
    )

    companion object {
        const val ASSET_PATH = "honda/hondascan.db.bin"
        const val DB_DIR_NAME = "honda"
        const val DB_FILE_NAME = "hondascan.db"
        private const val DB_META_NAME = "hondascan.db.meta"
        private const val DB_ASSET_VERSION = "hds-3.105.12-501d4ba"
        private const val EXPECTED_RAW_BYTES = 21_422_080L
        private const val MAX_EXTRACTED_BYTES = 48L * 1024 * 1024

        fun openFile(file: File): HondaDatabaseStore = HondaDatabaseStore(null, file)

        private fun escapeLike(raw: String): String =
            raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    }
}
