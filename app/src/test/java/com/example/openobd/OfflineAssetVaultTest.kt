package com.example.openobd

import com.example.openobd.domain.charm.OperationCharmParser
import com.example.openobd.domain.stack.FederatedStackEngine
import com.example.openobd.domain.vault.OfflineAssetVaultHelper
import com.example.openobd.domain.vault.VaultAssetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAssetVaultTest {

    @Test
    fun detectKindAndExtensions_coverAllAssetTypes() {
        assertEquals(VaultAssetKind.DATASHEET_PDF, OfflineAssetVaultHelper.detectKind("application/pdf", "tja1042"))
        assertEquals(VaultAssetKind.DIAGRAM_IMAGE, OfflineAssetVaultHelper.detectKind("image/png", "/images/1234/"))
        assertEquals(VaultAssetKind.CAN_DBC, OfflineAssetVaultHelper.detectKind("application/octet-stream", "ibooster.dbc"))
        assertEquals(VaultAssetKind.DOCUMENT_TEXT, OfflineAssetVaultHelper.detectKind("text/plain", "msds.txt"))

        assertEquals("pdf", OfflineAssetVaultHelper.extensionFor("application/pdf", VaultAssetKind.DATASHEET_PDF))
        assertEquals("png", OfflineAssetVaultHelper.extensionFor("image/png", VaultAssetKind.DIAGRAM_IMAGE))
        assertEquals("jpg", OfflineAssetVaultHelper.extensionFor("image/jpeg", VaultAssetKind.DIAGRAM_IMAGE))
        assertEquals("dbc", OfflineAssetVaultHelper.extensionFor("application/octet-stream", VaultAssetKind.CAN_DBC, "x.dbc"))
    }

    @Test
    fun magicHeadersAndHtmlRejection_blockChallengePages() {
        val fakeHtml = "<!DOCTYPE html><html><head><title>Just a moment...</title></head></html>".toByteArray()
        assertTrue(OfflineAssetVaultHelper.looksLikeHtmlPage(fakeHtml, "text/html; charset=utf-8"))
        assertFalse(OfflineAssetVaultHelper.isValidPdfHeader(fakeHtml))
        assertFalse(OfflineAssetVaultHelper.isValidImageHeader(fakeHtml))

        val validPdf = "%PDF-1.7\n1 0 obj".toByteArray(Charsets.US_ASCII)
        assertTrue(OfflineAssetVaultHelper.isValidPdfHeader(validPdf))
        assertFalse(OfflineAssetVaultHelper.looksLikeHtmlPage(validPdf, "application/pdf"))

        val validPng = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        assertTrue(OfflineAssetVaultHelper.isValidImageHeader(validPng))
        val validJpg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 1, 2, 3, 4, 5, 6, 7)
        assertTrue(OfflineAssetVaultHelper.isValidImageHeader(validJpg))
    }

    @Test
    fun formatBytesAndCapabilityMatrix_reportHonestStatuses() {
        assertEquals("512 B", OfflineAssetVaultHelper.formatBytes(512))
        assertEquals("2.0 KB", OfflineAssetVaultHelper.formatBytes(2048))
        assertEquals("1.50 MB", OfflineAssetVaultHelper.formatBytes((1.5 * 1024 * 1024).toLong()))

        val sites = OfflineAssetVaultHelper.SOURCE_CAPABILITY_MATRIX
        assertTrue(sites.any { it.site.contains("LEMON") && it.site.contains("CHARM") && it.isDirectPull })
        assertTrue(sites.any { it.site.contains("PubChem") && it.isDirectPull })
        assertTrue(sites.any { it.site.contains("cardiagn.com") && !it.isDirectPull })
        assertTrue(sites.any { it.site.contains("AllDataSheet") && !it.isDirectPull })
    }

    @Test
    fun charmDiagramExtractor_capturesExtensionlessPngsAndSkipsIcons() {
        val html = """
            <div class='main'>
              <img class='folder-icon' src='/icons/tsb.svg'>
              <img src='/images/IMP02Q313/asian150/407625240/' alt='Wiring Diagram'>
              <img src='/images/IMP02Q313/asian150/407625240/' alt='Duplicate'>
              <img src='https://evil.example/track.png'>
              <img src='data:image/gif;base64,R0lGODlh'>
            </div>
        """.trimIndent()
        val urls = OperationCharmParser.extractDiagramImageUrls(html, "https://charm.li/Honda/2003/Accord/")
        assertEquals(listOf("https://charm.li/images/IMP02Q313/asian150/407625240/"), urls)
        val doc = OperationCharmParser.parseDocumentDetail(html, "https://charm.li/Honda/2003/Accord/", "Wiring")
        assertTrue(doc.hasDiagrams)
        assertEquals(1, doc.diagramImageUrls.size)
    }

    @Test
    fun pubChemImageUrl_isPopulatedFromCid() {
        val prop = """{"PropertyTable":{"Properties":[{"CID":174,"MolecularFormula":"C2H6O2","MolecularWeight":"62.07","Title":"Ethylene Glycol"}]}}"""
        val res = FederatedStackEngine.parsePubChemResponse("ethylene glycol", prop)
        assertEquals("https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/cid/174/PNG?image_size=400x400", res?.imageUrl)
    }

    @Test
    fun ssrfHostBlocker_rejectsLoopbackLinkLocalAndPrivateIps() {
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("localhost"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("127.0.0.1"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("169.254.169.254"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("10.0.0.1"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("172.16.5.4"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("192.168.1.10"))
        assertTrue(OfflineAssetVaultHelper.isBlockedDownloadHost("::1"))
        assertFalse(OfflineAssetVaultHelper.isBlockedDownloadHost("charm.li"))
        assertFalse(OfflineAssetVaultHelper.isBlockedDownloadHost("lemon-manuals.la"))
        assertFalse(OfflineAssetVaultHelper.isBlockedDownloadHost("pubchem.ncbi.nlm.nih.gov"))
    }
}
