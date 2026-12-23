package com.example.openobd.domain.anomaly

import kotlinx.serialization.Serializable

@Serializable
enum class AnomalySeverity {
    WARNING,
    CRITICAL,
}

data class AnomalyAlert(
    val ruleId: String,
    val severity: AnomalySeverity,
    val title: String,
    val summary: String,
    val evidenceReading: String,
    val triggeredAtMs: Long,
    val trendSummary: TelemetryTrendSummary? = null,
)
