package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AbsenKu", appName)
    }

    @Test
    fun `snapshot json counts explicit and unrecorded alfa plus emits attendanceRaw`() {
        val s1 = com.example.data.model.Student(id = "s1", nis = "001", fullName = "Siswa Hadir", classId = "c1", className = "X A")
        val s2 = com.example.data.model.Student(id = "s2", nis = "002", fullName = "Siswa Alfa Eksplisit", classId = "c1", className = "X A")
        val s3 = com.example.data.model.Student(id = "s3", nis = "003", fullName = "Siswa Belum Tap", classId = "c1", className = "X A")
        val today = com.example.util.DateTimeUtils.todayDateKey()
        val yesterday = "2026-11-01"
        val recTodayHadir = com.example.data.model.AttendanceRecord(
            id = "${today}_s1", studentId = "s1", studentName = s1.fullName, nis = s1.nis,
            classId = "c1", className = "X A", dateKey = today,
            status = com.example.data.model.AttendanceStatus.HADIR.name,
            scanMethod = com.example.data.model.ScanMethod.RFID.name,
            checkInTime = "06:55:00"
        )
        val recTodayAlfa = com.example.data.model.AttendanceRecord(
            id = "${today}_s2", studentId = "s2", studentName = s2.fullName, nis = s2.nis,
            classId = "c1", className = "X A", dateKey = today,
            status = com.example.data.model.AttendanceStatus.ALFA.name,
            scanMethod = com.example.data.model.ScanMethod.MANUAL.name,
            checkInTime = ""
        )
        val recPast = com.example.data.model.AttendanceRecord(
            id = "${yesterday}_s3", studentId = "s3", studentName = s3.fullName, nis = s3.nis,
            classId = "c1", className = "X A", dateKey = yesterday,
            status = com.example.data.model.AttendanceStatus.SAKIT.name,
            scanMethod = com.example.data.model.ScanMethod.MANUAL.name,
            checkInTime = "08:00:00"
        )
        val nonHolidaySettings = com.example.data.model.SchoolSettings(saturdayHoliday = false, sundayHoliday = false)
        val snapJson = com.example.data.server.PcWebhookSyncClient.buildSnapshotJson(
            settings = nonHolidaySettings,
            classes = listOf(com.example.data.model.SchoolClass(id = "c1", name = "X A")),
            students = listOf(s1, s2, s3),
            attendance = listOf(recTodayHadir, recTodayAlfa, recPast),
            holidays = emptyList(),
            dailyRecaps = emptyList(),
            monthlyRecaps = emptyList()
        )
        val root = org.json.JSONObject(snapJson)
        assertEquals(2, root.getInt("alfa"))
        assertEquals(1, root.getInt("hadir"))
        assertEquals(3, root.getJSONArray("attendanceRaw").length())
    }
}
