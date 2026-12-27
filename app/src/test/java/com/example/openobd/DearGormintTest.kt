package com.example.openobd

import com.example.openobd.domain.deargormint.DearGormintBillingEngine
import com.example.openobd.domain.deargormint.DearGormintEmailComposer
import com.example.openobd.domain.deargormint.DearGormintRates
import com.example.openobd.domain.deargormint.IndianRoadAuthorityResolver
import com.example.openobd.domain.deargormint.IndianRoadType
import com.example.openobd.domain.deargormint.JoltSeverity
import com.example.openobd.domain.deargormint.ManualPotholeMark
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RoadEventSeverity
import com.example.openobd.domain.toll.RoadEventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DearGormintTest {

    private fun loadBundledResolver(): IndianRoadAuthorityResolver {
        val candidates = listOf(
            File("src/main/assets/deargormint/authorities.json"),
            File("app/src/main/assets/deargormint/authorities.json"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Bundled authorities.json not found in ${candidates.map { it.absolutePath }}")
        return IndianRoadAuthorityResolver(file.readText())
    }

    @Test
    fun authorityResolver_parsesBundledDirectoryAndRoutesNhShAndCityRoads() {
        val resolver = loadBundledResolver()
        assertTrue(resolver.statePwds.size >= 30)
        assertTrue(resolver.cities.size >= 30)

        // National Highway -> NHAI (1033) + MoRTH CC
        val nh = resolver.resolve("NH75", "trunk", "Latteri, Vellore", "Tamil Nadu, IN")
        assertEquals(IndianRoadType.NH, nh.roadType)
        assertTrue(nh.office.name.contains("NHAI"))
        assertEquals("1033", nh.office.phone)
        assertTrue(nh.allToEmails.contains("rajmargyatra@nhai.org"))
        assertTrue(nh.allCcEmails.contains("js.morth@gov.in"))
        assertTrue(nh.legalBasis.contains("National Highways Act", ignoreCase = true))

        // State Highway -> Tamil Nadu PWD
        val sh = resolver.resolve("SH95", "secondary", "Kolar", "Tamil Nadu, IN")
        assertEquals(IndianRoadType.SH, sh.roadType)
        assertTrue(sh.office.name.contains("Tamil Nadu", ignoreCase = true))

        // Urban road in Bengaluru -> Greater Bengaluru Authority (BBMP match token)
        val urban = resolver.resolve("100 Feet Road", "residential", "Indiranagar, Bengaluru", "Karnataka, IN")
        assertEquals(IndianRoadType.URBAN, urban.roadType)
        assertTrue(urban.office.name.contains("Bengaluru", ignoreCase = true))
        assertTrue(urban.allCcEmails.contains("js.morth@gov.in"))
    }

    @Test
    fun billingEngine_calculatesExactRatesSurchargeAndInvoiceEmail() {
        val resolver = loadBundledResolver()
        val auth = resolver.resolve("NH44", "trunk", "Hosur Road", "Karnataka, IN")

        // Only minor bumps -> NO bad-stretch surcharge
        val minorOnly = listOf(
            RecordedMotionEvent("1", 1000L, RoadEventType.BUMP, RoadEventSeverity.MILD, 12.97, 77.59, 40.0, 0.45f, note = "0.45g"),
            RecordedMotionEvent("2", 3000L, RoadEventType.BUMP, RoadEventSeverity.MILD, 12.98, 77.60, 42.0, 0.48f, note = "0.48g"),
        )
        val minorSpots = DearGormintBillingEngine.buildSpots(minorOnly, emptyList())
        val minorInv = DearGormintBillingEngine.computeInvoice(minorSpots, 5.0, "NH44", "Bengaluru", auth, 1_798_000_000_000L)
        assertEquals(0, minorInv.badStretchSurchargeRs)
        assertEquals(2 * DearGormintRates.MINOR_RS, minorInv.totalBillRs)

        // Mix matching viral ride style: 2 minor (20) + 4 major (200) + 2 severe (400) + surcharge (250) = Rs 870
        val events = listOf(
            RecordedMotionEvent("m1", 1000L, RoadEventType.BUMP, RoadEventSeverity.MILD, 12.97, 77.59, 40.0, 0.45f),
            RecordedMotionEvent("m2", 2000L, RoadEventType.BUMP, RoadEventSeverity.MILD, 12.97, 77.59, 40.0, 0.44f),
            RecordedMotionEvent("j1", 3000L, RoadEventType.BUMP, RoadEventSeverity.MODERATE, 12.97, 77.59, 40.0, 0.72f),
            RecordedMotionEvent("j2", 4000L, RoadEventType.BUMP, RoadEventSeverity.MODERATE, 12.97, 77.59, 40.0, 0.75f),
            RecordedMotionEvent("j3", 5000L, RoadEventType.BUMP, RoadEventSeverity.MODERATE, 12.97, 77.59, 40.0, 0.71f),
            RecordedMotionEvent("s1", 6000L, RoadEventType.BUMP, RoadEventSeverity.SEVERE, 12.98, 77.60, 45.0, 1.15f),
            // Rash event (non-bump) must NOT be billed as a pothole!
            RecordedMotionEvent("r1", 7000L, RoadEventType.HARSH_BRAKE, RoadEventSeverity.SEVERE, 12.98, 77.60, 45.0, 0.70f),
        )
        val marks = listOf(
            ManualPotholeMark("pm1", 8000L, 12.981, 77.601, "NH44", "Huge crater", null, JoltSeverity.MAJOR),
            ManualPotholeMark("pm2", 9000L, 12.982, 77.602, "NH44", "Manhole open", null, JoltSeverity.SEVERE),
        )
        val spots = DearGormintBillingEngine.buildSpots(events, marks)
        assertEquals(8, spots.size) // 6 bumps + 2 marks (harsh brake excluded!)
        val inv = DearGormintBillingEngine.computeInvoice(spots, 10.4, "NH44", "Bengaluru", auth, 1_798_000_000_000L)
        assertEquals(2, inv.minorCount)
        assertEquals(4, inv.majorCount)
        assertEquals(2, inv.severeCount)
        assertEquals(2, inv.manualMarkCount)
        assertEquals(250, inv.badStretchSurchargeRs)
        assertEquals(870, inv.totalBillRs)
        assertTrue(inv.reportId.startsWith("DG-"))

        val subject = DearGormintEmailComposer.buildSubject(inv)
        val body = DearGormintEmailComposer.buildBody(inv)
        assertTrue(subject.contains("Dear Respected Government"))
        assertTrue(subject.contains("Rs 870"))
        assertTrue(body.contains("Bad-stretch surcharge: Rs 250"))
        assertTrue(body.contains("Pankaj Tanwar"))
        assertTrue(body.contains("deargormint.com/map"))
        assertTrue(body.contains("https://www.google.com/maps/search/?api=1&query="))
        assertTrue(body.contains("DISCLAIMER"))

        val csv = DearGormintBillingEngine.formatJoltsCsv(inv, spots)
        assertTrue(csv.contains("google_maps_url"))
        assertTrue(csv.contains("Huge crater"))
    }
}
