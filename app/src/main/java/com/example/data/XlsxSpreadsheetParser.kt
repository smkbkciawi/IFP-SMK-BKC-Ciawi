package com.example.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

data class ImportedTeacherRow(
    val name: String,
    val username: String = "",
    val rawSixDigitToken: String?,
    val telegramUserId: String
)

/**
 * Lightweight, dependency-free Excel (.xlsx) and CSV importer for classroom & teacher rosters.
 * Enforces strict decompression byte limits, row caps, and safe XML parsing to guard against
 * malformed or oversized spreadsheets.
 */
object XlsxSpreadsheetParser {

    private const val MAX_ENTRY_BYTES = 4 * 1024 * 1024 // 4 MB cap per XML entry
    private const val MAX_ROWS = 500

    fun parseClassNames(inputStream: InputStream): List<String> {
        val rows = readSpreadsheetRows(inputStream)
        if (rows.isEmpty()) return emptyList()

        val firstRow = rows.first()
        val hasHeader = isHeaderRow(firstRow)
        val nameCol = detectNameColumn(firstRow, hasHeader)
        val dataRows = if (hasHeader) rows.drop(1) else rows

        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (row in dataRows) {
            val rawName = row.getOrNull(nameCol)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: row.firstOrNull { it.trim().isNotBlank() && !it.trim().all { ch -> ch.isDigit() } }?.trim()
                ?: continue
            val clean = rawName.take(36)
            if (clean.isNotBlank() && seen.add(clean.lowercase())) {
                result.add(clean)
            }
            if (result.size >= MAX_ROWS) break
        }
        return result
    }

    fun parseTeachers(inputStream: InputStream): List<ImportedTeacherRow> {
        val rows = readSpreadsheetRows(inputStream)
        if (rows.isEmpty()) return emptyList()

        val firstRow = rows.first()
        val hasHeader = isHeaderRow(firstRow)
        val nameCol = detectNameColumn(firstRow, hasHeader)
        val usernameCol = detectUsernameColumn(firstRow, hasHeader)
        val defaultTokenCol = if (usernameCol >= 0) usernameCol + 1 else nameCol + 1
        val tokenCol = detectTokenColumn(firstRow, hasHeader, fallback = defaultTokenCol)
        val tgCol = detectTelegramColumn(firstRow, hasHeader, fallback = tokenCol + 1)
        val dataRows = if (hasHeader) rows.drop(1) else rows

        val seenNames = HashSet<String>()
        val result = mutableListOf<ImportedTeacherRow>()
        for (row in dataRows) {
            val name = row.getOrNull(nameCol)?.trim().orEmpty().take(40)
            if (name.isBlank() || name.all { it.isDigit() }) continue
            if (!seenNames.add(name.lowercase())) continue

            val rawUser = if (usernameCol >= 0) {
                row.getOrNull(usernameCol)?.trim().orEmpty().lowercase()
                    .filter { it.isLetterOrDigit() || it == '_' || it == '.' }.take(24)
            } else {
                ""
            }

            val rawTokenCell = normalizeNumericCell(row.getOrNull(tokenCol).orEmpty())
            val digitsOnlyToken = rawTokenCell.filter { it.isDigit() }
            val validToken = if (digitsOnlyToken.length == 6) digitsOnlyToken else null

            val rawTgCell = normalizeNumericCell(row.getOrNull(tgCol).orEmpty())
            val tgDigits = rawTgCell.filter { it.isDigit() }.take(20)

            result.add(
                ImportedTeacherRow(
                    name = name,
                    username = rawUser,
                    rawSixDigitToken = validToken,
                    telegramUserId = tgDigits
                )
            )
            if (result.size >= MAX_ROWS) break
        }
        return result
    }

    internal fun readSpreadsheetRows(inputStream: InputStream): List<List<String>> {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(4)
        val header = ByteArray(4)
        val readLen = buffered.read(header)
        buffered.reset()

        val isZip = readLen >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()

        return if (isZip) parseXlsxZip(buffered) else parseCsvText(buffered)
    }

    private fun parseXlsxZip(inputStream: InputStream): List<List<String>> {
        var sharedStringsBytes: ByteArray? = null
        var firstSheetBytes: ByteArray? = null

        ZipInputStream(inputStream).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.lowercase()
                when {
                    entryName == "xl/sharedstrings.xml" -> {
                        sharedStringsBytes = readBoundedBytes(zis)
                    }
                    entryName == "xl/worksheets/sheet1.xml" -> {
                        firstSheetBytes = readBoundedBytes(zis)
                    }
                    firstSheetBytes == null &&
                        entryName.startsWith("xl/worksheets/sheet") &&
                        entryName.endsWith(".xml") -> {
                        firstSheetBytes = readBoundedBytes(zis)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheetData = firstSheetBytes ?: return emptyList()
        val sharedStrings = sharedStringsBytes?.let { parseSharedStringsXml(it) } ?: emptyList()
        return parseWorksheetXml(sheetData, sharedStrings)
    }

    private fun readBoundedBytes(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            if (total + n > MAX_ENTRY_BYTES) {
                throw IllegalArgumentException("Ukuran file Excel terlalu besar (maks 4 MB)")
            }
            out.write(buf, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun createSafeDocumentBuilderFactory(): DocumentBuilderFactory {
        val dbf = DocumentBuilderFactory.newInstance()
        dbf.isNamespaceAware = false
        dbf.isExpandEntityReferences = false
        runCatching { dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { dbf.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        return dbf
    }

    private fun parseSharedStringsXml(xmlBytes: ByteArray): List<String> {
        val doc = createSafeDocumentBuilderFactory().newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        val siNodes = doc.getElementsByTagName("si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val siElem = siNodes.item(i) as? Element ?: continue
            val tNodes = siElem.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            list.add(sb.toString())
        }
        return list
    }

    private fun parseWorksheetXml(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = createSafeDocumentBuilderFactory().newDocumentBuilder()
            .parse(ByteArrayInputStream(xmlBytes))
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()

        for (i in 0 until rowNodes.length) {
            if (rows.size >= MAX_ROWS + 1) break
            val rowElem = rowNodes.item(i) as? Element ?: continue
            val cellMap = sortedMapOf<Int, String>()
            var fallbackCol = 0

            val children = rowElem.childNodes
            for (j in 0 until children.length) {
                val node = children.item(j)
                if (node.nodeType != Node.ELEMENT_NODE) continue
                val cellElem = node as Element
                if (cellElem.tagName.substringAfter(':') != "c") continue

                val ref = cellElem.getAttribute("r")
                val colIdx = columnIndexFromRef(ref) ?: fallbackCol
                fallbackCol = colIdx + 1

                val cellType = cellElem.getAttribute("t")
                val value = when (cellType) {
                    "s" -> {
                        val idxStr = firstChildText(cellElem, "v")?.trim()
                        val idx = idxStr?.toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> {
                        val tNodes = cellElem.getElementsByTagName("t")
                        buildString {
                            for (k in 0 until tNodes.length) {
                                append(tNodes.item(k).textContent.orEmpty())
                            }
                        }
                    }
                    else -> firstChildText(cellElem, "v").orEmpty()
                }
                cellMap[colIdx] = value.trim()
            }

            if (cellMap.isNotEmpty()) {
                val maxCol = cellMap.lastKey()
                val rowList = (0..maxCol).map { idx -> cellMap[idx].orEmpty() }
                if (rowList.any { it.isNotBlank() }) {
                    rows.add(rowList)
                }
            }
        }
        return rows
    }

    private fun parseCsvText(inputStream: InputStream): List<List<String>> {
        val bytes = readBoundedBytes(inputStream)
        val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
        val lines = text.lineSequence().filter { it.isNotBlank() }.take(MAX_ROWS + 1).toList()
        if (lines.isEmpty()) return emptyList()
        val delimiter = if (lines.first().count { it == ';' } > lines.first().count { it == ',' }) ';' else ','
        return lines.map { line ->
            splitDelimitedLine(line, delimiter).map { it.trim().trim('"') }
        }
    }

    private fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        result.add(sb.toString())
        return result
    }

    private fun firstChildText(parent: Element, localName: String): String? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE &&
                (child as Element).tagName.substringAfter(':') == localName
            ) {
                return child.textContent
            }
        }
        return null
    }

    private fun columnIndexFromRef(ref: String?): Int? {
        if (ref.isNullOrBlank()) return null
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return null
        var idx = 0
        for (ch in letters) {
            idx = idx * 26 + (ch - 'A' + 1)
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun normalizeNumericCell(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith(".0")) trimmed.dropLast(2) else trimmed
    }

    private fun isHeaderRow(row: List<String>): Boolean {
        val joined = row.joinToString(" ") { it.lowercase().trim() }
        return joined.contains("nama") ||
            joined.contains("kelas") ||
            joined.contains("guru") ||
            joined.contains("token") ||
            joined.contains("ruang") ||
            row.firstOrNull()?.trim()?.equals("no", ignoreCase = true) == true
    }

    private fun detectNameColumn(firstRow: List<String>, hasHeader: Boolean): Int {
        if (!hasHeader) {
            // If col 0 looks like a sequence number ("1") and col 1 has text, prefer col 1
            val c0 = firstRow.getOrNull(0)?.trim().orEmpty()
            val c1 = firstRow.getOrNull(1)?.trim().orEmpty()
            if (c0.isNotEmpty() && c0.all { it.isDigit() } && c1.isNotBlank()) return 1
            return 0
        }
        val idx = firstRow.indexOfFirst { cell ->
            val low = cell.lowercase()
            low.contains("nama") || low.contains("kelas") || low.contains("guru") || low.contains("ruang")
        }
        return if (idx >= 0) idx else 0
    }

    private fun detectUsernameColumn(firstRow: List<String>, hasHeader: Boolean): Int {
        if (!hasHeader) return -1
        return firstRow.indexOfFirst { cell ->
            val low = cell.lowercase()
            low.contains("user") || low.contains("akun") || low.contains("login")
        }
    }

    private fun detectTokenColumn(firstRow: List<String>, hasHeader: Boolean, fallback: Int): Int {
        if (!hasHeader) return fallback
        val idx = firstRow.indexOfFirst { cell ->
            val low = cell.lowercase()
            low.contains("token") || low.contains("pass") || low.contains("pin") || low.contains("kode")
        }
        return if (idx >= 0) idx else fallback
    }

    private fun detectTelegramColumn(firstRow: List<String>, hasHeader: Boolean, fallback: Int): Int {
        if (!hasHeader) return fallback
        val idx = firstRow.indexOfFirst { cell ->
            val low = cell.lowercase()
            low.contains("telegram") || low.contains("chat") || low == "tg"
        }
        return if (idx >= 0) idx else fallback
    }
}
