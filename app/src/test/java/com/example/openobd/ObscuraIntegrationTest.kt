package com.example.openobd

import com.example.openobd.domain.obscura.ObscuraConfig
import com.example.openobd.domain.obscura.ObscuraConfigCodec
import com.example.openobd.domain.obscura.ObscuraGateDetector
import com.example.openobd.domain.obscura.ObscuraGateStatus
import com.example.openobd.domain.obscura.ObscuraJsonRpc
import com.example.openobd.domain.obscura.ObscuraResourceExtractor
import com.example.openobd.domain.obscura.ObscuraSetupSnippets
import com.example.openobd.domain.obscura.ObscuraTargetPlanner
import com.example.openobd.domain.obscura.ObscuraUrlPolicy
import com.example.openobd.domain.vault.VaultAssetKind
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ObscuraIntegrationTest {

    @Test
    fun urlPolicyAllowsHttpsAndLoopbackButBlocksLanHttpAndSsrfTargets() {
        assertEquals("http://127.0.0.1:3000/mcp", ObscuraUrlPolicy.normalizeMcpEndpoint("http://127.0.0.1:3000"))
        assertTrue(ObscuraUrlPolicy.validateServerUrl("http://127.0.0.1:3000").isSuccess)
        assertTrue(ObscuraUrlPolicy.validateServerUrl("http://localhost:3000/mcp").isSuccess)
        assertTrue(ObscuraUrlPolicy.validateServerUrl("http://10.0.2.2:3000/mcp").isSuccess)
        assertTrue(ObscuraUrlPolicy.validateServerUrl("https://obscura.example.com/mcp").isSuccess)
        assertTrue(ObscuraUrlPolicy.validateServerUrl("http://192.168.1.25:3000/mcp").isFailure)
        assertTrue(ObscuraUrlPolicy.validateServerUrl("http://example.com/mcp").isFailure)
        assertTrue(ObscuraUrlPolicy.validateTargetUrl("https://lemon-manuals.la/Honda/2016/").isSuccess)
        assertTrue(ObscuraUrlPolicy.validateTargetUrl("http://lemon-manuals.la/").isFailure)
        assertTrue(ObscuraUrlPolicy.validateTargetUrl("https://127.0.0.1/secret.pdf").isFailure)
        assertTrue(ObscuraUrlPolicy.validateTargetUrl("https://169.254.169.254/latest/meta-data").isFailure)
    }

    @Test
    fun configCodecRoundTripsAndClampsBounds() {
        val raw = ObscuraConfig(
            serverUrl = "https://mcp.example.com",
            bearerToken = "  tok123  ",
            capturePdf = true,
            captureScreenshot = true,
            maxAutoAssetsPerSite = 99,
            timeoutSeconds = 5,
        )
        val decoded = ObscuraConfigCodec.decode(ObscuraConfigCodec.encode(raw))
        assertEquals("https://mcp.example.com/mcp", decoded.serverUrl)
        assertEquals("tok123", decoded.bearerToken)
        assertEquals(10, decoded.maxAutoAssetsPerSite)
        assertEquals(10, decoded.timeoutSeconds)
        assertTrue(decoded.captureScreenshot)
    }

    @Test
    fun jsonRpcParsesInitializeToolsTextSsePdfImageLinksAndSearch() {
        val initSse = """
            event: message
            data: {"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2024-11-05","serverInfo":{"name":"obscura-mcp","version":"0.3.0"}}}
        """.trimIndent()
        val info = ObscuraJsonRpc.parseInitializeInfo(initSse)
        assertEquals(Triple("obscura-mcp", "0.3.0", "2024-11-05"), info)

        val toolsJson = """{"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"browser_navigate"},{"name":"browser_pdf"},{"name":"browser_screenshot"},{"name":"web_search"}]}}"""
        val tools = ObscuraJsonRpc.parseToolNames(toolsJson)
        assertTrue(tools.contains("browser_pdf") && tools.contains("web_search"))

        val errJson = """{"jsonrpc":"2.0","id":3,"result":{"isError":true,"content":[{"type":"text","text":"Blocked by SSRF guard"}]}}"""
        assertTrue(ObscuraJsonRpc.parseToolTextResult(errJson).isFailure)

        val pngJson = """{"jsonrpc":"2.0","id":4,"result":{"content":[{"type":"image","mimeType":"image/png","data":"iVBORw0KGgo="}]}}"""
        assertEquals("iVBORw0KGgo=", ObscuraJsonRpc.parseToolImageBase64(pngJson).getOrNull())

        val pdfJson = """{"jsonrpc":"2.0","id":5,"result":{"content":[{"type":"resource","resource":{"mimeType":"application/pdf","blob":"JVBERi0xLjc="}}]}}"""
        assertEquals("JVBERi0xLjc=", ObscuraJsonRpc.parseToolPdfBase64(pdfJson).getOrNull())

        val linksRaw = """
            {"url":"https://lemon-manuals.la/Honda/wiring.png","text":"Wiring Diagram"}
            https://example.com/tja1050.pdf	TJA1050 Datasheet
            http://insecure.example.com/skip.pdf	Skip
        """.trimIndent()
        val parsedLinks = ObscuraJsonRpc.parseLinksOutput(linksRaw)
        assertEquals(2, parsedLinks.size)

        val searchRaw = """{"title":"Honda Wiring","url":"https://lemon-manuals.la/Honda/2016/","snippet":"Factory schematics"}"""
        val hits = ObscuraJsonRpc.parseWebSearchNdjson(searchRaw)
        assertEquals(1, hits.size)
        assertEquals("Honda Wiring", hits[0].title)

        val call = ObscuraJsonRpc.buildToolCallBody(7, "browser_navigate", buildJsonObject { put("url", "https://example.com") })
        assertTrue(call.contains("browser_navigate") && call.contains("https://example.com"))
    }

    @Test
    fun gateDetectorStopsOnForbiddenCaptchaRateLimitAndLoginPages() {
        assertEquals(ObscuraGateStatus.BLOCKED_403, ObscuraGateDetector.detect(403, "", ""))
        assertEquals(ObscuraGateStatus.LOGIN_REQUIRED, ObscuraGateDetector.detect(401, "", ""))
        assertEquals(ObscuraGateStatus.BLOCKED_CAPTCHA, ObscuraGateDetector.detect(429, "", ""))
        assertEquals(
            ObscuraGateStatus.BLOCKED_CAPTCHA,
            ObscuraGateDetector.detect(200, "Just a moment...", "<script src='https://challenges.cloudflare.com/turnstile/v0/api.js'></script>"),
        )
        assertEquals(
            ObscuraGateStatus.BLOCKED_CAPTCHA,
            ObscuraGateDetector.detect(200, "Check", "<div class='g-recaptcha'></div>"),
        )
        assertEquals(
            ObscuraGateStatus.LOGIN_REQUIRED,
            ObscuraGateDetector.detect(200, "Sign In", "<form><input type=\"password\" name=\"pw\"></form>"),
        )
        assertEquals(
            ObscuraGateStatus.OPEN,
            ObscuraGateDetector.detect(200, "2016 Honda Accord Repair Manual", "<p>Wiring diagrams and torque specs</p>"),
        )
    }

    @Test
    fun targetPlannerAndExtractorRankAssetsAndNeverEmitStealthFlags() {
        val targets = ObscuraTargetPlanner.buildTargets(
            vehicleLabel = "2016 Honda City",
            make = "Honda",
            year = 2016,
            model = "City",
            dtcCode = "P0171",
            partOrIcQuery = "TJA1050",
            materialQuery = "ethylene glycol",
            customUrl = "https://example.com/manual.pdf",
        )
        assertEquals("custom_url", targets.first().id)
        assertTrue(targets.any { it.id == "lemon_manuals" && it.url.contains("/Honda/2016/") })
        assertTrue(targets.any { it.id == "boodmo_oem" && it.prefersRenderedBrowser })
        assertTrue(targets.any { it.id == "alldatasheet" && it.url.contains("TJA1050") })

        val html = """
            <html><head><title>Honda Wiring Index</title></head><body>
              <a href="/icons/folder.png">Icon</a>
              <a href="/docs/P0171_pinout.pdf">P0171 ECU Pinout PDF</a>
              <a href="/img/engine_wiring.png">Engine Wiring</a>
              <a href="https://127.0.0.1/local.pdf">SSRF</a>
              <img src="/img/logo/brand.png">
            </body></html>
        """.trimIndent()
        val assets = ObscuraResourceExtractor.fromHtml("https://lemon-manuals.la/Honda/2016/", html, "LEMON", listOf("P0171", "Honda"))
        assertEquals(2, assets.size)
        assertEquals(VaultAssetKind.DATASHEET_PDF, assets.first().kind)
        assertTrue(assets.first().url.endsWith("/docs/P0171_pinout.pdf"))
        assertEquals("Honda Wiring Index", ObscuraResourceExtractor.extractTitle(html))

        val allSnippets = listOf(
            ObscuraSetupSnippets.DOCKER_CMD,
            ObscuraSetupSnippets.WINDOWS_CMD,
            ObscuraSetupSnippets.LINUX_MAC_CMD,
            ObscuraSetupSnippets.ADB_REVERSE_CMD,
            ObscuraSetupSnippets.CADDY_HTTPS_SNIPPET,
        ).joinToString("\n")
        assertFalse(allSnippets.contains("--stealth"))
    }
}
