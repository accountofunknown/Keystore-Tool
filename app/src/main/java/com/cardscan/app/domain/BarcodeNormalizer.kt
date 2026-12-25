package com.cardscan.app.domain

import java.math.BigDecimal

/**
 * Normalizes barcode and QR code values coming from Excel cells, CSV files,
 * camera scans, or Bluetooth/USB handheld scanners.
 */
object BarcodeNormalizer {

    private val scientificNotationRegex = Regex("^[+-]?\\d+(\\.\\d+)?[eE][+-]?\\d+$")
    private val trailingZeroDecimalRegex = Regex("^(\\d+)\\.0+$")

    /**
     * Cleans raw cell values from spreadsheets:
     * - Trims leading/trailing whitespace
     * - Expands Excel scientific notation (e.g. 8.901425004812E11 -> 8901425004812)
     * - Strips redundant ".0" suffix on integer-like numeric cells
     */
    fun cleanCellValue(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        if (scientificNotationRegex.matches(trimmed)) {
            return runCatching {
                BigDecimal(trimmed).stripTrailingZeros().toPlainString()
            }.getOrDefault(trimmed)
        }
        val decimalMatch = trailingZeroDecimalRegex.matchEntire(trimmed)
        if (decimalMatch != null) {
            return decimalMatch.groupValues[1]
        }
        return trimmed
    }

    /**
     * Produces the canonical lookup key (uppercase, trimmed, cleaned).
     */
    fun canonicalKey(raw: String?): String = cleanCellValue(raw).uppercase()

    /**
     * Produces candidate lookup keys for matching barcodes where leading zeros
     * may have been dropped by Excel (e.g., UPC-A / EAN-13).
     */
    fun lookupCandidates(raw: String?): List<String> {
        val primary = canonicalKey(raw)
        if (primary.isEmpty()) return emptyList()
        val stripped = primary.trimStart('0')
        return if (stripped.isNotEmpty() && stripped != primary && stripped.all { it.isDigit() }) {
            listOf(primary, stripped)
        } else {
            listOf(primary)
        }
    }
}
