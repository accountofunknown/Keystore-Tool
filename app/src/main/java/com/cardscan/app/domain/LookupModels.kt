package com.cardscan.app.domain

data class WorkbookSummary(
    val id: Long,
    val fileName: String,
    val importedAt: Long,
    val totalRows: Int,
    val sheetNames: List<String>,
    val activeSheets: Set<String>,
    val isSelected: Boolean,
)

data class WorksheetInfo(
    val workbookId: Long,
    val sheetName: String,
    val columns: List<String>,
    val keyColumns: Set<String>,
    val rowCount: Int,
    val sampleRow: Map<String, String>,
)

data class MatchedRow(
    val rowId: Long,
    val workbookId: Long,
    val sheetName: String,
    val rowNumber: Int,
    val values: Map<String, String>,
)

sealed interface ScanLookupResult {
    data object Idle : ScanLookupResult
    data class Matched(
        val scannedCode: String,
        val primaryMatch: MatchedRow,
        val allMatches: List<MatchedRow>,
        val scannedAt: Long,
    ) : ScanLookupResult

    data class NotFound(
        val scannedCode: String,
        val searchedSheets: List<String>,
        val scannedAt: Long,
    ) : ScanLookupResult
}

data class ScanLogRecord(
    val id: Long,
    val scannedCode: String,
    val matched: Boolean,
    val sheetName: String?,
    val rowNumber: Int?,
    val itemTitle: String?,
    val primaryDetail: String?,
    val statusValue: String?,
    val scannedAt: Long,
)

data class ScanTallyItem(
    val scannedCode: String,
    val matched: Boolean,
    val scanCount: Int,
    val itemTitle: String,
    val primaryDetail: String,
    val statusValue: String,
    val sheetName: String,
    val lastScannedAt: Long,
)
