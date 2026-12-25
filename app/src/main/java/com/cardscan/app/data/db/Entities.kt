package com.cardscan.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "workbooks")
data class WorkbookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val importedAt: Long,
    val totalRows: Int,
    val isSelected: Boolean,
)

@Entity(
    tableName = "worksheets",
    foreignKeys = [
        ForeignKey(
            entity = WorkbookEntity::class,
            parentColumns = ["id"],
            childColumns = ["workbookId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["workbookId", "sheetName"], unique = true)],
)
data class WorksheetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workbookId: Long,
    val sheetName: String,
    val headersJson: String,
    val keyColumnsJson: String,
    val isActive: Boolean,
    val rowCount: Int,
    val sampleRowJson: String,
)

@Entity(
    tableName = "sheet_rows",
    foreignKeys = [
        ForeignKey(
            entity = WorkbookEntity::class,
            parentColumns = ["id"],
            childColumns = ["workbookId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["workbookId", "sheetName"])],
)
data class SheetRowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workbookId: Long,
    val sheetName: String,
    val rowNumber: Int,
    val valuesJson: String,
)

@Entity(
    tableName = "barcode_index",
    foreignKeys = [
        ForeignKey(
            entity = WorkbookEntity::class,
            parentColumns = ["id"],
            childColumns = ["workbookId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [
        Index(value = ["workbookId", "normalizedKey"]),
        Index(value = ["workbookId", "sheetName"]),
    ],
)
data class BarcodeIndexEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workbookId: Long,
    val sheetName: String,
    val rowId: Long,
    val normalizedKey: String,
)

@Entity(
    tableName = "card_templates",
    foreignKeys = [
        ForeignKey(
            entity = WorkbookEntity::class,
            parentColumns = ["id"],
            childColumns = ["workbookId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["workbookId", "sheetName"])],
)
data class CardTemplateEntity(
    @PrimaryKey val id: String,
    val workbookId: Long,
    val sheetName: String,
    val name: String,
    val isSelected: Boolean,
    val configJson: String,
    val updatedAt: Long,
)

@Entity(
    tableName = "scan_logs",
    indices = [Index(value = ["scannedAt"]), Index(value = ["scannedCode"])],
)
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scannedCode: String,
    val matched: Boolean,
    val sheetName: String?,
    val rowNumber: Int?,
    val itemTitle: String?,
    val primaryDetail: String?,
    val statusValue: String?,
    val scannedAt: Long,
)
