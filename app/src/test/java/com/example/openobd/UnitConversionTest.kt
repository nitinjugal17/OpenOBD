package com.example.openobd

import com.example.openobd.domain.anomaly.UnitFormatter
import com.example.openobd.domain.anomaly.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitConversionTest {

    @Test
    fun formatSpeed_metricAndImperial_convertsAccurately() {
        assertEquals("0" to "km/h", UnitFormatter.formatSpeed(0.0, UnitSystem.METRIC))
        assertEquals("100" to "km/h", UnitFormatter.formatSpeed(100.0, UnitSystem.METRIC))
        assertEquals("0" to "mph", UnitFormatter.formatSpeed(0.0, UnitSystem.IMPERIAL))
        assertEquals("62" to "mph", UnitFormatter.formatSpeed(100.0, UnitSystem.IMPERIAL))
        assertEquals("75" to "mph", UnitFormatter.formatSpeed(120.7, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatSpeed_null_returnsPlaceholderWithUnit() {
        assertEquals("--" to "km/h", UnitFormatter.formatSpeed(null, UnitSystem.METRIC))
        assertEquals("--" to "mph", UnitFormatter.formatSpeed(null, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatTemp_metricAndImperial_convertsAccurately() {
        assertEquals("0" to "°C", UnitFormatter.formatTemp(0.0, UnitSystem.METRIC))
        assertEquals("90" to "°C", UnitFormatter.formatTemp(90.0, UnitSystem.METRIC))
        assertEquals("32" to "°F", UnitFormatter.formatTemp(0.0, UnitSystem.IMPERIAL))
        assertEquals("212" to "°F", UnitFormatter.formatTemp(100.0, UnitSystem.IMPERIAL))
        assertEquals("194" to "°F", UnitFormatter.formatTemp(90.0, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatTemp_null_returnsPlaceholderWithUnit() {
        assertEquals("--" to "°C", UnitFormatter.formatTemp(null, UnitSystem.METRIC))
        assertEquals("--" to "°F", UnitFormatter.formatTemp(null, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatPressure_metricAndImperial_convertsAccurately() {
        assertEquals("100" to "kPa", UnitFormatter.formatPressure(100.0, UnitSystem.METRIC))
        assertEquals("14.5" to "psi", UnitFormatter.formatPressure(100.0, UnitSystem.IMPERIAL))
        assertEquals("0.0" to "psi", UnitFormatter.formatPressure(0.0, UnitSystem.IMPERIAL))
        assertEquals("29.0" to "psi", UnitFormatter.formatPressure(200.0, UnitSystem.IMPERIAL))
    }

    @Test
    fun formatPressure_null_returnsPlaceholderWithUnit() {
        assertEquals("--" to "kPa", UnitFormatter.formatPressure(null, UnitSystem.METRIC))
        assertEquals("--" to "psi", UnitFormatter.formatPressure(null, UnitSystem.IMPERIAL))
    }
}
