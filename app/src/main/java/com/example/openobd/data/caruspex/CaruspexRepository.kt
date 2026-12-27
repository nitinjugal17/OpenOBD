package com.example.openobd.data.caruspex

import android.content.Context
import com.example.openobd.domain.caruspex.CaruspexBrand
import com.example.openobd.domain.caruspex.CaruspexCountry
import com.example.openobd.domain.caruspex.CaruspexDimensions
import com.example.openobd.domain.caruspex.CaruspexDtcDetail
import com.example.openobd.domain.caruspex.CaruspexDtcEntry
import com.example.openobd.domain.caruspex.CaruspexDtcFamily
import com.example.openobd.domain.caruspex.CaruspexEcuAddress
import com.example.openobd.domain.caruspex.CaruspexEngineCodes
import com.example.openobd.domain.caruspex.CaruspexGeneration
import com.example.openobd.domain.caruspex.CaruspexJdmFrameRule
import com.example.openobd.domain.caruspex.CaruspexObdbAlias
import com.example.openobd.domain.caruspex.CaruspexPidDef
import com.example.openobd.domain.caruspex.CaruspexPidPack
import com.example.openobd.domain.caruspex.CaruspexRecall
import com.example.openobd.domain.caruspex.CaruspexServiceGuide
import com.example.openobd.domain.caruspex.CaruspexSocketInfo
import com.example.openobd.domain.caruspex.CaruspexStats
import com.example.openobd.domain.caruspex.CaruspexTriageItem
import com.example.openobd.domain.caruspex.CaruspexVinDecodeResult
import com.example.openobd.domain.caruspex.CaruspexVinDecoder
import com.example.openobd.domain.caruspex.CaruspexVinModelRule
import com.example.openobd.domain.caruspex.CaruspexWmi
import com.example.openobd.domain.caruspex.TriageBucket
import com.example.openobd.domain.obd.DtcRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater

/**
 * Fully offline, zero-network repository for SenseiIssei/Caruspex datasets:
 * - catalog.bin (572 brands, 8,751 generations, 1,279 WMIs, 1,752 dimensions, 253 OBD sockets, 48 engine sets, 86 OBDb aliases)
 * - dtc.bin (9,364 generic + 6,757 brand DTCs across 36 families + 81 detail cards)
 * - recalls.bin (RCL1\n block-zlib: 85 brands, 12,949 RDW + NHTSA recalls, inflated per brand on demand)
 * - ecus.bin (35 brands, 625 UDS ECU address entries)
 * - pids.bin (35 EV & brand Torque PID packs, 454 PIDs, exact per-pack license preserved)
 * - vin_extra.bin (5,086 VIN model rules + 759 JDM chassis frame rules)
 * - service_guides.bin (198 button-sequence service/oil reset guides + 21 workshop-only entries)
 */
class CaruspexRepository private constructor(
    private val openAsset: (String) -> InputStream,
) {

    private class CatalogCache(
        val brands: List<CaruspexBrand>,
        val generations: List<CaruspexGeneration>,
        val generationsByKey: Map<String, CaruspexGeneration>,
        val wmiMap: Map<String, CaruspexWmi>,
        val countries: List<CaruspexCountry>,
        val obdbAliases: List<CaruspexObdbAlias>,
        val socketCount: Int,
    )

    private class DtcCache(
        val genericEntries: List<CaruspexDtcEntry>,
        val genericByCode: Map<String, CaruspexDtcEntry>,
        val families: List<CaruspexDtcFamily>,
        val familyRegex: Map<String, Regex>,
        val brandByFamily: Map<String, List<CaruspexDtcEntry>>,
        val brandMapByFamily: Map<String, Map<String, CaruspexDtcEntry>>,
        val totalBrandCodes: Int,
    )

    private class RecallIndex(
        val fetchedDate: String,
        val offsetsByBrand: Map<String, Pair<Int, Int>>,
        val body: ByteArray,
    )

    private class VinExtraCache(
        val modelRules: List<CaruspexVinModelRule>,
        val jdmFrames: List<CaruspexJdmFrameRule>,
    )

    private class ServiceCache(
        val guides: List<CaruspexServiceGuide>,
        val menuCount: Int,
        val workshopCount: Int,
    )

    @Volatile private var catalogCache: CatalogCache? = null
    @Volatile private var dtcCache: DtcCache? = null
    @Volatile private var recallIndexCache: RecallIndex? = null
    @Volatile private var ecuCache: Map<String, List<CaruspexEcuAddress>>? = null
    @Volatile private var pidPacksCache: List<CaruspexPidPack>? = null
    @Volatile private var vinExtraCache: VinExtraCache? = null
    @Volatile private var serviceCache: ServiceCache? = null

    private fun readGzipJsonString(fileName: String): String {
        openAsset(fileName).use { input ->
            GZIPInputStream(input).bufferedReader(Charsets.UTF_8).use { reader ->
                return reader.readText()
            }
        }
    }

    private fun ensureCatalog(): CatalogCache {
        catalogCache?.let { return it }
        synchronized(this) {
            catalogCache?.let { return it }
            val root = JSONObject(readGzipJsonString("catalog.bin"))

            val brandsArr = root.getJSONArray("brands")
            val brands = List(brandsArr.length()) { i ->
                val b = brandsArr.getJSONArray(i)
                CaruspexBrand(b.getString(0), b.safeStr(1), b.safeStr(2))
            }

            val dimMap = mutableMapOf<String, CaruspexDimensions>()
            val measObj = root.optJSONObject("measured")
            if (measObj != null) {
                val keys = measObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val a = measObj.getJSONArray(k)
                    dimMap[k] = CaruspexDimensions(
                        lengthMm = a.optInt(0),
                        widthMm = a.optInt(1),
                        heightMm = a.optInt(2),
                        wheelbaseMm = a.optInt(3),
                        trackMm = a.optInt(4),
                        massKg = a.optInt(5),
                        wikidataId = a.safeStr(6),
                        sourceDoc = a.safeStr(7),
                    )
                }
            }

            val socketMap = mutableMapOf<String, CaruspexSocketInfo>()
            val sockObj = root.optJSONObject("sockets")
            if (sockObj != null) {
                val keys = sockObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val a = sockObj.getJSONArray(k)
                    socketMap[k] = CaruspexSocketInfo(a.getString(0), a.optBoolean(1))
                }
            }

            val engMap = mutableMapOf<String, CaruspexEngineCodes>()
            val engObj = root.optJSONObject("engines")
            if (engObj != null) {
                val keys = engObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val a = engObj.getJSONArray(k)
                    engMap[k] = CaruspexEngineCodes(a.safeStr(0), a.safeStr(1))
                }
            }

            val gensArr = root.getJSONArray("generations")
            val byKey = HashMap<String, CaruspexGeneration>(gensArr.length())
            val gens = List(gensArr.length()) { i ->
                val g = gensArr.getJSONArray(i)
                val key = "${g.getString(0)}|${g.getString(1)}|${g.getString(2)}"
                val socketSpot = socketMap[key] ?: socketCodeToInfo(g.optInt(17), g.optBoolean(18))
                CaruspexGeneration(
                    brand = g.getString(0),
                    model = g.getString(1),
                    generation = g.getString(2),
                    yearFrom = g.optInt(3),
                    yearTo = g.optInt(4),
                    bodyCode = g.optInt(5),
                    powertrainMask = g.optInt(6),
                    connectorCode = g.optInt(7),
                    lateConnectorCode = g.optInt(8),
                    connectorChangeYear = g.optInt(9),
                    busCode = g.optInt(10),
                    protocolOrder = g.safeStr(11),
                    locationCode = g.optInt(12),
                    note = g.safeStr(13),
                    vinModelCodes = g.safeStr(14),
                    aliases = g.safeStr(15),
                    usMarket = g.optBoolean(16),
                    socketSpot = socketSpot,
                    dimensions = dimMap[key],
                    engines = engMap[key],
                ).also { byKey[key] = it }
            }

            val wmiArr = root.getJSONArray("wmi")
            val wmiMap = HashMap<String, CaruspexWmi>(wmiArr.length())
            for (i in 0 until wmiArr.length()) {
                val w = wmiArr.getJSONArray(i)
                val code = w.getString(0).uppercase(Locale.US)
                wmiMap[code] = CaruspexWmi(
                    wmi = code,
                    manufacturer = w.safeStr(1),
                    brands = w.safeStr(2),
                    yearRule = w.optInt(3),
                    codeRule = w.optInt(4),
                    countryOverride = w.safeStr(5),
                )
            }

            val countriesArr = root.getJSONArray("countries")
            val countries = List(countriesArr.length()) { i ->
                val c = countriesArr.getJSONArray(i)
                CaruspexCountry(c.safeStr(0), c.safeStr(1), c.safeStr(2), c.safeStr(3))
            }

            val aliasesArr = root.optJSONArray("obdbAliases") ?: JSONArray()
            val aliases = List(aliasesArr.length()) { i ->
                val a = aliasesArr.getJSONArray(i)
                CaruspexObdbAlias(a.safeStr(0), a.safeStr(1), a.safeStr(2))
            }

            return CatalogCache(brands, gens, byKey, wmiMap, countries, aliases, socketMap.size).also {
                catalogCache = it
            }
        }
    }

    private fun socketCodeToInfo(code: Int, covered: Boolean): CaruspexSocketInfo? {
        val spot = when (code) {
            1 -> "dash_left"
            2 -> "dash_right"
            3 -> "above_pedals"
            4 -> "below_column"
            5 -> "footwell_left"
            6 -> "fusebox_lower"
            7 -> "console_front"
            8 -> "console_side"
            9 -> "passenger"
            10 -> "rear_console"
            11 -> "engine"
            12 -> "seat"
            else -> return null
        }
        return CaruspexSocketInfo(spot, covered)
    }

    private fun ensureDtc(): DtcCache {
        dtcCache?.let { return it }
        synchronized(this) {
            dtcCache?.let { return it }
            val root = JSONObject(readGzipJsonString("dtc.bin"))

            val phrasesArr = root.getJSONArray("phrases")
            val phrases = Array(phrasesArr.length()) { phrasesArr.getString(it) }

            val systemsArr = root.getJSONArray("systems")
            val systems = Array(systemsArr.length()) { systemsArr.getString(it) }

            val detailsArr = root.getJSONArray("details")
            val details = Array(detailsArr.length()) { i ->
                val d = detailsArr.getJSONArray(i)
                val causesArr = d.getJSONArray(1)
                val checksArr = d.getJSONArray(2)
                CaruspexDtcDetail(
                    warningNote = d.safeStr(0),
                    causes = List(causesArr.length()) { causesArr.getString(it) },
                    checks = List(checksArr.length()) { checksArr.getString(it) },
                    costClass = d.optInt(3),
                )
            }

            val zonesArr = root.getJSONArray("zones")
            val zones = List(zonesArr.length()) { i ->
                val z = zonesArr.getJSONArray(i)
                Triple(z.getInt(0)..z.getInt(1), z.getInt(2), z.safeStr(3))
            }

            fun compose(whatIdx: Int, args: String, howIdx: Int, lead: Boolean): String {
                val rawPart = phrases.getOrElse(whatIdx) { "" }
                val filledPart = if (args.isEmpty()) {
                    rawPart
                } else {
                    val vals = args.split('|')
                    var res = rawPart
                    for (idx in vals.indices) {
                        res = res.replace("%${idx + 1}", vals[idx])
                    }
                    res
                }
                if (howIdx < 0) return filledPart
                val fault = phrases.getOrElse(howIdx) { "" }
                return if (lead) "$fault: $filledPart" else "$filledPart - $fault"
            }

            fun zoneForCode(code: String): String {
                if (code.length < 4 || code[0] != 'P') return ""
                val num = code.substring(1).toIntOrNull(16) ?: return ""
                return zones.firstOrNull { num in it.first }?.third ?: ""
            }

            val genericList = ArrayList<CaruspexDtcEntry>(9500)
            val genericByCode = HashMap<String, CaruspexDtcEntry>(10000)

            val codesArr = root.getJSONArray("codes")
            for (i in 0 until codesArr.length()) {
                val r = codesArr.getJSONArray(i)
                val code = r.getString(0).uppercase(Locale.US)
                val sysIdx = r.optInt(3)
                val detIdx = r.optInt(4, -1)
                val entry = CaruspexDtcEntry(
                    code = code,
                    description = r.safeStr(1),
                    severity = r.optInt(2),
                    systemName = systems.getOrElse(sysIdx) { "General" },
                    zoneHint = zoneForCode(code),
                    detail = if (detIdx in details.indices) details[detIdx] else null,
                    familyKey = "GENERIC",
                    familyLabel = "Generic (SAE/ISO)",
                    isThrottleRelated = r.optBoolean(5),
                    isUnconfirmed = r.optBoolean(6),
                )
                genericList.add(entry)
                genericByCode[code] = entry
            }

            val compArr = root.getJSONArray("composed")
            for (i in 0 until compArr.length()) {
                val r = compArr.getJSONArray(i)
                val code = r.getString(0).uppercase(Locale.US)
                val sysIdx = r.optInt(7)
                val detIdx = r.optInt(8, -1)
                val entry = CaruspexDtcEntry(
                    code = code,
                    description = compose(r.getInt(1), r.safeStr(2), r.optInt(3, -1), r.optInt(4) == 1),
                    severity = r.optInt(6),
                    systemName = systems.getOrElse(sysIdx) { "General" },
                    zoneHint = zoneForCode(code),
                    detail = if (detIdx in details.indices) details[detIdx] else null,
                    familyKey = "GENERIC",
                    familyLabel = "Generic (SAE/ISO)",
                    isUnconfirmed = r.optInt(5) == 1,
                )
                genericList.add(entry)
                genericByCode.putIfAbsent(code, entry)
            }
            genericList.sortBy { it.code }

            val famArr = root.getJSONArray("families")
            val families = mutableListOf<CaruspexDtcFamily>()
            val famRegex = mutableMapOf<String, Regex>()
            val brandByFam = mutableMapOf<String, List<CaruspexDtcEntry>>()
            val brandMapByFam = mutableMapOf<String, Map<String, CaruspexDtcEntry>>()
            var totalBrand = 0

            for (fi in 0 until famArr.length()) {
                val fo = famArr.getJSONObject(fi)
                val key = fo.getString("key")
                val label = fo.getString("label")
                val match = fo.safeStr("match")
                val recArr = fo.getJSONArray("codes")
                val varObj = fo.optJSONObject("variants")
                val scopesArr = fo.optJSONArray("scopes")
                val scopes = if (scopesArr != null) {
                    List(scopesArr.length()) { si ->
                        val sa = scopesArr.getJSONArray(si)
                        Triple(sa.safeStr(0), sa.safeStr(1), sa.safeStr(2))
                    }
                } else emptyList()

                val list = ArrayList<CaruspexDtcEntry>(recArr.length())
                val map = HashMap<String, CaruspexDtcEntry>(recArr.length() + 4)

                for (ri in 0 until recArr.length()) {
                    val r = recArr.getJSONArray(ri)
                    val code = r.getString(0).uppercase(Locale.US)
                    val desc: String
                    val isUnconf: Boolean
                    if (r.length() >= 11 && r.safeStr(1).isEmpty()) {
                        desc = compose(r.getInt(7), r.safeStr(8), r.optInt(9, -1), r.optBoolean(10))
                        isUnconf = r.optBoolean(6)
                    } else {
                        desc = r.safeStr(1)
                        isUnconf = r.optBoolean(6)
                    }
                    val sysIdx = r.optInt(3)
                    val detIdx = r.optInt(4, -1)
                    val scopeNote = scopes.firstOrNull { code >= it.first && code <= it.second }?.third ?: ""
                    val entry = CaruspexDtcEntry(
                        code = code,
                        description = desc,
                        severity = r.optInt(2),
                        systemName = systems.getOrElse(sysIdx) { "General" },
                        zoneHint = zoneForCode(code),
                        detail = if (detIdx in details.indices) details[detIdx] else null,
                        familyKey = key,
                        familyLabel = label,
                        isThrottleRelated = r.optBoolean(5),
                        isUnconfirmed = isUnconf,
                        variantNote = varObj?.safeStr(code).orEmpty(),
                        scopeNote = scopeNote,
                    )
                    list.add(entry)
                    map[code] = entry
                }
                families.add(CaruspexDtcFamily(key, label, match, list.size))
                if (match.isNotBlank()) {
                    runCatching { famRegex[key] = Regex(match, RegexOption.IGNORE_CASE) }
                }
                brandByFam[key] = list
                brandMapByFam[key] = map
                totalBrand += list.size
            }

            return DtcCache(genericList, genericByCode, families, famRegex, brandByFam, brandMapByFam, totalBrand).also {
                dtcCache = it
            }
        }
    }

    private fun inflateZlib(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): String {
        val inflater = Inflater()
        return try {
            inflater.setInput(bytes, offset, length)
            val out = ByteArrayOutputStream(length * 3)
            val buf = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) break
                out.write(buf, 0, count)
            }
            out.toString("UTF-8")
        } finally {
            inflater.end()
        }
    }

    private fun formatIsoDate(raw: String): String {
        return if (raw.length == 8 && raw.all { it.isDigit() }) {
            "${raw.substring(0, 4)}-${raw.substring(4, 6)}-${raw.substring(6, 8)}"
        } else raw
    }

    private fun ensureRecallIndex(): RecallIndex {
        recallIndexCache?.let { return it }
        synchronized(this) {
            recallIndexCache?.let { return it }
            val raw = openAsset("recalls.bin").use { it.readBytes() }
            require(raw.size > 9 && raw[0] == 'R'.code.toByte() && raw[1] == 'C'.code.toByte() && raw[2] == 'L'.code.toByte() && raw[3] == '1'.code.toByte() && raw[4] == '\n'.code.toByte()) {
                "Invalid recalls.bin header"
            }
            val dirLen = ByteBuffer.wrap(raw, 5, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val dirText = inflateZlib(raw, 9, dirLen)
            val lines = dirText.lines().filter { it.isNotBlank() }
            val fetchedDate = if (lines.isNotEmpty()) formatIsoDate(lines[0]) else ""
            val map = LinkedHashMap<String, Pair<Int, Int>>(lines.size)
            for (i in 1 until lines.size) {
                val parts = lines[i].split('\t')
                if (parts.size >= 3) {
                    val off = parts[1].toIntOrNull() ?: continue
                    val len = parts[2].toIntOrNull() ?: continue
                    map[parts[0]] = off to len
                }
            }
            val body = raw.copyOfRange(9 + dirLen, raw.size)
            return RecallIndex(fetchedDate, map, body).also { recallIndexCache = it }
        }
    }

    private fun ensureEcus(): Map<String, List<CaruspexEcuAddress>> {
        ecuCache?.let { return it }
        synchronized(this) {
            ecuCache?.let { return it }
            val root = JSONObject(readGzipJsonString("ecus.bin"))
            val map = LinkedHashMap<String, List<CaruspexEcuAddress>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val brand = keys.next()
                val arr = root.getJSONArray(brand)
                map[brand] = List(arr.length()) { i ->
                    val r = arr.getJSONArray(i)
                    CaruspexEcuAddress(
                        brand = brand,
                        kind = r.safeStr(0),
                        requestHex = r.safeStr(1),
                        responseHex = r.safeStr(2),
                        bits = r.optInt(3, 11),
                        name = r.safeStr(4),
                        note = r.safeStr(5),
                    )
                }
            }
            return map.also { ecuCache = it }
        }
    }

    private fun ensurePidPacks(): List<CaruspexPidPack> {
        pidPacksCache?.let { return it }
        synchronized(this) {
            pidPacksCache?.let { return it }
            val arr = JSONArray(readGzipJsonString("pids.bin"))
            val list = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val matchArr = o.optJSONArray("matches") ?: JSONArray()
                val pidArr = o.optJSONArray("pids") ?: JSONArray()
                CaruspexPidPack(
                    id = o.getString("id"),
                    title = o.safeStr("title"),
                    category = o.safeStr("category"),
                    license = o.safeStr("license", "MIT"),
                    matches = List(matchArr.length()) { matchArr.getString(it) },
                    source = o.safeStr("source"),
                    pids = List(pidArr.length()) { pi ->
                        val p = pidArr.getJSONObject(pi)
                        CaruspexPidDef(
                            name = p.safeStr("name"),
                            shortName = p.safeStr("shortName"),
                            modePid = p.safeStr("modePid"),
                            equation = p.safeStr("equation"),
                            min = p.optDouble("min", 0.0),
                            max = p.optDouble("max", 0.0),
                            unit = p.safeStr("unit"),
                            header = p.safeStr("header"),
                            response = p.safeStr("response"),
                        )
                    },
                )
            }
            return list.also { pidPacksCache = it }
        }
    }

    private fun ensureVinExtra(): VinExtraCache {
        vinExtraCache?.let { return it }
        synchronized(this) {
            vinExtraCache?.let { return it }
            val root = JSONObject(readGzipJsonString("vin_extra.bin"))
            val mArr = root.getJSONArray("models")
            val models = List(mArr.length()) { i ->
                val r = mArr.getJSONArray(i)
                CaruspexVinModelRule(
                    wmi = r.safeStr(0).uppercase(Locale.US),
                    atIndex = r.optInt(1),
                    codes = r.safeStr(2).split(' ').filter { it.isNotBlank() }.map { it.uppercase(Locale.US) }.toSet(),
                    brand = r.safeStr(3),
                    model = r.safeStr(4),
                    generation = r.safeStr(5),
                    yearFrom = r.safeStr(6),
                    yearTo = r.safeStr(7),
                )
            }
            val fArr = root.getJSONArray("frames")
            val frames = List(fArr.length()) { i ->
                val r = fArr.getJSONArray(i)
                CaruspexJdmFrameRule(
                    brand = r.safeStr(0),
                    model = r.safeStr(1),
                    generation = r.safeStr(2),
                    yearFrom = r.safeStr(3),
                    yearTo = r.safeStr(4),
                    codes = r.safeStr(5).split(' ').filter { it.isNotBlank() }.map { it.uppercase(Locale.US) }.toSet(),
                )
            }
            return VinExtraCache(models, frames).also { vinExtraCache = it }
        }
    }

    private fun ensureServiceGuides(): ServiceCache {
        serviceCache?.let { return it }
        synchronized(this) {
            serviceCache?.let { return it }
            val root = JSONObject(readGzipJsonString("service_guides.bin"))
            fun parseArray(arr: JSONArray): List<CaruspexServiceGuide> = List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                val yrs = o.optJSONArray("years") ?: JSONArray()
                val steps = o.optJSONArray("steps") ?: JSONArray()
                val notes = o.optJSONArray("notes") ?: JSONArray()
                val sources = o.optJSONArray("sources") ?: JSONArray()
                CaruspexServiceGuide(
                    brand = o.safeStr("brand"),
                    model = o.safeStr("model"),
                    generation = o.safeStr("generation"),
                    years = List(yrs.length()) { yrs.optInt(it) },
                    market = o.safeStr("market"),
                    resets = o.safeStr("resets"),
                    look = o.safeStr("look"),
                    steps = List(steps.length()) { steps.safeStr(it) },
                    notes = List(notes.length()) { notes.safeStr(it) },
                    sources = List(sources.length()) { sources.safeStr(it) },
                    workshopOnly = o.optBoolean("workshopOnly"),
                    advisedAgainst = o.optBoolean("advisedAgainst"),
                )
            }
            val menu = parseArray(root.optJSONArray("menuGuides") ?: JSONArray())
            val workshop = parseArray(root.optJSONArray("workshopOnly") ?: JSONArray())
            return ServiceCache(menu + workshop, menu.size, workshop.size).also { serviceCache = it }
        }
    }

    // ---- Public suspend APIs ----

    suspend fun loadStats(): CaruspexStats = withContext(Dispatchers.IO) {
        val cat = ensureCatalog()
        val dtc = ensureDtc()
        val rec = ensureRecallIndex()
        val ecu = ensureEcus()
        val pids = ensurePidPacks()
        val vin = ensureVinExtra()
        val svc = ensureServiceGuides()
        CaruspexStats(
            brands = cat.brands.size,
            generations = cat.generations.size,
            wmis = cat.wmiMap.size,
            sockets = cat.socketCount,
            genericDtcs = dtc.genericEntries.size,
            brandDtcs = dtc.totalBrandCodes,
            dtcFamilies = dtc.families.size,
            recallBrands = rec.offsetsByBrand.size,
            recallsFetchedDate = rec.fetchedDate,
            ecuBrands = ecu.size,
            ecuAddresses = ecu.values.sumOf { it.size },
            pidPacks = pids.size,
            pidCount = pids.sumOf { it.pids.size },
            vinModelRules = vin.modelRules.size,
            jdmFrameRules = vin.jdmFrames.size,
            serviceGuides = svc.menuCount,
            workshopOnlyGuides = svc.workshopCount,
            obdbAliases = cat.obdbAliases.size,
        )
    }

    suspend fun loadBrands(): List<CaruspexBrand> = withContext(Dispatchers.IO) { ensureCatalog().brands }
    suspend fun loadGenerations(): List<CaruspexGeneration> = withContext(Dispatchers.IO) { ensureCatalog().generations }
    suspend fun loadObdbAliases(): List<CaruspexObdbAlias> = withContext(Dispatchers.IO) { ensureCatalog().obdbAliases }
    suspend fun loadDtcFamilies(): List<CaruspexDtcFamily> = withContext(Dispatchers.IO) { ensureDtc().families }
    suspend fun loadRecallBrands(): List<String> = withContext(Dispatchers.IO) { ensureRecallIndex().offsetsByBrand.keys.sorted() }
    suspend fun loadRecallsFetchedDate(): String = withContext(Dispatchers.IO) { ensureRecallIndex().fetchedDate }
    suspend fun loadEcuBrands(): List<String> = withContext(Dispatchers.IO) { ensureEcus().keys.sorted() }
    suspend fun loadPidPacks(): List<CaruspexPidPack> = withContext(Dispatchers.IO) { ensurePidPacks() }
    suspend fun loadServiceGuides(): List<CaruspexServiceGuide> = withContext(Dispatchers.IO) { ensureServiceGuides().guides }

    suspend fun searchGenerations(query: String, brandFilter: String = "ALL", limit: Int = 80): List<CaruspexGeneration> =
        withContext(Dispatchers.IO) {
            val gens = ensureCatalog().generations
            val qRaw = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(query).trim().lowercase(Locale.US)
            val q = if (qRaw.contains("maruti")) qRaw.replace("maruti suzuki", "suzuki").replace("maruti", "suzuki").trim() else qRaw
            val rawTokens = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
            val tokens = rawTokens.filterNot { it.matches(Regex("^\\d{4}$")) }.ifEmpty { rawTokens }
            val bfRaw = brandFilter.trim()
            val bf = if (bfRaw.contains("maruti", ignoreCase = true)) "Suzuki" else bfRaw
            val strict = gens.asSequence()
                .filter { g ->
                    if (bf.isNotEmpty() && bf != "ALL" && !g.brand.equals(bf, ignoreCase = true)) return@filter false
                    if (tokens.isEmpty()) return@filter true
                    val hay = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(
                        "${g.brand} ${g.model} ${g.generation} ${g.aliases} ${g.vinModelCodes}",
                    ).lowercase(Locale.US)
                    tokens.all { hay.contains(it) }
                }
                .take(limit)
                .toList()
            if (strict.isNotEmpty() || tokens.size <= 1) return@withContext strict
            // Relaxed fallback when trim/engine tokens (e.g., "SX", "VXi", "1.5") prevent exact AND match
            gens.asSequence()
                .mapNotNull { g ->
                    if (bf.isNotEmpty() && bf != "ALL" && !g.brand.equals(bf, ignoreCase = true)) return@mapNotNull null
                    val hay = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(
                        "${g.brand} ${g.model} ${g.generation} ${g.aliases} ${g.vinModelCodes}",
                    ).lowercase(Locale.US)
                    val hitCount = tokens.count { hay.contains(it) }
                    val brandOk = tokens.any { g.brand.lowercase(Locale.US).contains(it) }
                    if (hitCount >= 2 || (brandOk && hitCount >= 1 && tokens.size == 2)) g to hitCount else null
                }
                .sortedByDescending { it.second }
                .take(limit)
                .map { it.first }
                .toList()
        }

    suspend fun decodeVin(rawInput: String): CaruspexVinDecodeResult = withContext(Dispatchers.IO) {
        val cat = ensureCatalog()
        val extra = ensureVinExtra()
        CaruspexVinDecoder.decode(
            rawInput = rawInput,
            wmiMap = cat.wmiMap,
            countries = cat.countries,
            modelRules = extra.modelRules,
            jdmFrames = extra.jdmFrames,
            generationsByKey = cat.generationsByKey,
        )
    }

    fun resolveFamilyKeyForMake(makeHint: String): String? {
        val mRaw = makeHint.trim().lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
        val m = if (mRaw.contains("maruti")) "suzuki" else mRaw
        if (m.isEmpty()) return null
        val dtc = ensureDtc()
        return dtc.familyRegex.entries.firstOrNull { it.value.containsMatchIn(m) }?.key
    }

    /** Fast lookup for inline enrichment in DtcDatabaseScreen & active DTC triage. */
    fun enrichDtcSync(code: String, makeHint: String = ""): CaruspexDtcEntry? {
        val clean = code.trim().uppercase(Locale.US)
        if (clean.isEmpty()) return null
        val dtc = ensureDtc()
        val famKey = resolveFamilyKeyForMake(makeHint)
        if (famKey != null) {
            dtc.brandMapByFamily[famKey]?.get(clean)?.let { return it }
        }
        return dtc.genericByCode[clean]
    }

    suspend fun enrichDtc(code: String, makeHint: String = ""): CaruspexDtcEntry? =
        withContext(Dispatchers.IO) { enrichDtcSync(code, makeHint) }

    suspend fun searchDtcs(
        query: String,
        familyKey: String = "ALL",
        minSeverity: Int = 0,
        limit: Int = 80,
    ): List<CaruspexDtcEntry> = withContext(Dispatchers.IO) {
        val dtc = ensureDtc()
        val q = query.trim().lowercase(Locale.US)
        val pool: Sequence<CaruspexDtcEntry> = when (familyKey) {
            "GENERIC" -> dtc.genericEntries.asSequence()
            "ALL" -> sequenceOf(dtc.genericEntries).flatten() + dtc.brandByFamily.values.asSequence().flatten()
            else -> (dtc.brandByFamily[familyKey] ?: emptyList()).asSequence()
        }
        val filtered = pool.filter { e ->
            e.severity >= minSeverity && (
                q.isEmpty() ||
                    e.code.lowercase(Locale.US).contains(q) ||
                    e.description.lowercase(Locale.US).contains(q) ||
                    e.systemName.lowercase(Locale.US).contains(q)
                )
        }
        if (q.isEmpty()) {
            filtered.take(limit).toList()
        } else {
            // Rank exact code hits first, then prefix hits, then substring hits
            filtered
                .sortedByDescending { e ->
                    val c = e.code.lowercase(Locale.US)
                    when {
                        c == q -> 3
                        c.startsWith(q) -> 2
                        c.contains(q) -> 1
                        else -> 0
                    }
                }
                .take(limit)
                .toList()
        }
    }

    suspend fun buildTriage(
        activeDtcs: List<DtcRecord>,
        makeHint: String = "",
        isMilFlashing: Boolean = false,
        hasRedWarningLight: Boolean = false,
    ): List<CaruspexTriageItem> = withContext(Dispatchers.IO) {
        activeDtcs.groupBy { it.code.trim().uppercase(Locale.US) }.map { (code, records) ->
            val rec = records.first()
            val modes = records.map { it.mode.displayLabel }.distinct().joinToString(", ")
            val info = enrichDtcSync(code, makeHint)
            val baseSev = info?.severity ?: when {
                code.startsWith("B00") || code.startsWith("C00") ||
                    code == "P0217" || code == "P0524" || code == "P1326" ||
                    code == "U0100" || code == "U0101" -> 4
                code.startsWith("P030") || code.startsWith("P07") || code.startsWith("U0") -> 3
                else -> 2
            }
            val isMisfire = code.startsWith("P030")
            val promoted = (isMilFlashing && isMisfire) || (hasRedWarningLight && baseSev >= 3)
            val effectiveSev = if (promoted) 4 else baseSev
            val bucket = when {
                effectiveSev >= 4 -> TriageBucket.STOP_NOW
                effectiveSev >= 2 -> TriageBucket.WORKSHOP_SOON
                else -> TriageBucket.CAN_WAIT
            }
            val reason = when {
                isMilFlashing && isMisfire -> "Flashing check-engine light with misfire can damage the catalytic converter quickly — stop safely."
                hasRedWarningLight && baseSev >= 3 -> "Combined with a red warning lamp — treat as immediate stop."
                else -> info?.driveAdvice ?: "Inspect fault code and live sensor trends."
            }
            CaruspexTriageItem(
                code = code,
                description = info?.description?.ifBlank { rec.description } ?: rec.description,
                bucket = bucket,
                severity = effectiveSev,
                reason = reason,
                costLabel = info?.detail?.costLabel ?: "Varies",
                ecuLabel = modes,
                promotedByWarningLight = promoted,
            )
        }.sortedWith(compareBy<CaruspexTriageItem> { it.bucket.ordinal }.thenByDescending { it.severity }.thenBy { it.code })
    }

    suspend fun loadRecallsForBrand(
        brand: String,
        modelFilter: String = "",
        yearFilter: Int = 0,
        limit: Int = 60,
    ): List<Pair<String, CaruspexRecall>> = withContext(Dispatchers.IO) {
        val idx = ensureRecallIndex()
        val normBrand = com.example.openobd.domain.bridge.VehicleMakeNormalizer.normalizeDiacritics(brand).trim().lowercase(Locale.US).let { b ->
            when {
                b.contains("maruti") -> "suzuki"
                b.contains("acura") -> "honda"
                b.contains("lexus") -> "toyota"
                b.contains("genesis") -> "hyundai"
                b.contains("infiniti") || b.contains("datsun") -> "nissan"
                b.contains("mini") -> "bmw"
                b.contains("ram") -> "dodge"
                b.contains("gmc") -> "chevrolet"
                b.contains("lincoln") -> "ford"
                b.contains("skoda") -> "skoda"
                b.contains("tata") -> "tata"
                b.contains("mahindra") -> "mahindra"
                else -> b
            }
        }
        val matchedKey = idx.offsetsByBrand.keys.firstOrNull { it.equals(normBrand, ignoreCase = true) }
            ?: idx.offsetsByBrand.keys.firstOrNull { it.equals(brand, ignoreCase = true) }
            ?: idx.offsetsByBrand.keys.firstOrNull { it.lowercase(Locale.US).contains(normBrand) }
            ?: return@withContext emptyList()
        val (offset, length) = idx.offsetsByBrand[matchedKey] ?: return@withContext emptyList()
        val block = inflateZlib(idx.body, offset, length)
        val lines = block.lines()
        val recallLines = lines.takeWhile { it.startsWith("R\t") }
        val qModel = modelFilter.trim().lowercase(Locale.US)
        val out = mutableListOf<Pair<String, CaruspexRecall>>()
        val seenNumbers = mutableSetOf<String>()

        for (line in lines) {
            if (!line.startsWith("G\t")) continue
            val gParts = line.split('\t')
            if (gParts.size < 4) continue
            val modelGen = "${gParts[1]} ${gParts[2]}"
            if (qModel.isNotEmpty() && !modelGen.lowercase(Locale.US).contains(qModel)) continue
            for (token in gParts[3].split(' ')) {
                val colon = token.indexOf(':')
                if (colon <= 0) continue
                val rIdx = token.substring(0, colon).toIntOrNull() ?: continue
                val years = token.substring(colon + 1).split('-')
                val yFrom = years.getOrNull(0)?.toIntOrNull() ?: 0
                val yTo = years.getOrNull(1)?.toIntOrNull() ?: yFrom
                if (yearFilter > 0) {
                    val after = if (recallLines.getOrNull(rIdx)?.startsWith("R\tus\t") == true) 0 else 1
                    if (yearFilter !in (yFrom - 1)..(yTo + after)) continue
                }
                val rLine = recallLines.getOrNull(rIdx) ?: continue
                val rp = rLine.split('\t')
                if (rp.size < 8) continue
                val num = rp[2]
                if (!seenNumbers.add("$num|$modelGen")) continue
                out.add(
                    modelGen to CaruspexRecall(
                        country = rp[1],
                        number = num,
                        date = formatIsoDate(rp[3]),
                        partsCodes = rp[4],
                        riskCodes = rp[5],
                        doNotDrive = rp[6].contains('d'),
                        parkOutside = rp[6].contains('o'),
                        text = rp[7],
                        yearFrom = yFrom,
                        yearTo = yTo,
                    )
                )
            }
        }
        out.sortedWith(
            compareByDescending<Pair<String, CaruspexRecall>> { it.second.doNotDrive }
                .thenByDescending { it.second.parkOutside }
                .thenByDescending { it.second.date }
        ).take(limit)
    }

    suspend fun loadEcusForBrand(brand: String): List<CaruspexEcuAddress> = withContext(Dispatchers.IO) {
        val ecus = ensureEcus()
        val norm = brand.trim().uppercase(Locale.US)
        ecus[norm]?.let { return@withContext it }
        val alias = when {
            norm.contains("VW") || norm.contains("VOLKSWAGEN") || norm.contains("AUDI") || norm.contains("SEAT") || norm.contains("SKODA") || norm.contains("ŠKODA") -> "VAG"
            norm.contains("ACURA") -> "HONDA"
            norm.contains("MARUTI") -> "SUZUKI"
            norm.contains("LEXUS") -> "TOYOTA"
            norm.contains("KIA") || norm.contains("GENESIS") -> "HYUNDAI"
            norm.contains("INFINITI") -> "NISSAN"
            norm.contains("MINI") -> "BMW"
            norm.contains("PEUGEOT") || norm.contains("CITRO") || norm.contains("DS") -> "PSA"
            norm.contains("CHEVROLET") || norm.contains("CADILLAC") || norm.contains("BUICK") || norm.contains("GMC") -> "GM"
            else -> ecus.keys.firstOrNull { norm.contains(it) || it.contains(norm) }
        }
        if (alias != null) ecus[alias].orEmpty() else emptyList()
    }

    suspend fun searchPidPacks(query: String): List<CaruspexPidPack> = withContext(Dispatchers.IO) {
        val packs = ensurePidPacks()
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return@withContext packs
        val rawTokens = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
        val tokens = rawTokens.filterNot { it.matches(Regex("^\\d{4}$")) }.ifEmpty { rawTokens }
        if (tokens.isEmpty()) return@withContext packs
        packs.filter { pk ->
            val hay = "${pk.title} ${pk.id} ${pk.matches.joinToString(" ")} ${pk.pids.joinToString(" ") { it.name }}".lowercase(Locale.US)
            tokens.all { hay.contains(it) }
        }
    }

    suspend fun searchServiceGuides(query: String, brandFilter: String = "ALL"): List<CaruspexServiceGuide> =
        withContext(Dispatchers.IO) {
            val guides = ensureServiceGuides().guides
            val qRaw = query.trim().lowercase(Locale.US)
            val q = if (qRaw.contains("maruti")) qRaw.replace("maruti suzuki", "suzuki").replace("maruti", "suzuki").trim() else qRaw
            val rawTokens = q.split(Regex("[^a-z0-9]+")).filter { it.length >= 2 }
            val tokens = rawTokens.filterNot { it.matches(Regex("^\\d{4}$")) }.ifEmpty { rawTokens }
            val bfRaw = brandFilter.trim()
            val bf = if (bfRaw.contains("maruti", ignoreCase = true)) "Suzuki" else bfRaw
            guides.filter { g ->
                if (bf.isNotEmpty() && bf != "ALL" && !g.brand.equals(bf, ignoreCase = true)) return@filter false
                if (tokens.isEmpty()) return@filter true
                val hay = "${g.brand} ${g.model} ${g.generation}".lowercase(Locale.US)
                tokens.all { hay.contains(it) }
            }
        }

    companion object {
        private fun JSONObject.safeStr(key: String, fallback: String = ""): String =
            if (isNull(key)) fallback else optString(key, fallback)

        private fun JSONArray.safeStr(index: Int, fallback: String = ""): String =
            if (isNull(index)) fallback else optString(index, fallback)

        private const val ASSET_PREFIX = "caruspex/"

        fun create(context: Context): CaruspexRepository {
            val assets = context.applicationContext.assets
            return CaruspexRepository { name -> assets.open("$ASSET_PREFIX$name") }
        }

        fun createForTesting(assetDir: File): CaruspexRepository {
            return CaruspexRepository { name -> File(assetDir, name).inputStream() }
        }
    }
}
