package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.AuthorizedTeacher
import com.example.data.model.DailyRecapSummary
import com.example.data.model.Holiday
import com.example.data.model.HolidayCategory
import com.example.data.model.MonthlyRecapSummary
import com.example.data.model.PcServerCloudConfig
import com.example.data.model.ScanMethod
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolSettings
import com.example.data.model.ServerDirectoryEntry
import com.example.data.model.Student
import com.example.data.model.TeacherWorkspaceLink
import com.example.util.DateTimeUtils
import com.example.util.ImportedStudentRow
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        fun generateServerCode(ownerUid: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(ownerUid.toByteArray(Charsets.UTF_8))
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val suffix = (0 until 6).joinToString("") { idx ->
                val v = digest[idx].toInt() and 0xFF
                alphabet[v % alphabet.length].toString()
            }
            return "SRV-$suffix"
        }
    }

    private fun requireSignedInUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private fun userRoot(workspaceUserId: String) = db.collection("users").document(workspaceUserId)

    private fun <T> Flow<T>.logFirestoreErrors(observerAuthUid: String, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == observerAuthUid) {
                handleFirestoreError(exceptionToLog, OperationType.LIST, path)
            }
            throw error
        }

    fun observeSettings(workspaceUserId: String): Flow<SchoolSettings> {
        val callerUid = auth.currentUser?.uid ?: ""
        val docPath = "users/$workspaceUserId/settings/school_config"
        return userRoot(workspaceUserId).collection("settings").document("school_config")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    SchoolSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: SchoolSettings()
            }
            .logFirestoreErrors(callerUid, docPath)
    }

    fun observeClasses(workspaceUserId: String): Flow<List<SchoolClass>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/classes"
        return userRoot(workspaceUserId).collection("classes")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SchoolClass::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.name.lowercase() }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeStudents(workspaceUserId: String): Flow<List<Student>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/students"
        return userRoot(workspaceUserId).collection("students")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Student::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.fullName.lowercase() }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeAttendance(workspaceUserId: String): Flow<List<AttendanceRecord>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/attendance"
        return userRoot(workspaceUserId).collection("attendance")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeHolidays(workspaceUserId: String): Flow<List<Holiday>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/holidays"
        return userRoot(workspaceUserId).collection("holidays")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Holiday::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.dateKey }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeDailyRecaps(workspaceUserId: String): Flow<List<DailyRecapSummary>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/daily_recaps"
        return userRoot(workspaceUserId).collection("daily_recaps")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    DailyRecapSummary::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.dateKey }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeMonthlyRecaps(workspaceUserId: String): Flow<List<MonthlyRecapSummary>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$workspaceUserId/monthly_recaps"
        return userRoot(workspaceUserId).collection("monthly_recaps")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MonthlyRecapSummary::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.monthKey }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeAuthorizedTeachers(ownerUserId: String): Flow<List<AuthorizedTeacher>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$ownerUserId/authorized_teachers"
        return userRoot(ownerUserId).collection("authorized_teachers")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AuthorizedTeacher::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.teacherEmail }
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observeMyAuthorizedMember(workspaceUserId: String, callerEmail: String): Flow<AuthorizedTeacher?> {
        val cleanEmail = callerEmail.trim().lowercase()
        val callerUid = auth.currentUser?.uid ?: ""
        if (workspaceUserId.isBlank() || cleanEmail.isBlank()) {
            return flowOf(null)
        }
        val path = "users/$workspaceUserId/authorized_teachers/$cleanEmail"
        return userRoot(workspaceUserId).collection("authorized_teachers").document(cleanEmail)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) return@map null
                snapshot.toObject(
                    AuthorizedTeacher::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .logFirestoreErrors(callerUid, path)
    }

    suspend fun ensureServerDirectory(ownerUserId: String, schoolName: String): Result<String> {
        val code = generateServerCode(ownerUserId)
        val path = "server_directory/$code"
        return try {
            val callerUid = requireSignedInUid()
            val cleanSchool = schoolName.trim().ifEmpty { "AbsenKu Sekolah" }.take(80)
            val docRef = db.collection("server_directory").document(code)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val sameName = snap.getString("schoolName") == cleanSchool
                val isActive = snap.getBoolean("active") == true
                if (!sameName || !isActive) {
                    docRef.update(
                        mapOf(
                            "schoolName" to cleanSchool,
                            "active" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } else if (callerUid == ownerUserId) {
                docRef.set(
                    mapOf(
                        "serverCode" to code,
                        "ownerUid" to ownerUserId,
                        "schoolName" to cleanSchool,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addAuthorizedTeacher(
        ownerUserId: String,
        ownerEmail: String,
        schoolName: String,
        teacherEmail: String,
        teacherName: String,
        role: String = "GURU"
    ): Result<String> {
        val cleanEmail = teacherEmail.trim().lowercase().take(128)
        val path = "users/$ownerUserId/authorized_teachers/$cleanEmail"
        return try {
            val callerUid = requireSignedInUid()
            val callerEmail = auth.currentUser?.email?.trim()?.lowercase().orEmpty()
            require(cleanEmail.matches(Regex("^[^/\\\\\\s]+@[^/\\\\\\s]+\\.[^/\\\\\\s]+$"))) {
                "Format email Google tidak valid."
            }
            val cleanOwnerEmail = ownerEmail.trim().lowercase().ifEmpty { "admin@sekolah.id" }.take(128)
            require(callerUid != ownerUserId || cleanEmail != cleanOwnerEmail) {
                "Email ini sudah menjadi Akun Server Utama."
            }
            require(callerUid == ownerUserId || cleanEmail != callerEmail) {
                "Anda tidak dapat mengubah peran akun Admin Anda sendiri."
            }
            val cleanName = teacherName.trim().ifEmpty { cleanEmail.substringBefore("@") }.take(80)
            val cleanRole = when (role.trim().uppercase()) {
                "ADMIN" -> "ADMIN"
                "OPERATOR" -> "OPERATOR"
                else -> "GURU"
            }
            val cleanSchool = schoolName.trim().ifEmpty { "AbsenKu Sekolah" }.take(80)

            val serverCode = ensureServerDirectory(ownerUserId, cleanSchool).getOrThrow()

            val teacherRef = userRoot(ownerUserId).collection("authorized_teachers").document(cleanEmail)
            if (teacherRef.get().await().exists()) {
                teacherRef.update(
                    mapOf(
                        "teacherName" to cleanName,
                        "role" to cleanRole,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                teacherRef.set(
                    mapOf(
                        "teacherEmail" to cleanEmail,
                        "teacherName" to cleanName,
                        "role" to cleanRole,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val linkRef = db.collection("teacher_links").document(cleanEmail)
            if (linkRef.get().await().exists()) {
                linkRef.update(
                    mapOf(
                        "ownerEmail" to cleanOwnerEmail,
                        "schoolName" to cleanSchool,
                        "serverCode" to serverCode,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                linkRef.set(
                    mapOf(
                        "teacherEmail" to cleanEmail,
                        "ownerUid" to ownerUserId,
                        "ownerEmail" to cleanOwnerEmail,
                        "schoolName" to cleanSchool,
                        "serverCode" to serverCode,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(serverCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeAuthorizedTeacher(ownerUserId: String, teacherEmail: String): Result<Unit> {
        val cleanEmail = teacherEmail.trim().lowercase()
        val path = "users/$ownerUserId/authorized_teachers/$cleanEmail"
        return try {
            val callerUid = requireSignedInUid()
            val callerEmail = auth.currentUser?.email?.trim()?.lowercase().orEmpty()
            require(cleanEmail.isNotBlank())
            require(callerUid == ownerUserId || cleanEmail != callerEmail) {
                "Gunakan tombol 'Putuskan dari Server Sekolah' untuk melepas perangkat ini."
            }
            userRoot(ownerUserId).collection("authorized_teachers").document(cleanEmail).delete().await()
            try {
                val linkDoc = db.collection("teacher_links").document(cleanEmail)
                val snap = linkDoc.get().await()
                if (snap.exists() && snap.getString("ownerUid") == ownerUserId) {
                    linkDoc.delete().await()
                }
            } catch (_: Exception) {
                // Ignore if link already removed or belongs to another server
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun lookupTeacherLink(teacherEmail: String): Result<TeacherWorkspaceLink?> {
        val cleanEmail = teacherEmail.trim().lowercase()
        val path = "teacher_links/$cleanEmail"
        return try {
            requireSignedInUid()
            if (cleanEmail.isEmpty()) return Result.success(null)
            val snap = db.collection("teacher_links").document(cleanEmail).get().await()
            if (!snap.exists()) return Result.success(null)
            val link = snap.toObject(
                TeacherWorkspaceLink::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (link != null && link.active && link.ownerUid.isNotBlank()) {
                val authSnap = userRoot(link.ownerUid)
                    .collection("authorized_teachers")
                    .document(cleanEmail)
                    .get()
                    .await()
                val authorized = authSnap.exists() && (authSnap.getBoolean("active") == true)
                Result.success(if (authorized) link else null)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Normal for uninvited personal accounts if doc doesn't exist or permission denied
            Result.success(null)
        }
    }

    suspend fun verifyTeacherAccess(serverOwnerUid: String, teacherEmail: String): Boolean? {
        val cleanEmail = teacherEmail.trim().lowercase()
        if (serverOwnerUid.isBlank() || cleanEmail.isBlank()) return false
        return try {
            val caller = auth.currentUser ?: return null
            if (caller.uid == serverOwnerUid) return true
            val snap = userRoot(serverOwnerUid)
                .collection("authorized_teachers")
                .document(cleanEmail)
                .get()
                .await()
            snap.exists() && (snap.getBoolean("active") == true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) false else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun joinServerByCode(rawCode: String, callerEmail: String): Result<ServerDirectoryEntry> {
        val normalized = rawCode.trim()
            .removePrefix("ABSENKU_SERVER:")
            .removePrefix("absenku_server:")
            .trim()
            .uppercase()
        val path = "server_directory/$normalized"
        return try {
            val callerUid = requireSignedInUid()
            require(normalized.matches(Regex("^SRV-[A-Z0-9]{2,16}$"))) {
                "Format Kode Server tidak valid. Contoh: SRV-AB12CD"
            }
            val snap = db.collection("server_directory").document(normalized).get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Kode Server '$normalized' tidak ditemukan."))
            }
            val entry = snap.toObject(
                ServerDirectoryEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Data server tidak terbaca."))

            if (!entry.active) {
                return Result.failure(IllegalStateException("Server sekolah ini sedang dinonaktifkan."))
            }
            if (entry.ownerUid == callerUid) {
                return Result.success(entry)
            }

            val cleanEmail = callerEmail.trim().lowercase()
            val authSnap = userRoot(entry.ownerUid)
                .collection("authorized_teachers")
                .document(cleanEmail)
                .get()
                .await()
            if (!authSnap.exists() || authSnap.getBoolean("active") != true) {
                return Result.failure(
                    IllegalStateException(
                        "Email Google Anda ($cleanEmail) belum didaftarkan oleh Akun Server Utama (${entry.schoolName}). Minta admin menambahkan email Anda terlebih dahulu."
                    )
                )
            }
            Result.success(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(userId: String, settings: SchoolSettings): Result<Unit> {
        val path = "users/$userId/settings/school_config"
        return try {
            requireSignedInUid()
            val cleanName = settings.schoolName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Nama sekolah tidak boleh kosong." }
            val startHour = settings.startHour.coerceIn(0, 23)
            val startMinute = settings.startMinute.coerceIn(0, 59)
            val tolerance = settings.lateToleranceMinutes.coerceIn(0, 180)
            val breakHour = settings.breakReturnHour.coerceIn(0, 23)
            val breakMinute = settings.breakReturnMinute.coerceIn(0, 59)
            val breakTolerance = settings.breakToleranceMinutes.coerceIn(0, 180)
            val faceThreshold = settings.faceMatchThreshold.coerceIn(30, 95)

            val docRef = userRoot(userId).collection("settings").document("school_config")
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "schoolName" to cleanName,
                        "startHour" to startHour,
                        "startMinute" to startMinute,
                        "lateToleranceMinutes" to tolerance,
                        "fridayHoliday" to settings.fridayHoliday,
                        "saturdayHoliday" to settings.saturdayHoliday,
                        "sundayHoliday" to settings.sundayHoliday,
                        "breakAttendanceEnabled" to settings.breakAttendanceEnabled,
                        "breakReturnHour" to breakHour,
                        "breakReturnMinute" to breakMinute,
                        "breakToleranceMinutes" to breakTolerance,
                        "faceIdEnabled" to settings.faceIdEnabled,
                        "faceMatchThreshold" to faceThreshold,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "schoolName" to cleanName,
                        "startHour" to startHour,
                        "startMinute" to startMinute,
                        "lateToleranceMinutes" to tolerance,
                        "fridayHoliday" to settings.fridayHoliday,
                        "saturdayHoliday" to settings.saturdayHoliday,
                        "sundayHoliday" to settings.sundayHoliday,
                        "breakAttendanceEnabled" to settings.breakAttendanceEnabled,
                        "breakReturnHour" to breakHour,
                        "breakReturnMinute" to breakMinute,
                        "breakToleranceMinutes" to breakTolerance,
                        "faceIdEnabled" to settings.faceIdEnabled,
                        "faceMatchThreshold" to faceThreshold,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveClass(userId: String, schoolClass: SchoolClass): Result<String> {
        val isNew = schoolClass.id.isBlank()
        val docId = if (isNew) "cls_${UUID.randomUUID().toString().replace("-", "").take(16)}" else schoolClass.id
        val path = "users/$userId/classes/$docId"
        return try {
            requireSignedInUid()
            val name = schoolClass.name.trim().take(40)
            val grade = schoolClass.gradeLevel.trim().ifEmpty { "-" }.take(20)
            val teacher = schoolClass.homeroomTeacher.trim().take(80)
            val wa = schoolClass.homeroomWhatsapp.trim().take(20)
            require(name.isNotEmpty()) { "Nama kelas wajib diisi." }
            require(teacher.isNotEmpty()) { "Nama wali kelas wajib diisi." }

            val docRef = userRoot(userId).collection("classes").document(docId)
            if (isNew) {
                docRef.set(
                    mapOf(
                        "name" to name,
                        "gradeLevel" to grade,
                        "homeroomTeacher" to teacher,
                        "homeroomWhatsapp" to wa,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name,
                        "gradeLevel" to grade,
                        "homeroomTeacher" to teacher,
                        "homeroomWhatsapp" to wa,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteClass(userId: String, classId: String): Result<Unit> {
        val path = "users/$userId/classes/$classId"
        return try {
            requireSignedInUid()
            require(classId.isNotBlank()) { "ID kelas tidak valid." }
            userRoot(userId).collection("classes").document(classId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudent(userId: String, student: Student): Result<String> {
        val isNew = student.id.isBlank()
        val docId = if (isNew) "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}" else student.id
        val path = "users/$userId/students/$docId"
        return try {
            requireSignedInUid()
            val nis = student.nis.trim().take(30)
            val fullName = student.fullName.trim().take(80)
            val classId = student.classId.trim().take(128)
            val className = student.className.trim().take(40)
            val rfidUid = student.rfidUid.trim().uppercase().replace(":", "").replace(" ", "").take(64)
            val qrCode = student.qrCode.trim().ifEmpty { "ABSENKU:$nis" }.take(128)
            val parentPhone = student.parentPhone.trim().take(20)
            val faceTemplate = student.faceTemplate.trim().take(4096)
            val facePhotoBase64 = student.facePhotoBase64.trim().take(24576)
            val faceEnrolledAt = if (faceTemplate.isNotBlank()) {
                student.faceEnrolledAt.trim().take(40)
            } else {
                ""
            }

            require(nis.isNotEmpty()) { "NIS wajib diisi." }
            require(fullName.isNotEmpty()) { "Nama siswa wajib diisi." }
            require(classId.isNotEmpty() && className.isNotEmpty()) { "Kelas wajib dipilih." }

            val docRef = userRoot(userId).collection("students").document(docId)
            if (isNew) {
                docRef.set(
                    mapOf(
                        "nis" to nis,
                        "fullName" to fullName,
                        "classId" to classId,
                        "className" to className,
                        "rfidUid" to rfidUid,
                        "qrCode" to qrCode,
                        "parentPhone" to parentPhone,
                        "faceTemplate" to faceTemplate,
                        "facePhotoBase64" to facePhotoBase64,
                        "faceEnrolledAt" to faceEnrolledAt,
                        "active" to student.active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "nis" to nis,
                        "fullName" to fullName,
                        "classId" to classId,
                        "className" to className,
                        "rfidUid" to rfidUid,
                        "qrCode" to qrCode,
                        "parentPhone" to parentPhone,
                        "faceTemplate" to faceTemplate,
                        "facePhotoBase64" to facePhotoBase64,
                        "faceEnrolledAt" to faceEnrolledAt,
                        "active" to student.active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudentFace(
        userId: String,
        studentId: String,
        faceTemplate: String,
        facePhotoBase64: String,
        faceEnrolledAt: String
    ): Result<Unit> {
        val path = "users/$userId/students/$studentId"
        return try {
            requireSignedInUid()
            require(studentId.isNotBlank()) { "ID siswa tidak valid." }
            userRoot(userId).collection("students").document(studentId).update(
                mapOf(
                    "faceTemplate" to faceTemplate.trim().take(4096),
                    "facePhotoBase64" to facePhotoBase64.trim().take(24576),
                    "faceEnrolledAt" to faceEnrolledAt.trim().take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(userId: String, studentId: String): Result<Unit> {
        val path = "users/$userId/students/$studentId"
        return try {
            requireSignedInUid()
            require(studentId.isNotBlank()) { "ID siswa tidak valid." }
            userRoot(userId).collection("students").document(studentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStudentsBatch(
        userId: String,
        rows: List<ImportedStudentRow>,
        existingClasses: List<SchoolClass>
    ): Result<Int> {
        val path = "users/$userId/students"
        return try {
            requireSignedInUid()
            if (rows.isEmpty()) return Result.success(0)

            val classMap = existingClasses.associateBy { it.name.trim().lowercase() }.toMutableMap()
            val preparedPayloads = mutableListOf<Map<String, Any>>()

            for (row in rows) {
                val nis = row.nis.trim().take(30)
                val fullName = row.fullName.trim().take(80)
                val className = row.className.trim().ifEmpty { "Umum" }.take(40)
                if (nis.isEmpty() || fullName.isEmpty()) continue

                val classKey = className.lowercase()
                val customTeacher = row.homeroomTeacher.trim().take(80).ifEmpty { "Wali Kelas $className" }
                val resolvedClass = classMap[classKey] ?: run {
                    val createdId = saveClass(
                        userId,
                        SchoolClass(
                            name = className,
                            gradeLevel = className.substringBefore(" ").take(20).ifEmpty { "-" },
                            homeroomTeacher = customTeacher,
                            homeroomWhatsapp = ""
                        )
                    ).getOrThrow()
                    val newCls = SchoolClass(
                        id = createdId,
                        name = className,
                        gradeLevel = className.substringBefore(" ").take(20).ifEmpty { "-" },
                        homeroomTeacher = customTeacher,
                        homeroomWhatsapp = ""
                    )
                    classMap[classKey] = newCls
                    newCls
                }

                val rfidUid = row.rfidUid.trim().uppercase().replace(":", "").replace(" ", "").take(64)
                val qrCode = row.qrCode.trim().ifEmpty { "ABSENKU:$nis" }.take(128)
                val parentPhone = row.parentPhone.trim().take(20)

                preparedPayloads.add(
                    mapOf(
                        "nis" to nis,
                        "fullName" to fullName,
                        "classId" to resolvedClass.id,
                        "className" to resolvedClass.name,
                        "rfidUid" to rfidUid,
                        "qrCode" to qrCode,
                        "parentPhone" to parentPhone,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            preparedPayloads.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { payload ->
                    val docId = "stu_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                    val docRef = userRoot(userId).collection("students").document(docId)
                    batch.set(docRef, payload)
                }
                batch.commit().await()
            }
            Result.success(preparedPayloads.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStudentsRfidBatch(
        userId: String,
        assignments: List<Pair<String, String>>
    ): Result<Int> {
        val path = "users/$userId/students"
        return try {
            requireSignedInUid()
            val cleaned = assignments.mapNotNull { (studentId, rawUid) ->
                val cleanId = studentId.trim()
                val cleanUid = rawUid.trim().uppercase().replace(":", "").replace("-", "").replace(" ", "").take(64)
                if (cleanId.isNotEmpty() && cleanUid.isNotEmpty()) cleanId to cleanUid else null
            }
            if (cleaned.isEmpty()) return Result.success(0)

            cleaned.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (studentId, uid) ->
                    val docRef = userRoot(userId).collection("students").document(studentId)
                    batch.update(
                        docRef,
                        mapOf(
                            "rfidUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(cleaned.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Collision-safe multi-phone check-in: checks Cloud Firestore first so simultaneous scans
     * from different teacher phones do not overwrite an already checked-in student, while merging
     * all distinct students into one unified school attendance collection & recap.
     * Returns null when newly saved, or the existing AttendanceRecord if already checked in on another phone.
     */
    suspend fun recordScanAttendanceIfAbsent(
        workspaceUserId: String,
        record: AttendanceRecord
    ): Result<AttendanceRecord?> {
        val sanitizedStudentId = record.studentId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docId = "${record.dateKey}_${sanitizedStudentId}".take(128)
        val path = "users/$workspaceUserId/attendance/$docId"
        return try {
            requireSignedInUid()
            val docRef = userRoot(workspaceUserId).collection("attendance").document(docId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null && !existing.status.equals(AttendanceStatus.ALFA.name, ignoreCase = true)) {
                    return Result.success(existing)
                }
            }
            docRef.set(
                mapOf(
                    "studentId" to record.studentId,
                    "studentName" to record.studentName.trim().take(80),
                    "nis" to record.nis.trim().take(30),
                    "classId" to record.classId.trim().take(128),
                    "className" to record.className.trim().take(40),
                    "dateKey" to record.dateKey,
                    "status" to record.status,
                    "scanMethod" to record.scanMethod,
                    "checkInTime" to record.checkInTime.trim().take(10),
                    "lateMinutes" to record.lateMinutes.coerceIn(0, 1440),
                    "notes" to record.notes.trim().take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Records after-break check-in without overwriting the morning status/time.
     * Returns null on success, or the existing AttendanceRecord if after-break is already recorded (unless forceOverwrite).
     */
    suspend fun recordAfterBreakAttendanceIfAbsent(
        workspaceUserId: String,
        student: Student,
        dateKey: String,
        status: AttendanceStatus,
        scanMethod: ScanMethod,
        checkInTime: String,
        lateMinutes: Int,
        notes: String = "",
        forceOverwrite: Boolean = false
    ): Result<AttendanceRecord?> {
        val sanitizedStudentId = student.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docId = "${dateKey}_${sanitizedStudentId}".take(128)
        val path = "users/$workspaceUserId/attendance/$docId"
        return try {
            requireSignedInUid()
            val cleanBreakStatus = if (status == AttendanceStatus.TERLAMBAT) {
                AttendanceStatus.TERLAMBAT.name
            } else {
                AttendanceStatus.HADIR.name
            }
            val cleanTime = checkInTime.trim().take(10)
            val cleanLate = if (cleanBreakStatus == AttendanceStatus.TERLAMBAT.name) {
                lateMinutes.coerceIn(0, 1440)
            } else {
                0
            }
            val docRef = userRoot(workspaceUserId).collection("attendance").document(docId)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (!forceOverwrite && existing != null && existing.hasAfterBreakCheckIn()) {
                    return Result.success(existing)
                }
                docRef.update(
                    mapOf(
                        "afterBreakCheckInTime" to cleanTime,
                        "afterBreakStatus" to cleanBreakStatus,
                        "afterBreakLateMinutes" to cleanLate,
                        "afterBreakScanMethod" to scanMethod.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(null)
            }

            val fallbackNotes = notes.trim().ifBlank { "Absen setelah istirahat" }.take(200)
            docRef.set(
                mapOf(
                    "studentId" to student.id,
                    "studentName" to student.fullName.trim().take(80),
                    "nis" to student.nis.trim().take(30),
                    "classId" to student.classId.trim().take(128),
                    "className" to student.className.trim().take(40),
                    "dateKey" to dateKey,
                    "status" to AttendanceStatus.HADIR.name,
                    "scanMethod" to scanMethod.name,
                    "checkInTime" to cleanTime,
                    "lateMinutes" to 0,
                    "notes" to fallbackNotes,
                    "afterBreakCheckInTime" to cleanTime,
                    "afterBreakStatus" to cleanBreakStatus,
                    "afterBreakLateMinutes" to cleanLate,
                    "afterBreakScanMethod" to scanMethod.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // Both Server Owner and Authorized Teachers can record attendance in workspaceUserId
    suspend fun recordAttendance(workspaceUserId: String, record: AttendanceRecord): Result<Unit> {
        val sanitizedStudentId = record.studentId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val docId = "${record.dateKey}_${sanitizedStudentId}".take(128)
        val path = "users/$workspaceUserId/attendance/$docId"
        return try {
            requireSignedInUid()
            val docRef = userRoot(workspaceUserId).collection("attendance").document(docId)
            val exists = docRef.get().await().exists()

            val cleanName = record.studentName.trim().take(80)
            val cleanNis = record.nis.trim().take(30)
            val cleanClassId = record.classId.trim().take(128)
            val cleanClassName = record.className.trim().take(40)
            val cleanTime = record.checkInTime.trim().take(10)
            val cleanLate = record.lateMinutes.coerceIn(0, 1440)
            val cleanNotes = record.notes.trim().take(200)

            if (exists) {
                docRef.update(
                    mapOf(
                        "studentName" to cleanName,
                        "nis" to cleanNis,
                        "classId" to cleanClassId,
                        "className" to cleanClassName,
                        "status" to record.status,
                        "scanMethod" to record.scanMethod,
                        "checkInTime" to cleanTime,
                        "lateMinutes" to cleanLate,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "studentId" to record.studentId,
                        "studentName" to cleanName,
                        "nis" to cleanNis,
                        "classId" to cleanClassId,
                        "className" to cleanClassName,
                        "dateKey" to record.dateKey,
                        "status" to record.status,
                        "scanMethod" to record.scanMethod,
                        "checkInTime" to cleanTime,
                        "lateMinutes" to cleanLate,
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendance(userId: String, attendanceId: String): Result<Unit> {
        val path = "users/$userId/attendance/$attendanceId"
        return try {
            requireSignedInUid()
            require(attendanceId.isNotBlank())
            userRoot(userId).collection("attendance").document(attendanceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks attendance for an entire class (or all students) in chunked Firestore batches.
     */
    suspend fun recordBatchAttendance(
        workspaceUserId: String,
        students: List<Student>,
        dateKey: String,
        status: AttendanceStatus,
        session: AttendanceSession = AttendanceSession.MORNING,
        lateMinutes: Int = 0,
        notes: String = ""
    ): Result<Int> {
        if (students.isEmpty()) return Result.success(0)
        val path = "users/$workspaceUserId/attendance"
        return try {
            requireSignedInUid()
            val existingDocs = userRoot(workspaceUserId)
                .collection("attendance")
                .whereEqualTo("dateKey", dateKey)
                .get()
                .await()
                .documents
                .associateBy { it.id }

            val isBreak = session == AttendanceSession.AFTER_BREAK &&
                (status == AttendanceStatus.HADIR || status == AttendanceStatus.TERLAMBAT)
            val nowTime = if (status == AttendanceStatus.ALFA || status == AttendanceStatus.SAKIT || status == AttendanceStatus.IZIN) {
                ""
            } else {
                DateTimeUtils.currentTimeString()
            }
            val cleanLate = if (status == AttendanceStatus.TERLAMBAT) lateMinutes.coerceIn(0, 1440) else 0
            val defaultNote = notes.trim().ifBlank {
                if (isBreak) "Absen kelas setelah istirahat" else "Absen 1 kelas (${status.label})"
            }.take(200)

            students.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { stu ->
                    val sanitizedId = stu.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    val docId = "${dateKey}_${sanitizedId}".take(128)
                    val docRef = userRoot(workspaceUserId).collection("attendance").document(docId)
                    val exists = existingDocs.containsKey(docId)
                    val cleanName = stu.fullName.trim().take(80)
                    val cleanNis = stu.nis.trim().take(30)
                    val cleanClassId = stu.classId.trim().take(128)
                    val cleanClassName = stu.className.trim().take(40)

                    if (isBreak) {
                        val breakTime = DateTimeUtils.currentTimeString()
                        val abStatus = if (status == AttendanceStatus.TERLAMBAT) AttendanceStatus.TERLAMBAT.name else AttendanceStatus.HADIR.name
                        if (exists) {
                            batch.update(
                                docRef,
                                mapOf(
                                    "studentName" to cleanName,
                                    "nis" to cleanNis,
                                    "classId" to cleanClassId,
                                    "className" to cleanClassName,
                                    "afterBreakCheckInTime" to breakTime,
                                    "afterBreakStatus" to abStatus,
                                    "afterBreakLateMinutes" to cleanLate,
                                    "afterBreakScanMethod" to ScanMethod.MANUAL.name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                docRef,
                                mapOf(
                                    "studentId" to stu.id,
                                    "studentName" to cleanName,
                                    "nis" to cleanNis,
                                    "classId" to cleanClassId,
                                    "className" to cleanClassName,
                                    "dateKey" to dateKey,
                                    "status" to AttendanceStatus.HADIR.name,
                                    "scanMethod" to ScanMethod.MANUAL.name,
                                    "checkInTime" to breakTime,
                                    "lateMinutes" to 0,
                                    "notes" to defaultNote,
                                    "afterBreakCheckInTime" to breakTime,
                                    "afterBreakStatus" to abStatus,
                                    "afterBreakLateMinutes" to cleanLate,
                                    "afterBreakScanMethod" to ScanMethod.MANUAL.name,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    } else {
                        if (exists) {
                            batch.update(
                                docRef,
                                mapOf(
                                    "studentName" to cleanName,
                                    "nis" to cleanNis,
                                    "classId" to cleanClassId,
                                    "className" to cleanClassName,
                                    "status" to status.name,
                                    "scanMethod" to ScanMethod.MANUAL.name,
                                    "checkInTime" to nowTime,
                                    "lateMinutes" to cleanLate,
                                    "notes" to defaultNote,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                docRef,
                                mapOf(
                                    "studentId" to stu.id,
                                    "studentName" to cleanName,
                                    "nis" to cleanNis,
                                    "classId" to cleanClassId,
                                    "className" to cleanClassName,
                                    "dateKey" to dateKey,
                                    "status" to status.name,
                                    "scanMethod" to ScanMethod.MANUAL.name,
                                    "checkInTime" to nowTime,
                                    "lateMinutes" to cleanLate,
                                    "notes" to defaultNote,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }
                batch.commit().await()
            }
            Result.success(students.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Wipes student records (and optionally attendance logs/recaps and classes) in chunked batches.
     */
    suspend fun formatStudentData(
        userId: String,
        clearAttendanceToo: Boolean = true,
        clearClassesToo: Boolean = false
    ): Result<Int> {
        val path = "users/$userId/students"
        return try {
            requireSignedInUid()
            val collectionsToWipe = buildList {
                add("students")
                if (clearAttendanceToo) {
                    add("attendance")
                    add("daily_recaps")
                    add("monthly_recaps")
                }
                if (clearClassesToo) {
                    add("classes")
                }
            }
            var totalDeleted = 0
            for (colName in collectionsToWipe) {
                val snap = userRoot(userId).collection(colName).get().await()
                val docs = snap.documents
                if (docs.isEmpty()) continue
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                    totalDeleted += chunk.size
                }
            }
            Result.success(totalDeleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveHoliday(userId: String, holiday: Holiday): Result<Unit> {
        val docId = holiday.dateKey.trim()
        val path = "users/$userId/holidays/$docId"
        return try {
            requireSignedInUid()
            val title = holiday.title.trim().take(80)
            require(title.isNotEmpty()) { "Judul hari libur wajib diisi." }
            require(docId.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))) {
                "Format tanggal tidak valid (YYYY-MM-DD)."
            }

            val docRef = userRoot(userId).collection("holidays").document(docId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "dateKey" to docId,
                        "title" to title,
                        "category" to holiday.category,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "dateKey" to docId,
                        "title" to title,
                        "category" to holiday.category,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(userId: String, holidayId: String): Result<Unit> {
        val path = "users/$userId/holidays/$holidayId"
        return try {
            requireSignedInUid()
            require(holidayId.isNotBlank())
            userRoot(userId).collection("holidays").document(holidayId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // Both Server Owner and Authorized Teachers update cloud recaps when recording attendance
    suspend fun saveDailyRecap(workspaceUserId: String, recap: DailyRecapSummary): Result<Unit> {
        val docId = recap.dateKey.trim()
        val path = "users/$workspaceUserId/daily_recaps/$docId"
        return try {
            requireSignedInUid()
            require(docId.matches(Regex("^20[0-9]{2}-[0-1][0-9]-[0-3][0-9]$"))) {
                "Format tanggal rekap harian tidak valid (YYYY-MM-DD)."
            }
            val totalStudents = recap.totalStudents.coerceAtLeast(0)
            val hadirCount = recap.hadirCount.coerceAtLeast(0)
            val terlambatCount = recap.terlambatCount.coerceAtLeast(0)
            val sakitCount = recap.sakitCount.coerceAtLeast(0)
            val izinCount = recap.izinCount.coerceAtLeast(0)
            val alfaCount = recap.alfaCount.coerceAtLeast(0)
            val totalLateMinutes = recap.totalLateMinutes.coerceAtLeast(0)
            val holidayTitle = recap.holidayTitle.trim().take(100)
            val attendanceRate = recap.attendanceRate.coerceIn(0, 100)

            val docRef = userRoot(workspaceUserId).collection("daily_recaps").document(docId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "totalStudents" to totalStudents,
                        "hadirCount" to hadirCount,
                        "terlambatCount" to terlambatCount,
                        "sakitCount" to sakitCount,
                        "izinCount" to izinCount,
                        "alfaCount" to alfaCount,
                        "totalLateMinutes" to totalLateMinutes,
                        "holidayTitle" to holidayTitle,
                        "attendanceRate" to attendanceRate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "dateKey" to docId,
                        "totalStudents" to totalStudents,
                        "hadirCount" to hadirCount,
                        "terlambatCount" to terlambatCount,
                        "sakitCount" to sakitCount,
                        "izinCount" to izinCount,
                        "alfaCount" to alfaCount,
                        "totalLateMinutes" to totalLateMinutes,
                        "holidayTitle" to holidayTitle,
                        "attendanceRate" to attendanceRate,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMonthlyRecap(workspaceUserId: String, recap: MonthlyRecapSummary): Result<Unit> {
        val docId = recap.monthKey.trim()
        val path = "users/$workspaceUserId/monthly_recaps/$docId"
        return try {
            requireSignedInUid()
            require(docId.matches(Regex("^20[0-9]{2}-[0-1][0-9]$"))) {
                "Format bulan rekap tidak valid (YYYY-MM)."
            }
            val effectiveDays = recap.effectiveDays.coerceIn(0, 31)
            val totalStudents = recap.totalStudents.coerceAtLeast(0)
            val hadirCount = recap.hadirCount.coerceAtLeast(0)
            val terlambatCount = recap.terlambatCount.coerceAtLeast(0)
            val sakitCount = recap.sakitCount.coerceAtLeast(0)
            val izinCount = recap.izinCount.coerceAtLeast(0)
            val alfaCount = recap.alfaCount.coerceAtLeast(0)
            val totalLateMinutes = recap.totalLateMinutes.coerceAtLeast(0)
            val attendanceRate = recap.attendanceRate.coerceIn(0, 100)

            val docRef = userRoot(workspaceUserId).collection("monthly_recaps").document(docId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "effectiveDays" to effectiveDays,
                        "totalStudents" to totalStudents,
                        "hadirCount" to hadirCount,
                        "terlambatCount" to terlambatCount,
                        "sakitCount" to sakitCount,
                        "izinCount" to izinCount,
                        "alfaCount" to alfaCount,
                        "totalLateMinutes" to totalLateMinutes,
                        "attendanceRate" to attendanceRate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "monthKey" to docId,
                        "effectiveDays" to effectiveDays,
                        "totalStudents" to totalStudents,
                        "hadirCount" to hadirCount,
                        "terlambatCount" to terlambatCount,
                        "sakitCount" to sakitCount,
                        "izinCount" to izinCount,
                        "alfaCount" to alfaCount,
                        "totalLateMinutes" to totalLateMinutes,
                        "attendanceRate" to attendanceRate,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterTemplate(userId: String): Result<Unit> {
        val path = "users/$userId/seed"
        return try {
            requireSignedInUid()
            val cls1Id = saveClass(
                userId,
                SchoolClass(
                    name = "X IPA 1",
                    gradeLevel = "X",
                    homeroomTeacher = "Ibu Siti Rahayu, S.Pd",
                    homeroomWhatsapp = "6281234567890"
                )
            ).getOrThrow()

            val cls2Id = saveClass(
                userId,
                SchoolClass(
                    name = "XI RPL 2",
                    gradeLevel = "XI",
                    homeroomTeacher = "Bpk. Budi Santoso, M.Kom",
                    homeroomWhatsapp = "6285678901234"
                )
            ).getOrThrow()

            val sampleStudents = listOf(
                Student(
                    nis = "2026001",
                    fullName = "Ahmad Fauzi",
                    classId = cls1Id,
                    className = "X IPA 1",
                    rfidUid = "04A1B2C301",
                    qrCode = "ABSENKU:2026001",
                    parentPhone = "628111222001"
                ),
                Student(
                    nis = "2026002",
                    fullName = "Nadia Putri Pratama",
                    classId = cls1Id,
                    className = "X IPA 1",
                    rfidUid = "04A1B2C302",
                    qrCode = "ABSENKU:2026002",
                    parentPhone = "628111222002"
                ),
                Student(
                    nis = "2026003",
                    fullName = "Rizky Ramadhan",
                    classId = cls1Id,
                    className = "X IPA 1",
                    rfidUid = "04A1B2C303",
                    qrCode = "ABSENKU:2026003",
                    parentPhone = "628111222003"
                ),
                Student(
                    nis = "2026004",
                    fullName = "Citra Dewi Lestari",
                    classId = cls2Id,
                    className = "XI RPL 2",
                    rfidUid = "04A1B2C304",
                    qrCode = "ABSENKU:2026004",
                    parentPhone = "628111222004"
                )
            )
            sampleStudents.forEach { stu ->
                saveStudent(userId, stu).getOrThrow()
            }

            saveSettings(userId, SchoolSettings()).getOrThrow()
            saveHoliday(
                userId,
                Holiday(
                    dateKey = "2026-12-25",
                    title = "Hari Raya Natal",
                    category = HolidayCategory.NASIONAL.name
                )
            ).getOrThrow()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observePcServerConfig(ownerUserId: String): Flow<PcServerCloudConfig?> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$ownerUserId/pc_config/primary"
        return userRoot(ownerUserId).collection("pc_config").document("primary")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) return@map null
                snapshot.toObject(
                    PcServerCloudConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .logFirestoreErrors(callerUid, path)
    }

    fun observePcServerConfigs(ownerUserId: String): Flow<List<PcServerCloudConfig>> {
        val callerUid = auth.currentUser?.uid ?: ""
        val path = "users/$ownerUserId/pc_config"
        return userRoot(ownerUserId).collection("pc_config")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        PcServerCloudConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .logFirestoreErrors(callerUid, path)
    }

    suspend fun savePcServerConfig(
        ownerUserId: String,
        endpointUrl: String,
        apiKey: String,
        serverName: String,
        connectedByEmail: String,
        connectedAt: String,
        configId: String = "primary"
    ): Result<Unit> {
        val safeDocId = configId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(128)
            .ifEmpty { "primary" }
        val path = "users/$ownerUserId/pc_config/$safeDocId"
        return try {
            requireSignedInUid()
            val cleanUrl = endpointUrl.trim().take(300)
            val cleanKey = apiKey.trim().take(128)
            val cleanName = serverName.trim().take(80)
            val cleanEmail = connectedByEmail.trim().lowercase().take(128)
            val cleanTime = connectedAt.trim().take(40)
            val docRef = userRoot(ownerUserId).collection("pc_config").document(safeDocId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "endpointUrl" to cleanUrl,
                        "apiKey" to cleanKey,
                        "serverName" to cleanName,
                        "enabled" to cleanUrl.isNotEmpty(),
                        "connectedByEmail" to cleanEmail,
                        "connectedAt" to cleanTime,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "endpointUrl" to cleanUrl,
                        "apiKey" to cleanKey,
                        "serverName" to cleanName,
                        "enabled" to cleanUrl.isNotEmpty(),
                        "connectedByEmail" to cleanEmail,
                        "connectedAt" to cleanTime,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearPcServerConfig(
        ownerUserId: String,
        disconnectedByEmail: String,
        configId: String? = null
    ): Result<Unit> {
        val path = if (configId.isNullOrBlank()) {
            "users/$ownerUserId/pc_config"
        } else {
            "users/$ownerUserId/pc_config/$configId"
        }
        return try {
            requireSignedInUid()
            val cleanEmail = disconnectedByEmail.trim().lowercase().take(128)
            val colRef = userRoot(ownerUserId).collection("pc_config")
            if (configId.isNullOrBlank()) {
                val docs = colRef.get().await().documents
                if (docs.isNotEmpty()) {
                    val batch = db.batch()
                    docs.forEach { doc ->
                        batch.update(
                            doc.reference,
                            mapOf(
                                "endpointUrl" to "",
                                "apiKey" to "",
                                "serverName" to "",
                                "enabled" to false,
                                "connectedByEmail" to cleanEmail,
                                "connectedAt" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            } else {
                val safeDocId = configId.trim()
                    .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    .take(128)
                    .ifEmpty { "primary" }
                val docRef = colRef.document(safeDocId)
                val snap = docRef.get().await()
                if (snap.exists()) {
                    docRef.update(
                        mapOf(
                            "endpointUrl" to "",
                            "apiKey" to "",
                            "serverName" to "",
                            "enabled" to false,
                            "connectedByEmail" to cleanEmail,
                            "connectedAt" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
