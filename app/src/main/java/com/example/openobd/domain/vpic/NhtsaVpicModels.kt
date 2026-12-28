package com.example.openobd.domain.vpic

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

@Serializable
data class NhtsaVpicVinResult(
    val vin: String,
    val errorCode: String = "",
    val errorText: String = "",
    val suggestedVin: String = "",
    val make: String = "",
    val model: String = "",
    val modelYear: String = "",
    val trim: String = "",
    val series: String = "",
    val bodyClass: String = "",
    val vehicleType: String = "",
    val doors: String = "",
    val driveType: String = "",
    val manufacturer: String = "",
    val plantCity: String = "",
    val plantState: String = "",
    val plantCountry: String = "",
    val engineModel: String = "",
    val engineCylinders: String = "",
    val displacementL: String = "",
    val engineHp: String = "",
    val fuelTypePrimary: String = "",
    val fuelTypeSecondary: String = "",
    val electrificationLevel: String = "",
    val valveTrainDesign: String = "",
    val turbo: String = "",
    val transmissionStyle: String = "",
    val transmissionSpeeds: String = "",
    val gvwr: String = "",
    val airBagFront: String = "",
    val airBagSide: String = "",
    val airBagCurtain: String = "",
    val abs: String = "",
    val esc: String = "",
    val tpms: String = "",
    val steeringLocation: String = "",
    val note: String = "",
    val fetchedAtMs: Long = 0L,
    val sourceLabel: String = "NHTSA vPIC REST",
) {
    val displayTitle: String
        get() = listOf(modelYear, make, model, trim)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { vin }

    val isCheckDigitClean: Boolean
        get() = errorCode == "0" || errorCode.split(",").firstOrNull()?.trim() == "0"

    val isLikelyNonUsMarketVin: Boolean
        get() = NhtsaVpicParser.isLikelyIndianOrNonUsVin(vin)

    val engineSummary: String
        get() = buildList {
            displacementL.toDoubleOrNull()?.let { add(String.format(Locale.US, "%.1fL", it)) }
            if (engineCylinders.isNotBlank()) add("${engineCylinders}-cyl")
            if (engineModel.isNotBlank()) add(engineModel)
            if (engineHp.isNotBlank()) add("${engineHp} HP")
            if (fuelTypePrimary.isNotBlank()) add(fuelTypePrimary)
            if (turbo.equals("Yes", ignoreCase = true)) add("Turbo")
        }.joinToString(" · ")

    val plantSummary: String
        get() = listOf(plantCity, plantState, plantCountry)
            .filter { it.isNotBlank() }
            .joinToString(", ")

    val transmissionSummary: String
        get() = listOfNotNull(
            transmissionSpeeds.takeIf { it.isNotBlank() }?.let { "${it}-speed" },
            transmissionStyle.takeIf { it.isNotBlank() },
        ).joinToString(" ")
}

@Serializable
data class NhtsaWmiResult(
    val wmi: String,
    val commonName: String = "",
    val make: String = "",
    val manufacturerName: String = "",
    val parentCompanyName: String = "",
    val vehicleType: String = "",
    val fetchedAtMs: Long = 0L,
    val sourceLabel: String = "NHTSA vPIC REST",
)

@Serializable
data class NhtsaModelEntry(
    val makeId: Int,
    val makeName: String,
    val modelId: Int,
    val modelName: String,
)

@Serializable
data class NhtsaOfflineDbStatus(
    val isInstalled: Boolean = false,
    val fileName: String = "",
    val sizeBytes: Long = 0L,
    val detectedTables: List<String> = emptyList(),
)

object NhtsaVpicParser {
    private val json = Json { ignoreUnknownKeys = true }

    private fun JsonObject.cleanStr(key: String): String {
        val raw = this[key]?.jsonPrimitive?.content.orEmpty().trim()
        return if (raw.equals("null", ignoreCase = true) || raw.equals("Not Applicable", ignoreCase = true)) {
            ""
        } else {
            raw
        }
    }

    fun normalizeVin(raw: String): String =
        raw.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "")

    fun isValidVinFormat(vin: String): Boolean {
        val v = normalizeVin(vin)
        return v.length == 17 && v.none { it == 'I' || it == 'O' || it == 'Q' }
    }

    fun isLikelyIndianOrNonUsVin(vin: String): Boolean {
        val v = normalizeVin(vin)
        if (v.length < 3) return false
        val first2 = v.substring(0, 2)
        // India WMI block: MA-ME, MZ; also note many Indian cars omit ISO check digit
        return first2 in setOf("MA", "MB", "MC", "MD", "ME", "MZ")
    }

    fun parseDecodeVinValuesExtended(
        rawJson: String,
        fallbackVin: String,
        nowMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "NHTSA vPIC REST",
    ): Result<NhtsaVpicVinResult> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val results = root["Results"]?.jsonArray
            ?: error("Missing Results array in NHTSA vPIC response")
        val row = results.firstOrNull()?.jsonObject
            ?: error("Empty Results array for VIN $fallbackVin")
        NhtsaVpicVinResult(
            vin = row.cleanStr("VIN").ifBlank { normalizeVin(fallbackVin) },
            errorCode = row.cleanStr("ErrorCode"),
            errorText = row.cleanStr("ErrorText"),
            suggestedVin = row.cleanStr("SuggestedVIN"),
            make = row.cleanStr("Make"),
            model = row.cleanStr("Model"),
            modelYear = row.cleanStr("ModelYear"),
            trim = row.cleanStr("Trim"),
            series = row.cleanStr("Series"),
            bodyClass = row.cleanStr("BodyClass"),
            vehicleType = row.cleanStr("VehicleType"),
            doors = row.cleanStr("Doors"),
            driveType = row.cleanStr("DriveType"),
            manufacturer = row.cleanStr("Manufacturer"),
            plantCity = row.cleanStr("PlantCity"),
            plantState = row.cleanStr("PlantState"),
            plantCountry = row.cleanStr("PlantCountry"),
            engineModel = row.cleanStr("EngineModel"),
            engineCylinders = row.cleanStr("EngineCylinders"),
            displacementL = row.cleanStr("DisplacementL"),
            engineHp = row.cleanStr("EngineHP"),
            fuelTypePrimary = row.cleanStr("FuelTypePrimary"),
            fuelTypeSecondary = row.cleanStr("FuelTypeSecondary"),
            electrificationLevel = row.cleanStr("ElectrificationLevel"),
            valveTrainDesign = row.cleanStr("ValveTrainDesign"),
            turbo = row.cleanStr("Turbo"),
            transmissionStyle = row.cleanStr("TransmissionStyle"),
            transmissionSpeeds = row.cleanStr("TransmissionSpeeds"),
            gvwr = row.cleanStr("GVWR"),
            airBagFront = row.cleanStr("AirBagLocFront"),
            airBagSide = row.cleanStr("AirBagLocSide"),
            airBagCurtain = row.cleanStr("AirBagLocCurtain"),
            abs = row.cleanStr("ABS"),
            esc = row.cleanStr("ESC"),
            tpms = row.cleanStr("TPMS"),
            steeringLocation = row.cleanStr("SteeringLocation"),
            note = row.cleanStr("Note"),
            fetchedAtMs = nowMs,
            sourceLabel = sourceLabel,
        )
    }

    fun parseDecodeWmi(
        rawJson: String,
        wmi: String,
        nowMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "NHTSA vPIC REST",
    ): Result<List<NhtsaWmiResult>> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val results = root["Results"]?.jsonArray ?: return@runCatching emptyList()
        val cleanWmi = normalizeVin(wmi).take(3)
        results.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val make = obj.cleanStr("Make")
            val mfr = obj.cleanStr("ManufacturerName")
            val common = obj.cleanStr("CommonName")
            if (make.isBlank() && mfr.isBlank() && common.isBlank()) return@mapNotNull null
            NhtsaWmiResult(
                wmi = cleanWmi,
                commonName = common,
                make = make,
                manufacturerName = mfr,
                parentCompanyName = obj.cleanStr("ParentCompanyName"),
                vehicleType = obj.cleanStr("VehicleType"),
                fetchedAtMs = nowMs,
                sourceLabel = sourceLabel,
            )
        }
    }

    fun parseModelsForMakeYear(rawJson: String): Result<List<NhtsaModelEntry>> = runCatching {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val results = root["Results"]?.jsonArray ?: return@runCatching emptyList()
        results.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val modelName = obj.cleanStr("Model_Name")
            val makeName = obj.cleanStr("Make_Name")
            if (modelName.isBlank()) return@mapNotNull null
            NhtsaModelEntry(
                makeId = obj.cleanStr("Make_ID").toIntOrNull() ?: 0,
                makeName = makeName,
                modelId = obj.cleanStr("Model_ID").toIntOrNull() ?: 0,
                modelName = modelName,
            )
        }.distinctBy { "${it.makeName.uppercase(Locale.US)}:${it.modelName.uppercase(Locale.US)}" }
            .sortedBy { it.modelName.lowercase(Locale.US) }
    }
}
