package com.cardscan.app.data.parser

import com.cardscan.app.domain.BarcodeNormalizer
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.SAXParserFactory

/**
 * Pure-Kotlin, zero-external-dependency streaming OOXML (.xlsx) parser.
 * Hardened against XXE entity expansion and oversized zip-bomb entries.
 */
class XlsxParser {

    companion object {
        private const val MAX_ENTRY_BYTES = 25 * 1024 * 1024 // 25 MB per XML entry
        private const val MAX_TOTAL_BYTES = 60 * 1024 * 1024 // 60 MB total uncompressed XML
    }

    fun parse(fileName: String, inputStream: InputStream): ParsedWorkbook {
        val entries = mutableMapOf<String, ByteArray>()
        var totalBytesRead = 0L

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val normalizedName = entry.name.trimStart('/')
                    val isRelevant = normalizedName == "xl/workbook.xml" ||
                        normalizedName == "xl/_rels/workbook.xml.rels" ||
                        normalizedName == "xl/sharedStrings.xml" ||
                        (normalizedName.startsWith("xl/worksheets/") && normalizedName.endsWith(".xml"))

                    if (isRelevant) {
                        val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
                        totalBytesRead += bytes.size
                        if (totalBytesRead > MAX_TOTAL_BYTES) {
                            throw IllegalArgumentException("Spreadsheet exceeds maximum supported uncompressed size (60 MB).")
                        }
                        entries[normalizedName] = bytes
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            ?: emptyList()

        val relMap = entries["xl/_rels/workbook.xml.rels"]
            ?.let { parseRelationships(it) }
            ?: emptyMap()

        val sheetDescriptors = entries["xl/workbook.xml"]
            ?.let { parseWorkbookSheets(it, relMap) }
            ?: entries.keys
                .filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
                .sorted()
                .mapIndexed { idx, path -> SheetDescriptor("Sheet${idx + 1}", path) }

        val parsedSheets = mutableListOf<ParsedSheet>()
        for (descriptor in sheetDescriptors) {
            val sheetBytes = entries[descriptor.targetPath] ?: continue
            val rawRows = parseWorksheet(sheetBytes, sharedStrings)
            val nonEmptyRows = rawRows.filter { (_, cells) ->
                cells.values.any { it.isNotBlank() }
            }
            if (nonEmptyRows.isEmpty()) continue

            val headerRow = nonEmptyRows.first().second
            val maxCol = maxOf(
                headerRow.keys.maxOrNull() ?: 0,
                nonEmptyRows.maxOfOrNull { it.second.keys.maxOrNull() ?: 0 } ?: 0
            )
            val seenNames = mutableMapOf<String, Int>()
            val headers = (0..maxCol).map { colIndex ->
                val baseName = headerRow[colIndex]?.trim().orEmpty().ifEmpty { "Column_${colIndex + 1}" }
                val count = seenNames.getOrDefault(baseName, 0)
                seenNames[baseName] = count + 1
                if (count == 0) baseName else "${baseName}_${count + 1}"
            }

            val dataRows = nonEmptyRows.drop(1).map { (excelRowNum, cellMap) ->
                val values = LinkedHashMap<String, String>(headers.size)
                headers.forEachIndexed { colIndex, header ->
                    values[header] = cellMap[colIndex]?.let { BarcodeNormalizer.cleanCellValue(it) }.orEmpty()
                }
                ParsedRow(rowNumber = excelRowNum, values = values)
            }.filter { row -> row.values.values.any { it.isNotBlank() } }

            parsedSheets += ParsedSheet(
                name = descriptor.name,
                headers = headers,
                rows = dataRows,
                suggestedKeyColumns = ColumnDetector.detectKeyColumns(headers),
            )
        }

        return ParsedWorkbook(fileName = fileName, sheets = parsedSheets)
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
                throw IllegalArgumentException("Worksheet XML entry exceeds maximum safe size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private data class SheetDescriptor(val name: String, val targetPath: String)

    private fun createSecureSaxParser() = SAXParserFactory.newInstance().apply {
        isNamespaceAware = false
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    }.newSAXParser()

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                private var inSi = false
                private var inText = false
                private val current = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    when (qName.substringAfter(':')) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) inText = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inSi && inText) {
                        current.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String) {
                    when (qName.substringAfter(':')) {
                        "t" -> inText = false
                        "si" -> {
                            inSi = false
                            result.add(current.toString())
                        }
                    }
                }
            }
        )
        return result
    }

    private fun parseRelationships(bytes: ByteArray): Map<String, String> {
        val rels = mutableMapOf<String, String>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    if (qName.substringAfter(':') == "Relationship") {
                        val id = attributes.getValue("Id") ?: return
                        val target = attributes.getValue("Target") ?: return
                        val cleanTarget = when {
                            target.startsWith("/xl/") -> target.removePrefix("/")
                            target.startsWith("xl/") -> target
                            else -> "xl/${target.trimStart('/')}"
                        }
                        rels[id] = cleanTarget
                    }
                }
            }
        )
        return rels
    }

    private fun parseWorkbookSheets(bytes: ByteArray, relMap: Map<String, String>): List<SheetDescriptor> {
        val sheets = mutableListOf<SheetDescriptor>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    if (qName.substringAfter(':') == "sheet") {
                        val name = attributes.getValue("name") ?: return
                        val rId = attributes.getValue("r:id") ?: attributes.getValue("id") ?: return
                        val target = relMap[rId] ?: return
                        sheets.add(SheetDescriptor(name = name, targetPath = target))
                    }
                }
            }
        )
        return sheets
    }

    private fun parseWorksheet(bytes: ByteArray, sharedStrings: List<String>): List<Pair<Int, Map<Int, String>>> {
        val rows = mutableListOf<Pair<Int, Map<Int, String>>>()
        val parser = createSecureSaxParser()
        parser.parse(
            ByteArrayInputStream(bytes),
            object : DefaultHandler() {
                private var currentRowNum = 0
                private var currentRowCells = mutableMapOf<Int, String>()
                private var currentColIndex = -1
                private var currentCellType = ""
                private var inValue = false
                private var inInlineText = false
                private val valueBuffer = StringBuilder()

                override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                    when (qName.substringAfter(':')) {
                        "row" -> {
                            currentRowNum = attributes.getValue("r")?.toIntOrNull() ?: (rows.size + 1)
                            currentRowCells = mutableMapOf()
                            currentColIndex = -1
                        }
                        "c" -> {
                            val ref = attributes.getValue("r")
                            currentColIndex = if (ref != null) {
                                columnLettersToIndex(ref)
                            } else {
                                currentColIndex + 1
                            }
                            currentCellType = attributes.getValue("t") ?: ""
                            valueBuffer.clear()
                        }
                        "v" -> inValue = true
                        "t" -> if (currentCellType == "inlineStr") inInlineText = true
                    }
                }

                override fun characters(ch: CharArray, start: Int, length: Int) {
                    if (inValue || inInlineText) {
                        valueBuffer.append(ch, start, length)
                    }
                }

                override fun endElement(uri: String?, localName: String?, qName: String) {
                    when (qName.substringAfter(':')) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "c" -> {
                            if (currentColIndex >= 0) {
                                val raw = valueBuffer.toString()
                                val resolved = when (currentCellType) {
                                    "s" -> raw.trim().toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                                    "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                                    "e" -> "" // Skip Excel formula error tokens like #N/A
                                    else -> raw
                                }
                                if (resolved.isNotEmpty()) {
                                    currentRowCells[currentColIndex] = resolved
                                }
                            }
                        }
                        "row" -> {
                            rows.add(currentRowNum to currentRowCells)
                        }
                    }
                }
            }
        )
        return rows
    }

    internal fun columnLettersToIndex(cellRef: String): Int {
        var index = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                index = index * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                index = index * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (index - 1).coerceAtLeast(0)
    }
}
