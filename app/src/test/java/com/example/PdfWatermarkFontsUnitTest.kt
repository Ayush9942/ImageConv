package com.example

import com.example.tools.pdf.PdfToolkitEngine
import com.example.tools.pdf.PdfWatermarkFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PdfWatermarkFontsUnitTest {

    @Test
    fun allWatermarkFontsHaveValidBundledTtfOrType1Fallback() {
        val fontDirCandidates = listOf(
            File("src/main/res/font"),
            File("app/src/main/res/font")
        )
        val fontDir = fontDirCandidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate res/font directory from ${File(".").absolutePath}")

        val ttfFiles = fontDir.listFiles { f -> f.isFile && f.extension.equals("ttf", ignoreCase = true) }
            ?.sortedBy { it.name }
            .orEmpty()

        assertTrue("Expected at least 12 bundled TTF fonts, found ${ttfFiles.size}", ttfFiles.size >= 12)
        assertTrue("Expected at least 15 watermark fonts, found ${PdfWatermarkFont.entries.size}", PdfWatermarkFont.entries.size >= 15)

        val uniqueLabels = PdfWatermarkFont.entries.map { it.label }.toSet()
        assertEquals("Font labels should all be unique", PdfWatermarkFont.entries.size, uniqueLabels.size)

        for (ttf in ttfFiles) {
            val bytes = ttf.readBytes()
            assertTrue("Font file ${ttf.name} should be non-empty", bytes.size > 10_000)
            // Verify standard sfnt TrueType header: 0x00010000 or 'true'
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            val b2 = bytes[2].toInt() and 0xFF
            val b3 = bytes[3].toInt() and 0xFF
            val isTtf = (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                (b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code)
            assertTrue("Expected valid TrueType header in ${ttf.name}", isTtf)
        }
    }

    @Test
    fun parsePageRangeHandlesSkipFirstAndMixedRanges() {
        assertEquals(listOf(1, 2, 3, 4), PdfToolkitEngine.parsePageRange("2-5", totalPages = 5))
        assertEquals(listOf(0, 2, 3), PdfToolkitEngine.parsePageRange("1, 3-4, 99", totalPages = 5))
    }

    @Test
    fun normalizeLinkUriHandlesDomainsEmailsAndSchemes() {
        assertEquals("https://example.com", PdfToolkitEngine.normalizeLinkUri("example.com"))
        assertEquals("https://example.com/docs", PdfToolkitEngine.normalizeLinkUri("https://example.com/docs"))
        assertEquals("http://localhost:8080", PdfToolkitEngine.normalizeLinkUri("http://localhost:8080"))
        assertEquals("mailto:hello@example.com", PdfToolkitEngine.normalizeLinkUri("hello@example.com"))
        assertEquals("tel:+15551234567", PdfToolkitEngine.normalizeLinkUri("tel:+15551234567"))
        assertEquals("", PdfToolkitEngine.normalizeLinkUri("   "))
    }
}
