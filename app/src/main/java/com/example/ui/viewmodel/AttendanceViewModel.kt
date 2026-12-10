package com.example.ui.viewmodel

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.AttendanceRepository
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.AuthorizedTeacher
import com.example.data.model.DailyRecapSummary
import com.example.data.model.DailyStats
import com.example.data.model.FaceLiveStatus
import com.example.data.model.Holiday
import com.example.data.model.HolidayCategory
import com.example.data.model.LanServerStatus
import com.example.data.model.MonthlyRecapSummary
import com.example.data.model.PcServerEndpoint
import com.example.data.model.PcSyncStatus
import com.example.data.model.ScanFeedback
import com.example.data.model.ScanMethod
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.ServerPreferences
import com.example.data.model.Student
import com.example.data.model.UiState
import com.example.data.model.UsbReaderStatus
import com.example.data.server.LocalLanServerManager
import com.example.data.server.PcWebhookSyncClient
import com.example.data.server.RemotePcCommand
import com.example.data.server.ServerPreferencesRepository
import com.example.util.DateTimeUtils
import com.example.util.FaceRecognitionHelper
import com.example.util.ImportedStudentRow
import com.example.util.ParsedPcPairing
import com.example.util.PcPairingUtils
import com.example.util.PcPreConfig
import com.example.util.PcPwaHtmlBuilder
import com.example.util.RfidUidGenerator
import com.example.util.UsbRfidParser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections

data class SchoolDashboardData(
    val settings: SchoolSettings = SchoolSettings(),
    val classes: List<SchoolClass> = emptyList(),
    val students: List<Student> = emptyList(),
    val attendance: List<AttendanceRecord> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val dailyRecaps: List<DailyRecapSummary> = emptyList(),
    val monthlyRecaps: List<MonthlyRecapSummary> = emptyList()
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class AttendanceViewModel(
    private val repository: AttendanceRepository,
    private val serverPrefsRepo: ServerPreferencesRepository,
    private val lanServerManager: LocalLanServerManager,
    private val pcWebhookClient: PcWebhookSyncClient,
    val signedInUserId: String,
    val signedInEmail: String,
    val workspaceOwnerId: String
) : ViewModel() {

    private companion object {
        const val TAG = "AttendanceVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val isServerOwner: Boolean = (signedInUserId == workspaceOwnerId)
    val serverCode: String = AttendanceRepository.generateServerCode(workspaceOwnerId)

    private val myMemberRecord: StateFlow<AuthorizedTeacher?> = if (isServerOwner) {
        MutableStateFlow<AuthorizedTeacher?>(null).asStateFlow()
    } else {
        repository.observeMyAuthorizedMember(workspaceOwnerId, signedInEmail)
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing caller role", error)
                emit(null)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = null
            )
    }

    val isAdmin: StateFlow<Boolean> = if (isServerOwner) {
        MutableStateFlow(true).asStateFlow()
    } else {
        myMemberRecord
            .map { member ->
                member != null && member.active && member.role.equals("ADMIN", ignoreCase = true)
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = false
            )
    }

    private fun hasAdminPermission(): Boolean = isServerOwner || isAdmin.value

    private val recapsFlow = combine(
        repository.observeDailyRecaps(workspaceOwnerId),
        repository.observeMonthlyRecaps(workspaceOwnerId)
    ) { daily, monthly ->
        daily to monthly
    }

    val dashboardState: StateFlow<UiState<SchoolDashboardData>> = combine(
        repository.observeSettings(workspaceOwnerId),
        repository.observeClasses(workspaceOwnerId),
        repository.observeStudents(workspaceOwnerId),
        repository.observeAttendance(workspaceOwnerId),
        repository.observeHolidays(workspaceOwnerId),
        recapsFlow
    ) { arr ->
        val settings = arr[0] as SchoolSettings
        @Suppress("UNCHECKED_CAST")
        val classes = arr[1] as List<SchoolClass>
        @Suppress("UNCHECKED_CAST")
        val students = arr[2] as List<Student>
        @Suppress("UNCHECKED_CAST")
        val attendance = arr[3] as List<AttendanceRecord>
        @Suppress("UNCHECKED_CAST")
        val holidays = arr[4] as List<Holiday>
        @Suppress("UNCHECKED_CAST")
        val recaps = arr[5] as Pair<List<DailyRecapSummary>, List<MonthlyRecapSummary>>

        if (hasAdminPermission()) {
            lanServerManager.updateSnapshot(
                settings = settings,
                classes = classes,
                students = students,
                attendance = attendance,
                holidays = holidays,
                dailyRecaps = recaps.first,
                monthlyRecaps = recaps.second
            )
        }
        val dashData = SchoolDashboardData(
            settings = settings,
            classes = classes,
            students = students,
            attendance = attendance,
            holidays = holidays,
            dailyRecaps = recaps.first,
            monthlyRecaps = recaps.second
        )
        if (hasAdminPermission()) {
            lanServerManager.setPreConfig(buildPcPreConfig(dashData))
        }
        dashData
    }
        .map<SchoolDashboardData, UiState<SchoolDashboardData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing school data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat data absensi dari Cloud."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val authorizedTeachers: StateFlow<List<AuthorizedTeacher>> = isAdmin
        .flatMapLatest { admin ->
            if (admin) {
                repository.observeAuthorizedTeachers(workspaceOwnerId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing authorized teachers", error)
                        emit(emptyList())
                    }
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList()
        )

    val serverPreferences: StateFlow<ServerPreferences> = serverPrefsRepo.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ServerPreferences()
        )

    val lanServerStatus: StateFlow<LanServerStatus> = lanServerManager.status

    private val _pcSyncStatus = MutableStateFlow(PcSyncStatus())
    val pcSyncStatus: StateFlow<PcSyncStatus> = _pcSyncStatus.asStateFlow()

    private val _scanFeedback = MutableStateFlow<ScanFeedback>(ScanFeedback.Idle)
    val scanFeedback: StateFlow<ScanFeedback> = _scanFeedback.asStateFlow()

    private val _lastScannedRfidUid = MutableStateFlow<String?>(null)
    val lastScannedRfidUid: StateFlow<String?> = _lastScannedRfidUid.asStateFlow()

    private val _activeScanSession = MutableStateFlow(AttendanceSession.MORNING)
    val activeScanSession: StateFlow<AttendanceSession> = _activeScanSession.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _usbReaderStatus = MutableStateFlow(UsbReaderStatus())
    val usbReaderStatus: StateFlow<UsbReaderStatus> = _usbReaderStatus.asStateFlow()

    private val _liveFaceStatus = MutableStateFlow(FaceLiveStatus())
    val liveFaceStatus: StateFlow<FaceLiveStatus> = _liveFaceStatus.asStateFlow()

    private val _selectedCameraId = MutableStateFlow<String?>(null)
    val selectedCameraId: StateFlow<String?> = _selectedCameraId.asStateFlow()

    private val _liveStreamToPcEnabled = MutableStateFlow(true)
    val liveStreamToPcEnabled: StateFlow<Boolean> = _liveStreamToPcEnabled.asStateFlow()

    private var lastScanKey: String = ""
    private var lastScanMillis: Long = 0L
    private var pcSyncLoopJob: Job? = null
    private val processedPcCommandIds = linkedSetOf<String>()
    private var directorySyncedForSchool: String? = null
    @Volatile
    private var rfidCaptureOnlyMode: Boolean = false
    @Volatile
    private var lastLocalPcConnectAtMs: Long = 0L
    @Volatile
    private var lastCameraPushMs: Long = 0L
    @Volatile
    private var lastVerdictInfo = LocalLanServerManager.FaceVerdictInfo()
    private val processedPendingFaceKeys = Collections.synchronizedSet(HashSet<String>())
    @Volatile
    private var pendingUsbScan: Triple<String, Boolean, AttendanceSession>? = null

    private val pcControlBridge = object : LocalLanServerManager.PcControlBridge {
        override suspend fun onScanFromPc(
            code: String,
            method: ScanMethod,
            allowOnHoliday: Boolean,
            session: AttendanceSession
        ): Pair<Boolean, String> {
            val cleanCode = code.trim()
            if (cleanCode.isEmpty()) return false to "Kode scan kosong."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."

            val student = findMatchingStudent(data.students, cleanCode)
                ?: return false to "Siswa dengan kode '$cleanCode' tidak ditemukan."

            val today = DateTimeUtils.todayDateKey()
            val holidayTitle = DateTimeUtils.findHolidayForDate(today, data.holidays, data.settings)
            if (holidayTitle != null && !allowOnHoliday) {
                return false to "Hari libur ($holidayTitle). Centang opsi izin libur untuk melanjutkan."
            }

            val faceCheck = verifyLiveFaceForStudent(student, data.settings, method)
            if (!faceCheck.passed) {
                return false to faceCheck.reason
            }

            val existing = data.attendance.firstOrNull { it.dateKey == today && it.studentId == student.id }
            val (hour, minute) = DateTimeUtils.currentHourMinute()
            val checkInTime = DateTimeUtils.currentTimeString()

            if (session == AttendanceSession.AFTER_BREAK) {
                if (existing != null && existing.hasAfterBreakCheckIn()) {
                    return false to "${student.fullName} sudah absen setelah istirahat pukul ${existing.afterBreakCheckInTime} (${existing.afterBreakStatusEnum()?.label ?: "Hadir"})."
                }
                val (status, lateMinutes) = DateTimeUtils.computeBreakLateStatus(hour, minute, data.settings)
                val notes = if (holidayTitle != null) "Istirahat saat $holidayTitle (via PC)" else "Scan Istirahat via PC"
                val res = repository.recordAfterBreakAttendanceIfAbsent(
                    workspaceUserId = workspaceOwnerId,
                    student = student,
                    dateKey = today,
                    status = status,
                    scanMethod = method,
                    checkInTime = checkInTime,
                    lateMinutes = lateMinutes,
                    notes = notes
                )
                return res.fold(
                    onSuccess = { existingOnCloud ->
                        if (existingOnCloud != null) {
                            return@fold false to "${student.fullName} sudah absen setelah istirahat pukul ${existingOnCloud.afterBreakCheckInTime}."
                        }
                        val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                        val mergedRecord = if (existing != null) {
                            existing.copy(
                                afterBreakCheckInTime = checkInTime,
                                afterBreakStatus = status.name,
                                afterBreakLateMinutes = lateMinutes,
                                afterBreakScanMethod = method.name
                            )
                        } else {
                            AttendanceRecord(
                                studentId = student.id,
                                studentName = student.fullName,
                                nis = student.nis,
                                classId = student.classId,
                                className = student.className,
                                dateKey = today,
                                status = AttendanceStatus.HADIR.name,
                                scanMethod = method.name,
                                checkInTime = checkInTime,
                                lateMinutes = 0,
                                notes = notes,
                                afterBreakCheckInTime = checkInTime,
                                afterBreakStatus = status.name,
                                afterBreakLateMinutes = lateMinutes,
                                afterBreakScanMethod = method.name
                            )
                        }
                        val updatedData = latestData.copy(
                            attendance = latestData.attendance.filterNot {
                                it.dateKey == today && it.studentId == student.id
                            } + mergedRecord
                        )
                        syncRecapToCloudInternal(updatedData, today)
                        pushToPcServerIfEnabled(latestData.settings.schoolName, mergedRecord)
                        _actionMessage.value = "Scan PC (Setelah Istirahat): ${student.fullName} (${status.label})"
                        val detail = if (lateMinutes > 0) "${status.label} +$lateMinutes mnt" else status.label
                        true to "Istirahat Tercatat: ${student.fullName} ($detail) pukul $checkInTime"
                    },
                    onFailure = { err ->
                        false to (err.localizedMessage ?: "Gagal menyimpan absensi setelah istirahat.")
                    }
                )
            }

            if (existing != null && existing.statusEnum() != AttendanceStatus.ALFA) {
                val stLabel = existing.statusEnum().label
                val timeText = existing.checkInTime.ifBlank { "-" }
                return false to "${student.fullName} sudah tercatat $stLabel pukul $timeText."
            }

            val (status, lateMinutes) = DateTimeUtils.computeLateStatus(hour, minute, data.settings)
            val newRecord = AttendanceRecord(
                studentId = student.id,
                studentName = student.fullName,
                nis = student.nis,
                classId = student.classId,
                className = student.className,
                dateKey = today,
                status = status.name,
                scanMethod = method.name,
                checkInTime = checkInTime,
                lateMinutes = lateMinutes,
                notes = if (holidayTitle != null) "Masuk saat $holidayTitle (via PC)" else "Scan via Kontrol PC"
            )

            val res = repository.recordScanAttendanceIfAbsent(workspaceOwnerId, newRecord)
            return res.fold(
                onSuccess = { existingOnCloud ->
                    if (existingOnCloud != null) {
                        return@fold false to "${student.fullName} sudah diabsen pukul ${existingOnCloud.checkInTime} (${existingOnCloud.statusEnum().label})."
                    }
                    val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                    val updatedData = latestData.copy(
                        attendance = latestData.attendance.filterNot {
                            it.dateKey == today && it.studentId == student.id
                        } + newRecord
                    )
                    syncRecapToCloudInternal(updatedData, today)
                    pushToPcServerIfEnabled(latestData.settings.schoolName, newRecord)
                    _actionMessage.value = "Scan PC: ${student.fullName} (${status.label})"
                    val detail = if (lateMinutes > 0) "${status.label} +$lateMinutes mnt" else status.label
                    true to "Berhasil: ${student.fullName} ($detail) pukul $checkInTime"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyimpan absensi ke Cloud.")
                }
            )
        }

        override suspend fun onManualAttendanceFromPc(
            studentId: String,
            dateKey: String,
            status: AttendanceStatus,
            lateMinutes: Int,
            notes: String,
            session: AttendanceSession
        ): Pair<Boolean, String> {
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            val student = data.students.firstOrNull { it.id == studentId }
                ?: return false to "Siswa tidak ditemukan."

            val isCheckIn = status == AttendanceStatus.HADIR || status == AttendanceStatus.TERLAMBAT
            val checkInTime = if (isCheckIn) DateTimeUtils.currentTimeString() else ""
            val cleanLate = if (status == AttendanceStatus.TERLAMBAT) lateMinutes.coerceIn(1, 1440) else 0

            if (session == AttendanceSession.AFTER_BREAK && isCheckIn) {
                val res = repository.recordAfterBreakAttendanceIfAbsent(
                    workspaceUserId = workspaceOwnerId,
                    student = student,
                    dateKey = dateKey,
                    status = status,
                    scanMethod = ScanMethod.MANUAL,
                    checkInTime = checkInTime,
                    lateMinutes = cleanLate,
                    notes = notes.ifBlank { "Kontrol PC (Setelah Istirahat)" },
                    forceOverwrite = true
                )
                return res.fold(
                    onSuccess = {
                        val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                        val existing = latestData.attendance.firstOrNull { it.dateKey == dateKey && it.studentId == student.id }
                        val merged = (existing ?: AttendanceRecord(
                            studentId = student.id,
                            studentName = student.fullName,
                            nis = student.nis,
                            classId = student.classId,
                            className = student.className,
                            dateKey = dateKey,
                            status = AttendanceStatus.HADIR.name,
                            scanMethod = ScanMethod.MANUAL.name,
                            checkInTime = checkInTime,
                            lateMinutes = 0,
                            notes = notes.ifBlank { "Absen setelah istirahat" }
                        )).copy(
                            afterBreakCheckInTime = checkInTime,
                            afterBreakStatus = status.name,
                            afterBreakLateMinutes = cleanLate,
                            afterBreakScanMethod = ScanMethod.MANUAL.name
                        )
                        val updatedData = latestData.copy(
                            attendance = latestData.attendance.filterNot {
                                it.dateKey == dateKey && it.studentId == student.id
                            } + merged
                        )
                        syncRecapToCloudInternal(updatedData, dateKey)
                        pushToPcServerIfEnabled(latestData.settings.schoolName, merged)
                        _actionMessage.value = "Kontrol PC (Istirahat): ${student.fullName} -> ${status.label}"
                        true to "Absen istirahat ${student.fullName} disimpan: ${status.label}"
                    },
                    onFailure = { err ->
                        false to (err.localizedMessage ?: "Gagal menyimpan absen istirahat.")
                    }
                )
            }

            val existingRec = data.attendance.firstOrNull { it.dateKey == dateKey && it.studentId == student.id }
            val record = AttendanceRecord(
                studentId = student.id,
                studentName = student.fullName,
                nis = student.nis,
                classId = student.classId,
                className = student.className,
                dateKey = dateKey,
                status = status.name,
                scanMethod = ScanMethod.MANUAL.name,
                checkInTime = checkInTime,
                lateMinutes = cleanLate,
                notes = notes,
                afterBreakCheckInTime = existingRec?.afterBreakCheckInTime ?: "",
                afterBreakStatus = existingRec?.afterBreakStatus ?: "",
                afterBreakLateMinutes = existingRec?.afterBreakLateMinutes ?: 0,
                afterBreakScanMethod = existingRec?.afterBreakScanMethod ?: ""
            )

            val res = repository.recordAttendance(workspaceOwnerId, record)
            return res.fold(
                onSuccess = {
                    val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                    val updatedData = latestData.copy(
                        attendance = latestData.attendance.filterNot {
                            it.dateKey == dateKey && it.studentId == student.id
                        } + record
                    )
                    syncRecapToCloudInternal(updatedData, dateKey)
                    pushToPcServerIfEnabled(latestData.settings.schoolName, record)
                    _actionMessage.value = "Kontrol PC: ${student.fullName} -> ${status.label}"
                    true to "Status ${student.fullName} diperbarui: ${status.label}"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal memperbarui status.")
                }
            )
        }

        override suspend fun onSaveSettingsFromPc(
            schoolName: String,
            startHour: Int,
            startMinute: Int,
            lateToleranceMinutes: Int,
            fridayHoliday: Boolean,
            saturdayHoliday: Boolean,
            sundayHoliday: Boolean,
            breakAttendanceEnabled: Boolean,
            breakReturnHour: Int,
            breakReturnMinute: Int,
            breakToleranceMinutes: Int,
            faceIdEnabled: Boolean,
            faceMatchThreshold: Int
        ): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            val newSettings = data.settings.copy(
                schoolName = schoolName.ifBlank { data.settings.schoolName },
                startHour = startHour.coerceIn(0, 23),
                startMinute = startMinute.coerceIn(0, 59),
                lateToleranceMinutes = lateToleranceMinutes.coerceIn(0, 180),
                fridayHoliday = fridayHoliday,
                saturdayHoliday = saturdayHoliday,
                sundayHoliday = sundayHoliday,
                breakAttendanceEnabled = breakAttendanceEnabled,
                breakReturnHour = breakReturnHour.coerceIn(0, 23),
                breakReturnMinute = breakReturnMinute.coerceIn(0, 59),
                breakToleranceMinutes = breakToleranceMinutes.coerceIn(0, 180),
                faceIdEnabled = faceIdEnabled,
                faceMatchThreshold = faceMatchThreshold.coerceIn(30, 95)
            )
            return repository.saveSettings(workspaceOwnerId, newSettings).fold(
                onSuccess = {
                    syncRecapToCloudInternal(data.copy(settings = newSettings), DateTimeUtils.todayDateKey())
                    _actionMessage.value = "Pengaturan jadwal & Face ID diperbarui dari PC"
                    true to "Pengaturan sekolah, jadwal & Face ID tersimpan ke Cloud"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyimpan pengaturan.")
                }
            )
        }

        override suspend fun onAddHolidayFromPc(
            dateKey: String,
            title: String,
            category: HolidayCategory
        ): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            val holiday = Holiday(
                dateKey = dateKey,
                title = title,
                category = category.name
            )
            return repository.saveHoliday(workspaceOwnerId, holiday).fold(
                onSuccess = {
                    val updatedHolidays = data.holidays.filterNot { it.dateKey == dateKey } + holiday
                    syncRecapToCloudInternal(data.copy(holidays = updatedHolidays), dateKey)
                    _actionMessage.value = "Hari libur '$title' ditambahkan dari PC"
                    true to "Hari libur '$title' tersimpan ke Cloud"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyimpan hari libur.")
                }
            )
        }

        override suspend fun onDeleteHolidayFromPc(holidayId: String): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            return repository.deleteHoliday(workspaceOwnerId, holidayId).fold(
                onSuccess = {
                    val updatedHolidays = data.holidays.filterNot { it.id == holidayId }
                    syncRecapToCloudInternal(data.copy(holidays = updatedHolidays), DateTimeUtils.todayDateKey())
                    _actionMessage.value = "Hari libur dihapus dari PC"
                    true to "Hari libur berhasil dihapus"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menghapus hari libur.")
                }
            )
        }

        override suspend fun onAddStudentFromPc(
            nis: String,
            fullName: String,
            className: String,
            rfidUid: String,
            parentPhone: String,
            homeroomTeacher: String,
            facePhotoBase64: String
        ): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val cleanNis = nis.trim()
            val cleanName = fullName.trim()
            val cleanClass = className.trim().ifEmpty { "Umum" }
            val cleanTeacher = homeroomTeacher.trim().ifEmpty { "Wali Kelas $cleanClass" }
            if (cleanNis.isEmpty() || cleanName.isEmpty()) {
                return false to "NIS dan Nama Siswa wajib diisi."
            }
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."

            var extractedTemplate = ""
            var extractedThumb = ""
            var enrolledAt = ""
            if (facePhotoBase64.isNotBlank()) {
                val faceExtract = extractFaceFromBase64Photo(facePhotoBase64)
                    ?: return false to "Wajah tidak terdeteksi pada foto siswa! Gunakan foto wajah yang jelas menghadap kamera."
                extractedTemplate = faceExtract.first
                extractedThumb = faceExtract.second
                enrolledAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
            }

            val existingClass = data.classes.firstOrNull {
                it.name.equals(cleanClass, ignoreCase = true)
            }
            val classId = if (existingClass != null) {
                existingClass.id
            } else {
                val created = repository.saveClass(
                    workspaceOwnerId,
                    SchoolClass(
                        name = cleanClass,
                        gradeLevel = cleanClass.substringBefore(" ").take(20).ifEmpty { "-" },
                        homeroomTeacher = cleanTeacher,
                        homeroomWhatsapp = ""
                    )
                )
                created.getOrElse { err ->
                    return false to (err.localizedMessage ?: "Gagal membuat kelas baru.")
                }
            }

            val newStudent = Student(
                nis = cleanNis,
                fullName = cleanName,
                classId = classId,
                className = existingClass?.name ?: cleanClass,
                rfidUid = rfidUid,
                qrCode = "ABSENKU:$cleanNis",
                parentPhone = parentPhone,
                faceTemplate = extractedTemplate,
                facePhotoBase64 = extractedThumb,
                faceEnrolledAt = enrolledAt,
                active = true
            )
            return repository.saveStudent(workspaceOwnerId, newStudent).fold(
                onSuccess = {
                    val faceMsg = if (extractedTemplate.isNotBlank()) " + Face ID" else ""
                    _actionMessage.value = "Siswa '$cleanName'$faceMsg ditambahkan dari PC"
                    true to "Siswa '$cleanName' ($cleanClass)$faceMsg berhasil ditambahkan ke Cloud"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyimpan siswa.")
                }
            )
        }

        override suspend fun onUpdateStudentFaceFromPc(
            studentId: String,
            facePhotoBase64: String
        ): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val cleanId = studentId.trim()
            if (cleanId.isEmpty()) return false to "ID siswa kosong."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            val student = data.students.firstOrNull { it.id == cleanId }
                ?: return false to "Siswa tidak ditemukan."

            if (facePhotoBase64.isBlank()) {
                return repository.updateStudentFace(
                    userId = workspaceOwnerId,
                    studentId = cleanId,
                    faceTemplate = "",
                    facePhotoBase64 = "",
                    faceEnrolledAt = ""
                ).fold(
                    onSuccess = {
                        _actionMessage.value = "Data Face ID ${student.fullName} dihapus dari PC"
                        true to "Data wajah ${student.fullName} dihapus"
                    },
                    onFailure = { err ->
                        false to (err.localizedMessage ?: "Gagal menghapus wajah.")
                    }
                )
            }

            val extracted = extractFaceFromBase64Photo(facePhotoBase64)
                ?: return false to "Wajah tidak terdeteksi pada foto! Pastikan wajah menghadap kamera dengan cahaya cukup."

            val enrolledAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
            return repository.updateStudentFace(
                userId = workspaceOwnerId,
                studentId = cleanId,
                faceTemplate = extracted.first,
                facePhotoBase64 = extracted.second,
                faceEnrolledAt = enrolledAt
            ).fold(
                onSuccess = {
                    _actionMessage.value = "Foto Face ID ${student.fullName} berhasil didaftarkan dari PC"
                    true to "Face ID ${student.fullName} aktif & tersimpan ke Cloud"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyimpan Face ID.")
                }
            )
        }

        override suspend fun onImportStudentsFromPc(
            rows: List<ImportedStudentRow>,
            autoGenerateRfid: Boolean
        ): Pair<Boolean, String> {
            if (!hasAdminPermission()) return false to "Khusus Akun Admin / Server Utama."
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            if (rows.isEmpty()) return false to "Tidak ada baris siswa valid untuk diimpor."

            val existingNis = data.students.map { it.nis.trim().lowercase() }.toHashSet()
            val seenNis = HashSet<String>()
            val uniqueNewRows = mutableListOf<ImportedStudentRow>()
            var skippedDup = 0

            for (row in rows) {
                val nisKey = row.nis.trim().lowercase()
                val cleanName = row.fullName.trim()
                if (nisKey.isEmpty() || cleanName.isEmpty()) continue
                if (!seenNis.add(nisKey) || existingNis.contains(nisKey)) {
                    skippedDup++
                    continue
                }
                uniqueNewRows.add(
                    row.copy(
                        nis = row.nis.trim(),
                        fullName = cleanName,
                        className = row.className.trim().ifEmpty { "Umum" },
                        qrCode = row.qrCode.trim().ifEmpty { "ABSENKU:${row.nis.trim()}" }
                    )
                )
            }

            if (uniqueNewRows.isEmpty()) {
                return false to if (skippedDup > 0) {
                    "Semua ($skippedDup) NIS sudah terdaftar di sekolah."
                } else {
                    "Tidak ada siswa baru yang valid untuk diimpor."
                }
            }

            val finalRows = if (autoGenerateRfid) {
                RfidUidGenerator.fillMissingUidsInImportRows(
                    rows = uniqueNewRows,
                    existingUids = data.students.map { it.rfidUid }
                )
            } else {
                uniqueNewRows
            }

            return repository.saveStudentsBatch(workspaceOwnerId, finalRows, data.classes).fold(
                onSuccess = { count ->
                    val extra = if (skippedDup > 0) " ($skippedDup NIS duplikat dilewati)" else ""
                    _actionMessage.value = "$count siswa baru diimpor dari Excel Server PC$extra"
                    true to "$count siswa baru berhasil diimpor dari Server PC ke Cloud$extra"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal mengimpor siswa dari Server PC.")
                }
            )
        }

        override suspend fun onSyncCloudRecapFromPc(dateKey: String): Pair<Boolean, String> {
            val data = (dashboardState.value as? UiState.Success)?.data
                ?: return false to "Data sekolah belum siap."
            val targetDate = if (dateKey.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))) {
                dateKey
            } else {
                DateTimeUtils.todayDateKey()
            }
            return syncRecapToCloudInternal(data, targetDate).fold(
                onSuccess = {
                    _actionMessage.value = "Rekap Cloud disinkronkan dari PC"
                    true to "Rekap harian ($targetDate) & bulanan (${targetDate.take(7)}) berhasil disinkronkan ke Cloud Firestore"
                },
                onFailure = { err ->
                    false to (err.localizedMessage ?: "Gagal menyinkronkan rekap ke Cloud.")
                }
            )
        }

        override suspend fun onBulkClassStatusFromPc(
            classId: String,
            className: String,
            dateKey: String,
            status: AttendanceStatus,
            session: AttendanceSession,
            notes: String
        ): Pair<Boolean, String> = executeClassBulkStatus(
            classIdOrAll = classId.ifBlank { className },
            dateKey = dateKey,
            status = status,
            session = session,
            notes = notes
        )

        override suspend fun onFormatStudentsFromPc(
            clearAttendance: Boolean,
            clearClasses: Boolean
        ): Pair<Boolean, String> = executeFormatStudents(
            clearAttendanceToo = clearAttendance,
            clearClassesToo = clearClasses
        )
    }

    init {
        lanServerManager.setControlBridge(pcControlBridge)
        // Permanent Multi-PC Cloud Configuration Rehydration:
        // Keeps all scanned/configured PC Servers saved permanently across devices/reinstalls
        // until explicitly disconnected via disconnectPcServer(serverId).
        viewModelScope.launch {
            isAdmin
                .flatMapLatest { admin ->
                    if (admin) {
                        repository.observePcServerConfigs(workspaceOwnerId)
                            .catch { error ->
                                if (error is CancellationException) throw error
                                Log.w(TAG, "Error observing Cloud PC configs", error)
                                emit(emptyList())
                            }
                    } else {
                        flowOf(emptyList())
                    }
                }
                .distinctUntilChanged()
                .collect { cloudConfigs ->
                    if (cloudConfigs.isEmpty()) return@collect
                    val local = serverPrefsRepo.preferencesFlow.first()
                    val recentlyModifiedLocally = (System.currentTimeMillis() - lastLocalPcConnectAtMs) <= 4000L

                    val cloudDisabledIds = cloudConfigs
                        .filter { !it.enabled || it.endpointUrl.isBlank() }
                        .map { it.id }
                        .toSet()

                    val mergedMap = linkedMapOf<String, PcServerEndpoint>()
                    // Start from local list (excluding IDs explicitly disabled in cloud unless freshly added locally)
                    local.pcServers.forEach { item ->
                        if (recentlyModifiedLocally || item.id !in cloudDisabledIds) {
                            mergedMap[item.id] = item
                        }
                    }
                    // Apply enabled cloud entries (skipping IDs user manually disconnected on this device)
                    cloudConfigs
                        .filter { it.enabled && it.endpointUrl.isNotBlank() }
                        .forEach { cfg ->
                            if (cfg.id !in local.disconnectedPcIds) {
                                val existingLocal = mergedMap[cfg.id]
                                mergedMap[cfg.id] = PcServerEndpoint(
                                    id = cfg.id,
                                    endpointUrl = cfg.endpointUrl,
                                    apiKey = cfg.apiKey,
                                    serverName = cfg.serverName,
                                    connectedAt = cfg.connectedAt.ifBlank { existingLocal?.connectedAt.orEmpty() },
                                    enabled = true
                                )
                            }
                        }

                    val mergedList = mergedMap.values.toList()
                    if (mergedList != local.pcServers) {
                        serverPrefsRepo.setPcServerList(
                            servers = mergedList,
                            manuallyDisconnected = mergedList.isEmpty() && local.pcManuallyDisconnected,
                            disconnectedIds = local.disconnectedPcIds - mergedList.map { it.id }.toSet()
                        )
                    }
                }
        }

        viewModelScope.launch {
            combine(isAdmin, serverPrefsRepo.preferencesFlow) { admin, prefs ->
                admin to prefs
            }.collect { (admin, prefs) ->
                lanServerManager.setPcApiKey(prefs.pcApiKey)
                val currentSnap = (dashboardState.value as? UiState.Success)?.data
                if (admin) {
                    lanServerManager.setPreConfig(buildPcPreConfig(currentSnap, prefs))
                }
                if (admin && prefs.lanServerEnabled) {
                    currentSnap?.let { snap ->
                        lanServerManager.updateSnapshot(
                            settings = snap.settings,
                            classes = snap.classes,
                            students = snap.students,
                            attendance = snap.attendance,
                            holidays = snap.holidays,
                            dailyRecaps = snap.dailyRecaps,
                            monthlyRecaps = snap.monthlyRecaps
                        )
                    }
                    lanServerManager.start(viewModelScope, prefs.lanServerPort)
                } else {
                    lanServerManager.stop()
                }

                pcSyncLoopJob?.cancel()
                val activeTargets = prefs.activePcServers
                if (admin && activeTargets.isNotEmpty()) {
                    pcSyncLoopJob = viewModelScope.launch {
                        while (isActive) {
                            syncMultiplePcTargetsInternal(
                                targets = serverPrefsRepo.preferencesFlow.first().activePcServers,
                                manualTrigger = false
                            )
                            delay(10_000L)
                        }
                    }
                }
            }
        }

        if (isServerOwner) {

            // Ensure Server Directory entry is published & kept up to date for Server Owner
            viewModelScope.launch {
                dashboardState
                    .filterIsInstance<UiState.Success<SchoolDashboardData>>()
                    .map { it.data.settings.schoolName }
                    .collect { name ->
                        if (name.isNotBlank() && name != directorySyncedForSchool) {
                            repository.ensureServerDirectory(workspaceOwnerId, name)
                                .onSuccess { directorySyncedForSchool = name }
                        }
                    }
            }

            // Unified Multi-Phone Cloud Recap Auto-Merger:
            // Whenever ANY phone (Guru A, Guru B, Admin) adds attendance, Server Owner merges
            // the unified live totals into daily_recaps & monthly_recaps automatically.
            viewModelScope.launch {
                dashboardState
                    .filterIsInstance<UiState.Success<SchoolDashboardData>>()
                    .map { it.data }
                    .debounce(1500L)
                    .collect { mergedData ->
                        if (mergedData.students.isNotEmpty() && mergedData.attendance.isNotEmpty()) {
                            syncRecapToCloudInternal(mergedData, DateTimeUtils.todayDateKey())
                        }
                    }
            }
        }

        // Process Face ID photos uploaded from PC Web Cloud PWA (facePhotoBase64 set, faceTemplate empty)
        viewModelScope.launch {
            combine(
                dashboardState.filterIsInstance<UiState.Success<SchoolDashboardData>>(),
                isAdmin
            ) { state, adminFlag -> state.data.students to (isServerOwner || adminFlag) }
                .collect { (students, canProcess) ->
                    if (!canProcess) return@collect
                    val pending = students.filter { stu ->
                        stu.active &&
                            stu.facePhotoBase64.isNotBlank() &&
                            stu.faceTemplate.isBlank() &&
                            stu.faceEnrolledAt != "NO_FACE_DETECTED"
                    }
                    for (stu in pending) {
                        val key = "${stu.id}:${stu.facePhotoBase64.hashCode()}:${stu.faceEnrolledAt}"
                        if (!processedPendingFaceKeys.add(key)) continue
                        val extracted = extractFaceFromBase64Photo(stu.facePhotoBase64)
                        if (extracted != null) {
                            val enrolledAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
                            repository.updateStudentFace(
                                userId = workspaceOwnerId,
                                studentId = stu.id,
                                faceTemplate = extracted.first,
                                facePhotoBase64 = extracted.second,
                                faceEnrolledAt = enrolledAt
                            )
                        } else {
                            repository.updateStudentFace(
                                userId = workspaceOwnerId,
                                studentId = stu.id,
                                faceTemplate = "",
                                facePhotoBase64 = stu.facePhotoBase64,
                                faceEnrolledAt = "NO_FACE_DETECTED"
                            )
                        }
                    }
                }
        }

        // Flush any USB QR/RFID scan captured while initial school data was still loading
        viewModelScope.launch {
            dashboardState
                .filterIsInstance<UiState.Success<SchoolDashboardData>>()
                .collect {
                    val pending = pendingUsbScan ?: return@collect
                    pendingUsbScan = null
                    processUsbScanInternal(
                        clean = pending.first,
                        looksLikeQr = pending.second,
                        session = pending.third
                    )
                }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun clearScanFeedback() {
        _scanFeedback.value = ScanFeedback.Idle
    }

    fun clearLastScannedRfidUid() {
        _lastScannedRfidUid.value = null
    }

    fun setActiveScanSession(session: AttendanceSession) {
        _activeScanSession.value = session
    }

    fun setRfidCaptureOnlyMode(enabled: Boolean) {
        rfidCaptureOnlyMode = enabled
        if (enabled) {
            _lastScannedRfidUid.value = null
        }
    }

    fun updateUsbReaderStatus(status: UsbReaderStatus) {
        _usbReaderStatus.value = status
        lanServerManager.updateHostUsbStatus(status)
    }

    fun updateLiveFaceStatus(status: FaceLiveStatus) {
        _liveFaceStatus.value = status
    }

    fun setSelectedCameraId(cameraId: String?) {
        _selectedCameraId.value = cameraId
    }

    fun setLiveStreamToPcEnabled(enabled: Boolean) {
        _liveStreamToPcEnabled.value = enabled
    }

    private suspend fun extractFaceFromBase64Photo(rawBase64: String): Pair<String, String>? =
        withContext(Dispatchers.Default) {
            val cleanB64 = rawBase64
                .substringAfter("base64,", rawBase64)
                .replace("\n", "")
                .replace("\r", "")
                .trim()
            if (cleanB64.isEmpty()) return@withContext null
            val bytes = try {
                Base64.decode(cleanB64, Base64.DEFAULT)
            } catch (_: Exception) {
                return@withContext null
            }
            if (bytes.isEmpty()) return@withContext null
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            try {
                val res = FaceRecognitionHelper.extractFaceFromBitmap(bmp, tryRotationsIfNeeded = true)
                if (res.faceDetected && res.template.isNotBlank()) {
                    val thumb = res.thumbnailBase64.ifBlank { cleanB64.take(20000) }
                    res.template to thumb
                } else {
                    null
                }
            } finally {
                bmp.recycle()
            }
        }

    fun publishLiveCameraFrame(jpegBytes: ByteArray) {
        if (jpegBytes.isEmpty()) return
        val liveFace = _liveFaceStatus.value
        val statusText = liveFace.statusText.ifBlank { "Kamera aktif" }
        val confPct = (liveFace.confidence * 100f).toInt().coerceIn(0, 100)
        val streamBox = liveFace.streamBoundingBox ?: liveFace.boundingBox
        val boxL = streamBox?.left ?: -1f
        val boxT = streamBox?.top ?: -1f
        val boxR = streamBox?.right ?: -1f
        val boxB = streamBox?.bottom ?: -1f

        lanServerManager.updateLiveCameraFrame(
            jpegBytes = jpegBytes,
            faceDetected = liveFace.faceDetected,
            statusText = statusText,
            confidence = confPct,
            boxLeft = boxL,
            boxTop = boxT,
            boxRight = boxR,
            boxBottom = boxB
        )
        if (_liveStreamToPcEnabled.value && hasAdminPermission()) {
            val targets = serverPreferences.value.activePcServers
            val now = System.currentTimeMillis()
            val verdict = lastVerdictInfo
            if (targets.isNotEmpty() && now - lastCameraPushMs >= 700L) {
                lastCameraPushMs = now
                viewModelScope.launch {
                    targets.forEach { ep ->
                        pcWebhookClient.pushCameraFrame(
                            serverUrl = ep.endpointUrl,
                            apiKey = ep.apiKey,
                            jpegBytes = jpegBytes,
                            faceDetected = liveFace.faceDetected,
                            faceStatusText = statusText,
                            faceConfidence = confPct,
                            boxLeft = boxL,
                            boxTop = boxT,
                            boxRight = boxR,
                            boxBottom = boxB,
                            lastMatchName = verdict.studentName,
                            lastMatchScore = verdict.scorePercent,
                            lastMatchPassed = verdict.passed,
                            lastMatchMessage = verdict.message,
                            lastMatchAtMs = verdict.timestampMs
                        )
                    }
                }
            }
        }
    }

    private data class FaceCheckResult(
        val passed: Boolean,
        val scorePercent: Int,
        val reason: String
    )

    private fun recordFaceVerdict(studentName: String, score: Int, passed: Boolean, message: String) {
        val now = System.currentTimeMillis()
        lastVerdictInfo = LocalLanServerManager.FaceVerdictInfo(
            studentName = studentName,
            scorePercent = score,
            passed = passed,
            message = message,
            timestampMs = now
        )
        lanServerManager.updateFaceVerdict(studentName, score, passed, message)
    }

    private fun verifyLiveFaceForStudent(
        student: Student,
        settings: SchoolSettings,
        method: ScanMethod
    ): FaceCheckResult {
        if (!settings.faceIdEnabled || method == ScanMethod.MANUAL) {
            return FaceCheckResult(passed = true, scorePercent = 100, reason = "")
        }
        if (!student.hasEnrolledFace()) {
            val reason = "Siswa ${student.fullName} belum memiliki foto wajah Face ID. Daftarkan wajah di menu Data Siswa."
            recordFaceVerdict(student.fullName, 0, false, "Foto Face ID belum terdaftar")
            return FaceCheckResult(passed = false, scorePercent = 0, reason = reason)
        }
        val live = _liveFaceStatus.value
        val ageMs = System.currentTimeMillis() - live.updatedAtMs
        if (!live.faceDetected || live.template.isBlank() || ageMs > 4500L) {
            val reason = "Wajah tidak terdeteksi di kamera! Arahkan wajah siswa ke kamera saat mengetap kartu."
            recordFaceVerdict(student.fullName, 0, false, "Wajah tidak terlihat di kamera")
            return FaceCheckResult(passed = false, scorePercent = 0, reason = reason)
        }
        val score = FaceRecognitionHelper.compareLiveWithEnrolled(student.faceTemplate, live.template)
        return if (score < settings.faceMatchThreshold) {
            val reason = "Wajah tidak sesuai dengan pemilik kartu ${student.fullName} (kecocokan $score%, minimal ${settings.faceMatchThreshold}%)."
            recordFaceVerdict(student.fullName, score, false, "Wajah tidak sesuai (min ${settings.faceMatchThreshold}%)")
            FaceCheckResult(passed = false, scorePercent = score, reason = reason)
        } else {
            recordFaceVerdict(student.fullName, score, true, "Wajah cocok")
            FaceCheckResult(passed = true, scorePercent = score, reason = "Face ID cocok ($score%)")
        }
    }

    fun onNfcTagDetected(uidHex: String) {
        val normalized = RfidUidGenerator.normalizeUid(uidHex)
        if (normalized.isEmpty()) return
        _lastScannedRfidUid.value = normalized
        if (!rfidCaptureOnlyMode) {
            processScan(normalized, ScanMethod.RFID, session = _activeScanSession.value)
        }
    }

    fun onUsbScanDetected(rawCode: String, isQrPayload: Boolean) {
        val trimmed = UsbRfidParser.stripAimSymbologyPrefix(rawCode.trim())
        if (trimmed.isEmpty()) return
        val looksLikeQr = isQrPayload || UsbRfidParser.isLikelyQrPayload(trimmed)
        val clean = if (looksLikeQr) UsbRfidParser.normalizeQrPayload(trimmed) else trimmed
        if (!looksLikeQr) {
            val normalized = RfidUidGenerator.normalizeUid(clean)
            if (normalized.isEmpty()) return
            _lastScannedRfidUid.value = normalized
            if (rfidCaptureOnlyMode) return
        } else if (rfidCaptureOnlyMode) {
            return
        }
        val currentState = dashboardState.value
        if (currentState !is UiState.Success) {
            pendingUsbScan = Triple(clean, looksLikeQr, _activeScanSession.value)
            _actionMessage.value = "Memuat data siswa, scan ($clean) akan langsung dicatat..."
            return
        }
        processUsbScanInternal(clean, looksLikeQr, _activeScanSession.value)
    }

    private fun processUsbScanInternal(
        clean: String,
        looksLikeQr: Boolean,
        session: AttendanceSession
    ) {
        val students = (dashboardState.value as? UiState.Success)?.data?.students.orEmpty()
        val matched = findMatchingStudent(students, clean)
        val normalizedRfid = clean.uppercase().replace(":", "").replace(" ", "")
        val resolvedMethod = when {
            looksLikeQr -> ScanMethod.QR
            matched != null &&
                !RfidUidGenerator.normalizeUid(matched.rfidUid).equals(normalizedRfid, ignoreCase = true) &&
                (matched.qrCode.trim().equals(clean, ignoreCase = true) ||
                    matched.nis.trim().equals(clean, ignoreCase = true) ||
                    "ABSENKU:${matched.nis.trim()}".equals(clean, ignoreCase = true)) -> ScanMethod.QR
            else -> ScanMethod.RFID
        }
        processScan(clean, resolvedMethod, session = session)
    }

    private fun findMatchingStudent(students: List<Student>, rawCode: String): Student? {
        return UsbRfidParser.matchStudentByScanCode(students, rawCode)
    }

    fun processScan(
        rawCode: String,
        method: ScanMethod,
        allowOnHoliday: Boolean = false,
        session: AttendanceSession = _activeScanSession.value
    ) {
        val trimmed = rawCode.trim()
        val code = if (method == ScanMethod.QR || trimmed.startsWith("ABSENKU;", ignoreCase = true)) {
            UsbRfidParser.normalizeQrPayload(trimmed)
        } else {
            trimmed
        }
        if (code.isEmpty()) return

        // Debounce duplicate rapid scans (1.1 seconds)
        val now = System.currentTimeMillis()
        val scanKey = "${session.name}:${method.name}:$code:$allowOnHoliday"
        if (scanKey == lastScanKey && (now - lastScanMillis) < 1100L) return
        lastScanKey = scanKey
        lastScanMillis = now

        // Auto-detect PC Server Pairing QR scanned directly from main Scan tab
        val looksLikePcQr = method == ScanMethod.QR && (
            code.startsWith("ABSENKU_PC|", ignoreCase = true) ||
                (code.startsWith("{") && code.contains("\"url\"", ignoreCase = true)) ||
                ((code.startsWith("http://", ignoreCase = true) || code.startsWith("https://", ignoreCase = true)) &&
                    (code.contains("/api/attendance", ignoreCase = true) || code.contains("key=", ignoreCase = true)))
            )
        if (looksLikePcQr) {
            val (ok, msg) = connectPcServerFromQr(code)
            _scanFeedback.value = ScanFeedback.PairingNotice(
                title = if (ok) "Server PC Terhubung Permanen" else "QR Server PC Gagal",
                message = msg,
                success = ok
            )
            _actionMessage.value = msg
            return
        }

        // Auto-detect School Multi-HP Server QR scanned directly from main Scan tab
        if (method == ScanMethod.QR &&
            (code.startsWith("ABSENKU_SERVER:", ignoreCase = true) ||
                Regex("^SRV-[A-Za-z0-9]{6}$").matches(code))
        ) {
            val cleanServerCode = code
                .removePrefix("ABSENKU_SERVER:")
                .removePrefix("absenku_server:")
                .trim()
                .uppercase()
            joinServerByCode(cleanServerCode)
            _scanFeedback.value = ScanFeedback.PairingNotice(
                title = "Menyambungkan ke Server Sekolah",
                message = "Kode server $cleanServerCode sedang dihubungkan...",
                success = true
            )
            _actionMessage.value = "Menyambungkan ke server $cleanServerCode..."
            return
        }

        val data = (dashboardState.value as? UiState.Success)?.data
        if (data == null) {
            val errMsg = "Data sekolah belum siap. Tunggu sebentar."
            _scanFeedback.value = ScanFeedback.Error(errMsg)
            _actionMessage.value = errMsg
            return
        }

        val student = findMatchingStudent(data.students, code)
        if (student == null) {
            _scanFeedback.value = ScanFeedback.NotFound(code, method)
            _actionMessage.value = "Kartu / QR tidak terdaftar ($code)"
            return
        }

        val today = DateTimeUtils.todayDateKey()
        val holidayTitle = DateTimeUtils.findHolidayForDate(today, data.holidays, data.settings)
        if (holidayTitle != null && !allowOnHoliday) {
            _scanFeedback.value = ScanFeedback.HolidayNotice(
                holidayTitle = holidayTitle,
                student = student,
                rawCode = code,
                method = method
            )
            _actionMessage.value = "Hari Libur ($holidayTitle): ${student.fullName}"
            return
        }

        val faceCheck = verifyLiveFaceForStudent(student, data.settings, method)
        if (!faceCheck.passed) {
            _scanFeedback.value = ScanFeedback.FaceMismatch(
                student = student,
                scorePercent = faceCheck.scorePercent,
                thresholdPercent = data.settings.faceMatchThreshold,
                reason = faceCheck.reason,
                method = method
            )
            _actionMessage.value = "Wajah tidak cocok (${student.fullName}): ${faceCheck.reason}"
            return
        }
        val faceMatchScore = if (data.settings.faceIdEnabled && method != ScanMethod.MANUAL) {
            faceCheck.scorePercent
        } else {
            null
        }

        val existing = data.attendance.firstOrNull {
            it.dateKey == today && it.studentId == student.id
        }
        val (hour, minute) = DateTimeUtils.currentHourMinute()
        val checkInTime = DateTimeUtils.currentTimeString()

        val attribution = if (!isServerOwner && signedInEmail.isNotBlank()) {
            "HP ${signedInEmail.substringBefore('@')}"
        } else {
            ""
        }

        if (session == AttendanceSession.AFTER_BREAK) {
            if (existing != null && existing.hasAfterBreakCheckIn()) {
                val brStatus = existing.afterBreakStatusEnum()?.label ?: "Hadir"
                val brTime = existing.afterBreakCheckInTime.ifBlank { "-" }
                _scanFeedback.value = ScanFeedback.AlreadyCheckedIn(
                    student = student,
                    existingRecord = existing,
                    session = AttendanceSession.AFTER_BREAK
                )
                _actionMessage.value = "Sudah Absen Istirahat: ${student.fullName} ($brStatus pukul $brTime)"
                return
            }
            val (status, lateMinutes) = DateTimeUtils.computeBreakLateStatus(hour, minute, data.settings)
            val breakNotes = when {
                holidayTitle != null && attribution.isNotBlank() -> "Istirahat saat $holidayTitle ($attribution)"
                holidayTitle != null -> "Istirahat saat $holidayTitle"
                else -> attribution
            }
            viewModelScope.launch {
                val result = repository.recordAfterBreakAttendanceIfAbsent(
                    workspaceUserId = workspaceOwnerId,
                    student = student,
                    dateKey = today,
                    status = status,
                    scanMethod = method,
                    checkInTime = checkInTime,
                    lateMinutes = lateMinutes,
                    notes = breakNotes
                )
                result.onSuccess { existingOnCloud ->
                    if (existingOnCloud != null) {
                        val brStatus = existingOnCloud.afterBreakStatusEnum()?.label ?: "Hadir"
                        val brTime = existingOnCloud.afterBreakCheckInTime.ifBlank { "-" }
                        _scanFeedback.value = ScanFeedback.AlreadyCheckedIn(
                            student = student,
                            existingRecord = existingOnCloud,
                            session = AttendanceSession.AFTER_BREAK
                        )
                        _actionMessage.value = "Sudah Absen Istirahat: ${student.fullName} ($brStatus pukul $brTime)"
                    } else {
                        _scanFeedback.value = ScanFeedback.Success(
                            student = student,
                            status = status,
                            method = method,
                            checkInTime = checkInTime,
                            lateMinutes = lateMinutes,
                            session = AttendanceSession.AFTER_BREAK,
                            faceMatchScore = faceMatchScore
                        )
                        val detailLabel = if (lateMinutes > 0) "${status.label} +$lateMinutes mnt" else status.label
                        _actionMessage.value = "Istirahat: ${student.fullName} • $detailLabel ($checkInTime)"
                        val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                        val baseExisting = latestData.attendance.firstOrNull {
                            it.dateKey == today && it.studentId == student.id
                        }
                        val mergedRecord = if (baseExisting != null) {
                            baseExisting.copy(
                                afterBreakCheckInTime = checkInTime,
                                afterBreakStatus = status.name,
                                afterBreakLateMinutes = lateMinutes,
                                afterBreakScanMethod = method.name
                            )
                        } else {
                            AttendanceRecord(
                                studentId = student.id,
                                studentName = student.fullName,
                                nis = student.nis,
                                classId = student.classId,
                                className = student.className,
                                dateKey = today,
                                status = AttendanceStatus.HADIR.name,
                                scanMethod = method.name,
                                checkInTime = checkInTime,
                                lateMinutes = 0,
                                notes = breakNotes.ifBlank { "Absen setelah istirahat" },
                                afterBreakCheckInTime = checkInTime,
                                afterBreakStatus = status.name,
                                afterBreakLateMinutes = lateMinutes,
                                afterBreakScanMethod = method.name
                            )
                        }
                        val updatedData = latestData.copy(
                            attendance = latestData.attendance.filterNot {
                                it.dateKey == today && it.studentId == student.id
                            } + mergedRecord
                        )
                        syncRecapToCloudInternal(updatedData, today)
                        if (hasAdminPermission()) {
                            pushToPcServerIfEnabled(latestData.settings.schoolName, mergedRecord)
                        }
                    }
                }.onFailure { err ->
                    val errMsg = err.localizedMessage ?: "Gagal menyimpan absen istirahat."
                    _scanFeedback.value = ScanFeedback.Error(errMsg)
                    _actionMessage.value = errMsg
                }
            }
            return
        }

        if (existing != null && existing.statusEnum() != AttendanceStatus.ALFA) {
            val stLabel = existing.statusEnum().label
            val timeText = existing.checkInTime.ifBlank { "-" }
            _scanFeedback.value = ScanFeedback.AlreadyCheckedIn(student, existing, AttendanceSession.MORNING)
            _actionMessage.value = "Sudah Absen: ${student.fullName} • $stLabel pukul $timeText"
            return
        }

        val (status, lateMinutes) = DateTimeUtils.computeLateStatus(hour, minute, data.settings)
        val notes = when {
            holidayTitle != null && attribution.isNotBlank() -> "Masuk saat $holidayTitle ($attribution)"
            holidayTitle != null -> "Masuk saat $holidayTitle"
            else -> attribution
        }

        val newRecord = AttendanceRecord(
            studentId = student.id,
            studentName = student.fullName,
            nis = student.nis,
            classId = student.classId,
            className = student.className,
            dateKey = today,
            status = status.name,
            scanMethod = method.name,
            checkInTime = checkInTime,
            lateMinutes = lateMinutes,
            notes = notes
        )

        viewModelScope.launch {
            val result = repository.recordScanAttendanceIfAbsent(workspaceOwnerId, newRecord)
            result.onSuccess { existingOnCloud ->
                if (existingOnCloud != null && existingOnCloud.statusEnum() != AttendanceStatus.ALFA) {
                    val stLabel = existingOnCloud.statusEnum().label
                    val timeText = existingOnCloud.checkInTime.ifBlank { "-" }
                    _scanFeedback.value = ScanFeedback.AlreadyCheckedIn(student, existingOnCloud, AttendanceSession.MORNING)
                    _actionMessage.value = "Sudah Absen: ${student.fullName} • $stLabel pukul $timeText"
                } else {
                    _scanFeedback.value = ScanFeedback.Success(
                        student = student,
                        status = status,
                        method = method,
                        checkInTime = checkInTime,
                        lateMinutes = lateMinutes,
                        session = AttendanceSession.MORNING,
                        faceMatchScore = faceMatchScore
                    )
                    val detailLabel = if (lateMinutes > 0) "${status.label} +$lateMinutes mnt" else status.label
                    _actionMessage.value = "${student.fullName} • $detailLabel (Jam $checkInTime)"
                    val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                    val updatedData = latestData.copy(
                        attendance = latestData.attendance.filterNot {
                            it.dateKey == today && it.studentId == student.id
                        } + newRecord
                    )
                    syncRecapToCloudInternal(updatedData, today)
                    if (hasAdminPermission()) {
                        pushToPcServerIfEnabled(latestData.settings.schoolName, newRecord)
                    }
                }
            }.onFailure { err ->
                val errMsg = err.localizedMessage ?: "Gagal menyimpan absensi."
                _scanFeedback.value = ScanFeedback.Error(errMsg)
                _actionMessage.value = errMsg
            }
        }
    }

    fun recordManualStatus(
        student: Student,
        dateKey: String,
        status: AttendanceStatus,
        notes: String = "",
        customLateMinutes: Int? = null,
        session: AttendanceSession = AttendanceSession.MORNING
    ) {
        val data = (dashboardState.value as? UiState.Success)?.data ?: return
        val isCheckIn = status == AttendanceStatus.HADIR || status == AttendanceStatus.TERLAMBAT
        val checkInTime = if (isCheckIn) DateTimeUtils.currentTimeString() else ""
        val lateMins = when {
            status == AttendanceStatus.TERLAMBAT -> customLateMinutes ?: 10
            else -> 0
        }
        val finalNotes = if (notes.isBlank() && !isServerOwner && signedInEmail.isNotBlank()) {
            "Oleh ${signedInEmail.substringBefore('@')}"
        } else {
            notes
        }

        if (session == AttendanceSession.AFTER_BREAK && isCheckIn) {
            viewModelScope.launch {
                repository.recordAfterBreakAttendanceIfAbsent(
                    workspaceUserId = workspaceOwnerId,
                    student = student,
                    dateKey = dateKey,
                    status = status,
                    scanMethod = ScanMethod.MANUAL,
                    checkInTime = checkInTime,
                    lateMinutes = lateMins,
                    notes = finalNotes,
                    forceOverwrite = true
                ).onSuccess {
                    _actionMessage.value = "Absen setelah istirahat ${student.fullName} disimpan: ${status.label}"
                    val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                    val base = latestData.attendance.firstOrNull { it.dateKey == dateKey && it.studentId == student.id }
                    val merged = (base ?: AttendanceRecord(
                        studentId = student.id,
                        studentName = student.fullName,
                        nis = student.nis,
                        classId = student.classId,
                        className = student.className,
                        dateKey = dateKey,
                        status = AttendanceStatus.HADIR.name,
                        scanMethod = ScanMethod.MANUAL.name,
                        checkInTime = checkInTime,
                        lateMinutes = 0,
                        notes = finalNotes.ifBlank { "Absen setelah istirahat" }
                    )).copy(
                        afterBreakCheckInTime = checkInTime,
                        afterBreakStatus = status.name,
                        afterBreakLateMinutes = lateMins,
                        afterBreakScanMethod = ScanMethod.MANUAL.name
                    )
                    val updatedData = latestData.copy(
                        attendance = latestData.attendance.filterNot {
                            it.dateKey == dateKey && it.studentId == student.id
                        } + merged
                    )
                    syncRecapToCloudInternal(updatedData, dateKey)
                    if (hasAdminPermission()) {
                        pushToPcServerIfEnabled(latestData.settings.schoolName, merged)
                    }
                }.onFailure { err ->
                    _actionMessage.value = "Gagal menyimpan absen istirahat: ${err.localizedMessage}"
                }
            }
            return
        }

        val existingRec = data.attendance.firstOrNull { it.dateKey == dateKey && it.studentId == student.id }
        val record = AttendanceRecord(
            studentId = student.id,
            studentName = student.fullName,
            nis = student.nis,
            classId = student.classId,
            className = student.className,
            dateKey = dateKey,
            status = status.name,
            scanMethod = ScanMethod.MANUAL.name,
            checkInTime = checkInTime,
            lateMinutes = lateMins,
            notes = finalNotes,
            afterBreakCheckInTime = existingRec?.afterBreakCheckInTime ?: "",
            afterBreakStatus = existingRec?.afterBreakStatus ?: "",
            afterBreakLateMinutes = existingRec?.afterBreakLateMinutes ?: 0,
            afterBreakScanMethod = existingRec?.afterBreakScanMethod ?: ""
        )
        viewModelScope.launch {
            repository.recordAttendance(workspaceOwnerId, record)
                .onSuccess {
                    _actionMessage.value = "Status ${student.fullName} disimpan: ${status.label}"
                    val latestData = (dashboardState.value as? UiState.Success)?.data ?: data
                    val updatedData = latestData.copy(
                        attendance = latestData.attendance.filterNot {
                            it.dateKey == dateKey && it.studentId == student.id
                        } + record
                    )
                    syncRecapToCloudInternal(updatedData, dateKey)
                    if (hasAdminPermission()) {
                        pushToPcServerIfEnabled(latestData.settings.schoolName, record)
                    }
                }
                .onFailure { err ->
                    _actionMessage.value = "Gagal menyimpan status: ${err.localizedMessage}"
                }
        }
    }

    fun addAuthorizedTeacher(email: String, name: String, role: String = "GURU") {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hanya Akun Admin / Server Utama yang bisa menambah akun."
            return
        }
        val schoolName = (dashboardState.value as? UiState.Success)?.data?.settings?.schoolName
            ?: "AbsenKu Sekolah"
        val cleanRole = if (role.equals("ADMIN", ignoreCase = true)) "ADMIN" else "GURU"
        viewModelScope.launch {
            repository.addAuthorizedTeacher(
                ownerUserId = workspaceOwnerId,
                ownerEmail = signedInEmail,
                schoolName = schoolName,
                teacherEmail = email,
                teacherName = name,
                role = cleanRole
            ).onSuccess { code ->
                val roleLabel = if (cleanRole == "ADMIN") "Admin" else "Guru"
                _actionMessage.value = "Akun $roleLabel ($email) diberi akses! Kode Server: $code"
            }.onFailure { err ->
                _actionMessage.value = "Gagal menambah akses akun: ${err.localizedMessage}"
            }
        }
    }

    fun toggleAuthorizedRole(member: AuthorizedTeacher) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hanya Akun Admin / Server Utama yang bisa mengubah peran akun."
            return
        }
        val nextRole = if (member.role.equals("ADMIN", ignoreCase = true)) "GURU" else "ADMIN"
        val schoolName = (dashboardState.value as? UiState.Success)?.data?.settings?.schoolName
            ?: "AbsenKu Sekolah"
        viewModelScope.launch {
            repository.addAuthorizedTeacher(
                ownerUserId = workspaceOwnerId,
                ownerEmail = signedInEmail,
                schoolName = schoolName,
                teacherEmail = member.teacherEmail,
                teacherName = member.teacherName,
                role = nextRole
            ).onSuccess {
                val roleLabel = if (nextRole == "ADMIN") "Admin (Akses Penuh)" else "Guru (Scan & Rekap)"
                _actionMessage.value = "Peran ${member.teacherEmail} diubah menjadi $roleLabel"
            }.onFailure { err ->
                _actionMessage.value = "Gagal mengubah peran: ${err.localizedMessage}"
            }
        }
    }

    fun removeAuthorizedTeacher(teacherEmail: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hanya Akun Admin / Server Utama yang bisa mencabut akses."
            return
        }
        viewModelScope.launch {
            repository.removeAuthorizedTeacher(workspaceOwnerId, teacherEmail)
                .onSuccess {
                    _actionMessage.value = "Akses $teacherEmail dicabut"
                }
                .onFailure { err ->
                    _actionMessage.value = "Gagal mencabut akses: ${err.localizedMessage}"
                }
        }
    }

    fun joinServerByCode(rawCode: String) {
        viewModelScope.launch {
            repository.joinServerByCode(rawCode, signedInEmail)
                .onSuccess { entry ->
                    serverPrefsRepo.setJoinedServer(
                        ownerUid = entry.ownerUid,
                        ownerEmail = "",
                        schoolName = entry.schoolName,
                        serverCode = entry.serverCode
                    )
                    _actionMessage.value = "Terhubung ke Server ${entry.schoolName} (${entry.serverCode})"
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Gagal terhubung ke kode server."
                }
        }
    }

    fun disconnectFromJoinedServer() {
        viewModelScope.launch {
            serverPrefsRepo.clearJoinedServer()
            _actionMessage.value = "Keluar dari Server Sekolah; kembali ke ruang akun pribadi."
        }
    }

    fun syncRecapToCloud(dateKey: String = DateTimeUtils.todayDateKey(), manualTrigger: Boolean = true) {
        val data = (dashboardState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            syncRecapToCloudInternal(data, dateKey)
                .onSuccess {
                    if (manualTrigger) {
                        _actionMessage.value = "Rekap gabungan multi-HP ($dateKey) tersimpan di Cloud"
                    }
                }
                .onFailure { err ->
                    if (manualTrigger) {
                        _actionMessage.value = "Gagal sinkron rekap ke Cloud: ${err.localizedMessage}"
                    }
                }
        }
    }

    private suspend fun syncRecapToCloudInternal(
        data: SchoolDashboardData,
        dateKey: String
    ): Result<Unit> {
        val (dailySummary, monthlySummary) = buildCloudRecaps(data, dateKey)
        val dailyRes = repository.saveDailyRecap(workspaceOwnerId, dailySummary)
        if (dailyRes.isFailure) return dailyRes
        return repository.saveMonthlyRecap(workspaceOwnerId, monthlySummary)
    }

    fun buildCloudRecaps(
        data: SchoolDashboardData,
        dateKey: String
    ): Pair<DailyRecapSummary, MonthlyRecapSummary> {
        val activeStudents = data.students.filter { it.active }
        val dayRecords = data.attendance.filter { it.dateKey == dateKey }.associateBy { it.studentId }
        val holidayTitle = DateTimeUtils.findHolidayForDate(dateKey, data.holidays, data.settings) ?: ""

        var dHadir = 0
        var dTelat = 0
        var dSakit = 0
        var dIzin = 0
        var dAlfa = 0
        var dLateMins = 0

        activeStudents.forEach { stu ->
            val rec = dayRecords[stu.id]
            when (rec?.statusEnum()) {
                AttendanceStatus.HADIR -> dHadir++
                AttendanceStatus.TERLAMBAT -> {
                    dTelat++
                    dLateMins += rec.lateMinutes
                }
                AttendanceStatus.SAKIT -> dSakit++
                AttendanceStatus.IZIN -> dIzin++
                AttendanceStatus.ALFA, null -> if (holidayTitle.isEmpty()) dAlfa++
            }
        }
        val dailyRate = if (activeStudents.isEmpty()) {
            0
        } else {
            (((dHadir + dTelat) * 100f) / activeStudents.size).toInt().coerceIn(0, 100)
        }

        val dailySummary = DailyRecapSummary(
            id = dateKey,
            dateKey = dateKey,
            totalStudents = activeStudents.size,
            hadirCount = dHadir,
            terlambatCount = dTelat,
            sakitCount = dSakit,
            izinCount = dIzin,
            alfaCount = dAlfa,
            totalLateMinutes = dLateMins,
            holidayTitle = holidayTitle.take(100),
            attendanceRate = dailyRate
        )

        val monthKey = dateKey.take(7)
        val parts = monthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: DateTimeUtils.currentYearAndMonth().first
        val monthZero = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val monthDates = DateTimeUtils.monthDateKeys(year, monthZero)
        val today = DateTimeUtils.todayDateKey()
        val effectiveDates = monthDates.filter { dk ->
            dk <= today && DateTimeUtils.findHolidayForDate(dk, data.holidays, data.settings) == null
        }
        val dateSet = monthDates.toSet()
        val periodByStudent = data.attendance.filter { it.dateKey in dateSet }.groupBy { it.studentId }

        var mHadir = 0
        var mTelat = 0
        var mSakit = 0
        var mIzin = 0
        var mAlfa = 0
        var mLateMins = 0

        activeStudents.forEach { stu ->
            val stuRecords = periodByStudent[stu.id].orEmpty().associateBy { it.dateKey }
            effectiveDates.forEach { dk ->
                val rec = stuRecords[dk]
                when (rec?.statusEnum()) {
                    AttendanceStatus.HADIR -> mHadir++
                    AttendanceStatus.TERLAMBAT -> {
                        mTelat++
                        mLateMins += rec.lateMinutes
                    }
                    AttendanceStatus.SAKIT -> mSakit++
                    AttendanceStatus.IZIN -> mIzin++
                    AttendanceStatus.ALFA, null -> mAlfa++
                }
            }
            stuRecords.values.filter { it.dateKey !in effectiveDates }.forEach { extra ->
                when (extra.statusEnum()) {
                    AttendanceStatus.HADIR -> mHadir++
                    AttendanceStatus.TERLAMBAT -> {
                        mTelat++
                        mLateMins += extra.lateMinutes
                    }
                    else -> {}
                }
            }
        }
        val totalSlots = activeStudents.size * effectiveDates.size
        val monthlyRate = if (totalSlots <= 0) {
            0
        } else {
            (((mHadir + mTelat) * 100f) / totalSlots).toInt().coerceIn(0, 100)
        }

        val monthlySummary = MonthlyRecapSummary(
            id = monthKey,
            monthKey = monthKey,
            effectiveDays = effectiveDates.size,
            totalStudents = activeStudents.size,
            hadirCount = mHadir,
            terlambatCount = mTelat,
            sakitCount = mSakit,
            izinCount = mIzin,
            alfaCount = mAlfa,
            totalLateMinutes = mLateMins,
            attendanceRate = monthlyRate
        )

        return dailySummary to monthlySummary
    }

    fun saveSettings(settings: SchoolSettings) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Pengaturan sekolah dikunci untuk Akun Admin / Server Utama."
            return
        }
        val data = (dashboardState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.saveSettings(workspaceOwnerId, settings)
                .onSuccess {
                    _actionMessage.value = "Pengaturan jam masuk berhasil disimpan"
                    if (data != null) {
                        syncRecapToCloudInternal(data.copy(settings = settings), DateTimeUtils.todayDateKey())
                    }
                }
                .onFailure { _actionMessage.value = "Gagal menyimpan pengaturan: ${it.localizedMessage}" }
        }
    }

    fun saveClass(schoolClass: SchoolClass) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Kelola kelas dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            repository.saveClass(workspaceOwnerId, schoolClass)
                .onSuccess { _actionMessage.value = "Data kelas ${schoolClass.name} tersimpan" }
                .onFailure { _actionMessage.value = "Gagal menyimpan kelas: ${it.localizedMessage}" }
        }
    }

    fun deleteClass(classId: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hapus kelas dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            repository.deleteClass(workspaceOwnerId, classId)
                .onSuccess { _actionMessage.value = "Kelas dihapus" }
                .onFailure { _actionMessage.value = "Gagal menghapus kelas: ${it.localizedMessage}" }
        }
    }

    fun saveStudent(student: Student) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Kelola siswa dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            repository.saveStudent(workspaceOwnerId, student)
                .onSuccess { _actionMessage.value = "Data siswa ${student.fullName} tersimpan" }
                .onFailure { _actionMessage.value = "Gagal menyimpan siswa: ${it.localizedMessage}" }
        }
    }

    fun saveStudentWithManualClass(
        student: Student,
        manualClass: SchoolClass?
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Kelola siswa dikunci untuk Akun Admin / Server Utama."
            return
        }
        if (manualClass == null || manualClass.name.isBlank()) {
            saveStudent(student)
            return
        }
        val cleanClassName = manualClass.name.trim().take(40)
        val existingClasses = (dashboardState.value as? UiState.Success)?.data?.classes.orEmpty()
        val matched = existingClasses.firstOrNull {
            it.name.trim().equals(cleanClassName, ignoreCase = true)
        }
        if (matched != null) {
            saveStudent(student.copy(classId = matched.id, className = matched.name))
            return
        }
        val preparedClass = manualClass.copy(
            name = cleanClassName,
            gradeLevel = manualClass.gradeLevel.trim().ifBlank {
                cleanClassName.substringBefore(" ").take(20).ifBlank { "-" }
            },
            homeroomTeacher = manualClass.homeroomTeacher.trim().ifBlank { "Belum Diatur" },
            homeroomWhatsapp = manualClass.homeroomWhatsapp.trim().take(20)
        )
        viewModelScope.launch {
            val clsResult = repository.saveClass(workspaceOwnerId, preparedClass)
            clsResult.onSuccess { newClassId ->
                repository.saveStudent(
                    workspaceOwnerId,
                    student.copy(classId = newClassId, className = preparedClass.name)
                ).onSuccess {
                    _actionMessage.value = "Kelas ${preparedClass.name} & siswa ${student.fullName} tersimpan"
                }.onFailure { err ->
                    _actionMessage.value = "Kelas dibuat, namun gagal menyimpan siswa: ${err.localizedMessage}"
                }
            }.onFailure { err ->
                _actionMessage.value = "Gagal membuat kelas baru: ${err.localizedMessage}"
            }
        }
    }

    fun updateStudentFace(
        student: Student,
        faceTemplate: String,
        facePhotoBase64: String
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Kelola Face ID dikunci untuk Akun Admin / Server Utama."
            return
        }
        val enrolledAt = if (faceTemplate.isNotBlank()) {
            "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
        } else {
            ""
        }
        viewModelScope.launch {
            repository.updateStudentFace(
                userId = workspaceOwnerId,
                studentId = student.id,
                faceTemplate = faceTemplate,
                facePhotoBase64 = facePhotoBase64,
                faceEnrolledAt = enrolledAt
            ).onSuccess {
                _actionMessage.value = if (faceTemplate.isNotBlank()) {
                    "Wajah Face ID ${student.fullName} berhasil disimpan"
                } else {
                    "Data wajah Face ID ${student.fullName} dihapus"
                }
            }.onFailure { err ->
                _actionMessage.value = "Gagal menyimpan Face ID: ${err.localizedMessage}"
            }
        }
    }

    fun deleteStudent(studentId: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hapus siswa dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            repository.deleteStudent(workspaceOwnerId, studentId)
                .onSuccess { _actionMessage.value = "Siswa dihapus" }
                .onFailure { _actionMessage.value = "Gagal menghapus siswa: ${it.localizedMessage}" }
        }
    }

    fun recordClassBulkStatus(
        classIdOrAll: String,
        dateKey: String,
        status: AttendanceStatus,
        session: AttendanceSession = AttendanceSession.MORNING,
        notes: String = ""
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Absen 1 kelas dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            val (_, msg) = executeClassBulkStatus(
                classIdOrAll = classIdOrAll,
                dateKey = dateKey,
                status = status,
                session = session,
                notes = notes
            )
            _actionMessage.value = msg
        }
    }

    private suspend fun executeClassBulkStatus(
        classIdOrAll: String,
        dateKey: String,
        status: AttendanceStatus,
        session: AttendanceSession,
        notes: String
    ): Pair<Boolean, String> {
        val data = (dashboardState.value as? UiState.Success)?.data
            ?: return false to "Data sekolah belum siap."
        val cleanTarget = classIdOrAll.trim()
        val isAll = cleanTarget.isEmpty() || cleanTarget.equals("ALL", ignoreCase = true)
        val targets = data.students.filter { stu ->
            stu.active && (
                isAll ||
                    stu.classId == cleanTarget ||
                    stu.className.equals(cleanTarget, ignoreCase = true)
                )
        }
        if (targets.isEmpty()) {
            return false to "Tidak ada siswa aktif pada kelas yang dipilih."
        }
        val cleanDate = if (dateKey.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))) {
            dateKey
        } else {
            DateTimeUtils.todayDateKey()
        }
        return repository.recordBatchAttendance(
            workspaceUserId = workspaceOwnerId,
            students = targets,
            dateKey = cleanDate,
            status = status,
            session = session,
            notes = notes
        ).fold(
            onSuccess = { count ->
                val sesLabel = if (session == AttendanceSession.AFTER_BREAK && (status == AttendanceStatus.HADIR || status == AttendanceStatus.TERLAMBAT)) {
                    " [Setelah Istirahat]"
                } else ""
                val msg = "$count siswa ditandai ${status.label}$sesLabel ($cleanDate)"
                _actionMessage.value = msg
                val targetLabel = if (isAll) "Semua Kelas" else targets.first().className
                val syntheticRecord = AttendanceRecord(
                    studentId = "bulk_${targets.first().classId}",
                    studentName = "$targetLabel ($count siswa)",
                    nis = "-",
                    classId = targets.first().classId,
                    className = targetLabel,
                    dateKey = cleanDate,
                    status = status.name,
                    scanMethod = ScanMethod.MANUAL.name,
                    checkInTime = DateTimeUtils.currentTimeString(),
                    notes = msg
                )
                pushToPcServerIfEnabled(data.settings.schoolName, syntheticRecord)
                true to msg
            },
            onFailure = { err ->
                false to (err.localizedMessage ?: "Gagal menyimpan absensi 1 kelas.")
            }
        )
    }

    fun formatAllStudentsData(
        clearAttendanceToo: Boolean = true,
        clearClassesToo: Boolean = false
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Format data siswa dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            val (_, msg) = executeFormatStudents(
                clearAttendanceToo = clearAttendanceToo,
                clearClassesToo = clearClassesToo
            )
            _actionMessage.value = msg
        }
    }

    private suspend fun executeFormatStudents(
        clearAttendanceToo: Boolean,
        clearClassesToo: Boolean
    ): Pair<Boolean, String> {
        return repository.formatStudentData(
            userId = workspaceOwnerId,
            clearAttendanceToo = clearAttendanceToo,
            clearClassesToo = clearClassesToo
        ).fold(
            onSuccess = { deleted ->
                val msg = if (deleted > 0) {
                    "Data siswa berhasil dibersihkan ($deleted data dihapus)"
                } else {
                    "Data siswa sudah bersih"
                }
                _actionMessage.value = msg
                true to msg
            },
            onFailure = { err ->
                false to (err.localizedMessage ?: "Gagal membersihkan data siswa.")
            }
        )
    }

    fun assignRfidUidToStudent(student: Student, rawUid: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Kelola kartu RFID dikunci untuk Akun Admin / Server Utama."
            return
        }
        val cleanUid = RfidUidGenerator.normalizeUid(rawUid)
        if (cleanUid.isEmpty()) {
            _actionMessage.value = "UID kartu RFID tidak boleh kosong."
            return
        }
        val currentStudents = (dashboardState.value as? UiState.Success)?.data?.students.orEmpty()
        val duplicate = currentStudents.firstOrNull {
            it.active && it.id != student.id && RfidUidGenerator.normalizeUid(it.rfidUid) == cleanUid
        }
        if (duplicate != null) {
            _actionMessage.value = "Kartu $cleanUid sudah dipakai oleh ${duplicate.fullName} (${duplicate.className})!"
            return
        }
        viewModelScope.launch {
            repository.updateStudentsRfidBatch(workspaceOwnerId, listOf(student.id to cleanUid))
                .onSuccess {
                    _actionMessage.value = "Kartu RFID $cleanUid dipasang ke ${student.fullName}"
                }
                .onFailure { err ->
                    _actionMessage.value = "Gagal menyimpan RFID: ${err.localizedMessage}"
                }
        }
    }

    fun autoGenerateMissingRfidUids(classIdFilter: String? = null) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Pembuatan UID otomatis dikunci untuk Akun Admin / Server Utama."
            return
        }
        val students = (dashboardState.value as? UiState.Success)?.data?.students.orEmpty()
        val assignments = RfidUidGenerator.generateMissingUidsForStudents(students, classIdFilter)
        if (assignments.isEmpty()) {
            _actionMessage.value = "Semua siswa sudah memiliki UID RFID."
            return
        }
        viewModelScope.launch {
            val payload = assignments.map { (stu, uid) -> stu.id to uid }
            repository.updateStudentsRfidBatch(workspaceOwnerId, payload)
                .onSuccess { count ->
                    _actionMessage.value = "$count siswa otomatis dibuatkan UID RFID unik!"
                }
                .onFailure { err ->
                    _actionMessage.value = "Gagal membuat UID otomatis: ${err.localizedMessage}"
                }
        }
    }

    fun importStudentsBulk(
        rows: List<ImportedStudentRow>,
        existingClasses: List<SchoolClass>,
        autoGenerateEmptyRfid: Boolean = true
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Impor massal dikunci untuk Akun Admin / Server Utama."
            return
        }
        if (rows.isEmpty()) {
            _actionMessage.value = "Tidak ada data siswa yang valid untuk disimpan."
            return
        }
        val finalRows = if (autoGenerateEmptyRfid) {
            val existingUids = (dashboardState.value as? UiState.Success)?.data?.students
                ?.map { it.rfidUid }
                .orEmpty()
            RfidUidGenerator.fillMissingUidsInImportRows(rows, existingUids)
        } else {
            rows
        }
        viewModelScope.launch {
            repository.saveStudentsBatch(workspaceOwnerId, finalRows, existingClasses)
                .onSuccess { count ->
                    val autoCount = if (autoGenerateEmptyRfid) {
                        rows.count { it.rfidUid.isBlank() }
                    } else 0
                    val extra = if (autoCount > 0) " ($autoCount UID RFID dibuat otomatis)" else ""
                    _actionMessage.value = "$count siswa berhasil diimpor sekaligus$extra"
                }
                .onFailure { err ->
                    _actionMessage.value = "Gagal impor massal: ${err.localizedMessage}"
                }
        }
    }

    fun saveHoliday(holiday: Holiday) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hari libur dikunci untuk Akun Admin / Server Utama."
            return
        }
        val data = (dashboardState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.saveHoliday(workspaceOwnerId, holiday)
                .onSuccess {
                    _actionMessage.value = "Hari libur ${holiday.title} disimpan"
                    if (data != null) {
                        val updatedHolidays = data.holidays.filterNot { it.dateKey == holiday.dateKey } + holiday
                        syncRecapToCloudInternal(data.copy(holidays = updatedHolidays), holiday.dateKey)
                    }
                }
                .onFailure { _actionMessage.value = "Gagal menyimpan hari libur: ${it.localizedMessage}" }
        }
    }

    fun deleteHoliday(holidayId: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hapus hari libur dikunci untuk Akun Admin / Server Utama."
            return
        }
        val data = (dashboardState.value as? UiState.Success)?.data
        viewModelScope.launch {
            repository.deleteHoliday(workspaceOwnerId, holidayId)
                .onSuccess {
                    _actionMessage.value = "Hari libur dihapus"
                    if (data != null) {
                        val updatedHolidays = data.holidays.filterNot { it.id == holidayId }
                        syncRecapToCloudInternal(data.copy(holidays = updatedHolidays), DateTimeUtils.todayDateKey())
                    }
                }
                .onFailure { _actionMessage.value = "Gagal menghapus hari libur: ${it.localizedMessage}" }
        }
    }

    fun seedStarterTemplate() {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Memuat contoh data dikunci untuk Akun Admin / Server Utama."
            return
        }
        viewModelScope.launch {
            repository.seedStarterTemplate(workspaceOwnerId)
                .onSuccess { _actionMessage.value = "Template kelas & siswa contoh berhasil dimuat" }
                .onFailure { _actionMessage.value = "Gagal memuat template: ${it.localizedMessage}" }
        }
    }

    fun buildPcPreConfig(
        data: SchoolDashboardData? = (dashboardState.value as? UiState.Success)?.data,
        prefsOverride: ServerPreferences? = null
    ): PcPreConfig {
        val prefs = prefsOverride ?: serverPreferences.value
        val snapshotJson = if (data != null) {
            PcWebhookSyncClient.buildSnapshotJson(
                settings = data.settings,
                classes = data.classes,
                students = data.students,
                attendance = data.attendance,
                holidays = data.holidays,
                dailyRecaps = data.dailyRecaps,
                monthlyRecaps = data.monthlyRecaps
            ).toString()
        } else {
            ""
        }
        val cleanSchool = data?.settings?.schoolName?.takeIf { it.isNotBlank() }
            ?: prefs.joinedServerSchoolName.ifBlank { "AbsenKu Server PC" }
        return PcPreConfig(
            ownerUid = workspaceOwnerId,
            serverCode = serverCode,
            schoolName = cleanSchool,
            adminEmail = signedInEmail,
            apiKey = prefs.pcApiKey,
            hostedWebUrl = PcPwaHtmlBuilder.normalizeHostedBaseUrl(prefs.hostedWebUrl),
            initialSnapshotJson = snapshotJson
        )
    }

    fun buildOnlinePwaLaunchUrl(data: SchoolDashboardData? = (dashboardState.value as? UiState.Success)?.data): String {
        val preConfig = buildPcPreConfig(data)
        return PcPwaHtmlBuilder.buildOnlinePwaConfigUrl(
            baseUrl = preConfig.hostedWebUrl,
            preConfig = preConfig
        )
    }

    fun saveHostedWebUrl(rawUrl: String) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Pengaturan domain Web PWA hanya tersedia untuk Akun Admin."
            return
        }
        val normalized = if (rawUrl.isBlank()) {
            PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL
        } else {
            PcPwaHtmlBuilder.normalizeHostedBaseUrl(rawUrl)
        }
        viewModelScope.launch {
            serverPrefsRepo.updatePreferences(serverPreferences.value.copy(hostedWebUrl = normalized))
            _actionMessage.value = "Link Web Online PWA disimpan: $normalized"
        }
    }

    fun updateServerPreferences(updated: ServerPreferences) {
        viewModelScope.launch {
            serverPrefsRepo.updatePreferences(updated)
            _actionMessage.value = "Konfigurasi server diperbarui"
        }
    }

    /**
     * 1-Step QR Scan Pairing with PC Server:
     * Parses `ABSENKU_PC|<url>|<apiKey>|<pcName>` / JSON / HTTP URL, saves permanently in both
     * local DataStore and Cloud Firestore, enables sync forever (until disconnected), and syncs now.
     */
    fun connectPcServerFromQr(rawQr: String): Pair<Boolean, String> {
        if (!hasAdminPermission()) {
            val msg = "Hubungkan Server PC hanya tersedia untuk Akun Admin / Server Utama."
            _actionMessage.value = msg
            return false to msg
        }
        val parsed: ParsedPcPairing = PcPairingUtils.parseQrPayload(rawQr)
        if (parsed.errorMessage != null || parsed.endpointUrl.isBlank()) {
            val err = parsed.errorMessage ?: "QR Server PC tidak valid."
            _pcSyncStatus.update { it.copy(testing = false, lastSuccess = false, lastResult = err) }
            _actionMessage.value = err
            return false to err
        }
        connectPcServer(
            rawUrl = parsed.endpointUrl,
            apiKey = parsed.apiKey,
            serverName = parsed.serverName
        )
        val label = parsed.serverName.ifBlank { parsed.endpointUrl }
        return true to "Terhubung permanen ke Server PC: $label"
    }

    fun connectPcServer(
        rawUrl: String,
        apiKey: String = "",
        serverName: String = ""
    ) {
        if (!hasAdminPermission()) {
            _actionMessage.value = "Hubungkan Server PC hanya tersedia untuk Akun Admin / Server Utama."
            return
        }
        val cleanUrl = PcPairingUtils.normalizeEndpointUrl(rawUrl)
        if (cleanUrl.isBlank()) {
            _actionMessage.value = "URL Server PC tidak boleh kosong."
            return
        }
        val hostCheck = PcPairingUtils.parseQrPayload(cleanUrl)
        if (hostCheck.isLocalhostOnly) {
            val msg = hostCheck.errorMessage ?: "Jangan gunakan localhost. Gunakan IP Wi-Fi PC atau link Tunnel HTTPS."
            _pcSyncStatus.update { it.copy(testing = false, lastSuccess = false, lastResult = msg) }
            _actionMessage.value = msg
            return
        }
        val cleanKey = apiKey.trim()
        val resolvedName = serverName.trim().ifBlank {
            try {
                java.net.URI(cleanUrl).host ?: "Server PC"
            } catch (_: Exception) {
                "Server PC"
            }
        }
        val configId = PcPairingUtils.buildPcConfigId(resolvedName, cleanUrl)
        val connectedAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
        lastLocalPcConnectAtMs = System.currentTimeMillis()

        viewModelScope.launch {
            _pcSyncStatus.update { it.copy(testing = true, lastResult = null) }
            serverPrefsRepo.savePcConnection(
                url = cleanUrl,
                apiKey = cleanKey,
                serverName = resolvedName,
                connectedAt = connectedAt,
                configId = configId
            )
            repository.savePcServerConfig(
                ownerUserId = workspaceOwnerId,
                endpointUrl = cleanUrl,
                apiKey = cleanKey,
                serverName = resolvedName,
                connectedByEmail = signedInEmail,
                connectedAt = connectedAt,
                configId = configId
            )
            val newEndpoint = PcServerEndpoint(
                id = configId,
                endpointUrl = cleanUrl,
                apiKey = cleanKey,
                serverName = resolvedName,
                connectedAt = connectedAt,
                enabled = true
            )
            _actionMessage.value = "Server PC ($resolvedName) ditambahkan permanen! Menyinkronkan..."
            syncMultiplePcTargetsInternal(listOf(newEndpoint), manualTrigger = true)
        }
    }

    fun disconnectPcServer(serverId: String? = null) {
        if (!hasAdminPermission()) return
        lastLocalPcConnectAtMs = System.currentTimeMillis()
        if (serverId.isNullOrBlank()) {
            pcSyncLoopJob?.cancel()
        }
        viewModelScope.launch {
            serverPrefsRepo.disconnectPcServer(serverId)
            repository.clearPcServerConfig(
                ownerUserId = workspaceOwnerId,
                disconnectedByEmail = signedInEmail,
                configId = serverId
            )
            val remaining = serverPrefsRepo.preferencesFlow.first().activePcServers
            if (remaining.isEmpty()) {
                _pcSyncStatus.value = PcSyncStatus(
                    testing = false,
                    lastSuccess = null,
                    lastResult = "Semua koneksi Server PC diputuskan.",
                    perServerResults = emptyMap()
                )
                _actionMessage.value = "Koneksi Server PC berhasil diputuskan."
            } else {
                _pcSyncStatus.update { cur ->
                    val updatedMap = cur.perServerResults.toMutableMap().apply {
                        if (serverId != null) remove(serverId)
                    }
                    cur.copy(
                        testing = false,
                        perServerResults = updatedMap,
                        lastResult = "1 PC diputuskan (${remaining.size} PC lain tetap aktif)."
                    )
                }
                _actionMessage.value = "1 Server PC diputuskan. ${remaining.size} PC lain tetap aktif."
            }
        }
    }

    fun testPcServerConnection(url: String, apiKey: String) {
        val hostCheck = PcPairingUtils.parseQrPayload(url)
        if (hostCheck.isLocalhostOnly) {
            val msg = hostCheck.errorMessage ?: "Jangan gunakan localhost. Gunakan IP Wi-Fi PC atau link Tunnel HTTPS."
            _pcSyncStatus.update { it.copy(testing = false, lastSuccess = false, lastResult = msg) }
            _actionMessage.value = msg
            return
        }
        viewModelScope.launch {
            _pcSyncStatus.update { it.copy(testing = true, lastResult = null) }
            val result = pcWebhookClient.testConnection(PcPairingUtils.normalizeEndpointUrl(url), apiKey)
            result.onSuccess { msg ->
                _pcSyncStatus.update {
                    it.copy(testing = false, lastSuccess = true, lastResult = msg)
                }
            }.onFailure { err ->
                _pcSyncStatus.update {
                    it.copy(
                        testing = false,
                        lastSuccess = false,
                        lastResult = err.localizedMessage ?: "Tidak dapat terhubung ke server PC"
                    )
                }
            }
        }
    }

    fun syncTwoWayWithPcNow(serverId: String? = null, url: String? = null, apiKey: String? = null) {
        val prefs = serverPreferences.value
        val targets = when {
            !serverId.isNullOrBlank() -> prefs.activePcServers.filter { it.id == serverId }
            !url.isNullOrBlank() -> listOf(
                PcServerEndpoint(
                    id = PcPairingUtils.buildPcConfigId("", url),
                    endpointUrl = url.trim(),
                    apiKey = (apiKey ?: "").trim(),
                    serverName = url.trim(),
                    enabled = true
                )
            )
            else -> prefs.activePcServers
        }
        if (targets.isEmpty()) {
            _actionMessage.value = "Belum ada Server PC aktif yang terhubung."
            return
        }
        viewModelScope.launch {
            _pcSyncStatus.update { it.copy(testing = true) }
            syncMultiplePcTargetsInternal(targets, manualTrigger = true)
        }
    }

    private suspend fun syncMultiplePcTargetsInternal(
        targets: List<PcServerEndpoint>,
        manualTrigger: Boolean
    ) {
        if (targets.isEmpty()) {
            if (manualTrigger) {
                _pcSyncStatus.update { it.copy(testing = false) }
            }
            return
        }
        val data = (dashboardState.value as? UiState.Success)?.data
        if (data == null) {
            if (manualTrigger) {
                _pcSyncStatus.update { it.copy(testing = false) }
            }
            return
        }

        val perResults = coroutineScope {
            targets.map { ep ->
                async {
                    val (ok, msg) = syncSingleEndpointInternal(ep, data)
                    ep to (ok to msg)
                }
            }.awaitAll()
        }

        val time = DateTimeUtils.currentTimeString()
        val okCount = perResults.count { it.second.first }
        val total = perResults.size
        val summary = if (total == 1) {
            perResults.first().second.second
        } else if (okCount == total) {
            "$okCount/$total PC tersinkron 2 arah OK"
        } else if (okCount > 0) {
            "$okCount/$total PC aktif tersinkron (PC lain sedang mati/offline)"
        } else {
            "0/$total PC terjangkau (mungkin PC sedang dimatikan)"
        }

        _pcSyncStatus.update { cur ->
            val mergedMap = cur.perServerResults.toMutableMap()
            perResults.forEach { (ep, statusPair) ->
                mergedMap[ep.id] = statusPair
            }
            cur.copy(
                testing = false,
                lastSuccess = okCount > 0,
                lastResult = summary,
                lastPushAt = time,
                perServerResults = mergedMap
            )
        }
        if (manualTrigger) {
            _actionMessage.value = summary
        }
    }

    private suspend fun syncSingleEndpointInternal(
        endpoint: PcServerEndpoint,
        initialData: SchoolDashboardData
    ): Pair<Boolean, String> {
        val ackIds = mutableListOf<String>()
        val commandsResult = pcWebhookClient.pullRemoteCommands(endpoint.endpointUrl, endpoint.apiKey)
        commandsResult.onSuccess { cmds ->
            for (cmd in cmds) {
                if (processedPcCommandIds.contains(cmd.id)) {
                    ackIds.add(cmd.id)
                    continue
                }
                val (ok, _) = executeRemotePcCommand(cmd)
                if (ok) {
                    if (processedPcCommandIds.size > 300) {
                        processedPcCommandIds.remove(processedPcCommandIds.first())
                    }
                    processedPcCommandIds.add(cmd.id)
                    ackIds.add(cmd.id)
                }
            }
        }

        val latestData = (dashboardState.value as? UiState.Success)?.data ?: initialData
        val pushRes = pcWebhookClient.pushFullSnapshot(
            serverUrl = endpoint.endpointUrl,
            apiKey = endpoint.apiKey,
            settings = latestData.settings,
            classes = latestData.classes,
            students = latestData.students,
            attendance = latestData.attendance,
            holidays = latestData.holidays,
            dailyRecaps = latestData.dailyRecaps,
            monthlyRecaps = latestData.monthlyRecaps,
            ackCommandIds = ackIds
        )

        return pushRes.fold(
            onSuccess = { msg ->
                val summary = if (ackIds.isNotEmpty()) {
                    "Sinkron 2 arah OK (${ackIds.size} perintah PC diproses)"
                } else {
                    "Tersinkron ($msg)"
                }
                true to summary
            },
            onFailure = { err ->
                false to "Offline / tidak terjangkau (${err.localizedMessage ?: "cek Wi-Fi/Tunnel"})"
            }
        )
    }

    private suspend fun executeRemotePcCommand(cmd: RemotePcCommand): Pair<Boolean, String> {
        val p = cmd.payload
        val curSettings = (dashboardState.value as? UiState.Success)?.data?.settings ?: SchoolSettings()
        return when (cmd.action) {
            "SCAN" -> pcControlBridge.onScanFromPc(
                code = p.optString("code", ""),
                method = ScanMethod.fromRaw(p.optString("method", "RFID")),
                allowOnHoliday = p.optBoolean("allowOnHoliday", false),
                session = AttendanceSession.fromRaw(p.optString("session", "MORNING"))
            )
            "MANUAL_STATUS" -> pcControlBridge.onManualAttendanceFromPc(
                studentId = p.optString("studentId", ""),
                dateKey = p.optString("dateKey", DateTimeUtils.todayDateKey()),
                status = AttendanceStatus.fromRaw(p.optString("status", "HADIR")),
                lateMinutes = p.optInt("lateMinutes", 10),
                notes = p.optString("notes", "Kontrol jarak jauh PC"),
                session = AttendanceSession.fromRaw(p.optString("session", "MORNING"))
            )
            "SAVE_SETTINGS" -> pcControlBridge.onSaveSettingsFromPc(
                schoolName = p.optString("schoolName", curSettings.schoolName),
                startHour = p.optInt("startHour", curSettings.startHour),
                startMinute = p.optInt("startMinute", curSettings.startMinute),
                lateToleranceMinutes = p.optInt("lateToleranceMinutes", curSettings.lateToleranceMinutes),
                fridayHoliday = p.optBoolean("fridayHoliday", curSettings.fridayHoliday),
                saturdayHoliday = p.optBoolean("saturdayHoliday", curSettings.saturdayHoliday),
                sundayHoliday = p.optBoolean("sundayHoliday", curSettings.sundayHoliday),
                breakAttendanceEnabled = p.optBoolean("breakAttendanceEnabled", curSettings.breakAttendanceEnabled),
                breakReturnHour = p.optInt("breakReturnHour", curSettings.breakReturnHour),
                breakReturnMinute = p.optInt("breakReturnMinute", curSettings.breakReturnMinute),
                breakToleranceMinutes = p.optInt("breakToleranceMinutes", curSettings.breakToleranceMinutes),
                faceIdEnabled = p.optBoolean("faceIdEnabled", curSettings.faceIdEnabled),
                faceMatchThreshold = p.optInt("faceMatchThreshold", curSettings.faceMatchThreshold)
            )
            "ADD_HOLIDAY" -> pcControlBridge.onAddHolidayFromPc(
                dateKey = p.optString("dateKey", ""),
                title = p.optString("title", ""),
                category = HolidayCategory.fromRaw(p.optString("category", "SEKOLAH"))
            )
            "DELETE_HOLIDAY" -> pcControlBridge.onDeleteHolidayFromPc(
                holidayId = p.optString("id", "")
            )
            "ADD_STUDENT" -> pcControlBridge.onAddStudentFromPc(
                nis = p.optString("nis", ""),
                fullName = p.optString("fullName", ""),
                className = p.optString("className", ""),
                rfidUid = p.optString("rfidUid", ""),
                parentPhone = p.optString("parentPhone", ""),
                homeroomTeacher = p.optString("homeroomTeacher", ""),
                facePhotoBase64 = p.optString("facePhotoBase64", "")
            )
            "UPDATE_STUDENT_FACE" -> pcControlBridge.onUpdateStudentFaceFromPc(
                studentId = p.optString("studentId", ""),
                facePhotoBase64 = p.optString("facePhotoBase64", "")
            )
            "IMPORT_STUDENTS" -> {
                val arr = p.optJSONArray("rows") ?: org.json.JSONArray()
                val parsed = buildList {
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
                pcControlBridge.onImportStudentsFromPc(
                    rows = parsed,
                    autoGenerateRfid = p.optBoolean("autoGenerateRfid", true)
                )
            }
            "SYNC_RECAP" -> pcControlBridge.onSyncCloudRecapFromPc(
                dateKey = p.optString("dateKey", DateTimeUtils.todayDateKey())
            )
            "BULK_CLASS_STATUS" -> pcControlBridge.onBulkClassStatusFromPc(
                classId = p.optString("classId", ""),
                className = p.optString("className", ""),
                dateKey = p.optString("dateKey", DateTimeUtils.todayDateKey()),
                status = AttendanceStatus.fromRaw(p.optString("status", "HADIR")),
                session = AttendanceSession.fromRaw(p.optString("session", "MORNING")),
                notes = p.optString("notes", "")
            )
            "FORMAT_STUDENTS" -> pcControlBridge.onFormatStudentsFromPc(
                clearAttendance = p.optBoolean("clearAttendance", true),
                clearClasses = p.optBoolean("clearClasses", false)
            )
            else -> false to "Aksi tidak dikenal: ${cmd.action}"
        }
    }

    private fun pushToPcServerIfEnabled(schoolName: String, record: AttendanceRecord) {
        if (!hasAdminPermission()) return
        val targets = serverPreferences.value.activePcServers
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val perResults = coroutineScope {
                targets.map { ep ->
                    async {
                        val res = pcWebhookClient.pushAttendance(
                            serverUrl = ep.endpointUrl,
                            apiKey = ep.apiKey,
                            schoolName = schoolName,
                            record = record
                        )
                        ep to res.fold(
                            onSuccess = { msg -> true to msg },
                            onFailure = { err -> false to "Gagal kirim (${err.localizedMessage ?: "offline"})" }
                        )
                    }
                }.awaitAll()
            }
            val okCount = perResults.count { it.second.first }
            val time = DateTimeUtils.currentTimeString()
            _pcSyncStatus.update { cur ->
                val mergedMap = cur.perServerResults.toMutableMap()
                perResults.forEach { (ep, pair) -> mergedMap[ep.id] = pair }
                cur.copy(
                    lastSuccess = okCount > 0,
                    lastResult = if (perResults.size == 1) {
                        perResults.first().second.second
                    } else {
                        "Terkirim ke $okCount/${perResults.size} PC aktif"
                    },
                    lastPushAt = time,
                    perServerResults = mergedMap
                )
            }
        }
    }

    fun computeDailyStats(
        data: SchoolDashboardData,
        dateKey: String,
        classIdFilter: String? = null
    ): DailyStats {
        val activeStudents = data.students.filter {
            it.active && (classIdFilter == null || it.classId == classIdFilter)
        }
        val dayRecords = data.attendance.filter {
            it.dateKey == dateKey && (classIdFilter == null || it.classId == classIdFilter)
        }
        val byStudent = dayRecords.associateBy { it.studentId }
        val holidayTitle = DateTimeUtils.findHolidayForDate(dateKey, data.holidays, data.settings)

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
                AttendanceStatus.ALFA, null -> if (holidayTitle == null) alfa++
            }
        }
        return DailyStats(
            totalStudents = activeStudents.size,
            hadirCount = hadir,
            terlambatCount = terlambat,
            sakitCount = sakit,
            izinCount = izin,
            alfaCount = alfa,
            holidayTitle = holidayTitle
        )
    }

    override fun onCleared() {
        super.onCleared()
        pcSyncLoopJob?.cancel()
        lanServerManager.setControlBridge(null)
        lanServerManager.stop()
    }
}
