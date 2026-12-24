package com.example.openobd.domain.pro

import android.content.Context
import android.util.Xml
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class EcuDbRequest(
    val name: String,
    val sentHex: String,
    val replyPrefix: String = "",
    val minBytes: Int = 0,
)

@Serializable
data class EcuDbDataField(
    val name: String,
    val requestName: String = "",
    val byteOffset: Int = 0,
    val bitsCount: Int = 8,
    val unit: String = "",
    val step: Double = 1.0,
    val offset: Double = 0.0,
    val description: String = "",
)

@Serializable
data class EcuDbDocument(
    val ecuName: String,
    val protocol: String = "CAN",
    val sourceFile: String = "",
    val requests: List<EcuDbRequest> = emptyList(),
    val fields: List<EcuDbDataField> = emptyList(),
) {
    fun toJson(): String = EcuDatabaseEngine.prettyJson.encodeToString(this)
}

@Serializable
data class ExtractedGraphicAsset(
    val fileName: String,
    val absolutePath: String,
    val sizeBytes: Long,
)

@Serializable
data class EcuDatabaseImportResult(
    val sourceName: String,
    val documents: List<EcuDbDocument>,
    val jsonFilesSaved: List<String>,
    val graphicsExtracted: List<ExtractedGraphicAsset>,
    val warnings: List<String> = emptyList(),
)

/**
 * Real XML + ZIP (ecu.zip) ECU database engine:
 * - ZIP-Slip safe extraction via ZipInputStream
 * - Parses DDT2000/OpenOBD-style XML definitions via XmlPullParser
 * - Converts parsed ECU documents into internal JSON persisted under filesDir/ecu_db/
 * - Extracts embedded graphic assets (.png/.jpg/.webp) for UI preview
 */
object EcuDatabaseEngine {

    internal val prettyJson = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private const val MAX_ZIP_ENTRIES = 256
    private const val MAX_ENTRY_BYTES = 16L * 1024L * 1024L // 16 MB per entry
    private const val MAX_TOTAL_BYTES = 64L * 1024L * 1024L // 64 MB total extracted

    private fun readEntryBounded(input: InputStream, maxBytes: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    fun dbRootDir(context: Context): File = File(context.filesDir, "ecu_db").apply { mkdirs() }
    fun jsonDir(context: Context): File = File(dbRootDir(context), "json").apply { mkdirs() }
    fun graphicsDir(context: Context): File = File(dbRootDir(context), "graphics").apply { mkdirs() }

    /**
     * Parses a DDT2000 / OpenOBD ECU XML definition stream into an EcuDbDocument.
     */
    fun parseEcuXml(input: InputStream, sourceName: String): EcuDbDocument {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, "UTF-8")

        var ecuName = sourceName.substringBeforeLast(".")
        var protocol = "CAN"
        val requests = mutableListOf<EcuDbRequest>()
        val fields = mutableListOf<EcuDbDataField>()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name.lowercase()) {
                    "target", "ecu" -> {
                        ecuName = parser.getAttributeValue(null, "Name")
                            ?: parser.getAttributeValue(null, "name")
                            ?: ecuName
                        protocol = parser.getAttributeValue(null, "Protocol")
                            ?: parser.getAttributeValue(null, "protocol")
                            ?: protocol
                    }
                    "request" -> {
                        val rName = parser.getAttributeValue(null, "Name")
                            ?: parser.getAttributeValue(null, "name")
                            ?: "Req_${requests.size + 1}"
                        val sendHex = parser.getAttributeValue(null, "SendBytes")
                            ?: parser.getAttributeValue(null, "sentHex")
                            ?: parser.getAttributeValue(null, "hex")
                            ?: ""
                        val reply = parser.getAttributeValue(null, "ReplyPrefix")
                            ?: parser.getAttributeValue(null, "reply")
                            ?: ""
                        val minBytes = (parser.getAttributeValue(null, "MinBytes")
                            ?: parser.getAttributeValue(null, "minBytes"))?.toIntOrNull() ?: 0
                        requests.add(EcuDbRequest(rName, sendHex.uppercase().replace(" ", ""), reply.uppercase(), minBytes))
                    }
                    "data", "field", "parameter" -> {
                        val fName = parser.getAttributeValue(null, "Name")
                            ?: parser.getAttributeValue(null, "name")
                            ?: "Param_${fields.size + 1}"
                        val reqName = parser.getAttributeValue(null, "Request")
                            ?: parser.getAttributeValue(null, "request")
                            ?: ""
                        val byteOffset = (parser.getAttributeValue(null, "ByteOffset")
                            ?: parser.getAttributeValue(null, "offsetByte"))?.toIntOrNull() ?: 0
                        val bitsCount = (parser.getAttributeValue(null, "BitsCount")
                            ?: parser.getAttributeValue(null, "bits"))?.toIntOrNull() ?: 8
                        val unit = parser.getAttributeValue(null, "Unit")
                            ?: parser.getAttributeValue(null, "unit")
                            ?: ""
                        val step = (parser.getAttributeValue(null, "Step")
                            ?: parser.getAttributeValue(null, "factor"))?.toDoubleOrNull() ?: 1.0
                        val offset = (parser.getAttributeValue(null, "Offset")
                            ?: parser.getAttributeValue(null, "offset"))?.toDoubleOrNull() ?: 0.0
                        val desc = parser.getAttributeValue(null, "Description")
                            ?: parser.getAttributeValue(null, "comment")
                            ?: ""
                        fields.add(
                            EcuDbDataField(
                                name = fName,
                                requestName = reqName,
                                byteOffset = byteOffset,
                                bitsCount = bitsCount,
                                unit = unit,
                                step = step,
                                offset = offset,
                                description = desc,
                            )
                        )
                    }
                }
            }
            event = parser.next()
        }
        return EcuDbDocument(
            ecuName = ecuName,
            protocol = protocol,
            sourceFile = sourceName,
            requests = requests,
            fields = fields,
        )
    }

    /**
     * Imports an `ecu.zip` archive (or single `.xml` file) safely:
     * validates ZIP entry names against path traversal, converts XMLs to internal JSON,
     * and extracts embedded graphic files (.png/.jpg/.jpeg/.webp).
     */
    fun importArchiveOrXml(
        context: Context,
        bytes: ByteArray,
        displayName: String,
    ): EcuDatabaseImportResult {
        val jDir = jsonDir(context)
        val gDir = graphicsDir(context)
        val gCanonical = gDir.canonicalPath

        val docs = mutableListOf<EcuDbDocument>()
        val jsonSaved = mutableListOf<String>()
        val graphics = mutableListOf<ExtractedGraphicAsset>()
        val warnings = mutableListOf<String>()

        if (displayName.lowercase().endsWith(".xml")) {
            val doc = parseEcuXml(ByteArrayInputStream(bytes), displayName)
            docs.add(doc)
            val jsonFile = File(jDir, sanitizeFileName(doc.ecuName) + ".json")
            jsonFile.writeText(doc.toJson(), Charsets.UTF_8)
            jsonSaved.add(jsonFile.name)
        } else {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                var entryCount = 0
                var cumulativeBytes = 0L
                while (entry != null) {
                    if (++entryCount > MAX_ZIP_ENTRIES) {
                        warnings.add("Archive entry limit ($MAX_ZIP_ENTRIES) reached; remaining entries skipped.")
                        break
                    }
                    val safeName = entry.name.replace("\\", "/")
                    if (!entry.isDirectory && !safeName.contains("..") && !safeName.startsWith("/")) {
                        val lower = safeName.lowercase()
                        val remainingBudget = (MAX_TOTAL_BYTES - cumulativeBytes).coerceAtLeast(0L)
                        val entryLimit = minOf(MAX_ENTRY_BYTES, remainingBudget)
                        val entryBytes = readEntryBounded(zis, entryLimit)
                        if (entryBytes == null) {
                            warnings.add("Skipped oversized archive entry: $safeName")
                            zis.closeEntry()
                            entry = zis.nextEntry
                            continue
                        }
                        cumulativeBytes += entryBytes.size
                        when {
                            lower.endsWith(".xml") -> {
                                runCatching {
                                    val doc = parseEcuXml(ByteArrayInputStream(entryBytes), safeName.substringAfterLast("/"))
                                    docs.add(doc)
                                    val jsonFile = File(jDir, sanitizeFileName(doc.ecuName) + ".json")
                                    jsonFile.writeText(doc.toJson(), Charsets.UTF_8)
                                    jsonSaved.add(jsonFile.name)
                                }.onFailure { err ->
                                    warnings.add("Skipped XML $safeName: ${err.message}")
                                }
                            }
                            lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") -> {
                                val outName = sanitizeFileName(safeName.substringAfterLast("/"))
                                val outFile = File(gDir, outName)
                                if (outFile.canonicalPath.startsWith(gCanonical + File.separator)) {
                                    outFile.writeBytes(entryBytes)
                                    graphics.add(ExtractedGraphicAsset(outName, outFile.absolutePath, outFile.length()))
                                } else {
                                    warnings.add("Blocked unsafe graphic path: $safeName")
                                }
                            }
                            lower.endsWith(".json") -> {
                                runCatching {
                                    val doc = prettyJson.decodeFromString<EcuDbDocument>(entryBytes.toString(Charsets.UTF_8))
                                    docs.add(doc)
                                    val outFile = File(jDir, sanitizeFileName(doc.ecuName) + ".json")
                                    outFile.writeText(doc.toJson(), Charsets.UTF_8)
                                    jsonSaved.add(outFile.name)
                                }.onFailure {
                                    warnings.add("Ignored non-ECU JSON: $safeName")
                                }
                            }
                        }
                    } else if (!entry.isDirectory) {
                        warnings.add("Blocked unsafe archive entry: ${entry.name}")
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }

        return EcuDatabaseImportResult(
            sourceName = displayName,
            documents = docs,
            jsonFilesSaved = jsonSaved,
            graphicsExtracted = graphics,
            warnings = warnings,
        )
    }

    /** Loads previously converted internal JSON ECU definitions + extracted graphics from filesDir. */
    fun loadStoredDatabase(context: Context): Pair<List<EcuDbDocument>, List<ExtractedGraphicAsset>> {
        val docs = jsonDir(context).listFiles()
            ?.filter { it.extension.equals("json", ignoreCase = true) }
            ?.mapNotNull { file ->
                runCatching { prettyJson.decodeFromString<EcuDbDocument>(file.readText(Charsets.UTF_8)) }.getOrNull()
            }
            ?.sortedBy { it.ecuName }
            .orEmpty()
        val graphics = graphicsDir(context).listFiles()
            ?.filter { it.isFile }
            ?.map { ExtractedGraphicAsset(it.name, it.absolutePath, it.length()) }
            ?.sortedBy { it.fileName }
            .orEmpty()
        return docs to graphics
    }

    /** Generates a real sample `ecu.zip` containing two ECU XML specs + an embedded PNG badge graphic. */
    fun buildSampleEcuZipBytes(): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            val ecmXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Target Name="EMS3125_CRDi_BS6" Protocol="ISO15765_CAN">
                    <Requests>
                        <Request Name="Read_DPF_Soot" SendBytes="222014" ReplyPrefix="622014" MinBytes="4" />
                        <Request Name="Read_DPF_Ash" SendBytes="222015" ReplyPrefix="622015" MinBytes="7" />
                        <Request Name="Read_RPM" SendBytes="010C" ReplyPrefix="410C" MinBytes="4" />
                        <Request Name="Start_DPF_Regen" SendBytes="31010F01" ReplyPrefix="7101" MinBytes="3" />
                    </Requests>
                    <Datas>
                        <Data Name="DPF_Soot_Load" Request="Read_DPF_Soot" ByteOffset="0" BitsCount="8" Unit="%" Step="0.392" Offset="0" Description="Calculated soot accumulation percentage" />
                        <Data Name="DPF_Oil_Ash" Request="Read_DPF_Ash" ByteOffset="0" BitsCount="16" Unit="g" Step="0.1" Offset="0" Description="Non-combustible oil ash mass" />
                        <Data Name="Engine_Speed" Request="Read_RPM" ByteOffset="0" BitsCount="16" Unit="RPM" Step="0.25" Offset="0" Description="Crankshaft speed" />
                    </Datas>
                </Target>
            """.trimIndent()
            val bcmXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Target Name="BCM_T4_Gateway" Protocol="ISO15765_CAN">
                    <Requests>
                        <Request Name="Door_Lock_Status" SendBytes="22F010" ReplyPrefix="62F010" MinBytes="4" />
                        <Request Name="AutoLock_Speed" SendBytes="2EF01201" ReplyPrefix="6EF012" MinBytes="3" />
                    </Requests>
                    <Datas>
                        <Data Name="Central_Lock_State" Request="Door_Lock_Status" ByteOffset="0" BitsCount="8" Unit="flag" Step="1" Offset="0" Description="1=Locked, 0=Unlocked" />
                    </Datas>
                </Target>
            """.trimIndent()

            zos.putNextEntry(ZipEntry("ecus/EMS3125_CRDi_BS6.xml"))
            zos.write(ecmXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("ecus/BCM_T4_Gateway.xml"))
            zos.write(bcmXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // Minimal valid 1x1 cyan PNG embedded graphic for extraction verification
            val tinyCyanPng = byteArrayOf(
                0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x02, 0x00, 0x00, 0x00, 0x90.toByte(), 0x77, 0x53, 0xDE.toByte(),
                0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54,
                0x08, 0xD7.toByte(), 0x63, 0x60, 0xF8.toByte(), 0xFF.toByte(), 0x1F, 0x00, 0x03, 0x01, 0x01, 0x00,
                0x18, 0xDD.toByte(), 0x8D.toByte(), 0xB0.toByte(),
                0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44,
                0xAE.toByte(), 0x42, 0x60, 0x82.toByte(),
            )
            zos.putNextEntry(ZipEntry("graphics/ecu_badge_cyan.png"))
            zos.write(tinyCyanPng)
            zos.closeEntry()
        }
        return bos.toByteArray()
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "ecu_entry" }
}
