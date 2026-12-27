package com.example.openobd.domain.tpms

import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * Pure parsers for aftermarket BLE TPMS valve sensors (BR / 0x00AC / TPMS advertisement frames),
 * open-hardware ESP32-TPMS JSON/CSV/KV receivers, and OBD-II/UDS TPMS ECU probe responses.
 */
object TpmsProtocolParser {

    private val TPMS_NAME_HINTS = listOf(
        "TPMS", "TIRE", "TYRE", "TYRESURE", "STEELMATE", "CAREX", "ZEEPIN", "GUTA", "EEZ",
        "BR", "BR0", "BR1", "BR2", "BR3", "BR4", "FOBO", "SYST", "SYSGRATION", "BLE_TP", "BLE-TP",
        "TS-", "S2", "DONGLE", "JANSITE", "SCHRADER", "OPEN-TPMS", "MOTO", "ESP32",
        "TREEL", "TREELCARE", "JKTYRE", "JK-TYRE", "JK-TPMS", "JK-TREEL", "JKTREEL",
        "B1M4", "TR414", "TR413", "SMARTTYRE", "SMART TYRE", "SMART-TYRE",
        "SENSY", "BLUESEN", "ITPMS", "I-TPMS", "S-TPMS",
        "ATMS", "MTP-", "70MAI", "BASEUS", "MICHELIN", "VALVE", "STEPNEY", "SPARE",
    )

    val KNOWN_MFG_COMPANY_IDS: Set<Int> = setOf(
        0x0001, 0x00AC, 0x0100, 0x0000, 0x05A7, 0xFF00, 0xFFFF,
        0x00FF, 0x0118, 0x0131, 0x0211, 0x0272, 0x038F, 0x0499, 0x0610,
    )

    val NON_TPMS_COMPANY_IDS: Set<Int> = setOf(
        0x004C, // Apple (iBeacon / AirPods / Find My)
        0x0006, // Microsoft
        0x00E0, // Google (Fast Pair / Nearby)
        0x0075, // Samsung
        0x000F, // Broadcom
        0x00D2, // Dialog Semiconductor
        0x012D, // Sony
        0x0087, // Garmin
        0x0157, // Huami / Amazfit / Zepp smartwatches
    )

    /**
     * Exact byte-alignment and multi-scale pressure/temperature inspection for
     * JK Tyre Smart Tyre / Treel frames (16B stripped, 18B mfg, or 20B full AD).
     */
    data class TreelPacketInspection(
        val frameLayout: String,
        val baseOffset: Int,
        val idxByte: Int,
        val sensorIdHex: String,
        val pRawHex: String,
        val tRawHex: String,
        val pLeU32: Long,
        val pBeU32: Long,
        val tLeI32: Int,
        val tBeI32: Int,
        val battRaw: Int,
        val flagsRaw: Int,
        val hasEaCaMarker: Boolean,
        val lePaPsi: Double,
        val le10PaPsi: Double,
        val le100PaPsi: Double,
        val bePaPsi: Double,
        val be10PaPsi: Double,
        val leTempC: Double,
        val beTempC: Double,
    ) {
        fun formatSummary(): String = buildString {
            append("Layout=").append(frameLayout).append(" (base=").append(baseOffset)
            append(", EA:CA=").append(hasEaCaMarker).append(")")
            append(" | idx=0x%02X".format(Locale.US, idxByte))
            append(" ID=").append(sensorIdHex)
            append(" | p[").append(pRawHex).append("] LE=").append(pLeU32).append(" BE=").append(pBeU32)
            append(" | t[").append(tRawHex).append("] LE=").append("%.2f°C".format(Locale.US, leTempC))
            append(" BE=").append("%.2f°C".format(Locale.US, beTempC))
            append(" | batt=").append(battRaw).append("% flags=0x%02X".format(Locale.US, flagsRaw))
            append("\nScale LE: Pa(÷1000)=").append("%.2f PSI".format(Locale.US, lePaPsi))
            append(" · 10Pa(÷100)=").append("%.2f PSI".format(Locale.US, le10PaPsi))
            append(" · 100Pa(÷10)=").append("%.2f PSI".format(Locale.US, le100PaPsi))
        }
    }

    /**
     * Strips a valid leading BLE AD manufacturer header (`[len, 0xFF, ...]`) when present
     * so 20-byte full AD captures (`13 FF 00 01 80 EA CA ...`) align to canonical 18-byte offsets.
     */
    private fun stripLeadingAdMfgHeader(bytes: ByteArray): Pair<ByteArray, Int> {
        if (bytes.size >= 18) {
            val adLen = bytes[0].toInt() and 0xFF
            val adType = bytes[1].toInt() and 0xFF
            if (adType == 0xFF && adLen >= 16 && adLen <= bytes.size - 1) {
                return bytes.copyOfRange(2, bytes.size) to 2
            }
        }
        return bytes to 0
    }

    /**
     * Verified structure for JK Tyre / Treel-class encrypted passive BLE beacons:
     * AD flags (`02 01 04`), 16-bit Service UUID `0xFFE0` (`03 02 E0 FF`), and Manufacturer Data
     * (`17 FF`) consisting of the sensor's exact 6-byte MAC address followed by a 16-byte block.
     */
    data class EncryptedFfe0MacFrame(
        val macHex: String,
        val cipherBlockBytes: ByteArray,
        val cipherBlockHex: String,
        val hasFfe0Uuid: Boolean,
    )

    fun normalizeAes128KeyHex(raw: String): String =
        raw.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
            .uppercase(Locale.US)
            .take(32)

    private fun parseHexBytes(hex: String): ByteArray =
        Regex("[0-9a-fA-F]{2}")
            .findAll(hex)
            .map { it.value.toInt(16).toByte() }
            .toList()
            .toByteArray()

    private fun matchesMac6(bytes: ByteArray, offset: Int, mac: ByteArray): Boolean {
        if (mac.size != 6 || bytes.size < offset + 6) return false
        for (i in 0 until 6) {
            if (bytes[offset + i] != mac[i]) return false
        }
        return true
    }

    /**
     * Detects `0xFFE0` manufacturer frames carrying `[exact 6-byte MAC] + [16-byte AES-128 block]`,
     * handling Android's split SparseArray format (`companyId` = MAC[0..1] LE, `bytes` = MAC[2..5]+16B),
     * full 22-byte manufacturer data (`MAC[0..5]+16B`), and full raw AD bytes (`17 FF <MAC> <16B>`).
     */
    fun detectEncryptedFfe0MacFrame(
        bytes: ByteArray,
        companyId: Int? = null,
        deviceAddress: String = "",
        serviceUuids: List<String> = emptyList(),
        rawAdHex: String = "",
    ): EncryptedFfe0MacFrame? {
        val macHex = deviceAddress.replace(":", "").uppercase(Locale.US)
        val macBytes = if (macHex.length == 12 && macHex.all { it in '0'..'9' || it in 'A'..'F' }) {
            parseHexBytes(macHex)
        } else {
            ByteArray(0)
        }
        val revMacBytes = if (macBytes.size == 6) macBytes.reversedArray() else ByteArray(0)
        val hasFfe0 = serviceUuids.any { it.contains("ffe0", ignoreCase = true) } ||
            rawAdHex.replace(" ", "").contains("0302E0FF", ignoreCase = true)

        fun matchesEitherMac(cid: Int?, tail: ByteArray): Boolean {
            if (macBytes.size != 6) return false
            for (cand in listOf(macBytes, revMacBytes)) {
                val cidOk = cid == null || (
                    (cid and 0xFF) == (cand[0].toInt() and 0xFF) &&
                        ((cid ushr 8) and 0xFF) == (cand[1].toInt() and 0xFF)
                    )
                val tailOk = if (cid != null) {
                    tail.size >= 4 && (0 until 4).all { tail[it] == cand[it + 2] }
                } else {
                    matchesMac6(tail, 0, cand)
                }
                if (cidOk && tailOk) return true
            }
            return false
        }

        // Case 1: Android SparseArray split (companyId = mac[0..1] LE, bytes = mac[2..5] + 16B cipher; forward or reversed MAC)
        if (bytes.size == 20 && companyId != null && matchesEitherMac(companyId, bytes)) {
            val cipher = bytes.copyOfRange(4, 20)
            return EncryptedFfe0MacFrame(
                macHex = macHex,
                cipherBlockBytes = cipher,
                cipherBlockHex = cipher.joinToString(" ") { "%02X".format(Locale.US, it) },
                hasFfe0Uuid = hasFfe0,
            )
        }

        // Case 2: Unsplit 22-byte manufacturer payload (mac[0..5] + 16B cipher; forward or reversed MAC)
        if (bytes.size == 22 && matchesEitherMac(null, bytes)) {
            val cipher = bytes.copyOfRange(6, 22)
            return EncryptedFfe0MacFrame(
                macHex = macHex,
                cipherBlockBytes = cipher,
                cipherBlockHex = cipher.joinToString(" ") { "%02X".format(Locale.US, it) },
                hasFfe0Uuid = hasFfe0,
            )
        }

        // Case 3: Full raw AD capture containing `17 FF <mac[0..5]> <16B cipher>`
        val adBytes = if (rawAdHex.isNotBlank()) parseHexBytes(rawAdHex) else if (bytes.size >= 24) bytes else ByteArray(0)
        if (adBytes.size >= 24) {
            var idx = 0
            while (idx + 1 < adBytes.size) {
                val len = adBytes[idx].toInt() and 0xFF
                if (len == 0) break
                val type = adBytes[idx + 1].toInt() and 0xFF
                if (type == 0xFF && len == 0x17 && idx + 24 <= adBytes.size) {
                    val mfgStart = idx + 2
                    val macOk = macBytes.size != 6 ||
                        matchesMac6(adBytes, mfgStart, macBytes) ||
                        matchesMac6(adBytes, mfgStart, revMacBytes)
                    if (macOk && (hasFfe0 || macBytes.size == 6)) {
                        val foundMac = (0 until 6).joinToString("") { "%02X".format(Locale.US, adBytes[mfgStart + it]) }
                        val cipher = adBytes.copyOfRange(mfgStart + 6, mfgStart + 22)
                        return EncryptedFfe0MacFrame(
                            macHex = foundMac,
                            cipherBlockBytes = cipher,
                            cipherBlockHex = cipher.joinToString(" ") { "%02X".format(Locale.US, it) },
                            hasFfe0Uuid = hasFfe0,
                        )
                    }
                }
                idx += len + 1
            }
        }
        return null
    }

    /**
     * Attempts real AES-128-ECB decryption on a 16-byte ciphertext block using a user-supplied
     * 32-hex-char key. Returns (strictDecodedReadingOrNull, plaintext16Hex), or null if invalid key/block.
     */
    fun tryDecryptFfe0Aes128Block(
        cipherBlock: ByteArray,
        aesKeyHex: String,
        deviceAddress: String = "",
        rawFrameHex: String = "",
    ): Pair<TpmsSensorReading?, String>? {
        val normKey = normalizeAes128KeyHex(aesKeyHex)
        if (normKey.length != 32 || cipherBlock.size != 16) return null
        val keyBytes = parseHexBytes(normKey)
        if (keyBytes.size != 16) return null
        val plain = runCatching {
            val cipher = Cipher.getInstance("AES/ECB/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
            cipher.doFinal(cipherBlock)
        }.getOrNull() ?: return null
        if (plain.size != 16) return null
        val plainHex = plain.joinToString(" ") { "%02X".format(Locale.US, it) }
        val frameHex = rawFrameHex.ifBlank { plainHex }
        val decoded = (
            parseJkTreelFrame(
                bytes = plain,
                deviceAddress = deviceAddress,
                hex = frameHex,
                companyId = 0x0001,
                explicitProfile = false,
                allowAppleIbeacon = false,
            ) ?: parseBrStrippedFrame(plain, deviceAddress, frameHex)
                ?: parseBigEndianValveClone(plain, deviceAddress, frameHex)
                ?: parseCompactGeneric6Byte(plain, deviceAddress, frameHex, strictAuto = true)
            )?.let { it.copy(decoderUsed = "${it.decoderUsed}-AES128", sourceLabel = "BLE-AES") }
        return decoded to plainHex
    }

    /**
     * Inspects a raw byte payload (16B–20B+) for JK Tyre Smart Tyre / Treel field alignment
     * and exposes all candidate pressure/temperature scaling factors without guessing.
     * Returns null on confirmed encrypted `0xFFE0` MAC+16B frames so ciphertext is never misread as PSI.
     */
    fun inspectTreelAlignment(
        bytes: ByteArray,
        companyId: Int? = null,
        deviceAddress: String = "",
        serviceUuids: List<String> = emptyList(),
        rawAdHex: String = "",
    ): TreelPacketInspection? {
        if (bytes.size < 16) return null
        if (detectEncryptedFfe0MacFrame(bytes, companyId, deviceAddress, serviceUuids, rawAdHex) != null) {
            return null
        }
        val (work, adSkip) = stripLeadingAdMfgHeader(bytes)
        val eaOff = listOf(3, 1, 2).firstOrNull { off ->
            work.size >= off + 15 &&
                (work[off].toInt() and 0xFF) == 0xEA &&
                (work[off + 1].toInt() and 0xFF) == 0xCA
        }
        val (baseOff, hasEaCa, layout) = when {
            eaOff != null -> {
                val base = eaOff - 1
                val tag = when {
                    adSkip > 0 && base == 2 -> "TREEL-20B-AD"
                    base == 2 -> "TREEL-18B"
                    base == 1 -> "TREEL-17B"
                    else -> "TREEL-16B"
                }
                Triple(base, true, tag)
            }
            adSkip > 0 && work.size >= 18 -> Triple(2, false, "TREEL-20B-AD?")
            work.size >= 18 && (
                ((work[0].toInt() and 0xFF) == 0x00 && (work[1].toInt() and 0xFF) == 0x01) ||
                    ((work[0].toInt() and 0xFF) == 0x01 && (work[1].toInt() and 0xFF) == 0x00)
                ) -> Triple(2, false, "TREEL-18B?")
            work.size in 16..24 && (
                companyId == 0x0001 || companyId == 0x0100 || companyId == 0x00AC ||
                    (companyId == null && serviceUuids.any { u -> TPMS_UUID_HINTS.any { hint -> u.contains(hint, ignoreCase = true) } })
                ) -> Triple(0, false, "TREEL-16B?")
            else -> return null
        }
        if (work.size < baseOff + 16) return null
        val pLe = leUInt32(work, baseOff + 6)
        val pBe = beUInt32(work, baseOff + 6)
        val tLe = leInt32(work, baseOff + 10)
        val tBe = beInt32(work, baseOff + 10)
        val pRawHex = (baseOff + 6..baseOff + 9).joinToString(" ") { "%02X".format(Locale.US, work[it]) }
        val tRawHex = (baseOff + 10..baseOff + 13).joinToString(" ") { "%02X".format(Locale.US, work[it]) }
        val idHex = "%02X%02X%02X".format(Locale.US, work[baseOff + 3], work[baseOff + 4], work[baseOff + 5])
        val kpaToPsi = 0.14503773773
        return TreelPacketInspection(
            frameLayout = layout,
            baseOffset = adSkip + baseOff,
            idxByte = work[baseOff].toInt() and 0xFF,
            sensorIdHex = idHex,
            pRawHex = pRawHex,
            tRawHex = tRawHex,
            pLeU32 = pLe,
            pBeU32 = pBe,
            tLeI32 = tLe,
            tBeI32 = tBe,
            battRaw = work[baseOff + 14].toInt() and 0xFF,
            flagsRaw = work[baseOff + 15].toInt() and 0xFF,
            hasEaCaMarker = hasEaCa,
            lePaPsi = (pLe / 1000.0) * kpaToPsi,
            le10PaPsi = (pLe / 100.0) * kpaToPsi,
            le100PaPsi = (pLe / 10.0) * kpaToPsi,
            bePaPsi = (pBe / 1000.0) * kpaToPsi,
            be10PaPsi = (pBe / 100.0) * kpaToPsi,
            leTempC = tLe / 100.0,
            beTempC = tBe / 100.0,
        )
    }

    private val TPMS_UUID_HINTS = listOf(
        "fbb0", "fba0", "ffe0", "fff0", "6e400001", "1809", "27a5",
    )

    fun isLikelyTpmsDevice(name: String, serviceUuids: List<String> = emptyList()): Boolean {
        val up = name.uppercase(Locale.US)
        if (TPMS_NAME_HINTS.any { up.contains(it) }) return true
        return serviceUuids.any { uuid ->
            TPMS_UUID_HINTS.any { hint -> uuid.contains(hint, ignoreCase = true) }
        }
    }

    /**
     * Identifies unnamed BLE TPMS broadcasts (such as JK Tyre / Treel B1M4-4 & TR414 sensors)
     * by manufacturer company ID or `80:EA:CA` (`0xEA 0xCA`) header bytes.
     */
    fun hasKnownTpmsManufacturerSignature(companyId: Int, bytes: ByteArray): Boolean {
        if (companyId in KNOWN_MFG_COMPANY_IDS) return true
        val strippedEaCa = bytes.size >= 16 &&
            (bytes[1].toInt() and 0xFF) == 0xEA && (bytes[2].toInt() and 0xFF) == 0xCA
        val shiftedEaCa = bytes.size >= 17 &&
            (bytes[2].toInt() and 0xFF) == 0xEA && (bytes[3].toInt() and 0xFF) == 0xCA
        val fullEaCa = bytes.size >= 18 &&
            (bytes[3].toInt() and 0xFF) == 0xEA && (bytes[4].toInt() and 0xFF) == 0xCA
        return strippedEaCa || shiftedEaCa || fullEaCa
    }

    /**
     * Strictly checks whether a BLE payload is printable UTF-8/ASCII text (JSON/KV/CSV),
     * preventing binary TPMS packets containing bytes 0x2C (','), 0x3D ('='), or 0x7B ('{')
     * from being misclassified and dropped as text lines.
     */
    fun isLikelyAsciiLine(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var hasDelimiter = false
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            val printable = v in 0x20..0x7E || v == 0x0A || v == 0x0D || v == 0x09
            if (!printable) return false
            if (v == '{'.code || v == '='.code || v == ','.code) hasDelimiter = true
        }
        return hasDelimiter
    }

    fun parseServiceDataAdvertisement(
        bytes: ByteArray,
        deviceAddress: String,
        forcedProfile: TpmsDecoderProfile = TpmsDecoderProfile.AUTO,
        deviceName: String = "",
        serviceUuid: String = "",
    ): TpmsSensorReading? = parseManufacturerAdvertisement(
        bytes = bytes,
        deviceAddress = deviceAddress,
        forcedProfile = forcedProfile,
        companyId = null,
        deviceName = deviceName,
        serviceUuids = if (serviceUuid.isNotBlank()) listOf(serviceUuid) else emptyList(),
    )

    /**
     * Normalizes a user-entered BLE MAC address (`AA:BB:CC:DD:EE:FF` / `AABBCCDDEEFF`)
     * or hex TPMS sensor ID (`A1B2C3` / 4-12 hex characters). Returns null if invalid.
     */
    fun normalizeTpmsAddressOrId(raw: String): String? {
        val cleaned = raw.trim().uppercase(Locale.US).replace("-", ":")
        if (cleaned.isEmpty()) return null
        val macColon = Regex("^([0-9A-F]{2}:){5}[0-9A-F]{2}$")
        if (macColon.matches(cleaned)) return cleaned
        val hexOnly = cleaned.replace(":", "").replace(" ", "")
        if (hexOnly.length == 12 && hexOnly.all { it in '0'..'9' || it in 'A'..'F' }) {
            return hexOnly.chunked(2).joinToString(":")
        }
        if (hexOnly.length in 4..12 && hexOnly.all { it in '0'..'9' || it in 'A'..'F' }) {
            return hexOnly
        }
        return null
    }

    /**
     * Resolves a saved wheel-position binding by exact BLE address, reversed-endian MAC
     * (used by some JK Tyre / Treel firmware batches), sensor ID, or 6-char MAC suffix ID.
     */
    fun resolveSavedSensor(
        savedSensors: List<SavedTpmsSensor>,
        deviceAddress: String,
        sensorId: String = "",
    ): SavedTpmsSensor? {
        if (savedSensors.isEmpty()) return null
        val normAddr = normalizeTpmsAddressOrId(deviceAddress) ?: deviceAddress.trim().uppercase(Locale.US)
        val addrHex = normAddr.replace(":", "")
        val reversedAddrHex = if (addrHex.length == 12) {
            addrHex.chunked(2).reversed().joinToString("")
        } else ""
        val addrSuffix6 = if (addrHex.length == 12) addrHex.takeLast(6) else ""

        // 1. Exact BLE address match
        savedSensors.firstOrNull {
            val savedNorm = normalizeTpmsAddressOrId(it.address) ?: it.address.trim().uppercase(Locale.US)
            savedNorm.equals(normAddr, ignoreCase = true)
        }?.let { return it }

        // 2. Reversed-endian MAC match (dual-endian support for JK Tyre / Treel)
        if (reversedAddrHex.length == 12) {
            savedSensors.firstOrNull {
                val savedHex = (normalizeTpmsAddressOrId(it.address) ?: it.address).replace(":", "").uppercase(Locale.US)
                savedHex == reversedAddrHex
            }?.let { return it }
        }

        // 3. Explicit sensor ID match (or user entered 6-char short ID as address)
        val cleanId = sensorId.trim().uppercase(Locale.US)
        if (cleanId.isNotEmpty()) {
            savedSensors.firstOrNull { saved ->
                val savedAddrHex = saved.address.replace(":", "").uppercase(Locale.US)
                (saved.sensorId.isNotBlank() && saved.sensorId.trim().equals(cleanId, ignoreCase = true)) ||
                    savedAddrHex.equals(cleanId, ignoreCase = true) ||
                    (cleanId.length == 6 && savedAddrHex.length == 12 && savedAddrHex.endsWith(cleanId))
            }?.let { return it }
        }

        // 4. Match a 6-char printed short ID saved as address/sensorId against the BLE MAC tail
        if (addrSuffix6.length == 6) {
            savedSensors.firstOrNull { saved ->
                val savedAddrHex = saved.address.replace(":", "").uppercase(Locale.US)
                val savedIdHex = saved.sensorId.trim().uppercase(Locale.US)
                (savedAddrHex.length == 6 && savedAddrHex == addrSuffix6) ||
                    (savedIdHex.length == 6 && savedIdHex == addrSuffix6)
            }?.let { return it }
        }
        return null
    }

    /**
     * Applies a saved sensor's wheel mapping, calibration trim, and fallback ID to a raw reading.
     */
    fun applySensorCalibration(
        raw: TpmsSensorReading,
        saved: SavedTpmsSensor,
        deviceAddress: String = raw.deviceAddress,
    ): TpmsSensorReading {
        val calibratedPsi = (raw.pressurePsi + saved.pressureOffsetPsi).coerceIn(0.0, 140.0)
        val calibratedTemp = (raw.temperatureC + saved.tempOffsetC).coerceIn(-40.0, 140.0)
        return raw.copy(
            position = saved.position,
            sensorId = raw.sensorId.ifBlank { saved.sensorId.ifBlank { saved.address.replace(":", "").takeLast(6) } },
            pressurePsi = calibratedPsi,
            temperatureC = calibratedTemp,
            deviceAddress = deviceAddress.ifBlank { saved.address },
        )
    }

    /**
     * Parses common aftermarket BLE TPMS manufacturer / service-data advertisements:
     * - JK Tyre Smart Tyre / Treel B1M4-4 & TR414 frames (`0x0001`/`0x0100` `80:EA:CA` 16B/18B LE/BE & gated iBeacon)
     * - 7–10 byte `0x27A5` / `SYTPMS` / `BR` valve frames (`[status, batt_V*10, temp°C, pHi, pLo, ...]`)
     * - 18-byte BR/SYST/Jansite layout (full frame with 2-byte prefix or header)
     * - 14–17 byte BR/SYST/Jansite stripped layout (Android SparseArray removes the 2-byte company ID)
     * - 7–15 byte big-endian valve-cap clones (`[id0..3, pHi, pLo, temp+40, batt, flags]`)
     * - 6–10 byte compact generic payload (`[pos, pHi, pLo (kPa*10), temp+40, batt, flags]`)
     * Supports 5th wheel **Spare (Stepney)** codes (`0x84`, `0x05`, or `0x04` when 0x00-based).
     */
    fun parseManufacturerAdvertisement(
        bytes: ByteArray,
        deviceAddress: String,
        forcedProfile: TpmsDecoderProfile = TpmsDecoderProfile.AUTO,
        companyId: Int? = null,
        deviceName: String = "",
        serviceUuids: List<String> = emptyList(),
        aesKeyHex: String = "",
        rawAdHex: String = "",
    ): TpmsSensorReading? {
        if (bytes.size < 6) return null
        val hex = bytes.joinToString(" ") { "%02X".format(Locale.US, it) }
        val normalizedKey = normalizeAes128KeyHex(aesKeyHex)
        if (normalizedKey.length == 32) {
            detectEncryptedFfe0MacFrame(bytes, companyId, deviceAddress, serviceUuids, rawAdHex)?.let { enc ->
                tryDecryptFfe0Aes128Block(enc.cipherBlockBytes, normalizedKey, deviceAddress, hex)
                    ?.first
                    ?.let { return it }
            }
        }
        val explicitTreel = forcedProfile == TpmsDecoderProfile.JK_TREEL_SMART
        val isAppleCompany = companyId == 0x004C
        val hasTpmsName = deviceName.isNotBlank() && isLikelyTpmsDevice(deviceName)
        val has27a5Uuid = serviceUuids.any { it.contains("27a5", ignoreCase = true) }
        val allowAppleIbcn = isAppleCompany && (
            explicitTreel ||
                (forcedProfile == TpmsDecoderProfile.AUTO && hasTpmsName)
            )
        if (forcedProfile == TpmsDecoderProfile.AUTO && companyId != null && companyId in NON_TPMS_COMPANY_IDS && !allowAppleIbcn) {
            return null
        }

        if (forcedProfile == TpmsDecoderProfile.OPEN_HW_TEXT) {
            return if (isLikelyAsciiLine(bytes)) {
                parseOpenHardwareLine(bytes.toString(Charsets.UTF_8))?.copy(deviceAddress = deviceAddress)
            } else null
        }

        val tryTreel = forcedProfile == TpmsDecoderProfile.AUTO || explicitTreel
        val tryBr = forcedProfile == TpmsDecoderProfile.AUTO || forcedProfile == TpmsDecoderProfile.BR_16_18B_LE || explicitTreel
        val trySystBe = forcedProfile == TpmsDecoderProfile.AUTO || forcedProfile == TpmsDecoderProfile.SYST_BE_KPA_X10
        val tryGeneric = forcedProfile == TpmsDecoderProfile.AUTO || forcedProfile == TpmsDecoderProfile.GENERIC_6B_KPA_X10

        // 0. JK Tyre Smart Tyre / Treel (B1M4-4, TR414): check `80:EA:CA` (any offset 1..4) & gated iBeacon FIRST
        if (tryTreel) {
            parseJkTreelFrame(
                bytes = bytes,
                deviceAddress = deviceAddress,
                hex = hex,
                companyId = companyId,
                explicitProfile = explicitTreel,
                allowAppleIbeacon = allowAppleIbcn || (explicitTreel && bytes.size >= 23),
            )?.let { return it }
        }

        // 1. Standard 18-byte BR/SYST/Jansite format (with 0x80..0x84 or 0x00..0x05 index byte)
        if (tryBr && bytes.size >= 18) {
            parseBr18ByteFrame(bytes, deviceAddress, hex)?.let { return it }
        }

        // 2. 14–17 byte BR/SYST/Jansite frame when Android stripped the 2-byte company ID
        if (tryBr && bytes.size in 14..17) {
            parseBrStrippedFrame(bytes, deviceAddress, hex)?.let { return it }
        }

        // 3. 7–15 byte big-endian valve-cap clones (e.g. [status/pos, id1..3, pHi, pLo, temp+40, batt] or [id0..3, pHi, pLo, temp+40, batt])
        if (trySystBe && bytes.size in 7..15) {
            parseBigEndianValveClone(bytes, deviceAddress, hex)?.let { return it }
        }

        // 3b. 7–10 byte SYTPMS / BR / 0x27A5 format: [status, batt_V*10, temp°C, pHi, pLo (psi*10 or kPa), ...]
        if ((trySystBe || tryGeneric || explicitTreel) && bytes.size in 7..10) {
            val strictAuto = forcedProfile == TpmsDecoderProfile.AUTO
            if (!strictAuto || has27a5Uuid || hasTpmsName) {
                parseSytpms7ByteFrame(bytes, deviceAddress, hex, strictAuto = strictAuto)?.let { return it }
            }
        }

        // 4. Compact 6–10 byte generic payload: [pos/id, pHi, pLo (kPa*10), temp+40, batt, flags]
        if (tryGeneric) {
            val strictAuto = forcedProfile == TpmsDecoderProfile.AUTO
            val maxLen = if (strictAuto) 10 else 12
            if (bytes.size in 6..maxLen) {
                parseCompactGeneric6Byte(bytes, deviceAddress, hex, strictAuto = strictAuto)?.let { return it }
            }
        }

        return null
    }

    /**
     * Tests every specific decoder profile against a raw BLE payload so the UI can auto-select
     * or recommend the right decoder instead of leaving the user guessing.
     */
    fun detectMatchingProfiles(
        bytes: ByteArray,
        deviceAddress: String,
        companyIds: List<Int> = emptyList(),
        deviceName: String = "",
        serviceUuids: List<String> = emptyList(),
    ): List<Pair<TpmsDecoderProfile, TpmsSensorReading>> {
        if (bytes.size < 6) return emptyList()
        val idsToTry: List<Int?> = if (companyIds.isEmpty()) listOf(null) else companyIds
        val out = mutableListOf<Pair<TpmsDecoderProfile, TpmsSensorReading>>()
        val candidateProfiles = listOf(
            TpmsDecoderProfile.JK_TREEL_SMART,
            TpmsDecoderProfile.BR_16_18B_LE,
            TpmsDecoderProfile.SYST_BE_KPA_X10,
            TpmsDecoderProfile.GENERIC_6B_KPA_X10,
            TpmsDecoderProfile.OPEN_HW_TEXT,
        )
        for (prof in candidateProfiles) {
            for (cid in idsToTry) {
                val decoded = parseManufacturerAdvertisement(
                    bytes = bytes,
                    deviceAddress = deviceAddress,
                    forcedProfile = prof,
                    companyId = cid,
                    deviceName = deviceName,
                    serviceUuids = serviceUuids,
                )
                if (decoded != null) {
                    out.add(prof to decoded)
                    break
                }
            }
        }
        return out
    }

    /**
     * Decodes unencrypted JK Tyre Smart Tyre / Treel BLE broadcast frames (B1M4-4 & TR414 kits):
     * - 16-byte stripped (`0x0001`/`0x0100` removed by Android): `[pos, 0xEA, 0xCA, id0..2, p0..3 LE, t0..3 LE, batt, flags]`
     * - 18-byte full frame: `[c0, c1, pos, 0xEA, 0xCA, id0..2, p0..3 LE, t0..3 LE, batt, flags]`
     * - Gated iBeacon (`0x004C` + `0x02 0x15`) when user selects JK Treel profile or device name identifies Treel/TPMS.
     */
    private fun parseJkTreelFrame(
        bytes: ByteArray,
        deviceAddress: String,
        hex: String,
        companyId: Int?,
        explicitProfile: Boolean,
        allowAppleIbeacon: Boolean,
    ): TpmsSensorReading? {
        // Strip valid leading BLE AD manufacturer header (`[len, 0xFF, ...]`) before canonical offset checks.
        val (workBytes, adSkip) = stripLeadingAdMfgHeader(bytes)

        // A. Scan canonical `0xEA 0xCA` offsets only: 3 (18B full / 20B AD), 1 (16B stripped), 2 (1B prefixed stripped)
        val eaCaOffsets = listOf(3, 1, 2)
        for (eaOff in eaCaOffsets) {
            if (workBytes.size >= eaOff + 15 &&
                (workBytes[eaOff].toInt() and 0xFF) == 0xEA &&
                (workBytes[eaOff + 1].toInt() and 0xFF) == 0xCA
            ) {
                val baseOff = eaOff - 1
                val label = when {
                    adSkip > 0 && baseOff >= 2 -> "TREEL-20B"
                    baseOff >= 2 -> "TREEL-18B"
                    else -> "TREEL-16B"
                }
                decodeTreelEaCaPayload(
                    bytes = workBytes,
                    baseOffset = baseOff,
                    deviceAddress = deviceAddress,
                    hex = hex,
                    decoderLabel = label,
                    explicitProfile = explicitProfile,
                )?.let { return it }
            }
        }

        // B. 18-byte full frame fallback when user selected JK Treel profile (`0x00 0x01` or `0x01 0x00` header)
        if (explicitProfile && workBytes.size >= 18) {
            val has0001Header = ((workBytes[0].toInt() and 0xFF) == 0x00 && (workBytes[1].toInt() and 0xFF) == 0x01) ||
                ((workBytes[0].toInt() and 0xFF) == 0x01 && (workBytes[1].toInt() and 0xFF) == 0x00)
            if (has0001Header) {
                decodeTreelEaCaPayload(
                    bytes = workBytes,
                    baseOffset = 2,
                    deviceAddress = deviceAddress,
                    hex = hex,
                    decoderLabel = if (adSkip > 0) "TREEL-20B" else "TREEL-18B",
                    explicitProfile = explicitProfile,
                )?.let { return it }
            }
        }

        // C. 16-byte stripped frame fallback when user selected JK Treel profile & known company ID (non-80:EA:CA OUI batches)
        if (explicitProfile && workBytes.size in 16..20) {
            val idxByte = workBytes[0].toInt() and 0xFF
            val knownTreelCompany = companyId == 0x0001 || companyId == 0x0100 || companyId == 0x00AC || companyId == null
            val plausibleIdx = idxByte in 0x80..0x84 || idxByte in 0x00..0x05
            if (knownTreelCompany && plausibleIdx) {
                decodeTreelEaCaPayload(
                    bytes = workBytes,
                    baseOffset = 0,
                    deviceAddress = deviceAddress,
                    hex = hex,
                    decoderLabel = "TREEL-16B",
                    explicitProfile = explicitProfile,
                )?.let { return it }
            }
        }

        // D. Gated unencrypted Apple iBeacon-mode Treel frame (`02 15 <16B UUID> <2B major> <2B minor> <1B txPower>`)
        if (allowAppleIbeacon) {
            val ibcnStart = when {
                bytes.size >= 23 && (bytes[0].toInt() and 0xFF) == 0x02 && (bytes[1].toInt() and 0xFF) == 0x15 -> 2
                bytes.size >= 25 && (bytes[0].toInt() and 0xFF) == 0x4C && (bytes[1].toInt() and 0xFF) == 0x00 &&
                    (bytes[2].toInt() and 0xFF) == 0x02 && (bytes[3].toInt() and 0xFF) == 0x15 -> 4
                else -> -1
            }
            if (ibcnStart >= 0 && bytes.size >= ibcnStart + 20) {
                val major = ((bytes[ibcnStart + 16].toInt() and 0xFF) shl 8) or (bytes[ibcnStart + 17].toInt() and 0xFF)
                val minorHi = bytes[ibcnStart + 18].toInt() and 0xFF
                val minorLo = bytes[ibcnStart + 19].toInt() and 0xFF
                val minor = (minorHi shl 8) or minorLo

                val macTailId = deviceAddress.replace(":", "").takeLast(6).uppercase(Locale.US)
                    .ifBlank { "%04X".format(Locale.US, major) }

                // Packing 1: Major = kPa×10 (1000..6500), MinorHi = temp+40°C, MinorLo = battery %
                val psiFromMajorKpa10 = (major / 10.0) * 0.1450377
                if (major in 1000..6500 && psiFromMajorKpa10 in 14.0..95.0 && minorHi in 10..150 && minorLo in 0..100) {
                    return TpmsSensorReading(
                        position = posFromAddressHash(deviceAddress),
                        sensorId = macTailId,
                        pressurePsi = psiFromMajorKpa10,
                        temperatureC = (minorHi - 40.0).coerceIn(-40.0, 140.0),
                        batteryPct = minorLo,
                        sourceLabel = "BLE-ADV",
                        rawFrame = hex,
                        deviceAddress = deviceAddress,
                        decoderUsed = "TREEL-IBCN",
                    )
                }

                // Packing 2: Major = PSI×10 (100..950), Minor = temp °C×10 (-200..950)
                if (explicitProfile && major in 100..950) {
                    val tempC = minor.toShort() / 10.0
                    if (tempC in -30.0..105.0) {
                        return TpmsSensorReading(
                            position = posFromAddressHash(deviceAddress),
                            sensorId = macTailId,
                            pressurePsi = major / 10.0,
                            temperatureC = tempC,
                            batteryPct = null,
                            sourceLabel = "BLE-ADV",
                            rawFrame = hex,
                            deviceAddress = deviceAddress,
                            decoderUsed = "TREEL-IBCN",
                        )
                    }
                }

                // Packing 3: Major = Sensor ID, MinorHi = PSI (10..95), MinorLo = temp °C (0..75) or temp+40
                if (minor != 0 && minorHi in 10..95 && minorLo in 0..135) {
                    val tempC = if (minorLo > 75) (minorLo - 40.0) else minorLo.toDouble()
                    if (tempC in -30.0..95.0) {
                        return TpmsSensorReading(
                            position = posFromAddressHash(deviceAddress),
                            sensorId = "%04X".format(Locale.US, major),
                            pressurePsi = minorHi.toDouble(),
                            temperatureC = tempC,
                            batteryPct = null,
                            sourceLabel = "BLE-ADV",
                            rawFrame = hex,
                            deviceAddress = deviceAddress,
                            decoderUsed = "TREEL-IBCN",
                        )
                    }
                }
            }
        }

        return null
    }

    private fun decodeTreelEaCaPayload(
        bytes: ByteArray,
        baseOffset: Int,
        deviceAddress: String,
        hex: String,
        decoderLabel: String,
        explicitProfile: Boolean,
    ): TpmsSensorReading? {
        if (bytes.size < baseOffset + 16) return null
        val idxRaw = bytes[baseOffset].toInt() and 0xFF
        val battRaw = bytes[baseOffset + 14].toInt() and 0xFF
        val flags = bytes[baseOffset + 15].toInt() and 0xFF
        val hasEaCaMarker = (bytes[baseOffset + 1].toInt() and 0xFF) == 0xEA &&
            (bytes[baseOffset + 2].toInt() and 0xFF) == 0xCA
        if (battRaw !in 0..100) return null
        if (!explicitProfile && !hasEaCaMarker && (flags and 0xF0) != 0) return null

        val pos = decodeBrIndex(idxRaw, deviceAddress)
        val sensorId = "%02X%02X%02X".format(
            Locale.US,
            bytes[baseOffset + 3],
            bytes[baseOffset + 4],
            bytes[baseOffset + 5],
        )

        // Strict coherent LE decode first (pressure and temp must both match LE encoding).
        val pLe = leUInt32(bytes, baseOffset + 6)
        val tLe = leInt32(bytes, baseOffset + 10)
        val leKpa = when {
            pLe in 50_000L..900_000L -> pLe / 1000.0   // LE Pascals -> kPa
            pLe in 5_000L..49_999L -> pLe / 100.0      // LE 0.01 kPa (e.g. 28131 = 281.3 kPa = 40.8 PSI)
            pLe == 0L && explicitProfile -> 0.0        // Unmounted desk test on explicit JK Treel profile
            else -> null
        }
        val leTempC = tLe.takeIf { it in -4000..15000 }?.let { it / 100.0 }

        var chosenPsi: Double? = null
        var chosenTempC: Double? = null
        var chosenLabel = decoderLabel

        if (leKpa != null && leTempC != null) {
            val psi = leKpa * 0.14503773773
            val minPsi = if (explicitProfile) 0.0 else 5.0
            if (psi in minPsi..120.0) {
                chosenPsi = psi
                chosenTempC = leTempC
            }
        }

        // Strict coherent BE fallback only on explicit JK Treel profile (never mix LE & BE fields).
        if (chosenPsi == null && explicitProfile) {
            val pBe = beUInt32(bytes, baseOffset + 6)
            val tBe = beInt32(bytes, baseOffset + 10)
            val beKpa = when {
                pBe in 50_000L..900_000L -> pBe / 1000.0
                pBe in 5_000L..49_999L -> pBe / 100.0
                else -> null
            }
            val beTempC = tBe.takeIf { it in -4000..15000 }?.let { it / 100.0 }
            if (beKpa != null && beTempC != null) {
                val psi = beKpa * 0.14503773773
                if (psi in 0.0..120.0) {
                    chosenPsi = psi
                    chosenTempC = beTempC
                    chosenLabel = "$decoderLabel-BE"
                }
            }
        }

        val finalPsi = chosenPsi ?: return null
        val finalTemp = chosenTempC ?: return null
        return TpmsSensorReading(
            position = pos,
            sensorId = sensorId,
            pressurePsi = finalPsi,
            temperatureC = finalTemp.coerceIn(-40.0, 140.0),
            batteryPct = battRaw,
            isLeaking = (flags and 0x01) != 0,
            isFastLeak = (flags and 0x02) != 0,
            sourceLabel = "BLE-ADV",
            rawFrame = hex,
            deviceAddress = deviceAddress,
            decoderUsed = chosenLabel,
        )
    }

    /**
     * Decodes 7–10 byte `0x27A5` / `SYTPMS` / `BR` valve frames:
     * `[status, batt_V*10 (18..36 -> 1.8V..3.6V), temp°C, pHi, pLo (psi*10 or kPa), checksum...]`
     */
    private fun parseSytpms7ByteFrame(
        bytes: ByteArray,
        deviceAddress: String,
        hex: String,
        strictAuto: Boolean,
    ): TpmsSensorReading? {
        if (bytes.size < 6) return null
        val status = bytes[0].toInt() and 0xFF
        val battRaw = bytes[1].toInt() and 0xFF
        val tempRaw = bytes[2].toInt() and 0xFF
        val pWord = ((bytes[3].toInt() and 0xFF) shl 8) or (bytes[4].toInt() and 0xFF)
        if (battRaw !in 18..36) return null
        val tempC = if (tempRaw in 0..95) tempRaw.toDouble() else if (tempRaw in 96..180) tempRaw - 40.0 else return null
        val psi = when {
            pWord in 100..1100 -> pWord / 10.0 // psi * 10
            !strictAuto && pWord in 1000..6500 -> (pWord / 10.0) * 0.1450377 // kPa * 10
            else -> return null
        }
        if (psi !in 10.0..95.0) return null
        // Map CR1632/CR2032 lithium voltage (~2.0V empty -> ~3.0V full) to percentage
        val battPct = (((battRaw - 20) / 10.0) * 100.0).toInt().coerceIn(0, 100)
        return TpmsSensorReading(
            position = posFromAddressHash(deviceAddress),
            sensorId = deviceAddress.replace(":", "").takeLast(6).uppercase(Locale.US),
            pressurePsi = psi,
            temperatureC = tempC.coerceIn(-40.0, 140.0),
            batteryPct = battPct,
            isLeaking = (status and 0x04) != 0 || (status and 0x01) != 0,
            isFastLeak = (status and 0x02) != 0,
            sourceLabel = "BLE-ADV",
            rawFrame = hex,
            deviceAddress = deviceAddress,
            decoderUsed = "SYTPMS-7B",
        )
    }

    private fun beUInt32(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFFL) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 8) or
            (bytes[offset + 3].toLong() and 0xFFL)
    }

    private fun beInt32(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    private fun parseBr18ByteFrame(bytes: ByteArray, deviceAddress: String, hex: String): TpmsSensorReading? {
        val idxRaw = bytes[0].toInt() and 0xFF
        if (idxRaw !in 0..5 && idxRaw !in 0x80..0x84) return null
        val pLe = leUInt32(bytes, 8)
        if (pLe !in 50_000L..900_000L) return null
        val pressurePsi = (pLe / 1000.0) * 0.14503773773
        if (pressurePsi !in 5.0..120.0) return null

        val tLe = leInt32(bytes, 12)
        if (tLe !in -4000..15000) return null
        val tempC = tLe / 100.0
        val battRaw = bytes[16].toInt() and 0xFF
        if (battRaw !in 0..100) return null
        val flags = bytes[17].toInt() and 0xFF
        if ((flags and 0xF0) != 0) return null
        val pos = decodeBrIndex(idxRaw, deviceAddress)
        val sensorId = "%02X%02X%02X".format(Locale.US, bytes[1], bytes[2], bytes[3])
        return TpmsSensorReading(
            position = pos,
            sensorId = sensorId,
            pressurePsi = pressurePsi,
            temperatureC = tempC.coerceIn(-40.0, 140.0),
            batteryPct = battRaw,
            isLeaking = (flags and 0x01) != 0,
            isFastLeak = (flags and 0x02) != 0,
            sourceLabel = "BLE-ADV",
            rawFrame = hex,
            deviceAddress = deviceAddress,
            decoderUsed = "BR-18B",
        )
    }

    private fun parseBrStrippedFrame(bytes: ByteArray, deviceAddress: String, hex: String): TpmsSensorReading? {
        // Common 16-byte layout when 2-byte company ID (e.g. 0x00AC / 0x0100) is stripped by ScanRecord:
        // [idx, id0, id1, id2, p0..p3 LE Pa, t0..t3 LE °C*100, batt, flags] (14B) or
        // [idx, id0, id1, id2, id3, 00, p0..p3 LE Pa, t0..t3 LE °C*100, batt, flags] (16B)
        val idxRaw = bytes[0].toInt() and 0xFF
        if (idxRaw !in 0..5 && idxRaw !in 0x80..0x84) return null
        val pos = decodeBrIndex(idxRaw, deviceAddress)
        val sensorId = "%02X%02X%02X".format(Locale.US, bytes[1], bytes[2], bytes[3])

        val candidates = listOf(
            6 to 10, // 16-byte: p at 6..9, t at 10..13
            5 to 9,  // 15/16-byte variant: p at 5..8, t at 9..12
            7 to 11, // 17-byte variant: p at 7..10, t at 11..14
            4 to 8,  // 14-byte: p at 4..7, t at 8..11
            8 to 12, // 16/17-byte shifted: p at 8..11, t at 12..15
        )
        for ((pOff, tOff) in candidates) {
            if (bytes.size < tOff + 4) continue
            val pLe = leUInt32(bytes, pOff)
            if (pLe !in 50_000L..900_000L) continue
            val psi = (pLe / 1000.0) * 0.14503773773
            if (psi !in 5.0..120.0) continue
            val tLe = leInt32(bytes, tOff)
            if (tLe !in -4000..15000) continue
            val tempC = tLe / 100.0
            val battRaw = bytes.getOrNull(tOff + 4)?.let { it.toInt() and 0xFF }
            if (battRaw != null && battRaw !in 0..100) continue
            val flags = bytes.getOrNull(tOff + 5)?.let { it.toInt() and 0xFF } ?: 0
            if ((flags and 0xF0) != 0) continue
            return TpmsSensorReading(
                position = pos,
                sensorId = sensorId,
                pressurePsi = psi,
                temperatureC = tempC.coerceIn(-40.0, 140.0),
                batteryPct = battRaw,
                isLeaking = (flags and 0x01) != 0,
                isFastLeak = (flags and 0x02) != 0,
                sourceLabel = "BLE-ADV",
                rawFrame = hex,
                deviceAddress = deviceAddress,
                decoderUsed = "BR-${bytes.size}B",
            )
        }
        return null
    }

    private fun parseBigEndianValveClone(bytes: ByteArray, deviceAddress: String, hex: String): TpmsSensorReading? {
        // Layout A (8..15B): [pos/status, id0, id1, id2, pHi, pLo (kPa*10), temp+40, batt, (flags)]
        if (bytes.size >= 8) {
            val idxRaw = bytes[0].toInt() and 0xFF
            val flags = bytes.getOrNull(8)?.let { it.toInt() and 0xFF } ?: 0
            val pKpaX10 = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
            val tempRaw = bytes[6].toInt() and 0xFF
            val battRaw = bytes[7].toInt() and 0xFF
            val psiFromKpa10 = (pKpaX10 / 10.0) * 0.14503773773
            if ((idxRaw in 0..5 || idxRaw in 0x80..0x84) &&
                (flags and 0xF0) == 0 &&
                pKpaX10 in 1000..6500 && psiFromKpa10 in 14.0..95.0 &&
                tempRaw in 10..150 && battRaw in 0..100
            ) {
                val pos = decodeBrIndex(idxRaw, deviceAddress)
                val id = "%02X%02X%02X".format(Locale.US, bytes[1], bytes[2], bytes[3])
                return TpmsSensorReading(
                    position = pos,
                    sensorId = id,
                    pressurePsi = psiFromKpa10,
                    temperatureC = (tempRaw - 40.0).coerceIn(-40.0, 140.0),
                    batteryPct = battRaw,
                    isLeaking = (flags and 0x01) != 0,
                    isFastLeak = (flags and 0x02) != 0,
                    sourceLabel = "BLE-ADV",
                    rawFrame = hex,
                    deviceAddress = deviceAddress,
                    decoderUsed = "BE-KPA10",
                )
            }
        }
        // Layout B (9..15B): [id0..id3, pHi, pLo (kPa*10), temp+40, batt, flags]
        if (bytes.size >= 9) {
            val flags = bytes[8].toInt() and 0xFF
            val pKpaX10 = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
            val tempRaw = bytes[6].toInt() and 0xFF
            val battRaw = bytes[7].toInt() and 0xFF
            val psi = (pKpaX10 / 10.0) * 0.14503773773
            if ((flags and 0xF0) == 0 &&
                pKpaX10 in 1000..6500 && psi in 14.0..95.0 &&
                tempRaw in 10..150 && battRaw in 0..100
            ) {
                val id = "%02X%02X%02X%02X".format(Locale.US, bytes[0], bytes[1], bytes[2], bytes[3])
                return TpmsSensorReading(
                    position = posFromAddressHash(deviceAddress),
                    sensorId = id,
                    pressurePsi = psi,
                    temperatureC = (tempRaw - 40.0).coerceIn(-40.0, 140.0),
                    batteryPct = battRaw,
                    isLeaking = (flags and 0x01) != 0,
                    isFastLeak = (flags and 0x02) != 0,
                    sourceLabel = "BLE-ADV",
                    rawFrame = hex,
                    deviceAddress = deviceAddress,
                    decoderUsed = "BE-ID4",
                )
            }
        }
        return null
    }

    private fun parseCompactGeneric6Byte(
        bytes: ByteArray,
        deviceAddress: String,
        hex: String,
        strictAuto: Boolean = false,
    ): TpmsSensorReading? {
        val rawIdx = bytes[0].toInt() and 0xFF
        if (strictAuto && rawIdx !in 0..5 && rawIdx !in 0x80..0x84) return null
        val pos = when {
            rawIdx == 4 || rawIdx == 5 || rawIdx == 0x84 -> TirePosition.SPARE
            else -> when (rawIdx and 0x03) {
                0 -> TirePosition.FL
                1 -> TirePosition.FR
                2 -> TirePosition.RL
                else -> TirePosition.RR
            }
        }
        val pKpa = (((bytes[1].toInt() and 0xFF) shl 8) or (bytes[2].toInt() and 0xFF)) / 10.0
        val psi = pKpa * 0.1450377
        if (psi !in 5.0..120.0) return null
        val tempC = (bytes[3].toInt() and 0xFF) - 40.0
        if (strictAuto && tempC !in -30.0..110.0) return null
        val battRaw = bytes.getOrNull(4)?.let { it.toInt() and 0xFF }
        if (strictAuto && battRaw != null && battRaw !in 0..100) return null
        val batt = battRaw?.takeIf { it in 0..100 }
        val flags = bytes.getOrNull(5)?.let { it.toInt() and 0xFF } ?: 0
        if (strictAuto && (flags and 0xF8) != 0) return null
        return TpmsSensorReading(
            position = pos,
            sensorId = deviceAddress.replace(":", "").takeLast(6).uppercase(Locale.US),
            pressurePsi = psi,
            temperatureC = tempC.coerceIn(-40.0, 140.0),
            batteryPct = batt,
            isLeaking = (flags and 0x01) != 0,
            isFastLeak = (flags and 0x02) != 0,
            sourceLabel = "BLE-ADV",
            rawFrame = hex,
            deviceAddress = deviceAddress,
            decoderUsed = "COMPACT-6B",
        )
    }

    private fun decodeBrIndex(idxRaw: Int, deviceAddress: String): TirePosition = when (idxRaw) {
        0x80, 0x00, 0x01 -> TirePosition.FL
        0x81, 0x02 -> TirePosition.FR
        0x82, 0x03 -> TirePosition.RL
        0x83, 0x04 -> TirePosition.RR
        0x84, 0x05 -> TirePosition.SPARE
        else -> posFromAddressHash(deviceAddress)
    }

    private fun leUInt32(bytes: ByteArray, offset: Int): Long {
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun leInt32(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    /**
     * Parses open-hardware UTF-8 JSON/KV/CSV frames, e.g.:
     *   {"pos":"FL","psi":33.4,"t":26.0,"bat":92,"id":"A1B2"}
     *   {"pos":"SPARE","psi":36.0,"t":24.0,"bat":85}
     *   FL,33.4,26.0,92
     *   POS=SPARE;KPA=248;T=25;BAT=88
     */
    fun parseOpenHardwareLine(line: String): TpmsSensorReading? {
        val clean = line.trim()
        if (clean.isEmpty()) return null

        // JSON style
        if (clean.startsWith("{") && clean.endsWith("}")) {
            val posStr = extractJsonString(clean, "pos") ?: extractJsonString(clean, "wheel") ?: return null
            val pos = parsePosition(posStr) ?: return null
            val psi = extractJsonDouble(clean, "psi")
                ?: extractJsonDouble(clean, "kpa")?.let { it * 0.1450377 }
                ?: extractJsonDouble(clean, "bar")?.let { it * 14.5038 }
                ?: return null
            if (psi !in 5.0..120.0) return null
            val tempC = extractJsonDouble(clean, "t") ?: extractJsonDouble(clean, "temp") ?: 22.0
            val batt = extractJsonDouble(clean, "bat")?.toInt() ?: extractJsonDouble(clean, "batt")?.toInt()
            val id = extractJsonString(clean, "id") ?: "ESP-${pos.shortLabel}"
            val leak = clean.contains("\"leak\":true", ignoreCase = true)
            return TpmsSensorReading(
                position = pos,
                sensorId = id,
                pressurePsi = psi,
                temperatureC = tempC,
                batteryPct = batt?.coerceIn(0, 100),
                isLeaking = leak,
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
                decoderUsed = "JSON",
            )
        }

        // KV style: POS=FL;PSI=33.1;T=27;BAT=90
        if (clean.contains("=")) {
            val map = clean.split(";", ",", " ").mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null else part.substring(0, idx).uppercase(Locale.US).trim() to part.substring(idx + 1).trim()
            }.toMap()
            val pos = map["POS"]?.let(::parsePosition) ?: map["WHEEL"]?.let(::parsePosition) ?: return null
            val psi = map["PSI"]?.toDoubleOrNull()
                ?: map["KPA"]?.toDoubleOrNull()?.let { it * 0.1450377 }
                ?: map["BAR"]?.toDoubleOrNull()?.let { it * 14.5038 }
                ?: return null
            if (psi !in 5.0..120.0) return null
            return TpmsSensorReading(
                position = pos,
                sensorId = map["ID"] ?: "HW-${pos.shortLabel}",
                pressurePsi = psi,
                temperatureC = map["T"]?.toDoubleOrNull() ?: map["TEMP"]?.toDoubleOrNull() ?: 22.0,
                batteryPct = map["BAT"]?.toIntOrNull()?.coerceIn(0, 100),
                isLeaking = map["LEAK"] == "1" || map["LEAK"].equals("true", ignoreCase = true),
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
                decoderUsed = "KV",
            )
        }

        // CSV style: FL,33.4,26.0,92
        val parts = clean.split(",").map { it.trim() }
        if (parts.size >= 3) {
            val pos = parsePosition(parts[0]) ?: return null
            val pVal = parts[1].toDoubleOrNull() ?: return null
            val psi = if (pVal > 110.0) pVal * 0.1450377 else pVal // auto kPa if > 110
            if (psi !in 5.0..120.0) return null
            val tempC = parts[2].toDoubleOrNull() ?: 22.0
            val batt = parts.getOrNull(3)?.toIntOrNull()?.coerceIn(0, 100)
            return TpmsSensorReading(
                position = pos,
                sensorId = "CSV-${pos.shortLabel}",
                pressurePsi = psi,
                temperatureC = tempC,
                batteryPct = batt,
                sourceLabel = "OPEN-HW",
                rawFrame = clean,
                decoderUsed = "CSV",
            )
        }
        return null
    }

    /**
     * Parses a UDS `62 xx xx` 4- or 5-wheel (with Spare/Stepney) TPMS pressure response
     * when bytes hold kPa*10 uint16 big-endian or psi*4 uint8 values.
     */
    fun parseObdTpmsDidResponse(raw: String): Map<TirePosition, Double> {
        val up = raw.uppercase(Locale.US)
        if (up.contains("NO DATA") || up.contains("ERROR") || up.contains("7F 22") || up.contains("7F22")) {
            return emptyMap()
        }
        val tokens = up.replace("\r", " ").replace("\n", " ").replace(">", " ")
            .split(Regex("\\s+"))
            .filter { it.length == 2 && it.all { c -> c in '0'..'9' || c in 'A'..'F' } }
        val idx = tokens.indexOf("62")
        if (idx < 0 || tokens.size < idx + 7) return emptyMap()
        val data = tokens.drop(idx + 3).mapNotNull { it.toIntOrNull(16) }
        if (data.size < 4) return emptyMap()

        val out = linkedMapOf<TirePosition, Double>()
        if (data.size >= 10) {
            val vals5 = (0 until 5).map { i -> ((data[i * 2] shl 8) or data[i * 2 + 1]) / 10.0 }
            if (vals5.all { it in 100.0..650.0 }) {
                TirePosition.entries.forEachIndexed { i, pos -> out[pos] = vals5[i] * 0.1450377 }
                return out
            }
        }
        if (data.size >= 8) {
            val vals = (0 until 4).map { i -> ((data[i * 2] shl 8) or data[i * 2 + 1]) / 10.0 }
            if (vals.all { it in 100.0..600.0 }) {
                TirePosition.ROAD_WHEELS.forEachIndexed { i, pos -> out[pos] = vals[i] * 0.1450377 }
                return out
            }
        }
        // Fallback: 1 byte per wheel in psi*4 (supports 4 or 5 wheels including Spare/Stepney)
        val count = if (data.size >= 5) 5 else 4
        val singlePsi = data.take(count).map { it / 4.0 }
        if (singlePsi.take(4).all { it in 15.0..90.0 }) {
            TirePosition.ROAD_WHEELS.forEachIndexed { i, pos -> out[pos] = singlePsi[i] }
            if (count == 5 && singlePsi[4] in 15.0..90.0) {
                out[TirePosition.SPARE] = singlePsi[4]
            }
        }
        return out
    }

    fun parsePosition(raw: String): TirePosition? = when (raw.uppercase(Locale.US).trim()) {
        "FL", "LF", "0", "1", "FRONT_LEFT" -> TirePosition.FL
        "FR", "RF", "2", "FRONT_RIGHT" -> TirePosition.FR
        "RL", "LR", "3", "REAR_LEFT" -> TirePosition.RL
        "RR", "4", "REAR_RIGHT" -> TirePosition.RR
        "SP", "SPARE", "STEPNEY", "STEPHANY", "ST", "5", "05", "84", "BACKUP", "TRUNK" -> TirePosition.SPARE
        else -> null
    }

    private fun posFromAddressHash(addr: String): TirePosition {
        val h = kotlin.math.abs(addr.hashCode()) % TirePosition.ROAD_WHEELS.size
        return TirePosition.ROAD_WHEELS[h]
    }

    private fun extractJsonString(json: String, key: String): String? {
        val m = Regex(""""$key"\s*:\s*"([^"]+)"""", RegexOption.IGNORE_CASE).find(json)
        return m?.groupValues?.get(1)
    }

    private fun extractJsonDouble(json: String, key: String): Double? {
        val m = Regex(""""$key"\s*:\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).find(json)
        return m?.groupValues?.get(1)?.toDoubleOrNull()
    }
}
