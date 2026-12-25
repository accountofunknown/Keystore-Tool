package com.cardscan.app.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.cardscan.app.data.db.BarcodeIndexEntity
import com.cardscan.app.data.db.CardScanDatabase
import com.cardscan.app.data.db.CardTemplateEntity
import com.cardscan.app.data.db.ScanLogEntity
import com.cardscan.app.data.db.SheetRowEntity
import com.cardscan.app.data.db.WorkbookEntity
import com.cardscan.app.data.db.WorksheetEntity
import com.cardscan.app.data.parser.SpreadsheetImporter
import com.cardscan.app.domain.BarcodeNormalizer
import com.cardscan.app.domain.CardDensity
import com.cardscan.app.domain.CardTemplate
import com.cardscan.app.domain.DefaultTemplateBuilder
import com.cardscan.app.domain.MatchedRow
import com.cardscan.app.domain.ScanLogRecord
import com.cardscan.app.domain.ScanLookupResult
import com.cardscan.app.domain.SlotRole
import com.cardscan.app.domain.WorkbookSummary
import com.cardscan.app.domain.WorksheetInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class CardScanRepository(
    private val db: CardScanDatabase,
    private val importer: SpreadsheetImporter = SpreadsheetImporter(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun observeWorkbooks(): Flow<List<WorkbookSummary>> = combine(
        db.workbookDao().observeWorkbooks(),
        db.worksheetDao().observeAllWorksheets(),
    ) { workbooks, worksheets ->
        val byWorkbook = worksheets.groupBy { it.workbookId }
        workbooks.map { wb ->
            val sheets = byWorkbook[wb.id].orEmpty()
            WorkbookSummary(
                id = wb.id,
                fileName = wb.fileName,
                importedAt = wb.importedAt,
                totalRows = wb.totalRows,
                sheetNames = sheets.map { it.sheetName },
                activeSheets = sheets.filter { it.isActive }.map { it.sheetName }.toSet(),
                isSelected = wb.isSelected,
            )
        }
    }

    fun observeWorksheets(workbookId: Long): Flow<List<WorksheetInfo>> =
        db.worksheetDao().observeWorksheets(workbookId).map { list ->
            list.map { entity ->
                WorksheetInfo(
                    workbookId = entity.workbookId,
                    sheetName = entity.sheetName,
                    columns = decodeList(entity.headersJson),
                    keyColumns = decodeList(entity.keyColumnsJson).toSet(),
                    rowCount = entity.rowCount,
                    sampleRow = decodeMap(entity.sampleRowJson),
                )
            }
        }

    fun observeTemplates(workbookId: Long): Flow<List<Pair<CardTemplate, Boolean>>> =
        db.cardTemplateDao().observeTemplates(workbookId).map { entities ->
            entities.mapNotNull { entity ->
                runCatching {
                    json.decodeFromString<CardTemplate>(entity.configJson) to entity.isSelected
                }.getOrNull()
            }
        }

    fun observeScanLogs(): Flow<List<ScanLogRecord>> =
        db.scanLogDao().observeLogs().map { entities ->
            entities.map { entity ->
                ScanLogRecord(
                    id = entity.id,
                    scannedCode = entity.scannedCode,
                    matched = entity.matched,
                    sheetName = entity.sheetName,
                    rowNumber = entity.rowNumber,
                    itemTitle = entity.itemTitle,
                    primaryDetail = entity.primaryDetail,
                    statusValue = entity.statusValue,
                    scannedAt = entity.scannedAt,
                )
            }
        }

    suspend fun importSpreadsheet(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val parsed = importer.importUri(context, uri)
        require(parsed.sheets.isNotEmpty()) { "No non-empty worksheets found in ${parsed.fileName}." }

        val now = System.currentTimeMillis()
        val totalRows = parsed.sheets.sumOf { it.rows.size }

        db.withTransaction {
            db.workbookDao().clearSelection()
            val workbookId = db.workbookDao().insertWorkbook(
                WorkbookEntity(
                    fileName = parsed.fileName,
                    importedAt = now,
                    totalRows = totalRows,
                    isSelected = true,
                )
            )

            val worksheetEntities = parsed.sheets.map { sheet ->
                WorksheetEntity(
                    workbookId = workbookId,
                    sheetName = sheet.name,
                    headersJson = json.encodeToString(sheet.headers),
                    keyColumnsJson = json.encodeToString(sheet.suggestedKeyColumns.toList()),
                    isActive = true,
                    rowCount = sheet.rows.size,
                    sampleRowJson = json.encodeToString(sheet.rows.firstOrNull()?.values ?: emptyMap()),
                )
            }
            db.worksheetDao().insertWorksheets(worksheetEntities)

            for (sheet in parsed.sheets) {
                sheet.rows.chunked(500).forEach { chunk ->
                    val rowEntities = chunk.map { row ->
                        SheetRowEntity(
                            workbookId = workbookId,
                            sheetName = sheet.name,
                            rowNumber = row.rowNumber,
                            valuesJson = json.encodeToString(row.values),
                        )
                    }
                    val insertedIds = db.sheetRowDao().insertRows(rowEntities)
                    val indexEntries = mutableListOf<BarcodeIndexEntity>()
                    chunk.forEachIndexed { idx, row ->
                        val rowId = insertedIds[idx]
                        for (keyCol in sheet.suggestedKeyColumns) {
                            val rawVal = row.values[keyCol]
                            for (candidate in BarcodeNormalizer.lookupCandidates(rawVal)) {
                                indexEntries.add(
                                    BarcodeIndexEntity(
                                        workbookId = workbookId,
                                        sheetName = sheet.name,
                                        rowId = rowId,
                                        normalizedKey = candidate,
                                    )
                                )
                            }
                        }
                    }
                    if (indexEntries.isNotEmpty()) {
                        db.sheetRowDao().insertBarcodeIndexes(indexEntries)
                    }
                }

                val standardTemplate = DefaultTemplateBuilder.buildDefault(
                    id = UUID.randomUUID().toString(),
                    workbookId = workbookId,
                    sheetName = sheet.name,
                    templateName = "Standard Card",
                    columns = sheet.headers,
                    keyColumns = sheet.suggestedKeyColumns,
                )
                val compactTemplate = standardTemplate.copy(
                    id = UUID.randomUUID().toString(),
                    name = "Compact Label",
                    density = CardDensity.COMPACT,
                )
                db.cardTemplateDao().upsertTemplate(
                    CardTemplateEntity(
                        id = standardTemplate.id,
                        workbookId = workbookId,
                        sheetName = sheet.name,
                        name = standardTemplate.name,
                        isSelected = true,
                        configJson = json.encodeToString(standardTemplate),
                        updatedAt = now + 1,
                    )
                )
                db.cardTemplateDao().upsertTemplate(
                    CardTemplateEntity(
                        id = compactTemplate.id,
                        workbookId = workbookId,
                        sheetName = sheet.name,
                        name = compactTemplate.name,
                        isSelected = false,
                        configJson = json.encodeToString(compactTemplate),
                        updatedAt = now,
                    )
                )
            }
            workbookId
        }
    }

    suspend fun selectWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.workbookDao().clearSelection()
            db.workbookDao().selectWorkbook(workbookId)
        }
    }

    suspend fun deleteWorkbook(workbookId: Long) = withContext(Dispatchers.IO) {
        db.withTransaction {
            db.workbookDao().deleteWorkbook(workbookId)
            if (db.workbookDao().getSelectedWorkbook() == null) {
                db.workbookDao().getLatestWorkbook()?.let { fallback ->
                    db.workbookDao().selectWorkbook(fallback.id)
                }
            }
        }
    }

    suspend fun toggleWorksheetActive(workbookId: Long, sheetName: String, active: Boolean) =
        withContext(Dispatchers.IO) {
            db.worksheetDao().setWorksheetActive(workbookId, sheetName, active)
        }

    suspend fun updateKeyColumns(workbookId: Long, sheetName: String, newKeyColumns: Set<String>) =
        withContext(Dispatchers.IO) {
            val safeKeys = newKeyColumns.ifEmpty { return@withContext }
            db.withTransaction {
                db.worksheetDao().updateKeyColumns(
                    workbookId = workbookId,
                    sheetName = sheetName,
                    keyColumnsJson = json.encodeToString(safeKeys.toList()),
                )
                db.sheetRowDao().deleteBarcodeIndexesForSheet(workbookId, sheetName)
                val rows = db.sheetRowDao().getRowsForSheet(workbookId, sheetName)
                val entries = mutableListOf<BarcodeIndexEntity>()
                for (row in rows) {
                    val values = decodeMap(row.valuesJson)
                    for (col in safeKeys) {
                        for (candidate in BarcodeNormalizer.lookupCandidates(values[col])) {
                            entries.add(
                                BarcodeIndexEntity(
                                    workbookId = workbookId,
                                    sheetName = sheetName,
                                    rowId = row.id,
                                    normalizedKey = candidate,
                                )
                            )
                        }
                    }
                }
                entries.chunked(1000).forEach { chunk ->
                    db.sheetRowDao().insertBarcodeIndexes(chunk)
                }
            }
        }

    suspend fun saveTemplate(template: CardTemplate, select: Boolean = true) = withContext(Dispatchers.IO) {
        db.withTransaction {
            if (select) {
                db.cardTemplateDao().clearSelectedForSheet(template.workbookId, template.sheetName)
            }
            db.cardTemplateDao().upsertTemplate(
                CardTemplateEntity(
                    id = template.id,
                    workbookId = template.workbookId,
                    sheetName = template.sheetName,
                    name = template.name,
                    isSelected = select,
                    configJson = json.encodeToString(template),
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun selectTemplate(workbookId: Long, sheetName: String, templateId: String) =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                db.cardTemplateDao().clearSelectedForSheet(workbookId, sheetName)
                db.cardTemplateDao().selectTemplate(templateId)
            }
        }

    suspend fun deleteTemplate(templateId: String) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val existing = db.cardTemplateDao().getTemplateById(templateId)
            db.cardTemplateDao().deleteTemplate(templateId)
            if (existing != null) {
                val remaining = db.cardTemplateDao().getTemplatesForSheet(existing.workbookId, existing.sheetName)
                if (remaining.isNotEmpty() && remaining.none { it.isSelected }) {
                    db.cardTemplateDao().selectTemplate(remaining.first().id)
                }
            }
        }
    }

    suspend fun lookupBarcode(rawCode: String): ScanLookupResult = withContext(Dispatchers.IO) {
        val cleaned = BarcodeNormalizer.cleanCellValue(rawCode)
        val candidates = BarcodeNormalizer.lookupCandidates(cleaned)
        val now = System.currentTimeMillis()
        if (candidates.isEmpty()) return@withContext ScanLookupResult.Idle

        val workbook = db.workbookDao().getSelectedWorkbook()
            ?: db.workbookDao().getLatestWorkbook()
        if (workbook == null) {
            db.scanLogDao().insertLog(
                ScanLogEntity(
                    scannedCode = cleaned,
                    matched = false,
                    sheetName = null,
                    rowNumber = null,
                    itemTitle = "No sheet loaded",
                    primaryDetail = null,
                    statusValue = null,
                    scannedAt = now,
                )
            )
            return@withContext ScanLookupResult.NotFound(cleaned, emptyList(), now)
        }

        val worksheets = db.worksheetDao().getWorksheets(workbook.id)
        val activeSheetNames = worksheets.filter { it.isActive }.map { it.sheetName }
            .ifEmpty { worksheets.map { it.sheetName } }

        val matchedRowIds = if (activeSheetNames.isNotEmpty()) {
            db.sheetRowDao().findMatchingRowIds(workbook.id, activeSheetNames, candidates)
        } else {
            emptyList()
        }

        if (matchedRowIds.isEmpty()) {
            db.scanLogDao().insertLog(
                ScanLogEntity(
                    scannedCode = cleaned,
                    matched = false,
                    sheetName = activeSheetNames.firstOrNull(),
                    rowNumber = null,
                    itemTitle = "Unmapped Barcode",
                    primaryDetail = null,
                    statusValue = null,
                    scannedAt = now,
                )
            )
            return@withContext ScanLookupResult.NotFound(cleaned, activeSheetNames, now)
        }

        val rows = db.sheetRowDao().getRowsByIds(matchedRowIds).map { entity ->
            MatchedRow(
                rowId = entity.id,
                workbookId = entity.workbookId,
                sheetName = entity.sheetName,
                rowNumber = entity.rowNumber,
                values = decodeMap(entity.valuesJson),
            )
        }
        val primary = rows.first()

        val templates = db.cardTemplateDao().getTemplatesForSheet(workbook.id, primary.sheetName)
        val activeTemplate = templates.firstOrNull { it.isSelected }?.let {
            runCatching { json.decodeFromString<CardTemplate>(it.configJson) }.getOrNull()
        }
        val titleVal = activeTemplate?.slots
            ?.firstOrNull { it.role == SlotRole.CARD_TITLE && it.visible }
            ?.let { primary.values[it.columnName] }
            ?.takeIf { it.isNotBlank() }
            ?: primary.values.values.firstOrNull { it.isNotBlank() && it != cleaned }
            ?: cleaned

        val detailVal = activeTemplate?.slots
            ?.firstOrNull { it.role == SlotRole.TWO_COL_SPEC && it.visible }
            ?.let { slot -> primary.values[slot.columnName]?.takeIf { it.isNotBlank() }?.let { "${slot.displayLabel}: $it" } }

        val statusVal = activeTemplate?.slots
            ?.firstOrNull { it.role == SlotRole.TOP_BANNER && it.visible }
            ?.let { primary.values[it.columnName] }

        db.scanLogDao().insertLog(
            ScanLogEntity(
                scannedCode = cleaned,
                matched = true,
                sheetName = primary.sheetName,
                rowNumber = primary.rowNumber,
                itemTitle = titleVal,
                primaryDetail = detailVal,
                statusValue = statusVal,
                scannedAt = now,
            )
        )

        ScanLookupResult.Matched(
            scannedCode = cleaned,
            primaryMatch = primary,
            allMatches = rows,
            scannedAt = now,
        )
    }

    suspend fun clearScanHistory() = withContext(Dispatchers.IO) {
        db.scanLogDao().clearAll()
    }

    private fun decodeList(raw: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    private fun decodeMap(raw: String): Map<String, String> =
        runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
}
