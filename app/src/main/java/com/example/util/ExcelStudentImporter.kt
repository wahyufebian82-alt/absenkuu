package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ImportedStudentRow(
    val nis: String,
    val fullName: String,
    val className: String,
    val rfidUid: String = "",
    val qrCode: String = "",
    val parentPhone: String = "",
    val homeroomTeacher: String = ""
)

data class ExcelImportResult(
    val rows: List<ImportedStudentRow>,
    val skippedCount: Int,
    val sourceLabel: String
)

object ExcelStudentImporter {

    fun buildExcelTemplateCsv(): String = buildString {
        append("\uFEFF") // UTF-8 BOM for Microsoft Excel compatibility
        appendLine("NIS,Nama Lengkap,Kelas,UID RFID,Kode QR,No HP Orang Tua")
        appendLine("2026101,Andi Pratama,X IPA 1,04A1B2C311,ABSENKU:2026101,081234567801")
        appendLine("2026102,Siti Nurhaliza,X IPA 1,04A1B2C312,ABSENKU:2026102,081234567802")
        appendLine("2026103,Budi Setiawan,XI RPL 2,,ABSENKU:2026103,081234567803")
    }

    fun parseFromUri(
        context: Context,
        uri: Uri,
        defaultClassName: String
    ): Result<ExcelImportResult> {
        return try {
            val resolver = context.contentResolver
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalStateException("File tidak dapat dibaca."))

            if (bytes.isEmpty()) {
                return Result.failure(IllegalStateException("File kosong."))
            }

            // Detect ZIP/XLSX magic header PK (0x50 0x4B)
            val isZipXlsx = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
            val rawRows = if (isZipXlsx) {
                parseXlsxBytes(bytes)
            } else {
                val text = bytes.toString(Charsets.UTF_8)
                parseDelimitedText(text)
            }

            val mapped = mapTableToStudents(rawRows, defaultClassName)
            Result.success(
                ExcelImportResult(
                    rows = mapped.first,
                    skippedCount = mapped.second,
                    sourceLabel = if (isZipXlsx) "Excel (.xlsx)" else "CSV / Teks"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseFromPastedText(
        rawText: String,
        defaultClassName: String
    ): ExcelImportResult {
        val rawRows = parseDelimitedText(rawText)
        val (valid, skipped) = mapTableToStudents(rawRows, defaultClassName)
        return ExcelImportResult(
            rows = valid,
            skippedCount = skipped,
            sourceLabel = "Tempel Massal"
        )
    }

    private fun parseDelimitedText(rawText: String): List<List<String>> {
        val clean = rawText.removePrefix("\uFEFF")
        val lines = clean.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        // Detect delimiter from first non-empty line
        val sample = lines.first()
        val delimiter = when {
            sample.contains('\t') -> '\t'
            sample.count { it == ';' } > sample.count { it == ',' } -> ';'
            else -> ','
        }

        return lines.map { line -> splitCsvLine(line, delimiter) }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun parseXlsxBytes(bytes: ByteArray): List<List<String>> {
        var sharedStringsBytes: ByteArray? = null
        var firstSheetBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    name.equals("xl/sharedStrings.xml", ignoreCase = true) -> {
                        sharedStringsBytes = zis.readBytes()
                    }
                    name.equals("xl/worksheets/sheet1.xml", ignoreCase = true) -> {
                        firstSheetBytes = zis.readBytes()
                    }
                    firstSheetBytes == null && name.startsWith("xl/worksheets/sheet", ignoreCase = true) && name.endsWith(".xml", ignoreCase = true) -> {
                        firstSheetBytes = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val sheetData = firstSheetBytes
            ?: throw IllegalStateException("Sheet Excel (.xlsx) tidak ditemukan di dalam file.")
        val sharedStrings = sharedStringsBytes?.let { parseSharedStrings(ByteArrayInputStream(it)) } ?: emptyList()
        return parseSheetXml(ByteArrayInputStream(sheetData), sharedStrings)
    }

    private fun parseSharedStrings(stream: InputStream): List<String> {
        val strings = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(stream, "UTF-8")
        var inSi = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        current.clear()
                    } else if (inSi && parser.name == "t") {
                        current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        strings.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private fun parseSheetXml(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(stream, "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var currentColIndex = -1
        var currentCellType: String? = null
        var inRow = false
        var inCell = false
        var inInlineStr = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableMapOf()
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIndex = if (ref != null) columnRefToIndex(ref) else (currentRow.keys.maxOrNull() ?: -1) + 1
                            currentCellType = parser.getAttributeValue(null, "t")
                        }
                        "is" -> if (inCell) {
                            inInlineStr = true
                        }
                        "v" -> if (inCell) {
                            val rawVal = parser.nextText()
                            val value = when (currentCellType) {
                                "s" -> {
                                    val idx = rawVal.toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                                }
                                else -> rawVal.removeSuffix(".0").takeIf {
                                    rawVal.endsWith(".0") && rawVal.dropLast(2).all { ch -> ch.isDigit() }
                                } ?: rawVal
                            }
                            if (currentColIndex >= 0) currentRow[currentColIndex] = value.trim()
                        }
                        "t" -> if (inCell && inInlineStr) {
                            val txt = parser.nextText()
                            if (currentColIndex >= 0) {
                                currentRow[currentColIndex] = (currentRow[currentColIndex].orEmpty() + txt).trim()
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "is" -> inInlineStr = false
                        "c" -> {
                            inCell = false
                            currentCellType = null
                        }
                        "row" -> {
                            if (inRow && currentRow.isNotEmpty()) {
                                val maxCol = currentRow.keys.maxOrNull() ?: 0
                                val list = (0..maxCol).map { idx -> currentRow[idx].orEmpty() }
                                if (list.any { it.isNotBlank() }) rows.add(list)
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch.isLetter()) {
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun mapTableToStudents(
        table: List<List<String>>,
        defaultClassName: String
    ): Pair<List<ImportedStudentRow>, Int> {
        if (table.isEmpty()) return emptyList<ImportedStudentRow>() to 0

        val firstRow = table.first().map { it.lowercase() }
        val looksLikeHeader = firstRow.any {
            it.contains("nis") || it.contains("nama") || it.contains("kelas") || it.contains("rfid")
        }

        var nisCol = 0
        var nameCol = 1
        var classCol = 2
        var rfidCol = 3
        var qrCol = 4
        var phoneCol = 5
        var teacherCol = 6
        var startIdx = 0

        if (looksLikeHeader) {
            startIdx = 1
            nisCol = firstRow.indexOfFirst { it.contains("nis") }.takeIf { it >= 0 } ?: 0
            nameCol = firstRow.indexOfFirst { it.contains("nama") || it.contains("name") }.takeIf { it >= 0 } ?: 1
            classCol = firstRow.indexOfFirst { it.contains("kelas") || it.contains("class") }.takeIf { it >= 0 } ?: 2
            rfidCol = firstRow.indexOfFirst { it.contains("rfid") || it.contains("uid") || it.contains("nfc") }.takeIf { it >= 0 } ?: 3
            qrCol = firstRow.indexOfFirst { it.contains("qr") }.takeIf { it >= 0 } ?: 4
            phoneCol = firstRow.indexOfFirst { it.contains("hp") || it.contains("telp") || it.contains("wa") || it.contains("phone") }.takeIf { it >= 0 } ?: 5
            teacherCol = firstRow.indexOfFirst { it.contains("wali") || it.contains("guru") || it.contains("teacher") }.takeIf { it >= 0 } ?: 6
        }

        val valid = mutableListOf<ImportedStudentRow>()
        var skipped = 0

        for (i in startIdx until table.size) {
            val row = table[i]
            val nis = row.getOrNull(nisCol)?.trim().orEmpty()
            val name = row.getOrNull(nameCol)?.trim().orEmpty()
            if (nis.isEmpty() || name.isEmpty()) {
                skipped++
                continue
            }
            val cls = row.getOrNull(classCol)?.trim()?.ifEmpty { defaultClassName } ?: defaultClassName
            val rfid = row.getOrNull(rfidCol)?.trim().orEmpty()
                .uppercase().replace(":", "").replace(" ", "")
            val qr = row.getOrNull(qrCol)?.trim().orEmpty().ifEmpty { "ABSENKU:$nis" }
            val phone = row.getOrNull(phoneCol)?.trim().orEmpty()
            val teacher = row.getOrNull(teacherCol)?.trim().orEmpty()

            valid.add(
                ImportedStudentRow(
                    nis = nis,
                    fullName = name,
                    className = cls.ifEmpty { "Umum" },
                    rfidUid = rfid,
                    qrCode = qr,
                    parentPhone = phone,
                    homeroomTeacher = teacher
                )
            )
        }
        return valid to skipped
    }
}
