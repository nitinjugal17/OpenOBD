package com.example.openobd.domain.ai

import java.util.UUID

/**
 * Extracts interactive garage verification & repair checklist items from structured AI responses.
 */
object RepairGuideParser {

    private val checkboxLineRegex = Regex("""^\s*(?:[-*]|\d+\.)\s*\[\s*[xX ]?\s*]\s+(.+)$""")
    private val checklistHeaderRegex = Regex("""(?i)#{1,3}\s*.*checklist|verification\s*&\s*fix|step-by-step.*(?:fix|check|repair)""")
    private val numberedStepRegex = Regex("""^\s*(\d+)\.\s+(.+)$""")

    fun extractChecklistSteps(markdown: String): List<RepairChecklistStep> {
        val lines = markdown.lines()
        val steps = mutableListOf<RepairChecklistStep>()

        // 1. Prefer explicit Markdown checkboxes (- [ ] ...)
        for (line in lines) {
            val match = checkboxLineRegex.matchEntire(line)
            if (match != null) {
                val cleaned = match.groupValues[1]
                    .replace("**", "")
                    .trim()
                if (cleaned.length >= 8) {
                    steps.add(
                        RepairChecklistStep(
                            id = UUID.randomUUID().toString(),
                            text = cleaned,
                            isChecked = false,
                        )
                    )
                }
            }
        }

        if (steps.isNotEmpty()) return steps.take(12)

        // 2. Fallback: extract numbered steps inside a Checklist / Verification & Fix section
        var inChecklistSection = false
        for (line in lines) {
            if (checklistHeaderRegex.containsMatchIn(line)) {
                inChecklistSection = true
                continue
            }
            if (inChecklistSection && line.trimStart().startsWith("##")) {
                break
            }
            if (inChecklistSection) {
                val m = numberedStepRegex.matchEntire(line)
                if (m != null) {
                    val cleaned = m.groupValues[2].replace("**", "").trim()
                    if (cleaned.length >= 8) {
                        steps.add(
                            RepairChecklistStep(
                                id = UUID.randomUUID().toString(),
                                text = cleaned,
                                isChecked = false,
                            )
                        )
                    }
                }
            }
        }
        return steps.take(10)
    }
}
