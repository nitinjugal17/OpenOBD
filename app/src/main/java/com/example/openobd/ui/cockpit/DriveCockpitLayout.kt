package com.example.openobd.ui.cockpit

import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.DashboardLayoutConfig
import com.example.openobd.domain.dashboard.TelemetryMetric
import com.example.openobd.domain.dyno.LivePowerSample
import com.example.openobd.domain.egt.EgtMonitorUiState
import com.example.openobd.domain.fuel.FuelEconomySnapshot
import com.example.openobd.domain.obd.DpfSnapshot
import com.example.openobd.domain.tpms.TirePosition
import com.example.openobd.domain.tpms.TpmsUiState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CockpitFormFactor {
    COMPACT_PORTRAIT,
    COMPACT_LANDSCAPE,
    MEDIUM_PORTRAIT,
    EXPANDED_TABLET,
}

enum class CockpitLayoutOverride(val shortLabel: String) {
    AUTO("AUTO"),
    LANDSCAPE("LAND"),
    PORTRAIT("PORT"),
    WIDE_RACE("RACE"),
}

enum class CockpitTileTone {
    NORMAL,
    GOOD,
    CAUTION,
    CRITICAL,
    MUTED,
}

data class CockpitMetricCell(
    val id: String,
    val label: String,
    val value: String,
    val unit: String,
    val tone: CockpitTileTone = CockpitTileTone.NORMAL,
    val subText: String? = null,
)

/**
 * Pure-Kotlin adaptive form-factor resolver ensuring the one-window driving cockpit
 * displays all live telemetry cleanly across phones, landscape dash mounts, foldables,
 * tablets, and split-screen multi-window panes.
 */
object CockpitLayoutResolver {
    fun resolve(
        maxWidthDp: Float,
        maxHeightDp: Float,
        override: CockpitLayoutOverride = CockpitLayoutOverride.AUTO,
    ): CockpitFormFactor = when (override) {
        CockpitLayoutOverride.PORTRAIT -> CockpitFormFactor.COMPACT_PORTRAIT
        CockpitLayoutOverride.LANDSCAPE -> CockpitFormFactor.COMPACT_LANDSCAPE
        CockpitLayoutOverride.WIDE_RACE -> CockpitFormFactor.EXPANDED_TABLET
        CockpitLayoutOverride.AUTO -> when {
            maxWidthDp >= 820f && maxHeightDp >= 520f -> CockpitFormFactor.EXPANDED_TABLET
            maxWidthDp >= 520f && maxHeightDp < 520f -> CockpitFormFactor.COMPACT_LANDSCAPE
            maxWidthDp > maxHeightDp && maxWidthDp >= 520f -> CockpitFormFactor.COMPACT_LANDSCAPE
            maxWidthDp >= 600f && maxHeightDp >= 520f -> CockpitFormFactor.MEDIUM_PORTRAIT
            else -> CockpitFormFactor.COMPACT_PORTRAIT
        }
    }

    /**
     * Picks a balanced column count so every selected telemetry option fits inside a
     * single non-scrolling viewport without excessive row height compression.
     */
    fun gridColumns(formFactor: CockpitFormFactor, itemCount: Int): Int {
        val count = itemCount.coerceAtLeast(1)
        return when (formFactor) {
            CockpitFormFactor.COMPACT_PORTRAIT -> when {
                count <= 4 -> 2
                count <= 12 -> 3
                else -> 4
            }
            CockpitFormFactor.MEDIUM_PORTRAIT -> when {
                count <= 6 -> 3
                count <= 16 -> 4
                else -> 5
            }
            CockpitFormFactor.COMPACT_LANDSCAPE -> landscapeLeftColumns(count)
            CockpitFormFactor.EXPANDED_TABLET -> landscapeLeftColumns(count)
        }
    }

    fun landscapeLeftColumns(pinnedCount: Int): Int = when {
        pinnedCount <= 2 -> 1
        pinnedCount <= 6 -> 2
        pinnedCount <= 15 -> 3
        else -> 4
    }

    fun dashboardGridColumns(availableWidthDp: Float): Int = when {
        availableWidthDp >= 900f -> 4
        availableWidthDp >= 580f -> 3
        else -> 2
    }

    fun dockFitsWithoutScroll(maxWidthDp: Float): Boolean = maxWidthDp >= 560f
}

object CockpitMetricsFormatter {

    fun coolant(snapshot: VehicleHealthSnapshot?, units: UnitSystem): CockpitMetricCell {
        val c = snapshot?.coolantTempC
        val (v, u) = UnitFormatter.formatTemp(c, units)
        val tone = when {
            c == null -> CockpitTileTone.MUTED
            c >= 108.0 -> CockpitTileTone.CRITICAL
            c >= 100.0 -> CockpitTileTone.CAUTION
            c in 78.0..98.0 -> CockpitTileTone.GOOD
            else -> CockpitTileTone.NORMAL
        }
        return CockpitMetricCell("coolant", "COOLANT", v, u, tone)
    }

    fun intake(snapshot: VehicleHealthSnapshot?, units: UnitSystem): CockpitMetricCell {
        val c = snapshot?.intakeAirTempC
        val (v, u) = UnitFormatter.formatTemp(c, units)
        val tone = when {
            c == null -> CockpitTileTone.MUTED
            c >= 60.0 -> CockpitTileTone.CRITICAL
            c >= 45.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.NORMAL
        }
        return CockpitMetricCell("iat", "INTAKE", v, u, tone)
    }

    fun voltage(snapshot: VehicleHealthSnapshot?, batterySohPct: Double?): CockpitMetricCell {
        val volt = snapshot?.voltageV
        val tone = when {
            volt == null -> CockpitTileTone.MUTED
            volt < 11.6 || volt > 15.2 -> CockpitTileTone.CRITICAL
            volt < 12.1 || volt > 14.9 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.GOOD
        }
        return CockpitMetricCell(
            id = "volt",
            label = "BATTERY",
            value = volt?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
            unit = "V",
            tone = tone,
            subText = batterySohPct?.let { "SOH ${it.roundToInt()}%" },
        )
    }

    fun load(snapshot: VehicleHealthSnapshot?): CockpitMetricCell {
        val l = snapshot?.engineLoadPercent
        val tone = when {
            l == null -> CockpitTileTone.MUTED
            l >= 92.0 -> CockpitTileTone.CRITICAL
            l >= 78.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.NORMAL
        }
        return CockpitMetricCell("load", "LOAD", l?.roundToInt()?.toString() ?: "--", "%", tone)
    }

    fun throttle(snapshot: VehicleHealthSnapshot?): CockpitMetricCell {
        val t = snapshot?.throttlePercent
        return CockpitMetricCell(
            id = "tps",
            label = "THROTTLE",
            value = t?.roundToInt()?.toString() ?: "--",
            unit = "%",
            tone = if (t == null) CockpitTileTone.MUTED else CockpitTileTone.NORMAL,
        )
    }

    fun maf(snapshot: VehicleHealthSnapshot?): CockpitMetricCell {
        val m = snapshot?.mafGramsPerSec
        return CockpitMetricCell(
            id = "maf",
            label = "MAF",
            value = m?.let { String.format(Locale.US, "%.1f", it) } ?: "--",
            unit = "g/s",
            tone = if (m == null) CockpitTileTone.MUTED else CockpitTileTone.NORMAL,
        )
    }

    fun boostOrMap(snapshot: VehicleHealthSnapshot?, units: UnitSystem): CockpitMetricCell {
        val kpa = snapshot?.mapKpa
        val (v, u) = UnitFormatter.formatPressure(kpa, units)
        val tone = when {
            kpa == null -> CockpitTileTone.MUTED
            kpa >= 230.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.NORMAL
        }
        return CockpitMetricCell("map", "MAP", v, u, tone)
    }

    fun fuelTrim(snapshot: VehicleHealthSnapshot?): CockpitMetricCell {
        val comb = snapshot?.combinedFuelTrimPercent ?: snapshot?.stftPercent ?: snapshot?.ltftPercent
        val tone = when {
            comb == null -> CockpitTileTone.MUTED
            abs(comb) >= 18.0 -> CockpitTileTone.CRITICAL
            abs(comb) >= 10.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.GOOD
        }
        return CockpitMetricCell(
            id = "trim",
            label = "TRIM",
            value = comb?.let { String.format(Locale.US, "%+.1f", it) } ?: "--",
            unit = "%",
            tone = tone,
            subText = if (snapshot?.stftPercent != null && snapshot.ltftPercent != null) {
                String.format(Locale.US, "S%+.0f L%+.0f", snapshot.stftPercent, snapshot.ltftPercent)
            } else null,
        )
    }

    fun economy(fuel: FuelEconomySnapshot, units: UnitSystem): CockpitMetricCell {
        val (valStr, unitStr) = fuel.formatInstant(units)
        val (avgStr, _) = fuel.formatTripAvg(units)
        val tone = when {
            !fuel.hasValidSample -> CockpitTileTone.MUTED
            fuel.efficiencyScore >= 75 -> CockpitTileTone.GOOD
            fuel.efficiencyScore >= 50 -> CockpitTileTone.NORMAL
            else -> CockpitTileTone.CAUTION
        }
        return CockpitMetricCell(
            id = "econ",
            label = "ECON",
            value = valStr,
            unit = unitStr,
            tone = tone,
            subText = if (fuel.hasValidSample) "Avg $avgStr · ${fuel.grade.label}" else null,
        )
    }

    fun livePower(sample: LivePowerSample?, units: UnitSystem): CockpitMetricCell {
        val tqUnit = if (units == UnitSystem.METRIC) "Nm" else "lb-ft"
        val tq = sample?.let { if (units == UnitSystem.METRIC) it.wheelTorqueNm else it.wheelTorqueFtLb }
        return CockpitMetricCell(
            id = "power",
            label = "POWER",
            value = sample?.wheelHp?.roundToInt()?.toString() ?: "--",
            unit = "WHP",
            tone = if (sample == null) CockpitTileTone.MUTED else CockpitTileTone.NORMAL,
            subText = tq?.let { "${it.roundToInt()} $tqUnit" },
        )
    }

    fun egt(egtState: EgtMonitorUiState, units: UnitSystem): CockpitMetricCell {
        val tempC = egtState.latest?.egtC
        val (v, u) = UnitFormatter.formatTemp(tempC, units)
        val eff = egtState.latest?.turbineEfficiencyPct
        val tone = when {
            tempC == null -> CockpitTileTone.MUTED
            tempC >= 900.0 -> CockpitTileTone.CRITICAL
            tempC >= 780.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.NORMAL
        }
        return CockpitMetricCell(
            id = "egt",
            label = "EGT",
            value = v,
            unit = u,
            tone = tone,
            subText = eff?.let { "Turb ${it.roundToInt()}%" },
        )
    }

    fun dpf(dpfSnapshot: DpfSnapshot?): CockpitMetricCell {
        val soot = dpfSnapshot?.sootLoadPct
        val tone = when {
            soot == null -> CockpitTileTone.MUTED
            dpfSnapshot.regenActive -> CockpitTileTone.CAUTION
            soot >= 85.0 -> CockpitTileTone.CRITICAL
            soot >= 65.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.GOOD
        }
        return CockpitMetricCell(
            id = "dpf",
            label = "DPF",
            value = soot?.roundToInt()?.toString() ?: "--",
            unit = "%",
            tone = tone,
            subText = if (dpfSnapshot?.regenActive == true) "REGEN" else null,
        )
    }

    fun dtc(dtcCount: Int, anomalyCount: Int): CockpitMetricCell {
        val tone = when {
            dtcCount > 0 -> CockpitTileTone.CRITICAL
            anomalyCount > 0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.GOOD
        }
        return CockpitMetricCell(
            id = "dtc",
            label = "DTC / ALERT",
            value = "$dtcCount",
            unit = if (anomalyCount > 0) "+$anomalyCount!" else "OK",
            tone = tone,
        )
    }

    fun acoustic(findingCount: Int, latestSplDb: Double?): CockpitMetricCell {
        val tone = when {
            findingCount > 0 -> CockpitTileTone.CAUTION
            latestSplDb != null -> CockpitTileTone.GOOD
            else -> CockpitTileTone.MUTED
        }
        return CockpitMetricCell(
            id = "noise",
            label = "NOISE",
            value = latestSplDb?.roundToInt()?.toString() ?: "--",
            unit = "dB",
            tone = tone,
            subText = if (findingCount > 0) "$findingCount issue${if (findingCount == 1) "" else "s"}" else "Mapped",
        )
    }

    fun fromTelemetryMetric(
        metric: TelemetryMetric,
        snapshot: VehicleHealthSnapshot?,
        fuel: FuelEconomySnapshot,
        units: UnitSystem,
        batterySohPct: Double? = null,
        peakRaw: Double? = null,
        usesAtrvFallback: Boolean = false,
        maxRpmOverride: Int = 8000,
        redlineRpmOverride: Int = 6200,
    ): CockpitMetricCell = when (metric) {
        TelemetryMetric.COOLANT_TEMP -> coolant(snapshot, units).let { cell ->
            val peak = peakRaw?.let { UnitFormatter.formatTemp(it, units).first }
            if (peak != null) cell.copy(subText = "Pk $peak") else cell
        }
        TelemetryMetric.BATTERY_VOLT -> voltage(snapshot, batterySohPct).let { cell ->
            val sub = buildList {
                if (usesAtrvFallback) add("ATRV")
                batterySohPct?.let { add("SOH ${it.roundToInt()}%") }
            }.joinToString(" · ").ifEmpty { null }
            cell.copy(subText = sub)
        }
        TelemetryMetric.COMBINED_TRIM -> fuelTrim(snapshot)
        TelemetryMetric.FUEL_ECONOMY -> economy(fuel, units)
        else -> {
            val formatted = metric.formatMetric(
                snapshot = snapshot,
                unitSystem = units,
                peakRaw = peakRaw,
                usesAtrvFallback = usesAtrvFallback,
                maxRpmOverride = maxRpmOverride,
                redlineRpmOverride = redlineRpmOverride,
                fuelEconomy = fuel,
            )
            val tone = when {
                formatted.rawValue == null -> CockpitTileTone.MUTED
                formatted.isAlert -> CockpitTileTone.CRITICAL
                formatted.isWarning -> CockpitTileTone.CAUTION
                metric == TelemetryMetric.EFFICIENCY_SCORE && (formatted.rawValue >= 75.0) -> CockpitTileTone.GOOD
                (metric == TelemetryMetric.STFT || metric == TelemetryMetric.LTFT) &&
                    abs(formatted.rawValue) < 10.0 -> CockpitTileTone.GOOD
                else -> CockpitTileTone.NORMAL
            }
            CockpitMetricCell(
                id = "metric_${metric.name.lowercase(Locale.US)}",
                label = metric.shortLabel,
                value = formatted.valueText,
                unit = formatted.unitText,
                tone = tone,
                subText = formatted.peakValueText?.let { "Pk $it" },
            )
        }
    }

    /**
     * Converts the user's selected [DashboardLayoutConfig.pinnedMetrics] in exact chosen order
     * so every selected option appears inside the one-window Drive Cockpit.
     */
    fun fromDashboardLayout(
        layout: DashboardLayoutConfig,
        snapshot: VehicleHealthSnapshot?,
        fuel: FuelEconomySnapshot,
        units: UnitSystem,
        batterySohPct: Double? = null,
        sessionPeaks: Map<TelemetryMetric, Double> = emptyMap(),
        usesAtrvFallback: Boolean = false,
    ): List<CockpitMetricCell> {
        val selected = layout.pinnedMetrics.distinct().ifEmpty { DashboardLayoutConfig.DEFAULT.pinnedMetrics }
        return selected.map { metric ->
            fromTelemetryMetric(
                metric = metric,
                snapshot = snapshot,
                fuel = fuel,
                units = units,
                batterySohPct = batterySohPct,
                peakRaw = sessionPeaks[metric],
                usesAtrvFallback = usesAtrvFallback,
                maxRpmOverride = layout.maxRpm,
                redlineRpmOverride = layout.redlineRpm,
            )
        }
    }

    fun tpmsCornerText(tpms: TpmsUiState, pos: TirePosition, units: UnitSystem): Pair<String, CockpitTileTone> {
        val reading = tpms.readings[pos] ?: return "--" to CockpitTileTone.MUTED
        val text = if (units == UnitSystem.METRIC) {
            String.format(Locale.US, "%.1f", reading.pressurePsi * 0.0689476)
        } else {
            String.format(Locale.US, "%.0f", reading.pressurePsi)
        }
        val tone = when {
            reading.isFastLeak || reading.pressurePsi < 24.0 -> CockpitTileTone.CRITICAL
            reading.isLeaking || reading.pressurePsi < 28.0 || reading.pressurePsi > 44.0 -> CockpitTileTone.CAUTION
            else -> CockpitTileTone.GOOD
        }
        return text to tone
    }
}
