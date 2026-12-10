package com.example.data.server

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.DailyRecapSummary
import com.example.data.model.Holiday
import com.example.data.model.HolidayCategory
import com.example.data.model.LanServerStatus
import com.example.data.model.MonthlyRecapSummary
import com.example.data.model.ScanMethod
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.data.model.StudentRecapRow
import com.example.data.model.UsbReaderStatus
import com.example.util.DateTimeUtils
import com.example.util.ExcelRecapExporter
import com.example.util.ImportedStudentRow
import com.example.util.PcPreConfig
import com.example.util.PcPwaHtmlBuilder
import com.example.util.PcServerBundleGenerator
import com.example.util.QrCodeUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicReference

/**
 * Embedded real-time HTTP/1.1 LAN server & two-way PC Control Panel.
 * Any PC/laptop browser on the same Wi-Fi network can view live attendance,
 * input RFID/QR scans from a PC reader, edit student statuses, configure
 * schedule & holidays, add students, print QR cards, export CSVs, and
 * trigger Cloud Firestore recap synchronization.
 */
class LocalLanServerManager {

    interface PcControlBridge {
        suspend fun onScanFromPc(
            code: String,
            method: ScanMethod,
            allowOnHoliday: Boolean,
            session: AttendanceSession = AttendanceSession.MORNING
        ): Pair<Boolean, String>

        suspend fun onManualAttendanceFromPc(
            studentId: String,
            dateKey: String,
            status: AttendanceStatus,
            lateMinutes: Int,
            notes: String,
            session: AttendanceSession = AttendanceSession.MORNING
        ): Pair<Boolean, String>

        suspend fun onSaveSettingsFromPc(
            schoolName: String,
            startHour: Int,
            startMinute: Int,
            lateToleranceMinutes: Int,
            fridayHoliday: Boolean,
            saturdayHoliday: Boolean,
            sundayHoliday: Boolean,
            breakAttendanceEnabled: Boolean = true,
            breakReturnHour: Int = 10,
            breakReturnMinute: Int = 15,
            breakToleranceMinutes: Int = 10,
            faceIdEnabled: Boolean = false,
            faceMatchThreshold: Int = 30
        ): Pair<Boolean, String>

        suspend fun onAddHolidayFromPc(
            dateKey: String,
            title: String,
            category: HolidayCategory
        ): Pair<Boolean, String>

        suspend fun onDeleteHolidayFromPc(holidayId: String): Pair<Boolean, String>

        suspend fun onAddStudentFromPc(
            nis: String,
            fullName: String,
            className: String,
            rfidUid: String,
            parentPhone: String,
            homeroomTeacher: String = "",
            facePhotoBase64: String = ""
        ): Pair<Boolean, String>

        suspend fun onUpdateStudentFaceFromPc(
            studentId: String,
            facePhotoBase64: String
        ): Pair<Boolean, String>

        suspend fun onImportStudentsFromPc(
            rows: List<ImportedStudentRow>,
            autoGenerateRfid: Boolean = true
        ): Pair<Boolean, String>

        suspend fun onSyncCloudRecapFromPc(dateKey: String): Pair<Boolean, String>

        suspend fun onBulkClassStatusFromPc(
            classId: String,
            className: String,
            dateKey: String,
            status: AttendanceStatus,
            session: AttendanceSession = AttendanceSession.MORNING,
            notes: String = ""
        ): Pair<Boolean, String>

        suspend fun onFormatStudentsFromPc(
            clearAttendance: Boolean = true,
            clearClasses: Boolean = false
        ): Pair<Boolean, String>
    }

    private val _status = MutableStateFlow(LanServerStatus())
    val status: StateFlow<LanServerStatus> = _status.asStateFlow()

    private val snapshotRef = AtomicReference(ServerSnapshot())
    private val preConfigRef = AtomicReference(PcPreConfig())
    private val liveFrameRef = AtomicReference(LiveCameraFrame())
    private val latestVerdictRef = AtomicReference(FaceVerdictInfo())
    @Volatile
    private var controlBridge: PcControlBridge? = null
    @Volatile
    private var pcApiKey: String = ""
    @Volatile
    private var hostUsbStatus = UsbReaderStatus()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    data class FaceVerdictInfo(
        val studentName: String = "",
        val scorePercent: Int = -1,
        val passed: Boolean? = null,
        val message: String = "",
        val timestampMs: Long = 0L
    )

    data class LiveCameraFrame(
        val jpegBytes: ByteArray = ByteArray(0),
        val updatedAtMs: Long = 0L,
        val faceDetected: Boolean = false,
        val confidence: Int = 0,
        val statusText: String = "Kamera siap",
        val boxLeft: Float = -1f,
        val boxTop: Float = -1f,
        val boxRight: Float = -1f,
        val boxBottom: Float = -1f
    )

    data class ServerSnapshot(
        val settings: SchoolSettings = SchoolSettings(),
        val classes: List<SchoolClass> = emptyList(),
        val students: List<Student> = emptyList(),
        val attendance: List<AttendanceRecord> = emptyList(),
        val holidays: List<Holiday> = emptyList(),
        val dailyRecaps: List<DailyRecapSummary> = emptyList(),
        val monthlyRecaps: List<MonthlyRecapSummary> = emptyList()
    )

    fun setControlBridge(bridge: PcControlBridge?) {
        controlBridge = bridge
    }

    fun setPcApiKey(apiKey: String) {
        pcApiKey = apiKey
    }

    fun setPreConfig(config: PcPreConfig) {
        preConfigRef.set(config)
    }

    fun updateHostUsbStatus(status: UsbReaderStatus) {
        hostUsbStatus = status
    }

    fun updateFaceVerdict(
        studentName: String,
        scorePercent: Int,
        passed: Boolean,
        message: String
    ) {
        latestVerdictRef.set(
            FaceVerdictInfo(
                studentName = studentName,
                scorePercent = scorePercent,
                passed = passed,
                message = message,
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    fun updateLiveCameraFrame(
        jpegBytes: ByteArray,
        faceDetected: Boolean,
        statusText: String,
        confidence: Int = 0,
        boxLeft: Float = -1f,
        boxTop: Float = -1f,
        boxRight: Float = -1f,
        boxBottom: Float = -1f
    ) {
        if (jpegBytes.isEmpty()) return
        liveFrameRef.set(
            LiveCameraFrame(
                jpegBytes = jpegBytes,
                updatedAtMs = System.currentTimeMillis(),
                faceDetected = faceDetected,
                confidence = confidence.coerceIn(0, 100),
                statusText = statusText,
                boxLeft = boxLeft,
                boxTop = boxTop,
                boxRight = boxRight,
                boxBottom = boxBottom
            )
        )
    }

    fun updateSnapshot(
        settings: SchoolSettings,
        classes: List<SchoolClass>,
        students: List<Student>,
        attendance: List<AttendanceRecord>,
        holidays: List<Holiday>,
        dailyRecaps: List<DailyRecapSummary>,
        monthlyRecaps: List<MonthlyRecapSummary>
    ) {
        snapshotRef.set(
            ServerSnapshot(
                settings = settings,
                classes = classes,
                students = students,
                attendance = attendance,
                holidays = holidays,
                dailyRecaps = dailyRecaps,
                monthlyRecaps = monthlyRecaps
            )
        )
    }

    fun start(scope: CoroutineScope, port: Int = 8088) {
        if (acceptJob?.isActive == true && _status.value.port == port) return
        stop()
        acceptJob = scope.launch(Dispatchers.IO) {
            val allIps = resolveLocalIpAddresses()
            val primaryIp = allIps.firstOrNull().orEmpty()
            val allUrls = allIps.map { "http://$it:$port" }
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                _status.update {
                    it.copy(
                        running = true,
                        ipAddress = primaryIp,
                        port = port,
                        allUrls = allUrls,
                        lastError = null
                    )
                }
                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            } catch (e: Exception) {
                Log.w("LocalLanServer", "Server socket error: ${e.message}")
                _status.update {
                    it.copy(
                        running = false,
                        ipAddress = primaryIp,
                        port = port,
                        allUrls = allUrls,
                        lastError = e.localizedMessage ?: "Gagal membuka port $port"
                    )
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        _status.update { it.copy(running = false, ipAddress = "", allUrls = emptyList()) }
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val queryParams: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: InputStream): HttpRequest? {
        val headerBuffer = ByteArrayOutputStream()
        var matched = 0
        while (headerBuffer.size() < 16384) {
            val b = input.read()
            if (b == -1) break
            headerBuffer.write(b)
            matched = when (matched) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) 4 else 0
                else -> 0
            }
            if (matched == 4) break
        }
        if (headerBuffer.size() == 0) return null

        val headerText = headerBuffer.toString("UTF-8")
        val lines = headerText.split("\r\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        if (requestLine.isEmpty()) return null

        val parts = requestLine.split(" ")
        val method = parts.getOrNull(0)?.uppercase() ?: "GET"
        val rawTarget = parts.getOrNull(1) ?: "/"
        val path = rawTarget.substringBefore("?")
        val queryString = rawTarget.substringAfter("?", "")
        val queryParams = parseQueryParams(queryString)

        var contentLength = 0
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase()
                val value = line.substring(idx + 1).trim()
                if (key == "content-length") {
                    contentLength = value.toIntOrNull()?.coerceIn(0, 1048576) ?: 0
                }
            }
        }

        val body = if (contentLength > 0) {
            val bodyBytes = ByteArray(contentLength)
            var totalRead = 0
            while (totalRead < contentLength) {
                val read = input.read(bodyBytes, totalRead, contentLength - totalRead)
                if (read == -1) break
                totalRead += read
            }
            String(bodyBytes, 0, totalRead, Charsets.UTF_8)
        } else {
            ""
        }

        return HttpRequest(method = method, path = path, queryParams = queryParams, body = body)
    }

    private fun parseQueryParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private suspend fun handleClient(client: Socket) {
        client.use { sock ->
            try {
                sock.soTimeout = 8000
                val req = readHttpRequest(sock.getInputStream()) ?: return
                val out = sock.getOutputStream()

                if (req.method == "OPTIONS") {
                    writeResponse(out, "204 No Content", "text/plain; charset=utf-8", "")
                    return
                }

                when (req.path) {
                    "/api/attendance" -> {
                        val dateKey = req.queryParams["date"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey()
                        val json = buildJsonPayload(dateKey)
                        writeResponse(out, "200 OK", "application/json; charset=utf-8", json)
                    }

                    "/api/usb-devices" -> {
                        val u = hostUsbStatus
                        val summary = when {
                            u.connected -> "${u.deviceName.ifBlank { "USB QR/RFID" }} (${u.modeLabel})"
                            u.awaitingPermission -> "Menunggu izin USB di HP (${u.deviceName.ifBlank { "USB Reader" }})"
                            else -> "Tidak ada USB QR/RFID OTG terpasang di HP"
                        }
                        val devicesArr = JSONArray()
                        if (u.connected || u.awaitingPermission || u.deviceName.isNotBlank()) {
                            devicesArr.put(
                                JSONObject().apply {
                                    put("name", u.deviceName.ifBlank { "USB QR / RFID" })
                                    put("mode", u.modeLabel)
                                    put("connected", u.connected)
                                    put("awaitingPermission", u.awaitingPermission)
                                }
                            )
                        }
                        val payload = JSONObject().apply {
                            put("ok", true)
                            put("host", "ANDROID_HP")
                            put("connected", u.connected)
                            put("awaitingPermission", u.awaitingPermission)
                            put("count", devicesArr.length())
                            put("summary", summary)
                            put("devices", devicesArr)
                        }.toString()
                        writeResponse(out, "200 OK", "application/json; charset=utf-8", payload)
                    }

                    "/api/camera/frame.jpg" -> {
                        val frame = liveFrameRef.get()
                        val ageMs = System.currentTimeMillis() - frame.updatedAtMs
                        if (frame.jpegBytes.isNotEmpty() && ageMs in 0L..20_000L) {
                            writeBinaryResponse(out, "200 OK", "image/jpeg", frame.jpegBytes)
                        } else {
                            val err = JSONObject().put("ok", false).put("message", "Kamera belum aktif").toString()
                            writeResponse(out, "404 Not Found", "application/json; charset=utf-8", err)
                        }
                    }

                    "/api/camera/status" -> {
                        val frame = liveFrameRef.get()
                        val verdict = latestVerdictRef.get()
                        val ageMs = if (frame.updatedAtMs > 0L) (System.currentTimeMillis() - frame.updatedAtMs).coerceAtLeast(0L) else -1L
                        val hasFresh = frame.jpegBytes.isNotEmpty() && ageMs in 0L..20_000L
                        val camJson = JSONObject().apply {
                            put("ok", true)
                            put("hasFrame", hasFresh)
                            put("ageMs", ageMs)
                            put("faceDetected", hasFresh && frame.faceDetected)
                            put("confidence", if (hasFresh) frame.confidence else 0)
                            put("boxLeft", if (hasFresh) frame.boxLeft.toDouble() else -1.0)
                            put("boxTop", if (hasFresh) frame.boxTop.toDouble() else -1.0)
                            put("boxRight", if (hasFresh) frame.boxRight.toDouble() else -1.0)
                            put("boxBottom", if (hasFresh) frame.boxBottom.toDouble() else -1.0)
                            put("lastMatchName", verdict.studentName)
                            put("lastMatchScore", verdict.scorePercent)
                            if (verdict.passed != null) put("lastMatchPassed", verdict.passed)
                            put("lastMatchMessage", verdict.message)
                            put("lastMatchAtMs", verdict.timestampMs)
                            put("statusText", if (hasFresh) frame.statusText else "Buka menu Scan di HP / hubungkan kamera USB")
                        }.toString()
                        writeResponse(out, "200 OK", "application/json; charset=utf-8", camJson)
                    }

                    "/api/camera/stream" -> {
                        writeMjpegStreamResponse(out, sock)
                    }

                    "/api/export.xlsx" -> {
                        val dateKey = req.queryParams["date"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey()
                        val xlsxBytes = buildDailyExcelPayload(dateKey)
                        writeBinaryResponse(
                            out,
                            "200 OK",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            xlsxBytes,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"Rekap_Harian_$dateKey.xlsx\"")
                        )
                    }

                    "/api/export-weekly.xlsx" -> {
                        val dateKey = req.queryParams["date"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey()
                        val xlsxBytes = buildWeeklyExcelPayload(dateKey)
                        writeBinaryResponse(
                            out,
                            "200 OK",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            xlsxBytes,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"Rekap_Mingguan_$dateKey.xlsx\"")
                        )
                    }

                    "/api/export-monthly.xlsx" -> {
                        val monthKey = req.queryParams["month"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey().take(7)
                        val xlsxBytes = buildMonthlyExcelPayload(monthKey)
                        writeBinaryResponse(
                            out,
                            "200 OK",
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                            xlsxBytes,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"Rekap_Bulanan_$monthKey.xlsx\"")
                        )
                    }

                    "/api/export.csv" -> {
                        val dateKey = req.queryParams["date"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey()
                        val csv = "\uFEFF" + buildDailyCsvPayload(dateKey)
                        writeResponse(
                            out,
                            "200 OK",
                            "text/csv; charset=utf-8",
                            csv,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"absenku_harian_$dateKey.csv\"")
                        )
                    }

                    "/api/export-weekly.csv" -> {
                        val dateKey = req.queryParams["date"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey()
                        val csv = "\uFEFF" + buildWeeklyCsvPayload(dateKey)
                        writeResponse(
                            out,
                            "200 OK",
                            "text/csv; charset=utf-8",
                            csv,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"absenku_mingguan_$dateKey.csv\"")
                        )
                    }

                    "/api/export-monthly.csv" -> {
                        val monthKey = req.queryParams["month"]?.takeIf {
                            it.matches(Regex("^20[0-9]{2}-[0-1][0-9]$"))
                        } ?: DateTimeUtils.todayDateKey().take(7)
                        val csv = "\uFEFF" + buildMonthlyCsvPayload(monthKey)
                        writeResponse(
                            out,
                            "200 OK",
                            "text/csv; charset=utf-8",
                            csv,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"absenku_bulanan_$monthKey.csv\"")
                        )
                    }

                    "/print-qr" -> {
                        val classFilter = req.queryParams["classId"]
                        val html = buildPrintQrHtml(classFilter)
                        writeResponse(out, "200 OK", "text/html; charset=utf-8", html)
                    }

                    "/manifest.webmanifest" -> {
                        val school = snapshotRef.get().settings.schoolName
                        val manifest = PcServerBundleGenerator.buildPwaManifestJson(school)
                        writeResponse(out, "200 OK", "application/manifest+json; charset=utf-8", manifest)
                    }

                    "/icon.svg" -> {
                        val svg = PcServerBundleGenerator.buildPwaIconSvg()
                        writeResponse(out, "200 OK", "image/svg+xml; charset=utf-8", svg)
                    }

                    "/sw.js" -> {
                        val sw = PcServerBundleGenerator.buildPwaServiceWorkerJs()
                        writeResponse(out, "200 OK", "application/javascript; charset=utf-8", sw)
                    }

                    "/absenku-config.js" -> {
                        val cfgJs = PcPwaHtmlBuilder.buildPreConfigJs(preConfigRef.get())
                        writeResponse(out, "200 OK", "application/javascript; charset=utf-8", cfgJs)
                    }

                    "/download/AbsenKu-Web-Hosting-PWA.zip" -> {
                        val zipBytes = PcServerBundleGenerator.buildWebHostingZipBytes(preConfigRef.get())
                        writeBinaryResponse(
                            out,
                            "200 OK",
                            "application/zip",
                            zipBytes,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"AbsenKu-Web-Hosting-PWA.zip\"")
                        )
                    }

                    "/download/AbsenKu-Server-PC-Desktop.zip" -> {
                        val preCfg = preConfigRef.get()
                        val zipBytes = PcServerBundleGenerator.buildWindowsDesktopAppZipBytes(
                            defaultApiKey = pcApiKey,
                            schoolName = snapshotRef.get().settings.schoolName,
                            preConfig = preCfg
                        )
                        writeBinaryResponse(
                            out,
                            "200 OK",
                            "application/zip",
                            zipBytes,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"AbsenKu-Server-PC-Desktop.zip\"")
                        )
                    }

                    "/download/AbsenKu-Server-PC-Setup.bat" -> {
                        val bat = PcServerBundleGenerator.buildWindowsAppInstallerBat(pcApiKey, preConfigRef.get())
                        writeResponse(
                            out,
                            "200 OK",
                            "application/octet-stream",
                            bat,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"AbsenKu-Server-PC-Setup.bat\"")
                        )
                    }

                    "/download/AbsenKu-Server-PC-MacLinux.sh" -> {
                        val sh = PcServerBundleGenerator.buildMacLinuxAppInstallerSh(pcApiKey, preConfigRef.get())
                        writeResponse(
                            out,
                            "200 OK",
                            "application/x-sh; charset=utf-8",
                            sh,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"AbsenKu-Server-PC-MacLinux.sh\"")
                        )
                    }

                    "/download/absenku-pc-server.js" -> {
                        val js = PcServerBundleGenerator.buildNodePcServerScript(pcApiKey, preConfigRef.get())
                        writeResponse(
                            out,
                            "200 OK",
                            "application/javascript; charset=utf-8",
                            js,
                            extraHeaders = mapOf("Content-Disposition" to "attachment; filename=\"absenku-pc-server.js\"")
                        )
                    }

                    "/api/scan" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val rawCode = json.optString("code", "").trim()
                        val code = com.example.util.UsbRfidParser.stripAimSymbologyPrefix(rawCode)
                        val method = ScanMethod.fromRaw(json.optString("method", "RFID"))
                        val allowOnHoliday = json.optBoolean("allowOnHoliday", false)
                        val session = AttendanceSession.fromRaw(json.optString("session", "MORNING"))
                        bridge.onScanFromPc(code, method, allowOnHoliday, session)
                    }

                    "/api/attendance/manual" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val studentId = json.optString("studentId", "").trim()
                        val dateKey = json.optString("dateKey", DateTimeUtils.todayDateKey()).trim()
                        val status = AttendanceStatus.fromRaw(json.optString("status", "HADIR"))
                        val lateMinutes = json.optInt("lateMinutes", if (status == AttendanceStatus.TERLAMBAT) 10 else 0)
                        val notes = json.optString("notes", "")
                        val session = AttendanceSession.fromRaw(json.optString("session", "MORNING"))
                        bridge.onManualAttendanceFromPc(studentId, dateKey, status, lateMinutes, notes, session)
                    }

                    "/api/settings" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val snapSettings = snapshotRef.get().settings
                        val schoolName = json.optString("schoolName", "").trim()
                        val startHour = json.optInt("startHour", snapSettings.startHour)
                        val startMinute = json.optInt("startMinute", snapSettings.startMinute)
                        val tolerance = json.optInt("lateToleranceMinutes", snapSettings.lateToleranceMinutes)
                        val fri = json.optBoolean("fridayHoliday", snapSettings.fridayHoliday)
                        val sat = json.optBoolean("saturdayHoliday", snapSettings.saturdayHoliday)
                        val sun = json.optBoolean("sundayHoliday", snapSettings.sundayHoliday)
                        val brkEnabled = json.optBoolean("breakAttendanceEnabled", snapSettings.breakAttendanceEnabled)
                        val brkHour = json.optInt("breakReturnHour", snapSettings.breakReturnHour)
                        val brkMin = json.optInt("breakReturnMinute", snapSettings.breakReturnMinute)
                        val brkTol = json.optInt("breakToleranceMinutes", snapSettings.breakToleranceMinutes)
                        val faceEnabled = json.optBoolean("faceIdEnabled", snapSettings.faceIdEnabled)
                        val faceThresh = json.optInt("faceMatchThreshold", snapSettings.faceMatchThreshold).coerceIn(30, 95)
                        bridge.onSaveSettingsFromPc(
                            schoolName = schoolName,
                            startHour = startHour,
                            startMinute = startMinute,
                            lateToleranceMinutes = tolerance,
                            fridayHoliday = fri,
                            saturdayHoliday = sat,
                            sundayHoliday = sun,
                            breakAttendanceEnabled = brkEnabled,
                            breakReturnHour = brkHour,
                            breakReturnMinute = brkMin,
                            breakToleranceMinutes = brkTol,
                            faceIdEnabled = faceEnabled,
                            faceMatchThreshold = faceThresh
                        )
                    }

                    "/api/holidays" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val dateKey = json.optString("dateKey", "").trim()
                        val title = json.optString("title", "").trim()
                        val category = HolidayCategory.fromRaw(json.optString("category", "SEKOLAH"))
                        bridge.onAddHolidayFromPc(dateKey, title, category)
                    }

                    "/api/holidays/delete" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val holidayId = json.optString("id", "").trim()
                        bridge.onDeleteHolidayFromPc(holidayId)
                    }

                    "/api/students" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val nis = json.optString("nis", "").trim()
                        val fullName = json.optString("fullName", "").trim()
                        val className = json.optString("className", "").trim()
                        val rfidUid = json.optString("rfidUid", "").trim()
                        val parentPhone = json.optString("parentPhone", "").trim()
                        val homeroomTeacher = json.optString("homeroomTeacher", "").trim()
                        val facePhotoBase64 = json.optString("facePhotoBase64", "").trim()
                        bridge.onAddStudentFromPc(
                            nis = nis,
                            fullName = fullName,
                            className = className,
                            rfidUid = rfidUid,
                            parentPhone = parentPhone,
                            homeroomTeacher = homeroomTeacher,
                            facePhotoBase64 = facePhotoBase64
                        )
                    }

                    "/api/students/face" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val studentId = json.optString("studentId", "").trim()
                        val facePhotoBase64 = json.optString("facePhotoBase64", "").trim()
                        bridge.onUpdateStudentFaceFromPc(studentId, facePhotoBase64)
                    }

                    "/api/students/import" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val arr = json.optJSONArray("rows") ?: JSONArray()
                        val autoRfid = json.optBoolean("autoGenerateRfid", true)
                        val rows = buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                val nis = item.optString("nis", "").trim()
                                val name = item.optString("fullName", "").trim()
                                if (nis.isNotEmpty() && name.isNotEmpty()) {
                                    add(
                                        ImportedStudentRow(
                                            nis = nis,
                                            fullName = name,
                                            className = item.optString("className", "").trim().ifEmpty { "Umum" },
                                            rfidUid = item.optString("rfidUid", "").trim(),
                                            qrCode = item.optString("qrCode", "").trim(),
                                            parentPhone = item.optString("parentPhone", "").trim(),
                                            homeroomTeacher = item.optString("homeroomTeacher", "").trim()
                                        )
                                    )
                                }
                            }
                        }
                        bridge.onImportStudentsFromPc(rows, autoRfid)
                    }

                    "/api/sync-recap" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val dateKey = json.optString("dateKey", DateTimeUtils.todayDateKey()).trim()
                        bridge.onSyncCloudRecapFromPc(dateKey)
                    }

                    "/api/attendance/bulk-class" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val classId = json.optString("classId", "").trim()
                        val className = json.optString("className", "").trim()
                        val dateKey = json.optString("dateKey", DateTimeUtils.todayDateKey()).trim()
                        val status = AttendanceStatus.fromRaw(json.optString("status", "HADIR"))
                        val session = AttendanceSession.fromRaw(json.optString("session", "MORNING"))
                        val notes = json.optString("notes", "")
                        bridge.onBulkClassStatusFromPc(classId, className, dateKey, status, session, notes)
                    }

                    "/api/students/format" -> handlePostJson(out, req) { json ->
                        val bridge = controlBridge ?: return@handlePostJson false to "Bridge kontrol belum siap."
                        val clearAttendance = json.optBoolean("clearAttendance", true)
                        val clearClasses = json.optBoolean("clearClasses", false)
                        bridge.onFormatStudentsFromPc(clearAttendance, clearClasses)
                    }

                    else -> {
                        val html = buildPcControlHtml()
                        writeResponse(out, "200 OK", "text/html; charset=utf-8", html)
                    }
                }
                _status.update { it.copy(requestsServed = it.requestsServed + 1) }
            } catch (e: Exception) {
                Log.w("LocalLanServer", "Client handling error: ${e.message}")
            }
        }
    }

    private suspend fun handlePostJson(
        out: OutputStream,
        req: HttpRequest,
        handler: suspend (JSONObject) -> Pair<Boolean, String>
    ) {
        if (req.method != "POST") {
            val err = JSONObject().put("ok", false).put("message", "Gunakan metode POST").toString()
            writeResponse(out, "405 Method Not Allowed", "application/json; charset=utf-8", err)
            return
        }
        val payload = try {
            if (req.body.isBlank()) JSONObject() else JSONObject(req.body)
        } catch (_: Exception) {
            val err = JSONObject().put("ok", false).put("message", "Format JSON tidak valid").toString()
            writeResponse(out, "400 Bad Request", "application/json; charset=utf-8", err)
            return
        }
        val (ok, msg) = handler(payload)
        val status = if (ok) "200 OK" else "400 Bad Request"
        val resJson = JSONObject().put("ok", ok).put("message", msg).toString()
        writeResponse(out, status, "application/json; charset=utf-8", resJson)
    }

    private fun writeResponse(
        out: OutputStream,
        status: String,
        contentType: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        writeBinaryResponse(out, status, contentType, body.toByteArray(Charsets.UTF_8), extraHeaders)
    }

    private fun writeBinaryResponse(
        out: OutputStream,
        status: String,
        contentType: String,
        bytes: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val headers = buildString {
            append("HTTP/1.1 $status\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun writeMjpegStreamResponse(out: OutputStream, sock: Socket) {
        val boundary = "absenkucam"
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Cache-Control: no-store, no-cache, must-revalidate\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.UTF_8))
        out.flush()

        var lastSentAt = -1L
        val deadlineMs = System.currentTimeMillis() + 25_000L
        while (acceptJob?.isActive == true && !sock.isClosed && System.currentTimeMillis() < deadlineMs) {
            val frame = liveFrameRef.get()
            val now = System.currentTimeMillis()
            val fresh = frame.jpegBytes.isNotEmpty() && (now - frame.updatedAtMs) in 0L..20_000L
            if (fresh && frame.updatedAtMs != lastSentAt) {
                val partHeader = "--$boundary\r\nContent-Type: image/jpeg\r\nContent-Length: ${frame.jpegBytes.size}\r\n\r\n"
                out.write(partHeader.toByteArray(Charsets.UTF_8))
                out.write(frame.jpegBytes)
                out.write("\r\n".toByteArray(Charsets.UTF_8))
                out.flush()
                lastSentAt = frame.updatedAtMs
            }
            try {
                Thread.sleep(220L)
            } catch (_: InterruptedException) {
                break
            }
        }
    }

    private fun buildJsonPayload(dateKey: String): String {
        val snap = snapshotRef.get()
        val activeStudents = snap.students.filter { it.active }
        val dayRecords = snap.attendance.filter { it.dateKey == dateKey }
        val byStudent = dayRecords.associateBy { it.studentId }
        val holiday = DateTimeUtils.findHolidayForDate(dateKey, snap.holidays, snap.settings)

        var hadir = 0
        var terlambat = 0
        var sakit = 0
        var izin = 0
        var alfa = 0
        activeStudents.forEach { stu ->
            when (byStudent[stu.id]?.statusEnum()) {
                AttendanceStatus.HADIR -> hadir++
                AttendanceStatus.TERLAMBAT -> terlambat++
                AttendanceStatus.SAKIT -> sakit++
                AttendanceStatus.IZIN -> izin++
                AttendanceStatus.ALFA, null -> if (holiday == null) alfa++
            }
        }

        val settingsJson = JSONObject().apply {
            put("schoolName", snap.settings.schoolName)
            put("startHour", snap.settings.startHour)
            put("startMinute", snap.settings.startMinute)
            put("lateToleranceMinutes", snap.settings.lateToleranceMinutes)
            put("fridayHoliday", snap.settings.fridayHoliday)
            put("saturdayHoliday", snap.settings.saturdayHoliday)
            put("sundayHoliday", snap.settings.sundayHoliday)
            put("breakAttendanceEnabled", snap.settings.breakAttendanceEnabled)
            put("breakReturnHour", snap.settings.breakReturnHour)
            put("breakReturnMinute", snap.settings.breakReturnMinute)
            put("breakToleranceMinutes", snap.settings.breakToleranceMinutes)
            put("faceIdEnabled", snap.settings.faceIdEnabled)
            put("faceMatchThreshold", snap.settings.faceMatchThreshold)
        }

        val classesArr = JSONArray()
        snap.classes.forEach { c ->
            classesArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("gradeLevel", c.gradeLevel)
                    put("homeroomTeacher", c.homeroomTeacher)
                    put("homeroomWhatsapp", c.homeroomWhatsapp)
                }
            )
        }

        val studentsArr = JSONArray()
        activeStudents.forEach { stu ->
            val rec = byStudent[stu.id]
            studentsArr.put(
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

        val recordsArr = JSONArray()
        dayRecords.sortedByDescending { it.checkInTime }.forEach { r ->
            recordsArr.put(
                JSONObject().apply {
                    put("studentId", r.studentId)
                    put("nis", r.nis)
                    put("studentName", r.studentName)
                    put("classId", r.classId)
                    put("className", r.className)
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

        val holidaysArr = JSONArray()
        snap.holidays.forEach { h ->
            holidaysArr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("dateKey", h.dateKey)
                    put("title", h.title)
                    put("category", h.category)
                    put("categoryLabel", h.categoryEnum().label)
                }
            )
        }

        val dailyRecapsArr = JSONArray()
        snap.dailyRecaps.take(30).forEach { dr ->
            dailyRecapsArr.put(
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

        val monthlyRecapsArr = JSONArray()
        snap.monthlyRecaps.take(12).forEach { mr ->
            monthlyRecapsArr.put(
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

        val liveCam = liveFrameRef.get()
        val verdict = latestVerdictRef.get()
        val camAge = if (liveCam.updatedAtMs > 0L) (System.currentTimeMillis() - liveCam.updatedAtMs).coerceAtLeast(0L) else -1L
        val camFresh = liveCam.jpegBytes.isNotEmpty() && camAge in 0L..20_000L
        val camJson = JSONObject().apply {
            put("hasFrame", camFresh)
            put("ageMs", camAge)
            put("faceDetected", camFresh && liveCam.faceDetected)
            put("confidence", if (camFresh) liveCam.confidence else 0)
            put("boxLeft", if (camFresh) liveCam.boxLeft.toDouble() else -1.0)
            put("boxTop", if (camFresh) liveCam.boxTop.toDouble() else -1.0)
            put("boxRight", if (camFresh) liveCam.boxRight.toDouble() else -1.0)
            put("boxBottom", if (camFresh) liveCam.boxBottom.toDouble() else -1.0)
            put("lastMatchName", verdict.studentName)
            put("lastMatchScore", verdict.scorePercent)
            if (verdict.passed != null) put("lastMatchPassed", verdict.passed)
            put("lastMatchMessage", verdict.message)
            put("lastMatchAtMs", verdict.timestampMs)
            put("statusText", if (camFresh) liveCam.statusText else "Buka menu Scan di HP untuk streaming kamera live")
        }

        return JSONObject().apply {
            put("schoolName", snap.settings.schoolName)
            put("dateKey", dateKey)
            put("monthKey", dateKey.take(7))
            put("holiday", holiday ?: JSONObject.NULL)
            put("totalStudents", activeStudents.size)
            put("hadir", hadir)
            put("terlambat", terlambat)
            put("sakit", sakit)
            put("izin", izin)
            put("alfa", alfa)
            put("settings", settingsJson)
            put("cameraLive", camJson)
            put("classes", classesArr)
            put("students", studentsArr)
            put("records", recordsArr)
            put("holidays", holidaysArr)
            put("dailyRecaps", dailyRecapsArr)
            put("monthlyRecaps", monthlyRecapsArr)
        }.toString()
    }

    private fun buildDailyCsvPayload(dateKey: String): String {
        val snap = snapshotRef.get()
        val dayLogs = snap.attendance.filter { it.dateKey == dateKey }.associateBy { it.studentId }
        val sb = StringBuilder("Tanggal,NIS,Nama Siswa,Kelas,Status,Metode,Jam Masuk,Terlambat (Menit),Jam Setelah Istirahat,Status Setelah Istirahat,Catatan\n")
        val holiday = DateTimeUtils.findHolidayForDate(dateKey, snap.holidays, snap.settings)
        snap.students.filter { it.active }.forEach { stu ->
            val rec = dayLogs[stu.id]
            val status = rec?.status ?: if (holiday != null) "LIBUR" else "ALFA"
            val method = rec?.scanMethod ?: "-"
            val time = rec?.checkInTime ?: "-"
            val late = rec?.lateMinutes ?: 0
            val breakTime = rec?.afterBreakCheckInTime?.ifBlank { "-" } ?: "-"
            val breakStatus = rec?.afterBreakStatus?.ifBlank { "-" } ?: "-"
            val notes = rec?.notes?.replace(",", ";")?.replace("\"", "'") ?: ""
            sb.append("$dateKey,${stu.nis},\"${stu.fullName}\",\"${stu.className}\",$status,$method,$time,$late,$breakTime,$breakStatus,\"$notes\"\n")
        }
        return sb.toString()
    }

    private fun computePeriodRows(snap: ServerSnapshot, dateKeys: List<String>): List<StudentRecapRow> {
        val today = DateTimeUtils.todayDateKey()
        val effectiveDates = dateKeys.filter { dk ->
            dk <= today && DateTimeUtils.findHolidayForDate(dk, snap.holidays, snap.settings) == null
        }
        val effectiveSet = effectiveDates.toSet()
        val dateSet = dateKeys.toSet()
        val recordsByStu = snap.attendance.filter { it.dateKey in dateSet }.groupBy { it.studentId }
        return snap.students.filter { it.active }.map { stu ->
            val byDate = recordsByStu[stu.id].orEmpty().associateBy { it.dateKey }
            var hadir = 0
            var terlambat = 0
            var sakit = 0
            var izin = 0
            var alfa = 0
            var lateMins = 0
            effectiveDates.forEach { dk ->
                when (val rec = byDate[dk]) {
                    null -> alfa++
                    else -> when (rec.statusEnum()) {
                        AttendanceStatus.HADIR -> hadir++
                        AttendanceStatus.TERLAMBAT -> {
                            terlambat++
                            lateMins += rec.lateMinutes
                        }
                        AttendanceStatus.SAKIT -> sakit++
                        AttendanceStatus.IZIN -> izin++
                        AttendanceStatus.ALFA -> alfa++
                    }
                }
            }
            // Include attendance explicitly logged on holiday overrides
            byDate.values.filter { it.dateKey !in effectiveSet }.forEach { extra ->
                when (extra.statusEnum()) {
                    AttendanceStatus.HADIR -> hadir++
                    AttendanceStatus.TERLAMBAT -> {
                        terlambat++
                        lateMins += extra.lateMinutes
                    }
                    else -> {}
                }
            }
            StudentRecapRow(
                student = stu,
                hadir = hadir,
                terlambat = terlambat,
                sakit = sakit,
                izin = izin,
                alfa = alfa,
                totalLateMinutes = lateMins,
                totalEffectiveDays = effectiveDates.size
            )
        }
    }

    private fun buildPeriodCsvPayload(periodLabel: String, dateKeys: List<String>): String {
        val snap = snapshotRef.get()
        val rows = computePeriodRows(snap, dateKeys)
        val sb = StringBuilder("Periode,NIS,Nama Siswa,Kelas,Hari Efektif,Hadir,Terlambat,Menit Telat,Sakit,Izin,Alfa,Persentase (%)\n")
        rows.forEach { row ->
            sb.append("\"$periodLabel\",${row.student.nis},\"${row.student.fullName}\",\"${row.student.className}\",${row.totalEffectiveDays},${row.hadir},${row.terlambat},${row.totalLateMinutes},${row.sakit},${row.izin},${row.alfa},${row.attendancePercentage}%\n")
        }
        return sb.toString()
    }

    private fun buildWeeklyCsvPayload(dateKey: String): String {
        val weekDates = DateTimeUtils.weekDateKeys(dateKey)
        val label = "${DateTimeUtils.formatShortDay(weekDates.first())} - ${DateTimeUtils.formatShortDay(weekDates.last())}"
        return buildPeriodCsvPayload(label, weekDates)
    }

    private fun buildMonthlyCsvPayload(monthKey: String): String {
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: DateTimeUtils.currentYearAndMonth().first
        val monthZero = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val monthDates = DateTimeUtils.monthDateKeys(year, monthZero)
        return buildPeriodCsvPayload(monthKey, monthDates)
    }

    private fun buildDailyExcelPayload(dateKey: String): ByteArray {
        val snap = snapshotRef.get()
        return ExcelRecapExporter.buildDailyExcelBytes(
            dateKey = dateKey,
            settings = snap.settings,
            classes = snap.classes,
            students = snap.students,
            records = snap.attendance,
            holidays = snap.holidays
        )
    }

    private fun buildWeeklyExcelPayload(dateKey: String): ByteArray {
        val snap = snapshotRef.get()
        val weekDates = DateTimeUtils.weekDateKeys(dateKey)
        val rows = computePeriodRows(snap, weekDates)
        val label = "${DateTimeUtils.formatShortDay(weekDates.first())} - ${DateTimeUtils.formatShortDay(weekDates.last())}"
        return ExcelRecapExporter.buildPeriodExcelBytes(
            periodLabel = label,
            periodTypeLabel = "Mingguan",
            settings = snap.settings,
            dateKeys = weekDates,
            rows = rows,
            records = snap.attendance,
            holidays = snap.holidays,
            classes = snap.classes
        )
    }

    private fun buildMonthlyExcelPayload(monthKey: String): ByteArray {
        val snap = snapshotRef.get()
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: DateTimeUtils.currentYearAndMonth().first
        val monthZero = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val monthDates = DateTimeUtils.monthDateKeys(year, monthZero)
        val rows = computePeriodRows(snap, monthDates)
        return ExcelRecapExporter.buildPeriodExcelBytes(
            periodLabel = DateTimeUtils.formatMonthYear(year, monthZero),
            periodTypeLabel = "Bulanan",
            settings = snap.settings,
            dateKeys = monthDates,
            rows = rows,
            records = snap.attendance,
            holidays = snap.holidays,
            classes = snap.classes
        )
    }

    private fun buildPrintQrHtml(classIdFilter: String?): String {
        val snap = snapshotRef.get()
        val students = snap.students.filter {
            it.active && (classIdFilter.isNullOrBlank() || it.classId == classIdFilter || it.className.equals(classIdFilter, ignoreCase = true))
        }
        val cardsHtml = if (students.isEmpty()) {
            "<p style='text-align:center;color:#64748b;padding:32px;'>Belum ada siswa aktif untuk dicetak.</p>"
        } else {
            students.joinToString("\n") { stu ->
                val payload = stu.qrCode.ifBlank { "ABSENKU:${stu.nis}" }
                val bmp = QrCodeUtils.generateQrBitmap(payload, 240)
                val base64 = if (bmp != null) {
                    val bos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                    bmp.recycle()
                    Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
                } else ""
                val imgTag = if (base64.isNotEmpty()) {
                    "<img src='data:image/png;base64,$base64' alt='QR ${escapeHtml(stu.nis)}' class='qr-img'/>"
                } else {
                    "<div class='qr-img'>QR Error</div>"
                }
                val rfidLine = if (stu.rfidUid.isNotBlank()) {
                    "<div><span>RFID</span><b>${escapeHtml(stu.rfidUid)}</b></div>"
                } else {
                    "<div><span>RFID</span><b>-</b></div>"
                }
                """
                <div class="qr-card">
                  <div class="card-top">
                    <span class="school">${escapeHtml(snap.settings.schoolName)}</span>
                    <span class="card-badge">KARTU ABSENSI</span>
                  </div>
                  <div class="card-body">
                    <div class="qr-frame">$imgTag</div>
                    <div class="info">
                      <span class="cls-pill">${escapeHtml(stu.className.ifBlank { "Siswa" })}</span>
                      <div class="name">${escapeHtml(stu.fullName)}</div>
                      <div class="divider"></div>
                      <div class="meta-list">
                        <div><span>NIS</span><b>${escapeHtml(stu.nis)}</b></div>
                        $rfidLine
                      </div>
                      <div class="code">${escapeHtml(payload)}</div>
                    </div>
                  </div>
                </div>
                """.trimIndent()
            }
        }

        return """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Cetak Kartu QR Siswa - ${escapeHtml(snap.settings.schoolName)}</title>
<style>
  * { box-sizing:border-box; }
  body { font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; background:#f4f7f6; color:#0f172a; margin:0; padding:20px; }
  .toolbar { max-width:980px; margin:0 auto 18px; display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:12px; background:#fff; padding:14px 18px; border-radius:14px; border:1px solid #dce7e3; }
  .btn { background:#006d5b; color:#fff; border:none; border-radius:10px; padding:9px 16px; font-weight:600; cursor:pointer; text-decoration:none; font-size:13.5px; }
  .btn-sec { background:#e6f0ec; color:#004d40; }
  .grid { max-width:980px; margin:0 auto; display:grid; grid-template-columns:repeat(2, minmax(0, 1fr)); gap:14px; }
  @media (max-width:720px){ .grid { grid-template-columns:1fr; } }
  .qr-card { background:#fff; border:1.5px solid #b6e2d3; outline:1px dashed #cbd5e1; outline-offset:3px; border-radius:14px; overflow:hidden; page-break-inside:avoid; break-inside:avoid; display:flex; flex-direction:column; }
  .card-top { background:linear-gradient(135deg,#005f4f 0%,#004438 100%); color:#fff; padding:8px 12px; display:flex; justify-content:space-between; align-items:center; gap:8px; border-bottom:2.5px solid #10b981; }
  .school { font-size:10.5px; font-weight:700; letter-spacing:0.2px; line-height:1.25; }
  .card-badge { background:#a7f3d0; color:#00372d; font-size:8.5px; font-weight:800; padding:3px 7px; border-radius:99px; white-space:nowrap; letter-spacing:0.4px; }
  .card-body { padding:12px; display:flex; align-items:center; gap:12px; background:#fafdfb; flex:1; }
  .qr-frame { background:#fff; border:1px solid #a7f3d0; border-radius:10px; padding:6px; flex-shrink:0; }
  .qr-img { width:108px; height:108px; object-fit:contain; display:block; }
  .info { flex:1; min-width:0; display:flex; flex-direction:column; gap:5px; }
  .cls-pill { align-self:flex-start; background:#e6f4f1; color:#004d40; font-size:10px; font-weight:700; padding:2px 8px; border-radius:99px; }
  .name { font-size:14px; font-weight:800; color:#0f172a; line-height:1.25; white-space:normal; word-break:break-word; overflow-wrap:anywhere; }
  .divider { height:1px; background:#e2e8f0; margin:2px 0; }
  .meta-list { display:flex; flex-direction:column; gap:2px; font-size:11px; color:#334155; }
  .meta-list div { display:flex; gap:6px; }
  .meta-list span { color:#64748b; width:34px; font-weight:600; }
  .code { font-family:ui-monospace,Consolas,monospace; font-size:9.5px; color:#006d5b; background:#eff6f3; padding:3px 7px; border-radius:6px; align-self:flex-start; word-break:break-all; margin-top:2px; }
  @media print {
    body { background:#fff; padding:8mm; }
    .toolbar { display:none; }
    .grid { grid-template-columns:repeat(2, 1fr); gap:10px; max-width:none; }
  }
</style>
</head>
<body>
  <div class="toolbar">
    <div>
      <h2 style="margin:0;font-size:17px;">Cetak Kartu QR Siswa (${students.size} siswa)</h2>
      <p style="margin:2px 0 0;color:#64748b;font-size:12.5px;">${escapeHtml(snap.settings.schoolName)} &bull; Nama tampil penuh &amp; siap potong</p>
    </div>
    <div style="display:flex;gap:8px;flex-wrap:wrap;">
      <a href="/" class="btn btn-sec">Kembali ke Kontrol PC</a>
      <button onclick="window.print()" class="btn">Cetak / Simpan PDF</button>
    </div>
  </div>
  <div class="grid">$cardsHtml</div>
</body>
</html>"""
    }

    private fun buildPcControlHtml(): String {
        val snap = snapshotRef.get()
        val today = DateTimeUtils.todayDateKey()
        return """<!DOCTYPE html>
<html lang="id">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#006d5b">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="icon" type="image/svg+xml" href="/icon.svg">
<title>AbsenKu PC Control &amp; Live Face ID - ${escapeHtml(snap.settings.schoolName)}</title>
<style>
  :root {
    --pri:#006d5b; --pri-d:#004d40; --bg:#f4f8f6; --card:#ffffff;
    --border:#e0eae6; --text:#0f172a; --muted:#64748b;
    --hadir:#059669; --telat:#d97706; --sakit:#2563eb; --izin:#0284c7; --alfa:#e11d48;
  }
  * { box-sizing:border-box; }
  body { font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif; background:var(--bg); color:var(--text); margin:0; padding:18px; }
  .wrap { max-width:1180px; margin:0 auto; }
  .topbar { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:14px; background:linear-gradient(135deg,#006d5b,#004d40); color:#fff; padding:18px 22px; border-radius:20px; margin-bottom:16px; box-shadow:0 10px 28px rgba(0,77,64,.14); }
  .topbar h1 { margin:0; font-size:20px; letter-spacing:-0.2px; }
  .topbar p { margin:3px 0 0; opacity:.88; font-size:13px; }
  .top-actions { display:flex; flex-wrap:wrap; gap:8px; align-items:center; }
  .pill { background:rgba(255,255,255,0.16); padding:6px 12px; border-radius:999px; font-size:12px; font-weight:600; border:1px solid rgba(255,255,255,.22); }
  .btn { border:none; border-radius:10px; padding:9px 14px; font-size:13px; font-weight:600; cursor:pointer; display:inline-flex; align-items:center; gap:6px; text-decoration:none; transition:filter .15s ease; }
  .btn:hover { filter:brightness(.96); }
  .btn-pri { background:var(--pri); color:#fff; }
  .btn-white { background:#fff; color:var(--pri-d); }
  .btn-ghost { background:#e6f0ec; color:var(--pri-d); }
  .btn-danger { background:#fee2e2; color:#b91c1c; }
  .btn-xs { padding:6px 9px; font-size:11px; border-radius:8px; }
  .tabs { display:flex; flex-wrap:wrap; gap:8px; margin-bottom:16px; }
  .tab { background:#fff; border:1px solid var(--border); padding:10px 16px; border-radius:12px; font-weight:600; cursor:pointer; color:var(--muted); font-size:13.5px; }
  .tab.active { background:var(--pri); color:#fff; border-color:var(--pri); box-shadow:0 4px 12px rgba(0,109,91,.18); }
  .panel { display:none; }
  .panel.active { display:block; }
  .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:12px; margin-bottom:14px; }
  .card { background:var(--card); border:1px solid var(--border); border-radius:16px; padding:16px; box-shadow:0 2px 10px rgba(15,23,42,.03); }
  .num { font-size:28px; font-weight:700; margin-top:4px; }
  .controls { display:flex; flex-wrap:wrap; gap:10px; align-items:center; margin-bottom:14px; }
  .export-strip { display:flex; flex-wrap:wrap; gap:8px; align-items:center; justify-content:space-between; margin-bottom:14px; padding:12px 16px; background:#fff; border:1px solid var(--border); border-radius:14px; }
  input, select { padding:9px 12px; border:1px solid #cbd5e1; border-radius:10px; font-size:13.5px; background:#fff; }
  input:focus, select:focus { outline:2px solid #006d5b44; border-color:var(--pri); }
  table { width:100%; border-collapse:collapse; background:#fff; border-radius:16px; overflow:hidden; border:1px solid var(--border); }
  th, td { text-align:left; padding:11px 12px; border-bottom:1px solid #f1f5f9; font-size:13px; vertical-align:middle; }
  th { background:#e6f0ec; color:var(--pri-d); font-weight:700; }
  .badge { padding:4px 9px; border-radius:99px; font-weight:700; font-size:11px; display:inline-block; }
  .b-HADIR { background:#d1fae5; color:var(--hadir); }
  .b-TERLAMBAT { background:#fef3c7; color:var(--telat); }
  .b-SAKIT { background:#dbeafe; color:var(--sakit); }
  .b-IZIN { background:#e0f2fe; color:var(--izin); }
  .b-ALFA, .b-BELUM_ABSEN { background:#ffe4e6; color:var(--alfa); }
  .b-LIBUR { background:#ede9fe; color:#6d28d9; }
  .toast { position:fixed; bottom:20px; right:20px; background:#0f172a; color:#fff; padding:12px 18px; border-radius:12px; font-size:14px; font-weight:600; box-shadow:0 8px 24px rgba(0,0,0,0.2); display:none; z-index:99; max-width:380px; }
  .two-col { display:grid; grid-template-columns:repeat(auto-fit,minmax(330px,1fr)); gap:16px; }
  .form-row { display:flex; flex-direction:column; gap:5px; margin-bottom:10px; }
  .form-row label { font-size:12px; font-weight:600; color:var(--muted); }
  .banner-holiday { background:#ede9fe; border:1px solid #c4b5fd; color:#5b21b6; padding:12px 16px; border-radius:14px; margin-bottom:14px; font-weight:600; }
  .cam-stage { background:#0b1324; border-radius:16px; overflow:hidden; min-height:320px; display:flex; align-items:center; justify-content:center; position:relative; border:1px solid #1e293b; }
  .cam-stage img { width:100%; max-height:480px; object-fit:contain; display:none; }
  #liveCamCanvas { position:absolute; inset:0; width:100%; height:100%; pointer-events:none; }
  .verdict-card { margin-top:12px; padding:12px 14px; border-radius:12px; border:1px solid var(--border); background:#f8fafc; display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:10px; }
  .avatar-thumb { width:34px; height:34px; border-radius:50%; object-fit:cover; border:1.5px solid #cbd5e1; background:#e2e8f0; flex-shrink:0; }
  .avatar-ph { width:34px; height:34px; border-radius:50%; background:#e6f0ec; color:var(--pri-d); font-weight:700; font-size:12px; display:inline-flex; align-items:center; justify-content:center; flex-shrink:0; }
  .modal-bg { position:fixed; inset:0; background:rgba(15,23,42,.55); display:none; align-items:center; justify-content:center; padding:16px; z-index:90; }
  .modal-bg.open { display:flex; }
  .modal-card { background:#fff; border-radius:18px; max-width:460px; width:100%; padding:20px; box-shadow:0 20px 50px rgba(15,23,42,.25); }
</style>
</head>
<body>
<div class="wrap">
  <div class="topbar">
    <div style="display:flex;align-items:center;gap:14px;">
      <img src="/icon.svg" alt="Logo" style="width:46px;height:46px;border-radius:12px;background:#f4f6f8;border:2px solid rgba(255,255,255,0.4);flex-shrink:0;" onerror="this.style.display='none'">
      <div>
        <h1 id="hdrSchool">AbsenKu Server PC</h1>
        <p id="hdrMeta">Memuat data...</p>
      </div>
    </div>
    <div class="top-actions">
      <span class="pill" id="cloudPill">Cloud Aktif</span>
      <button class="btn" style="background:#a7f3d0;color:#064e3b;" onclick="installPcWebApp()">Install App</button>
      <button class="btn btn-white" onclick="syncRecapCloud()">Sync Cloud</button>
    </div>
  </div>

  <div class="tabs">
    <button class="tab active" onclick="switchTab('tabMonitor', this)">Monitor Absensi</button>
    <button class="tab" onclick="switchTab('tabCamera', this)">Live Face ID</button>
    <button class="tab" onclick="switchTab('tabScanner', this)">Scan PC</button>
    <button class="tab" onclick="switchTab('tabCloud', this)">Rekap Cloud</button>
    <button class="tab" onclick="switchTab('tabManage', this)">Siswa, Face ID &amp; Jadwal</button>
  </div>

  <!-- TAB 1: MONITOR & KONTROL ABSEN -->
  <div id="tabMonitor" class="panel active">
    <div id="holidayBanner" class="banner-holiday" style="display:none;"></div>
    <div class="grid">
      <div class="card"><div>Total Siswa</div><div class="num" id="kpiTotal">0</div></div>
      <div class="card"><div style="color:var(--hadir);">Hadir Tepat</div><div class="num" style="color:var(--hadir);" id="kpiHadir">0</div></div>
      <div class="card"><div style="color:var(--telat);">Terlambat</div><div class="num" style="color:var(--telat);" id="kpiTelat">0</div></div>
      <div class="card"><div style="color:var(--sakit);">Sakit / Izin</div><div class="num" style="color:var(--sakit);" id="kpiSakitIzin">0</div></div>
      <div class="card"><div style="color:var(--alfa);">Alfa</div><div class="num" style="color:var(--alfa);" id="kpiAlfa">0</div></div>
    </div>

    <div class="export-strip">
      <div style="font-size:13px;font-weight:700;color:var(--pri-d);">Absen 1 Kelas Sekaligus</div>
      <div style="display:flex;flex-wrap:wrap;gap:6px;align-items:center;">
        <select id="bulkClassSelect" style="padding:6px 10px;font-size:12.5px;"><option value="">Pilih Kelas...</option></select>
        <select id="bulkSessionSelect" style="padding:6px 10px;font-size:12.5px;">
          <option value="MORNING">Sesi Pagi</option>
          <option value="AFTER_BREAK">Stlh Istirahat</option>
        </select>
        <button type="button" class="btn btn-xs" style="background:#d1fae5;color:#065f46;" onclick="submitBulkClass('HADIR')">Hadir Semua</button>
        <button type="button" class="btn btn-xs" style="background:#dbeafe;color:#1d4ed8;" onclick="submitBulkClass('SAKIT')">Sakit Semua</button>
        <button type="button" class="btn btn-xs" style="background:#e0f2fe;color:#0369a1;" onclick="submitBulkClass('IZIN')">Izin Semua</button>
        <button type="button" class="btn btn-xs btn-danger" onclick="submitBulkClass('ALFA')">Alfa Semua</button>
      </div>
    </div>

    <div class="controls card">
      <label style="font-weight:600;font-size:13px;">Tanggal:</label>
      <input type="date" id="datePicker" value="$today" onchange="onDateChange()">
      <select id="classFilter" onchange="renderStudentTable()">
        <option value="">Semua Kelas</option>
      </select>
      <select id="statusFilter" onchange="renderStudentTable()">
        <option value="">Semua Status</option>
        <option value="HADIR">Hadir</option>
        <option value="TERLAMBAT">Terlambat</option>
        <option value="SAKIT_IZIN">Sakit / Izin</option>
        <option value="ALFA">Alfa</option>
      </select>
      <input type="text" id="searchInput" placeholder="Cari nama / NIS / RFID..." oninput="renderStudentTable()" style="flex:1;min-width:180px;">
      <a class="btn btn-ghost" href="/print-qr" target="_blank">Cetak Kartu QR</a>
      <button class="btn btn-ghost" onclick="fetchState()">Refresh</button>
    </div>

    <div style="overflow-x:auto;">
      <table>
        <thead>
          <tr>
            <th>Siswa</th>
            <th>Kelas</th>
            <th>Status</th>
            <th>Metode &amp; Jam</th>
            <th>Face ID</th>
            <th>Kontrol Cepat</th>
          </tr>
        </thead>
        <tbody id="studentTableBody"></tbody>
      </table>
    </div>
  </div>

  <!-- TAB 1B: LIVE FACE ID -->
  <div id="tabCamera" class="panel">
    <div class="card">
      <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:10px;margin-bottom:12px;">
        <div>
          <h2 style="margin:0;font-size:18px;">Live Face ID Siswa (Kamera HP / USB)</h2>
          <div id="camStatusMeta" style="font-size:13px;color:var(--muted);">Menunggu frame kamera dari HP...</div>
        </div>
        <div style="display:flex;gap:8px;align-items:center;">
          <span class="badge" id="camFaceBadge" style="background:#e2e8f0;color:#475569;">Standby</span>
          <button class="btn btn-ghost" onclick="refreshCameraNow()">Muat Ulang</button>
        </div>
      </div>
      <div class="cam-stage">
        <img id="liveCamImg" alt="Live Camera Feed" />
        <canvas id="liveCamCanvas"></canvas>
        <div id="liveCamPlaceholder" style="color:#94a3b8;padding:40px;text-align:center;font-size:14px;">
          Kamera sedang standby.<br>Buka tab <b>Scan</b> di aplikasi AbsenKu pada HP untuk melihat deteksi Face ID siswa secara real-time di PC.
        </div>
      </div>
      <div id="camVerdictBox" class="verdict-card">
        <div>
          <div style="font-size:11px;font-weight:700;color:var(--muted);text-transform:uppercase;">Hasil Verifikasi Face ID Terbaru</div>
          <div id="camVerdictTitle" style="font-size:14px;font-weight:700;margin-top:2px;">Belum ada pemindaian Face ID terbaru.</div>
        </div>
        <span id="camVerdictPill" class="badge" style="background:#e2e8f0;color:#475569;">Siap</span>
      </div>
    </div>
  </div>

  <!-- TAB 2: INPUT SCAN USB QR (HC-P10, dsb) / RFID DARI PC -->
  <div id="tabScanner" class="panel">
    <div class="card" style="max-width:680px;">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:4px;">
        <h2 style="margin:0;">Scan USB QR (HC-P10, dsb) &amp; RFID dari PC</h2>
        <span class="badge" id="lanUsbBadge" style="background:#d1fae5;color:#065f46;">USB HID Auto Siap</span>
      </div>
      <div id="lanUsbDetectedInfo" style="font-size:12.5px;color:#334155;background:#eef6f3;border:1px solid #d1e7dd;border-radius:10px;padding:7px 11px;margin:8px 0 10px;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
        <span id="lanUsbDetectedText">Memeriksa USB QR (HC-P10) / HID / Serial...</span>
        <button type="button" class="btn btn-xs btn-ghost" onclick="this.blur();fetchLanUsbDevices(true)">Cek Device USB</button>
      </div>
      <p style="color:var(--muted);font-size:14px;margin-top:4px;">Colokkan USB QR Code Reader (misal CashCow HC-P10) atau USB RFID Reader ke PC. Jika HC-P10 disetel HID-POS / Virtual COM, gunakan tombol Hubungkan USB HID atau USB-COM.</p>
      <form onsubmit="submitPcScan(event)">
        <div class="form-row">
          <label>Kode QR Code / Kartu RFID / NIS</label>
          <input type="text" id="scanCodeInput" placeholder="Scan QR HC-P10, tempel kartu RFID, atau ketik NIS..." required autofocus>
        </div>
        <div style="display:flex;gap:12px;align-items:center;margin-bottom:12px;flex-wrap:wrap;">
          <select id="scanSessionSelect" onchange="this.blur()">
            <option value="MORNING">Sesi 1: Masuk Pagi</option>
            <option value="AFTER_BREAK">Sesi 2: Setelah Istirahat</option>
          </select>
          <select id="scanMethodSelect" onchange="this.blur()">
            <option value="AUTO" selected>Otomatis (QR / RFID)</option>
            <option value="QR">QR Scanner PC</option>
            <option value="RFID">RFID / NFC Reader PC</option>
          </select>
          <label style="display:flex;align-items:center;gap:6px;font-size:13px;cursor:pointer;">
            <input type="checkbox" id="scanAllowHoliday"> Izinkan saat hari libur
          </label>
        </div>
        <div style="display:flex;flex-wrap:wrap;gap:10px;align-items:center;justify-content:space-between;margin-bottom:14px;padding:10px 12px;border-radius:12px;background:#f8fbfa;border:1px dashed #cbd5e1;">
          <label style="display:flex;align-items:center;gap:6px;font-size:12.5px;font-weight:600;cursor:pointer;">
            <input type="checkbox" id="chkLanUsbGlobal" checked onchange="this.blur();toggleLanUsbGlobal()">
            Auto-Tangkap USB HID (HC-P10) tanpa klik kolom
          </label>
          <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap;">
            <button type="button" class="btn btn-xs btn-ghost" id="btnLanHidConnect" onclick="this.blur();toggleLanUsbHid()">Hubungkan USB HID</button>
            <select id="lanSerialBaud" onchange="this.blur()" style="font-size:12px;padding:5px 8px;">
              <option value="9600">9600 bps</option>
              <option value="115200">115200 bps</option>
            </select>
            <button type="button" class="btn btn-xs btn-ghost" id="btnLanSerialConnect" onclick="this.blur();toggleLanUsbSerial()">Hubungkan USB-COM</button>
          </div>
        </div>
        <button type="submit" class="btn btn-pri">Catat Kehadiran</button>
      </form>
      <div id="scanResultBox" style="margin-top:16px;"></div>
    </div>
  </div>

  <!-- TAB 3: REKAP CLOUD (HARIAN & BULANAN) -->
  <div id="tabCloud" class="panel">
    <div class="controls card" style="justify-content:space-between;">
      <div>
        <strong>Arsip Rekap Cloud Firestore</strong>
        <div style="font-size:13px;color:var(--muted);">Rekap harian &amp; bulanan otomatis tersinkron ke Cloud.</div>
      </div>
      <button class="btn btn-pri" onclick="syncRecapCloud()">Sinkronkan Rekap Sekarang</button>
    </div>

    <div class="two-col">
      <div class="card">
        <h3 style="margin-top:0;">Rekap Harian (<span id="dailyRecapCount">0</span>)</h3>
        <div style="overflow-x:auto;">
          <table>
            <thead><tr><th>Tanggal</th><th>Hadir</th><th>Telat</th><th>S/I</th><th>Alfa</th><th>Tingkat</th></tr></thead>
            <tbody id="dailyRecapBody"></tbody>
          </table>
        </div>
      </div>
      <div class="card">
        <h3 style="margin-top:0;">Rekap Bulanan (<span id="monthlyRecapCount">0</span>)</h3>
        <div style="overflow-x:auto;">
          <table>
            <thead><tr><th>Bulan</th><th>Efektif</th><th>Hadir</th><th>Telat</th><th>S/I</th><th>Alfa</th><th>Tingkat</th></tr></thead>
            <tbody id="monthlyRecapBody"></tbody>
          </table>
        </div>
      </div>
    </div>
  </div>

  <!-- TAB 4: SISWA, FACE ID, PENGATURAN & HARI LIBUR -->
  <div id="tabManage" class="panel">
    <div class="two-col">
      <div class="card">
        <h3 style="margin-top:0;">Tambah Siswa + Foto Face ID</h3>
        <form onsubmit="submitAddStudent(event)">
          <div class="form-row"><label>NIS</label><input id="stuNis" placeholder="2026010" required></div>
          <div class="form-row"><label>Nama Lengkap</label><input id="stuName" placeholder="Nama lengkap siswa" required></div>
          <div class="form-row"><label>Kelas</label><input id="stuClass" placeholder="Misal: X IPA 1" required></div>
          <div style="display:flex;gap:10px;">
            <div class="form-row" style="flex:1;"><label>RFID UID</label><input id="stuRfid" placeholder="04A1B2C301"></div>
            <div class="form-row" style="flex:1;"><label>No HP Orang Tua</label><input id="stuPhone" placeholder="62812..."></div>
          </div>
          <div class="form-row">
            <label>Foto Wajah Face ID (opsional)</label>
            <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
              <input type="file" id="newStuFaceFile" accept="image/*" onchange="onNewStudentFacePicked(this)" style="flex:1;padding:6px;font-size:12px;">
              <img id="newStuFacePreview" alt="Preview" style="display:none;width:42px;height:42px;border-radius:50%;object-fit:cover;border:1.5px solid var(--pri);" />
            </div>
          </div>
          <button type="submit" class="btn btn-pri">Simpan Siswa</button>
        </form>
      </div>

      <div class="card">
        <h3 style="margin-top:0;">Jadwal &amp; Verifikasi Face ID</h3>
        <form onsubmit="submitSettings(event)">
          <div class="form-row"><label>Nama Sekolah</label><input id="setSchoolName" required></div>
          <div style="display:flex;gap:10px;">
            <div class="form-row" style="flex:1;"><label>Jam Masuk</label><input type="number" id="setStartHour" min="0" max="23" required></div>
            <div class="form-row" style="flex:1;"><label>Menit</label><input type="number" id="setStartMinute" min="0" max="59" required></div>
            <div class="form-row" style="flex:1;"><label>Toleransi (mnt)</label><input type="number" id="setTolerance" min="0" max="180" required></div>
          </div>
          <div style="display:flex;gap:14px;flex-wrap:wrap;margin:8px 0 10px;">
            <label style="font-size:13px;"><input type="checkbox" id="setFriHoliday"> Jumat Libur</label>
            <label style="font-size:13px;"><input type="checkbox" id="setSatHoliday"> Sabtu Libur</label>
            <label style="font-size:13px;"><input type="checkbox" id="setSunHoliday"> Minggu Libur</label>
          </div>
          <div style="border-top:1px solid var(--border);padding-top:10px;margin-bottom:10px;">
            <label style="font-size:13px;font-weight:600;display:flex;align-items:center;gap:6px;margin-bottom:8px;">
              <input type="checkbox" id="setBreakEnabled"> Aktifkan Absen Setelah Istirahat
            </label>
            <div style="display:flex;gap:10px;">
              <div class="form-row" style="flex:1;"><label>Jam Kembali</label><input type="number" id="setBreakHour" min="0" max="23"></div>
              <div class="form-row" style="flex:1;"><label>Menit</label><input type="number" id="setBreakMinute" min="0" max="59"></div>
              <div class="form-row" style="flex:1;"><label>Toleransi (mnt)</label><input type="number" id="setBreakTolerance" min="0" max="180"></div>
            </div>
          </div>
          <div style="border-top:1px solid var(--border);padding-top:10px;margin-bottom:10px;">
            <label style="font-size:13px;font-weight:600;display:flex;align-items:center;gap:6px;margin-bottom:8px;">
              <input type="checkbox" id="setFaceIdEnabled"> Wajib Face ID Saat Scan RFID / QR
            </label>
            <div class="form-row" style="max-width:220px;"><label>Batas Kemiripan (%)</label><input type="number" id="setFaceMatchThreshold" min="30" max="95" value="30"></div>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button type="submit" class="btn btn-pri">Simpan Pengaturan</button>
            <a class="btn btn-ghost" href="/download/AbsenKu-Server-PC-Desktop.zip">App Desktop (.zip)</a>
            <a class="btn btn-ghost" href="/download/AbsenKu-Server-PC-Setup.bat">.bat</a>
          </div>
        </form>
      </div>
    </div>

    <div class="card" style="margin-top:16px;">
      <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:10px;margin-bottom:10px;">
        <div>
          <h3 style="margin:0;">Kelola Foto Face ID Siswa</h3>
          <div style="font-size:12.5px;color:var(--muted);">Unggah foto siswa atau ambil langsung lewat kamera laptop/PC agar HP otomatis membuat template Face ID.</div>
        </div>
      </div>
      <div style="overflow-x:auto;">
        <table>
          <thead><tr><th>Siswa</th><th>Kelas</th><th>RFID</th><th>Status Face ID</th><th>Aksi</th></tr></thead>
          <tbody id="manageFaceBody"></tbody>
        </table>
      </div>
    </div>

    <div class="card" style="margin-top:16px;">
      <h3 style="margin-top:0;">Kelola Hari Libur</h3>
      <form onsubmit="submitAddHoliday(event)" style="display:flex;flex-wrap:wrap;gap:10px;align-items:flex-end;margin-bottom:14px;">
        <div class="form-row" style="margin:0;"><label>Tanggal</label><input type="date" id="holDate" value="$today" required></div>
        <div class="form-row" style="margin:0;flex:1;min-width:200px;"><label>Keterangan Libur</label><input id="holTitle" placeholder="Contoh: Libur Semester" required></div>
        <div class="form-row" style="margin:0;">
          <label>Kategori</label>
          <select id="holCategory">
            <option value="SEKOLAH">Libur Sekolah</option>
            <option value="NASIONAL">Libur Nasional</option>
            <option value="KHUSUS">Agenda Khusus</option>
          </select>
        </div>
        <button type="submit" class="btn btn-pri">Tambah Libur</button>
      </form>
      <table>
        <thead><tr><th>Tanggal</th><th>Keterangan</th><th>Kategori</th><th>Aksi</th></tr></thead>
        <tbody id="holidayTableBody"></tbody>
      </table>
    </div>

    <div class="card" style="margin-top:16px;border-color:#fecdd3;background:#fff5f6;">
      <div style="display:flex;flex-wrap:wrap;justify-content:space-between;align-items:center;gap:12px;">
        <div>
          <h3 style="margin:0;color:#be123c;">Bersihkan / Format Data Siswa</h3>
          <div style="font-size:12.5px;color:#881337;margin-top:3px;">Hapus seluruh data siswa untuk memulai tahun ajaran baru atau reset data sekolah.</div>
          <div style="display:flex;gap:14px;flex-wrap:wrap;margin-top:8px;font-size:12.5px;">
            <label><input type="checkbox" id="fmtClearAtt" checked> Hapus juga riwayat absensi &amp; rekap</label>
            <label><input type="checkbox" id="fmtClearCls"> Hapus juga daftar kelas</label>
          </div>
        </div>
        <button type="button" class="btn btn-danger" onclick="confirmFormatStudents()">Format Data Siswa</button>
      </div>
    </div>
  </div>
</div>

<!-- MODAL UPLOAD / KAMERA PC FOTO FACE ID -->
<div id="facePhotoModal" class="modal-bg" onclick="if(event.target===this) closeFaceModal()">
  <div class="modal-card">
    <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
      <h3 style="margin:0;" id="faceModalTitle">Foto Face ID Siswa</h3>
      <button class="btn btn-xs btn-ghost" onclick="closeFaceModal()">Tutup</button>
    </div>
    <p id="faceModalSub" style="font-size:13px;color:var(--muted);margin-top:0;">Pilih file foto wajah yang jelas menghadap kamera, atau ambil langsung dari kamera PC.</p>
    <div style="text-align:center;background:#f1f5f9;border-radius:14px;padding:12px;margin-bottom:12px;">
      <video id="pcCamVideo" autoplay playsinline style="display:none;width:100%;max-height:240px;border-radius:10px;background:#000;"></video>
      <img id="faceModalPreview" alt="Preview Wajah" style="max-width:180px;max-height:180px;border-radius:12px;object-fit:cover;display:none;margin:0 auto;" />
      <div id="faceModalEmpty" style="padding:28px;color:#64748b;font-size:13px;">Belum ada foto dipilih</div>
    </div>
    <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:12px;">
      <label class="btn btn-ghost" style="flex:1;justify-content:center;cursor:pointer;">
        Pilih File Foto
        <input type="file" id="faceModalFile" accept="image/*" style="display:none;" onchange="onModalFaceFile(this)">
      </label>
      <button type="button" class="btn btn-ghost" id="btnTogglePcCam" onclick="togglePcWebcam()">Kamera PC</button>
      <button type="button" class="btn btn-pri" id="btnCapturePcCam" style="display:none;" onclick="capturePcWebcam()">Ambil Foto</button>
    </div>
    <div style="display:flex;gap:8px;justify-content:flex-end;">
      <button type="button" class="btn btn-danger" onclick="clearStudentFacePhoto()">Hapus Wajah</button>
      <button type="button" class="btn btn-pri" id="btnSaveFaceModal" onclick="saveStudentFacePhoto()">Simpan Face ID</button>
    </div>
  </div>
</div>

<div id="toast" class="toast"></div>

<script>
if ('serviceWorker' in navigator) {
  navigator.serviceWorker.register('/sw.js').catch(function() {});
}
var deferredInstallPrompt = null;
window.addEventListener('beforeinstallprompt', function(e) {
  e.preventDefault();
  deferredInstallPrompt = e;
});
function installPcWebApp() {
  if (deferredInstallPrompt) {
    deferredInstallPrompt.prompt();
    deferredInstallPrompt.userChoice.then(function() { deferredInstallPrompt = null; });
  } else {
    alert('Klik menu browser (⋮) -> Install / Pasang Aplikasi, atau unduh App Desktop (.zip / .bat) di tab Siswa, Face ID & Jadwal.');
  }
}

var currentState = null;
var settingsLoaded = false;
var lastCamStatus = null;
var pendingNewStudentFaceB64 = '';
var activeFaceStudentId = '';
var modalFaceB64 = '';
var pcWebcamStream = null;

function showToast(msg, isOk) {
  var el = document.getElementById('toast');
  el.textContent = msg;
  el.style.background = (isOk === false) ? '#b91c1c' : '#004d40';
  el.style.display = 'block';
  clearTimeout(window._toastTimer);
  window._toastTimer = setTimeout(function() { el.style.display = 'none'; }, 3800);
}

function switchTab(tabId, btn) {
  var panels = document.querySelectorAll('.panel');
  for (var i = 0; i < panels.length; i++) panels[i].classList.remove('active');
  var tabs = document.querySelectorAll('.tab');
  for (var j = 0; j < tabs.length; j++) tabs[j].classList.remove('active');
  document.getElementById(tabId).classList.add('active');
  if (btn) btn.classList.add('active');
  if (tabId === 'tabScanner') {
    setTimeout(function() { document.getElementById('scanCodeInput').focus(); }, 100);
  }
  if (tabId === 'tabCamera') {
    refreshCameraNow();
  }
}

function esc(s) {
  if (s === null || s === undefined) return '';
  return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;');
}

function compressImageSourceToB64(sourceImg, maxDim, callback) {
  var w = sourceImg.naturalWidth || sourceImg.videoWidth || 180;
  var h = sourceImg.naturalHeight || sourceImg.videoHeight || 180;
  if (!w || !h) { callback(''); return; }
  var scale = Math.min(1, maxDim / Math.max(w, h));
  var dw = Math.max(60, Math.round(w * scale));
  var dh = Math.max(60, Math.round(h * scale));
  var cvs = document.createElement('canvas');
  cvs.width = dw; cvs.height = dh;
  var ctx = cvs.getContext('2d');
  ctx.drawImage(sourceImg, 0, 0, dw, dh);
  var qualities = [0.78, 0.62, 0.48, 0.35];
  var best = '';
  for (var i = 0; i < qualities.length; i++) {
    var dataUrl = cvs.toDataURL('image/jpeg', qualities[i]);
    var raw = dataUrl.indexOf(',') >= 0 ? dataUrl.split(',')[1] : dataUrl;
    best = raw;
    if (raw.length <= 16000) break;
  }
  callback(best);
}

function compressFileToB64(file, callback) {
  if (!file) { callback(''); return; }
  var reader = new FileReader();
  reader.onload = function(ev) {
    var img = new Image();
    img.onload = function() { compressImageSourceToB64(img, 180, callback); };
    img.onerror = function() { callback(''); };
    img.src = ev.target.result;
  };
  reader.readAsDataURL(file);
}

function onNewStudentFacePicked(input) {
  var file = input.files && input.files[0];
  var prev = document.getElementById('newStuFacePreview');
  if (!file) {
    pendingNewStudentFaceB64 = '';
    if (prev) prev.style.display = 'none';
    return;
  }
  compressFileToB64(file, function(b64) {
    pendingNewStudentFaceB64 = b64;
    if (prev && b64) {
      prev.src = 'data:image/jpeg;base64,' + b64;
      prev.style.display = 'inline-block';
    }
  });
}

function openFaceModal(studentId) {
  if (!currentState || !currentState.students) return;
  var stu = null;
  for (var i = 0; i < currentState.students.length; i++) {
    if (currentState.students[i].id === studentId) { stu = currentState.students[i]; break; }
  }
  if (!stu) return;
  activeFaceStudentId = stu.id;
  modalFaceB64 = stu.facePhotoBase64 || '';
  document.getElementById('faceModalTitle').textContent = 'Face ID: ' + stu.fullName;
  document.getElementById('faceModalSub').textContent = 'NIS ' + stu.nis + ' \u2022 ' + stu.className;
  document.getElementById('faceModalFile').value = '';
  stopPcWebcam();
  updateModalPreview();
  document.getElementById('facePhotoModal').classList.add('open');
}

function closeFaceModal() {
  stopPcWebcam();
  document.getElementById('facePhotoModal').classList.remove('open');
}

function updateModalPreview() {
  var img = document.getElementById('faceModalPreview');
  var empty = document.getElementById('faceModalEmpty');
  if (modalFaceB64) {
    img.src = 'data:image/jpeg;base64,' + modalFaceB64;
    img.style.display = 'block';
    empty.style.display = 'none';
  } else {
    img.style.display = 'none';
    empty.style.display = 'block';
  }
}

function onModalFaceFile(input) {
  var file = input.files && input.files[0];
  if (!file) return;
  stopPcWebcam();
  compressFileToB64(file, function(b64) {
    modalFaceB64 = b64;
    updateModalPreview();
  });
}

function togglePcWebcam() {
  if (pcWebcamStream) { stopPcWebcam(); return; }
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    showToast('Browser tidak mendukung akses kamera PC.', false);
    return;
  }
  navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user', width: 480, height: 360 } })
    .then(function(stream) {
      pcWebcamStream = stream;
      var v = document.getElementById('pcCamVideo');
      v.srcObject = stream;
      v.style.display = 'block';
      document.getElementById('faceModalPreview').style.display = 'none';
      document.getElementById('faceModalEmpty').style.display = 'none';
      document.getElementById('btnCapturePcCam').style.display = 'inline-flex';
      document.getElementById('btnTogglePcCam').textContent = 'Matikan Kamera';
    })
    .catch(function(err) {
      showToast('Kamera PC tidak tersedia: ' + (err.message || err), false);
    });
}

function stopPcWebcam() {
  if (pcWebcamStream) {
    pcWebcamStream.getTracks().forEach(function(t){ t.stop(); });
    pcWebcamStream = null;
  }
  var v = document.getElementById('pcCamVideo');
  if (v) { v.srcObject = null; v.style.display = 'none'; }
  var capBtn = document.getElementById('btnCapturePcCam');
  if (capBtn) capBtn.style.display = 'none';
  var togBtn = document.getElementById('btnTogglePcCam');
  if (togBtn) togBtn.textContent = 'Kamera PC';
}

function capturePcWebcam() {
  var v = document.getElementById('pcCamVideo');
  if (!v || !pcWebcamStream) return;
  compressImageSourceToB64(v, 180, function(b64) {
    modalFaceB64 = b64;
    stopPcWebcam();
    updateModalPreview();
  });
}

function saveStudentFacePhoto() {
  if (!activeFaceStudentId) return;
  if (!modalFaceB64) {
    showToast('Pilih foto atau ambil foto dari kamera terlebih dahulu.', false);
    return;
  }
  postJson('/api/students/face', { studentId: activeFaceStudentId, facePhotoBase64: modalFaceB64 }, function(res) {
    if (res.ok) closeFaceModal();
  });
}

function clearStudentFacePhoto() {
  if (!activeFaceStudentId) return;
  postJson('/api/students/face', { studentId: activeFaceStudentId, facePhotoBase64: '' }, function(res) {
    if (res.ok) closeFaceModal();
  });
}

function onDateChange() {
  var d = document.getElementById('datePicker').value;
  document.getElementById('btnXlsxDaily').href = '/api/export.xlsx?date=' + encodeURIComponent(d);
  document.getElementById('btnXlsxWeekly').href = '/api/export-weekly.xlsx?date=' + encodeURIComponent(d);
  document.getElementById('btnXlsxMonthly').href = '/api/export-monthly.xlsx?month=' + encodeURIComponent(d.substring(0, 7));
  document.getElementById('btnCsvDaily').href = '/api/export.csv?date=' + encodeURIComponent(d);
  document.getElementById('btnCsvWeekly').href = '/api/export-weekly.csv?date=' + encodeURIComponent(d);
  document.getElementById('btnCsvMonthly').href = '/api/export-monthly.csv?month=' + encodeURIComponent(d.substring(0, 7));
  fetchState();
}

function fetchState() {
  var d = document.getElementById('datePicker').value || '$today';
  fetch('/api/attendance?date=' + encodeURIComponent(d))
    .then(function(r) { return r.json(); })
    .then(function(data) {
      currentState = data;
      renderAll(data);
    })
    .catch(function(err) {
      console.error(err);
    });
}

function renderAll(data) {
  document.getElementById('hdrSchool').textContent = 'AbsenKu Server PC \u2022 ' + data.schoolName;
  document.getElementById('hdrMeta').textContent = 'Tanggal ' + data.dateKey + ' \u2022 Masuk ' +
    String(data.settings.startHour).padStart(2,'0') + ':' + String(data.settings.startMinute).padStart(2,'0') +
    ' (Toleransi ' + data.settings.lateToleranceMinutes + ' mnt)';
  document.getElementById('cloudPill').textContent = 'Cloud: ' + data.dailyRecaps.length + ' Harian \u2022 ' + data.monthlyRecaps.length + ' Bulanan';

  document.getElementById('kpiTotal').textContent = data.totalStudents;
  document.getElementById('kpiHadir').textContent = data.hadir;
  document.getElementById('kpiTelat').textContent = data.terlambat;
  document.getElementById('kpiSakitIzin').textContent = data.sakit + data.izin;
  document.getElementById('kpiAlfa').textContent = data.alfa;

  var holBanner = document.getElementById('holidayBanner');
  if (data.holiday) {
    holBanner.style.display = 'block';
    holBanner.textContent = 'Hari Libur Siswa: ' + data.holiday;
  } else {
    holBanner.style.display = 'none';
  }

  var sel = document.getElementById('classFilter');
  var prevVal = sel.value;
  var opts = '<option value="">Semua Kelas</option>';
  for (var i = 0; i < data.classes.length; i++) {
    var c = data.classes[i];
    opts += '<option value="' + esc(c.id) + '">' + esc(c.name) + '</option>';
  }
  sel.innerHTML = opts;
  sel.value = prevVal;

  var bSel = document.getElementById('bulkClassSelect');
  if (bSel) {
    var bPrev = bSel.value;
    var bOpts = '<option value="">Pilih Kelas...</option><option value="ALL">Semua Kelas (' + (data.students ? data.students.length : 0) + ' siswa)</option>';
    for (var j = 0; j < data.classes.length; j++) {
      var bc = data.classes[j];
      bOpts += '<option value="' + esc(bc.id) + '">' + esc(bc.name) + '</option>';
    }
    bSel.innerHTML = bOpts;
    if (bPrev) bSel.value = bPrev;
  }

  renderStudentTable();
  renderManageFaceTable();
  renderRecaps(data);
  renderHolidays(data);

  if (!settingsLoaded) {
    settingsLoaded = true;
    document.getElementById('setSchoolName').value = data.settings.schoolName || '';
    document.getElementById('setStartHour').value = data.settings.startHour;
    document.getElementById('setStartMinute').value = data.settings.startMinute;
    document.getElementById('setTolerance').value = data.settings.lateToleranceMinutes;
    document.getElementById('setFriHoliday').checked = !!data.settings.fridayHoliday;
    document.getElementById('setSatHoliday').checked = !!data.settings.saturdayHoliday;
    document.getElementById('setSunHoliday').checked = !!data.settings.sundayHoliday;
    document.getElementById('setBreakEnabled').checked = (data.settings.breakAttendanceEnabled !== false);
    document.getElementById('setBreakHour').value = (data.settings.breakReturnHour != null ? data.settings.breakReturnHour : 10);
    document.getElementById('setBreakMinute').value = (data.settings.breakReturnMinute != null ? data.settings.breakReturnMinute : 15);
    document.getElementById('setBreakTolerance').value = (data.settings.breakToleranceMinutes != null ? data.settings.breakToleranceMinutes : 10);
    document.getElementById('setFaceIdEnabled').checked = !!data.settings.faceIdEnabled;
    document.getElementById('setFaceMatchThreshold').value = (data.settings.faceMatchThreshold != null ? data.settings.faceMatchThreshold : 30);
  }
  updateCameraStatusUi(data.cameraLive);
}

function drawFaceOverlayOnCanvas() {
  var img = document.getElementById('liveCamImg');
  var cvs = document.getElementById('liveCamCanvas');
  if (!img || !cvs) return;
  var rect = img.getBoundingClientRect();
  var parentRect = img.parentElement.getBoundingClientRect();
  cvs.width = parentRect.width || 640;
  cvs.height = parentRect.height || 360;
  var ctx = cvs.getContext('2d');
  ctx.clearRect(0, 0, cvs.width, cvs.height);

  var cam = lastCamStatus;
  if (!cam || !cam.hasFrame || img.style.display === 'none' || !img.naturalWidth || !img.naturalHeight) return;
  if (cam.boxLeft == null || cam.boxLeft < 0 || cam.boxRight <= cam.boxLeft) return;

  // Compute rendered image region inside stage
  var scale = Math.min(cvs.width / img.naturalWidth, cvs.height / img.naturalHeight);
  var drawW = img.naturalWidth * scale;
  var drawH = img.naturalHeight * scale;
  var offX = (cvs.width - drawW) / 2;
  var offY = (cvs.height - drawH) / 2;

  var x = offX + cam.boxLeft * drawW;
  var y = offY + cam.boxTop * drawH;
  var w = (cam.boxRight - cam.boxLeft) * drawW;
  var h = (cam.boxBottom - cam.boxTop) * drawH;

  ctx.strokeStyle = cam.faceDetected ? '#10b981' : '#f59e0b';
  ctx.lineWidth = 3;
  ctx.strokeRect(x, y, w, h);

  var label = (cam.faceDetected ? 'Face ID ' : 'Scan ') + (cam.confidence > 0 ? cam.confidence + '%' : '');
  if (cam.lastMatchPassed && cam.lastMatchName && cam.lastMatchAtMs && (Date.now() - cam.lastMatchAtMs) < 8000) {
    label = cam.lastMatchName + ' (' + cam.lastMatchScore + '%)';
  }
  ctx.font = 'bold 13px system-ui,sans-serif';
  var tw = ctx.measureText(label).width + 14;
  ctx.fillStyle = cam.faceDetected ? '#10b981' : '#f59e0b';
  ctx.fillRect(x, Math.max(0, y - 24), tw, 22);
  ctx.fillStyle = '#ffffff';
  ctx.fillText(label, x + 7, Math.max(15, y - 8));
}

function updateCameraStatusUi(cam) {
  lastCamStatus = cam || null;
  var meta = document.getElementById('camStatusMeta');
  var badge = document.getElementById('camFaceBadge');
  var vTitle = document.getElementById('camVerdictTitle');
  var vPill = document.getElementById('camVerdictPill');
  var vBox = document.getElementById('camVerdictBox');
  if (!meta || !badge) return;

  if (cam && cam.hasFrame) {
    var confStr = cam.confidence > 0 ? (' \u2022 Deteksi ' + cam.confidence + '%') : '';
    meta.textContent = (cam.statusText || 'Kamera aktif') + confStr;
    badge.textContent = cam.faceDetected ? 'Wajah Terdeteksi' : 'Mencari Wajah';
    badge.style.background = cam.faceDetected ? '#d1fae5' : '#fef3c7';
    badge.style.color = cam.faceDetected ? '#065f46' : '#92400e';
  } else {
    meta.textContent = (cam && cam.statusText) ? cam.statusText : 'Menunggu kamera HP / USB...';
    badge.textContent = 'Standby';
    badge.style.background = '#e2e8f0';
    badge.style.color = '#475569';
  }

  if (cam && cam.lastMatchName && vTitle && vPill && vBox) {
    var scoreTxt = cam.lastMatchScore >= 0 ? (' \u2022 Kemiripan ' + cam.lastMatchScore + '%') : '';
    vTitle.textContent = cam.lastMatchName + scoreTxt + (cam.lastMatchMessage ? (' — ' + cam.lastMatchMessage) : '');
    if (cam.lastMatchPassed === true) {
      vPill.textContent = 'COCOK';
      vPill.style.background = '#d1fae5';
      vPill.style.color = '#065f46';
      vBox.style.background = '#f0fdf4';
    } else if (cam.lastMatchPassed === false) {
      vPill.textContent = 'DITOLAK';
      vPill.style.background = '#ffe4e6';
      vPill.style.color = '#be123c';
      vBox.style.background = '#fff1f2';
    }
  }
  drawFaceOverlayOnCanvas();
}

function refreshCameraNow() {
  var img = document.getElementById('liveCamImg');
  var ph = document.getElementById('liveCamPlaceholder');
  if (!img || !ph) return;
  var panel = document.getElementById('tabCamera');
  if (!panel || !panel.classList.contains('active')) return;
  var probe = new Image();
  probe.onload = function() {
    img.src = probe.src;
    img.style.display = 'block';
    ph.style.display = 'none';
    drawFaceOverlayOnCanvas();
  };
  probe.onerror = function() {
    img.style.display = 'none';
    ph.style.display = 'block';
    drawFaceOverlayOnCanvas();
  };
  probe.src = '/api/camera/frame.jpg?t=' + Date.now();
  fetch('/api/camera/status').then(function(r){ return r.json(); }).then(function(c){ updateCameraStatusUi(c); }).catch(function(){});
}

function avatarHtml(s) {
  if (s.facePhotoBase64) {
    return '<img class="avatar-thumb" src="data:image/jpeg;base64,' + esc(s.facePhotoBase64) + '" alt="Foto" />';
  }
  var init = (s.fullName || 'S').trim().charAt(0).toUpperCase();
  return '<span class="avatar-ph">' + esc(init) + '</span>';
}

function faceStatusBadge(s) {
  if (s.faceEnrolled) return '<span class="badge b-HADIR">Face ID Siap</span>';
  if (s.facePhotoBase64 && s.faceEnrolledAt === 'NO_FACE_DETECTED') return '<span class="badge b-ALFA">Wajah Tdk Jelas</span>';
  if (s.facePhotoBase64) return '<span class="badge b-TERLAMBAT">Diproses HP</span>';
  return '<span class="badge" style="background:#f1f5f9;color:#64748b;">Belum Ada</span>';
}

function renderStudentTable() {
  if (!currentState) return;
  var cls = document.getElementById('classFilter').value;
  var st = document.getElementById('statusFilter') ? document.getElementById('statusFilter').value : '';
  var q = (document.getElementById('searchInput').value || '').toLowerCase();
  var list = currentState.students.filter(function(s) {
    if (cls && s.classId !== cls) return false;
    if (st === 'SAKIT_IZIN') {
      if (s.status !== 'SAKIT' && s.status !== 'IZIN') return false;
    } else if (st === 'ALFA') {
      if (s.status !== 'ALFA' && s.status !== 'BELUM_ABSEN') return false;
    } else if (st && s.status !== st) {
      return false;
    }
    if (q) {
      var hay = (s.fullName + ' ' + s.nis + ' ' + s.rfidUid + ' ' + s.className).toLowerCase();
      if (hay.indexOf(q) === -1) return false;
    }
    return true;
  });

  var html = '';
  if (list.length === 0) {
    html = '<tr><td colspan="6" style="text-align:center;color:#64748b;padding:24px;">Tidak ada siswa yang sesuai filter.</td></tr>';
  } else {
    for (var i = 0; i < list.length; i++) {
      var s = list[i];
      var timeMeta = s.checkInTime ? (s.scanMethod + ' \u2022 ' + s.checkInTime + (s.lateMinutes > 0 ? ' (+' + s.lateMinutes + 'm)' : '')) : '-';
      var breakMeta = (s.afterBreakCheckInTime || s.afterBreakStatus) ? ('<br><small style="color:#006d5b;">Istirahat: ' + esc(s.afterBreakCheckInTime || '-') + ' (' + esc(s.afterBreakStatus || 'HADIR') + (s.afterBreakLateMinutes > 0 ? ' +' + s.afterBreakLateMinutes + 'm' : '') + ')</small>') : '';
      html += '<tr>' +
        '<td><div style="display:flex;align-items:center;gap:10px;">' + avatarHtml(s) + '<div><strong>' + esc(s.fullName) + '</strong><br><small style="color:#64748b;">NIS ' + esc(s.nis) + '</small></div></div></td>' +
        '<td>' + esc(s.className) + '</td>' +
        '<td><span class="badge b-' + esc(s.status) + '">' + esc(s.status) + '</span></td>' +
        '<td>' + esc(timeMeta) + breakMeta + '</td>' +
        '<td>' + faceStatusBadge(s) + ' <button class="btn btn-xs btn-ghost" onclick="openFaceModal(\'' + esc(s.id) + '\')">Foto Wajah</button></td>' +
        '<td style="white-space:nowrap;">' +
          '<button class="btn btn-xs btn-ghost" onclick="setStatus(\'' + esc(s.id) + '\',\'HADIR\')">Hadir</button> ' +
          '<button class="btn btn-xs btn-ghost" onclick="setStatus(\'' + esc(s.id) + '\',\'TERLAMBAT\')">Telat</button> ' +
          '<button class="btn btn-xs btn-ghost" onclick="setStatus(\'' + esc(s.id) + '\',\'SAKIT\')">Sakit</button> ' +
          '<button class="btn btn-xs btn-ghost" onclick="setStatus(\'' + esc(s.id) + '\',\'IZIN\')">Izin</button> ' +
          '<button class="btn btn-xs btn-danger" onclick="setStatus(\'' + esc(s.id) + '\',\'ALFA\')">Alfa</button>' +
        '</td>' +
      '</tr>';
    }
  }
  document.getElementById('studentTableBody').innerHTML = html;
}

function renderManageFaceTable() {
  var tbody = document.getElementById('manageFaceBody');
  if (!tbody || !currentState) return;
  var list = currentState.students || [];
  var html = '';
  for (var i = 0; i < list.length; i++) {
    var s = list[i];
    html += '<tr>' +
      '<td><div style="display:flex;align-items:center;gap:10px;">' + avatarHtml(s) + '<div><strong>' + esc(s.fullName) + '</strong><br><small style="color:#64748b;">NIS ' + esc(s.nis) + '</small></div></div></td>' +
      '<td>' + esc(s.className) + '</td>' +
      '<td>' + esc(s.rfidUid || '-') + '</td>' +
      '<td>' + faceStatusBadge(s) + '</td>' +
      '<td><button class="btn btn-xs btn-pri" onclick="openFaceModal(\'' + esc(s.id) + '\')">Upload / Kamera PC</button></td>' +
    '</tr>';
  }
  tbody.innerHTML = html || '<tr><td colspan="5" style="text-align:center;color:#64748b;">Belum ada data siswa.</td></tr>';
}

function renderRecaps(data) {
  document.getElementById('dailyRecapCount').textContent = data.dailyRecaps.length;
  var dHtml = '';
  if (data.dailyRecaps.length === 0) {
    dHtml = '<tr><td colspan="6" style="text-align:center;color:#64748b;">Belum ada arsip rekap harian di Cloud.</td></tr>';
  } else {
    for (var i = 0; i < data.dailyRecaps.length; i++) {
      var r = data.dailyRecaps[i];
      dHtml += '<tr>' +
        '<td><strong>' + esc(r.dateKey) + '</strong>' + (r.holidayTitle ? '<br><small style="color:#6d28d9;">' + esc(r.holidayTitle) + '</small>' : '') + '</td>' +
        '<td>' + r.hadirCount + '</td>' +
        '<td>' + r.terlambatCount + '</td>' +
        '<td>' + (r.sakitCount + r.izinCount) + '</td>' +
        '<td>' + r.alfaCount + '</td>' +
        '<td><strong>' + r.attendanceRate + '%</strong></td>' +
      '</tr>';
    }
  }
  document.getElementById('dailyRecapBody').innerHTML = dHtml;

  document.getElementById('monthlyRecapCount').textContent = data.monthlyRecaps.length;
  var mHtml = '';
  if (data.monthlyRecaps.length === 0) {
    mHtml = '<tr><td colspan="7" style="text-align:center;color:#64748b;">Belum ada arsip rekap bulanan di Cloud.</td></tr>';
  } else {
    for (var j = 0; j < data.monthlyRecaps.length; j++) {
      var m = data.monthlyRecaps[j];
      mHtml += '<tr>' +
        '<td><strong>' + esc(m.monthKey) + '</strong></td>' +
        '<td>' + m.effectiveDays + ' hr</td>' +
        '<td>' + m.hadirCount + '</td>' +
        '<td>' + m.terlambatCount + '</td>' +
        '<td>' + (m.sakitCount + m.izinCount) + '</td>' +
        '<td>' + m.alfaCount + '</td>' +
        '<td><strong>' + m.attendanceRate + '%</strong></td>' +
      '</tr>';
    }
  }
  document.getElementById('monthlyRecapBody').innerHTML = mHtml;
}

function renderHolidays(data) {
  var hHtml = '';
  if (data.holidays.length === 0) {
    hHtml = '<tr><td colspan="4" style="text-align:center;color:#64748b;">Belum ada hari libur khusus.</td></tr>';
  } else {
    for (var i = 0; i < data.holidays.length; i++) {
      var h = data.holidays[i];
      hHtml += '<tr>' +
        '<td>' + esc(h.dateKey) + '</td>' +
        '<td><strong>' + esc(h.title) + '</strong></td>' +
        '<td>' + esc(h.categoryLabel) + '</td>' +
        '<td><button class="btn btn-xs btn-danger" onclick="deleteHoliday(\'' + esc(h.id) + '\')">Hapus</button></td>' +
      '</tr>';
    }
  }
  document.getElementById('holidayTableBody').innerHTML = hHtml;
}

function postJson(url, body, onDone) {
  fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  })
  .then(function(r) { return r.json(); })
  .then(function(res) {
    showToast(res.message || 'Selesai', !!res.ok);
    fetchState();
    if (onDone) onDone(res);
  })
  .catch(function(err) {
    showToast('Gagal menghubungi server: ' + err, false);
  });
}

function setStatus(studentId, status) {
  var dateKey = document.getElementById('datePicker').value || '$today';
  var lateMinutes = (status === 'TERLAMBAT') ? 10 : 0;
  postJson('/api/attendance/manual', {
    studentId: studentId,
    dateKey: dateKey,
    status: status,
    lateMinutes: lateMinutes,
    notes: 'Diubah via Kontrol PC'
  });
}

var lanLastUsbCode = '';
var lanLastUsbAt = 0;
var lanUsbWedgeBuf = '';
var lanUsbWedgeCount = 0;
var lanUsbWedgeStartAt = 0;
var lanUsbWedgeLastAt = 0;
var lanUsbSuppressButtonUntil = 0;
var lanUsbIdleTimer = null;
var lanInputIdleTimer = null;
var lanInputLastAt = 0;
var lanInputFastCount = 0;
var lanSerialPort = null;
var lanSerialReader = null;
var lanSerialActive = false;
var lanHidDevice = null;
var lanHidActive = false;
var lanHidCarry = '';
var lanHidTimer = null;
var lanHidPrevKeys = {};

function cleanLanUsbPayload(raw) {
  var s = String(raw || '').replace(/[\u0000\u0002\u0003\r\n\t]+/g, '').trim();
  s = s.replace(/^](?:Q\d|C\d|E\d|A\d|d\d|[A-Za-z]\d)(?=.{3,})/, '');
  if (/^absenku;/i.test(s)) s = 'ABSENKU:' + s.slice(8);
  else if (/^absenku_server;/i.test(s)) s = 'ABSENKU_SERVER:' + s.slice(15);
  return s;
}
function playLanScanTone(isOk) {
  try {
    var AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    var ctx = new AC();
    var osc = ctx.createOscillator();
    var gain = ctx.createGain();
    osc.type = isOk ? 'sine' : 'square';
    osc.frequency.value = isOk ? 920 : 320;
    gain.gain.setValueAtTime(0.08, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + (isOk ? 0.14 : 0.24));
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + (isOk ? 0.15 : 0.25));
  } catch (_) {}
}
function isLanTextFocusEl(el) {
  if (!el) return false;
  if (el.isContentEditable) return true;
  var tag = el.tagName ? el.tagName.toUpperCase() : '';
  if (tag === 'TEXTAREA') return true;
  if (tag !== 'INPUT') return false;
  var t = String(el.type || 'text').toLowerCase();
  return t === '' || t === 'text' || t === 'search' || t === 'password' || t === 'email' || t === 'url' || t === 'tel' || t === 'number' || t === 'date' || t === 'file';
}
function detectLanScanMethod(code, selected) {
  if (selected === 'QR' || selected === 'RFID') return selected;
  var clean = cleanLanUsbPayload(code);
  var lower = clean.toLowerCase();
  if (/^absenku[:;]/i.test(lower) || /^absenku_pc\|/i.test(lower) || /^absenku_server[:;]/i.test(lower) || /^srv-/i.test(lower) || /^https?:\/\//i.test(lower) || clean.charAt(0) === '{') {
    return 'QR';
  }
  var hexCand = clean.replace(/[:\s-]/g, '');
  var isHexRfid = /^[0-9A-Fa-f]{6,20}$/.test(hexCand) && (hexCand.length % 2 === 0) && !/[_\/|.]/.test(clean);
  var isDecRfid = /^[0-9]{6,16}$/.test(clean);
  if (!(isHexRfid || isDecRfid)) return 'QR';
  var list = (currentState && currentState.students) ? currentState.students : [];
  for (var i = 0; i < list.length; i++) {
    var s = list[i];
    var sR = String(s.rfidUid || '').trim().toUpperCase().replace(/[:\s-]/g, '');
    if (sR && sR === hexCand.toUpperCase()) return 'RFID';
    if (String(s.qrCode || '').trim().toLowerCase() === lower || String(s.nis || '').trim().toLowerCase() === lower) return 'QR';
  }
  return 'RFID';
}
function dispatchLanUsbScan(rawCode, sourceLabel) {
  if (lanUsbIdleTimer) { clearTimeout(lanUsbIdleTimer); lanUsbIdleTimer = null; }
  if (lanInputIdleTimer) { clearTimeout(lanInputIdleTimer); lanInputIdleTimer = null; }
  lanInputFastCount = 0;
  var code = cleanLanUsbPayload(rawCode);
  if (code.length < 3) return;
  var now = Date.now();
  if (code === lanLastUsbCode && (now - lanLastUsbAt) < 1100) return;
  lanLastUsbCode = code;
  lanLastUsbAt = now;

  var input = document.getElementById('scanCodeInput');
  if (input) input.value = '';
  var selMethod = (document.getElementById('scanMethodSelect') || {}).value || 'AUTO';
  var method = detectLanScanMethod(code, selMethod);
  var session = (document.getElementById('scanSessionSelect') || {}).value || 'MORNING';
  var allowOnHoliday = !!(document.getElementById('scanAllowHoliday') || {}).checked;
  var box = document.getElementById('scanResultBox');
  if (box) {
    box.innerHTML = '<div style="padding:12px 14px;border-radius:12px;font-weight:600;background:#e0f2fe;color:#075985;">Memproses ' + esc(sourceLabel || method) + ': ' + esc(code) + '...</div>';
  }
  postJson('/api/scan', { code: code, method: method, session: session, allowOnHoliday: allowOnHoliday }, function(res) {
    var msgText = String((res && res.message) || '');
    var isAlready = /sudah absen|sudah tercatat/i.test(msgText);
    var bgStyle = (res && res.ok)
      ? 'background:#d1fae5;color:#065f46;border:1px solid #a7f3d0;'
      : (isAlready ? 'background:#fef3c7;color:#92400e;border:1px solid #fde68a;' : 'background:#fee2e2;color:#991b1b;border:1px solid #fecaca;');
    var tagTitle = (res && res.ok) ? 'BERHASIL TERCATAT' : (isAlready ? 'SUDAH ABSEN' : 'GAGAL / TIDAK TERDAFTAR');
    playLanScanTone(!!(res && res.ok) || isAlready);
    if (box) {
      box.innerHTML = '<div style="padding:12px 14px;border-radius:12px;' + bgStyle + '">' +
        '<div style="font-size:11px;font-weight:800;letter-spacing:.4px;margin-bottom:3px;">[' + esc(sourceLabel || method) + '] ' + tagTitle + '</div>' +
        '<div style="font-size:14px;font-weight:700;">' + esc(msgText) + '</div></div>';
    }
    if (typeof fetchState === 'function') fetchState();
    if (input) {
      input.value = '';
      var tabEl = document.getElementById('tabScanner');
      if (tabEl && tabEl.classList.contains('active')) input.focus();
    }
  });
}
function toggleLanUsbGlobal() {
  var chk = document.getElementById('chkLanUsbGlobal');
  var badge = document.getElementById('lanUsbBadge');
  if (!badge || lanSerialActive || lanHidActive) return;
  if (chk && chk.checked) {
    badge.textContent = 'USB HID Auto Siap';
    badge.style.background = '#d1fae5';
    badge.style.color = '#065f46';
  } else {
    badge.textContent = 'USB Manual Kolom';
    badge.style.background = '#e2e8f0';
    badge.style.color = '#475569';
  }
}
function fetchLanUsbDevices(notify) {
  var txtEl = document.getElementById('lanUsbDetectedText');
  fetch('/api/usb-devices', { headers: authHeaders() })
    .then(function(r) { return r.json(); })
    .then(function(d) {
      if (txtEl && d && d.summary) {
        txtEl.textContent = 'HP USB: ' + d.summary + ' (Di PC: langsung scan HID atau klik Hubungkan USB HID/COM)';
      }
      if (notify) showToast((d && d.summary) ? d.summary : 'Cek USB selesai.', true);
    })
    .catch(function() {
      if (txtEl) txtEl.textContent = 'Siap menangkap scan USB QR (HC-P10) / HID / Serial dari PC.';
    });
}
function isLanButtonLikeEl(el) {
  if (!el || !el.tagName) return false;
  var tag = el.tagName.toUpperCase();
  if (tag === 'BUTTON' || tag === 'SUMMARY') return true;
  if (tag === 'A' && el.hasAttribute('href')) return true;
  if (tag === 'INPUT') {
    var t = String(el.type || '').toLowerCase();
    return t === 'button' || t === 'submit' || t === 'reset' || t === 'checkbox' || t === 'radio';
  }
  return false;
}
function resolveLanUsbKeyChar(e) {
  if (e && e.key && e.key.length === 1) return e.key;
  var code = e && e.code ? String(e.code) : '';
  if (!code) return '';
  var shift = !!(e && e.shiftKey);
  if (/^Digit[0-9]$/.test(code)) {
    var d = code.slice(5);
    if (!shift) return d;
    return { '1':'!', '2':'@', '3':'#', '4':'$', '5':'%', '6':'^', '7':'&', '8':'*', '9':'(', '0':')' }[d] || d;
  }
  if (/^Numpad[0-9]$/.test(code)) return code.slice(6);
  if (/^Key[A-Z]$/.test(code)) {
    var ch = code.slice(3);
    return shift ? ch : ch.toLowerCase();
  }
  var map = {
    Minus: shift ? '_' : '-',
    Equal: shift ? '+' : '=',
    BracketLeft: shift ? '{' : '[',
    BracketRight: shift ? '}' : ']',
    Backslash: shift ? '|' : '\\',
    Semicolon: shift ? ':' : ';',
    Quote: shift ? '"' : "'",
    Comma: shift ? '<' : ',',
    Period: shift ? '>' : '.',
    Slash: shift ? '?' : '/',
    Space: ' ',
    NumpadDivide: '/',
    NumpadMultiply: '*',
    NumpadSubtract: '-',
    NumpadAdd: '+',
    NumpadDecimal: '.'
  };
  return map[code] || '';
}
function lanHidUsageToChar(usageId, shift) {
  if (usageId >= 0x04 && usageId <= 0x1D) {
    var ch = String.fromCharCode(97 + (usageId - 0x04));
    return shift ? ch.toUpperCase() : ch;
  }
  if (usageId >= 0x1E && usageId <= 0x26) {
    if (shift) return ['!','@','#','$','%','^','&','*','('][usageId - 0x1E];
    return String(1 + (usageId - 0x1E));
  }
  if (usageId === 0x27) return shift ? ')' : '0';
  if (usageId === 0x28 || usageId === 0x58 || usageId === 0x2B) return '\n';
  if (usageId === 0x2C) return ' ';
  var sym = {
    0x2D: shift ? '_' : '-', 0x2E: shift ? '+' : '=',
    0x2F: shift ? '{' : '[', 0x30: shift ? '}' : ']',
    0x31: shift ? '|' : '\\', 0x33: shift ? ':' : ';',
    0x34: shift ? '"' : "'", 0x36: shift ? '<' : ',',
    0x37: shift ? '>' : '.', 0x38: shift ? '?' : '/',
    0x62: '0'
  };
  if (sym[usageId]) return sym[usageId];
  if (usageId >= 0x59 && usageId <= 0x61) return String(1 + (usageId - 0x59));
  return '';
}
function extractLanHidPosText(dataView) {
  if (!dataView || dataView.byteLength === 0) return '';
  var bytes = new Uint8Array(dataView.buffer, dataView.byteOffset, dataView.byteLength);
  var isBootKbd = bytes.length >= 3 && bytes.length <= 8 && (bytes[1] & 0xFF) === 0;
  if (isBootKbd) {
    for (var bi = 2; bi < bytes.length; bi++) {
      var u = bytes[bi] & 0xFF;
      if (u !== 0 && (u < 0x04 || u > 0x65)) { isBootKbd = false; break; }
    }
  }
  if (isBootKbd) {
    var mod = bytes[0] & 0xFF;
    var shift = (mod & 0x22) !== 0;
    var curKeys = {};
    var kbdOut = '';
    for (var ki = 2; ki < bytes.length; ki++) {
      var usage = bytes[ki] & 0xFF;
      if (usage !== 0) {
        curKeys[usage] = true;
        if (!lanHidPrevKeys[usage]) kbdOut += lanHidUsageToChar(usage, shift);
      }
    }
    lanHidPrevKeys = curKeys;
    return kbdOut;
  }
  var utfDecoder = (typeof TextDecoder !== 'undefined') ? new TextDecoder('utf-8') : null;
  if (bytes.length >= 3) {
    var b0 = bytes[0] & 0xFF;
    var b1 = bytes[1] & 0xFF;
    if (b1 > 0 && b1 <= bytes.length - 2) {
      var trailZero = true;
      for (var tz = 2 + b1; tz < bytes.length; tz++) {
        if ((bytes[tz] & 0xFF) !== 0) { trailZero = false; break; }
      }
      var nonPrintableId = (b0 < 0x20 || b0 > 0x7E);
      if (nonPrintableId || (bytes.length >= 8 && trailZero)) {
        var end1 = 2 + b1;
        while (end1 > 2 && (bytes[end1 - 1] & 0xFF) === 0) end1--;
        if (end1 > 2) {
          var sl1 = bytes.subarray(2, end1);
          if (utfDecoder) return utfDecoder.decode(sl1);
          var s1 = '';
          for (var j = 0; j < sl1.length; j++) s1 += String.fromCharCode(sl1[j] & 0xFF);
          return s1;
        }
      }
    }
    if (b0 > 0 && b0 <= bytes.length - 1 && (b0 >= 3 || (bytes[1] >= 0x20 && bytes[1] <= 0x7E))) {
      var ok0 = true;
      for (var i = 1; i <= b0; i++) {
        var ch = bytes[i] & 0xFF;
        if (!(ch === 10 || ch === 13 || ch === 9 || (ch >= 32 && ch <= 126))) { ok0 = false; break; }
      }
      if (ok0) {
        var sl0 = bytes.subarray(1, 1 + b0);
        if (utfDecoder) return utfDecoder.decode(sl0);
        var s0 = '';
        for (var m = 0; m < sl0.length; m++) s0 += String.fromCharCode(sl0[m] & 0xFF);
        return s0;
      }
    }
  }
  var cleanBytes = [];
  for (var k = 0; k < bytes.length; k++) {
    var c = bytes[k] & 0xFF;
    if (c !== 0) cleanBytes.push(c);
  }
  if (!cleanBytes.length) return '';
  if (utfDecoder) return utfDecoder.decode(new Uint8Array(cleanBytes));
  var raw = '';
  for (var r = 0; r < cleanBytes.length; r++) {
    var rc = cleanBytes[r];
    if (rc === 10 || rc === 13 || rc === 9 || (rc >= 32 && rc <= 126)) raw += String.fromCharCode(rc);
  }
  return raw;
}
function handleLanHidReport(ev) {
  var txt = extractLanHidPosText(ev && ev.data);
  if (!txt) return;
  if (lanHidTimer) { clearTimeout(lanHidTimer); lanHidTimer = null; }
  lanHidCarry += txt;
  var lines = lanHidCarry.split(/[\r\n\t\u0003]+/);
  lanHidCarry = lines.pop() || '';
  for (var i = 0; i < lines.length; i++) {
    var ln = cleanLanUsbPayload(lines[i]);
    if (ln.length >= 3) dispatchLanUsbScan(ln, 'USB HID Direct');
  }
  if (cleanLanUsbPayload(lanHidCarry).length >= 3) {
    lanHidTimer = setTimeout(function() {
      var rem = cleanLanUsbPayload(lanHidCarry);
      lanHidCarry = '';
      if (rem.length >= 3) dispatchLanUsbScan(rem, 'USB HID Direct');
    }, 180);
  }
}
function hasReadableLanHidCollection(dev) {
  if (!dev || !dev.collections || !dev.collections.length) return true;
  for (var i = 0; i < dev.collections.length; i++) {
    var c = dev.collections[i];
    if (!c) continue;
    var isProtectedBoot = (c.usagePage === 1 && (c.usage === 2 || c.usage === 6 || c.usage === 7));
    if (!isProtectedBoot && ((c.inputReports && c.inputReports.length > 0) || c.usagePage >= 0x80)) {
      return true;
    }
  }
  return false;
}
async function openLanHidDevice(dev, silent) {
  if (!dev) return false;
  var btn = document.getElementById('btnLanHidConnect');
  var badge = document.getElementById('lanUsbBadge');
  if (lanHidDevice && lanHidDevice !== dev) {
    try { lanHidDevice.removeEventListener('inputreport', handleLanHidReport); } catch (_) {}
    try { if (lanHidDevice.opened) await lanHidDevice.close(); } catch (_) {}
  }
  lanHidDevice = dev;
  lanHidPrevKeys = {};
  if (!lanHidDevice.opened) await lanHidDevice.open();
  lanHidDevice.removeEventListener('inputreport', handleLanHidReport);
  lanHidDevice.addEventListener('inputreport', handleLanHidReport);
  lanHidActive = true;
  if (btn) { btn.textContent = 'Putuskan USB HID'; btn.blur(); }
  var readableHidPos = hasReadableLanHidCollection(lanHidDevice);
  var nameLabel = lanHidDevice.productName || 'Scanner USB';
  if (badge) {
    badge.textContent = readableHidPos ? ('WebHID: ' + nameLabel) : ('USB HID Keyboard: ' + nameLabel);
    badge.style.background = readableHidPos ? '#dbeafe' : '#d1fae5';
    badge.style.color = readableHidPos ? '#1e40af' : '#065f46';
  }
  if (!silent) {
    if (readableHidPos) {
      showToast('USB HID terhubung otomatis: ' + nameLabel + '. Langsung tempel QR ke reader!', true);
    } else {
      showToast('Mode USB HID Keyboard terdeteksi (' + nameLabel + '). Langsung tempel QR tanpa klik Hubungkan lagi!', true);
    }
  }
  return true;
}
async function autoReconnectLanUsbHid() {
  if (!navigator || !('hid' in navigator)) return;
  try {
    var devs = await navigator.hid.getDevices();
    if (devs && devs.length && !lanHidActive) {
      await openLanHidDevice(devs[0], true);
    }
  } catch (_) {}
}
async function autoReconnectLanUsbSerial() {
  if (!navigator || !('serial' in navigator) || lanSerialActive) return;
  try {
    var ports = await navigator.serial.getPorts();
    if (ports && ports.length) {
      var baud = parseInt((document.getElementById('lanSerialBaud') || {}).value || '9600', 10) || 9600;
      await startLanSerialPortLoop(ports[0], baud, true);
    }
  } catch (_) {}
}
if (typeof navigator !== 'undefined' && 'hid' in navigator && navigator.hid && navigator.hid.addEventListener) {
  navigator.hid.addEventListener('connect', function(ev) {
    if (ev && ev.device && !lanHidActive) {
      openLanHidDevice(ev.device, false).catch(function() {});
    }
  });
  navigator.hid.addEventListener('disconnect', function(ev) {
    if (ev && lanHidDevice && ev.device === lanHidDevice) {
      lanHidActive = false;
      lanHidDevice = null;
      lanHidCarry = '';
      var btn = document.getElementById('btnLanHidConnect');
      if (btn) btn.textContent = 'Hubungkan USB HID';
      toggleLanUsbGlobal();
    }
  });
}
async function toggleLanUsbHid() {
  var btn = document.getElementById('btnLanHidConnect');
  if (btn) btn.blur();
  if (lanHidActive) {
    lanHidActive = false;
    if (lanHidTimer) { clearTimeout(lanHidTimer); lanHidTimer = null; }
    lanHidCarry = '';
    lanHidPrevKeys = {};
    try { if (lanHidDevice) { lanHidDevice.removeEventListener('inputreport', handleLanHidReport); await lanHidDevice.close(); } } catch (_) {}
    lanHidDevice = null;
    if (btn) btn.textContent = 'Hubungkan USB HID';
    toggleLanUsbGlobal();
    showToast('Koneksi WebHID diputuskan.', true);
    return;
  }
  if (!navigator || !('hid' in navigator)) {
    showToast('Browser ini langsung membaca scanner sebagai USB HID Keyboard. Tempel QR langsung ke HC-P10!', true);
    return;
  }
  try {
    var granted = await navigator.hid.getDevices();
    if (granted && granted.length) {
      await openLanHidDevice(granted[0], false);
      return;
    }
    var devs = await navigator.hid.requestDevice({ filters: [] });
    if (!devs || !devs.length) return;
    await openLanHidDevice(devs[0], false);
  } catch (err) {
    lanHidActive = false;
    if (btn) btn.textContent = 'Hubungkan USB HID';
    toggleLanUsbGlobal();
    if (err && err.name !== 'NotFoundError') {
      showToast('Gagal membuka USB HID: ' + (err.message || err), false);
    }
  }
}
async function startLanSerialPortLoop(port, baud, silent) {
  var btn = document.getElementById('btnLanSerialConnect');
  var badge = document.getElementById('lanUsbBadge');
  lanSerialPort = port;
  if (!lanSerialPort.readable) await lanSerialPort.open({ baudRate: baud });
  lanSerialActive = true;
  if (btn) { btn.textContent = 'Putuskan USB-COM'; btn.blur(); }
  if (badge) {
    badge.textContent = 'USB-COM (' + baud + ' bps)';
    badge.style.background = '#dbeafe';
    badge.style.color = '#1e40af';
  }
  if (!silent) showToast('USB QR/RFID Serial terhubung (' + baud + ' bps)!', true);
  var decoder = new TextDecoder();
  var carry = '';
  var carryTimer = null;
  while (lanSerialActive && lanSerialPort && lanSerialPort.readable) {
    lanSerialReader = lanSerialPort.readable.getReader();
    try {
      while (lanSerialActive) {
        var res = await lanSerialReader.read();
        if (res.done) break;
        if (res.value) {
          if (carryTimer) { clearTimeout(carryTimer); carryTimer = null; }
          carry += decoder.decode(res.value, { stream: true });
          var lines = carry.split(/[\r\n\t\u0003]+/);
          carry = lines.pop() || '';
          for (var i = 0; i < lines.length; i++) {
            var ln = cleanLanUsbPayload(lines[i]);
            if (ln.length >= 3) dispatchLanUsbScan(ln, 'USB-COM');
          }
          if (cleanLanUsbPayload(carry).length >= 3) {
            carryTimer = setTimeout(function() {
              var rem = cleanLanUsbPayload(carry);
              carry = '';
              if (rem.length >= 3) dispatchLanUsbScan(rem, 'USB-COM');
            }, 160);
          }
        }
      }
    } finally {
      if (carryTimer) { clearTimeout(carryTimer); carryTimer = null; }
      try { lanSerialReader.releaseLock(); } catch (_) {}
    }
  }
}
async function toggleLanUsbSerial() {
  var btn = document.getElementById('btnLanSerialConnect');
  if (btn) btn.blur();
  if (lanSerialActive) {
    lanSerialActive = false;
    try { if (lanSerialReader) await lanSerialReader.cancel(); } catch (_) {}
    try { if (lanSerialPort) await lanSerialPort.close(); } catch (_) {}
    lanSerialReader = null;
    lanSerialPort = null;
    if (btn) btn.textContent = 'Hubungkan USB-COM';
    toggleLanUsbGlobal();
    showToast('Koneksi USB-COM Serial diputuskan.', true);
    return;
  }
  if (!navigator || !('serial' in navigator)) {
    showToast('Mode USB-COM Serial butuh Chrome/Edge via localhost atau HTTPS. Gunakan mode USB HID Auto (langsung scan)!', false);
    return;
  }
  try {
    var baud = parseInt((document.getElementById('lanSerialBaud') || {}).value || '9600', 10) || 9600;
    var port = await navigator.serial.requestPort();
    await startLanSerialPortLoop(port, baud, false);
  } catch (err) {
    lanSerialActive = false;
    if (btn) btn.textContent = 'Hubungkan USB-COM';
    toggleLanUsbGlobal();
    if (err && err.name !== 'NotFoundError') {
      showToast('Gagal membuka USB-COM Serial: ' + (err.message || err), false);
    }
  }
}
(function bindLanScanInput() {
  var inp = document.getElementById('scanCodeInput');
  if (!inp) return;
  inp.addEventListener('input', function() {
    var val = String(inp.value || '');
    if (val.indexOf('\n') >= 0 || val.indexOf('\r') >= 0 || val.indexOf('\t') >= 0) {
      dispatchLanUsbScan(val, 'USB Scanner');
      return;
    }
    var now = Date.now();
    var dt = now - lanInputLastAt;
    lanInputLastAt = now;
    if (dt > 0 && dt <= 95) lanInputFastCount++;
    else if (dt > 320) lanInputFastCount = 0;
    if (lanInputIdleTimer) { clearTimeout(lanInputIdleTimer); lanInputIdleTimer = null; }
    var clean = cleanLanUsbPayload(val);
    if (clean.length >= 4 && (lanInputFastCount >= 2 || (/^absenku[:;_]/i.test(clean) && clean.length >= 10))) {
      lanInputIdleTimer = setTimeout(function() {
        var cur = cleanLanUsbPayload(inp.value);
        if (cur.length >= 4) dispatchLanUsbScan(cur, 'USB Scanner');
      }, 180);
    }
  });
})();
document.addEventListener('keydown', function(e) {
  var active = document.activeElement;
  var scanInp = document.getElementById('scanCodeInput');
  var chk = document.getElementById('chkLanUsbGlobal');
  var now = Date.now();
  var isCtrlTerminator = e.ctrlKey && !e.altKey && !e.metaKey && (e.key === 'j' || e.key === 'J' || e.key === 'm' || e.key === 'M');
  if (isCtrlTerminator) {
    if (active === scanInp && scanInp && cleanLanUsbPayload(scanInp.value).length >= 3) {
      e.preventDefault();
      e.stopPropagation();
      dispatchLanUsbScan(scanInp.value, 'USB Scanner');
      return;
    }
    if (chk && chk.checked && !isLanTextFocusEl(active) && lanUsbWedgeBuf.length > 0) {
      var candCtrl = cleanLanUsbPayload(lanUsbWedgeBuf);
      var okCtrl = candCtrl.length >= 3 && (lanUsbWedgeCount >= 1 || candCtrl.length >= 4);
      lanUsbWedgeBuf = '';
      lanUsbWedgeCount = 0;
      if (lanUsbIdleTimer) { clearTimeout(lanUsbIdleTimer); lanUsbIdleTimer = null; }
      if (okCtrl) {
        e.preventDefault();
        e.stopPropagation();
        dispatchLanUsbScan(candCtrl, 'USB HID');
      }
      return;
    }
  }
  if (e.ctrlKey || e.altKey || e.metaKey) return;
  if (e.key === 'Shift' || e.key === 'CapsLock' || e.key === 'NumLock' || e.key === 'ScrollLock' || e.key === 'Control' || e.key === 'Alt' || e.key === 'Meta') return;
  if (active === scanInp && (e.key === 'Tab' || e.key === 'Enter') && scanInp && cleanLanUsbPayload(scanInp.value).length >= 3) {
    e.preventDefault();
    dispatchLanUsbScan(scanInp.value, 'USB Scanner');
    return;
  }
  if (!chk || !chk.checked) return;
  if (isLanTextFocusEl(active)) return;

  var delta = now - lanUsbWedgeLastAt;
  if (active && active.tagName && active.tagName.toUpperCase() === 'SELECT' && e.key && e.key.length === 1 && (lanUsbWedgeCount >= 1 || delta <= 420)) {
    e.preventDefault();
    if (active.blur) active.blur();
  }
  if (delta > 420) {
    lanUsbWedgeBuf = '';
    lanUsbWedgeCount = 0;
    lanUsbWedgeStartAt = now;
  } else if (!lanUsbWedgeBuf) {
    lanUsbWedgeStartAt = now;
  }
  lanUsbWedgeLastAt = now;
  if (lanUsbIdleTimer) { clearTimeout(lanUsbIdleTimer); lanUsbIdleTimer = null; }

  if (e.key === 'Enter' || e.key === 'Tab') {
    var cand = cleanLanUsbPayload(lanUsbWedgeBuf);
    var elapsed = now - lanUsbWedgeStartAt;
    var okBurst = cand.length >= 3 && (lanUsbWedgeCount >= 1 || /^absenku[:;_]/i.test(cand) || /^srv-/i.test(cand) || (cand.length >= 4 && elapsed <= 2200));
    lanUsbWedgeBuf = '';
    lanUsbWedgeCount = 0;
    if (okBurst) {
      e.preventDefault();
      e.stopPropagation();
      lanUsbSuppressButtonUntil = now + 700;
      if (isLanButtonLikeEl(active) && active.blur) active.blur();
      dispatchLanUsbScan(cand, 'USB HID');
      return;
    }
    if (now < lanUsbSuppressButtonUntil && isLanButtonLikeEl(active)) {
      e.preventDefault();
      e.stopPropagation();
    }
    return;
  }
  if ((e.key === ' ' || e.code === 'Space') && isLanButtonLikeEl(active) && (lanUsbWedgeBuf.length > 0 || now < lanUsbSuppressButtonUntil)) {
    e.preventDefault();
    e.stopPropagation();
  }
  var keyCh = resolveLanUsbKeyChar(e);
  if (keyCh) {
    if (delta <= 420 || !lanUsbWedgeBuf) {
      if (lanUsbWedgeBuf.length > 0) lanUsbWedgeCount++;
      if (lanUsbWedgeBuf.length < 512) lanUsbWedgeBuf += keyCh;
      lanUsbSuppressButtonUntil = now + 700;
      if (isLanButtonLikeEl(active) && active.blur && (lanUsbWedgeCount >= 1 || lanUsbWedgeBuf.length >= 2)) {
        active.blur();
      }
      var curCand = cleanLanUsbPayload(lanUsbWedgeBuf);
      if (curCand.length >= 3 && (lanUsbWedgeCount >= 1 || /^absenku[:;_]/i.test(curCand))) {
        lanUsbIdleTimer = setTimeout(function() {
          var finalCand = cleanLanUsbPayload(lanUsbWedgeBuf);
          var count = lanUsbWedgeCount;
          lanUsbWedgeBuf = '';
          lanUsbWedgeCount = 0;
          if (finalCand.length >= 3 && (count >= 1 || /^absenku[:;_]/i.test(finalCand) || finalCand.length >= 4)) {
            dispatchLanUsbScan(finalCand, 'USB HID');
          }
        }, 200);
      }
    }
  }
}, true);
document.addEventListener('keyup', function(e) {
  var active = document.activeElement;
  if (Date.now() < lanUsbSuppressButtonUntil && isLanButtonLikeEl(active) && (e.key === 'Enter' || e.key === ' ')) {
    e.preventDefault();
    e.stopPropagation();
    if (active.blur) active.blur();
  }
}, true);

function submitPcScan(ev) {
  ev.preventDefault();
  var input = document.getElementById('scanCodeInput');
  var code = input.value.trim();
  if (!code) return;
  dispatchLanUsbScan(code, 'Input PC');
}

function syncRecapCloud() {
  var dateKey = document.getElementById('datePicker').value || '$today';
  postJson('/api/sync-recap', { dateKey: dateKey });
}

function submitSettings(ev) {
  ev.preventDefault();
  postJson('/api/settings', {
    schoolName: document.getElementById('setSchoolName').value,
    startHour: parseInt(document.getElementById('setStartHour').value, 10) || 7,
    startMinute: parseInt(document.getElementById('setStartMinute').value, 10) || 0,
    lateToleranceMinutes: parseInt(document.getElementById('setTolerance').value, 10) || 15,
    fridayHoliday: document.getElementById('setFriHoliday').checked,
    saturdayHoliday: document.getElementById('setSatHoliday').checked,
    sundayHoliday: document.getElementById('setSunHoliday').checked,
    breakAttendanceEnabled: document.getElementById('setBreakEnabled').checked,
    breakReturnHour: parseInt(document.getElementById('setBreakHour').value, 10) || 10,
    breakReturnMinute: parseInt(document.getElementById('setBreakMinute').value, 10) || 15,
    breakToleranceMinutes: parseInt(document.getElementById('setBreakTolerance').value, 10) || 10,
    faceIdEnabled: !!document.getElementById('setFaceIdEnabled').checked,
    faceMatchThreshold: parseInt(document.getElementById('setFaceMatchThreshold').value, 10) || 30
  });
}

function submitAddHoliday(ev) {
  ev.preventDefault();
  postJson('/api/holidays', {
    dateKey: document.getElementById('holDate').value,
    title: document.getElementById('holTitle').value,
    category: document.getElementById('holCategory').value
  }, function(res) {
    if (res.ok) document.getElementById('holTitle').value = '';
  });
}

function deleteHoliday(id) {
  postJson('/api/holidays/delete', { id: id });
}

function submitAddStudent(ev) {
  ev.preventDefault();
  postJson('/api/students', {
    nis: document.getElementById('stuNis').value,
    fullName: document.getElementById('stuName').value,
    className: document.getElementById('stuClass').value,
    rfidUid: document.getElementById('stuRfid').value,
    parentPhone: document.getElementById('stuPhone').value,
    facePhotoBase64: pendingNewStudentFaceB64 || ''
  }, function(res) {
    if (res.ok) {
      document.getElementById('stuNis').value = '';
      document.getElementById('stuName').value = '';
      document.getElementById('stuRfid').value = '';
      document.getElementById('stuPhone').value = '';
      document.getElementById('newStuFaceFile').value = '';
      pendingNewStudentFaceB64 = '';
      document.getElementById('newStuFacePreview').style.display = 'none';
    }
  });
}

function submitBulkClass(status) {
  var bSel = document.getElementById('bulkClassSelect');
  var classId = bSel ? bSel.value : '';
  if (!classId) {
    showToast('Pilih kelas terlebih dahulu untuk absen 1 kelas.', false);
    return;
  }
  var className = bSel.options[bSel.selectedIndex] ? bSel.options[bSel.selectedIndex].text : '';
  var session = (document.getElementById('bulkSessionSelect') || {}).value || 'MORNING';
  var dateKey = document.getElementById('datePicker').value || '$today';
  if (!confirm('Tandai seluruh siswa pada "' + className + '" sebagai ' + status + ' (' + dateKey + ')?')) return;
  postJson('/api/attendance/bulk-class', {
    classId: classId,
    className: className,
    dateKey: dateKey,
    status: status,
    session: session
  });
}

function confirmFormatStudents() {
  var clearAtt = !!document.getElementById('fmtClearAtt').checked;
  var clearCls = !!document.getElementById('fmtClearCls').checked;
  if (!confirm('PERINGATAN: Semua data siswa akan dihapus permanen! Lanjutkan format data siswa?')) return;
  postJson('/api/students/format', {
    clearAttendance: clearAtt,
    clearClasses: clearCls
  });
}

fetchState();
fetchLanUsbDevices(false);
setInterval(fetchState, 4000);
setInterval(function() { fetchLanUsbDevices(false); }, 7000);
setInterval(refreshCameraNow, 650);
autoReconnectLanUsbHid();
autoReconnectLanUsbSerial();
</script>
</body>
</html>"""
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    fun resolveLocalIpAddresses(): List<String> {
        val scored = mutableListOf<Pair<Int, String>>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val ifaceName = iface.name.orEmpty().lowercase()
                val ifaceBonus = when {
                    ifaceName.startsWith("wlan") || ifaceName.startsWith("ap") || ifaceName.startsWith("swlan") -> 30
                    ifaceName.startsWith("tun") || ifaceName.startsWith("tailscale") -> 25
                    ifaceName.startsWith("eth") || ifaceName.startsWith("rndis") -> 20
                    ifaceName.startsWith("rmnet") || ifaceName.startsWith("ccmni") -> -30
                    else -> 0
                }
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("169.254.") || host.startsWith("127.")) continue
                        val netScore = when {
                            host.startsWith("192.168.") -> 100
                            host.startsWith("100.") -> 95
                            host.startsWith("10.") -> 85
                            Regex("^172\\.(1[6-9]|2\\d|3[0-1])\\.").containsMatchIn(host) -> 80
                            else -> 20
                        }
                        scored.add((netScore + ifaceBonus) to host)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return scored
            .sortedByDescending { it.first }
            .map { it.second }
            .distinct()
    }
}
