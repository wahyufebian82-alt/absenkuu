package com.example.data.server

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DailyRecapSummary
import com.example.data.model.Holiday
import com.example.data.model.MonthlyRecapSummary
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.util.DateTimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemotePcCommand(
    val id: String,
    val action: String,
    val payload: JSONObject
)

class PcWebhookSyncClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private val cameraClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .writeTimeout(2, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun pushAttendance(
        serverUrl: String,
        apiKey: String,
        schoolName: String,
        record: AttendanceRecord
    ): Result<String> = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("URL Server PC kosong"))
        try {
            val payload = JSONObject().apply {
                put("event", "attendance_scan")
                put("schoolName", schoolName)
                put("studentId", record.studentId)
                put("nis", record.nis)
                put("studentName", record.studentName)
                put("classId", record.classId)
                put("className", record.className)
                put("dateKey", record.dateKey)
                put("status", record.status)
                put("scanMethod", record.scanMethod)
                put("checkInTime", record.checkInTime)
                put("lateMinutes", record.lateMinutes)
                put("notes", record.notes)
                put("afterBreakCheckInTime", record.afterBreakCheckInTime)
                put("afterBreakStatus", record.afterBreakStatus)
                put("afterBreakLateMinutes", record.afterBreakLateMinutes)
                put("afterBreakScanMethod", record.afterBreakScanMethod)
            }.toString()

            postJson(serverUrl, apiKey, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushFullSnapshot(
        serverUrl: String,
        apiKey: String,
        settings: SchoolSettings,
        classes: List<SchoolClass>,
        students: List<Student>,
        attendance: List<AttendanceRecord>,
        holidays: List<Holiday>,
        dailyRecaps: List<DailyRecapSummary>,
        monthlyRecaps: List<MonthlyRecapSummary>,
        ackCommandIds: List<String> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("URL Server PC kosong"))
        try {
            val payload = buildSnapshotJson(
                settings = settings,
                classes = classes,
                students = students,
                attendance = attendance,
                holidays = holidays,
                dailyRecaps = dailyRecaps,
                monthlyRecaps = monthlyRecaps,
                ackCommandIds = ackCommandIds
            )
            postJson(serverUrl, apiKey, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pushCameraFrame(
        serverUrl: String,
        apiKey: String,
        jpegBytes: ByteArray,
        faceDetected: Boolean,
        faceStatusText: String,
        faceConfidence: Int = 0,
        boxLeft: Float = -1f,
        boxTop: Float = -1f,
        boxRight: Float = -1f,
        boxBottom: Float = -1f,
        lastMatchName: String = "",
        lastMatchScore: Int = -1,
        lastMatchPassed: Boolean? = null,
        lastMatchMessage: String = "",
        lastMatchAtMs: Long = 0L
    ): Result<String> = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank() || jpegBytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Frame atau URL kosong"))
        }
        try {
            val payload = JSONObject().apply {
                put("event", "camera_frame")
                put("frameBase64", Base64.encodeToString(jpegBytes, Base64.NO_WRAP))
                put("faceDetected", faceDetected)
                put("confidence", faceConfidence)
                put("message", faceStatusText)
                put("boxLeft", boxLeft.toDouble())
                put("boxTop", boxTop.toDouble())
                put("boxRight", boxRight.toDouble())
                put("boxBottom", boxBottom.toDouble())
                if (lastMatchName.isNotBlank()) put("lastMatchName", lastMatchName)
                if (lastMatchScore >= 0) put("lastMatchScore", lastMatchScore)
                if (lastMatchPassed != null) put("lastMatchPassed", lastMatchPassed)
                if (lastMatchMessage.isNotBlank()) put("lastMatchMessage", lastMatchMessage)
                if (lastMatchAtMs > 0L) put("lastMatchAtMs", lastMatchAtMs)
                put("timestamp", System.currentTimeMillis())
            }.toString()
            val reqBuilder = Request.Builder()
                .url(serverUrl.trim())
                .post(payload.toRequestBody(jsonMediaType))
                .addHeader("Content-Type", "application/json")
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            }
            cameraClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) Result.success("OK")
                else Result.failure(IllegalStateException("HTTP ${resp.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun buildSnapshotJson(
            settings: SchoolSettings,
            classes: List<SchoolClass>,
            students: List<Student>,
            attendance: List<AttendanceRecord>,
            holidays: List<Holiday>,
            dailyRecaps: List<DailyRecapSummary>,
            monthlyRecaps: List<MonthlyRecapSummary>,
            ackCommandIds: List<String> = emptyList()
        ): String {
            val today = DateTimeUtils.todayDateKey()
            val activeStudents = students.filter { it.active }
            val todayLogs = attendance.filter { it.dateKey == today }
            val byStudent = todayLogs.associateBy { it.studentId }
            val holiday = DateTimeUtils.findHolidayForDate(today, holidays, settings)

            val settingsJson = JSONObject().apply {
                put("schoolName", settings.schoolName)
                put("startHour", settings.startHour)
                put("startMinute", settings.startMinute)
                put("lateToleranceMinutes", settings.lateToleranceMinutes)
                put("fridayHoliday", settings.fridayHoliday)
                put("saturdayHoliday", settings.saturdayHoliday)
                put("sundayHoliday", settings.sundayHoliday)
                put("breakAttendanceEnabled", settings.breakAttendanceEnabled)
                put("breakReturnHour", settings.breakReturnHour)
                put("breakReturnMinute", settings.breakReturnMinute)
                put("breakToleranceMinutes", settings.breakToleranceMinutes)
                put("faceIdEnabled", settings.faceIdEnabled)
                put("faceMatchThreshold", settings.faceMatchThreshold)
            }

            val classesArr = JSONArray().apply {
                classes.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("gradeLevel", c.gradeLevel)
                            put("homeroomTeacher", c.homeroomTeacher)
                            put("homeroomWhatsapp", c.homeroomWhatsapp)
                        }
                    )
                }
            }

            var hadirCount = 0
            var terlambatCount = 0
            var sakitCount = 0
            var izinCount = 0
            var alfaCount = 0

            val studentsArr = JSONArray().apply {
                activeStudents.forEach { stu ->
                    val rec = byStudent[stu.id]
                    when (rec?.statusEnum()) {
                        AttendanceStatus.HADIR -> hadirCount++
                        AttendanceStatus.TERLAMBAT -> terlambatCount++
                        AttendanceStatus.SAKIT -> sakitCount++
                        AttendanceStatus.IZIN -> izinCount++
                        AttendanceStatus.ALFA, null -> if (holiday == null) alfaCount++
                    }
                    put(
                        JSONObject().apply {
                            put("id", stu.id)
                            put("nis", stu.nis)
                            put("fullName", stu.fullName)
                            put("classId", stu.classId)
                            put("className", stu.className)
                            put("rfidUid", stu.rfidUid)
                            put("qrCode", stu.qrCode)
                            put("parentPhone", stu.parentPhone)
                            put("faceEnrolled", stu.hasEnrolledFace())
                            put("facePhotoBase64", stu.facePhotoBase64)
                            put("faceEnrolledAt", stu.faceEnrolledAt)
                            put("status", rec?.status ?: if (holiday != null) "LIBUR" else "ALFA")
                            put("scanMethod", rec?.scanMethod ?: "-")
                            put("checkInTime", rec?.checkInTime ?: "")
                            put("lateMinutes", rec?.lateMinutes ?: 0)
                            put("notes", rec?.notes ?: "")
                            put("afterBreakCheckInTime", rec?.afterBreakCheckInTime ?: "")
                            put("afterBreakStatus", rec?.afterBreakStatus ?: "")
                            put("afterBreakLateMinutes", rec?.afterBreakLateMinutes ?: 0)
                            put("afterBreakScanMethod", rec?.afterBreakScanMethod ?: "")
                        }
                    )
                }
            }

            val attendanceRawArr = JSONArray().apply {
                attendance
                    .sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenByDescending { it.checkInTime })
                    .take(5000)
                    .forEach { r ->
                        put(
                            JSONObject().apply {
                                put("id", r.id)
                                put("studentId", r.studentId)
                                put("studentName", r.studentName)
                                put("nis", r.nis)
                                put("classId", r.classId)
                                put("className", r.className)
                                put("dateKey", r.dateKey)
                                put("status", r.status)
                                put("scanMethod", r.scanMethod)
                                put("checkInTime", r.checkInTime)
                                put("lateMinutes", r.lateMinutes)
                                put("notes", r.notes)
                                put("afterBreakCheckInTime", r.afterBreakCheckInTime)
                                put("afterBreakStatus", r.afterBreakStatus)
                                put("afterBreakLateMinutes", r.afterBreakLateMinutes)
                                put("afterBreakScanMethod", r.afterBreakScanMethod)
                            }
                        )
                    }
            }

            val holidaysArr = JSONArray().apply {
                holidays.forEach { h ->
                    put(
                        JSONObject().apply {
                            put("id", h.id)
                            put("dateKey", h.dateKey)
                            put("title", h.title)
                            put("category", h.category)
                            put("categoryLabel", h.categoryEnum().label)
                        }
                    )
                }
            }

            val dailyRecapsArr = JSONArray().apply {
                dailyRecaps.take(30).forEach { dr ->
                    put(
                        JSONObject().apply {
                            put("dateKey", dr.dateKey)
                            put("totalStudents", dr.totalStudents)
                            put("hadirCount", dr.hadirCount)
                            put("terlambatCount", dr.terlambatCount)
                            put("sakitCount", dr.sakitCount)
                            put("izinCount", dr.izinCount)
                            put("alfaCount", dr.alfaCount)
                            put("totalLateMinutes", dr.totalLateMinutes)
                            put("holidayTitle", dr.holidayTitle)
                            put("attendanceRate", dr.attendanceRate)
                        }
                    )
                }
            }

            val monthlyRecapsArr = JSONArray().apply {
                monthlyRecaps.take(12).forEach { mr ->
                    put(
                        JSONObject().apply {
                            put("monthKey", mr.monthKey)
                            put("effectiveDays", mr.effectiveDays)
                            put("totalStudents", mr.totalStudents)
                            put("hadirCount", mr.hadirCount)
                            put("terlambatCount", mr.terlambatCount)
                            put("sakitCount", mr.sakitCount)
                            put("izinCount", mr.izinCount)
                            put("alfaCount", mr.alfaCount)
                            put("totalLateMinutes", mr.totalLateMinutes)
                            put("attendanceRate", mr.attendanceRate)
                        }
                    )
                }
            }

            return JSONObject().apply {
                put("event", "full_snapshot")
                put("schoolName", settings.schoolName)
                put("dateKey", today)
                put("holiday", holiday ?: JSONObject.NULL)
                put("totalStudents", activeStudents.size)
                put("hadir", hadirCount)
                put("terlambat", terlambatCount)
                put("sakit", sakitCount)
                put("izin", izinCount)
                put("alfa", alfaCount)
                put("settings", settingsJson)
                put("classes", classesArr)
                put("students", studentsArr)
                put("attendanceRaw", attendanceRawArr)
                put("holidays", holidaysArr)
                put("dailyRecaps", dailyRecapsArr)
                put("monthlyRecaps", monthlyRecapsArr)
                put("ackCommandIds", JSONArray(ackCommandIds))
            }.toString()
        }
    }

    suspend fun pullRemoteCommands(serverUrl: String, apiKey: String): Result<List<RemotePcCommand>> =
        withContext(Dispatchers.IO) {
            if (serverUrl.isBlank()) return@withContext Result.success(emptyList())
            try {
                val targetUrl = buildCommandsUrl(serverUrl.trim())
                val reqBuilder = Request.Builder().url(targetUrl).get()
                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                    }
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isBlank() || !bodyStr.trimStart().startsWith("{")) {
                        return@withContext Result.success(emptyList())
                    }
                    val root = JSONObject(bodyStr)
                    val arr = root.optJSONArray("commands") ?: return@withContext Result.success(emptyList())
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val id = obj.optString("id", "").trim()
                            val action = obj.optString("action", "").trim().uppercase()
                            val payload = obj.optJSONObject("payload") ?: JSONObject()
                            if (id.isNotEmpty() && action.isNotEmpty()) {
                                add(RemotePcCommand(id = id, action = action, payload = payload))
                            }
                        }
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun ackCommands(
        serverUrl: String,
        apiKey: String,
        commandIds: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank() || commandIds.isEmpty()) return@withContext Result.success("OK")
        try {
            val payload = JSONObject().apply {
                put("event", "ack_commands")
                put("commandIds", JSONArray(commandIds))
            }.toString()
            postJson(serverUrl, apiKey, payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testConnection(serverUrl: String, apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (serverUrl.isBlank()) return@withContext Result.failure(IllegalArgumentException("URL Server PC belum diisi"))
        try {
            val start = System.currentTimeMillis()
            val reqBuilder = Request.Builder().url(serverUrl.trim()).get()
            if (apiKey.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                Result.success("Terhubung (${resp.code}, ${elapsed}ms)")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun postJson(serverUrl: String, apiKey: String, jsonBody: String): Result<String> {
        val reqBuilder = Request.Builder()
            .url(serverUrl.trim())
            .post(jsonBody.toRequestBody(jsonMediaType))
            .addHeader("Content-Type", "application/json")
        if (apiKey.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            return if (resp.isSuccessful) {
                Result.success("HTTP ${resp.code} OK")
            } else {
                Result.failure(IllegalStateException("Server merespons HTTP ${resp.code}"))
            }
        }
    }

    private fun buildCommandsUrl(rawUrl: String): String {
        return if ("?" in rawUrl) "$rawUrl&mode=commands" else "$rawUrl?mode=commands"
    }
}
