package com.cardscan.app

import com.cardscan.app.data.parser.XlsxParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxParserTest {

    @Test
    fun parsesMinimalXlsxWorkbookWithSharedStringsAndSparseCells() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/workbook.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>
                    <sheet name="Outbound_Pallets" sheetId="1" r:id="rId1"/>
                  </sheets>
                </workbook>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
                </Relationships>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <si><t>Pallet_QR</t></si>
                  <si><t>Item_Name</t></si>
                  <si><t>Bin_Location</t></si>
                  <si><t>QR-8841-PAL</t></si>
                  <si><t>Cold-Chain Crate 48L</t></si>
                  <si><t>B-14-02</t></si>
                </sst>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData>
                    <row r="1">
                      <c r="A1" t="s"><v>0</v></c>
                      <c r="B1" t="s"><v>1</v></c>
                      <c r="C1" t="s"><v>2</v></c>
                    </row>
                    <row r="2">
                      <c r="A2" t="s"><v>3</v></c>
                      <c r="B2" t="s"><v>4</v></c>
                      <c r="C2" t="s"><v>5</v></c>
                    </row>
                  </sheetData>
                </worksheet>
                """.trimIndent().toByteArray()
            )
            zos.closeEntry()
        }

        val workbook = XlsxParser().parse("Warehouse.xlsx", ByteArrayInputStream(baos.toByteArray()))
        assertEquals(1, workbook.sheets.size)
        val sheet = workbook.sheets.first()
        assertEquals("Outbound_Pallets", sheet.name)
        assertEquals(listOf("Pallet_QR", "Item_Name", "Bin_Location"), sheet.headers)
        assertEquals(1, sheet.rows.size)
        assertEquals("QR-8841-PAL", sheet.rows[0].values["Pallet_QR"])
        assertEquals("Cold-Chain Crate 48L", sheet.rows[0].values["Item_Name"])
        assertEquals("B-14-02", sheet.rows[0].values["Bin_Location"])
    }
}
