package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.DailyRecapSummary
import com.example.data.model.MonthlyRecapSummary
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.data.model.StudentRecapRow
import com.example.ui.components.ClassBulkAttendanceDialog
import com.example.ui.components.StatusBadge
import com.example.ui.components.WhatsAppRecapDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAbsentColor
import com.example.ui.theme.StatusHolidayBg
import com.example.ui.theme.StatusHolidayColor
import com.example.ui.theme.StatusLateColor
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.theme.StatusSickColor
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.SchoolDashboardData
import com.example.util.CsvExporter
import com.example.util.DateTimeUtils
import com.example.util.ExcelRecapExporter

private data class PendingExcelExport(
    val fileName: String,
    val title: String,
    val description: String,
    val excelBytes: ByteArray,
    val csvFallback: String
)

@Composable
fun RecapScreen(
    data: SchoolDashboardData,
    isAdmin: Boolean = true,
    viewModel: AttendanceViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPeriod by remember { mutableIntStateOf(0) } // 0=Harian, 1=Mingguan, 2=Bulanan
    var selectedClassId by remember { mutableStateOf<String?>(null) }

    var dailyDateKey by remember { mutableStateOf(DateTimeUtils.todayDateKey()) }
    var weekAnchorKey by remember { mutableStateOf(DateTimeUtils.todayDateKey()) }
    val initialYm = remember { DateTimeUtils.currentYearAndMonth() }
    var selectedYear by remember { mutableIntStateOf(initialYm.first) }
    var selectedMonth by remember { mutableIntStateOf(initialYm.second) }

    var showWhatsAppDialog by remember { mutableStateOf(false) }
    var showBulkClassDialog by remember { mutableStateOf(false) }
    var showCloudArchiveDialog by remember { mutableStateOf(false) }
    var editingStudentPair by remember { mutableStateOf<Pair<Student, AttendanceRecord?>?>(null) }
    var pendingExcelExport by remember { mutableStateOf<PendingExcelExport?>(null) }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val export = pendingExcelExport
        if (uri != null && export != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(export.excelBytes)
                }
                Toast.makeText(
                    context,
                    "File Excel (${export.fileName}) berhasil disimpan!",
                    Toast.LENGTH_LONG
                ).show()
                pendingExcelExport = null
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan Excel: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    pendingExcelExport?.let { export ->
        AlertDialog(
            onDismissRequest = { pendingExcelExport = null },
            title = { Text("Ekspor Rekap Data Excel (.xlsx)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = export.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = export.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = StatusPresentBg.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nama file: ${export.fileName}",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusPresentColor,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Button(
                        onClick = { saveExcelLauncher.launch(export.fileName) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_excel_file_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan File Excel (.xlsx)")
                    }
                    OutlinedButton(
                        onClick = {
                            ExcelRecapExporter.shareExcelFile(context, export.fileName, export.excelBytes)
                            pendingExcelExport = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_excel_file_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Bagikan Excel (.xlsx) ke WA / Drive")
                    }
                    TextButton(
                        onClick = {
                            CsvExporter.shareCsvText(context, export.title, export.csvFallback)
                            pendingExcelExport = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Bagikan Sebagai Teks CSV")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingExcelExport = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showCloudArchiveDialog) {
        CloudRecapArchiveDialog(
            dailyRecaps = data.dailyRecaps,
            monthlyRecaps = data.monthlyRecaps,
            onSyncNow = {
                viewModel.syncRecapToCloud(dailyDateKey, manualTrigger = true)
            },
            onDismiss = { showCloudArchiveDialog = false }
        )
    }

    if (showWhatsAppDialog) {
        WhatsAppRecapDialog(
            dateKey = dailyDateKey,
            settings = data.settings,
            classes = data.classes,
            initialClassId = selectedClassId,
            students = data.students,
            records = data.attendance,
            holidays = data.holidays,
            onDismiss = { showWhatsAppDialog = false }
        )
    }

    if (showBulkClassDialog) {
        ClassBulkAttendanceDialog(
            dateKey = dailyDateKey,
            classes = data.classes,
            students = data.students,
            initialClassId = selectedClassId,
            breakEnabled = data.settings.breakAttendanceEnabled,
            onConfirm = { classIdOrAll, status, session ->
                viewModel.recordClassBulkStatus(
                    classIdOrAll = classIdOrAll,
                    dateKey = dailyDateKey,
                    status = status,
                    session = session
                )
                showBulkClassDialog = false
            },
            onDismiss = { showBulkClassDialog = false }
        )
    }

    editingStudentPair?.let { (student, existingRecord) ->
        EditDailyStatusDialog(
            student = student,
            dateKey = dailyDateKey,
            existing = existingRecord,
            onDismiss = { editingStudentPair = null },
            onSave = { status, lateMinutes, notes ->
                viewModel.recordManualStatus(
                    student = student,
                    dateKey = dailyDateKey,
                    status = status,
                    notes = notes,
                    customLateMinutes = lateMinutes
                )
                editingStudentPair = null
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val periods = listOf("Harian", "Mingguan", "Bulanan")
            periods.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedPeriod == idx,
                    onClick = { selectedPeriod = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = periods.size),
                    modifier = Modifier.testTag("recap_period_$idx")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Cloud Recap Sync Banner
        Surface(
            color = StatusPresentBg.copy(alpha = 0.72f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showCloudArchiveDialog = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = StatusPresentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val todayStr = remember { DateTimeUtils.todayDateKey() }
                        val todayRecordsCount = remember(data.attendance, todayStr) {
                            data.attendance.count { it.dateKey == todayStr }
                        }
                        Text(
                            text = "Rekap Gabungan Multi-HP (Cloud)",
                            style = MaterialTheme.typography.labelLarge,
                            color = StatusPresentColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$todayRecordsCount absen hari ini • ${data.dailyRecaps.size} arsip harian",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(
                    onClick = { viewModel.syncRecapToCloud(dailyDateKey, manualTrigger = true) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.testTag("sync_cloud_recap_button")
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sinkron", maxLines = 1, softWrap = false)
                }
            }
        }

        // Class Filter Chips
        ClassFilterStrip(
            classes = data.classes,
            selectedClassId = selectedClassId,
            onSelectClass = { selectedClassId = it }
        )

        when (selectedPeriod) {
            0 -> DailyRecapContent(
                data = data,
                dateKey = dailyDateKey,
                selectedClassId = selectedClassId,
                showBulkClassButton = isAdmin && data.students.any { it.active },
                onShiftDate = { delta -> dailyDateKey = DateTimeUtils.shiftDateKey(dailyDateKey, delta) },
                onResetToday = { dailyDateKey = DateTimeUtils.todayDateKey() },
                onEditStudent = { stu, rec -> editingStudentPair = stu to rec },
                onOpenWhatsApp = { showWhatsAppDialog = true },
                onOpenBulkClass = { showBulkClassDialog = true },
                onExportCsv = {
                    val filteredStudents = data.students.filter {
                        it.active && (selectedClassId == null || it.classId == selectedClassId)
                    }
                    val filteredClasses = if (selectedClassId == null) {
                        data.classes
                    } else {
                        data.classes.filter { it.id == selectedClassId }
                    }
                    val classSuffix = filteredClasses.singleOrNull()?.name
                        ?.replace(Regex("[^A-Za-z0-9]"), "_")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { "_$it" } ?: ""
                    val excelBytes = ExcelRecapExporter.buildDailyExcelBytes(
                        dateKey = dailyDateKey,
                        settings = data.settings,
                        classes = filteredClasses,
                        students = filteredStudents,
                        records = data.attendance,
                        holidays = data.holidays
                    )
                    val csv = CsvExporter.buildDailyCsv(dailyDateKey, filteredStudents, data.attendance)
                    pendingExcelExport = PendingExcelExport(
                        fileName = "Rekap_Harian_${dailyDateKey}$classSuffix.xlsx",
                        title = "Rekap Harian $dailyDateKey",
                        description = "Berisi ${filteredStudents.size} siswa lengkap dengan NIS, Nama Siswa, Kelas, Status Kehadiran, Jam Masuk, Terlambat, Catatan, plus Sheet Ringkasan Per Kelas.",
                        excelBytes = excelBytes,
                        csvFallback = csv
                    )
                },
                modifier = Modifier.weight(1f)
            )
            1 -> {
                val weekDates = remember(weekAnchorKey) { DateTimeUtils.weekDateKeys(weekAnchorKey) }
                val periodLabel = "${DateTimeUtils.formatShortDay(weekDates.first())} - ${DateTimeUtils.formatShortDay(weekDates.last())}"
                PeriodRecapContent(
                    data = data,
                    dateKeys = weekDates,
                    periodTitle = "Minggu: $periodLabel",
                    selectedClassId = selectedClassId,
                    onPrevPeriod = { weekAnchorKey = DateTimeUtils.shiftDateKey(weekAnchorKey, -7) },
                    onNextPeriod = { weekAnchorKey = DateTimeUtils.shiftDateKey(weekAnchorKey, 7) },
                    onExportCsv = { rows ->
                        val safePeriod = weekDates.first() + "_sd_" + weekDates.last()
                        val excelBytes = ExcelRecapExporter.buildPeriodExcelBytes(
                            periodLabel = periodLabel,
                            periodTypeLabel = "Mingguan",
                            settings = data.settings,
                            dateKeys = weekDates,
                            rows = rows,
                            records = data.attendance,
                            holidays = data.holidays
                        )
                        val csv = CsvExporter.buildPeriodCsv(periodLabel, rows)
                        pendingExcelExport = PendingExcelExport(
                            fileName = "Rekap_Mingguan_$safePeriod.xlsx",
                            title = "Rekap Mingguan $periodLabel",
                            description = "Berisi ${rows.size} siswa dengan NIS, Nama Siswa, Kelas, total Hadir/Telat/Sakit/Izin/Alfa, Persentase, plus Sheet Matriks Harian per tanggal.",
                            excelBytes = excelBytes,
                            csvFallback = csv
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            else -> {
                val monthDates = remember(selectedYear, selectedMonth) {
                    DateTimeUtils.monthDateKeys(selectedYear, selectedMonth)
                }
                val periodLabel = DateTimeUtils.formatMonthYear(selectedYear, selectedMonth)
                val monthFileKey = "%04d-%02d".format(selectedYear, selectedMonth + 1)
                PeriodRecapContent(
                    data = data,
                    dateKeys = monthDates,
                    periodTitle = periodLabel,
                    selectedClassId = selectedClassId,
                    onPrevPeriod = {
                        if (selectedMonth == 0) {
                            selectedMonth = 11
                            selectedYear -= 1
                        } else {
                            selectedMonth -= 1
                        }
                    },
                    onNextPeriod = {
                        if (selectedMonth == 11) {
                            selectedMonth = 0
                            selectedYear += 1
                        } else {
                            selectedMonth += 1
                        }
                    },
                    onExportCsv = { rows ->
                        val excelBytes = ExcelRecapExporter.buildPeriodExcelBytes(
                            periodLabel = periodLabel,
                            periodTypeLabel = "Bulanan",
                            settings = data.settings,
                            dateKeys = monthDates,
                            rows = rows,
                            records = data.attendance,
                            holidays = data.holidays
                        )
                        val csv = CsvExporter.buildPeriodCsv(periodLabel, rows)
                        pendingExcelExport = PendingExcelExport(
                            fileName = "Rekap_Bulanan_$monthFileKey.xlsx",
                            title = "Rekap Bulanan $periodLabel",
                            description = "Berisi ${rows.size} siswa dengan NIS, Nama Siswa, Kelas, total Hadir/Telat/Sakit/Izin/Alfa, Persentase, plus Sheet Matriks Harian sebulan penuh.",
                            excelBytes = excelBytes,
                            csvFallback = csv
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ClassFilterStrip(
    classes: List<SchoolClass>,
    selectedClassId: String?,
    onSelectClass: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selectedClassId == null,
            onClick = { onSelectClass(null) },
            label = { Text("Semua Kelas") }
        )
        classes.forEach { cls ->
            FilterChip(
                selected = selectedClassId == cls.id,
                onClick = { onSelectClass(cls.id) },
                label = { Text(cls.name) }
            )
        }
    }
}

@Composable
private fun DailyRecapContent(
    data: SchoolDashboardData,
    dateKey: String,
    selectedClassId: String?,
    showBulkClassButton: Boolean,
    onShiftDate: (Int) -> Unit,
    onResetToday: () -> Unit,
    onEditStudent: (Student, AttendanceRecord?) -> Unit,
    onOpenWhatsApp: () -> Unit,
    onOpenBulkClass: () -> Unit,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val students = remember(data.students, selectedClassId) {
        data.students.filter { it.active && (selectedClassId == null || it.classId == selectedClassId) }
    }
    val recordsByStudent = remember(data.attendance, dateKey) {
        data.attendance.filter { it.dateKey == dateKey }.associateBy { it.studentId }
    }
    val holidayTitle = remember(dateKey, data.holidays, data.settings) {
        DateTimeUtils.findHolidayForDate(dateKey, data.holidays, data.settings)
    }

    var statusFilter by remember { mutableStateOf<AttendanceStatus?>(null) }
    val filteredStudents = remember(students, recordsByStudent, statusFilter) {
        if (statusFilter == null) students
        else students.filter { stu ->
            val st = recordsByStudent[stu.id]?.statusEnum() ?: AttendanceStatus.ALFA
            st == statusFilter
        }
    }

    val hadirCount = students.count { recordsByStudent[it.id]?.statusEnum() == AttendanceStatus.HADIR }
    val lateCount = students.count { recordsByStudent[it.id]?.statusEnum() == AttendanceStatus.TERLAMBAT }
    val sickOrPermitCount = students.count {
        val s = recordsByStudent[it.id]?.statusEnum()
        s == AttendanceStatus.SAKIT || s == AttendanceStatus.IZIN
    }
    val alfaCount = if (holidayTitle != null) 0 else students.count {
        val s = recordsByStudent[it.id]?.statusEnum()
        s == null || s == AttendanceStatus.ALFA
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Date navigator
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onShiftDate(-1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Hari sebelumnya")
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onResetToday() }
                ) {
                    Text(
                        text = DateTimeUtils.formatDateLong(dateKey),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (dateKey != DateTimeUtils.todayDateKey()) {
                        Text(
                            text = "Ketuk untuk kembali ke hari ini",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = { onShiftDate(1) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Hari berikutnya")
                }
            }
        }

        // Action Bar: Send WA + CSV
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onOpenWhatsApp,
                colors = ButtonDefaults.buttonColors(containerColor = StatusPresentColor),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("recap_whatsapp_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Kirim WA Wali Kelas",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onExportCsv,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("recap_daily_csv_button")
            ) {
                Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Excel (.xlsx)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showBulkClassButton) {
            FilledTonalButton(
                onClick = onOpenBulkClass,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("recap_bulk_class_button")
            ) {
                Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Absen Massal 1 Kelas (Hadir / Sakit / Izin / Alfa)",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (holidayTitle != null) {
            Surface(
                color = StatusHolidayBg,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.EventBusy, contentDescription = null, tint = StatusHolidayColor)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Hari Libur: $holidayTitle",
                        style = MaterialTheme.typography.labelLarge,
                        color = StatusHolidayColor
                    )
                }
            }
        }

        // Summary filter pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = statusFilter == null,
                onClick = { statusFilter = null },
                label = { Text("Semua (${students.size})") }
            )
            FilterChip(
                selected = statusFilter == AttendanceStatus.HADIR,
                onClick = { statusFilter = if (statusFilter == AttendanceStatus.HADIR) null else AttendanceStatus.HADIR },
                label = { Text("Hadir ($hadirCount)") }
            )
            FilterChip(
                selected = statusFilter == AttendanceStatus.TERLAMBAT,
                onClick = { statusFilter = if (statusFilter == AttendanceStatus.TERLAMBAT) null else AttendanceStatus.TERLAMBAT },
                label = { Text("Terlambat ($lateCount)") }
            )
            FilterChip(
                selected = statusFilter == AttendanceStatus.SAKIT,
                onClick = { statusFilter = if (statusFilter == AttendanceStatus.SAKIT) null else AttendanceStatus.SAKIT },
                label = { Text("Sakit/Izin ($sickOrPermitCount)") }
            )
            FilterChip(
                selected = statusFilter == AttendanceStatus.ALFA,
                onClick = { statusFilter = if (statusFilter == AttendanceStatus.ALFA) null else AttendanceStatus.ALFA },
                label = { Text("Alfa ($alfaCount)") }
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(filteredStudents, key = { it.id }) { stu ->
                val rec = recordsByStudent[stu.id]
                val effectiveStatus = when {
                    rec != null -> rec.statusEnum()
                    holidayTitle != null -> null
                    else -> AttendanceStatus.ALFA
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditStudent(stu, rec) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stu.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("NIS ${stu.nis} • ${stu.className}")
                                    if (rec != null && rec.checkInTime.isNotBlank()) {
                                        append(" • ${rec.checkInTime} (${rec.methodEnum().label})")
                                    }
                                    if (rec != null && rec.hasAfterBreakCheckIn()) {
                                        val brLabel = rec.afterBreakStatusEnum()?.label ?: "Hadir"
                                        append("\nIstirahat: ${rec.afterBreakCheckInTime} ($brLabel)")
                                    }
                                    if (rec != null && rec.notes.isNotBlank()) {
                                        append("\nCatatan: ${rec.notes}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (effectiveStatus != null) {
                            StatusBadge(status = effectiveStatus, lateMinutes = rec?.lateMinutes ?: 0)
                        } else {
                            Surface(color = StatusHolidayBg, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = "Libur",
                                    color = StatusHolidayColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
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
    }
}

@Composable
private fun PeriodRecapContent(
    data: SchoolDashboardData,
    dateKeys: List<String>,
    periodTitle: String,
    selectedClassId: String?,
    onPrevPeriod: () -> Unit,
    onNextPeriod: () -> Unit,
    onExportCsv: (List<StudentRecapRow>) -> Unit,
    modifier: Modifier = Modifier
) {
    val today = remember { DateTimeUtils.todayDateKey() }
    val effectiveDates = remember(dateKeys, data.holidays, data.settings, today) {
        dateKeys.filter { dk ->
            dk <= today && DateTimeUtils.findHolidayForDate(dk, data.holidays, data.settings) == null
        }
    }
    val holidayCount = remember(dateKeys, data.holidays, data.settings) {
        dateKeys.count { dk -> DateTimeUtils.findHolidayForDate(dk, data.holidays, data.settings) != null }
    }

    val students = remember(data.students, selectedClassId) {
        data.students.filter { it.active && (selectedClassId == null || it.classId == selectedClassId) }
    }

    val rows = remember(students, data.attendance, effectiveDates, dateKeys) {
        val dateSet = dateKeys.toSet()
        val periodRecords = data.attendance.filter { it.dateKey in dateSet }
            .groupBy { it.studentId }
        students.map { stu ->
            val stuRecords = periodRecords[stu.id].orEmpty().associateBy { it.dateKey }
            var hadir = 0
            var terlambat = 0
            var sakit = 0
            var izin = 0
            var alfa = 0
            var lateMins = 0

            effectiveDates.forEach { dk ->
                val rec = stuRecords[dk]
                when (rec?.statusEnum()) {
                    AttendanceStatus.HADIR -> hadir++
                    AttendanceStatus.TERLAMBAT -> {
                        terlambat++
                        lateMins += rec.lateMinutes
                    }
                    AttendanceStatus.SAKIT -> sakit++
                    AttendanceStatus.IZIN -> izin++
                    AttendanceStatus.ALFA, null -> alfa++
                }
            }
            // Also include any attendance recorded on holiday override days
            stuRecords.values.filter { it.dateKey !in effectiveDates }.forEach { extra ->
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

    val avgAttendance = remember(rows) {
        if (rows.isEmpty()) 0 else rows.map { it.attendancePercentage }.average().toInt()
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onPrevPeriod) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Periode sebelumnya")
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = periodTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${effectiveDates.size} hari efektif • $holidayCount hari libur",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onNextPeriod) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Periode berikutnya")
                }
            }
        }

        Surface(
            color = StatusPresentBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rata-Rata Kehadiran",
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusPresentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$avgAttendance%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StatusPresentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { onExportCsv(rows) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ekspor Excel (.xlsx)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(rows, key = { it.student.id }) { row ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.student.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${row.student.className} • NIS ${row.student.nis}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${row.attendancePercentage}%",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { row.attendancePercentage / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniMetric("Hadir", row.hadir.toString(), StatusPresentColor)
                            MiniMetric(
                                "Telat",
                                if (row.totalLateMinutes > 0) "${row.terlambat} (${row.totalLateMinutes}m)" else row.terlambat.toString(),
                                StatusLateColor
                            )
                            MiniMetric("Sakit", row.sakit.toString(), StatusSickColor)
                            MiniMetric("Izin", row.izin.toString(), MaterialTheme.colorScheme.secondary)
                            MiniMetric("Alfa", row.alfa.toString(), StatusAbsentColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDailyStatusDialog(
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
                        label = { Text("Menit Keterlambatan") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan (opsional)") },
                    placeholder = { Text("Misal: Surat dokter / Izin keluarga") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    selectedStatus,
                    lateMinsText.toIntOrNull(),
                    notes
                )
            }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun CloudRecapArchiveDialog(
    dailyRecaps: List<DailyRecapSummary>,
    monthlyRecaps: List<MonthlyRecapSummary>,
    onSyncNow: () -> Unit,
    onDismiss: () -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Arsip Rekap Cloud Firestore") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Harian (${dailyRecaps.size})")
                    }
                    SegmentedButton(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Bulanan (${monthlyRecaps.size})")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tabIndex == 0) {
                        if (dailyRecaps.isEmpty()) {
                            item {
                                Text(
                                    text = "Belum ada rekap harian yang disinkronkan. Ketuk Sinkron Sekarang untuk menyimpan rekap hari ini ke Cloud.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(dailyRecaps, key = { it.dateKey }) { recap ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = DateTimeUtils.formatDateLong(recap.dateKey),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${recap.attendanceRate}%",
                                                fontFamily = JetBrainsMono,
                                                color = StatusPresentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "Hadir ${recap.hadirCount} • Telat ${recap.terlambatCount} • Sakit/Izin ${recap.sakitCount + recap.izinCount} • Alfa ${recap.alfaCount}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        if (recap.holidayTitle.isNotBlank()) {
                                            Text(
                                                text = "Libur: ${recap.holidayTitle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusHolidayColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (monthlyRecaps.isEmpty()) {
                            item {
                                Text(
                                    text = "Belum ada rekap bulanan di Cloud. Ketuk Sinkron Sekarang.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(monthlyRecaps, key = { it.monthKey }) { recap ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Bulan ${recap.monthKey} (${recap.effectiveDays} hr efektif)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${recap.attendanceRate}%",
                                                fontFamily = JetBrainsMono,
                                                color = StatusPresentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "Hadir ${recap.hadirCount} • Telat ${recap.terlambatCount} (${recap.totalLateMinutes}m) • Sakit/Izin ${recap.sakitCount + recap.izinCount} • Alfa ${recap.alfaCount}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onSyncNow) {
                Text("Sinkron Sekarang")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
