package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AttendanceStatus(val label: String) {
    HADIR("Hadir"),
    TERLAMBAT("Terlambat"),
    SAKIT("Sakit"),
    IZIN("Izin"),
    ALFA("Alfa");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: HADIR
    }
}

enum class AttendanceSession(val label: String) {
    MORNING("Masuk Pagi"),
    AFTER_BREAK("Setelah Istirahat");

    companion object {
        fun fromRaw(raw: String?): AttendanceSession =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: MORNING
    }
}

enum class ScanMethod(val label: String) {
    RFID("RFID/NFC"),
    QR("QR Code"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): ScanMethod =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class HolidayCategory(val label: String) {
    NASIONAL("Libur Nasional"),
    SEKOLAH("Libur Sekolah"),
    KHUSUS("Agenda Khusus");

    companion object {
        fun fromRaw(raw: String?): HolidayCategory =
            entries.firstOrNull { it.name == raw } ?: SEKOLAH
    }
}

@Keep
@IgnoreExtraProperties
data class SchoolSettings(
    @DocumentId val id: String = "school_config",
    val schoolName: String = "SMA Negeri 1 Nusantara",
    val startHour: Int = 7,
    val startMinute: Int = 0,
    val lateToleranceMinutes: Int = 15,
    val fridayHoliday: Boolean = false,
    val saturdayHoliday: Boolean = true,
    val sundayHoliday: Boolean = true,
    val breakAttendanceEnabled: Boolean = true,
    val breakReturnHour: Int = 10,
    val breakReturnMinute: Int = 15,
    val breakToleranceMinutes: Int = 10,
    val faceIdEnabled: Boolean = false,
    val faceMatchThreshold: Int = 30,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SchoolClass(
    @DocumentId val id: String = "",
    val name: String = "",
    val gradeLevel: String = "",
    val homeroomTeacher: String = "",
    val homeroomWhatsapp: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val nis: String = "",
    val fullName: String = "",
    val classId: String = "",
    val className: String = "",
    val rfidUid: String = "",
    val qrCode: String = "",
    val parentPhone: String = "",
    val faceTemplate: String = "",
    val facePhotoBase64: String = "",
    val faceEnrolledAt: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasEnrolledFace(): Boolean = faceTemplate.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val nis: String = "",
    val classId: String = "",
    val className: String = "",
    val dateKey: String = "",
    val status: String = AttendanceStatus.HADIR.name,
    val scanMethod: String = ScanMethod.MANUAL.name,
    val checkInTime: String = "",
    val lateMinutes: Int = 0,
    val notes: String = "",
    val afterBreakCheckInTime: String = "",
    val afterBreakStatus: String = "",
    val afterBreakLateMinutes: Int = 0,
    val afterBreakScanMethod: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): AttendanceStatus = AttendanceStatus.fromRaw(status)
    fun methodEnum(): ScanMethod = ScanMethod.fromRaw(scanMethod)
    fun hasAfterBreakCheckIn(): Boolean = afterBreakStatus.isNotBlank() || afterBreakCheckInTime.isNotBlank()
    fun afterBreakStatusEnum(): AttendanceStatus? =
        if (afterBreakStatus.isBlank()) null else AttendanceStatus.fromRaw(afterBreakStatus)
    fun afterBreakMethodEnum(): ScanMethod = ScanMethod.fromRaw(afterBreakScanMethod.ifBlank { scanMethod })
}

@Keep
@IgnoreExtraProperties
data class Holiday(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val title: String = "",
    val category: String = HolidayCategory.SEKOLAH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): HolidayCategory = HolidayCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class DailyRecapSummary(
    @DocumentId val id: String = "",
    val dateKey: String = "",
    val totalStudents: Int = 0,
    val hadirCount: Int = 0,
    val terlambatCount: Int = 0,
    val sakitCount: Int = 0,
    val izinCount: Int = 0,
    val alfaCount: Int = 0,
    val totalLateMinutes: Int = 0,
    val holidayTitle: String = "",
    val attendanceRate: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MonthlyRecapSummary(
    @DocumentId val id: String = "",
    val monthKey: String = "",
    val effectiveDays: Int = 0,
    val totalStudents: Int = 0,
    val hadirCount: Int = 0,
    val terlambatCount: Int = 0,
    val sakitCount: Int = 0,
    val izinCount: Int = 0,
    val alfaCount: Int = 0,
    val totalLateMinutes: Int = 0,
    val attendanceRate: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DailyStats(
    val totalStudents: Int = 0,
    val hadirCount: Int = 0,
    val terlambatCount: Int = 0,
    val sakitCount: Int = 0,
    val izinCount: Int = 0,
    val alfaCount: Int = 0,
    val holidayTitle: String? = null
) {
    val totalPresentOrLate: Int get() = hadirCount + terlambatCount
}

data class StudentRecapRow(
    val student: Student,
    val hadir: Int,
    val terlambat: Int,
    val sakit: Int,
    val izin: Int,
    val alfa: Int,
    val totalLateMinutes: Int,
    val totalEffectiveDays: Int
) {
    val attendancePercentage: Int
        get() = if (totalEffectiveDays <= 0) 0 else (((hadir + terlambat) * 100f) / totalEffectiveDays).toInt().coerceIn(0, 100)
}

data class NormalizedFaceRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class FaceLiveStatus(
    val faceDetected: Boolean = false,
    val template: String = "",
    val confidence: Float = 0f,
    val boundingBox: NormalizedFaceRect? = null,
    val streamBoundingBox: NormalizedFaceRect? = null,
    val updatedAtMs: Long = 0L,
    val statusText: String = "Menunggu wajah di kamera..."
)

data class UsbReaderStatus(
    val connected: Boolean = false,
    val deviceName: String = "",
    val modeLabel: String = "Belum terdeteksi",
    val lastReadUid: String = "",
    val lastReadAtMs: Long = 0L,
    val awaitingPermission: Boolean = false
)

sealed interface ScanFeedback {
    data object Idle : ScanFeedback
    data class Success(
        val student: Student,
        val status: AttendanceStatus,
        val method: ScanMethod,
        val checkInTime: String,
        val lateMinutes: Int,
        val session: AttendanceSession = AttendanceSession.MORNING,
        val faceMatchScore: Int? = null
    ) : ScanFeedback
    data class AlreadyCheckedIn(
        val student: Student,
        val existingRecord: AttendanceRecord,
        val session: AttendanceSession = AttendanceSession.MORNING
    ) : ScanFeedback
    data class FaceMismatch(
        val student: Student,
        val scorePercent: Int,
        val thresholdPercent: Int,
        val reason: String,
        val method: ScanMethod
    ) : ScanFeedback
    data class HolidayNotice(
        val holidayTitle: String,
        val student: Student?,
        val rawCode: String,
        val method: ScanMethod
    ) : ScanFeedback
    data class NotFound(
        val rawCode: String,
        val method: ScanMethod
    ) : ScanFeedback
    data class PairingNotice(
        val title: String,
        val message: String,
        val success: Boolean
    ) : ScanFeedback
    data class Error(val message: String) : ScanFeedback
}

@Keep
@IgnoreExtraProperties
data class AuthorizedTeacher(
    @DocumentId val id: String = "",
    val teacherEmail: String = "",
    val teacherName: String = "",
    val role: String = "GURU",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeacherWorkspaceLink(
    @DocumentId val id: String = "",
    val teacherEmail: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val schoolName: String = "",
    val serverCode: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServerDirectoryEntry(
    @DocumentId val id: String = "",
    val serverCode: String = "",
    val ownerUid: String = "",
    val schoolName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PcServerCloudConfig(
    @DocumentId val id: String = "primary",
    val endpointUrl: String = "",
    val apiKey: String = "",
    val serverName: String = "",
    val enabled: Boolean = false,
    val connectedByEmail: String = "",
    val connectedAt: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class PcServerEndpoint(
    val id: String = "primary",
    val endpointUrl: String = "",
    val apiKey: String = "",
    val serverName: String = "",
    val connectedAt: String = "",
    val enabled: Boolean = true
)

data class ServerPreferences(
    val lanServerEnabled: Boolean = false,
    val lanServerPort: Int = 8088,
    val pcClientEnabled: Boolean = false,
    val pcServerUrl: String = "",
    val pcApiKey: String = "",
    val pcServerName: String = "",
    val pcConnectedAt: String = "",
    val pcManuallyDisconnected: Boolean = false,
    val pcServers: List<PcServerEndpoint> = emptyList(),
    val disconnectedPcIds: Set<String> = emptySet(),
    val joinedServerOwnerUid: String = "",
    val joinedServerOwnerEmail: String = "",
    val joinedServerSchoolName: String = "",
    val joinedServerCode: String = "",
    val dedicatedServerAdminEmail: String = "",
    val hostedWebUrl: String = ""
) {
    val activePcServers: List<PcServerEndpoint>
        get() {
            val fromList = pcServers.filter { it.enabled && it.endpointUrl.isNotBlank() }
            if (fromList.isNotEmpty()) return fromList
            return if (pcClientEnabled && pcServerUrl.isNotBlank()) {
                listOf(
                    PcServerEndpoint(
                        id = "primary",
                        endpointUrl = pcServerUrl,
                        apiKey = pcApiKey,
                        serverName = pcServerName,
                        connectedAt = pcConnectedAt,
                        enabled = true
                    )
                )
            } else {
                emptyList()
            }
        }
}

data class LanServerStatus(
    val running: Boolean = false,
    val ipAddress: String = "",
    val port: Int = 8088,
    val allUrls: List<String> = emptyList(),
    val requestsServed: Int = 0,
    val lastError: String? = null
) {
    val url: String get() = if (ipAddress.isNotBlank()) "http://$ipAddress:$port" else ""
}

data class PcSyncStatus(
    val testing: Boolean = false,
    val lastResult: String? = null,
    val lastSuccess: Boolean? = null,
    val lastPushAt: String? = null,
    val perServerResults: Map<String, Pair<Boolean, String>> = emptyMap()
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
