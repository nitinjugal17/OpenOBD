package com.example.openobd

import com.example.openobd.domain.manual.ManualChunkItem
import com.example.openobd.domain.manual.ManualRetriever
import com.example.openobd.domain.manual.OfficialLookupLinks
import com.example.openobd.domain.manual.VehicleProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ManualPipelineTest {

    private val chunks = listOf(
        ManualChunkItem(
            id = 1L,
            documentId = 1L,
            documentTitle = "accord_test_manual",
            pageNumber = 1,
            text = "Wheel lug nut torque spec: 108 Nm (80 ft-lb). Tighten in star pattern.\nAC fuse #12 (20A) under-hood.\nNumber of bolts: 5.",
        ),
        ManualChunkItem(
            id = 2L,
            documentId = 1L,
            documentTitle = "accord_test_manual",
            pageNumber = 2,
            text = "DTC P0171 System Too Lean Bank 1. Check upstream O2 sensor resistance 4.5-6.5 ohm and intake boot.",
        ),
        ManualChunkItem(
            id = 3L,
            documentId = 1L,
            documentTitle = "accord_test_manual",
            pageNumber = 3,
            text = "Driver seat name plate and serial number label located on B-pillar.",
        ),
    )

    @Test
    fun retriever_matchesTwoCharAutomotiveTermsWithWordBoundaries() {
        val nmHits = ManualRetriever.retrieve("Nm", emptyList(), emptyList(), chunks)
        assertEquals(1, nmHits.size)
        assertEquals(1, nmHits.first().pageNumber)

        val o2Hits = ManualRetriever.retrieve("O2", emptyList(), emptyList(), chunks)
        assertEquals(1, o2Hits.size)
        assertEquals(2, o2Hits.first().pageNumber)

        val acHits = ManualRetriever.retrieve("AC", emptyList(), emptyList(), chunks)
        assertEquals(1, acHits.size)
        assertEquals(1, acHits.first().pageNumber)
    }

    @Test
    fun retriever_extractsDtcFromUserQueryWithoutUnrelatedDtcPollution() {
        val lugHits = ManualRetriever.retrieve("lug nut", ManualRetriever.extractDtcTokens("lug nut"), emptyList(), chunks)
        assertEquals(1, lugHits.size)
        assertEquals(1, lugHits.first().pageNumber)

        val dtcHits = ManualRetriever.retrieve("check p0171", ManualRetriever.extractDtcTokens("check p0171"), emptyList(), chunks)
        assertEquals(2, dtcHits.first().pageNumber)
        assertTrue(dtcHits.first().matchScore >= 18)
    }

    @Test
    fun lookupLinks_doesNotHardcodeP0171WhenNoDtcActive() {
        val profile = VehicleProfile(id = 1L, year = "2003", make = "Honda", model = "Accord", engine = "2.4L", vin = "1HGCM82633A004352")
        val noDtcLinks = OfficialLookupLinks.buildForVehicle(profile, null)
        assertFalse(noDtcLinks.any { it.url.contains("P0171") })
        assertTrue(noDtcLinks.first().url.contains("1HGCM82633A004352"))

        val withDtcLinks = OfficialLookupLinks.buildForVehicle(profile, "P0420")
        assertTrue(withDtcLinks.any { it.url.contains("P0420") })
    }
}
