package com.cardscan.app

import com.cardscan.app.data.parser.DelimitedParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class DelimitedParserTest {

    @Test
    fun parsesQuotedCsvWithBom() {
        val csv = "\uFEFFBarcode_EAN,Item_Name,Bin_Location\n" +
            "8901425004812.0,\"Cold-Chain Crate, 48L\",B-14-02\n" +
            "QR-8841-PAL,\"Heavy \"\"Stretch\"\" Film\",D-03-08\n"

        val workbook = DelimitedParser().parse("Inventory.csv", ByteArrayInputStream(csv.toByteArray()))
        assertEquals(1, workbook.sheets.size)
        val sheet = workbook.sheets.first()
        assertEquals(listOf("Barcode_EAN", "Item_Name", "Bin_Location"), sheet.headers)
        assertTrue(sheet.suggestedKeyColumns.contains("Barcode_EAN"))
        assertEquals(2, sheet.rows.size)
        assertEquals("8901425004812", sheet.rows[0].values["Barcode_EAN"])
        assertEquals("Cold-Chain Crate, 48L", sheet.rows[0].values["Item_Name"])
        assertEquals("Heavy \"Stretch\" Film", sheet.rows[1].values["Item_Name"])
    }
}
