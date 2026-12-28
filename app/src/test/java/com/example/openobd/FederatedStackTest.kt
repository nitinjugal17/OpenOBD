package com.example.openobd

import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.stack.StackLiveBusContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FederatedStackTest {

    @Test
    fun matchTwin_resolvesIndianModelsAndEngineCodes() {
        val swift = FederatedStackEngine.matchTwin("2019 Maruti Suzuki Swift K12M")
        assertNotNull(swift)
        assertEquals("Suzuki", swift?.globalTwinMake)
        assertEquals("Swift", swift?.globalTwinModel)

        val d13a = FederatedStackEngine.matchTwin("Diesel Hatchback", engineHint = "D13A")
        assertEquals("Suzuki", d13a?.globalTwinMake)

        val honda = FederatedStackEngine.matchTwin("2016 Honda Cars India City")
        assertEquals("Honda", honda?.globalTwinMake)
        assertEquals("Fit", honda?.globalTwinModel)

        val hyundai = FederatedStackEngine.matchTwin("Hyundai i20 Kappa 1.2")
        assertEquals("Hyundai", hyundai?.globalTwinMake)

        val tata = FederatedStackEngine.matchTwin("Tata Harrier Kryotec")
        assertEquals("Fiat", tata?.globalTwinMake)

        val mahindra = FederatedStackEngine.matchTwin("Mahindra XUV700 mHawk")
        assertEquals("SsangYong", mahindra?.globalTwinMake)

        assertNull(FederatedStackEngine.matchTwin("Unknown Spacecraft"))
    }

    @Test
    fun findRelatedIcs_linksDtcsAndSearchQueries() {
        val canIcs = FederatedStackEngine.findRelatedIcs(listOf("U0100"))
        assertTrue(canIcs.any { it.partNumber == "TJA1042" })
        assertTrue(canIcs.any { it.partNumber == "TJA1050" })

        val lambdaIcs = FederatedStackEngine.findRelatedIcs(listOf("P0135"))
        assertTrue(lambdaIcs.any { it.partNumber == "CJ125" || it.partNumber == "L9788" })

        val throttle = FederatedStackEngine.findRelatedIcs(emptyList(), query = "L9958")
        assertEquals(listOf("L9958"), throttle.map { it.partNumber })
    }

    @Test
    fun buildExternalLinks_andTrace_generateCompliantUrlsAndChains() {
        val trace = FederatedStackEngine.buildFederatedTrace(
            vehicleLabel = "2016 Honda Cars India City",
            vin = "MAKGM6520GN000001",
            liveBus = StackLiveBusContext(
                opendbcMatchedCount = 4,
                opendbcSampleNames = listOf("honda_civic_touring_2016_can_generated"),
                obdbRepoCount = 5,
                caruspexEcuCount = 12,
                obdSocketLocation = "Under dash left",
                isHondaPlatform = true,
                activeDtcs = listOf("U0100", "P0135"),
            ),
        )
        assertNotNull(trace.matchedTwin)
        assertTrue(trace.externalLinks.boodmoSearchUrl.startsWith("https://boodmo.com/search/"))
        assertTrue(trace.externalLinks.allDataSheetUrl.contains("alldatasheet.com"))
        assertTrue(trace.externalLinks.samacSysUrl.contains("componentsearchengine.com"))
        assertTrue(trace.externalLinks.matWebUrl.contains("matweb.com"))
        assertTrue(trace.externalLinks.charmTwinUrl.startsWith("https://charm.li/Honda/"))
        assertTrue(trace.externalLinks.cardiagnTwinUrl.contains("cardiagn.com/#gsc.tab=0&gsc.q="))
        assertEquals(2, trace.dtcToIcChains.size)
        assertTrue(trace.dtcToIcChains[0].contains("U0100"))
        assertTrue(trace.layer2BusSummary.contains("Honda HDS 29-bit"))
    }

    @Test
    fun parsePubChemResponse_extractsPropertiesAndSafety() {
        val propJson = """
            {"PropertyTable":{"Properties":[{
              "CID":174,
              "MolecularFormula":"C2H6O2",
              "MolecularWeight":"62.07",
              "IUPACName":"ethane-1,2-diol",
              "XLogP":-1.4,
              "Title":"Ethylene Glycol"
            }]}}
        """.trimIndent()
        val safetyJson = """
            {"Record":{"Section":[{"TOCHeading":"Safety and Hazards","Section":[
              {"TOCHeading":"GHS Classification","Information":[
                {"Name":"Signal","Value":{"StringWithMarkup":[{"String":"Warning"}]}},
                {"Name":"GHS Hazard Statements","Value":{"StringWithMarkup":[{"String":"H302: Harmful if swallowed"}]}}
              ]}
            ]}]}}
        """.trimIndent()

        val parsed = FederatedStackEngine.parsePubChemResponse("ethylene glycol", propJson, safetyJson, nowMs = 999L)
        assertNotNull(parsed)
        assertEquals(174L, parsed?.cid)
        assertEquals("C2H6O2", parsed?.molecularFormula)
        assertEquals("62.07", parsed?.molecularWeight)
        assertEquals("https://pubchem.ncbi.nlm.nih.gov/compound/174", parsed?.pubChemUrl)
        assertTrue(parsed?.safetySummary?.contains("H302") == true)
    }

    @Test
    fun parseNexarAndDigiKeyJson_extractDatasheetAndSpecs() {
        val nexar = """
            {"data":{"supSearchMpn":{"results":[{"part":{
              "mpn":"TJA1042T/3/1J",
              "shortDescription":"High-speed CAN transceiver",
              "manufacturer":{"name":"NXP"},
              "bestDatasheet":{"url":"https://www.nxp.com/docs/en/data-sheet/TJA1042.pdf"},
              "specs":[{"attribute":{"name":"Voltage - Supply"},"displayValue":"4.5V to 5.5V"}]
            }}]}}}
        """.trimIndent()
        val nq = FederatedStackEngine.parseNexarGraphQlJson(nexar)
        assertEquals(1, nq.size)
        assertEquals("TJA1042T/3/1J", nq[0].mpn)
        assertEquals("NXP", nq[0].manufacturer)
        assertTrue(nq[0].datasheetUrl.endsWith(".pdf"))

        val digikey = """
            {"Product":{
              "ManufacturerProductNumber":"L9958",
              "Manufacturer":{"Name":"STMicroelectronics"},
              "Description":{"ProductDescription":"IC MTR DRV BIPOLAR 20POWERSO"},
              "DatasheetUrl":"https://www.st.com/resource/en/datasheet/l9958.pdf",
              "ProductStatus":{"Status":"Active"},
              "Classifications":{"RohsStatus":"ROHS3 Compliant"},
              "Parameters":[{"ParameterText":"Current - Output","ValueText":"8.6A"}]
            }}
        """.trimIndent()
        val dq = FederatedStackEngine.parseDigiKeyV4Json(digikey)
        assertEquals(1, dq.size)
        assertEquals("L9958", dq[0].mpn)
        assertEquals("Active", dq[0].lifecycleStatus)
        assertEquals("ROHS3 Compliant", dq[0].rohsStatus)
    }

    @Test
    fun schemaDdlAndGraphJsonExports_containAllLayers() {
        val ddl = FederatedStackEngine.exportSqliteSchemaDdl()
        for (tbl in listOf("vehicle_twins", "manual_sources", "bus_signal_maps", "oem_parts", "ic_components", "part_ic_links", "material_specs", "dtc_graph_edges")) {
            assertTrue("Missing table $tbl", ddl.contains("CREATE TABLE IF NOT EXISTS $tbl"))
        }
        val trace = FederatedStackEngine.buildFederatedTrace("2019 Maruti Swift", "MA3EJKD1S00123456")
        val json = FederatedStackEngine.exportGraphJson(trace)
        assertTrue(json.contains("\"globalTwinMake\": \"Suzuki\""))
        assertTrue(json.contains("\"boodmoSearch\""))
        assertTrue(json.contains("\"allDataSheet\""))
    }
}
