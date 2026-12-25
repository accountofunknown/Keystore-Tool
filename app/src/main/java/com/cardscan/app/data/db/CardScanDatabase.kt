package com.cardscan.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WorkbookEntity::class,
        WorksheetEntity::class,
        SheetRowEntity::class,
        BarcodeIndexEntity::class,
        CardTemplateEntity::class,
        ScanLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class CardScanDatabase : RoomDatabase() {
    abstract fun workbookDao(): WorkbookDao
    abstract fun worksheetDao(): WorksheetDao
    abstract fun sheetRowDao(): SheetRowDao
    abstract fun cardTemplateDao(): CardTemplateDao
    abstract fun scanLogDao(): ScanLogDao

    companion object {
        fun build(context: Context): CardScanDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                CardScanDatabase::class.java,
                "cardscan.db",
            ).fallbackToDestructiveMigration().build()
    }
}
