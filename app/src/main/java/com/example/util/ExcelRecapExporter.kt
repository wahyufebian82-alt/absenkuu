package com.example.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Holiday
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.data.model.StudentRecapRow
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates genuine Microsoft Excel (.xlsx) workbooks containing student attendance recaps
 * complete with student names, NIS, class, check-in timestamps, late minutes, and daily matrices.
 */
object ExcelRecapExporter {

    private data class CellVal(
        val text: String? = null,
        val number: kotlin.Number? = null,
        val customStyle: Int? = null
    ) {
        companion object {
            fun Text(value: String, styleId: Int? = null) = CellVal(text = value, customStyle = styleId)
            fun Number(value: kotlin.Number, styleId: Int? = null) = CellVal(number = value, customStyle = styleId)
        }
    }

    private enum class RowKind { NORMAL, BANNER, SUBBANNER, HEADER, TOTAL }

    private data class RowSpec(
        val cells: List<CellVal>,
        val kind: RowKind = RowKind.NORMAL
    )

    private data class SheetSpec(
        val name: String,
        val colWidths: List<Int>,
        val rows: List<RowSpec>,
        val centerColIndices: Set<Int> = emptySet()
    )

    private const val ST_DEFAULT = 0
    private const val ST_BANNER = 1
    private const val ST_TH = 2
    private const val ST_TD = 3
    private const val ST_TD_ALT = 4
    private const val ST_NUM = 5
    private const val ST_NUM_ALT = 6
    private const val ST_SUBBANNER = 7
    private const val ST_HADIR = 8
    private const val ST_TERLAMBAT = 9
    private const val ST_SAKIT = 10
    private const val ST_ALFA = 11
    private const val ST_LIBUR = 12
    private const val ST_TOTAL = 13

    private fun statusStyle(status: AttendanceStatus?, isHoliday: Boolean): Int = when (status) {
        AttendanceStatus.HADIR -> ST_HADIR
        AttendanceStatus.TERLAMBAT -> ST_TERLAMBAT
        AttendanceStatus.SAKIT, AttendanceStatus.IZIN -> ST_SAKIT
        AttendanceStatus.ALFA -> if (isHoliday) ST_LIBUR else ST_ALFA
        null -> if (isHoliday) ST_LIBUR else ST_ALFA
    }

    private fun pctStyle(pct: Int): Int = when {
        pct >= 85 -> ST_HADIR
        pct >= 65 -> ST_TERLAMBAT
        else -> ST_ALFA
    }

    fun buildDailyExcelBytes(
        dateKey: String,
        settings: SchoolSettings,
        classes: List<SchoolClass>,
        students: List<Student>,
        records: List<AttendanceRecord>,
        holidays: List<Holiday>
    ): ByteArray {
        val activeStudents = students.filter { it.active }
            .sortedWith(compareBy({ it.className.lowercase() }, { it.fullName.lowercase() }))
        val byStudent = records.filter { it.dateKey == dateKey }.associateBy { it.studentId }
        val holidayTitle = DateTimeUtils.findHolidayForDate(dateKey, holidays, settings)

        var hadir = 0
        var terlambat = 0
        var sakit = 0
        var izin = 0
        var alfa = 0
        var totalLateMins = 0

        val detailRows = mutableListOf<RowSpec>()
        detailRows += RowSpec(
            listOf(CellVal.Text("REKAP ABSENSI HARIAN SISWA — ${settings.schoolName.uppercase()}")),
            RowKind.BANNER
        )
        detailRows += RowSpec(
            listOf(
                CellVal.Text("Tanggal"),
                CellVal.Text(DateTimeUtils.formatDateLong(dateKey)),
                CellVal.Text(
                    if (holidayTitle != null) {
                        "Status Hari: LIBUR ($holidayTitle)"
                    } else {
                        "Jam Masuk: ${DateTimeUtils.formatScheduleTime(settings.startHour, settings.startMinute)} (Toleransi ${settings.lateToleranceMinutes} mnt)"
                    }
                )
            ),
            RowKind.SUBBANNER
        )
        detailRows += RowSpec(emptyList())
        detailRows += RowSpec(
            listOf(
                "No",
                "Tanggal",
                "NIS",
                "Nama Siswa",
                "Kelas",
                "Status Kehadiran",
                "Metode Scan",
                "Jam Masuk",
                "Terlambat (Menit)",
                "Jam Setelah Istirahat",
                "Status Setelah Istirahat",
                "Catatan / Sumber HP"
            ).map { CellVal.Text(it) },
            RowKind.HEADER
        )

        activeStudents.forEachIndexed { index, stu ->
            val rec = byStudent[stu.id]
            val statusEnum = rec?.statusEnum()
            when (statusEnum) {
                AttendanceStatus.HADIR -> hadir++
                AttendanceStatus.TERLAMBAT -> {
                    terlambat++
                    totalLateMins += rec.lateMinutes
                }
                AttendanceStatus.SAKIT -> sakit++
                AttendanceStatus.IZIN -> izin++
                AttendanceStatus.ALFA, null -> if (holidayTitle == null) alfa++
            }
            val statusLabel = when {
                rec != null -> statusEnum?.label ?: rec.status
                holidayTitle != null -> "Libur ($holidayTitle)"
                else -> "Alfa / Belum Absen"
            }
            val stStyle = statusStyle(statusEnum, holidayTitle != null)
            val breakTimeLabel = rec?.afterBreakCheckInTime?.ifBlank { "-" } ?: "-"
            val breakStatusLabel = when {
                rec == null || !rec.hasAfterBreakCheckIn() -> "-"
                rec.afterBreakLateMinutes > 0 -> "${rec.afterBreakStatusEnum()?.label ?: rec.afterBreakStatus} (+${rec.afterBreakLateMinutes}m)"
                else -> rec.afterBreakStatusEnum()?.label ?: rec.afterBreakStatus
            }
            val breakStyle = if (rec != null && rec.hasAfterBreakCheckIn()) {
                statusStyle(rec.afterBreakStatusEnum(), false)
            } else null

            detailRows += RowSpec(
                listOf(
                    CellVal.Number(index + 1),
                    CellVal.Text(dateKey),
                    CellVal.Text(stu.nis),
                    CellVal.Text(stu.fullName),
                    CellVal.Text(stu.className),
                    CellVal.Text(statusLabel, stStyle),
                    CellVal.Text(rec?.methodEnum()?.label ?: "-"),
                    CellVal.Text(rec?.checkInTime?.ifBlank { "-" } ?: "-"),
                    CellVal.Number(rec?.lateMinutes ?: 0),
                    CellVal.Text(breakTimeLabel),
                    CellVal.Text(breakStatusLabel, breakStyle),
                    CellVal.Text(rec?.notes ?: "")
                )
            )
        }

        val dailyRate = if (activeStudents.isEmpty()) 0 else ((hadir + terlambat) * 100) / activeStudents.size
        detailRows += RowSpec(
            listOf(
                CellVal.Text(""),
                CellVal.Text("TOTAL"),
                CellVal.Text("${activeStudents.size} Siswa"),
                CellVal.Text("Hadir: $hadir | Telat: $terlambat | Sakit: $sakit | Izin: $izin"),
                CellVal.Text(if (holidayTitle != null) "Libur" else "Alfa: $alfa"),
                CellVal.Text("$dailyRate%"),
                CellVal.Text("-"),
                CellVal.Text("-"),
                CellVal.Number(totalLateMins),
                CellVal.Text("-"),
                CellVal.Text("-"),
                CellVal.Text("")
            ),
            RowKind.TOTAL
        )

        // Sheet 2: Class Summary
        val classRows = mutableListOf<RowSpec>()
        classRows += RowSpec(
            listOf(CellVal.Text("RINGKASAN PER KELAS — ${DateTimeUtils.formatDateLong(dateKey)}")),
            RowKind.BANNER
        )
        classRows += RowSpec(
            listOf(CellVal.Text("Sekolah: ${settings.schoolName}"), CellVal.Text("Total Siswa: ${activeStudents.size}")),
            RowKind.SUBBANNER
        )
        classRows += RowSpec(emptyList())
        classRows += RowSpec(
            listOf(
                "No",
                "Kelas",
                "Wali Kelas",
                "Total Siswa",
                "Hadir",
                "Terlambat",
                "Sakit",
                "Izin",
                "Alfa",
                "Kehadiran (%)"
            ).map { CellVal.Text(it) },
            RowKind.HEADER
        )

        val classGroups = if (classes.isNotEmpty()) {
            classes.map { cls ->
                (cls.name to cls.homeroomTeacher) to activeStudents.filter { it.classId == cls.id }
            }
        } else {
            activeStudents.groupBy { it.className }.entries.map { (name, list) ->
                (name to "-") to list
            }
        }

        var sumPct = 0
        classGroups.forEachIndexed { idx, (meta, stuList) ->
            val (className, teacherName) = meta
            var cH = 0
            var cT = 0
            var cS = 0
            var cI = 0
            var cA = 0
            stuList.forEach { stu ->
                when (byStudent[stu.id]?.statusEnum()) {
                    AttendanceStatus.HADIR -> cH++
                    AttendanceStatus.TERLAMBAT -> cT++
                    AttendanceStatus.SAKIT -> cS++
                    AttendanceStatus.IZIN -> cI++
                    AttendanceStatus.ALFA, null -> if (holidayTitle == null) cA++
                }
            }
            val pct = if (stuList.isEmpty()) 0 else ((cH + cT) * 100) / stuList.size
            sumPct += pct
            classRows += RowSpec(
                listOf(
                    CellVal.Number(idx + 1),
                    CellVal.Text(className),
                    CellVal.Text(teacherName.ifBlank { "-" }),
                    CellVal.Number(stuList.size),
                    CellVal.Number(cH),
                    CellVal.Number(cT),
                    CellVal.Number(cS),
                    CellVal.Number(cI),
                    CellVal.Number(cA),
                    CellVal.Text("$pct%", pctStyle(pct))
                )
            )
        }
        val avgClassPct = if (classGroups.isEmpty()) 0 else sumPct / classGroups.size
        classRows += RowSpec(
            listOf(
                CellVal.Text(""),
                CellVal.Text("TOTAL / RATA-RATA"),
                CellVal.Text("${classGroups.size} Kelas"),
                CellVal.Number(activeStudents.size),
                CellVal.Number(hadir),
                CellVal.Number(terlambat),
                CellVal.Number(sakit),
                CellVal.Number(izin),
                CellVal.Number(alfa),
                CellVal.Text("$avgClassPct%")
            ),
            RowKind.TOTAL
        )

        val sheet1 = SheetSpec(
            name = "Rekap Harian",
            colWidths = listOf(6, 13, 14, 28, 14, 20, 15, 12, 16, 18, 22, 28),
            rows = detailRows,
            centerColIndices = setOf(0, 1, 2, 5, 6, 7, 8, 9, 10)
        )
        val sheet2 = SheetSpec(
            name = "Ringkasan Kelas",
            colWidths = listOf(6, 16, 24, 13, 10, 12, 10, 10, 10, 15),
            rows = classRows,
            centerColIndices = setOf(0, 3, 4, 5, 6, 7, 8, 9)
        )

        return writeWorkbook(listOf(sheet1, sheet2))
    }

    fun buildPeriodExcelBytes(
        periodLabel: String,
        periodTypeLabel: String, // "Mingguan" or "Bulanan"
        settings: SchoolSettings,
        dateKeys: List<String>,
        rows: List<StudentRecapRow>,
        records: List<AttendanceRecord>,
        holidays: List<Holiday>,
        classes: List<SchoolClass> = emptyList()
    ): ByteArray {
        val sortedRows = rows.sortedWith(
            compareBy({ it.student.className.lowercase() }, { it.student.fullName.lowercase() })
        )
        val effDays = sortedRows.firstOrNull()?.totalEffectiveDays ?: 0
        val avgRate = if (sortedRows.isEmpty()) 0 else sortedRows.sumOf { it.attendancePercentage } / sortedRows.size

        val summarySheetRows = mutableListOf<RowSpec>()
        summarySheetRows += RowSpec(
            listOf(CellVal.Text("REKAP ABSENSI ${periodTypeLabel.uppercase()} — ${settings.schoolName.uppercase()}")),
            RowKind.BANNER
        )
        summarySheetRows += RowSpec(
            listOf(
                CellVal.Text("Periode: $periodLabel"),
                CellVal.Text("Jumlah Siswa: ${sortedRows.size}"),
                CellVal.Text("Hari Efektif: $effDays hari"),
                CellVal.Text("Rata-Rata: $avgRate%")
            ),
            RowKind.SUBBANNER
        )
        summarySheetRows += RowSpec(emptyList())
        summarySheetRows += RowSpec(
            listOf(
                "No",
                "Periode",
                "NIS",
                "Nama Siswa",
                "Kelas",
                "Hadir",
                "Terlambat",
                "Total Telat (Menit)",
                "Sakit",
                "Izin",
                "Alfa",
                "Hari Efektif",
                "Kehadiran (%)"
            ).map { CellVal.Text(it) },
            RowKind.HEADER
        )

        var sumH = 0
        var sumT = 0
        var sumLate = 0
        var sumS = 0
        var sumI = 0
        var sumA = 0
        sortedRows.forEachIndexed { idx, row ->
            sumH += row.hadir
            sumT += row.terlambat
            sumLate += row.totalLateMinutes
            sumS += row.sakit
            sumI += row.izin
            sumA += row.alfa
            summarySheetRows += RowSpec(
                listOf(
                    CellVal.Number(idx + 1),
                    CellVal.Text(periodLabel),
                    CellVal.Text(row.student.nis),
                    CellVal.Text(row.student.fullName),
                    CellVal.Text(row.student.className),
                    CellVal.Number(row.hadir),
                    CellVal.Number(row.terlambat),
                    CellVal.Number(row.totalLateMinutes),
                    CellVal.Number(row.sakit),
                    CellVal.Number(row.izin),
                    CellVal.Number(row.alfa),
                    CellVal.Number(row.totalEffectiveDays),
                    CellVal.Text("${row.attendancePercentage}%", pctStyle(row.attendancePercentage))
                )
            )
        }
        summarySheetRows += RowSpec(
            listOf(
                CellVal.Text(""),
                CellVal.Text("TOTAL / RATA-RATA"),
                CellVal.Text("${sortedRows.size} Siswa"),
                CellVal.Text(""),
                CellVal.Text(""),
                CellVal.Number(sumH),
                CellVal.Number(sumT),
                CellVal.Number(sumLate),
                CellVal.Number(sumS),
                CellVal.Number(sumI),
                CellVal.Number(sumA),
                CellVal.Number(effDays),
                CellVal.Text("$avgRate%")
            ),
            RowKind.TOTAL
        )

        // Sheet 2: Daily attendance matrix with every student's name and status per date
        val today = DateTimeUtils.todayDateKey()
        val dateSet = dateKeys.toSet()
        val recordsByStu = records.filter { it.dateKey in dateSet }.groupBy { it.studentId }

        val matrixRows = mutableListOf<RowSpec>()
        matrixRows += RowSpec(
            listOf(CellVal.Text("DAFTAR HADIR HARIAN ($periodTypeLabel: $periodLabel) — ${settings.schoolName}")),
            RowKind.BANNER
        )
        matrixRows += RowSpec(
            listOf(CellVal.Text("Keterangan: H = Hadir, T = Terlambat, S = Sakit, I = Izin, A = Alfa, L = Libur, - = Belum Terlewati")),
            RowKind.SUBBANNER
        )
        matrixRows += RowSpec(emptyList())
        val dateHeaders = dateKeys.map { dk -> dk.substring(5) } // MM-dd
        matrixRows += RowSpec(
            (listOf("No", "NIS", "Nama Siswa", "Kelas") + dateHeaders).map { CellVal.Text(it) },
            RowKind.HEADER
        )

        sortedRows.forEachIndexed { idx, row ->
            val stu = row.student
            val stuMap = recordsByStu[stu.id].orEmpty().associateBy { it.dateKey }
            val dayCells = dateKeys.map { dk ->
                val rec = stuMap[dk]
                val isHoliday = DateTimeUtils.findHolidayForDate(dk, holidays, settings) != null
                val (code, style) = when (rec?.statusEnum()) {
                    AttendanceStatus.HADIR -> "H" to ST_HADIR
                    AttendanceStatus.TERLAMBAT -> (if (rec.lateMinutes > 0) "T(${rec.lateMinutes}m)" else "T") to ST_TERLAMBAT
                    AttendanceStatus.SAKIT -> "S" to ST_SAKIT
                    AttendanceStatus.IZIN -> "I" to ST_SAKIT
                    AttendanceStatus.ALFA -> if (isHoliday) ("L" to ST_LIBUR) else ("A" to ST_ALFA)
                    null -> when {
                        isHoliday -> "L" to ST_LIBUR
                        dk > today -> "-" to ST_NUM
                        else -> "A" to ST_ALFA
                    }
                }
                CellVal.Text(code, style)
            }
            matrixRows += RowSpec(
                listOf(
                    CellVal.Number(idx + 1),
                    CellVal.Text(stu.nis),
                    CellVal.Text(stu.fullName),
                    CellVal.Text(stu.className)
                ) + dayCells
            )
        }

        // Sheet 3: Ringkasan Kelas
        val teacherByClass = classes.associate { it.name to it.homeroomTeacher }
        val groupedByClass = sortedRows.groupBy { it.student.className.ifBlank { "Tanpa Kelas" } }
            .entries.sortedBy { it.key.lowercase() }
        val classSheetRows = mutableListOf<RowSpec>()
        classSheetRows += RowSpec(
            listOf(CellVal.Text("RINGKASAN PER KELAS ($periodTypeLabel) — ${settings.schoolName.uppercase()}")),
            RowKind.BANNER
        )
        classSheetRows += RowSpec(
            listOf(CellVal.Text("Periode: $periodLabel"), CellVal.Text("Hari Efektif: $effDays hari")),
            RowKind.SUBBANNER
        )
        classSheetRows += RowSpec(emptyList())
        classSheetRows += RowSpec(
            listOf("No", "Kelas", "Wali Kelas", "Siswa", "Hari Efektif", "Hadir", "Terlambat", "Sakit", "Izin", "Alfa", "Kehadiran (%)").map { CellVal.Text(it) },
            RowKind.HEADER
        )
        var cPctSum = 0
        groupedByClass.forEachIndexed { idx, (cName, cRows) ->
            val cH = cRows.sumOf { it.hadir }
            val cT = cRows.sumOf { it.terlambat }
            val cS = cRows.sumOf { it.sakit }
            val cI = cRows.sumOf { it.izin }
            val cA = cRows.sumOf { it.alfa }
            val cPct = if (cRows.isEmpty()) 0 else cRows.sumOf { it.attendancePercentage } / cRows.size
            cPctSum += cPct
            classSheetRows += RowSpec(
                listOf(
                    CellVal.Number(idx + 1),
                    CellVal.Text(cName),
                    CellVal.Text(teacherByClass[cName]?.ifBlank { "-" } ?: "-"),
                    CellVal.Number(cRows.size),
                    CellVal.Number(effDays),
                    CellVal.Number(cH),
                    CellVal.Number(cT),
                    CellVal.Number(cS),
                    CellVal.Number(cI),
                    CellVal.Number(cA),
                    CellVal.Text("$cPct%", pctStyle(cPct))
                )
            )
        }
        val avgCPct = if (groupedByClass.isEmpty()) 0 else cPctSum / groupedByClass.size
        classSheetRows += RowSpec(
            listOf(
                CellVal.Text(""),
                CellVal.Text("TOTAL / RATA-RATA"),
                CellVal.Text("${groupedByClass.size} Kelas"),
                CellVal.Number(sortedRows.size),
                CellVal.Number(effDays),
                CellVal.Number(sumH),
                CellVal.Number(sumT),
                CellVal.Number(sumS),
                CellVal.Number(sumI),
                CellVal.Number(sumA),
                CellVal.Text("$avgCPct%")
            ),
            RowKind.TOTAL
        )

        val sheet1 = SheetSpec(
            name = "Rekap $periodTypeLabel",
            colWidths = listOf(6, 22, 14, 28, 14, 9, 11, 18, 9, 9, 9, 13, 14),
            rows = summarySheetRows,
            centerColIndices = setOf(0, 2, 5, 6, 7, 8, 9, 10, 11, 12)
        )
        val matrixWidths = listOf(6, 14, 28, 14) + List(dateKeys.size) { 8 }
        val matrixCenterCols = (0 until (4 + dateKeys.size)).filter { it != 2 && it != 3 }.toSet()
        val sheet2 = SheetSpec(
            name = "Matriks Harian",
            colWidths = matrixWidths,
            rows = matrixRows,
            centerColIndices = matrixCenterCols
        )
        val sheet3 = SheetSpec(
            name = "Ringkasan Kelas",
            colWidths = listOf(6, 16, 24, 10, 13, 10, 11, 10, 10, 10, 15),
            rows = classSheetRows,
            centerColIndices = setOf(0, 3, 4, 5, 6, 7, 8, 9, 10)
        )

        return writeWorkbook(listOf(sheet1, sheet2, sheet3))
    }

    fun shareExcelFile(context: Context, fileName: String, bytes: ByteArray) {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, safeName)
        file.writeBytes(bytes)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_SUBJECT, safeName)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "Bagikan File Excel ($safeName)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    private fun writeWorkbook(sheets: List<SheetSpec>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            putEntry(zos, "[Content_Types].xml", buildContentTypesXml(sheets.size))
            putEntry(zos, "_rels/.rels", buildRootRelsXml())
            putEntry(zos, "xl/workbook.xml", buildWorkbookXml(sheets))
            putEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml(sheets.size))
            putEntry(zos, "xl/styles.xml", buildStylesXml())
            sheets.forEachIndexed { idx, spec ->
                putEntry(zos, "xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(spec))
            }
        }
        return bos.toByteArray()
    }

    private fun putEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildContentTypesXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..sheetCount) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun buildWorkbookXml(sheets: List<SheetSpec>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { idx, spec ->
            val safeSheetName = escapeXml(spec.name).take(31)
            append("""<sheet name="$safeSheetName" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun buildWorkbookRelsXml(sheetCount: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="9">
    <font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FF004D40"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FF166534"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FF92400E"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FF1D4ED8"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FFBE123C"/><name val="Calibri"/></font>
    <font><b/><sz val="10.5"/><color rgb="FF475569"/><name val="Calibri"/></font>
  </fonts>
  <fills count="11">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF004D40"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF006D5B"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE6F0EC"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDBEAFE"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFE4E6"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF1F5F9"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="14">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment vertical="center"/></xf>
    <xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="5" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="6" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="7" fillId="9" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="8" fillId="10" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(spec: SheetSpec): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        if (spec.colWidths.isNotEmpty()) {
            append("<cols>")
            spec.colWidths.forEachIndexed { idx, w ->
                val c = idx + 1
                append("""<col min="$c" max="$c" width="$w" customWidth="1"/>""")
            }
            append("</cols>")
        }
        append("<sheetData>")
        var dataRowCount = 0
        spec.rows.forEachIndexed { rIdx, rowSpec ->
            val excelRow = rIdx + 1
            if (rowSpec.cells.isEmpty()) {
                append("""<row r="$excelRow"/>""")
            } else {
                if (rowSpec.kind == RowKind.NORMAL) dataRowCount++
                val isAlt = (dataRowCount % 2 == 0)
                val htAttr = when (rowSpec.kind) {
                    RowKind.BANNER -> """ ht="26" customHeight="1""""
                    RowKind.HEADER -> """ ht="24" customHeight="1""""
                    RowKind.SUBBANNER, RowKind.TOTAL -> """ ht="21" customHeight="1""""
                    RowKind.NORMAL -> """ ht="19" customHeight="1""""
                }
                append("""<row r="$excelRow"$htAttr>""")
                rowSpec.cells.forEachIndexed { cIdx, cell ->
                    val ref = "${colLetters(cIdx)}$excelRow"
                    val isCenter = cIdx in spec.centerColIndices
                    val styleId = cell.customStyle ?: when (rowSpec.kind) {
                        RowKind.BANNER -> ST_BANNER
                        RowKind.SUBBANNER -> ST_SUBBANNER
                        RowKind.HEADER -> ST_TH
                        RowKind.TOTAL -> ST_TOTAL
                        RowKind.NORMAL -> when {
                            isCenter && isAlt -> ST_NUM_ALT
                            isCenter -> ST_NUM
                            isAlt -> ST_TD_ALT
                            else -> ST_TD
                        }
                    }
                    when {
                        cell.number != null -> {
                            append("""<c r="$ref" s="$styleId"><v>${cell.number}</v></c>""")
                        }
                        else -> {
                            append("""<c r="$ref" t="inlineStr" s="$styleId"><is><t>${escapeXml(cell.text.orEmpty())}</t></is></c>""")
                        }
                    }
                }
                append("</row>")
            }
        }
        append("</sheetData></worksheet>")
    }

    private fun colLetters(indexZeroBased: Int): String {
        val sb = StringBuilder()
        var n = indexZeroBased
        while (n >= 0) {
            sb.insert(0, ('A' + (n % 26)))
            n = (n / 26) - 1
        }
        return sb.toString()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }
}
