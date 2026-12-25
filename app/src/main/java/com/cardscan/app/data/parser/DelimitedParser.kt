package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * RFC-4180 compliant CSV and TSV parser with UTF-8 BOM handling and size guard.
 */
class DelimitedParser {

    companion object {
        private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB limit
    }

    fun parse(
        fileName: String,
        inputStream: InputStream,
        delimiter: Char = ',',
    ): ParsedWorkbook {
        val rawText = readBoundedBytes(inputStream, MAX_FILE_BYTES)
            .toString(StandardCharsets.UTF_8)
            .removePrefix("\uFEFF")

        val records = parseRecords(rawText, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }

        if (records.isEmpty()) {
            return ParsedWorkbook(fileName = fileName, sheets = emptyList())
        }

        val headerRow = records.first()
        val seen = mutableMapOf<String, Int>()
        val headers = headerRow.mapIndexed { idx, raw ->
            val base = raw.trim().ifEmpty { "Column_${idx + 1}" }
            val count = seen.getOrDefault(base, 0)
            seen[base] = count + 1
            if (count == 0) base else "${base}_${count + 1}"
        }

        val rows = records.drop(1).mapIndexedNotNull { idx, cells ->
            val values = LinkedHashMap<String, String>(headers.size)
            headers.forEachIndexed { colIndex, header ->
                val rawVal = cells.getOrNull(colIndex)
                values[header] = BarcodeNormalizer.cleanCellValue(rawVal)
            }
            if (values.values.any { it.isNotBlank() }) {
                ParsedRow(rowNumber = idx + 2, values = values)
            } else {
                null
            }
        }

        val sheetName = fileName.substringBeforeLast('.').ifBlank { "Sheet1" }
        val sheet = ParsedSheet(
            name = sheetName,
            headers = headers,
            rows = rows,
            suggestedKeyColumns = ColumnDetector.detectKeyColumns(headers),
        )
        return ParsedWorkbook(fileName = fileName, sheets = listOf(sheet))
    }

    private fun readBoundedBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("File exceeds maximum supported size (25 MB).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseRecords(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < n && text[i + 1] == '"') {
                        currentField.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                    }
                    '\r' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                        if (i + 1 < n && text[i + 1] == '\n') i++
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
