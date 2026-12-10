package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Holiday
import com.example.data.model.HolidayCategory
import com.example.data.model.ScanMethod
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.Student
import com.example.util.DashboardFilterHelper
import com.example.util.DateTimeUtils
import com.example.util.ExcelStudentImporter
import com.example.util.PcPairingUtils
import com.example.util.QrPrintHelper
import com.example.util.WhatsAppExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceLogicTest {

    @Test
    fun computeLateStatus_onTimeWithinTolerance_returnsHadir() {
        val settings = SchoolSettings(startHour = 7, startMinute = 0, lateToleranceMinutes = 15)
        val (status, lateMinutes) = DateTimeUtils.computeLateStatus(7, 15, settings)
        assertEquals(AttendanceStatus.HADIR, status)
        assertEquals(0, lateMinutes)
    }

    @Test
    fun computeLateStatus_pastTolerance_returnsTerlambatWithMinutesFromStart() {
        val settings = SchoolSettings(startHour = 7, startMinute = 0, lateToleranceMinutes = 15)
        val (status, lateMinutes) = DateTimeUtils.computeLateStatus(7, 22, settings)
        assertEquals(AttendanceStatus.TERLAMBAT, status)
        assertEquals(22, lateMinutes)
    }

    @Test
    fun findHolidayForDate_detectsExplicitHolidayAndWeekends() {
        val settings = SchoolSettings(saturdayHoliday = true, sundayHoliday = true)
        val holidays = listOf(
            Holiday(dateKey = "2026-11-18", title = "Hari Guru", category = HolidayCategory.SEKOLAH.name)
        )
        assertNotNull(DateTimeUtils.findHolidayForDate("2026-11-18", holidays, settings))
        // 2026-11-21 is Saturday
        assertNotNull(DateTimeUtils.findHolidayForDate("2026-11-21", holidays, settings))
        // 2026-11-17 is Tuesday
        assertNull(DateTimeUtils.findHolidayForDate("2026-11-17", holidays, settings))
    }

    @Test
    fun whatsappExporter_normalizesIndonesianPhoneAndBuildsRecap() {
        assertEquals("628123456789", WhatsAppExporter.normalizePhoneForWhatsApp("0812-3456-789"))
        assertEquals("628123456789", WhatsAppExporter.normalizePhoneForWhatsApp("+62 812 3456 789"))

        val cls = SchoolClass(id = "c1", name = "X IPA 1", homeroomTeacher = "Ibu Siti", homeroomWhatsapp = "08123456789")
        val s1 = Student(id = "s1", nis = "001", fullName = "Ahmad", classId = "c1", className = "X IPA 1")
        val s2 = Student(id = "s2", nis = "002", fullName = "Budi", classId = "c1", className = "X IPA 1")
        val rec = AttendanceRecord(
            id = "2026-11-17_s1",
            studentId = "s1",
            studentName = "Ahmad",
            nis = "001",
            classId = "c1",
            className = "X IPA 1",
            dateKey = "2026-11-17",
            status = AttendanceStatus.TERLAMBAT.name,
            scanMethod = ScanMethod.RFID.name,
            checkInTime = "07:20:00",
            lateMinutes = 20
        )

        val msg = WhatsAppExporter.buildDailyRecapMessage(
            dateKey = "2026-11-17",
            settings = SchoolSettings(),
            schoolClass = cls,
            students = listOf(s1, s2),
            records = listOf(rec),
            holidays = emptyList()
        )
        assertTrue(msg.contains("Ahmad"))
        assertTrue(msg.contains("+20 mnt"))
        assertTrue(msg.contains("Budi"))
        assertTrue(msg.contains("Terlambat: 1"))
        assertTrue(msg.contains("Alfa / Belum Absen: 1"))
    }

    @Test
    fun excelImporter_parsesTemplateCsvAndTabPastedRows() {
        val template = ExcelStudentImporter.buildExcelTemplateCsv()
        val res = ExcelStudentImporter.parseFromPastedText(template, "X IPA 1")
        assertEquals(3, res.rows.size)
        assertEquals("2026101", res.rows[0].nis)
        assertEquals("Andi Pratama", res.rows[0].fullName)
        assertEquals("X IPA 1", res.rows[0].className)
        assertEquals("04A1B2C311", res.rows[0].rfidUid)

        val tabPasted = "2026201\tDewi Anggraini\tXII IPS 1\t04AABBCC\n2026202\tFajar Nugroho"
        val tabRes = ExcelStudentImporter.parseFromPastedText(tabPasted, "X IPA 2")
        assertEquals(2, tabRes.rows.size)
        assertEquals("XII IPS 1", tabRes.rows[0].className)
        assertEquals("X IPA 2", tabRes.rows[1].className)
        assertEquals("ABSENKU:2026202", tabRes.rows[1].qrCode)
    }

    @Test
    fun pcServerBundleGenerator_createsValidCrossNetworkScript() {
        val script = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("rahasia123")
        assertTrue(script.contains("/api/attendance"))
        assertTrue(script.contains("/api/pc-command"))
        assertTrue(script.contains("/api/export.xls"))
        assertTrue(script.contains("/api/export.csv"))
        assertTrue(script.contains("/manifest.webmanifest"))
        assertTrue(script.contains("/icon.svg"))
        assertTrue(script.contains("/sw.js"))
        assertTrue(script.contains("installDesktopApp"))
        assertTrue(script.contains("rahasia123"))
        assertTrue(script.contains("full_snapshot"))
        assertTrue(script.contains("/api/pairing-info"))
        assertTrue(script.contains("QrMini"))
        assertTrue(script.contains("Salin Endpoint"))
        assertFalse(script.contains("http://localhost:"))
        val dashboard = com.example.util.PcServerBundleGenerator.buildPcDashboardHtml()
        assertTrue(dashboard.contains("isLoopbackUrl"))
    }

    @Test
    fun pcServerBundleGenerator_createsValidDesktopAppInstallersPwaAndServerCode() {
        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("kunci_pc")
        assertTrue(csSource.contains("TcpListener"))
        assertTrue(csSource.contains("QrEncoder"))
        assertTrue(csSource.contains("ABSENKU_PC|"))
        assertTrue(csSource.contains("/api/pairing-info"))
        assertTrue(csSource.contains("/api/pairing-qr.svg"))
        assertTrue(csSource.contains("NotifyIcon"))
        assertTrue(csSource.contains("AbsenKuServerPC"))
        assertTrue(csSource.contains("kunci_pc"))
        assertFalse(csSource.contains("http://localhost"))
        // Strict C# 5 compatibility for .NET Framework 4.x csc.exe (no C# 6 $"..." interpolation or ?.)
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))

        val zipBytes = com.example.util.PcServerBundleGenerator.buildWindowsDesktopAppZipBytes(
            defaultApiKey = "kunci_pc",
            schoolName = "SMA Test",
            preConfig = com.example.util.PcPreConfig(
                ownerUid = "owner_uid_abc",
                serverCode = "SRV-123456",
                schoolName = "SMA Test",
                adminEmail = "admin@sekolah.sch.id",
                apiKey = "kunci_pc",
                initialSnapshotJson = """{"schoolName":"SMA Test","students":[]}"""
            )
        )
        assertTrue(zipBytes.size > 500)
        assertEquals(0x50.toByte(), zipBytes[0])
        assertEquals(0x4B.toByte(), zipBytes[1])
        val zipEntries = unzipToMap(zipBytes)
        assertTrue(zipEntries.containsKey("Jalankan-AbsenKu-Desktop.bat"))
        assertTrue(zipEntries.containsKey("AbsenKuServer.cs"))
        assertTrue(zipEntries.containsKey("dashboard.html"))
        assertTrue(zipEntries.containsKey("absenku-config.js"))
        assertTrue(zipEntries.containsKey("absenku-pc-server.js"))
        assertTrue(zipEntries.containsKey("Buka-Web-Online-PWA.url"))
        assertTrue(zipEntries.containsKey("Cara-Pakai.txt"))
        assertTrue(zipEntries["Cara-Pakai.txt"].orEmpty().contains("SMA Test"))
        assertTrue(zipEntries["absenku-config.js"].orEmpty().contains("SRV-123456"))
        assertTrue(zipEntries["Buka-Web-Online-PWA.url"].orEmpty().contains("#cfg="))
        assertFalse(zipEntries["Jalankan-AbsenKu-Desktop.bat"].orEmpty().contains("http://localhost"))
        assertTrue(csSource.contains("GetQrPayload"))
        assertTrue(csSource.contains("ABSENKU_SERVER:"))
        assertTrue(csSource.contains("INITIAL_STATE_B64"))
        assertTrue(csSource.contains("btnQrMode"))

        val bat = com.example.util.PcServerBundleGenerator.buildWindowsOneClickBat("kunci_pc")
        assertTrue(bat.contains("@echo off"))
        assertTrue(bat.contains("AbsenKuServer"))
        assertTrue(bat.contains("AbsenKuServerPC.exe"))
        assertTrue(bat.contains("csc.exe"))
        assertTrue(bat.contains("absenku.ico"))
        assertTrue(bat.contains("AbsenKu Server PC.lnk"))
        assertTrue(bat.contains("Uninstall-AbsenKu-App.bat"))
        assertTrue(bat.contains("\$env:USERPROFILE"))
        assertFalse(bat.contains("http://localhost"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("kunci_pc")
        assertTrue(sh.startsWith("#!/usr/bin/env bash"))
        assertTrue(sh.contains(".absenku-server"))
        assertTrue(sh.contains("launch-absenku-app.sh"))
        assertTrue(sh.contains("absenku-pc-server.py"))
        assertTrue(sh.contains("python3"))
        assertTrue(sh.contains("absenku-server.desktop"))
        assertFalse(sh.contains("http://localhost"))

        val manifest = com.example.util.PcServerBundleGenerator.buildPwaManifestJson("SMA Test")
        assertTrue(manifest.contains("AbsenKu Server PC - SMA Test"))
        assertTrue(manifest.contains("\"display\": \"standalone\""))
        assertTrue(manifest.contains("/icon.svg"))

        val icon = com.example.util.PcServerBundleGenerator.buildPwaIconSvg()
        assertTrue(icon.contains("<svg"))

        val code1 = com.example.data.firebase.AttendanceRepository.generateServerCode("ownerUid_12345")
        val code2 = com.example.data.firebase.AttendanceRepository.generateServerCode("ownerUid_12345")
        assertEquals(code1, code2)
        assertTrue(code1.matches(Regex("^SRV-[A-Z0-9]{6}$")))
    }

    @Test
    fun pcPwaHtmlBuilder_andWebHostingZip_includePreConfigAndAlwaysVisibleQr() {
        val preCfg = com.example.util.PcPreConfig(
            ownerUid = "uid_sekolah_99",
            serverCode = "SRV-998877",
            schoolName = "SMK Merdeka",
            adminEmail = "admin@smkmerdeka.sch.id",
            apiKey = "tok_99",
            hostedWebUrl = "absenku.smkmerdeka.sch.id/",
            initialSnapshotJson = """{"schoolName":"SMK Merdeka","students":[{"id":"s1","nis":"1001","fullName":"Budi","className":"XI A","status":"HADIR"}]}"""
        )

        val onlineUrl = com.example.util.PcPwaHtmlBuilder.buildOnlinePwaConfigUrl("absenku.smkmerdeka.sch.id/", preCfg)
        assertTrue(onlineUrl.startsWith("https://absenku.smkmerdeka.sch.id/#cfg="))
        val encodedPart = onlineUrl.substringAfter("#cfg=").replace('-', '+').replace('_', '/')
        val padded = encodedPart + "=".repeat((4 - encodedPart.length % 4) % 4)
        val decodedJson = String(java.util.Base64.getDecoder().decode(padded), Charsets.UTF_8)
        assertTrue(decodedJson.contains("uid_sekolah_99"))
        assertTrue(decodedJson.contains("SRV-998877"))
        assertTrue(decodedJson.contains("SMK Merdeka"))

        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(preCfg)
        assertTrue(html.contains("uid_sekolah_99"))
        assertTrue(html.contains("SRV-998877"))
        assertTrue(html.contains("tabQrAuto"))
        assertTrue(html.contains("tabQrSchool"))
        assertTrue(html.contains("ABSENKU_SERVER:"))
        assertTrue(html.contains("ensureCloudSdk"))
        assertFalse(html.contains("http://localhost:"))

        val hostingZip = com.example.util.PcServerBundleGenerator.buildWebHostingZipBytes(preCfg)
        assertEquals(0x50.toByte(), hostingZip[0])
        assertEquals(0x4B.toByte(), hostingZip[1])
        val entries = unzipToMap(hostingZip)
        assertTrue(entries.containsKey("index.html"))
        assertTrue(entries.containsKey("absenku-config.js"))
        assertTrue(entries.containsKey("manifest.webmanifest"))
        assertTrue(entries.containsKey("sw.js"))
        assertTrue(entries.containsKey("icon.svg"))
        assertTrue(entries.containsKey("firebase.json"))
        assertTrue(entries.containsKey("Cara-Hosting-Online.txt"))
        assertTrue(entries["absenku-config.js"].orEmpty().contains("SRV-998877"))
        assertTrue(entries["absenku-config.js"].orEmpty().contains("SMK Merdeka"))
        assertTrue(entries["Cara-Hosting-Online.txt"].orEmpty().contains("netlify"))
    }

    @Test
    fun pcPairingUtils_parsesQrFormatsAndValidatesHosts() {
        // 1. Compact pipe payload from Windows Desktop App / Dashboard QR
        val pipeParsed = PcPairingUtils.parseQrPayload("ABSENKU_PC|http://192.168.1.25:8080/api/attendance|kunci_123|PC-TU-01")
        assertNull(pipeParsed.errorMessage)
        assertFalse(pipeParsed.isLocalhostOnly)
        assertEquals("http://192.168.1.25:8080/api/attendance", pipeParsed.endpointUrl)
        assertEquals("kunci_123", pipeParsed.apiKey)
        assertEquals("PC-TU-01", pipeParsed.serverName)

        // 2. JSON QR payload
        val jsonParsed = PcPairingUtils.parseQrPayload("""{"url":"https://absen-school.trycloudflare.com","apiKey":"abc999","pcName":"Server Sekolah"}""")
        assertNull(jsonParsed.errorMessage)
        assertEquals("https://absen-school.trycloudflare.com/api/attendance", jsonParsed.endpointUrl)
        assertEquals("abc999", jsonParsed.apiKey)
        assertEquals("Server Sekolah", jsonParsed.serverName)

        // 3. Query-parameter URL
        val queryParsed = PcPairingUtils.parseQrPayload("http://192.168.1.10:8080?key=abc&pc=Lab%20Komputer")
        assertNull(queryParsed.errorMessage)
        assertEquals("http://192.168.1.10:8080/api/attendance", queryParsed.endpointUrl)
        assertEquals("abc", queryParsed.apiKey)
        assertEquals("Lab Komputer", queryParsed.serverName)

        // 4. Bare host:port & bare IP without port (defaults to :8080)
        val bareParsed = PcPairingUtils.parseQrPayload("192.168.1.50:8080")
        assertNull(bareParsed.errorMessage)
        assertEquals("http://192.168.1.50:8080/api/attendance", bareParsed.endpointUrl)
        assertEquals("192.168.1.50", bareParsed.serverName)

        val bareIpParsed = PcPairingUtils.parseQrPayload("192.168.1.25")
        assertNull(bareIpParsed.errorMessage)
        assertEquals("http://192.168.1.25:8080/api/attendance", bareIpParsed.endpointUrl)
        assertEquals("192.168.1.25", bareIpParsed.serverName)

        // 5. Reject localhost QR because phone cannot reach PC loopback directly
        val localhostParsed = PcPairingUtils.parseQrPayload("ABSENKU_PC|http://localhost:8080/api/attendance||PC-LOKAL")
        assertTrue(localhostParsed.isLocalhostOnly)
        assertNotNull(localhostParsed.errorMessage)

        val loopbackParsed = PcPairingUtils.parseQrPayload("http://127.0.0.1:8080/api/attendance")
        assertTrue(loopbackParsed.isLocalhostOnly)
        assertNotNull(loopbackParsed.errorMessage)

        // 6. Reject School Multi-HP QR code scanned by mistake
        val schoolQrParsed = PcPairingUtils.parseQrPayload("ABSENKU_SERVER:SRV-9X2K1A")
        assertEquals("", schoolQrParsed.endpointUrl)
        assertNotNull(schoolQrParsed.errorMessage)
        val rawCodeParsed = PcPairingUtils.parseQrPayload("SRV-9X2K1A")
        assertEquals("", rawCodeParsed.endpointUrl)
        assertNotNull(rawCodeParsed.errorMessage)

        // 7. Build & normalize helpers
        assertEquals("http://10.0.0.5:8080/api/attendance", PcPairingUtils.normalizeEndpointUrl("10.0.0.5:8080/"))
        assertEquals("http://10.0.0.5:8080/api/attendance", PcPairingUtils.normalizeEndpointUrl("10.0.0.5"))
        assertEquals(
            "ABSENKU_PC|http://10.0.0.5:8080/api/attendance|kunci|PC-Lab",
            PcPairingUtils.buildQrPayload("10.0.0.5:8080", "kunci", "PC-Lab")
        )
    }

    @Test
    fun rfidUidGenerator_normalizesAndGeneratesUniqueNonCollidingUids() {
        assertEquals("04A1B2C3", com.example.util.RfidUidGenerator.normalizeUid(" 04:a1-b2 c3 "))

        val used = mutableSetOf("04A1B2C3")
        val uid1 = com.example.util.RfidUidGenerator.generateUniqueUid(existingUids = used)
        assertEquals(8, uid1.length)
        assertTrue(uid1.startsWith("04"))
        assertTrue(uid1.matches(Regex("^[0-9A-F]{8}$")))
        assertTrue(uid1 != "04A1B2C3")

        val sExisting = Student(id = "s1", nis = "001", fullName = "Existing", classId = "c1", className = "X", rfidUid = "04AABBCC")
        val sEmpty1 = Student(id = "s2", nis = "002", fullName = "Kosong Satu", classId = "c1", className = "X", rfidUid = "")
        val sEmpty2 = Student(id = "s3", nis = "003", fullName = "Kosong Dua", classId = "c1", className = "X", rfidUid = "  ")
        val assignments = com.example.util.RfidUidGenerator.generateMissingUidsForStudents(
            students = listOf(sExisting, sEmpty1, sEmpty2)
        )
        assertEquals(2, assignments.size)
        assertEquals("s2", assignments[0].first.id)
        assertEquals("s3", assignments[1].first.id)
        val assignedSet = assignments.map { it.second }.toSet()
        assertEquals(2, assignedSet.size)
        assertTrue(!assignedSet.contains("04AABBCC"))

        val imported = listOf(
            com.example.util.ImportedStudentRow(nis = "101", fullName = "Siswa A", className = "X", rfidUid = ""),
            com.example.util.ImportedStudentRow(nis = "102", fullName = "Siswa B", className = "X", rfidUid = "04112233")
        )
        val filled = com.example.util.RfidUidGenerator.fillMissingUidsInImportRows(imported, existingUids = setOf("04AABBCC"))
        assertEquals(2, filled.size)
        assertTrue(filled[0].rfidUid.matches(Regex("^04[0-9A-F]{6}$")))
        assertEquals("04112233", filled[1].rfidUid)
    }

    @Test
    fun excelRecapExporter_buildsValidXlsxWithStudentNamesAndMatriks() {
        val settings = SchoolSettings(schoolName = "SMA Negeri 1 Test")
        val cls = SchoolClass(id = "c1", name = "X IPA 1", homeroomTeacher = "Ibu Siti")
        val s1 = Student(id = "s1", nis = "2026001", fullName = "Rizky Ramadhan", classId = "c1", className = "X IPA 1")
        val s2 = Student(id = "s2", nis = "2026002", fullName = "Nadia Putri", classId = "c1", className = "X IPA 1")
        val rec = AttendanceRecord(
            id = "2026-11-17_s1",
            studentId = "s1",
            studentName = "Rizky Ramadhan",
            nis = "2026001",
            classId = "c1",
            className = "X IPA 1",
            dateKey = "2026-11-17",
            status = AttendanceStatus.HADIR.name,
            scanMethod = ScanMethod.RFID.name,
            checkInTime = "06:55:10",
            lateMinutes = 0
        )

        val dailyBytes = com.example.util.ExcelRecapExporter.buildDailyExcelBytes(
            dateKey = "2026-11-17",
            settings = settings,
            classes = listOf(cls),
            students = listOf(s1, s2),
            records = listOf(rec),
            holidays = emptyList()
        )
        assertTrue(dailyBytes.size > 100)
        // ZIP signature PK
        assertEquals(0x50.toByte(), dailyBytes[0])
        assertEquals(0x4B.toByte(), dailyBytes[1])

        val dailyEntries = unzipToMap(dailyBytes)
        assertTrue(dailyEntries.containsKey("xl/workbook.xml"))
        assertTrue(dailyEntries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(dailyEntries.containsKey("xl/worksheets/sheet2.xml"))
        val sheet1Text = dailyEntries["xl/worksheets/sheet1.xml"].orEmpty()
        assertTrue(sheet1Text.contains("Rizky Ramadhan"))
        assertTrue(sheet1Text.contains("Nadia Putri"))
        assertTrue(sheet1Text.contains("2026001"))
        assertTrue(sheet1Text.contains("X IPA 1"))

        val rows = listOf(
            com.example.data.model.StudentRecapRow(s1, hadir = 1, terlambat = 0, sakit = 0, izin = 0, alfa = 0, totalLateMinutes = 0, totalEffectiveDays = 1),
            com.example.data.model.StudentRecapRow(s2, hadir = 0, terlambat = 0, sakit = 0, izin = 0, alfa = 1, totalLateMinutes = 0, totalEffectiveDays = 1)
        )
        val periodBytes = com.example.util.ExcelRecapExporter.buildPeriodExcelBytes(
            periodLabel = "Nov 2026",
            periodTypeLabel = "Bulanan",
            settings = settings,
            classes = listOf(cls),
            dateKeys = listOf("2026-11-17"),
            rows = rows,
            records = listOf(rec),
            holidays = emptyList()
        )
        val periodEntries = unzipToMap(periodBytes)
        assertTrue(periodEntries.containsKey("xl/styles.xml"))
        assertTrue(periodEntries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(periodEntries.containsKey("xl/worksheets/sheet2.xml"))
        assertTrue(periodEntries.containsKey("xl/worksheets/sheet3.xml"))
        assertTrue(periodEntries["xl/worksheets/sheet1.xml"].orEmpty().contains("Rizky Ramadhan"))
        assertTrue(periodEntries["xl/worksheets/sheet1.xml"].orEmpty().contains("TOTAL / RATA-RATA"))
        assertTrue(periodEntries["xl/worksheets/sheet2.xml"].orEmpty().contains("Nadia Putri"))
        assertTrue(periodEntries["xl/worksheets/sheet3.xml"].orEmpty().contains("X IPA 1"))
        assertTrue(periodEntries["xl/worksheets/sheet3.xml"].orEmpty().contains("Ibu Siti"))
    }

    @Test
    fun dateTimeUtils_datePickerRoundTripAndDeadlineHelpersWorkCorrectly() {
        val dk = "2026-11-18"
        val utcMillis = DateTimeUtils.dateKeyToUtcMillis(dk)
        assertNotNull(utcMillis)
        assertEquals(dk, DateTimeUtils.utcMillisToDateKey(utcMillis!!))

        val settings = SchoolSettings(startHour = 7, startMinute = 0, lateToleranceMinutes = 15)
        assertFalse(DateTimeUtils.isPastEntryDeadline(7, 15, settings))
        assertTrue(DateTimeUtils.isPastEntryDeadline(7, 16, settings))
    }

    @Test
    fun pcPwaAndDesktopServer_supportHistoricalDatesAndGoogleCloudLoginFixes() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("id=\"datePicker\""))
        assertTrue(html.contains("shiftDate("))
        assertTrue(html.contains("findHolidayForDate"))
        assertTrue(html.contains("id=\"statusFilter\""))
        assertTrue(html.contains("id=\"classFilter\""))
        assertTrue(html.contains("ensureCloudSdk"))
        assertTrue(html.contains("getRedirectResult"))
        assertTrue(html.contains("signInWithRedirect"))
        assertTrue(html.contains("teacher_links"))
        assertTrue(html.contains("isLanOrNonLocalhostIp"))
        assertTrue(html.contains("openAuthorizedCloudPwa"))
        assertFalse(html.contains("new Date().toISOString().slice(0,10)"))
        assertFalse(html.contains("http://localhost:"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("BuildStateForDateLocked"))
        assertTrue(csSource.contains("dtpStatsDate"))
        assertTrue(csSource.contains("attendanceRaw"))
        assertTrue(csSource.contains("ExtractQueryParam"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("buildStateForDate"))
        assertTrue(nodeScript.contains("attendanceRaw"))
        assertTrue(nodeScript.contains("parsedUrl.searchParams.get('date')"))
        assertFalse(nodeScript.contains("http://localhost:"))
    }

    @Test
    fun pcRecapModesAndStyledExcelExport_coverDailyWeeklyMonthlyAcrossAllTargets() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("id=\"modeDaily\""))
        assertTrue(html.contains("id=\"modeWeekly\""))
        assertTrue(html.contains("id=\"modeMonthly\""))
        assertTrue(html.contains("setRecapMode("))
        assertTrue(html.contains("computePeriodRecapData("))
        assertTrue(html.contains("buildStyledExcelWorkbook("))
        assertTrue(html.contains("buildClassSummarySheetXml("))
        assertTrue(html.contains("Matriks Harian"))
        assertTrue(html.contains("Ringkasan Kelas"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("cboRecapPeriod"))
        assertTrue(csSource.contains("ComputePeriodSummaryLocked"))
        assertTrue(csSource.contains("BuildPeriodExportExcelXmlLocked"))
        assertTrue(csSource.contains("BuildClassSummaryWorksheetXml"))
        assertTrue(csSource.contains("stBanner"))
        assertTrue(csSource.contains("Matriks Harian"))
        assertTrue(csSource.contains("Ringkasan Kelas"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("const computePeriod ="))
        assertTrue(nodeScript.contains("const buildClsSheet ="))
        assertTrue(nodeScript.contains("Matriks Harian"))
        assertTrue(nodeScript.contains("Ringkasan Kelas"))
        assertTrue(nodeScript.contains("getLocalTodayKey"))
        assertFalse(nodeScript.contains("new Date().toISOString().slice(0, 10)"))

        val hostingFile = listOf(
            java.io.File("hosting/index.html"),
            java.io.File("../hosting/index.html")
        ).firstOrNull { it.exists() }
        assertNotNull("hosting/index.html must exist", hostingFile)
        val expectedDefaultHtml = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(com.example.util.PcPreConfig())
        assertEquals(expectedDefaultHtml.trim(), hostingFile!!.readText(Charsets.UTF_8).trim())
    }

    @Test
    fun dateTimeUtils_supportsFridayHolidayAndAfterBreakTolerance() {
        val fridayOnlySettings = SchoolSettings(
            fridayHoliday = true,
            saturdayHoliday = false,
            sundayHoliday = false,
            breakAttendanceEnabled = true,
            breakReturnHour = 10,
            breakReturnMinute = 15,
            breakToleranceMinutes = 10
        )
        // 2026-11-20 is Friday, 2026-11-21 is Saturday, 2026-11-22 is Sunday
        assertEquals(
            "Libur Mingguan (Jumat)",
            DateTimeUtils.findHolidayForDate("2026-11-20", emptyList(), fridayOnlySettings)
        )
        assertNull(DateTimeUtils.findHolidayForDate("2026-11-21", emptyList(), fridayOnlySettings))
        assertNull(DateTimeUtils.findHolidayForDate("2026-11-22", emptyList(), fridayOnlySettings))

        val (onTimeStatus, onTimeLate) = DateTimeUtils.computeBreakLateStatus(10, 25, fridayOnlySettings)
        assertEquals(AttendanceStatus.HADIR, onTimeStatus)
        assertEquals(0, onTimeLate)

        val (lateStatus, lateMins) = DateTimeUtils.computeBreakLateStatus(10, 28, fridayOnlySettings)
        assertEquals(AttendanceStatus.TERLAMBAT, lateStatus)
        assertEquals(13, lateMins)
    }

    @Test
    fun pcServerBundles_supportAutoStartBootAndMultiPcInstallation() {
        val zipBytes = com.example.util.PcServerBundleGenerator.buildWindowsDesktopAppZipBytes(
            defaultApiKey = "kunci_pc",
            schoolName = "SMA Test",
            preConfig = com.example.util.PcPreConfig(
                ownerUid = "owner_uid_abc",
                serverCode = "SRV-123456",
                schoolName = "SMA Test",
                apiKey = "kunci_pc"
            )
        )
        val entries = unzipToMap(zipBytes)
        val batZip = entries["Jalankan-AbsenKu-Desktop.bat"].orEmpty()
        val readme = entries["Cara-Pakai.txt"].orEmpty()
        assertTrue(batZip.contains("Software\\Microsoft\\Windows\\CurrentVersion\\Run"))
        assertTrue(entries.containsKey("Uninstall-AbsenKu-App.bat"))
        assertTrue(entries["Uninstall-AbsenKu-App.bat"].orEmpty().contains("Software\\Microsoft\\Windows\\CurrentVersion\\Run"))
        assertTrue(readme.contains("BANYAK KOMPUTER", ignoreCase = true) || readme.contains("MULTI-PC", ignoreCase = true))

        val installerBat = com.example.util.PcServerBundleGenerator.buildWindowsAppInstallerBat("kunci_pc")
        assertTrue(installerBat.contains("Software\\Microsoft\\Windows\\CurrentVersion\\Run"))
        assertFalse(installerBat.contains("http://localhost"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("kunci_pc")
        assertTrue(sh.contains("LaunchAgents/com.absenku.serverpc.plist"))
        assertTrue(sh.contains("systemd/user/absenku-server.service"))
        assertTrue(sh.contains("autostart/absenku-server.desktop"))
        assertFalse(sh.contains("http://localhost"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("kunci_pc")
        assertTrue(csSource.contains("Environment.MachineName"))
        assertTrue(csSource.contains("--minimized"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))
    }

    @Test
    fun pcPwaAndDesktopServer_supportFridayHolidayAfterBreakAndAddStudentFromPc() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("id=\"scanSession\""))
        assertTrue(html.contains("id=\"manualSession\""))
        assertTrue(html.contains("id=\"setFridayHoliday\""))
        assertTrue(html.contains("id=\"setBreakEnabled\""))
        assertTrue(html.contains("submitAddStudentPc"))
        assertTrue(html.contains("submitSettingsPc"))
        assertTrue(html.contains("ADD_STUDENT"))
        assertTrue(html.contains("SAVE_SETTINGS"))
        assertTrue(html.contains("AFTER_BREAK"))
        assertTrue(html.contains("afterBreakCheckInTime"))
        assertTrue(html.contains("Jam Istirahat"))
        assertFalse(html.contains("http://localhost:"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("ShowAddStudentDialog"))
        assertTrue(csSource.contains("ApplyCommandOptimisticallyLocked"))
        assertTrue(csSource.contains("ADD_STUDENT"))
        assertTrue(csSource.contains("SAVE_SETTINGS"))
        assertTrue(csSource.contains("AFTER_BREAK"))
        assertTrue(csSource.contains("fridayHoliday"))
        assertTrue(csSource.contains("DayOfWeek.Friday"))
        assertTrue(csSource.contains("afterBreakCheckInTime"))
        assertTrue(csSource.contains("Jam Istirahat"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("fridayHoliday"))
        assertTrue(nodeScript.contains("AFTER_BREAK"))
        assertTrue(nodeScript.contains("ADD_STUDENT"))
        assertTrue(nodeScript.contains("SAVE_SETTINGS"))
        assertTrue(nodeScript.contains("afterBreakCheckInTime"))
        assertTrue(nodeScript.contains("Jam Istirahat"))
        assertFalse(nodeScript.contains("http://localhost:"))
        assertFalse(nodeScript.contains("new Date().toISOString().slice(0, 10)"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        val pyB64Match = Regex("decode_b64 '([^']+)' > \"\\\$APP_DIR/absenku-pc-server\\.py\"").find(sh)
        assertNotNull("Python fallback base64 block must exist in sh installer", pyB64Match)
        val pyScript = String(java.util.Base64.getDecoder().decode(pyB64Match!!.groupValues[1]), Charsets.UTF_8)
        assertTrue(pyScript.contains("fridayHoliday"))
        assertTrue(pyScript.contains("AFTER_BREAK"))
        assertTrue(pyScript.contains("ADD_STUDENT"))
        assertTrue(pyScript.contains("SAVE_SETTINGS"))
        assertTrue(pyScript.contains("afterBreakCheckInTime"))
        assertFalse(pyScript.contains("http://localhost:"))
    }

    @Test
    fun pcPwaAndDesktopServer_haveRefinedUiAndSupportExcelStudentImport() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("tabWorkScan"))
        assertTrue(html.contains("tabWorkStudents"))
        assertTrue(html.contains("tabWorkSettings"))
        assertTrue(html.contains("stuPanelExcel"))
        assertTrue(html.contains("excelStudentFile"))
        assertTrue(html.contains("excelPasteInput"))
        assertTrue(html.contains("downloadStudentTemplateXls"))
        assertTrue(html.contains("parseXlsxArrayBuffer"))
        assertTrue(html.contains("parseSpreadsheetText"))
        assertTrue(html.contains("submitImportStudentsPc"))
        assertTrue(html.contains("IMPORT_STUDENTS"))
        assertTrue(html.contains("writeBatch"))
        assertTrue(html.contains("tabQrAuto"))
        assertTrue(html.contains("tabQrSchool"))
        assertFalse(html.contains("http://localhost:"))
        assertFalse(html.contains("new Date().toISOString().slice(0, 10)"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("ParseXlsxStudentBytes"))
        assertTrue(csSource.contains("ParseSpreadsheetTextCs"))
        assertTrue(csSource.contains("MapSpreadsheetRowsCs"))
        assertTrue(csSource.contains("ShowAddStudentDialog"))
        assertTrue(csSource.contains("IMPORT_STUDENTS"))
        assertTrue(csSource.contains("Template_Siswa_AbsenKu.xls"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("IMPORT_STUDENTS"))
        assertTrue(nodeScript.contains("usedNis"))
        assertFalse(nodeScript.contains("http://localhost:"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        val pyB64Match = Regex("decode_b64 '([^']+)' > \"\\\$APP_DIR/absenku-pc-server\\.py\"").find(sh)
        assertNotNull(pyB64Match)
        val pyScript = String(java.util.Base64.getDecoder().decode(pyB64Match!!.groupValues[1]), Charsets.UTF_8)
        assertTrue(pyScript.contains("IMPORT_STUDENTS"))
        assertTrue(pyScript.contains("used_nis"))
        assertFalse(pyScript.contains("http://localhost:"))
    }

    @Test
    fun faceRecognitionHelper_matchesSameOrMirroredFaceAndRejectsDifferentFace() {
        val gridA = FloatArray(24 * 24) { idx ->
            val x = idx % 24
            val y = idx / 24
            // Asymmetric face-like brightness pattern (eye + cheek shading + nose bridge)
            val eyeLeft = if (x in 5..8 && y in 6..8) -40f else 0f
            val eyeRight = if (x in 15..18 && y in 6..8) -35f else 0f
            val bridge = if (x in 11..12 && y in 7..15) 45f else 0f
            val mouth = if (x in 8..15 && y in 18..19) -30f else 0f
            val sideShade = x * 1.4f
            128f + eyeLeft + eyeRight + bridge + mouth + sideShade
        }
        val gridB = FloatArray(24 * 24) { idx ->
            val x = idx % 24
            val y = idx / 24
            // Different person pattern (wider brow, heavy jaw shadow, inverse shading)
            val brow = if (x in 3..20 && y in 4..6) -55f else 0f
            val jaw = if (y >= 17) -45f else 0f
            val cheeks = if (x in 4..7 && y in 11..15) 50f else 0f
            val invShade = (23 - x) * 2.2f
            110f + brow + jaw + cheeks + invShade
        }

        val descA = com.example.util.FaceRecognitionHelper.buildDescriptorFromLumaGrid(gridA)
        val descB = com.example.util.FaceRecognitionHelper.buildDescriptorFromLumaGrid(gridB)

        val tmplA = com.example.util.FaceRecognitionHelper.serializeDescriptor(descA)
        val tmplB = com.example.util.FaceRecognitionHelper.serializeDescriptor(descB)

        val sameScore = com.example.util.FaceRecognitionHelper.compareTemplates(tmplA, tmplA)
        assertEquals(100, sameScore)

        val diffScore = com.example.util.FaceRecognitionHelper.compareLiveWithEnrolled(tmplA, tmplB)
        assertTrue("Different face score ($diffScore%) must stay below threshold 72%", diffScore < 72)

        // Horizontally mirrored version of face A should still match via compareLiveWithEnrolled
        val mirroredGridA = FloatArray(24 * 24) { idx ->
            val x = idx % 24
            val y = idx / 24
            gridA[y * 24 + (23 - x)]
        }
        val descMirroredA = com.example.util.FaceRecognitionHelper.buildDescriptorFromLumaGrid(mirroredGridA)
        val tmplMirroredA = com.example.util.FaceRecognitionHelper.serializeDescriptor(descMirroredA)
        val mirrorAwareScore = com.example.util.FaceRecognitionHelper.compareLiveWithEnrolled(tmplA, tmplMirroredA)
        assertTrue("Mirrored selfie of same face ($mirrorAwareScore%) must pass threshold", mirrorAwareScore >= 90)
    }

    @Test
    fun usbRfidParser_handlesHidKeyboardPriorityKeyEventsAndCcidUid() {
        // HID Boot Keyboard (class=3, subclass=1, protocol=1) must keep kernel driver (-1 priority)
        assertTrue(com.example.util.UsbRfidParser.isHidKeyboardInterface(3, 1, 1))
        assertFalse(com.example.util.UsbRfidParser.isHidKeyboardInterface(10, 0, 0))
        assertEquals(-1, com.example.util.UsbRfidParser.selectPreferredInterfacePriority(3, 1, 1))
        assertEquals(0, com.example.util.UsbRfidParser.selectPreferredInterfacePriority(10, 0, 0))
        assertEquals(1, com.example.util.UsbRfidParser.selectPreferredInterfacePriority(11, 0, 0))
        assertEquals(2, com.example.util.UsbRfidParser.selectPreferredInterfacePriority(255, 0, 0))

        // KeyEvent fallback for digits, numpad, and hex letters
        assertEquals('7', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_7))
        assertEquals('4', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_NUMPAD_4))
        assertEquals('a', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_A))
        assertEquals('A', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_A, shift = true))
        assertEquals(':', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_SEMICOLON, shift = true))

        // CCID RDR_to_PC_DataBlock (0x80, dwLen=6) with 4-byte UID + SW1=90 SW2=00
        val ccidFrame = byteArrayOf(
            0x80.toByte(), 0x06, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00,
            0x04, 0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte(),
            0x90.toByte(), 0x00
        )
        assertEquals("04A1B2C3", com.example.util.UsbRfidParser.extractCcidUidHex(ccidFrame))

        // Rejected SW1/SW2 (63 00) returns null
        val ccidError = byteArrayOf(
            0x80.toByte(), 0x02, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00,
            0x63, 0x00
        )
        assertNull(com.example.util.UsbRfidParser.extractCcidUidHex(ccidError))

        // Multi-chunk serial/STX-ETX extraction
        val carry = StringBuilder()
        val first = com.example.util.UsbRfidParser.extractLines("\u000204AA", carry)
        assertTrue(first.isEmpty())
        val second = com.example.util.UsbRfidParser.extractLines("BBCC\u0003\r\n", carry)
        assertEquals(listOf("04AABBCC"), second)
    }

    @Test
    fun pcDashboardAndServerBundles_supportLiveFaceIdAndStudentFacePhotoInput() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("tabWorkLiveFace"))
        assertTrue(html.contains("workPaneLiveFace"))
        assertTrue(html.contains("livePwaCamImg"))
        assertTrue(html.contains("livePwaCamCanvas"))
        assertTrue(html.contains("livePwaCamVerdictBox"))
        assertTrue(html.contains("btnStuSubFace"))
        assertTrue(html.contains("stuPanelFace"))
        assertTrue(html.contains("faceManageBody"))
        assertTrue(html.contains("pwaFaceModal"))
        assertTrue(html.contains("stuFaceFileInput"))
        assertTrue(html.contains("UPDATE_STUDENT_FACE"))
        assertTrue(html.contains("setFaceIdEnabled"))
        assertTrue(html.contains("setFaceMatchThreshold"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("/api/camera/frame.jpg"))
        assertTrue(csSource.contains("/api/camera/status"))
        assertTrue(csSource.contains("camera_frame"))
        assertTrue(csSource.contains("cameraLive"))
        assertTrue(csSource.contains("UPDATE_STUDENT_FACE"))
        assertTrue(csSource.contains("facePhotoBase64"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("/api/camera/frame.jpg"))
        assertTrue(nodeScript.contains("/api/camera/status"))
        assertTrue(nodeScript.contains("cameraLive"))
        assertTrue(nodeScript.contains("UPDATE_STUDENT_FACE"))
        assertTrue(nodeScript.contains("facePhotoBase64"))
        assertFalse(nodeScript.contains("http://localhost:"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        val pyB64Match = Regex("decode_b64 '([^']+)' > \"\\\$APP_DIR/absenku-pc-server\\.py\"").find(sh)
        assertNotNull(pyB64Match)
        val pyScript = String(java.util.Base64.getDecoder().decode(pyB64Match!!.groupValues[1]), Charsets.UTF_8)
        assertTrue(pyScript.contains("/api/camera/frame.jpg"))
        assertTrue(pyScript.contains("/api/camera/status"))
        assertTrue(pyScript.contains("cameraLive"))
        assertTrue(pyScript.contains("UPDATE_STUDENT_FACE"))
        assertTrue(pyScript.contains("facePhotoBase64"))
        assertFalse(pyScript.contains("http://localhost:"))
    }

    @Test
    fun qrPrintHelper_wrapsFullStudentNameWithoutEllipsis() {
        val longName = "Muhammad Abdurrahman Al-Farisy Putra Wijaya Kusuma"
        val lines = QrPrintHelper.wrapNameLines(longName, maxCharsPerLine = 20)
        assertTrue("Expected multi-line wrapping for long name", lines.size >= 2)
        val joined = lines.joinToString(" ")
        assertEquals(longName, joined)
        assertFalse("Must never truncate name with ellipsis", joined.contains("…") || joined.contains("..."))

        val singleToken = "Superkalifragilistik"
        val chunked = QrPrintHelper.wrapNameLines(singleToken, maxCharsPerLine = 8)
        assertEquals(singleToken, chunked.joinToString(""))
        assertFalse(chunked.joinToString("").contains("…"))
    }

    @Test
    fun dashboardFilterHelper_defaultShowsOnlyAttendedDailyRecords() {
        val students = listOf(
            Student(id = "s1", nis = "101", fullName = "Andi Hadir", classId = "c1", className = "X A", active = true),
            Student(id = "s2", nis = "102", fullName = "Budi Telat", classId = "c1", className = "X A", active = true),
            Student(id = "s3", nis = "103", fullName = "Citra Sakit", classId = "c1", className = "X A", active = true),
            Student(id = "s4", nis = "104", fullName = "Dedi Belum Absen", classId = "c1", className = "X A", active = true),
            Student(id = "s5", nis = "105", fullName = "Eka Alfa Eksplisit", classId = "c1", className = "X A", active = true)
        )
        val recordsByStudent = mapOf(
            "s1" to AttendanceRecord(studentId = "s1", status = AttendanceStatus.HADIR.name, checkInTime = "06:55:00"),
            "s2" to AttendanceRecord(studentId = "s2", status = AttendanceStatus.TERLAMBAT.name, checkInTime = "07:20:00"),
            "s3" to AttendanceRecord(studentId = "s3", status = AttendanceStatus.SAKIT.name, checkInTime = "07:10:00"),
            "s5" to AttendanceRecord(studentId = "s5", status = AttendanceStatus.ALFA.name, checkInTime = "")
        )

        // Default filter (null): ONLY students who already have a daily attendance record (excludes s4)
        val defaultVisible = DashboardFilterHelper.filterDashboardStudents(
            activeStudents = students,
            recordsByStudent = recordsByStudent,
            statusFilter = null,
            holidayTitle = null
        )
        assertEquals(listOf("s2", "s3", "s1", "s5"), defaultVisible.map { it.id })
        assertFalse(defaultVisible.any { it.id == "s4" })

        // ALFA filter shows explicit ALFA + un-scanned students on non-holiday
        val alfaVisible = DashboardFilterHelper.filterDashboardStudents(
            activeStudents = students,
            recordsByStudent = recordsByStudent,
            statusFilter = AttendanceStatus.ALFA,
            holidayTitle = null
        )
        assertEquals(listOf("s4", "s5"), alfaVisible.map { it.id })
    }

    @Test
    fun pcDashboardAndServerBundles_supportBulkClassFormatAndFullQrPrint() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("bulkClassBar"))
        assertTrue(html.contains("BULK_CLASS_STATUS"))
        assertTrue(html.contains("FORMAT_STUDENTS"))
        assertTrue(html.contains("btnFormatStudentsPc"))
        assertTrue(html.contains("openPrintQrCardsWindow"))
        assertTrue(html.contains("qr-id-name"))
        assertTrue(html.contains("overflow-wrap:anywhere"))
        assertFalse(html.contains("http://localhost:"))
        assertFalse(html.contains("new Date().toISOString().slice(0, 10)"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("BULK_CLASS_STATUS"))
        assertTrue(csSource.contains("FORMAT_STUDENTS"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))
        assertFalse(csSource.contains("http://localhost"))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("BULK_CLASS_STATUS"))
        assertTrue(nodeScript.contains("FORMAT_STUDENTS"))
        assertFalse(nodeScript.contains("http://localhost:"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        val pyB64Match = Regex("decode_b64 '([^']+)' > \"\\\$APP_DIR/absenku-pc-server\\.py\"").find(sh)
        assertNotNull(pyB64Match)
        val pyScript = String(java.util.Base64.getDecoder().decode(pyB64Match!!.groupValues[1]), Charsets.UTF_8)
        assertTrue(pyScript.contains("BULK_CLASS_STATUS"))
        assertTrue(pyScript.contains("FORMAT_STUDENTS"))
        assertTrue(pyScript.contains("Access-Control-Allow-Private-Network"))
        assertFalse(pyScript.contains("http://localhost:"))
    }

    @Test
    fun pcGoogleLoginAndUnauthorizedDomainHandling_worksAcrossLocalhostAndTunnels() {
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("id=\"authDomainModal\""))
        assertTrue(html.contains("buildAuthorizedCloudUrl"))
        assertTrue(html.contains("probeLocalhostServerUrl"))
        assertTrue(html.contains("handleUnauthorizedDomainError"))
        assertTrue(html.contains("isOfficialAuthorizedHost"))
        assertTrue(html.contains("switchToLocalhostForLogin"))
        assertFalse(html.contains("Domain belum terdaftar untuk login langsung. Membuka Web Cloud Resmi..."))
        assertFalse(html.contains("http://localhost:"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("BuildLocalBrowserBaseUrl"))
        assertTrue(csSource.contains("Access-Control-Allow-Private-Network"))
        assertFalse(csSource.contains("http://localhost"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))

        val installerBat = com.example.util.PcServerBundleGenerator.buildWindowsAppInstallerBat("k")
        assertTrue(installerBat.contains("WEB_HOST=loc"))
        assertFalse(installerBat.contains("http://localhost"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        assertTrue(sh.contains("WEB_HOST=\"loc\"\"alhost\""))
        assertFalse(sh.contains("http://localhost"))
    }

    @Test
    fun faceIdSensitivityAndMinimum30PercentThreshold_enforcedConsistently() {
        assertEquals(0.30f, com.example.util.FaceRecognitionHelper.MIN_FACE_CONFIDENCE, 0.001f)
        assertEquals(30, com.example.util.FaceRecognitionHelper.MIN_FACE_THRESHOLD_PERCENT)
        assertEquals(95, com.example.util.FaceRecognitionHelper.MAX_FACE_THRESHOLD_PERCENT)

        val defaultSettings = SchoolSettings()
        assertEquals(30, defaultSettings.faceMatchThreshold)

        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("min=\"30\" max=\"95\" value=\"30\""))
        assertTrue(html.contains("faceMatchThreshold: 30"))
        assertTrue(html.contains("Math.max(30, Math.min(95"))
        val defaultHtml = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(com.example.util.PcPreConfig())
        assertEquals(defaultHtml.trim(), java.io.File("../hosting/index.html").let { f ->
            if (f.exists()) f.readText().trim() else java.io.File("hosting/index.html").readText().trim()
        })
    }

    @Test
    fun usbQrReaderAndPcServer_preserveQrPayloadsAndSupportHidSerial() {
        // 1. Standard student QR code ("ABSENKU:2026001") must keep colon & prefix as QR
        val qrParsed = com.example.util.UsbRfidParser.parseScannedPayload("ABSENKU:2026001\r\n")
        assertNotNull(qrParsed)
        assertTrue(qrParsed!!.isQrPayload)
        assertEquals("ABSENKU:2026001", qrParsed.code)

        // 2. Long (>100 char) PC pairing QR payload over multi-chunk serial stream must not be truncated
        val longPcQr = "ABSENKU_PC|http://192.168.1.45:8080|secret_key_1234567890|owner_uid_abcdef1234567890|SRV-112233|SMAN_1"
        val carry = StringBuilder()
        val p1 = com.example.util.UsbRfidParser.extractParsedLines(longPcQr.substring(0, 45), carry)
        assertTrue(p1.isEmpty())
        val p2 = com.example.util.UsbRfidParser.extractParsedLines(longPcQr.substring(45) + "\r\n", carry)
        assertEquals(1, p2.size)
        assertTrue(p2[0].isQrPayload)
        assertEquals(longPcQr, p2[0].code)

        // 3. Mixed-case URL QR payload & HID fallback symbols preserve exact characters
        val urlQr = "https://absen.sch.id/s?id=Abc_123"
        val urlParsed = com.example.util.UsbRfidParser.parseScannedPayload(urlQr)
        assertNotNull(urlParsed)
        assertTrue(urlParsed!!.isQrPayload)
        assertEquals(urlQr, urlParsed.code)
        assertEquals('_', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_MINUS, shift = true))
        assertEquals('/', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_SLASH, shift = false))
        assertEquals('|', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_BACKSLASH, shift = true))

        // 4. RFID hex & decimal card UIDs are still detected as RFID (isQrPayload = false)
        val hexRfid = com.example.util.UsbRfidParser.parseScannedPayload("04:a1:b2:c3")
        assertNotNull(hexRfid)
        assertFalse(hexRfid!!.isQrPayload)
        assertEquals("04A1B2C3", hexRfid.code)

        val decRfid = com.example.util.UsbRfidParser.parseScannedPayload("0012345678")
        assertNotNull(decRfid)
        assertFalse(decRfid!!.isQrPayload)
        assertEquals("0012345678", decRfid.code)

        // 5. No-suffix USB QR reader idle flush, ABSENKU; normalization & HID Boot Keyboard decoding
        val semiQr = com.example.util.UsbRfidParser.parseScannedPayload("absenku;2026001\t")
        assertNotNull(semiQr)
        assertTrue(semiQr!!.isQrPayload)
        assertEquals("ABSENKU:2026001", semiQr.code)

        val noSuffixCarry = StringBuilder("ABSENKU;2026099")
        val flushed = com.example.util.UsbRfidParser.flushCarryBuffer(noSuffixCarry)
        assertNotNull(flushed)
        assertTrue(flushed!!.isQrPayload)
        assertEquals("ABSENKU:2026099", flushed.code)
        assertEquals(0, noSuffixCarry.length)

        // 8-byte HID Boot Keyboard report: [mod=0x02(Shift), reserved=0, key=0x04('a'), 0..] -> "A"
        val hidBootShiftA = byteArrayOf(0x02, 0x00, 0x04, 0x00, 0x00, 0x00, 0x00, 0x00)
        assertTrue(com.example.util.UsbRfidParser.isLikelyHidBootKeyboardReport(hidBootShiftA, 8))
        val prevKeys = mutableSetOf<Int>()
        val hidCarry = StringBuilder()
        assertTrue(com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(hidBootShiftA, prevKeys, hidCarry).isEmpty())
        val hidRelease = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(hidRelease, prevKeys, hidCarry)
        // Type "1", "2" + Enter (0x28) -> "A12"
        val hidOne = byteArrayOf(0x00, 0x00, 0x1E, 0x00, 0x00, 0x00, 0x00, 0x00)
        val hidTwo = byteArrayOf(0x00, 0x00, 0x1F, 0x00, 0x00, 0x00, 0x00, 0x00)
        val hidEnter = byteArrayOf(0x00, 0x00, 0x28, 0x00, 0x00, 0x00, 0x00, 0x00)
        assertTrue(com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(hidOne, prevKeys, hidCarry).isEmpty())
        assertTrue(com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(hidTwo, prevKeys, hidCarry).isEmpty())
        val hidDone = com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(hidEnter, prevKeys, hidCarry)
        assertEquals(1, hidDone.size)
        assertTrue(hidDone[0].isQrPayload)
        assertEquals("A12", hidDone[0].code)

        // 6. PC Cloud PWA, LAN Dashboard & Desktop PC servers include responsive HID idle flush & rich SCAN status
        val html = com.example.util.PcPwaHtmlBuilder.buildPcDashboardHtml(
            com.example.util.PcPreConfig(ownerUid = "owner_1", serverCode = "SRV-112233", schoolName = "SMAN 1")
        )
        assertTrue(html.contains("chkUsbGlobalCapture"))
        assertTrue(html.contains("togglePcUsbSerial"))
        assertTrue(html.contains("navigator.serial"))
        assertTrue(html.contains("detectPcScanMethod"))
        assertTrue(html.contains("pcUsbIdleTimer"))
        assertTrue(html.contains("isPcTextFocusEl"))
        assertTrue(html.contains("findPcStudentByScan"))
        assertTrue(html.contains("<option value=\"AUTO\" selected>"))
        assertFalse(html.contains("http://localhost:"))
        assertFalse(html.contains("new Date().toISOString().slice(0, 10)"))

        val mgr = com.example.data.server.LocalLanServerManager()
        val mBuildLan = mgr.javaClass.getDeclaredMethod("buildPcControlHtml")
        mBuildLan.isAccessible = true
        val lanHtml = mBuildLan.invoke(mgr) as String
        assertTrue(lanHtml.contains("chkLanUsbGlobal"))
        assertTrue(lanHtml.contains("toggleLanUsbSerial"))
        assertTrue(lanHtml.contains("detectLanScanMethod"))
        assertTrue(lanHtml.contains("lanUsbIdleTimer"))
        assertTrue(lanHtml.contains("isLanTextFocusEl"))
        assertTrue(lanHtml.contains("<option value=\"AUTO\" selected>"))
        assertFalse(lanHtml.contains("http://localhost:"))
        assertFalse(lanHtml.contains("new Date().toISOString().slice(0, 10)"))

        val csSource = com.example.util.PcServerBundleGenerator.buildWindowsCSharpAppSource("k")
        assertTrue(csSource.contains("ProcessPcScanCommandLocked"))
        assertTrue(csSource.contains("alreadyCheckedIn"))
        assertTrue(csSource.contains("/api/usb-devices"))
        assertTrue(csSource.contains("ScanUsbDevicesPayload"))
        assertTrue(csSource.contains("SerialPort"))
        assertTrue(csSource.contains("ProcessCmdKey"))
        assertTrue(csSource.contains("CleanScanCode"))
        assertTrue(csSource.contains("this.KeyPreview = true"))
        assertFalse(csSource.contains("\$\""))
        assertFalse(csSource.contains("?."))

        val nodeScript = com.example.util.PcServerBundleGenerator.buildNodePcServerScript("k")
        assertTrue(nodeScript.contains("alreadyCheckedIn"))
        assertTrue(nodeScript.contains("SUDAH ABSEN:"))
        assertTrue(nodeScript.contains("/api/usb-devices"))
        assertTrue(nodeScript.contains("listUsbDevices"))

        val sh = com.example.util.PcServerBundleGenerator.buildMacLinuxAppInstallerSh("k")
        val pyB64Match = Regex("decode_b64 '([^']+)' > \"\\\$APP_DIR/absenku-pc-server\\.py\"").find(sh)
        assertNotNull(pyB64Match)
        val pyScript = String(java.util.Base64.getDecoder().decode(pyB64Match!!.groupValues[1]), Charsets.UTF_8)
        assertTrue(pyScript.contains("alreadyCheckedIn"))
        assertTrue(pyScript.contains("SUDAH ABSEN:"))
        assertTrue(pyScript.contains("/api/usb-devices"))

        // 7. CashCow HC-P10 HID-POS & AIM symbology prefix cleanup + WebHID / Ctrl+J/M
        val hidPosPacket = byteArrayOf(0x02, 15, *("ABSENKU:2026007".toByteArray(Charsets.UTF_8)), 0x00, 0x00)
        assertEquals("ABSENKU:2026007", com.example.util.UsbRfidParser.extractHidPosText(hidPosPacket, hidPosPacket.size))

        val aimQr = com.example.util.UsbRfidParser.parseScannedPayload("]Q1ABSENKU:2026007\r\n")
        assertNotNull(aimQr)
        assertTrue(aimQr!!.isQrPayload)
        assertEquals("ABSENKU:2026007", aimQr.code)

        val aimRfid = com.example.util.UsbRfidParser.parseScannedPayload("]C104A1B2C301")
        assertNotNull(aimRfid)
        assertFalse(aimRfid!!.isQrPayload)
        assertEquals("04A1B2C301", aimRfid.code)

        assertTrue(html.contains("navigator.hid"))
        assertTrue(html.contains("/api/usb-devices"))
        assertTrue(html.contains("isCtrlTerminator"))
        assertTrue(html.contains("autoReconnectPcUsbHid"))
        assertTrue(html.contains("pcHidUsageToChar"))
        assertTrue(html.contains("pcUsbSuppressButtonUntil"))
        assertTrue(lanHtml.contains("navigator.hid"))
        assertTrue(lanHtml.contains("/api/usb-devices"))
        assertTrue(lanHtml.contains("isCtrlTerminator"))
        assertTrue(lanHtml.contains("autoReconnectLanUsbHid"))
        assertTrue(lanHtml.contains("lanHidUsageToChar"))
        assertTrue(lanHtml.contains("lanUsbSuppressButtonUntil"))
        assertTrue(csSource.contains("RegisterRawInputDevices"))
        assertTrue(csSource.contains("WM_INPUT_MSG"))
        assertTrue(csSource.contains("c-p10"))
        assertTrue(csSource.contains("CollectRawInputUsbDevices"))
        assertTrue(csSource.contains("GetRawInputDeviceList"))
        assertTrue(html.contains("<select id=\"scanMethod\" onchange=\"this.blur()\">"))
        assertTrue(lanHtml.contains("<select id=\"scanMethodSelect\" onchange=\"this.blur()\">"))
        assertEquals(
            'A',
            com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_A, shift = true)
        )
        assertEquals(
            'a',
            com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_A, shift = false)
        )

        // 8. Android INT endpoint bulkTransfer length clamping & external USB Keypad acceptance
        assertEquals(
            64,
            com.example.util.UsbRfidParser.computeTransferLength(
                endpointType = android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_INT,
                maxPacketSize = 64,
                bufferCapacity = 256
            )
        )
        assertEquals(
            256,
            com.example.util.UsbRfidParser.computeTransferLength(
                endpointType = android.hardware.usb.UsbConstants.USB_ENDPOINT_XFER_BULK,
                maxPacketSize = 64,
                bufferCapacity = 256
            )
        )
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "USB HID Keypad",
                isVirtual = false,
                isExternal = true,
                vendorId = 0x28E9,
                productId = 0x0289,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertFalse(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "gpio-keypad",
                isVirtual = false,
                isExternal = false,
                vendorId = 0,
                productId = 0,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "CashCow HC-P10 Barcode Keypad",
                isVirtual = false,
                isExternal = false,
                vendorId = 0,
                productId = 0,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "Nippon 2D Scanner",
                isVirtual = false,
                isExternal = true,
                vendorId = 0x28E9,
                productId = 0x0289,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "USB QWERTY Barcode",
                isVirtual = false,
                isExternal = true,
                vendorId = 0x28E9,
                productId = 0x0289,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "  ",
                isVirtual = false,
                isExternal = true,
                vendorId = 0x1A2B,
                productId = 0x0001,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )
        assertFalse(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "qwerty2",
                isVirtual = false,
                isExternal = false,
                vendorId = 0,
                productId = 0,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )

        // 9. 64-byte zero-padded & Report-ID-prefixed HID keyboard reports (common on 2D USB scanners)
        val padded64ShiftA = ByteArray(64).apply { this[0] = 0x02; this[2] = 0x04 }
        assertTrue(com.example.util.UsbRfidParser.isLikelyHidBootKeyboardReport(padded64ShiftA, 64))
        val reportIdKeyboardB = byteArrayOf(0x01, 0x02, 0x00, 0x05, 0x00, 0x00, 0x00, 0x00, 0x00)
        assertTrue(com.example.util.UsbRfidParser.isLikelyHidBootKeyboardReport(reportIdKeyboardB, reportIdKeyboardB.size))
        val rpPrev = mutableSetOf<Int>()
        val rpCarry = StringBuilder()
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(padded64ShiftA, rpPrev, rpCarry, 64)
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(ByteArray(64), rpPrev, rpCarry, 64)
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(reportIdKeyboardB, rpPrev, rpCarry, reportIdKeyboardB.size)
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(ByteArray(9), rpPrev, rpCarry, 9)
        com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(
            byteArrayOf(0x01, 0x00, 0x00, 0x1E, 0x00, 0x00, 0x00, 0x00, 0x00),
            rpPrev,
            rpCarry,
            9
        )
        val rpDone = com.example.util.UsbRfidParser.decodeHidKeyboardReportParsed(
            byteArrayOf(0x01, 0x00, 0x00, 0x28, 0x00, 0x00, 0x00, 0x00, 0x00),
            rpPrev,
            rpCarry,
            9
        )
        assertEquals(1, rpDone.size)
        assertEquals("AB1", rpDone[0].code)

        // 10. Hyphenated barcodes ("10-2026-01") must preserve hyphens while byte-pair RFID ("04-A1-B2-C3") normalizes
        val hyphenBarcode = com.example.util.UsbRfidParser.parseScannedPayload("10-2026-01\r\n")
        assertNotNull(hyphenBarcode)
        assertTrue(hyphenBarcode!!.isQrPayload)
        assertEquals("10-2026-01", hyphenBarcode.code)

        val hyphenRfid = com.example.util.UsbRfidParser.parseScannedPayload("04-a1-b2-c3\r\n")
        assertNotNull(hyphenRfid)
        assertFalse(hyphenRfid!!.isQrPayload)
        assertEquals("04A1B2C3", hyphenRfid.code)

        // 8-byte Report-ID-prefixed HID keyboard report ([0x01, mod=0x02, 0x00, k1='a', 0..0])
        val reportId8Byte = byteArrayOf(0x01, 0x02, 0x00, 0x04, 0x00, 0x00, 0x00, 0x00)
        assertTrue(com.example.util.UsbRfidParser.isLikelyHidBootKeyboardReport(reportId8Byte, 8))

        // Numpad operator keys & CashCow HC-P10 device name recognition
        assertEquals('-', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_NUMPAD_SUBTRACT))
        assertEquals('/', com.example.util.UsbRfidParser.keyCodeToFallbackChar(android.view.KeyEvent.KEYCODE_NUMPAD_DIVIDE))
        assertTrue(
            com.example.util.UsbRfidParser.isScannerInputDeviceMetadata(
                name = "2D Reader",
                isVirtual = false,
                isExternal = false,
                vendorId = 0,
                productId = 0,
                sources = android.view.InputDevice.SOURCE_KEYBOARD
            )
        )

        // 11. Printable ASCII in 64-byte zero-padded packet must not lose leading bytes, and student matching handles QR/NIS/dropped-colon variants
        val asciiPadded64 = ByteArray(64)
        "A 12345678901234567890123456789012".toByteArray(Charsets.UTF_8).copyInto(asciiPadded64)
        assertEquals(
            "A 12345678901234567890123456789012",
            com.example.util.UsbRfidParser.extractHidPosText(asciiPadded64, 64)
        )

        assertEquals("ABSENKU:2026007", com.example.util.UsbRfidParser.normalizeQrPayload("]Q1absenku/2026007"))
        assertEquals("ABSENKU:2026007", com.example.util.UsbRfidParser.normalizeQrPayload("absenku;2026007"))

        val testStudents = listOf(
            Student(
                id = "stu_1",
                nis = "2026001",
                fullName = "Budi Santoso",
                classId = "cls_1",
                className = "X IPA 1",
                rfidUid = "04A1B2C3",
                qrCode = "ABSENKU:2026001",
                active = true
            ),
            Student(
                id = "stu_2",
                nis = "99",
                fullName = "Siti Aisyah",
                classId = "cls_1",
                className = "X IPA 1",
                rfidUid = "",
                qrCode = "ABSENKU:99",
                active = true
            )
        )
        assertEquals("stu_1", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "]Q1ABSENKU:2026001")?.id)
        assertEquals("stu_1", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "absenku;2026001")?.id)
        assertEquals("stu_1", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "ABSENKU2026001")?.id)
        assertEquals("stu_1", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "2026001")?.id)
        assertEquals("stu_1", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "04-a1-b2-c3")?.id)
        assertEquals("stu_2", com.example.util.UsbRfidParser.matchStudentByScanCode(testStudents, "99")?.id)

        val shortScan = com.example.util.UsbRfidParser.parseScannedPayload("99", minLength = 2)
        assertNotNull(shortScan)
        assertEquals("99", shortScan!!.code)
    }

    private fun unzipToMap(bytes: ByteArray): Map<String, String> {
        val out = mutableMapOf<String, String>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                out[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return out
    }
}
