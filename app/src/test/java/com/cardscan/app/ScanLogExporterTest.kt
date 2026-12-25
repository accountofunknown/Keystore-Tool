package com.cardscan.app

import com.cardscan.app.data.export.ExportColumn
import com.cardscan.app.data.export.ExportFormat
import com.cardscan.app.data.export.ScanLogExporter
import com.cardscan.app.domain.ScanTallyItem
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanLogExporterTest {

    private val sampleItems = listOf(
        ScanTallyItem(
            scannedCode = "QR-8841-PAL",
            matched = true,
            scanCount = 3,
            itemTitle = "=CMD('calc')",
            primaryDetail = "Bin B-14-02",
            statusValue = "Ready",
            sheetName = "Outbound_Pallets",
            lastScannedAt = 1_700_000_000_000L,
        )
    )

    @Test
    fun csvIncludesBomAndNeutralizesFormulaInjection() {
        val output = ScanLogExporter.export(
            items = sampleItems,
            format = ExportFormat.CSV,
            columns = listOf(ExportColumn.BARCODE_ID, ExportColumn.ITEM_NAME, ExportColumn.SCAN_COUNT),
        )
        assertTrue(output.startsWith("\uFEFF"))
        assertTrue(output.contains("'=CMD('calc')"))
    }

    @Test
    fun htmlEscapesSpecialCharacters() {
        val htmlItem = sampleItems.first().copy(itemTitle = "<script>alert(1)</script>")
        val output = ScanLogExporter.export(
            items = listOf(htmlItem),
            format = ExportFormat.HTML,
            columns = listOf(ExportColumn.ITEM_NAME),
        )
        assertTrue(output.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
    }
}
