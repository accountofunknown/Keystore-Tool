package com.cardscan.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkbookDao {
    @Query("SELECT * FROM workbooks ORDER BY importedAt DESC")
    fun observeWorkbooks(): Flow<List<WorkbookEntity>>

    @Query("SELECT * FROM workbooks WHERE isSelected = 1 LIMIT 1")
    suspend fun getSelectedWorkbook(): WorkbookEntity?

    @Query("SELECT * FROM workbooks ORDER BY importedAt DESC LIMIT 1")
    suspend fun getLatestWorkbook(): WorkbookEntity?

    @Query("UPDATE workbooks SET isSelected = 0")
    suspend fun clearSelection()

    @Query("UPDATE workbooks SET isSelected = 1 WHERE id = :workbookId")
    suspend fun selectWorkbook(workbookId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkbook(workbook: WorkbookEntity): Long

    @Query("DELETE FROM workbooks WHERE id = :workbookId")
    suspend fun deleteWorkbook(workbookId: Long)
}

@Dao
interface WorksheetDao {
    @Query("SELECT * FROM worksheets WHERE workbookId = :workbookId ORDER BY id ASC")
    fun observeWorksheets(workbookId: Long): Flow<List<WorksheetEntity>>

    @Query("SELECT * FROM worksheets ORDER BY id ASC")
    fun observeAllWorksheets(): Flow<List<WorksheetEntity>>

    @Query("SELECT * FROM worksheets WHERE workbookId = :workbookId ORDER BY id ASC")
    suspend fun getWorksheets(workbookId: Long): List<WorksheetEntity>

    @Query("SELECT * FROM worksheets WHERE workbookId = :workbookId AND sheetName = :sheetName LIMIT 1")
    suspend fun getWorksheet(workbookId: Long, sheetName: String): WorksheetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorksheets(worksheets: List<WorksheetEntity>)

    @Query("UPDATE worksheets SET isActive = :isActive WHERE workbookId = :workbookId AND sheetName = :sheetName")
    suspend fun setWorksheetActive(workbookId: Long, sheetName: String, isActive: Boolean)

    @Query("UPDATE worksheets SET keyColumnsJson = :keyColumnsJson WHERE workbookId = :workbookId AND sheetName = :sheetName")
    suspend fun updateKeyColumns(workbookId: Long, sheetName: String, keyColumnsJson: String)
}

@Dao
interface SheetRowDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRows(rows: List<SheetRowEntity>): List<Long>

    @Query("SELECT * FROM sheet_rows WHERE workbookId = :workbookId AND sheetName = :sheetName ORDER BY rowNumber ASC")
    suspend fun getRowsForSheet(workbookId: Long, sheetName: String): List<SheetRowEntity>

    @Query("SELECT * FROM sheet_rows WHERE id IN (:rowIds)")
    suspend fun getRowsByIds(rowIds: List<Long>): List<SheetRowEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBarcodeIndexes(entries: List<BarcodeIndexEntity>)

    @Query("DELETE FROM barcode_index WHERE workbookId = :workbookId AND sheetName = :sheetName")
    suspend fun deleteBarcodeIndexesForSheet(workbookId: Long, sheetName: String)

    @Query(
        """
        SELECT DISTINCT rowId FROM barcode_index
        WHERE workbookId = :workbookId
          AND sheetName IN (:activeSheets)
          AND normalizedKey IN (:keys)
        LIMIT 25
        """
    )
    suspend fun findMatchingRowIds(
        workbookId: Long,
        activeSheets: List<String>,
        keys: List<String>,
    ): List<Long>
}

@Dao
interface CardTemplateDao {
    @Query("SELECT * FROM card_templates WHERE workbookId = :workbookId ORDER BY updatedAt DESC")
    fun observeTemplates(workbookId: Long): Flow<List<CardTemplateEntity>>

    @Query("SELECT * FROM card_templates WHERE id = :templateId LIMIT 1")
    suspend fun getTemplateById(templateId: String): CardTemplateEntity?

    @Query("SELECT * FROM card_templates WHERE workbookId = :workbookId AND sheetName = :sheetName ORDER BY updatedAt DESC")
    suspend fun getTemplatesForSheet(workbookId: Long, sheetName: String): List<CardTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: CardTemplateEntity)

    @Query("UPDATE card_templates SET isSelected = 0 WHERE workbookId = :workbookId AND sheetName = :sheetName")
    suspend fun clearSelectedForSheet(workbookId: Long, sheetName: String)

    @Query("UPDATE card_templates SET isSelected = 1 WHERE id = :templateId")
    suspend fun selectTemplate(templateId: String)

    @Query("DELETE FROM card_templates WHERE id = :templateId")
    suspend fun deleteTemplate(templateId: String)
}

@Dao
interface ScanLogDao {
    @Query("SELECT * FROM scan_logs ORDER BY scannedAt DESC LIMIT 500")
    fun observeLogs(): Flow<List<ScanLogEntity>>

    @Insert
    suspend fun insertLog(log: ScanLogEntity): Long

    @Query("DELETE FROM scan_logs")
    suspend fun clearAll()
}
