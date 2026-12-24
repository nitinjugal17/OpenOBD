package com.example.openobd

import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dyno.DrumDynoReportMetadata
import com.example.openobd.domain.dyno.DrumDynoSweepPreset
import com.example.openobd.domain.dyno.DynoVehicleConfig
import com.example.openobd.domain.dyno.PowerFuelProfile
import com.example.openobd.domain.dyno.SimulatedDrumDynoEngine
import com.example.openobd.domain.dyno.SimulatedDynoReportExporter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimulatedDynoReportExporterTest {

    @Test
    fun buildSafeFileNameStripsPathTraversalAndSpecialChars() {
        val name = SimulatedDynoReportExporter.buildSafeFileName(
            vehicleTitle = "../2022 Honda Civic / Type-R!!",
            extension = "pdf",
            exportedAtMs = 1_700_000_000_000L,
        )
        assertFalse("Filename must not contain slashes", name.contains('/'))
        assertFalse("Filename must not contain traversal dots", name.contains(".."))
        assertTrue("Expected openobd_drum_dyno_ prefix in $name", name.startsWith("openobd_drum_dyno_"))
        assertTrue("Expected .pdf extension in $name", name.endsWith(".pdf"))
    }

    @Test
    fun formatCsvIncludesMetadataPeaksBaselineAndSimulationFlag() {
        val cfg = DynoVehicleConfig(engineDisplacementL = 2.0)
        val current = SimulatedDrumDynoEngine.buildSweepCurve(
            preset = DrumDynoSweepPreset.WOT_PULL,
            config = cfg,
            fuelProfile = PowerFuelProfile.E85,
        )
        val baseline = SimulatedDrumDynoEngine.buildSweepCurve(
            preset = DrumDynoSweepPreset.WOT_PULL,
            config = cfg,
            fuelProfile = PowerFuelProfile.GASOLINE,
        )
        val meta = DrumDynoReportMetadata(
            vehicleTitle = "2020 Golf GTI, Mk7.5",
            engineDisplacementL = 2.0,
            fuelProfileLabel = "E85 Flex",
            drivetrainLabel = "FWD",
            drivetrainLossPct = 12.0,
            totalWeightKg = 1535.0,
            saeCorrectionEnabled = true,
            unitSystem = UnitSystem.METRIC,
            modeLabel = "Sim Sweep (WOT Pull)",
            isSimulated = true,
            exportedAtMs = 1_700_000_000_000L,
        )

        val csv = SimulatedDynoReportExporter.formatCsv(current, meta, baseline)
        assertTrue(csv.contains("# OpenOBD AI Virtual Drum Dyno Report"))
        assertTrue(csv.contains("# Mode: Sim Sweep (WOT Pull) | Simulated: true"))
        assertTrue(csv.contains("rpm,load_pct,ve_pct,wheel_hp,crank_hp,wheel_kw,wheel_torque_nm"))
        assertTrue("Expected baseline column values populated", csv.lines().any { it.endsWith(",true") && it.split(',').size >= 14 })
    }
}
