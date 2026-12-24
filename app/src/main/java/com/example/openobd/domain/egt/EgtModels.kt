package com.example.openobd.domain.egt

/**
 * Fuel profiles determining stoichiometric AFR, exhaust specific heat, and safe EGT limits.
 */
enum class EgtFuelType(
    val label: String,
    val stoichAfr: Double,
    val gammaExhaust: Double,
    val cpExhaustKjPerKgK: Double,
    val optimalMinC: Double,
    val warningTempC: Double,
    val criticalTempC: Double,
    val gaugeMaxC: Double,
    val baseIdleEgtC: Double,
    val peakLoadEgtC: Double,
) {
    GASOLINE(
        label = "Gasoline",
        stoichAfr = 14.7,
        gammaExhaust = 1.34,
        cpExhaustKjPerKgK = 1.15,
        optimalMinC = 380.0,
        warningTempC = 880.0,
        criticalTempC = 950.0,
        gaugeMaxC = 1100.0,
        baseIdleEgtC = 310.0,
        peakLoadEgtC = 890.0,
    ),
    DIESEL(
        label = "Diesel",
        stoichAfr = 14.5,
        gammaExhaust = 1.36,
        cpExhaustKjPerKgK = 1.12,
        optimalMinC = 220.0,
        warningTempC = 750.0,
        criticalTempC = 850.0,
        gaugeMaxC = 1000.0,
        baseIdleEgtC = 190.0,
        peakLoadEgtC = 760.0,
    ),
    E85(
        label = "E85",
        stoichAfr = 9.8,
        gammaExhaust = 1.33,
        cpExhaustKjPerKgK = 1.18,
        optimalMinC = 340.0,
        warningTempC = 830.0,
        criticalTempC = 910.0,
        gaugeMaxC = 1050.0,
        baseIdleEgtC = 275.0,
        peakLoadEgtC = 825.0,
    ),
    LPG(
        label = "LPG",
        stoichAfr = 15.5,
        gammaExhaust = 1.35,
        cpExhaustKjPerKgK = 1.16,
        optimalMinC = 360.0,
        warningTempC = 860.0,
        criticalTempC = 930.0,
        gaugeMaxC = 1080.0,
        baseIdleEgtC = 300.0,
        peakLoadEgtC = 875.0,
    ),
}

enum class EgtDataSource(val badge: String) {
    OBD_DIRECT_0178("ECU 0178"),
    CATALYST_013C("CAT 013C"),
    AIRFLOW_AFR_MODEL("MAF+AFR MODEL"),
    SIMULATION("SAFETY SIM"),
    NONE("WAITING"),
}

enum class EgtAlertZone(val label: String) {
    COOL("WARMING"),
    OPTIMAL("OPTIMAL"),
    WARM("ELEVATED"),
    CRITICAL("OVER-TEMP"),
}

/**
 * Optional secondary Mode 01 PIDs polled while the EGT monitor screen is visible.
 */
data class EgtObdSensorBundle(
    val egtBank1C: Double? = null,
    val catalystTempB1S1C: Double? = null,
    val commandedLambda: Double? = null,
    val baroKpa: Double? = null,
    val timingAdvanceDeg: Double? = null,
)

/**
 * User-tunable engine & turbocharger parameters for the turbine efficiency calculator.
 */
data class TurbineCalculatorConfig(
    val displacementL: Double = 2.0,
    val volumetricEfficiencyPct: Double = 85.0,
    val compressorEfficiencyPct: Double = 72.0,
    val mechanicalEfficiencyPct: Double = 95.0,
    val ambientPressureKpa: Double = 101.3,
) {
    fun normalized(): TurbineCalculatorConfig = copy(
        displacementL = displacementL.coerceIn(0.6, 8.0),
        volumetricEfficiencyPct = volumetricEfficiencyPct.coerceIn(50.0, 125.0),
        compressorEfficiencyPct = compressorEfficiencyPct.coerceIn(45.0, 88.0),
        mechanicalEfficiencyPct = mechanicalEfficiencyPct.coerceIn(80.0, 99.0),
        ambientPressureKpa = ambientPressureKpa.coerceIn(60.0, 110.0),
    )
}

/**
 * Single computed EGT + turbine thermodynamics telemetry point.
 */
data class EgtTelemetrySample(
    val timestampMs: Long,
    val egtC: Double,
    val source: EgtDataSource,
    val airflowGps: Double,
    val isAirflowEstimated: Boolean,
    val fuelFlowGps: Double,
    val exhaustMassFlowGps: Double,
    val lambda: Double,
    val isLambdaEstimated: Boolean,
    val afr: Double,
    val mapKpa: Double,
    val baroKpa: Double,
    val boostPsi: Double,
    val pressureRatio: Double,
    val compressorOutletTempC: Double,
    val compressorWorkKw: Double,
    val turbineIdealPowerKw: Double,
    val turbineEfficiencyPct: Double?,
    val turbineDeltaTC: Double,
    val alertZone: EgtAlertZone,
)

data class EgtPeakSummary(
    val maxEgtC: Double = 0.0,
    val maxExhaustFlowGps: Double = 0.0,
    val maxBoostPsi: Double = 0.0,
    val maxCompressorWorkKw: Double = 0.0,
    val avgTurbineEffPct: Double? = null,
    val sampleCount: Int = 0,
)

data class EgtMonitorUiState(
    val fuelType: EgtFuelType = EgtFuelType.GASOLINE,
    val turbineConfig: TurbineCalculatorConfig = TurbineCalculatorConfig(),
    val latest: EgtTelemetrySample? = null,
    val history: List<EgtTelemetrySample> = emptyList(),
    val peaks: EgtPeakSummary = EgtPeakSummary(),
    val isObdConnected: Boolean = false,
    val isSimulating: Boolean = false,
    val sensorBundle: EgtObdSensorBundle = EgtObdSensorBundle(),
    val statusHint: String = "Connect OBD-II adapter or start Safety Sim to monitor EGT & turbine efficiency.",
)
