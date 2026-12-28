package com.example.openobd

import com.example.openobd.domain.vpic.NhtsaVpicParser
import com.example.openobd.domain.vpic.RepairGuideParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpicAndRepairGuidesTest {

    @Test
    fun nhtsaDecodeVinAndWmi_parseLiveShapesAccurately() {
        val sampleVinJson = """
            {
              "Count": 1,
              "Results": [{
                "VIN": "1HGCM82633A004352",
                "ErrorCode": "0",
                "ErrorText": "0 - VIN decoded clean.",
                "Make": "HONDA",
                "Model": "Accord",
                "ModelYear": "2003",
                "Trim": "EX-V6",
                "BodyClass": "Coupe",
                "Doors": "2",
                "BedType": "Not Applicable",
                "EngineModel": "J30A4",
                "EngineCylinders": "6",
                "DisplacementL": "2.998832712",
                "EngineHP": "240",
                "FuelTypePrimary": "Gasoline",
                "TransmissionSpeeds": "5",
                "TransmissionStyle": "Automatic",
                "Manufacturer": "AMERICAN HONDA MOTOR CO., INC.",
                "PlantCity": "MARYSVILLE",
                "PlantState": "OHIO",
                "PlantCountry": "UNITED STATES (USA)",
                "AirBagLocFront": "1st Row (Driver and Passenger)"
              }]
            }
        """.trimIndent()

        val parsed = NhtsaVpicParser.parseDecodeVinValuesExtended(sampleVinJson, "1HGCM82633A004352").getOrThrow()
        assertTrue(parsed.isCheckDigitClean)
        assertFalse(parsed.isLikelyNonUsMarketVin)
        assertEquals("2003 HONDA Accord EX-V6", parsed.displayTitle)
        assertEquals("3.0L · 6-cyl · J30A4 · 240 HP · Gasoline", parsed.engineSummary)
        assertEquals("5-speed Automatic", parsed.transmissionSummary)
        assertEquals("MARYSVILLE, OHIO, UNITED STATES (USA)", parsed.plantSummary)
        assertTrue(NhtsaVpicParser.isValidVinFormat("1HGCM82633A004352"))
        assertFalse(NhtsaVpicParser.isValidVinFormat("1HGCM82633A00435I")) // invalid I
        assertTrue(NhtsaVpicParser.isLikelyIndianOrNonUsVin("MA3EHKD1S00123456"))

        val wmiJson = """
            {"Count":1,"Results":[{"CommonName":"Honda","Make":"HONDA","ManufacturerName":"AMERICAN HONDA MOTOR CO., INC.","VehicleType":"Passenger Car"}]}
        """.trimIndent()
        val wmis = NhtsaVpicParser.parseDecodeWmi(wmiJson, "1HG").getOrThrow()
        assertEquals(1, wmis.size)
        assertEquals("HONDA", wmis.first().make)

        val modelsJson = """
            {"Count":2,"Results":[{"Make_ID":474,"Make_Name":"HONDA","Model_ID":1861,"Model_Name":"Accord"},{"Make_ID":474,"Make_Name":"HONDA","Model_ID":1861,"Model_Name":"Accord"},{"Make_ID":474,"Make_Name":"HONDA","Model_ID":1863,"Model_Name":"Civic"}]}
        """.trimIndent()
        val models = NhtsaVpicParser.parseModelsForMakeYear(modelsJson).getOrThrow()
        assertEquals(2, models.size)
        assertEquals("Accord", models[0].modelName)
        assertEquals("Civic", models[1].modelName)
    }

    @Test
    fun repairGuideParser_handlesSuggestFullGuideAndSanitizesUrls() {
        val suggestJson = """
            {"query":"honda accord","results":[
              {"dataType":"guide","guideid":209220,"title":"2013-2017 Honda Accord Car Battery Replacement","summary":"Replacing battery...","category":"2013-2017 Honda Accord","difficulty":"Moderate","time_required_max":1800,"url":"https://www.ifixit.com/Guide/x/209220","type":"replacement"},
              {"dataType":"device","title":"Ignored wiki"}
            ]}
        """.trimIndent()
        val list = RepairGuideParser.parseSuggestResults(suggestJson).getOrThrow()
        assertEquals(1, list.size)
        assertEquals(209220L, list[0].guideId)
        assertEquals("30 min", list[0].timeRequired)

        val detailJson = """
            {
              "guideid": 10882,
              "title": "2003-2007 Honda Accord Cabin Air Filter Replacement",
              "difficulty": "Easy",
              "time_required": "15 minutes",
              "introduction_raw": "Simple DIY",
              "conclusion_raw": "Done!",
              "tools": [{"text": "Flashlight"}],
              "parts": [{"text": "Cabin filter"}],
              "steps": [{
                "orderby": 1,
                "title": "Open glove box",
                "lines": [{"text_raw": "Empty the glove box."}, {"text_rendered": "<p>Press side <b>tabs</b></p>"}],
                "media": {"data": [{"medium": "https://guide-images.cdn.ifixit.com/igi/abc.medium"}]}
              }]
            }
        """.trimIndent()
        val detail = RepairGuideParser.parseGuideDetail(detailJson).getOrThrow()
        assertEquals(1, detail.steps.size)
        assertEquals(2, detail.steps[0].lines.size)
        assertEquals("Press side tabs", detail.steps[0].lines[1])
        assertEquals(listOf("Flashlight"), detail.tools)
        assertEquals(listOf("Cabin filter"), detail.parts)

        // Reject cleartext http:// URLs (usesCleartextTraffic="false")
        assertEquals(RepairGuideParser.DEFAULT_IFIXIT_BASE_URL, RepairGuideParser.sanitizeBaseUrl("http://insecure.example/api"))
        assertEquals("https://fixit.example/api/2.0", RepairGuideParser.sanitizeBaseUrl("https://fixit.example/api/2.0/"))
        assertEquals("2003 Honda Accord oil change", RepairGuideParser.buildQuickRepairQueries("2003 Honda Accord").first())
        assertEquals("Oil Change", RepairGuideParser.formatTopicLabel("2003 Honda Accord oil change"))
        assertEquals("Brake Pads", RepairGuideParser.formatTopicLabel("2003 Honda Accord brake pads"))
        assertEquals("Serpentine Belt", RepairGuideParser.formatTopicLabel("2003 Honda Accord serpentine belt"))

        // Compliant browser-only cardiagn.com search links (normalizes subsidiary noise)
        val links = com.example.openobd.domain.vpic.ExternalManualSearchBuilder.buildQuickLinks("2016 Honda Cars India", "P0420")
        assertEquals(4, links.size)
        assertEquals("2016 Honda service repair manual", links[0].query)
        assertTrue(links[0].cardiagnUrl.startsWith("https://cardiagn.com/#gsc.tab=0&gsc.q=2016%20Honda"))
        assertTrue(links[1].cardiagnUrl.contains("wiring%20diagram"))
        assertTrue(links[2].cardiagnUrl.contains("ECM%20pinout"))
        assertTrue(links[3].cardiagnUrl.contains("P0420"))
        assertTrue(links[0].googleSiteFallbackUrl.startsWith("https://www.google.com/search?q=site%3Acardiagn.com"))
    }
}
