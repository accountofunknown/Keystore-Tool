package com.cardscan.app

import com.cardscan.app.domain.BarcodeNormalizer
import org.junit.Assert.assertEquals
import org.junit.Test

class BarcodeNormalizerTest {

    @Test
    fun cleansTrailingDotZeroFromExcelNumbers() {
        assertEquals("8901425004812", BarcodeNormalizer.cleanCellValue("8901425004812.0"))
        assertEquals("12345", BarcodeNormalizer.cleanCellValue(" 12345.00 "))
    }

    @Test
    fun expandsScientificNotationBarcodes() {
        assertEquals("8901425004812", BarcodeNormalizer.cleanCellValue("8.901425004812E12"))
    }

    @Test
    fun generatesLeadingZeroFallbackCandidates() {
        val candidates = BarcodeNormalizer.lookupCandidates("001234567890")
        assertEquals(listOf("001234567890", "1234567890"), candidates)
    }
}
