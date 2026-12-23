package com.example.openobd.domain.ai

import android.net.Uri
import com.example.openobd.domain.manual.VehicleProfile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
enum class PartCondition(val label: String) {
    CRITICAL_REPLACE("Replace Now"),
    WORN_SERVICE("Worn / Service"),
    SUSPECT_CHECK("Verify Physically"),
    NORMAL("Appears Normal"),
}

@Serializable
data class PartIdentificationResult(
    val partName: String,
    val subsystem: String = "Powertrain",
    val partNumberMarking: String = "",
    val visibleDamage: String = "",
    val condition: PartCondition = PartCondition.SUSPECT_CHECK,
    val confidence: String = "Medium",
    val manualSearchKeywords: List<String> = emptyList(),
) {
    fun buildManualQuery(userNote: String): String {
        return buildList {
            add(partName)
            if (partNumberMarking.isNotBlank()) add(partNumberMarking)
            add(subsystem)
            addAll(manualSearchKeywords)
            if (userNote.isNotBlank()) add(userNote)
        }.joinToString(" ")
    }

    fun buildOfficialManualUrl(profile: VehicleProfile): String {
        val parts = listOfNotNull(
            profile.year.takeIf { it.isNotBlank() },
            profile.make.takeIf { it.isNotBlank() },
            profile.model.takeIf { it.isNotBlank() },
            partName,
            partNumberMarking.takeIf { it.isNotBlank() },
            "OEM repair manual replacement torque spec",
        ).joinToString(" ")
        return "https://www.google.com/search?q=${Uri.encode(parts)}"
    }
}

object PartAnalysisParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    const val PASS1_PART_ID_INSTRUCTION = """
You are an expert automotive parts identifier and failure analyst.
Inspect the attached vehicle component photo carefully and respond with ONLY a raw JSON object (no markdown fences) using this exact schema:
{
  "partName": "Specific component name (e.g., PCV Breather Hose, Ignition Coil Pack, Serpentine Belt)",
  "subsystem": "System name (e.g., Cooling, Ignition, Fuel/Air, Charging, Brakes, Suspension)",
  "partNumberMarking": "Exact stamped/printed OEM or aftermarket part number if legible, otherwise empty string",
  "visibleDamage": "Concise description of cracks, oil leaks, corrosion, carbon fouling, frayed ribs, melted insulation, or wear",
  "condition": "CRITICAL_REPLACE | WORN_SERVICE | SUSPECT_CHECK | NORMAL",
  "confidence": "High | Medium | Low",
  "manualSearchKeywords": ["5 to 8 concise terms for searching a factory service manual: part aliases, torque, gasket, bracket, bolt, test"]
}
Never invent part numbers that are not clearly visible.
"""

    fun parsePass1Json(rawText: String): PartIdentificationResult? {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val slice = cleaned.substring(start, end + 1)

        return runCatching {
            val obj = json.parseToJsonElement(slice).jsonObject
            val partName = obj["partName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (partName.isBlank()) return null

            val conditionRaw = obj["condition"]?.jsonPrimitive?.contentOrNull?.uppercase().orEmpty()
            val condition = runCatching { PartCondition.valueOf(conditionRaw) }
                .getOrElse {
                    when {
                        conditionRaw.contains("CRIT") || conditionRaw.contains("REPLACE") -> PartCondition.CRITICAL_REPLACE
                        conditionRaw.contains("WORN") || conditionRaw.contains("SERVICE") -> PartCondition.WORN_SERVICE
                        conditionRaw.contains("NORM") || conditionRaw.contains("GOOD") -> PartCondition.NORMAL
                        else -> PartCondition.SUSPECT_CHECK
                    }
                }

            val keywords = obj["manualSearchKeywords"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                ?.filter { it.length >= 2 }
                ?.take(10)
                .orEmpty()

            PartIdentificationResult(
                partName = partName,
                subsystem = obj["subsystem"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Powertrain" },
                partNumberMarking = obj["partNumberMarking"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                visibleDamage = obj["visibleDamage"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                condition = condition,
                confidence = obj["confidence"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Medium" },
                manualSearchKeywords = keywords,
            )
        }.getOrNull()
    }
}
