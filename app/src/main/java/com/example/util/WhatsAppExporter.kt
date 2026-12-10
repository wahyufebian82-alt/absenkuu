package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Holiday
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import java.net.URLEncoder

object WhatsAppExporter {

    fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.isEmpty() -> ""
            digits.startsWith("0") -> "62" + digits.drop(1)
            digits.startsWith("62") -> digits
            digits.startsWith("8") -> "62$digits"
            else -> digits
        }
    }

    fun buildDailyRecapMessage(
        dateKey: String,
        settings: SchoolSettings,
        schoolClass: SchoolClass?,
        students: List<Student>,
        records: List<AttendanceRecord>,
        holidays: List<Holiday>
    ): String {
        val filteredStudents = if (schoolClass == null) {
            students.filter { it.active }
        } else {
            students.filter { it.active && it.classId == schoolClass.id }
        }
        val dayRecords = records.filter { r ->
            r.dateKey == dateKey && (schoolClass == null || r.classId == schoolClass.id)
        }
        val recordByStudent = dayRecords.associateBy { it.studentId }

        val holidayTitle = DateTimeUtils.findHolidayForDate(dateKey, holidays, settings)
        val headerClass = schoolClass?.name ?: "Semua Kelas"
        val waliKelas = schoolClass?.homeroomTeacher ?: "Admin / Koordinator Kelas"

        if (holidayTitle != null && dayRecords.isEmpty()) {
            return buildString {
                appendLine("*INFO ABSENSI HARIAN - ABSENKU*")
                appendLine("Sekolah: ${settings.schoolName}")
                appendLine("Kelas: $headerClass")
                appendLine("Wali Kelas: $waliKelas")
                appendLine("Tanggal: ${DateTimeUtils.formatDateLong(dateKey)}")
                appendLine()
                appendLine("*Status Hari Ini: LIBUR*")
                appendLine("Keterangan: $holidayTitle")
            }.trim()
        }

        val hadirList = mutableListOf<Pair<Student, AttendanceRecord>>()
        val terlambatList = mutableListOf<Pair<Student, AttendanceRecord>>()
        val sakitList = mutableListOf<Pair<Student, AttendanceRecord>>()
        val izinList = mutableListOf<Pair<Student, AttendanceRecord>>()
        val alfaList = mutableListOf<Student>()

        filteredStudents.forEach { stu ->
            val rec = recordByStudent[stu.id]
            when (rec?.statusEnum()) {
                AttendanceStatus.HADIR -> hadirList.add(stu to rec)
                AttendanceStatus.TERLAMBAT -> terlambatList.add(stu to rec)
                AttendanceStatus.SAKIT -> sakitList.add(stu to rec)
                AttendanceStatus.IZIN -> izinList.add(stu to rec)
                AttendanceStatus.ALFA, null -> alfaList.add(stu)
            }
        }

        return buildString {
            appendLine("*REKAP ABSENSI HARIAN - ABSENKU*")
            appendLine("Sekolah: ${settings.schoolName}")
            appendLine("Kelas: $headerClass")
            appendLine("Wali Kelas: $waliKelas")
            appendLine("Tanggal: ${DateTimeUtils.formatDateLong(dateKey)}")
            if (holidayTitle != null) {
                appendLine("Catatan Libur: $holidayTitle")
            }
            appendLine()
            appendLine("*Ringkasan (${filteredStudents.size} Siswa):*")
            appendLine("- Hadir Tepat Waktu: ${hadirList.size}")
            appendLine("- Terlambat: ${terlambatList.size}")
            appendLine("- Sakit: ${sakitList.size}")
            appendLine("- Izin: ${izinList.size}")
            appendLine("- Alfa / Belum Absen: ${alfaList.size}")

            if (terlambatList.isNotEmpty()) {
                appendLine()
                appendLine("*Daftar Terlambat:*")
                terlambatList.forEachIndexed { idx, (stu, rec) ->
                    appendLine("${idx + 1}. ${stu.fullName} (${rec.checkInTime} - +${rec.lateMinutes} mnt)")
                }
            }

            if (sakitList.isNotEmpty() || izinList.isNotEmpty()) {
                appendLine()
                appendLine("*Sakit / Izin:*")
                (sakitList + izinList).forEachIndexed { idx, (stu, rec) ->
                    val noteSuffix = if (rec.notes.isNotBlank()) " (${rec.notes})" else ""
                    appendLine("${idx + 1}. ${stu.fullName} - ${rec.statusEnum().label}$noteSuffix")
                }
            }

            if (alfaList.isNotEmpty()) {
                appendLine()
                appendLine("*Alfa / Belum Absen:*")
                alfaList.forEachIndexed { idx, stu ->
                    appendLine("${idx + 1}. ${stu.fullName} (${stu.nis})")
                }
            }
        }.trim()
    }

    fun sendViaWhatsApp(
        context: Context,
        phoneNumber: String,
        message: String
    ) {
        val normalized = normalizePhoneForWhatsApp(phoneNumber)
        val encoded = URLEncoder.encode(message, "UTF-8")

        if (normalized.isNotBlank()) {
            val uri = Uri.parse("https://wa.me/$normalized?text=$encoded")
            val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(waIntent)
                return
            } catch (_: Exception) {
            }
        }

        // Fallback to general share sheet if phone missing or browser/WA handler unavailable
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, "Kirim Rekap ke Wali Kelas").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (_: Exception) {
            copyToClipboard(context, message)
        }
    }

    fun copyToClipboard(context: Context, message: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Rekap AbsenKu", message))
        Toast.makeText(context, "Rekap absensi disalin ke clipboard", Toast.LENGTH_SHORT).show()
    }
}
