package com.example.util

import android.content.Context
import android.content.Intent
import com.example.data.model.AttendanceRecord
import com.example.data.model.Student
import com.example.data.model.StudentRecapRow

object CsvExporter {
    fun buildDailyCsv(
        dateKey: String,
        students: List<Student>,
        records: List<AttendanceRecord>
    ): String {
        val byStudent = records.filter { it.dateKey == dateKey }.associateBy { it.studentId }
        return buildString {
            appendLine("Tanggal,NIS,Nama Siswa,Kelas,Status,Metode,Jam Masuk,Terlambat (Menit),Catatan")
            students.forEach { stu ->
                val rec = byStudent[stu.id]
                val status = rec?.status ?: "BELUM_ABSEN"
                val method = rec?.scanMethod ?: "-"
                val time = rec?.checkInTime ?: "-"
                val late = rec?.lateMinutes ?: 0
                val notes = rec?.notes?.replace("\"", "'")?.replace(",", ";") ?: ""
                appendLine("$dateKey,\"${stu.nis}\",\"${stu.fullName}\",\"${stu.className}\",$status,$method,$time,$late,\"$notes\"")
            }
        }
    }

    fun buildPeriodCsv(
        periodLabel: String,
        rows: List<StudentRecapRow>
    ): String {
        return buildString {
            appendLine("Periode,NIS,Nama Siswa,Kelas,Hadir,Terlambat,Total Menit Terlambat,Sakit,Izin,Alfa,Hari Efektif,Persentase (%)")
            rows.forEach { row ->
                appendLine(
                    "\"$periodLabel\",\"${row.student.nis}\",\"${row.student.fullName}\",\"${row.student.className}\"," +
                        "${row.hadir},${row.terlambat},${row.totalLateMinutes},${row.sakit},${row.izin},${row.alfa}," +
                        "${row.totalEffectiveDays},${row.attendancePercentage}%"
                )
            }
        }
    }

    fun shareCsvText(context: Context, title: String, csvContent: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, csvContent)
        }
        context.startActivity(
            Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}
