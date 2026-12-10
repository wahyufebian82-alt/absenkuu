package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.LanServerStatus
import com.example.data.model.ScanMethod
import com.example.data.model.ServerPreferences
import com.example.data.model.Student
import com.example.ui.components.CameraQrCaptureDialog
import com.example.ui.components.StatTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentColor
import com.example.ui.theme.StatusHolidayBg
import com.example.ui.theme.StatusHolidayColor
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateColor
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.theme.StatusSickBg
import com.example.ui.theme.StatusSickColor
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.SchoolDashboardData
import com.example.util.DashboardFilterHelper
import com.example.util.DateTimeUtils
import com.example.util.FaceRecognitionHelper
import com.example.util.PcPairingUtils
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    data: SchoolDashboardData,
    lanServerStatus: LanServerStatus,
    serverPreferences: ServerPreferences,
    isAdmin: Boolean = true,
    viewModel: AttendanceViewModel,
    onNavigateToDirectory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { DateTimeUtils.todayDateKey() }
    var selectedDateKey by rememberSaveable { mutableStateOf(today) }
    var statusFilter by remember { mutableStateOf<AttendanceStatus?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingStudentPair by remember { mutableStateOf<Pair<Student, AttendanceRecord?>?>(null) }

    val stats = remember(data, selectedDateKey) { viewModel.computeDailyStats(data, selectedDateKey) }
    val activeStudents = remember(data.students) {
        data.students.filter { it.active }
    }
    val recordsByStudent = remember(data.attendance, selectedDateKey) {
        data.attendance.filter { it.dateKey == selectedDateKey }.associateBy { it.studentId }
    }
    val attendedTodayCount = remember(activeStudents, recordsByStudent) {
        activeStudents.count { recordsByStudent[it.id] != null }
    }
    val orderedStudents = remember(activeStudents, recordsByStudent, statusFilter, stats.holidayTitle) {
        DashboardFilterHelper.filterDashboardStudents(
            activeStudents = activeStudents,
            recordsByStudent = recordsByStudent,
            statusFilter = statusFilter,
            holidayTitle = stats.holidayTitle
        )
    }

    val context = LocalContext.current
    var showQuickPcQrDialog by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val initialMillis = remember(selectedDateKey) {
            DateTimeUtils.dateKeyToUtcMillis(selectedDateKey) ?: System.currentTimeMillis()
        }
        val todayUtcMillis = remember(today) {
            DateTimeUtils.dateKeyToUtcMillis(today) ?: Long.MAX_VALUE
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = initialMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= todayUtcMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = DateTimeUtils.utcMillisToDateKey(millis)
                            selectedDateKey = if (picked > today) today else picked
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    editingStudentPair?.let { (student, existingRecord) ->
        DashboardEditStatusDialog(
            student = student,
            dateKey = selectedDateKey,
            existing = existingRecord,
            onDismiss = { editingStudentPair = null },
            onSave = { status, lateMinutes, notes ->
                viewModel.recordManualStatus(
                    student = student,
                    dateKey = selectedDateKey,
                    status = status,
                    notes = notes,
                    customLateMinutes = lateMinutes
                )
                editingStudentPair = null
            }
        )
    }

    if (showQuickPcQrDialog) {
        CameraQrCaptureDialog(
            title = "Hubungkan Server PC (1x Scan)",
            hint = "Arahkan kamera ke Kode QR di Aplikasi Desktop Server PC / Browser PC. Sekali scan langsung tersimpan selamanya.",
            onValidateError = { raw ->
                val parsed = PcPairingUtils.parseQrPayload(raw)
                if (parsed.errorMessage != null || parsed.endpointUrl.isBlank()) {
                    parsed.errorMessage ?: "QR Server PC tidak valid."
                } else {
                    null
                }
            },
            onResult = { raw ->
                showQuickPcQrDialog = false
                val (ok, msg) = viewModel.connectPcServerFromQr(raw)
                Toast.makeText(context, msg, if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
            },
            onDismiss = { showQuickPcQrDialog = false }
        )
    }

    val attendancePercent = remember(stats) {
        if (stats.totalStudents <= 0) 0
        else ((stats.totalPresentOrLate.toFloat() / stats.totalStudents.toFloat()) * 100f).roundToInt()
            .coerceIn(0, 100)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean Minimalist Hero Summary Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.secondary
                            )
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.size(42.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_art),
                                contentDescription = "Logo Sekolah",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = data.settings.schoolName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Masuk ${DateTimeUtils.formatScheduleTime(data.settings.startHour, data.settings.startMinute)} • Batas ${DateTimeUtils.formatDeadlineTime(data.settings)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .widthIn(max = 138.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onNavigateToSettings() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (lanServerStatus.running) Icons.Default.Computer else Icons.Default.CloudDone,
                                    contentDescription = "Status server sinkronisasi",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = when {
                                        !isAdmin -> "Guru"
                                        lanServerStatus.running -> "Cloud+LAN"
                                        else -> viewModel.serverCode
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (stats.holidayTitle != null) {
                                    "Hari Libur Sekolah"
                                } else {
                                    "Kehadiran: ${stats.totalPresentOrLate}/${stats.totalStudents} siswa"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            Text(
                                text = if (stats.holidayTitle != null) "-" else "$attendancePercent%",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        if (stats.totalStudents > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    (stats.totalPresentOrLate.toFloat() / stats.totalStudents.toFloat())
                                        .coerceIn(0f, 1f)
                                },
                                color = Color.White,
                                trackColor = Color.White.copy(alpha = 0.24f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }

        // Previous Days Date Selector
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { selectedDateKey = DateTimeUtils.shiftDateKey(selectedDateKey, -1) },
                            modifier = Modifier.testTag("dashboard_prev_date_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Lihat hari sebelumnya"
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showDatePicker = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("dashboard_date_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Pilih tanggal",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = DateTimeUtils.formatDateLong(selectedDateKey),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (selectedDateKey == today) {
                                        "Hari Ini • Ketuk ganti tanggal"
                                    } else {
                                        "Riwayat • Ketuk ganti tanggal"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            enabled = selectedDateKey < today,
                            onClick = {
                                val next = DateTimeUtils.shiftDateKey(selectedDateKey, 1)
                                selectedDateKey = if (next > today) today else next
                            },
                            modifier = Modifier.testTag("dashboard_next_date_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Hari berikutnya"
                            )
                        }
                    }

                    if (selectedDateKey != today) {
                        TextButton(
                            onClick = { selectedDateKey = today },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("dashboard_today_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Today,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Kembali ke Hari Ini",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Holiday Notice Banner
        if (stats.holidayTitle != null) {
            item {
                Surface(
                    color = StatusHolidayBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.EventBusy,
                            contentDescription = null,
                            tint = StatusHolidayColor
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hari Libur Siswa",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusHolidayColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stats.holidayTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Compact 1-tap PC QR pairing strip when unlinked
        if (isAdmin && (!serverPreferences.pcClientEnabled || serverPreferences.pcServerUrl.isBlank())) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Computer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Hubungkan ke Server PC",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { showQuickPcQrDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("dashboard_connect_pc_qr_button")
                        ) {
                            Text("Scan QR PC", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }

        // Empty state setup card if no students yet
        if (data.students.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isAdmin) {
                            Text(
                                text = "Siapkan Data Kelas & Siswa",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Tambahkan kelas, nomor WA wali kelas, serta siswa dengan kartu RFID/NFC dan QR Code untuk mulai absensi real-time.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onNavigateToDirectory,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("setup_directory_button")
                                ) {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Tambah Siswa", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.seedStarterTemplate() },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("seed_template_button")
                                ) {
                                    Text("Muat Contoh Data", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else {
                            Text(
                                text = "Menunggu Data Siswa dari Akun Server Utama",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Akun Google Anda sudah terhubung ke Server ${viewModel.serverCode}. Data kelas dan siswa akan muncul otomatis setelah ditambahkan oleh Akun Server Utama.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // KPI Grid (clickable to filter status, including Alfa)
        item {
            val totalActive = stats.totalStudents.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        label = "Hadir Tepat",
                        value = stats.hadirCount.toString(),
                        accentColor = StatusPresentColor,
                        containerColor = StatusPresentBg,
                        icon = Icons.Default.CheckCircle,
                        subtitle = if (stats.totalStudents > 0) "${(stats.hadirCount * 100) / totalActive}% siswa" else "Ketuk filter",
                        selected = statusFilter == AttendanceStatus.HADIR,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                statusFilter = if (statusFilter == AttendanceStatus.HADIR) null else AttendanceStatus.HADIR
                            }
                            .testTag("kpi_hadir_tile")
                    )
                    StatTile(
                        label = "Terlambat",
                        value = stats.terlambatCount.toString(),
                        accentColor = StatusLateColor,
                        containerColor = StatusLateBg,
                        icon = Icons.Default.Schedule,
                        subtitle = if (stats.totalStudents > 0) "${(stats.terlambatCount * 100) / totalActive}% siswa" else "Ketuk filter",
                        selected = statusFilter == AttendanceStatus.TERLAMBAT,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                statusFilter = if (statusFilter == AttendanceStatus.TERLAMBAT) null else AttendanceStatus.TERLAMBAT
                            }
                            .testTag("kpi_terlambat_tile")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val sickPermitTotal = stats.sakitCount + stats.izinCount
                    StatTile(
                        label = "Sakit / Izin",
                        value = sickPermitTotal.toString(),
                        accentColor = StatusSickColor,
                        containerColor = StatusSickBg,
                        icon = Icons.Default.MedicalServices,
                        subtitle = "Sakit ${stats.sakitCount} • Izin ${stats.izinCount}",
                        selected = statusFilter == AttendanceStatus.SAKIT,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                statusFilter = if (statusFilter == AttendanceStatus.SAKIT) null else AttendanceStatus.SAKIT
                            }
                            .testTag("kpi_sakit_izin_tile")
                    )
                    StatTile(
                        label = if (stats.holidayTitle != null) "Libur" else "Alfa",
                        value = if (stats.holidayTitle != null) "-" else stats.alfaCount.toString(),
                        accentColor = if (stats.holidayTitle != null) StatusHolidayColor else StatusAbsentColor,
                        containerColor = if (stats.holidayTitle != null) StatusHolidayBg else StatusAbsentBg,
                        icon = if (stats.holidayTitle != null) Icons.Default.EventBusy else Icons.Default.PersonOff,
                        subtitle = if (stats.holidayTitle != null) "Hari libur siswa" else "Belum ada absen",
                        selected = statusFilter == AttendanceStatus.ALFA && stats.holidayTitle == null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                if (stats.holidayTitle == null) {
                                    statusFilter = if (statusFilter == AttendanceStatus.ALFA) null else AttendanceStatus.ALFA
                                }
                            }
                            .testTag("kpi_alfa_tile")
                    )
                }
            }
        }

        // Student Attendance Feed Header + Status Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedDateKey == today) {
                            "Siswa Sudah Absen Hari Ini"
                        } else {
                            "Siswa Sudah Absen • ${DateTimeUtils.formatShortDay(selectedDateKey)}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${orderedStudents.size} siswa",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (activeStudents.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null },
                            label = { Text("Sudah Absen ($attendedTodayCount)", maxLines = 1) },
                            modifier = Modifier.testTag("dashboard_filter_all")
                        )
                        FilterChip(
                            selected = statusFilter == AttendanceStatus.HADIR,
                            onClick = {
                                statusFilter = if (statusFilter == AttendanceStatus.HADIR) null else AttendanceStatus.HADIR
                            },
                            label = { Text("Hadir (${stats.hadirCount})", maxLines = 1) },
                            modifier = Modifier.testTag("dashboard_filter_hadir")
                        )
                        FilterChip(
                            selected = statusFilter == AttendanceStatus.TERLAMBAT,
                            onClick = {
                                statusFilter = if (statusFilter == AttendanceStatus.TERLAMBAT) null else AttendanceStatus.TERLAMBAT
                            },
                            label = { Text("Telat (${stats.terlambatCount})", maxLines = 1) },
                            modifier = Modifier.testTag("dashboard_filter_terlambat")
                        )
                        FilterChip(
                            selected = statusFilter == AttendanceStatus.SAKIT,
                            onClick = {
                                statusFilter = if (statusFilter == AttendanceStatus.SAKIT) null else AttendanceStatus.SAKIT
                            },
                            label = { Text("Sakit/Izin (${stats.sakitCount + stats.izinCount})", maxLines = 1) },
                            modifier = Modifier.testTag("dashboard_filter_sakit_izin")
                        )
                        FilterChip(
                            selected = statusFilter == AttendanceStatus.ALFA,
                            onClick = {
                                statusFilter = if (statusFilter == AttendanceStatus.ALFA) null else AttendanceStatus.ALFA
                            },
                            label = { Text("Alfa (${stats.alfaCount})", maxLines = 1) },
                            modifier = Modifier.testTag("dashboard_filter_alfa")
                        )
                    }
                }
            }
        }

        if (orderedStudents.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (statusFilter == AttendanceStatus.ALFA) Icons.Default.PersonOff else Icons.Default.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when {
                                activeStudents.isEmpty() -> "Belum ada data siswa aktif"
                                statusFilter == null -> "Belum ada siswa yang absen pada ${DateTimeUtils.formatShortDay(selectedDateKey)}"
                                else -> "Tidak ada siswa pada kategori filter ini"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                activeStudents.isEmpty() -> "Tambahkan siswa terlebih dahulu di tab Data."
                                statusFilter == null -> "Status siswa muncul otomatis setelah scan RFID/QR atau Absen 1 Kelas. Ketuk chip Alfa untuk melihat yang belum absen."
                                else -> "Ketuk chip Sudah Absen untuk melihat semua siswa yang sudah absen pada ${DateTimeUtils.formatShortDay(selectedDateKey)}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(orderedStudents, key = { it.id }) { student ->
                val rec = recordsByStudent[student.id]
                StudentDashboardAttendanceRow(
                    student = student,
                    record = rec,
                    isHoliday = stats.holidayTitle != null,
                    onClick = { editingStudentPair = student to rec }
                )
            }
        }
    }
}

@Composable
private fun StudentDashboardAttendanceRow(
    student: Student,
    record: AttendanceRecord?,
    isHoliday: Boolean,
    onClick: () -> Unit
) {
    val effectiveStatus = when {
        record != null -> record.statusEnum()
        isHoliday -> null
        else -> AttendanceStatus.ALFA
    }
    val faceThumb = remember(student.facePhotoBase64) {
        FaceRecognitionHelper.decodeBase64Thumbnail(student.facePhotoBase64)?.asImageBitmap()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = when (effectiveStatus) {
                    AttendanceStatus.ALFA -> StatusAbsentBg
                    null -> StatusHolidayBg
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                shape = CircleShape,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
            ) {
                if (faceThumb != null) {
                    Image(
                        bitmap = faceThumb,
                        contentDescription = "Foto wajah ${student.fullName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                effectiveStatus == AttendanceStatus.ALFA -> Icons.Default.PersonOff
                                effectiveStatus == null -> Icons.Default.EventBusy
                                record != null && record.methodEnum() == ScanMethod.RFID -> Icons.Default.Nfc
                                record != null && record.methodEnum() == ScanMethod.QR -> Icons.Default.QrCodeScanner
                                else -> Icons.Default.Schedule
                            },
                            contentDescription = effectiveStatus?.label ?: "Libur",
                            tint = when (effectiveStatus) {
                                AttendanceStatus.ALFA -> StatusAbsentColor
                                null -> StatusHolidayColor
                                else -> MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = student.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "NIS ${student.nis} • ${student.className}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val checkInSummary = when {
                    record != null -> buildString {
                        append(record.methodEnum().label)
                        if (record.checkInTime.isNotBlank()) {
                            append(" • ${record.checkInTime}")
                        }
                    }
                    !isHoliday -> "Belum ada absen (Alfa)"
                    else -> "Hari Libur"
                }
                Text(
                    text = checkInSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (record == null && !isHoliday) {
                        StatusAbsentColor.copy(alpha = 0.85f)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (record != null && record.hasAfterBreakCheckIn()) {
                    val brLabel = record.afterBreakStatusEnum()?.label ?: "Hadir"
                    Text(
                        text = "Istirahat: ${record.afterBreakCheckInTime} ($brLabel)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (record != null && record.notes.isNotBlank()) {
                    Text(
                        text = record.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (effectiveStatus != null) {
                    StatusBadge(status = effectiveStatus, lateMinutes = record?.lateMinutes ?: 0)
                } else {
                    Surface(color = StatusHolidayBg, shape = RoundedCornerShape(999.dp)) {
                        Text(
                            text = "Libur",
                            color = StatusHolidayColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Ubah status",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardEditStatusDialog(
    student: Student,
    dateKey: String,
    existing: AttendanceRecord?,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, Int?, String) -> Unit
) {
    var selectedStatus by remember {
        mutableStateOf(existing?.statusEnum() ?: AttendanceStatus.HADIR)
    }
    var lateMinsText by remember {
        mutableStateOf((existing?.lateMinutes ?: 10).toString())
    }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Status Absen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${student.fullName} (${DateTimeUtils.formatShortDay(dateKey)})",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AttendanceStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label, maxLines = 1) }
                        )
                    }
                }
                if (selectedStatus == AttendanceStatus.TERLAMBAT) {
                    OutlinedTextField(
                        value = lateMinsText,
                        onValueChange = { lateMinsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Keterlambatan (Menit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan (Opsional)") },
                    placeholder = { Text("Contoh: Surat izin orang tua / sakit") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = if (selectedStatus == AttendanceStatus.TERLAMBAT) {
                        lateMinsText.toIntOrNull() ?: 10
                    } else null
                    onSave(selectedStatus, mins, notes.trim())
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
