package com.example.openobd.domain.tpms

import java.util.Locale

data class GattCharSnapshot(
    val uuid: String,
    val propsLabel: String,
    val cccdEnabled: Boolean = false,
    val readCount: Int = 0,
    val notifyCount: Int = 0,
    val lastHex: String = "",
)

data class GattServiceSnapshot(
    val serviceUuid: String,
    val characteristics: List<GattCharSnapshot>,
)

data class TpmsByteDelta(
    val deviceAddress: String,
    val deviceName: String,
    val changedByteIndices: List<Int>,
    val baselineHex: String,
    val currentHex: String,
    val baselinePsi: Double?,
    val currentPsi: Double?,
)

/**
 * Computes byte-level differences between a baseline TPMS capture and live packets after
 * the user wakes/deflates ONE tire. Proves which MAC + byte offset maps to which wheel.
 */
object TpmsDeltaDiffEngine {

    fun captureBaseline(packets: List<TpmsDebugPacket>): Map<String, TpmsDebugPacket> {
        val map = linkedMapOf<String, TpmsDebugPacket>()
        for (pkt in packets) {
            if (pkt.payloadHex.isNotBlank()) {
                map[pkt.deviceAddress.uppercase(Locale.US)] = pkt
            }
        }
        return map
    }

    fun computeDeltas(
        baseline: Map<String, TpmsDebugPacket>,
        currentPackets: List<TpmsDebugPacket>,
    ): List<TpmsByteDelta> {
        if (baseline.isEmpty()) return emptyList()
        val latest = captureBaseline(currentPackets)
        val diffs = mutableListOf<TpmsByteDelta>()
        for ((addr, basePkt) in baseline) {
            val curPkt = latest[addr] ?: continue
            if (curPkt.id == basePkt.id) continue
            val baseBytes = parseHexBytes(basePkt.payloadHex)
            val curBytes = parseHexBytes(curPkt.payloadHex)
            val maxLen = maxOf(baseBytes.size, curBytes.size)
            val changed = (0 until maxLen).filter { i ->
                val b = baseBytes.getOrNull(i)
                val c = curBytes.getOrNull(i)
                b != c
            }
            if (changed.isNotEmpty()) {
                diffs.add(
                    TpmsByteDelta(
                        deviceAddress = addr,
                        deviceName = curPkt.deviceName.ifBlank { basePkt.deviceName },
                        changedByteIndices = changed,
                        baselineHex = basePkt.payloadHex,
                        currentHex = curPkt.payloadHex,
                        baselinePsi = basePkt.rawPsi,
                        currentPsi = curPkt.rawPsi,
                    )
                )
            }
        }
        return diffs.sortedByDescending { it.changedByteIndices.size }
    }

    private fun parseHexBytes(hex: String): List<Int> =
        hex.trim()
            .split(Regex("\\s+"))
            .filter { it.length == 2 }
            .mapNotNull { it.toIntOrNull(16) }

    fun buildGuidedCaptureReport(
        usbBtSummary: String,
        gattServices: List<GattServiceSnapshot>,
        deltas: List<TpmsByteDelta>,
        packets: List<TpmsDebugPacket>,
    ): String = buildString {
        appendLine("=== OPENOBD AI TPMS GATT & USB-BT CAPTURE REPORT ===")
        appendLine("USB BT Dongle: $usbBtSummary")
        appendLine("GATT Services: ${gattServices.size}")
        gattServices.forEach { svc ->
            appendLine("  SVC ${svc.serviceUuid}")
            svc.characteristics.forEach { ch ->
                appendLine("    CHR ${ch.uuid} [${ch.propsLabel}] CCCD=${ch.cccdEnabled} rd=${ch.readCount} ntf=${ch.notifyCount} last=${ch.lastHex.ifBlank { "—" }}")
            }
        }
        if (deltas.isNotEmpty()) {
            appendLine("---------------------------------------------------")
            appendLine("WHEEL DELTA PROOF (${deltas.size} changed sensors):")
            deltas.forEach { d ->
                appendLine("• ${d.deviceAddress} (${d.deviceName}) changed bytes ${d.changedByteIndices}: ${d.baselineHex} -> ${d.currentHex} (psi: ${d.baselinePsi ?: "—"} -> ${d.currentPsi ?: "—"})")
            }
        }
        appendLine("---------------------------------------------------")
        appendLine("RECENT PACKETS (${minOf(packets.size, 60)}/${packets.size}):")
        packets.takeLast(60).forEach { p ->
            appendLine("[${p.sourceType}] ${p.deviceAddress} (${p.deviceName}) rssi=${p.rssi ?: "—"} hex=${p.payloadHex} ok=${p.decodedOk} dec=${p.decoderUsed} psi=${p.rawPsi ?: "—"} c=${p.rawTempC ?: "—"}")
        }
    }.trimEnd()
}

data class TpmsSensorCadenceStat(
    val deviceAddress: String,
    val deviceName: String,
    val packetCount: Int,
    val avgIntervalSec: Double?,
    val lastIntervalSec: Double?,
    val payloadChanged: Boolean,
    val latestRssi: Int?,
    val lastSeenMs: Long,
    val statusLabel: String,
    val isTpmsOrEncrypted: Boolean,
    val latestHex: String,
    val decodedPsi: Double?,
    val decodedTempC: Double?,
)

/**
 * Computes real per-sensor packet intervals, RSSI, and payload-change status for the
 * Built-in Android BLE Live Test scorecard. Never generates simulated numbers.
 */
object TpmsLiveTestAnalyzer {

    fun computeStats(
        packets: List<TpmsDebugPacket>,
        windowStartMs: Long = 0L,
        tpmsOnly: Boolean = true,
    ): List<TpmsSensorCadenceStat> {
        val scoped = if (windowStartMs > 0L) packets.filter { it.timestampMs >= windowStartMs } else packets
        val byMac = linkedMapOf<String, MutableList<TpmsDebugPacket>>()
        for (pkt in scoped) {
            val mac = pkt.deviceAddress.trim().uppercase(Locale.US)
            if (mac.isEmpty()) continue
            byMac.getOrPut(mac) { mutableListOf() }.add(pkt)
        }
        val out = mutableListOf<TpmsSensorCadenceStat>()
        for ((mac, list) in byMac) {
            val sorted = list.sortedBy { it.timestampMs }
            val latest = sorted.last()
            val isEnc = latest.note.contains("Encrypted", ignoreCase = true) ||
                latest.note.contains("AES", ignoreCase = true) ||
                TpmsProtocolParser.detectEncryptedFfe0MacFrame(
                    bytes = parseHexBytes(latest.payloadHex),
                    companyId = latest.companyId,
                    deviceAddress = mac,
                    serviceUuids = latest.serviceUuids,
                    rawAdHex = latest.rawAdHex,
                ) != null
            val isTpms = latest.decodedOk || latest.mappedPosition != null || isEnc ||
                latest.note.contains("Known TPMS", ignoreCase = true)
            if (tpmsOnly && !isTpms) continue

            val intervalsSec = sorted.zipWithNext { a, b -> (b.timestampMs - a.timestampMs) / 1000.0 }
                .filter { it >= 0.05 }
            val distinctPayloads = sorted.map { it.payloadHex.trim() }.filter { it.isNotEmpty() }.toSet()
            val status = when {
                latest.decodedOk -> "DECODED"
                isEnc -> "ENC 0xFFE0"
                latest.sourceType.startsWith("GATT") -> "GATT"
                else -> "RAW"
            }
            out.add(
                TpmsSensorCadenceStat(
                    deviceAddress = mac,
                    deviceName = if (isEnc && latest.deviceName == "BLE Sensor") "JK Tyre / 0xFFE0" else latest.deviceName,
                    packetCount = sorted.size,
                    avgIntervalSec = intervalsSec.takeIf { it.isNotEmpty() }?.average(),
                    lastIntervalSec = intervalsSec.lastOrNull(),
                    payloadChanged = distinctPayloads.size > 1,
                    latestRssi = latest.rssi,
                    lastSeenMs = latest.timestampMs,
                    statusLabel = status,
                    isTpmsOrEncrypted = isTpms,
                    latestHex = latest.payloadHex,
                    decodedPsi = latest.calibratedPsi ?: latest.rawPsi,
                    decodedTempC = latest.calibratedTempC ?: latest.rawTempC,
                ),
            )
        }
        return out.sortedWith(
            compareByDescending<TpmsSensorCadenceStat> { it.isTpmsOrEncrypted }
                .thenByDescending { it.decodedPsi != null }
                .thenByDescending { it.packetCount }
                .thenByDescending { it.latestRssi ?: -120 },
        )
    }

    private fun parseHexBytes(hex: String): ByteArray =
        hex.trim()
            .split(Regex("\\s+"))
            .filter { it.length == 2 }
            .mapNotNull { it.toIntOrNull(16)?.toByte() }
            .toByteArray()

    fun buildLiveTestReport(
        radioLabel: String,
        durationSec: Int,
        refreshIntervalSec: Int,
        elapsedSec: Int,
        usbBtSummary: String,
        stats: List<TpmsSensorCadenceStat>,
        gattServices: List<GattServiceSnapshot>,
    ): String = buildString {
        appendLine("=== OPENOBD AI BUILT-IN BLE LIVE TPMS TEST ===")
        appendLine("Radio: $radioLabel | USB BT: $usbBtSummary")
        val durLabel = if (durationSec <= 0) "Continuous" else "${durationSec}s"
        val refLabel = if (refreshIntervalSec <= 0) "Low-Latency Continuous" else "Periodic Refresh ${refreshIntervalSec}s"
        appendLine("Window: ${elapsedSec}s / $durLabel | Mode: $refLabel")
        appendLine("TPMS/Encrypted Sensors Heard: ${stats.size}")
        stats.forEach { s ->
            val avg = s.avgIntervalSec?.let { "%.1fs".format(Locale.US, it) } ?: "—"
            val chg = if (s.payloadChanged) "CHANGED" else "STATIC"
            val valStr = s.decodedPsi?.let { " psi=${"%.1f".format(Locale.US, it)}" }.orEmpty()
            appendLine("• ${s.deviceAddress} (${s.deviceName}) [${s.statusLabel}] pkts=${s.packetCount} avg=${avg} rssi=${s.latestRssi ?: "—"} $chg$valStr hex=${s.latestHex}")
        }
        appendLine("GATT Services Discovered: ${gattServices.size}")
        gattServices.forEach { svc ->
            appendLine("  SVC ${svc.serviceUuid}: ${svc.characteristics.joinToString(", ") { "${it.uuid}[${it.propsLabel}]" }}")
        }
    }.trimEnd()
}
