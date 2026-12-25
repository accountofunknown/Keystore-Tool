package com.cardscan.app.data.export

import com.cardscan.app.domain.ScanTallyItem
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    CSV("CSV", "csv", "text/csv"),
    TSV("TSV", "tsv", "text/tab-separated-values"),
    JSON("JSON", "json", "application/json"),
    MARKDOWN("Markdown", "md", "text/markdown"),
    HTML("HTML", "html", "text/html"),
}

enum class ExportColumn(val label: String) {
    BARCODE_ID("Barcode_ID"),
    ITEM_NAME("Item_Name"),
    STATUS("Status"),
    SCAN_COUNT("Scan_Count"),
    DETAIL("Detail"),
    SHEET("Sheet"),
    LAST_SCANNED("Last_Scanned"),
}

object ScanLogExporter {

    private val json = Json { prettyPrint = true }

    fun export(
        items: List<ScanTallyItem>,
        format: ExportFormat,
        columns: List<ExportColumn>,
    ): String {
        val activeCols = columns.ifEmpty {
            listOf(
                ExportColumn.BARCODE_ID,
                ExportColumn.ITEM_NAME,
                ExportColumn.STATUS,
                ExportColumn.SCAN_COUNT,
            )
        }
        val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return when (format) {
            ExportFormat.CSV -> buildDelimited(items, activeCols, ',', dateFormatter)
            ExportFormat.TSV -> buildDelimited(items, activeCols, '\t', dateFormatter)
            ExportFormat.JSON -> buildJson(items, activeCols, dateFormatter)
            ExportFormat.MARKDOWN -> buildMarkdown(items, activeCols, dateFormatter)
            ExportFormat.HTML -> buildHtml(items, activeCols, dateFormatter)
        }
    }

    private fun extractCell(
        item: ScanTallyItem,
        col: ExportColumn,
        dateFormatter: SimpleDateFormat,
    ): String = when (col) {
        ExportColumn.BARCODE_ID -> item.scannedCode
        ExportColumn.ITEM_NAME -> item.itemTitle
        ExportColumn.STATUS -> if (item.matched) "Matched" else "Not in Sheet"
        ExportColumn.SCAN_COUNT -> item.scanCount.toString()
        ExportColumn.DETAIL -> item.primaryDetail
        ExportColumn.SHEET -> item.sheetName
        ExportColumn.LAST_SCANNED -> dateFormatter.format(Date(item.lastScannedAt))
    }

    /**
     * Neutralizes spreadsheet formula injection (=, +, -, @, tab, CR) and applies RFC-4180 quoting.
     */
    private fun escapeCsvCell(raw: String, delimiter: Char): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuoting = neutralized.contains(delimiter) ||
            neutralized.contains('"') ||
            neutralized.contains('\n') ||
            neutralized.contains('\r')
        return if (needsQuoting) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    private fun buildDelimited(
        items: List<ScanTallyItem>,
        cols: List<ExportColumn>,
        delimiter: Char,
        dateFormatter: SimpleDateFormat,
    ): String {
        val sb = StringBuilder()
        if (delimiter == ',') sb.append('\uFEFF') // UTF-8 BOM for Excel compatibility
        sb.appendLine(cols.joinToString(delimiter.toString()) { it.label })
        for (item in items) {
            sb.appendLine(
                cols.joinToString(delimiter.toString()) { col ->
                    escapeCsvCell(extractCell(item, col, dateFormatter), delimiter)
                }
            )
        }
        return sb.toString().trimEnd()
    }

    private fun buildJson(
        items: List<ScanTallyItem>,
        cols: List<ExportColumn>,
        dateFormatter: SimpleDateFormat,
    ): String {
        val rows = items.map { item ->
            cols.associate { col -> col.label to extractCell(item, col, dateFormatter) }
        }
        return json.encodeToString(rows)
    }

    private fun buildMarkdown(
        items: List<ScanTallyItem>,
        cols: List<ExportColumn>,
        dateFormatter: SimpleDateFormat,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("| " + cols.joinToString(" | ") { it.label } + " |")
        sb.appendLine("| " + cols.joinToString(" | ") { "---" } + " |")
        for (item in items) {
            sb.appendLine(
                "| " + cols.joinToString(" | ") { col ->
                    extractCell(item, col, dateFormatter).replace("|", "\\|").replace("\n", " ")
                } + " |"
            )
        }
        return sb.toString().trimEnd()
    }

    private fun buildHtml(
        items: List<ScanTallyItem>,
        cols: List<ExportColumn>,
        dateFormatter: SimpleDateFormat,
    ): String {
        fun esc(s: String) = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        val sb = StringBuilder()
        sb.appendLine("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>CardScan Export</title>")
        sb.appendLine("<style>body{font-family:sans-serif;padding:16px}table{border-collapse:collapse;width:100%}th,td{border:1px solid #ddd;padding:8px;text-align:left}th{background:#f6f3f1}</style></head><body>")
        sb.appendLine("<table><thead><tr>" + cols.joinToString("") { "<th>${esc(it.label)}</th>" } + "</tr></thead><tbody>")
        for (item in items) {
            sb.appendLine("<tr>" + cols.joinToString("") { "<td>${esc(extractCell(item, it, dateFormatter))}</td>" } + "</tr>")
        }
        sb.appendLine("</tbody></table></body></html>")
        return sb.toString()
    }
}
