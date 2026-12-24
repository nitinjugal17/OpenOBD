package com.example.openobd.domain.honda

import java.util.Locale

/**
 * Pure Kotlin domain models for the offline HondaDiagnosticSuite integration
 * (source: https://github.com/huhwhatbruh/HondaDiagnosticSuite, GPL-3.0-or-later,
 * database derived from Honda HDS 3.105.12 diagnostic tables).
 */
data class HondaDatabaseStats(
    val source: String,
    val systems: Int,
    val dtcs: Int,
    val helpEntries: Int,
    val signals: Int,
    val signalHelpEntries: Int,
    val converters: Int,
    val ecuPatterns: Int,
    val canRules: Int,
    val diaghBits: Int,
)

data class HondaSystem(
    val name: String,
    val display: String,
    val family: String,
    val type: String,
    val propsJson: String,
)

data class HondaCanRule(
    val address: Int,
    val systemType: String,
    val ruleText: String,
    val dbSystemHint: String,
) {
    val addressHex: String
        get() = String.format(Locale.US, "0x%02X", address and 0xFF)
}

data class HondaDtcInfo(
    val system: String,
    val code: String,
    val subcode: Int,
    val hondaCode: String,
    val description: String,
    val helpKey: String,
    val helpText: String,
    val temporary: Boolean,
    val priority: Int,
)

data class HondaConverterState(
    val low: Double,
    val high: Double,
    val text: String,
    val led: Int,
)

data class HondaConverter(
    val id: Int,
    val equation: Int,
    val name: String,
    val unit: String,
    val coefficients: List<Double>,
    val points: List<Pair<Double, Double>>,
    val states: List<HondaConverterState>,
)

data class HondaSignalPart(
    val offset: Int,
    val mask: Long,
)

data class HondaSignal(
    val system: String,
    val did: Int,
    val id: Int,
    val symbol: String,
    val description: String,
    val unit: String,
    val parts: List<HondaSignalPart>,
    val converters: List<HondaConverter>,
) {
    val didHex: String
        get() = String.format(Locale.US, "0x%04X", did and 0xFFFF)

    val outUnit: String
        get() = converters.firstOrNull()?.unit?.takeIf { it.isNotEmpty() } ?: unit
}

data class HondaSignalReading(
    val symbol: String,
    val unit: String,
    val rawParts: List<Int>,
    val rawText: String,
    val value: Double?,
    val stateText: String?,
    val error: String = "",
) {
    val effectiveUnit: String
        get() = if (stateText != null) "" else unit

    fun display(): String = HondaSignalDecoder.formatReading(this)
}

data class HondaSignalHelp(
    val key: String,
    val body: String,
    val stopped: Boolean,
)

data class HondaEcuEntry(
    val system: String,
    val idPattern: String,
    val name: String,
)

data class HondaDiagHDtcBit(
    val main: Int,
    val sub: Int,
    val symbol: String,
    val address: Int,
    val mask: Int,
) {
    val singleBit: Boolean
        get() = (mask and 0xFF).countOneBits() == 1

    val codeLabel: String
        get() = "$main-$sub"
}

data class HondaDiagHDecoded(
    val present: List<HondaDiagHDtcBit>,
    val uncertain: List<HondaDiagHDtcBit>,
    val unreadAddresses: Set<Int>,
)

data class HondaUdsDtcRecord(
    val code: String,
    val failureType: Int,
    val status: Int,
    val raw: ByteArray,
) {
    fun flags(): List<String> = STATUS_BITS.filterIndexed { index, _ -> ((status ushr index) and 1) == 1 }

    fun kind(): String = when {
        (status and 0x88) != 0 -> "confirmed"
        (status and 0x07) != 0 -> "pending"
        (status and 0x20) != 0 -> "stored"
        else -> "incomplete"
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HondaUdsDtcRecord) return false
        return code == other.code && failureType == other.failureType && status == other.status && raw.contentEquals(other.raw)
    }

    override fun hashCode(): Int {
        var result = code.hashCode()
        result = 31 * result + failureType
        result = 31 * result + status
        result = 31 * result + raw.contentHashCode()
        return result
    }

    companion object {
        private val STATUS_BITS = listOf(
            "testFailed",
            "testFailedThisOperationCycle",
            "pendingDTC",
            "confirmedDTC",
            "testNotCompletedSinceLastClear",
            "testFailedSinceLastClear",
            "testNotCompletedThisOperationCycle",
            "warningIndicatorRequested",
        )
    }
}

data class HondaLiveEcuResult(
    val address: Int,
    val answeredPhysical: Boolean,
    val vin: String?,
    val jdmChassis: String?,
    val dtcs: List<HondaUdsDtcRecord>,
    val matchedSystemTypes: List<String>,
    val rawNotes: List<String>,
)

data class HondaLiveProbeReport(
    val usedFunctionalFallback: Boolean,
    val protocolUsed: String,
    val ecus: List<HondaLiveEcuResult>,
    val summary: String,
    val error: String? = null,
)

data class HondaProbePreset(
    val label: String,
    val system: String,
    val did: Int,
    val sampleHex: String,
    val note: String,
) {
    val didHex: String
        get() = String.format(Locale.US, "0x%04X", did and 0xFFFF)
}

object HondaPresets {
    val SIGNAL_SAMPLES = listOf(
        HondaProbePreset(
            label = "CANFI 0x2610 (Demo Engine Frame)",
            system = "CANFI",
            did = 0x2610,
            sampleHex = "00 00 00 00 00 00 00 00 32 00 00 00 00 00 00 00 00 00 00 00 00 00 00 80 00 00 00 00 00 00 00 00 03 66 00 00 00 00 00 00",
            note = "Synthetic offline demo frame exercising TP Sensor (ABSTH), A/C Switch/Clutch (ACS/ACC), Alternator (ACGF), and MAF Sensor (AFM).",
        ),
        HondaProbePreset(
            label = "CANFI 0x2600 (OBDSID Header)",
            system = "CANFI",
            did = 0x2600,
            sampleHex = "00 00 00 00 00 00 41 00",
            note = "Offline demo frame showing DID 0x2600 byte layout.",
        ),
    )

    val JDM_F190_SAMPLE_HEX = "0B 47 4B 33 2D 31 32 33 34 35 36 37 00 00 00 00 00 00 00 00 00"
    val US_VIN_F190_SAMPLE_HEX = "31 48 47 43 52 32 46 33 58 46 41 30 30 30 30 30 30"
    val PART_NUMBER_SAMPLE = "78100T2FA710M1"
    val ECU_ID_SAMPLE = "0006000001"
}
