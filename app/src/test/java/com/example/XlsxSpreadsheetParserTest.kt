package com.example

import com.example.data.XlsxSpreadsheetParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class XlsxSpreadsheetParserTest {

    private fun buildMinimalXlsx(sharedStrings: List<String>, sheetXml: String): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            val sst = buildString {
                append("""<?xml version="1.0" encoding="UTF-8"?>""")
                append("<sst>")
                sharedStrings.forEach { s ->
                    append("<si><t>").append(s).append("</t></si>")
                }
                append("</sst>")
            }
            zos.write(sst.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(sheetXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    @Test
    fun parseClassNames_readsXlsxWithHeaderAndNoColumn() {
        val xlsx = buildMinimalXlsx(
            sharedStrings = listOf("No", "Nama Kelas", "X Farmasi 1", "XI Keperawatan 2", "Lab Komputer"),
            sheetXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet><sheetData>
                  <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                  <row r="2"><c r="A2"><v>1</v></c><c r="B2" t="s"><v>2</v></c></row>
                  <row r="3"><c r="A3"><v>2</v></c><c r="B3" t="s"><v>3</v></c></row>
                  <row r="4"><c r="A4"><v>3</v></c><c r="B4" t="s"><v>4</v></c></row>
                </sheetData></worksheet>
            """.trimIndent()
        )

        val classes = XlsxSpreadsheetParser.parseClassNames(ByteArrayInputStream(xlsx))
        assertEquals(listOf("X Farmasi 1", "XI Keperawatan 2", "Lab Komputer"), classes)
    }

    @Test
    fun parseTeachers_readsXlsxTokensAndTelegramIds() {
        val xlsx = buildMinimalXlsx(
            sharedStrings = listOf("Nama Guru", "Token", "Telegram", "Bu Rani", "Pak Dedi"),
            sheetXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet><sheetData>
                  <row r="1">
                    <c r="A1" t="s"><v>0</v></c>
                    <c r="B1" t="s"><v>1</v></c>
                    <c r="C1" t="s"><v>2</v></c>
                  </row>
                  <row r="2">
                    <c r="A2" t="s"><v>3</v></c>
                    <c r="B2"><v>456789.0</v></c>
                    <c r="C2"><v>123456789</v></c>
                  </row>
                  <row r="3">
                    <c r="A3" t="s"><v>4</v></c>
                    <c r="B3"><v></v></c>
                    <c r="C3"><v>987654321</v></c>
                  </row>
                </sheetData></worksheet>
            """.trimIndent()
        )

        val teachers = XlsxSpreadsheetParser.parseTeachers(ByteArrayInputStream(xlsx))
        assertEquals(2, teachers.size)
        assertEquals("Bu Rani", teachers[0].name)
        assertEquals("456789", teachers[0].rawSixDigitToken)
        assertEquals("123456789", teachers[0].telegramUserId)

        assertEquals("Pak Dedi", teachers[1].name)
        assertNull(teachers[1].rawSixDigitToken)
        assertEquals("987654321", teachers[1].telegramUserId)
    }
}
