package com.example.openobd

import com.example.openobd.domain.charm.CharmLinkEntry
import com.example.openobd.domain.charm.OperationCharmParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OperationCharmTest {

    @Test
    fun parseMakes_stripsBannerAndNonMakeLinks() {
        val html = """
            <html><body>
            <div class="theme-colors floaty-message lemon-message">
              <a href="https://lemon-manuals.la">Manuals through 2025 now available!</a>
            </div>
            <ul>
              <li><a href="/">Home</a></li>
              <li><a href="/about.html">About Operation CHARM</a></li>
              <li><a href="Honda/">Honda</a></li>
              <li><a href="Suzuki/">Suzuki</a></li>
              <li><a href="Dodge%20and%20Ram/">Dodge and Ram</a></li>
              <li><a href="Nissan-Datsun/">Nissan-Datsun</a></li>
              <li><a href="https://example.org/evil/">External</a></li>
              <li><a href="Honda/">Honda</a></li>
            </ul>
            </body></html>
        """.trimIndent()

        val makes = OperationCharmParser.parseMakes(html)
        assertEquals(
            listOf("Honda", "Suzuki", "Dodge and Ram", "Nissan-Datsun"),
            makes.map { it.title },
        )
        assertTrue(makes.all { OperationCharmParser.isSameOriginCharmUrl(it.absoluteUrl) })
    }

    @Test
    fun parseYearsAndPickBestYear_handlesExactAndClosest() {
        val html = """
            <ul>
              <li><a href="2003/">2003</a></li>
              <li><a href="2014/">2014</a></li>
              <li><a href="1998/">1998</a></li>
              <li><a href="2012/">2012</a></li>
              <li><a href="invalid/">Notes</a></li>
            </ul>
        """.trimIndent()

        val years = OperationCharmParser.parseYears(html, "https://charm.li/Honda/")
        assertEquals(listOf(2014, 2012, 2003, 1998), years)

        val exact = OperationCharmParser.pickBestYear(2003, years)
        assertEquals(2003 to true, exact)

        val closestNewer = OperationCharmParser.pickBestYear(2016, years)
        assertEquals(2014 to false, closestNewer)

        val noTarget = OperationCharmParser.pickBestYear(null, years)
        assertEquals(2014 to false, noTarget)

        assertNull(OperationCharmParser.pickBestYear(2016, emptyList()))
    }

    @Test
    fun pickBestMake_mapsAliasesCorrectly() {
        val makes = listOf(
            CharmLinkEntry("Honda", "https://charm.li/Honda/"),
            CharmLinkEntry("Suzuki", "https://charm.li/Suzuki/"),
            CharmLinkEntry("Dodge and Ram", "https://charm.li/Dodge%20and%20Ram/"),
            CharmLinkEntry("Nissan-Datsun", "https://charm.li/Nissan-Datsun/"),
            CharmLinkEntry("Mercedes Benz", "https://charm.li/Mercedes%20Benz/"),
            CharmLinkEntry("Volkswagen", "https://charm.li/Volkswagen/"),
            CharmLinkEntry("Chevrolet", "https://charm.li/Chevrolet/"),
            CharmLinkEntry("Land Rover", "https://charm.li/Land%20Rover/"),
        )

        assertEquals("Suzuki", OperationCharmParser.pickBestMake("Maruti Suzuki", makes)?.title)
        assertEquals("Dodge and Ram", OperationCharmParser.pickBestMake("Ram", makes)?.title)
        assertEquals("Nissan-Datsun", OperationCharmParser.pickBestMake("Nissan", makes)?.title)
        assertEquals("Mercedes Benz", OperationCharmParser.pickBestMake("Mercedes-Benz", makes)?.title)
        assertEquals("Volkswagen", OperationCharmParser.pickBestMake("VW", makes)?.title)
        assertEquals("Chevrolet", OperationCharmParser.pickBestMake("Chevy", makes)?.title)
        assertEquals("Land Rover", OperationCharmParser.pickBestMake("Range Rover", makes)?.title)
        assertNull(OperationCharmParser.pickBestMake("Tata", makes))
    }

    @Test
    fun rankTrims_prioritizesModelAndEngineTokens() {
        val trims = listOf(
            CharmLinkEntry("L4-1.7L", "https://charm.li/Honda/2003/Civic%20L4-1.7L/"),
            CharmLinkEntry("L4-2.4L", "https://charm.li/Honda/2003/Accord%20L4-2.4L/"),
            CharmLinkEntry("V6-3.0L", "https://charm.li/Honda/2003/Accord%20V6-3.0L/"),
        )
        val ranked = OperationCharmParser.rankTrims("Accord", "3.0L V6", trims)
        assertEquals("V6-3.0L", ranked.first().title)
    }

    @Test
    fun parseDirectoryLinks_decodesEntitiesAndBlocksOtherOrigins() {
        val html = """
            <a href="/Honda/2003/Accord%20V6-3.0L/Repair%20and%20Diagnosis/A%20L%20L%20%20Diagnostic%20Trouble%20Codes%20%28%20DTC%20%29/?tab=1&amp;ref=a">DTC &amp; Codes</a>
            <a href="javascript:alert(1)">Bad JS</a>
            <a href="mailto:test@example.com">Mail</a>
            <a href="https://evil.example/Honda/">Evil</a>
        """.trimIndent()
        val links = OperationCharmParser.parseDirectoryLinks(
            html,
            "https://charm.li/Honda/2003/Accord%20V6-3.0L/Repair%20and%20Diagnosis/",
        )
        assertEquals(1, links.size)
        assertEquals("DTC & Codes", links[0].title)
        assertTrue(links[0].absoluteUrl.contains("?tab=1&ref=a"))
        assertFalse(links[0].absoluteUrl.contains("&amp;"))
    }

    @Test
    fun parseDocumentDetail_stripsScriptsBannerAndDetectsDiagrams() {
        val html = """
            <html><head><style>.x{color:red}</style><script>console.log(1)</script></head>
            <body>
            <div class="floaty-message lemon-message"><a href="https://lemon-manuals.la">LEMON</a></div>
            <h1>P0301 Cylinder 1 Misfire</h1>
            <p>Check ignition coil &amp; spark plug torque (18 N&middot;m).</p>
            <img src="/images/coil.svg" alt="Coil schematic"/>
            <p>pro multis notice hidden</p>
            <a href="Testing/">Testing and Inspection</a>
            </body></html>
        """.trimIndent()

        val doc = OperationCharmParser.parseDocumentDetail(
            html = html,
            pageUrl = "https://charm.li/Honda/2003/Accord/DTC/P0301/",
            fallbackTitle = "P0301",
            vehicleLabel = "2003 Honda Accord",
            nowMs = 1234L,
        )
        assertEquals("P0301", doc.title)
        assertTrue(doc.hasDiagrams)
        assertEquals(1234L, doc.fetchedAtMs)
        assertTrue(doc.textContent.contains("P0301 Cylinder 1 Misfire"))
        assertTrue(doc.textContent.contains("18 N·m"))
        assertFalse(doc.textContent.contains("console.log"))
        assertFalse(doc.textContent.contains("color:red"))
        assertFalse(doc.textContent.contains("LEMON"))
        assertFalse(doc.textContent.contains("pro multis"))
        assertEquals(1, doc.subLinks.size)
        assertEquals("Testing and Inspection", doc.subLinks[0].title)
    }

    @Test
    fun filterRepairEntries_prioritizesKeyHubsAndMultiTokenSearch() {
        val entries = listOf(
            CharmLinkEntry("Accessories", "https://charm.li/a/"),
            CharmLinkEntry("Body Interior", "https://charm.li/b/"),
            CharmLinkEntry("Diagrams — Wiring", "https://charm.li/c/", "Electrical"),
            CharmLinkEntry("P0301 Misfire", "https://charm.li/d/", "Diagnostic Trouble Codes"),
            CharmLinkEntry("Alternator Specs", "https://charm.li/e/", "Starting and Charging"),
        )
        val top = OperationCharmParser.filterRepairEntries(entries, "", limit = 3)
        assertEquals(3, top.size)
        assertTrue(top.any { it.title.contains("Wiring") })
        assertTrue(top.any { it.title.contains("P0301") })

        val hit = OperationCharmParser.filterRepairEntries(entries, "alternator charging", limit = 10)
        assertEquals(1, hit.size)
        assertEquals("Alternator Specs", hit[0].title)
    }

    @Test
    fun sameOriginAndResolveUrl_enforceCharmOrigin() {
        assertTrue(OperationCharmParser.isSameOriginCharmUrl("https://charm.li"))
        assertTrue(OperationCharmParser.isSameOriginCharmUrl("https://charm.li/Honda/2014/"))
        assertFalse(OperationCharmParser.isSameOriginCharmUrl("http://charm.li/Honda/"))
        assertFalse(OperationCharmParser.isSameOriginCharmUrl("https://charm.li.evil.com/"))
        assertFalse(OperationCharmParser.isSameOriginCharmUrl("https://lemon-manuals.la/"))

        assertEquals(
            "https://charm.li/Honda/2014/",
            OperationCharmParser.resolveUrl("https://charm.li/Honda/", "2014/"),
        )
        assertEquals(
            "https://charm.li/Acura/",
            OperationCharmParser.resolveUrl("https://charm.li/Honda/", "/Acura/"),
        )
        assertNotNull(OperationCharmParser.resolveUrl("https://charm.li/", "//charm.li/Honda/"))
    }

    @Test
    fun parseTrims_stripsBreadcrumbsAndExpandsNestedModelLabels() {
        val html = """
            <div class='theme-colors header'>
              <div class=breadcrumbs><a class='breadcrumb-part' href='/'>Home</a> &gt;&gt; <a class='breadcrumb-part' href='/Honda/'>Honda</a> &gt;&gt; <a class='breadcrumb-part' href='/Honda/2013/'>2013</a></div>
            </div>
            <div class='main'><ul>
              <li>Accord Coupe<ul>
                <li><a href="/Honda/2013/Accord%20Coupe%20L4-2.4L%20%28K24W1%29/">L4-2.4L (K24W1)</a>
              </ul>
              <li><a href="/Honda/2013/CR-V%202WD%20L4-2.4L%20%28K24Z7%29/">CR-V 2WD L4-2.4L (K24Z7)</a>
            </ul></div>
            <div class="theme-colors footer"><i>pro multis</i> · <a href='/about.html'>About Operation CHARM</a></div>
        """.trimIndent()
        val trims = OperationCharmParser.parseTrims(html, "https://charm.li/Honda/2013/")
        assertEquals(
            listOf("Accord Coupe L4-2.4L (K24W1)", "CR-V 2WD L4-2.4L (K24Z7)"),
            trims.map { it.title },
        )
    }

    @Test
    fun parseDocumentDetail_ignoresFolderIconsForHasDiagrams() {
        val html = """
            <div class=breadcrumbs><a class='breadcrumb-part' href='/Honda/'>Honda</a></div>
            <div class='main'>
              <img class='folder-icon' src='/icons/technical-service-bulletins.svg'>
              <p>Section index text only</p>
            </div>
        """.trimIndent()
        val doc = OperationCharmParser.parseDocumentDetail(
            html = html,
            pageUrl = "https://charm.li/Honda/2013/Accord/Repair/",
            fallbackTitle = "Repair Index",
        )
        assertFalse(doc.hasDiagrams)
        assertFalse(doc.textContent.contains("Honda"))
    }
}
