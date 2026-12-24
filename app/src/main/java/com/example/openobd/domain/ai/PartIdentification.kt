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
data class ReplacementPartSuggestion(
    val brand: String = "OEM",
    val partNumber: String,
    val type: String = "OEM",
    val notes: String = "",
)

sealed interface PartScanUiState {
    data object Idle : PartScanUiState
    data class Analyzing(val statusText: String) : PartScanUiState
    data class Success(
        val result: PartIdentificationResult,
        val backend: ActiveAiBackend,
        val photoUriString: String,
        val userNote: String,
    ) : PartScanUiState
    data class SetupRequired(val title: String, val message: String) : PartScanUiState
    data class Error(val message: String) : PartScanUiState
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
    val damageDetails: List<String> = emptyList(),
    val likelyCauses: String = "",
    val estimatedPartCostUsd: String = "",
    val suggestedReplacements: List<ReplacementPartSuggestion> = emptyList(),
    val fitmentNote: String = "Verify exact part number against your VIN and engine code before ordering.",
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

    fun buildPartSearchUrl(suggestion: ReplacementPartSuggestion, profile: VehicleProfile): String {
        val query = listOfNotNull(
            profile.year.takeIf { it.isNotBlank() },
            profile.make.takeIf { it.isNotBlank() },
            profile.model.takeIf { it.isNotBlank() },
            suggestion.brand.takeIf { it.isNotBlank() },
            suggestion.partNumber,
            partName,
        ).joinToString(" ")
        return "https://www.google.com/search?q=${Uri.encode(query)}"
    }

    fun buildShareReportText(vehicleTitle: String = ""): String = buildString {
        appendLine("=== OPENOBD AI BROKEN PART SCAN ===")
        if (vehicleTitle.isNotBlank() && vehicleTitle != "Vehicle") {
            appendLine("Vehicle   : $vehicleTitle")
        }
        appendLine("Component : $partName ($subsystem)")
        appendLine("Condition : ${condition.label} · Confidence: $confidence")
        if (partNumberMarking.isNotBlank()) {
            appendLine("Stamped # : $partNumberMarking")
        }
        if (estimatedPartCostUsd.isNotBlank()) {
            appendLine("Est. Part : $estimatedPartCostUsd")
        }
        if (visibleDamage.isNotBlank()) {
            appendLine()
            appendLine("Damage Observed:")
            appendLine(visibleDamage)
        }
        if (damageDetails.isNotEmpty()) {
            damageDetails.forEach { appendLine("• $it") }
        }
        if (likelyCauses.isNotBlank()) {
            appendLine()
            appendLine("Likely Cause: $likelyCauses")
        }
        if (suggestedReplacements.isNotEmpty()) {
            appendLine()
            appendLine("Suggested Replacement Part Numbers:")
            suggestedReplacements.forEach { r ->
                val note = if (r.notes.isNotBlank()) " — ${r.notes}" else ""
                appendLine("• [${r.type}] ${r.brand} ${r.partNumber}$note")
            }
        }
        appendLine()
        append(fitmentNote)
    }.trimEnd()
}

object PartAnalysisParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    const val PASS1_PART_ID_INSTRUCTION = """
You are an expert automotive technician, engine component identifier, and parts specialist.
Inspect the attached vehicle component photo carefully along with the vehicle profile, active DTCs, and user note.
Respond with ONLY a raw JSON object (no markdown fences, no extra prose) using this exact schema:
{
  "partName": "Specific component name (e.g., PCV Breather Hose, Ignition Coil Pack, Serpentine Belt, Thermostat Housing)",
  "subsystem": "System name (e.g., Cooling, Ignition, Fuel/Air, Charging, Exhaust, Brakes, Suspension)",
  "partNumberMarking": "Exact stamped/printed OEM or aftermarket part number if clearly legible in the photo, otherwise empty string",
  "visibleDamage": "Concise 1-2 sentence summary of cracks, oil leaks, corrosion, carbon fouling, frayed ribs, melted insulation, or wear",
  "damageDetails": ["Up to 4 short bullet findings describing specific wear/failure indicators visible"],
  "likelyCauses": "Brief explanation of what usually causes this failure",
  "condition": "CRITICAL_REPLACE | WORN_SERVICE | SUSPECT_CHECK | NORMAL",
  "confidence": "High | Medium | Low",
  "estimatedPartCostUsd": "Realistic USD replacement part cost range (e.g., $25–$85)",
  "suggestedReplacements": [
    {
      "brand": "OEM manufacturer or major aftermarket brand (e.g., Honda Genuine, Denso, Bosch, NGK, Gates, ACDelco)",
      "partNumber": "Verified reference part number for the identified component & vehicle if known, or 'Check VIN Catalog' if vehicle is unspecified",
      "type": "Stamped | OEM | Aftermarket",
      "notes": "Brief fitment note (e.g., includes O-ring gasket, verify engine displacement)"
    }
  ],
  "fitmentNote": "Short reminder to confirm exact part number against the vehicle VIN before purchasing.",
  "manualSearchKeywords": ["5 to 8 concise terms for searching a factory service manual: part aliases, torque, gasket, bracket, bolt, test"]
}
Be honest about uncertainty: only report a stamped partNumberMarking when legible in the photo, and for suggestedReplacements provide up to 4 realistic OEM/aftermarket reference options clearly flagging fitment verification.
"""

    fun parsePass1Json(rawText: String): PartIdentificationResult? {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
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

            val damageDetails = obj["damageDetails"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                ?.filter { it.isNotBlank() }
                ?.take(6)
                .orEmpty()

            val replacements = obj["suggestedReplacements"]?.jsonArray
                ?.mapNotNull { el ->
                    runCatching {
                        val r = el.jsonObject
                        val pNum = r["partNumber"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                        if (pNum.isBlank()) return@runCatching null
                        ReplacementPartSuggestion(
                            brand = r["brand"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "OEM" },
                            partNumber = pNum,
                            type = r["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "OEM" },
                            notes = r["notes"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                        )
                    }.getOrNull()
                }
                ?.take(5)
                .orEmpty()

            val fitmentNote = obj["fitmentNote"]?.jsonPrimitive?.contentOrNull?.trim()
                .takeUnless { it.isNullOrBlank() }
                ?: "Verify exact part number against your VIN and engine code before ordering."

            PartIdentificationResult(
                partName = partName,
                subsystem = obj["subsystem"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Powertrain" },
                partNumberMarking = obj["partNumberMarking"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                visibleDamage = obj["visibleDamage"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                condition = condition,
                confidence = obj["confidence"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().ifBlank { "Medium" },
                manualSearchKeywords = keywords,
                damageDetails = damageDetails,
                likelyCauses = obj["likelyCauses"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                estimatedPartCostUsd = obj["estimatedPartCostUsd"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                suggestedReplacements = replacements,
                fitmentNote = fitmentNote,
            )
        }.getOrNull()
    }
}
