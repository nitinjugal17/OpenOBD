package com.example.openobd.domain.tpms

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt

@Serializable
enum class TpmsPressureUnit(
    val label: String,
    val shortUnit: String,
    val decimals: Int,
) {
    PSI("PSI (US / UK / India)", "PSI", 1),
    BAR("bar (Europe / Metric)", "bar", 2),
    KPA("kPa (Australia / Japan / ISO)", "kPa", 0),
    KG_CM2("kg/cm² (Asia / India / CIS)", "kg/cm²", 2),
    ATM("atm (Standard Atmosphere)", "atm", 2),
}

@Serializable
enum class TpmsTempUnit(
    val label: String,
    val shortUnit: String,
) {
    CELSIUS("Celsius (°C)", "°C"),
    FAHRENHEIT("Fahrenheit (°F)", "°F"),
}

@Serializable
enum class TpmsMassUnit(
    val label: String,
    val shortUnit: String,
) {
    KG("Kilograms (kg)", "kg"),
    LB("Pounds (lb)", "lb"),
}

@Serializable
enum class TpmsVolumeUnit(
    val label: String,
    val shortUnit: String,
) {
    LITERS("Liters (L)", "L"),
    GALLONS("US Gallons (gal)", "gal"),
}

@Serializable
enum class TireSpeedRating(
    val code: String,
    val maxKmh: Int,
    val maxMph: Int,
    val description: String,
) {
    L("L", 120, 75, "Off-road / light truck"),
    M("M", 130, 81, "Temporary spare"),
    N("N", 140, 87, "Light commercial / spare"),
    P("P", 150, 93, "Economy / winter"),
    Q("Q", 160, 99, "Studless winter / SUV"),
    R("R", 170, 106, "Heavy-duty truck / van"),
    S("S", 180, 112, "Standard sedan / hatchback"),
    T("T", 190, 118, "Family sedan / crossover"),
    U("U", 200, 124, "Touring sedan"),
    H("H", 210, 130, "Sport sedan / touring"),
    V("V", 240, 149, "High performance"),
    W("W", 270, 168, "Exotic / ultra-high perf"),
    Y("Y", 300, 186, "Supercar / track"),
}

data class TireSizeSpec(
    val normalizedCode: String,
    val widthMm: Int,
    val aspectRatioPct: Int,
    val rimInches: Double,
    val sidewallMm: Double,
    val overallDiameterMm: Double,
    val circumferenceMm: Double,
    val revsPerKm: Double,
    val revsPerMile: Double,
)

data class TpmsObdVehicleContext(
    val isObdConnected: Boolean = false,
    val vin: String = "",
    val year: String = "",
    val make: String = "",
    val model: String = "",
    val engine: String = "",
    val obdFuelType: String = "",
    val obdProtocol: String = "",
    val ecuName: String = "",
    val liveAmbientTempC: Double? = null,
    val liveIntakeTempC: Double? = null,
    val liveFuelLevelPct: Int? = null,
    val liveSpeedKmh: Double? = null,
    val liveCoolantTempC: Double? = null,
    val liveBatteryVoltageV: Double? = null,
    val lastSyncedAtMs: Long = 0L,
) {
    val hasSavedIdentity: Boolean
        get() = year.isNotBlank() || make.isNotBlank() || model.isNotBlank() || vin.isNotBlank()

    val hasLiveTelemetry: Boolean
        get() = isObdConnected && (
            liveAmbientTempC != null ||
                liveIntakeTempC != null ||
                liveFuelLevelPct != null ||
                liveSpeedKmh != null ||
                liveCoolantTempC != null ||
                liveBatteryVoltageV != null
            )

    val effectiveAmbientTempC: Double?
        get() = liveAmbientTempC ?: liveIntakeTempC

    val sourceBadge: String
        get() = when {
            isObdConnected && hasLiveTelemetry && hasSavedIdentity -> "OBD + SAVED"
            isObdConnected && hasLiveTelemetry -> "OBD LIVE"
            isObdConnected -> "OBD READY"
            hasSavedIdentity -> "SAVED CAR"
            else -> "NOT SET"
        }

    fun displayTitle(): String {
        val parts = listOf(year, make, model, engine).filter { it.isNotBlank() }
        return when {
            parts.isNotEmpty() -> parts.joinToString(" ")
            vin.isNotBlank() -> "VIN $vin"
            else -> "Vehicle not set"
        }
    }
}

/**
 * Exact SI / imperial / regional tire parameter conversion utilities.
 */
object TpmsUnitConverter {
    const val BAR_TO_PSI = 14.503773773
    const val KPA_TO_PSI = 0.14503773773
    const val KG_CM2_TO_PSI = 14.223343307
    const val ATM_TO_PSI = 14.695948775
    const val KG_TO_LB = 2.2046226218
    const val LITER_TO_US_GAL = 0.2641720524
    const val KMH_TO_MPH = 0.6213711922

    fun fromPsi(psi: Double, unit: TpmsPressureUnit): Double = when (unit) {
        TpmsPressureUnit.PSI -> psi
        TpmsPressureUnit.BAR -> psi / BAR_TO_PSI
        TpmsPressureUnit.KPA -> psi / KPA_TO_PSI
        TpmsPressureUnit.KG_CM2 -> psi / KG_CM2_TO_PSI
        TpmsPressureUnit.ATM -> psi / ATM_TO_PSI
    }

    fun toPsi(value: Double, unit: TpmsPressureUnit): Double = when (unit) {
        TpmsPressureUnit.PSI -> value
        TpmsPressureUnit.BAR -> value * BAR_TO_PSI
        TpmsPressureUnit.KPA -> value * KPA_TO_PSI
        TpmsPressureUnit.KG_CM2 -> value * KG_CM2_TO_PSI
        TpmsPressureUnit.ATM -> value * ATM_TO_PSI
    }

    fun formatPressure(psi: Double, unit: TpmsPressureUnit): String {
        val v = fromPsi(psi, unit)
        val fmt = "%.${unit.decimals}f".format(Locale.US, v)
        return "$fmt ${unit.shortUnit}"
    }

    fun formatPressureValueOnly(psi: Double, unit: TpmsPressureUnit): String {
        val v = fromPsi(psi, unit)
        return "%.${unit.decimals}f".format(Locale.US, v)
    }

    fun formatPressureSignedDelta(deltaPsi: Double, unit: TpmsPressureUnit): String {
        val v = fromPsi(deltaPsi, unit)
        return "%+.${unit.decimals}f %s".format(Locale.US, v, unit.shortUnit)
    }

    /**
     * Builds a compact secondary readout showing common worldwide equivalents
     * excluding the currently active primary unit.
     */
    fun formatSecondaryPressures(psi: Double, primary: TpmsPressureUnit): String {
        val candidates = listOf(
            TpmsPressureUnit.PSI,
            TpmsPressureUnit.BAR,
            TpmsPressureUnit.KPA,
            TpmsPressureUnit.KG_CM2,
        ).filter { it != primary }
        return candidates.take(2).joinToString(" · ") { formatPressure(psi, it) }
    }

    fun formatAllPressures(psi: Double): String =
        TpmsPressureUnit.entries.joinToString(" · ") { formatPressure(psi, it) }

    fun fromCelsius(c: Double, unit: TpmsTempUnit): Double = when (unit) {
        TpmsTempUnit.CELSIUS -> c
        TpmsTempUnit.FAHRENHEIT -> (c * 9.0 / 5.0) + 32.0
    }

    fun toCelsius(value: Double, unit: TpmsTempUnit): Double = when (unit) {
        TpmsTempUnit.CELSIUS -> value
        TpmsTempUnit.FAHRENHEIT -> (value - 32.0) * 5.0 / 9.0
    }

    fun fromCelsiusDelta(deltaC: Double, unit: TpmsTempUnit): Double = when (unit) {
        TpmsTempUnit.CELSIUS -> deltaC
        TpmsTempUnit.FAHRENHEIT -> deltaC * 9.0 / 5.0
    }

    fun formatTemp(c: Double, unit: TpmsTempUnit, decimals: Int = 0): String {
        val v = fromCelsius(c, unit)
        return "%.${decimals}f%s".format(Locale.US, v, unit.shortUnit)
    }

    fun formatTempDelta(deltaC: Double, unit: TpmsTempUnit, decimals: Int = 0): String {
        val v = fromCelsiusDelta(deltaC, unit)
        return "%.${decimals}f%s".format(Locale.US, v, unit.shortUnit)
    }

    fun formatTempSignedDelta(deltaC: Double, unit: TpmsTempUnit, decimals: Int = 1): String {
        val v = fromCelsiusDelta(deltaC, unit)
        return "%+.${decimals}f%s".format(Locale.US, v, unit.shortUnit)
    }

    fun fromKg(kg: Double, unit: TpmsMassUnit): Double = when (unit) {
        TpmsMassUnit.KG -> kg
        TpmsMassUnit.LB -> kg * KG_TO_LB
    }

    fun toKg(value: Double, unit: TpmsMassUnit): Double = when (unit) {
        TpmsMassUnit.KG -> value
        TpmsMassUnit.LB -> value / KG_TO_LB
    }

    fun formatMass(kg: Double, unit: TpmsMassUnit): String {
        val v = fromKg(kg, unit)
        return "${v.roundToInt()} ${unit.shortUnit}"
    }

    fun fromLiters(liters: Double, unit: TpmsVolumeUnit): Double = when (unit) {
        TpmsVolumeUnit.LITERS -> liters
        TpmsVolumeUnit.GALLONS -> liters * LITER_TO_US_GAL
    }

    fun toLiters(value: Double, unit: TpmsVolumeUnit): Double = when (unit) {
        TpmsVolumeUnit.LITERS -> value
        TpmsVolumeUnit.GALLONS -> value / LITER_TO_US_GAL
    }

    fun formatVolume(liters: Double, unit: TpmsVolumeUnit): String {
        val v = fromLiters(liters, unit)
        return if (unit == TpmsVolumeUnit.LITERS) "${v.roundToInt()} L" else "${"%.1f".format(Locale.US, v)} gal"
    }

    fun formatSpeed(kmh: Double, imperial: Boolean): String = if (imperial) {
        "${(kmh * KMH_TO_MPH).roundToInt()} mph"
    } else {
        "${kmh.roundToInt()} km/h"
    }

    /**
     * Parses standard ISO metric tire markings such as `205/55 R16`, `225/45ZR17`, `195/65R15`,
     * or `P215/60R16 95H` and computes exact sidewall, outer diameter, circumference, and revs/km.
     */
    fun parseTireSizeSpec(raw: String): TireSizeSpec? {
        val cleaned = raw.trim().uppercase(Locale.US)
        if (cleaned.isEmpty()) return null
        val match = Regex("""(?:P|LT)?(\d{3})\s*/\s*(\d{2})\s*[A-Z]{0,2}\s*R?\s*(\d{2}(?:\.\d)?)""").find(cleaned)
            ?: return null
        val widthMm = match.groupValues[1].toIntOrNull() ?: return null
        val aspectPct = match.groupValues[2].toIntOrNull() ?: return null
        val rimIn = match.groupValues[3].toDoubleOrNull() ?: return null
        if (widthMm !in 105..405 || aspectPct !in 20..95 || rimIn !in 10.0..26.0) return null

        val sidewallMm = widthMm * (aspectPct / 100.0)
        val overallDiaMm = (rimIn * 25.4) + (2.0 * sidewallMm)
        val circMm = overallDiaMm * PI
        val revsKm = 1_000_000.0 / circMm
        val revsMi = 1_609_344.0 / circMm
        val rimLabel = if (rimIn == rimIn.roundToInt().toDouble()) rimIn.roundToInt().toString() else rimIn.toString()
        return TireSizeSpec(
            normalizedCode = "$widthMm/$aspectPct R$rimLabel",
            widthMm = widthMm,
            aspectRatioPct = aspectPct,
            rimInches = rimIn,
            sidewallMm = sidewallMm,
            overallDiameterMm = overallDiaMm,
            circumferenceMm = circMm,
            revsPerKm = revsKm,
            revsPerMile = revsMi,
        )
    }

    /**
     * Parses a standard OBD-II fuel type label (from Mode 01 PID 51 / `ecuInfo.fuelTypeLabel`)
     * into the TPMS fuel-density enum.
     */
    fun mapFuelTypeFromObdLabel(label: String?): TpmsFuelType? {
        val up = label?.uppercase(Locale.US)?.trim().orEmpty()
        if (up.isEmpty()) return null
        return when {
            up.contains("HYBRID") && up.contains("DIESEL") -> TpmsFuelType.DIESEL
            up.contains("HYBRID") -> TpmsFuelType.HYBRID
            up.contains("ELECTRIC") || up == "EV" -> TpmsFuelType.EV
            up.contains("E85") || up.contains("ETHANOL") || up.contains("FLEX") -> TpmsFuelType.E85
            up.contains("DIESEL") -> TpmsFuelType.DIESEL
            up.contains("GAS") || up.contains("PETROL") || up.contains("CNG") || up.contains("LPG") || up.contains("PROPANE") -> TpmsFuelType.GASOLINE
            else -> null
        }
    }

    /**
     * Parses OBD-II Mode 01 PID 2F (`41 2F XX`) fuel tank level percent (0..100).
     */
    fun parsePid2FFuelLevelPct(raw: String): Int? {
        val up = raw.uppercase(Locale.US)
        if (up.contains("NO DATA") || up.contains("ERROR")) return null
        val tokens = up.replace("\r", " ").replace("\n", " ").replace(">", " ")
            .split(Regex("\\s+"))
            .filter { it.length == 2 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        val idx = tokens.indexOf("41")
        if (idx < 0 || idx + 2 >= tokens.size || tokens[idx + 1] != "2F") return null
        val a = tokens[idx + 2].toIntOrNull(16) ?: return null
        return ((a * 100.0) / 255.0).roundToInt().coerceIn(0, 100)
    }
}
