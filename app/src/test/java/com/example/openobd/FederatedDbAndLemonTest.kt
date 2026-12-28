package com.example.openobd

import com.example.openobd.domain.charm.OperationCharmParser
import com.example.openobd.domain.opendbc.DbcFile
import com.example.openobd.domain.opendbc.DbcMessage
import com.example.openobd.domain.opendbc.DbcSignal
import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.stack.StackCollisionAndOemCatalog
import com.example.openobd.domain.stack.StackCollisionSeverity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FederatedDbAndLemonTest {

    @Test
    fun lemonManualsParser_supports2025OriginsNormalizesParentAndSkipsBundles() {
        val rootHtml = """
            <ul>
              <li><a href="Honda/">Honda</a></li>
              <li><a href="Toyota/">Toyota</a></li>
              <li><a href="https://evil.example/">Evil</a></li>
            </ul>
        """.trimIndent()
        val makes = OperationCharmParser.parseMakes(rootHtml, OperationCharmParser.LEMON_BASE_URL)
        assertEquals(listOf("Honda", "Toyota"), makes.map { it.title })
        assertTrue(makes.all { OperationCharmParser.isSameOriginLemonUrl(it.absoluteUrl) })
        assertFalse(OperationCharmParser.isSameOriginCharmUrl(makes.first().absoluteUrl))
        assertTrue(OperationCharmParser.isAllowedArchiveUrl(makes.first().absoluteUrl))

        val repairUrl = "https://lemon-manuals.la/Honda/2016/Accord/Repair%20and%20Diagnosis/"
        val repairHtml = """
            <a href="../Repair%20and%20Diagnosis%20%28Single%20Page%29/">Single Page</a>
            <a href="/bundle/Honda/2016/Accord/">Download Bundle</a>
            <a href="Quick%20Lookups/Wiring%20Diagrams/">Wiring Diagrams</a>
        """.trimIndent()
        val links = OperationCharmParser.parseDirectoryLinks(repairHtml, repairUrl)
        assertEquals(listOf("Wiring Diagrams"), links.map { it.title })
    }

    @Test
    fun seededOemPartLinks_referenceValidIcCatalogEntries() {
        val knownMpns = FederatedStackEngine.AUTOMOTIVE_IC_SPECS.map { it.partNumber }.toSet()
        for (oem in StackCollisionAndOemCatalog.SEEDED_OEM_PART_LINKS) {
            assertTrue("Missing IC links on ${oem.oemPartNo}", oem.icMpns.isNotEmpty())
            for (mpn in oem.icMpns) {
                assertTrue("Unknown IC MPN $mpn on ${oem.oemPartNo}", mpn in knownMpns)
            }
        }
    }

    @Test
    fun auditDbcCollisions_detectsOverlappingCanIdsAndReportsClean() {
        val sigA = DbcSignal("STEER_TQ", 0, 16, false, true, 1.0, 0.0, 0.0, 100.0, "Nm", 0, 15)
        val sigB = DbcSignal("BRAKE_FORCE", 8, 16, false, true, 1.0, 0.0, 0.0, 100.0, "N", 8, 23)
        val msgA = DbcMessage(0x200L, false, "STEERING_STATUS", 8, "EPS", listOf(sigA))
        val msgB = DbcMessage(0x200L, false, "IBOOSTER_STATE", 8, "BOOSTER", listOf(sigB))
        val msgC = DbcMessage(0x350L, false, "SAFE_MSG", 8, "ECU", emptyList())

        val dbcA = DbcFile("honda_dbc", mapOf(0x200L to msgA), mapOf("STEERING_STATUS" to msgA), 1, 0)
        val dbcB = DbcFile("ovcs_ibooster", mapOf(0x200L to msgB), mapOf("IBOOSTER_STATE" to msgB), 1, 0)
        val dbcC = DbcFile("clean_dbc", mapOf(0x350L to msgC), mapOf("SAFE_MSG" to msgC), 0, 0)

        val hits = StackCollisionAndOemCatalog.auditDbcCollisions(dbcA, dbcB)
        assertEquals(1, hits.size)
        assertEquals(StackCollisionSeverity.CRITICAL, hits[0].severity)
        assertTrue(hits[0].title.contains("0x200"))

        val clean = StackCollisionAndOemCatalog.auditDbcCollisions(dbcA, dbcC)
        assertEquals(1, clean.size)
        assertEquals(StackCollisionSeverity.INFO, clean[0].severity)
    }

    @Test
    fun auditVehicleAndSourceMismatches_flagsYearGapRhdAndDieselHybrid() {
        val twin = FederatedStackEngine.matchTwin("2016 Honda Cars India City")
        val findings = StackCollisionAndOemCatalog.auditVehicleAndSourceMismatches(
            vehicleLabel = "2016 Honda Cars India i-DTEC",
            requestedYear = 2016,
            manualSourceName = "charm.li",
            matchedManualYear = 2013,
            twin = twin,
            detectedFuel = "Diesel",
            opendbcSampleNames = listOf("honda_accord_hybrid_2018_can_generated"),
            isHondaPlatform = true,
        )
        assertTrue(findings.any { it.category == "Year Mismatch" && it.severity == StackCollisionSeverity.WARN })
        assertTrue(findings.any { it.category == "Market / RHD" && it.severity == StackCollisionSeverity.WARN })
        assertTrue(findings.any { it.category == "Fuel / DBC Mismatch" && it.severity == StackCollisionSeverity.CRITICAL })
        assertTrue(findings.any { it.category == "Addressing" })
        assertTrue(findings.any { it.category == "External Sources" })
    }
}
