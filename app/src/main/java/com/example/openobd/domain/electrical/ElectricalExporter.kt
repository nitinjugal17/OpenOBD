package com.example.openobd.domain.electrical

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

object ElectricalExporter {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    private fun csv(value: String): String {
        val clean = value.replace('\r', ' ').replace('\n', ' ')
        val safe = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$clean"
        } else {
            clean
        }
        return if (safe.contains(',') || safe.contains('"')) {
            "\"${safe.replace("\"", "\"\"")}\""
        } else {
            safe
        }
    }

    fun exportCrankEventsToCsv(events: List<CrankBreakoutEventRecord>): String = buildString {
        appendLine(
            "id,startedAtMs,vehicle,vin,adapter,protocol,trigger,cause,basis,isSimulated," +
                "preCrankV,minV,recoveryV,postChargeV,sagDropV,outageMs,crankMs,riseToChargeMs," +
                "assumedResMohm,peakCrankA,avgCrankA,ampSeconds,mahUsed,postAltGenA,postLoadUsedA,postNetA," +
                "linkDrops,emptyPolls,resetBannerSeen,headline,recommendation"
        )
        events.forEach { e ->
            appendLine(
                listOf(
                    e.id.toString(),
                    e.startedAtMs.toString(),
                    csv(e.vehicleLabel),
                    csv(e.vin),
                    csv(e.adapterName),
                    csv(e.protocolName),
                    csv(e.triggerSource),
                    csv(e.cause.name),
                    csv(e.basis.name),
                    e.isSimulated.toString(),
                    String.format(Locale.US, "%.2f", e.preCrankVoltageV),
                    String.format(Locale.US, "%.2f", e.minVoltageV),
                    String.format(Locale.US, "%.2f", e.recoveryVoltageV),
                    e.postChargeVoltageV?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                    String.format(Locale.US, "%.2f", e.sagDropV),
                    e.outageMs.toString(),
                    e.crankDurationMs.toString(),
                    e.riseToChargeMs?.toString().orEmpty(),
                    String.format(Locale.US, "%.1f", e.assumedResistanceMohm),
                    String.format(Locale.US, "%.1f", e.peakCrankAmpsA),
                    String.format(Locale.US, "%.1f", e.avgCrankAmpsA),
                    String.format(Locale.US, "%.1f", e.crankAmpSeconds),
                    String.format(Locale.US, "%.2f", e.crankMahUsed),
                    e.postAltGenAmpsA?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                    e.postLoadUsedAmpsA?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                    e.postNetAmpsA?.let { String.format(Locale.US, "%.1f", it) }.orEmpty(),
                    e.linkDropCount.toString(),
                    e.emptyPollCount.toString(),
                    e.resetBannerSeen.toString(),
                    csv(e.headline),
                    csv(e.recommendation),
                ).joinToString(",")
            )
        }
    }

    fun exportTripSummariesToCsv(trips: List<ElectricalTripSummaryRecord>): String = buildString {
        appendLine(
            "id,startedAtMs,endedAtMs,durationSec,vehicle,vin,adapter,basis,isSimulated," +
                "samples,ahUsed,ahGenerated,netAh,whUsed,whGenerated,peakLoadA,peakGenA," +
                "minV,avgV,maxV,cranks,breakouts"
        )
        trips.forEach { t ->
            appendLine(
                listOf(
                    t.id.toString(),
                    t.startedAtMs.toString(),
                    t.endedAtMs?.toString().orEmpty(),
                    t.durationSec.toString(),
                    csv(t.vehicleLabel),
                    csv(t.vin),
                    csv(t.adapterName),
                    csv(t.basis.name),
                    t.isSimulated.toString(),
                    t.sampleCount.toString(),
                    String.format(Locale.US, "%.4f", t.ahUsed),
                    String.format(Locale.US, "%.4f", t.ahGenerated),
                    String.format(Locale.US, "%.4f", t.netAh),
                    String.format(Locale.US, "%.2f", t.whUsed),
                    String.format(Locale.US, "%.2f", t.whGenerated),
                    String.format(Locale.US, "%.1f", t.peakLoadA),
                    String.format(Locale.US, "%.1f", t.peakGenA),
                    t.minVoltageV?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                    t.avgVoltageV?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                    t.maxVoltageV?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                    t.crankCount.toString(),
                    t.breakoutCount.toString(),
                ).joinToString(",")
            )
        }
    }

    fun exportBundleToJson(
        events: List<CrankBreakoutEventRecord>,
        trips: List<ElectricalTripSummaryRecord>,
    ): String = prettyJson.encodeToString(
        ElectricalExportBundle(
            exportedAtMs = System.currentTimeMillis(),
            crankBreakoutEvents = events,
            tripSummaries = trips,
        )
    )

    @kotlinx.serialization.Serializable
    private data class ElectricalExportBundle(
        val exportedAtMs: Long,
        val crankBreakoutEvents: List<CrankBreakoutEventRecord>,
        val tripSummaries: List<ElectricalTripSummaryRecord>,
    )
}
