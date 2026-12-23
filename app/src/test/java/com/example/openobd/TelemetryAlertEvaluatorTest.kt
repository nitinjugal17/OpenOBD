package com.example.openobd

import com.example.openobd.domain.alerts.AlertDirection
import com.example.openobd.domain.alerts.AlertToneStyle
import com.example.openobd.domain.alerts.TelemetryAlertConfig
import com.example.openobd.domain.alerts.TelemetryAlertConfigCodec
import com.example.openobd.domain.alerts.TelemetryAlertEvaluator
import com.example.openobd.domain.alerts.TelemetryAlertRule
import com.example.openobd.domain.alerts.TelemetryAlertUnits
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.anomaly.VehicleHealthSnapshot
import com.example.openobd.domain.dashboard.TelemetryMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryAlertEvaluatorTest {

    @Test
    fun evaluator_detectsAboveAndBelowBreachesAndHonorsCooldown() {
        val evaluator = TelemetryAlertEvaluator()
        val config = TelemetryAlertConfig(
            rules = listOf(
                TelemetryAlertRule(
                    id = "boost",
                    metric = TelemetryMetric.MAP,
                    label = "Max Boost",
                    direction = AlertDirection.ABOVE,
                    thresholdMetricValue = 200.0,
                    cooldownSeconds = 5,
                    toneStyle = AlertToneStyle.SIREN,
                ),
                TelemetryAlertRule(
                    id = "volt",
                    metric = TelemetryMetric.BATTERY_VOLT,
                    label = "Low Battery",
                    direction = AlertDirection.BELOW,
                    thresholdMetricValue = 11.8,
                    cooldownSeconds = 10,
                    toneStyle = AlertToneStyle.CHIME,
                ),
            ),
        )

        val hotSnap = VehicleHealthSnapshot(timestampMs = 10_000L, mapKpa = 215.0, voltageV = 11.4)
        val first = evaluator.evaluate(hotSnap, config)
        assertEquals(2, first.size)
        assertTrue(first.all { it.shouldPlayAudio && it.shouldVibrate })

        // 2 seconds later: still visually active, audio suppressed by cooldown
        val second = evaluator.evaluate(hotSnap.copy(timestampMs = 12_000L), config)
        assertEquals(2, second.size)
        assertTrue(second.none { it.shouldPlayAudio || it.shouldVibrate })

        // 6 seconds later: boost cooldown expired, voltage still cooling down
        val third = evaluator.evaluate(hotSnap.copy(timestampMs = 16_000L), config)
        assertTrue(third.first { it.rule.id == "boost" }.shouldPlayAudio)
        assertFalse(third.first { it.rule.id == "volt" }.shouldPlayAudio)

        // Drops back inside limits: clears active alerts and resets cooldown
        val normal = evaluator.evaluate(VehicleHealthSnapshot(timestampMs = 17_000L, mapKpa = 110.0, voltageV = 13.9), config)
        assertTrue(normal.isEmpty())

        // Next immediate spike plays audio again right away
        val spikeAgain = evaluator.evaluate(hotSnap.copy(timestampMs = 18_000L), config)
        assertTrue(spikeAgain.all { it.shouldPlayAudio })
    }

    @Test
    fun evaluator_respectsMasterMuteAndDisabledRules() {
        val evaluator = TelemetryAlertEvaluator()
        val config = TelemetryAlertConfig(
            masterMute = true,
            rules = listOf(
                TelemetryAlertRule("ect", TelemetryMetric.COOLANT_TEMP, "Overheat", AlertDirection.ABOVE, 100.0, enabled = true),
                TelemetryAlertRule("rpm", TelemetryMetric.RPM, "Shift", AlertDirection.ABOVE, 5000.0, enabled = false),
            ),
        )
        val hits = evaluator.evaluate(VehicleHealthSnapshot(timestampMs = 5_000L, coolantTempC = 108.0, rpm = 6500.0), config)
        assertEquals(1, hits.size)
        assertFalse(hits.first().shouldPlayAudio)
        assertFalse(hits.first().shouldVibrate)
    }

    @Test
    fun unitConversion_roundTripsMetricAndImperialAccurately() {
        val psi = TelemetryAlertUnits.metricToDisplay(TelemetryMetric.MAP, 200.0, UnitSystem.IMPERIAL)
        assertEquals(29.0, psi, 0.1)
        val backKpa = TelemetryAlertUnits.displayToMetric(TelemetryMetric.MAP, psi, UnitSystem.IMPERIAL)
        assertEquals(200.0, backKpa, 0.1)

        val degF = TelemetryAlertUnits.metricToDisplay(TelemetryMetric.COOLANT_TEMP, 100.0, UnitSystem.IMPERIAL)
        assertEquals(212.0, degF, 0.1)
        val backC = TelemetryAlertUnits.displayToMetric(TelemetryMetric.COOLANT_TEMP, degF, UnitSystem.IMPERIAL)
        assertEquals(100.0, backC, 0.1)
    }

    @Test
    fun codec_roundTripsAlertConfigurationJson() {
        val original = TelemetryAlertConfig.DEFAULT.copy(masterMute = true, visualPulseEnabled = false)
        val json = TelemetryAlertConfigCodec.encode(original)
        val decoded = TelemetryAlertConfigCodec.decode(json)
        assertEquals(original.rules.size, decoded.rules.size)
        assertTrue(decoded.masterMute)
        assertFalse(decoded.visualPulseEnabled)
        assertEquals(original.rules.first().thresholdMetricValue, decoded.rules.first().thresholdMetricValue, 0.001)
    }
}
