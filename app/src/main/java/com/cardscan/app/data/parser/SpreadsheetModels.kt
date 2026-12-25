package com.cardscan.app.data.parser

data class ParsedSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<ParsedRow>,
    val suggestedKeyColumns: Set<String>,
)

data class ParsedRow(
    val rowNumber: Int,
    val values: Map<String, String>,
)

data class ParsedWorkbook(
    val fileName: String,
    val sheets: List<ParsedSheet>,
)

object ColumnDetector {
    private val keyHints = listOf(
        "barcode", "qr", "ean", "upc", "sku", "code", "gtin", "isbn", "asin", "pallet", "article", "serial"
    )

    fun detectKeyColumns(headers: List<String>): Set<String> {
        val detected = headers.filter { header ->
            val lower = header.lowercase()
            keyHints.any { hint -> lower.contains(hint) }
        }.toSet()
        return if (detected.isNotEmpty()) detected else headers.take(1).toSet()
    }
}
