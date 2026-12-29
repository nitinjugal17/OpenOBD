package com.example.openobd

import com.example.openobd.domain.obscura.EmbeddedBrowserBridge
import com.example.openobd.domain.obscura.EmbeddedMcpDispatcher
import com.example.openobd.domain.obscura.EmbeddedMcpHttpProtocol
import com.example.openobd.domain.obscura.EmbeddedObscuraConfig
import com.example.openobd.domain.obscura.EmbeddedObscuraConfigCodec
import com.example.openobd.domain.obscura.ObscuraJsonRpc
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class EmbeddedObscuraServerTest {

    @Test
    fun configCodecAndTokenAuthEnforceHardSecurityBounds() {
        val raw = EmbeddedObscuraConfig(
            enabled = true,
            port = 80, // clamped below 1024
            bearerToken = "  ${EmbeddedMcpHttpProtocol.generateSecureTokenHex()}  ",
            maxConcurrentConnections = 999,
            navigationTimeoutSec = 1,
        )
        val decoded = EmbeddedObscuraConfigCodec.decode(EmbeddedObscuraConfigCodec.encode(raw))
        assertEquals(1024, decoded.port)
        assertEquals(32, decoded.maxConcurrentConnections)
        assertEquals(5, decoded.navigationTimeoutSec)
        assertEquals(64, decoded.bearerToken.length)

        val tok1 = EmbeddedMcpHttpProtocol.generateSecureTokenHex()
        val tok2 = EmbeddedMcpHttpProtocol.generateSecureTokenHex()
        assertNotEquals(tok1, tok2)
        assertTrue(EmbeddedMcpHttpProtocol.constantTimeBearerAuthorized("Bearer $tok1", tok1))
        assertFalse(EmbeddedMcpHttpProtocol.constantTimeBearerAuthorized("Bearer $tok2", tok1))
        assertFalse(EmbeddedMcpHttpProtocol.constantTimeBearerAuthorized(tok1, tok1))
        assertFalse(EmbeddedMcpHttpProtocol.constantTimeBearerAuthorized("Bearer short", "short"))
        assertTrue(EmbeddedMcpHttpProtocol.isOriginBlocked("https://evil.example.com"))
        assertFalse(EmbeddedMcpHttpProtocol.isOriginBlocked(null))
    }

    @Test
    fun httpParserHandlesPostJsonAndRejectsChunkedMissingLengthOrOversized() {
        val body = """{"jsonrpc":"2.0","id":1,"method":"ping"}"""
        val rawOk = "POST /mcp HTTP/1.1\r\nHost: 127.0.0.1:3000\r\nContent-Type: application/json\r\nContent-Length: ${body.length}\r\n\r\n$body"
        val parsedOk = EmbeddedMcpHttpProtocol.parseRequest(ByteArrayInputStream(rawOk.toByteArray(Charsets.UTF_8)))
        assertTrue(parsedOk is EmbeddedMcpHttpProtocol.ParseResult.Ok)
        val req = (parsedOk as EmbeddedMcpHttpProtocol.ParseResult.Ok).request
        assertEquals("POST", req.method)
        assertEquals("/mcp", req.path)
        assertEquals(body, req.body.toString(Charsets.UTF_8))

        val missingLen = "POST /mcp HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n{}"
        val resMissing = EmbeddedMcpHttpProtocol.parseRequest(ByteArrayInputStream(missingLen.toByteArray(Charsets.UTF_8)))
        assertEquals(411, (resMissing as EmbeddedMcpHttpProtocol.ParseResult.Error).statusCode)

        val chunked = "POST /mcp HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n"
        val resChunked = EmbeddedMcpHttpProtocol.parseRequest(ByteArrayInputStream(chunked.toByteArray(Charsets.UTF_8)))
        assertEquals(411, (resChunked as EmbeddedMcpHttpProtocol.ParseResult.Error).statusCode)

        val huge = "POST /mcp HTTP/1.1\r\nContent-Length: 99999999\r\n\r\n"
        val resHuge = EmbeddedMcpHttpProtocol.parseRequest(ByteArrayInputStream(huge.toByteArray(Charsets.UTF_8)))
        assertEquals(413, (resHuge as EmbeddedMcpHttpProtocol.ParseResult.Error).statusCode)
    }

    @Test
    fun dispatcherEnforcesSsrfEvalGateAndReturnsValidMcpPayloads() = runBlocking {
        var allowEval = false
        val fakeBridge = object : EmbeddedBrowserBridge {
            override suspend fun navigate(url: String, waitUntil: String, timeoutSec: Int) = Result.success("Loaded $url")
            override suspend fun snapshot(maxChars: Int) = Result.success("URL: https://example.com\nTitle: Demo")
            override suspend fun markdown(maxChars: Int) = Result.success("# Demo Heading")
            override suspend fun links(limit: Int) = Result.success("""{"url":"https://example.com/a.pdf","text":"Spec"}""")
            override suspend fun extract(maxChars: Int) = Result.success("Plain text")
            override suspend fun screenshotPngBase64() = Result.success("iVBORw0KGgo=")
            override suspend fun pdfBase64() = Result.success("JVBERi0xLjc=")
            override suspend fun evaluateJs(script: String) = Result.success("42")
            override suspend fun closePage() = Result.success("Closed")
        }
        val dispatcher = EmbeddedMcpDispatcher(
            bridge = fakeBridge,
            allowJsEvalProvider = { allowEval },
            navigationTimeoutProvider = { 15 },
        )

        val initResp = dispatcher.dispatchRawJson(ObscuraJsonRpc.buildInitializeBody(1))
        assertEquals(
            Triple("openobd-embedded-obscura-mcp", "1.0.0", "2024-11-05"),
            ObscuraJsonRpc.parseInitializeInfo(initResp),
        )

        val toolsOff = ObscuraJsonRpc.parseToolNames(dispatcher.dispatchRawJson(ObscuraJsonRpc.buildToolsListBody(2)))
        assertTrue(toolsOff.contains("browser_pdf") && toolsOff.contains("browser_screenshot"))
        assertFalse(toolsOff.contains("browser_evaluate"))

        // SSRF / file:// / cleartext blocked
        val ssrfResp = dispatcher.dispatchRawJson(
            """{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"browser_navigate","arguments":{"url":"http://127.0.0.1/admin"}}}"""
        )
        assertTrue(ObscuraJsonRpc.parseToolTextResult(ssrfResp).isFailure)

        val fileResp = dispatcher.dispatchRawJson(
            """{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"browser_navigate","arguments":{"url":"file:///etc/passwd"}}}"""
        )
        assertTrue(ObscuraJsonRpc.parseToolTextResult(fileResp).isFailure)

        // PDF & PNG base64 round-trip
        val pdfResp = dispatcher.dispatchRawJson("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"browser_pdf","arguments":{}}}""")
        assertEquals("JVBERi0xLjc=", ObscuraJsonRpc.parseToolPdfBase64(pdfResp).getOrNull())
        val imgResp = dispatcher.dispatchRawJson("""{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"browser_screenshot","arguments":{}}}""")
        assertEquals("iVBORw0KGgo=", ObscuraJsonRpc.parseToolImageBase64(imgResp).getOrNull())

        // JS eval blocked while off, allowed when toggled on
        val evalBlocked = dispatcher.dispatchRawJson(
            """{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"browser_evaluate","arguments":{"expression":"40+2"}}}"""
        )
        assertTrue(ObscuraJsonRpc.parseToolTextResult(evalBlocked).isFailure)

        allowEval = true
        val toolsOn = ObscuraJsonRpc.parseToolNames(dispatcher.dispatchRawJson(ObscuraJsonRpc.buildToolsListBody(8)))
        assertTrue(toolsOn.contains("browser_evaluate"))
        val evalOk = dispatcher.dispatchRawJson(
            """{"jsonrpc":"2.0","id":9,"method":"tools/call","params":{"name":"browser_evaluate","arguments":{"expression":"40+2"}}}"""
        )
        assertEquals("42", ObscuraJsonRpc.parseToolTextResult(evalOk).getOrNull())
    }
}
