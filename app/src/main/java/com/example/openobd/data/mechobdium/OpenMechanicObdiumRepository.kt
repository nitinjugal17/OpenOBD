package com.example.openobd.data.mechobdium

import android.content.Context
import com.example.openobd.domain.caruspex.TorqueExpressionEvaluator
import com.example.openobd.domain.mechobdium.MechObdiumCoverageStats
import com.example.openobd.domain.mechobdium.MechObdiumDtcFilter
import com.example.openobd.domain.mechobdium.ObdiumDtc
import com.example.openobd.domain.mechobdium.ObdiumModelPid
import com.example.openobd.domain.mechobdium.ObdiumOfflineExplainer
import com.example.openobd.domain.mechobdium.ObdiumOfflineExplanation
import com.example.openobd.domain.mechobdium.ObdiumPidInfo
import com.example.openobd.domain.mechobdium.ObdiumReplayEntry
import com.example.openobd.domain.mechobdium.OpenMechanicDtc
import com.example.openobd.domain.mechobdium.OpenMechanicObdiumSyncEngine
import com.example.openobd.domain.mechobdium.SyncedMechObdiumDtc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Fully offline, zero-network lazy repository loading gzipped `.bin` bundles in `assets/mechobdium/`
 * (`50.9 KB` total):
 * - `open_mechanic_dtcs.bin` (`522` curated severity+category DTCs, `MIT`)
 * - `obdium_dtcs.bin` (`4,655` DTC descriptions, `GPL-3.0`)
 * - `obdium_model_pids.bin` (`127` GM Extended Mode-22 PIDs, `GPL-3.0`)
 * - `obdium_pid_infos.bin` (`165` standard Mode-01 PID reference specs, `GPL-3.0`)
 * - `obdium_replay_requests.bin` (`1,127` real recorded OBD-II responses, `GPL-3.0`, strictly `REPLAY`)
 */
class OpenMechanicObdiumRepository(
    private val openAsset: (String) -> InputStream,
) {
    constructor(context: Context) : this({ path -> context.applicationContext.assets.open(path) })

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    @Volatile private var loaded = false
    @Volatile private var openMechanicDtcs: List<OpenMechanicDtc> = emptyList()
    @Volatile private var obdiumDtcs: List<ObdiumDtc> = emptyList()
    @Volatile private var unifiedDtcs: Map<String, SyncedMechObdiumDtc> = emptyMap()
    @Volatile private var modelPids: List<ObdiumModelPid> = emptyList()
    @Volatile private var pidInfos: List<ObdiumPidInfo> = emptyList()
    @Volatile private var pidInfosByKey: Map<String, ObdiumPidInfo> = emptyMap()
    @Volatile private var replayEntries: List<ObdiumReplayEntry> = emptyList()

    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                val om = readGzipJson<List<OpenMechanicDtc>>("mechobdium/open_mechanic_dtcs.bin").orEmpty()
                val ob = readGzipJson<List<ObdiumDtc>>("mechobdium/obdium_dtcs.bin").orEmpty()
                val mp = readGzipJson<List<ObdiumModelPid>>("mechobdium/obdium_model_pids.bin").orEmpty()
                val pi = readGzipJson<List<ObdiumPidInfo>>("mechobdium/obdium_pid_infos.bin").orEmpty()
                val rp = readGzipJson<List<ObdiumReplayEntry>>("mechobdium/obdium_replay_requests.bin").orEmpty()

                openMechanicDtcs = om
                obdiumDtcs = ob
                unifiedDtcs = OpenMechanicObdiumSyncEngine.buildUnifiedDtcMap(om, ob)
                modelPids = mp
                pidInfos = pi
                pidInfosByKey = pi.associateBy { "${it.mode.uppercase(Locale.US)}${it.pid.uppercase(Locale.US)}" }
                replayEntries = rp
                loaded = true
            }
        }
    }

    private inline fun <reified T> readGzipJson(assetPath: String): T? = runCatching {
        openAsset(assetPath).use { raw ->
            GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { reader ->
                json.decodeFromString<T>(reader.readText())
            }
        }
    }.getOrNull()

    fun isLoaded(): Boolean = loaded

    fun lookupDtc(code: String): SyncedMechObdiumDtc? =
        unifiedDtcs[code.trim().uppercase(Locale.US)]

    fun lookupOpenMechanic(code: String): OpenMechanicDtc? =
        unifiedDtcs[code.trim().uppercase(Locale.US)]?.openMechanic

    fun lookupObdiumDescription(code: String): String? =
        unifiedDtcs[code.trim().uppercase(Locale.US)]?.obdiumDescription

    fun explainOffline(code: String): ObdiumOfflineExplanation? =
        ObdiumOfflineExplainer.explainCodeStructure(code)

    fun searchDtcs(
        query: String,
        filter: MechObdiumDtcFilter = MechObdiumDtcFilter.ALL,
        limit: Int = 120,
    ): List<SyncedMechObdiumDtc> {
        val q = query.trim().lowercase(Locale.US)
        return unifiedDtcs.values.asSequence()
            .filter { entry ->
                when (filter) {
                    MechObdiumDtcFilter.ALL -> true
                    MechObdiumDtcFilter.OPEN_MECHANIC -> entry.openMechanic != null
                    MechObdiumDtcFilter.OBDIUM -> entry.obdiumDescription != null
                    MechObdiumDtcFilter.CRITICAL -> entry.severity == "critical" || entry.severity == "do_not_drive"
                    MechObdiumDtcFilter.POWERTRAIN -> entry.code.startsWith("P")
                    MechObdiumDtcFilter.CHASSIS -> entry.code.startsWith("C")
                    MechObdiumDtcFilter.BODY -> entry.code.startsWith("B")
                    MechObdiumDtcFilter.NETWORK -> entry.code.startsWith("U")
                }
            }
            .filter { entry ->
                if (q.isEmpty()) true
                else entry.code.lowercase(Locale.US).contains(q) ||
                    entry.title.lowercase(Locale.US).contains(q) ||
                    entry.category.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    fun getAllModelPids(): List<ObdiumModelPid> = modelPids

    fun searchModelPids(query: String, limit: Int = 150): List<ObdiumModelPid> {
        val q = query.trim().lowercase(Locale.US)
        return modelPids.asSequence()
            .filter { p ->
                if (q.isEmpty()) true
                else p.pid.lowercase(Locale.US).contains(q) ||
                    p.description.lowercase(Locale.US).contains(q) ||
                    p.equation.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    /** Evaluates an OBDium Mode-22 equation offline using OpenOBD's shared `TorqueExpressionEvaluator`. */
    fun evaluateModelPidHex(equation: String, hexBytes: String): Result<Double> {
        val clean = hexBytes.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.length < 2 || clean.length % 2 != 0) {
            return Result.failure(IllegalArgumentException("Enter space-separated hex bytes (e.g. 64 or 0B B8)"))
        }
        val bytes = ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return TorqueExpressionEvaluator.evaluate(equation, bytes)
    }

    fun lookupPidInfo(mode: String, pid: String): ObdiumPidInfo? {
        val key = "${mode.trim().uppercase(Locale.US)}${pid.trim().uppercase(Locale.US)}"
        return pidInfosByKey[key]
    }

    fun searchPidInfos(query: String, limit: Int = 200): List<ObdiumPidInfo> {
        val q = query.trim().lowercase(Locale.US)
        return pidInfos.asSequence()
            .filter { p ->
                if (q.isEmpty()) true
                else "${p.mode}${p.pid}".lowercase(Locale.US).contains(q) ||
                    p.name.lowercase(Locale.US).contains(q) ||
                    p.unit.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    fun searchReplayEntries(query: String, prefix: String = "", limit: Int = 120): List<ObdiumReplayEntry> {
        val q = query.trim().lowercase(Locale.US)
        val pfx = prefix.trim().uppercase(Locale.US)
        return replayEntries.asSequence()
            .filter { e -> if (pfx.isEmpty()) true else e.request.startsWith(pfx) }
            .filter { e ->
                if (q.isEmpty()) true
                else e.request.lowercase(Locale.US).contains(q) ||
                    e.response.lowercase(Locale.US).contains(q) ||
                    e.requestType.lowercase(Locale.US).contains(q)
            }
            .take(limit)
            .toList()
    }

    fun findReplayResponse(requestHex: String): ObdiumReplayEntry? =
        OpenMechanicObdiumSyncEngine.findReplayResponse(replayEntries, requestHex)

    fun stats(): MechObdiumCoverageStats = MechObdiumCoverageStats(
        openMechanicDtcCount = openMechanicDtcs.size,
        obdiumDtcCount = obdiumDtcs.size,
        unionUniqueDtcCount = unifiedDtcs.size,
        obdiumModelPidCount = modelPids.size,
        obdiumMode01PidInfoCount = pidInfos.size,
        obdiumReplayFrameCount = replayEntries.size,
    )
}
