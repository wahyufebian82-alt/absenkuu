package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.components.BulkPrintQrDialog
import com.example.ui.components.BulkStudentImportDialog
import com.example.ui.components.FaceCameraCaptureDialog
import com.example.ui.components.FormatStudentsConfirmDialog
import com.example.ui.components.StudentQrDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.SchoolDashboardData
import com.example.util.DateTimeUtils
import com.example.util.FaceRecognitionHelper
import com.example.util.RfidUidGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectoryScreen(
    data: SchoolDashboardData,
    lastScannedRfidUid: String?,
    isAdmin: Boolean = true,
    viewModel: AttendanceViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Siswa, 1=Kelas
    var searchQuery by remember { mutableStateOf("") }
    var selectedClassFilter by remember { mutableStateOf<String?>(null) }

    var qrDialogStudent by remember { mutableStateOf<Student?>(null) }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var showStudentDialog by remember { mutableStateOf(false) }

    var editingClass by remember { mutableStateOf<SchoolClass?>(null) }
    var showClassDialog by remember { mutableStateOf(false) }

    var showActionMenuSheet by remember { mutableStateOf(false) }
    var showBulkImportDialog by remember { mutableStateOf(false) }
    var showBulkPrintQrDialog by remember { mutableStateOf(false) }
    var quickRfidTargetStudentId by remember { mutableStateOf<String?>(null) }
    var showQuickRfidDialog by remember { mutableStateOf(false) }
    var faceEnrollTargetStudent by remember { mutableStateOf<Student?>(null) }
    var showAutoUidConfirmDialog by remember { mutableStateOf(false) }
    var showFormatConfirmDialog by remember { mutableStateOf(false) }

    val missingRfidCount = remember(data.students, selectedClassFilter) {
        data.students.count { stu ->
            stu.active && stu.rfidUid.isBlank() &&
                (selectedClassFilter == null || stu.classId == selectedClassFilter)
        }
    }

    qrDialogStudent?.let { stu ->
        StudentQrDialog(
            student = stu,
            schoolName = data.settings.schoolName,
            onDismiss = { qrDialogStudent = null }
        )
    }

    faceEnrollTargetStudent?.let { targetStu ->
        QuickStudentFaceDialog(
            student = targetStu,
            onSaveFace = { template, photoB64 ->
                viewModel.updateStudentFace(targetStu, template, photoB64)
                faceEnrollTargetStudent = null
            },
            onDismiss = { faceEnrollTargetStudent = null }
        )
    }

    if (showStudentDialog) {
        StudentFormDialog(
            existing = editingStudent,
            classes = data.classes,
            allExistingUids = data.students.map { it.rfidUid },
            lastScannedRfidUid = lastScannedRfidUid,
            onConsumeRfidUid = { viewModel.clearLastScannedRfidUid() },
            onSetRfidCaptureOnly = { enabled -> viewModel.setRfidCaptureOnlyMode(enabled) },
            onDismiss = {
                showStudentDialog = false
                editingStudent = null
            },
            onSave = { stu, manualClass ->
                viewModel.saveStudentWithManualClass(stu, manualClass)
                showStudentDialog = false
                editingStudent = null
            }
        )
    }

    if (showQuickRfidDialog) {
        QuickRfidAssignDialog(
            students = data.students,
            initialStudentId = quickRfidTargetStudentId,
            lastScannedRfidUid = lastScannedRfidUid,
            onConsumeRfidUid = { viewModel.clearLastScannedRfidUid() },
            onSetRfidCaptureOnly = { enabled -> viewModel.setRfidCaptureOnlyMode(enabled) },
            onAssignUid = { stu, uid -> viewModel.assignRfidUidToStudent(stu, uid) },
            onAutoGenerateMissingAll = { viewModel.autoGenerateMissingRfidUids(selectedClassFilter) },
            onDismiss = {
                showQuickRfidDialog = false
                quickRfidTargetStudentId = null
            }
        )
    }

    if (showAutoUidConfirmDialog) {
        val scopeLabel = data.classes.firstOrNull { it.id == selectedClassFilter }?.name ?: "Semua Kelas"
        AlertDialog(
            onDismissRequest = { showAutoUidConfirmDialog = false },
            title = { Text("Buat UID RFID Otomatis") },
            text = {
                Text(
                    text = "Sebanyak $missingRfidCount siswa di $scopeLabel belum memiliki UID RFID.\n\nSistem akan membuatkan UID unik 8-digit (contoh: 04A1B2C3) secara otomatis untuk semua siswa tersebut tanpa bentrok."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.autoGenerateMissingRfidUids(selectedClassFilter)
                        showAutoUidConfirmDialog = false
                    },
                    modifier = Modifier.testTag("confirm_auto_uid_batch_button")
                ) {
                    Text("Buat $missingRfidCount UID")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAutoUidConfirmDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showClassDialog) {
        ClassFormDialog(
            existing = editingClass,
            onDismiss = {
                showClassDialog = false
                editingClass = null
            },
            onSave = { cls ->
                viewModel.saveClass(cls)
                showClassDialog = false
                editingClass = null
            }
        )
    }

    if (showBulkImportDialog) {
        BulkStudentImportDialog(
            classes = data.classes,
            onDismiss = { showBulkImportDialog = false },
            onImportRows = { rows, autoGenUid ->
                viewModel.importStudentsBulk(rows, data.classes, autoGenUid)
                showBulkImportDialog = false
            }
        )
    }

    if (showBulkPrintQrDialog) {
        BulkPrintQrDialog(
            schoolName = data.settings.schoolName,
            classes = data.classes,
            students = data.students,
            onDismiss = { showBulkPrintQrDialog = false }
        )
    }

    if (showFormatConfirmDialog) {
        FormatStudentsConfirmDialog(
            studentCount = data.students.size,
            classCount = data.classes.size,
            onConfirm = { clearAtt, clearCls ->
                viewModel.formatAllStudentsData(
                    clearAttendanceToo = clearAtt,
                    clearClassesToo = clearCls
                )
                showFormatConfirmDialog = false
            },
            onDismiss = { showFormatConfirmDialog = false }
        )
    }

    if (showActionMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionMenuSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Menu Aksi Data Siswa",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pilih tindakan cepat untuk mengelola data siswa dan kartu absensi.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                if (isAdmin) {
                    DirectoryActionMenuItem(
                        icon = Icons.Default.UploadFile,
                        title = "Import Excel / Input Massal",
                        subtitle = "Tambah banyak siswa sekaligus lewat file CSV/Excel atau teks",
                        testTagName = "open_bulk_import_button",
                        onClick = {
                            showActionMenuSheet = false
                            showBulkImportDialog = true
                        }
                    )
                }

                DirectoryActionMenuItem(
                    icon = Icons.Default.Print,
                    title = "Cetak Kartu QR Siswa",
                    subtitle = if (data.students.isEmpty()) "Tambahkan siswa terlebih dahulu" else "Buat & cetak kartu ID lengkap nama untuk ${data.students.size} siswa",
                    enabled = data.students.isNotEmpty(),
                    testTagName = "open_bulk_print_qr_button",
                    onClick = {
                        showActionMenuSheet = false
                        showBulkPrintQrDialog = true
                    }
                )

                if (isAdmin && data.students.isNotEmpty()) {
                    DirectoryActionMenuItem(
                        icon = Icons.Default.Nfc,
                        title = "Input RFID Cepat",
                        subtitle = "Tempelkan kartu RFID/NFC secara berurutan ke profil siswa",
                        testTagName = "open_quick_rfid_button",
                        onClick = {
                            showActionMenuSheet = false
                            quickRfidTargetStudentId = null
                            showQuickRfidDialog = true
                        }
                    )

                    DirectoryActionMenuItem(
                        icon = Icons.Default.AutoAwesome,
                        title = if (missingRfidCount > 0) "Buat UID RFID Otomatis ($missingRfidCount siswa)" else "Buat UID RFID Otomatis",
                        subtitle = if (missingRfidCount > 0) "Buat UID unik otomatis untuk siswa yang belum punya kartu" else "Semua siswa aktif sudah memiliki UID RFID",
                        testTagName = "auto_generate_uid_button",
                        onClick = {
                            showActionMenuSheet = false
                            if (missingRfidCount > 0) {
                                showAutoUidConfirmDialog = true
                            } else {
                                viewModel.autoGenerateMissingRfidUids(selectedClassFilter)
                            }
                        }
                    )
                }

                if (isAdmin && (data.students.isNotEmpty() || data.classes.isNotEmpty())) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    DirectoryActionMenuItem(
                        icon = Icons.Default.DeleteForever,
                        title = "Format / Bersihkan Data Siswa",
                        subtitle = "Hapus semua data siswa (opsional dengan absensi & kelas)",
                        isDestructive = true,
                        testTagName = "open_format_students_button",
                        onClick = {
                            showActionMenuSheet = false
                            showFormatConfirmDialog = true
                        }
                    )
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                val tabs = listOf("Siswa (${data.students.size})", "Kelas & Wali (${data.classes.size})")
                tabs.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("directory_tab_$idx")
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

            if (!isAdmin) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Mode Guru: Lihat data siswa & cetak QR (edit/tambah/Excel khusus Akun Admin).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                FilledTonalButton(
                    onClick = { showActionMenuSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("directory_actions_menu_button")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAdmin) "Menu Aksi Data Siswa" else "Menu Cetak QR Siswa",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(20.dp))
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Cari nama, NIS, atau RFID UID...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedClassFilter == null,
                        onClick = { selectedClassFilter = null },
                        label = { Text("Semua") }
                    )
                    data.classes.forEach { cls ->
                        FilterChip(
                            selected = selectedClassFilter == cls.id,
                            onClick = { selectedClassFilter = cls.id },
                            label = { Text(cls.name) }
                        )
                    }
                }

                val filtered = remember(data.students, searchQuery, selectedClassFilter) {
                    val q = searchQuery.trim().lowercase()
                    data.students.filter { stu ->
                        (selectedClassFilter == null || stu.classId == selectedClassFilter) &&
                            (q.isEmpty() ||
                                stu.fullName.lowercase().contains(q) ||
                                stu.nis.lowercase().contains(q) ||
                                stu.rfidUid.lowercase().contains(q))
                    }
                }

                if (filtered.isEmpty()) {
                    EmptyDirectoryCard(
                        icon = Icons.Default.Badge,
                        title = "Belum Ada Data Siswa",
                        subtitle = if (data.classes.isEmpty()) {
                            "Buat kelas terlebih dahulu di tab Kelas & Wali, lalu tambahkan siswa."
                        } else {
                            "Tekan tombol + di kanan bawah untuk mendaftarkan siswa dan kartu RFID/QR."
                        }
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        items(filtered, key = { it.id }) { stu ->
                            val faceThumb = remember(stu.facePhotoBase64) {
                                FaceRecognitionHelper.decodeBase64Thumbnail(stu.facePhotoBase64)?.asImageBitmap()
                            }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Student Face Avatar
                                        Surface(
                                            color = if (stu.hasEnrolledFace()) {
                                                StatusPresentBg
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .then(
                                                    if (isAdmin) {
                                                        Modifier.clickable { faceEnrollTargetStudent = stu }
                                                    } else Modifier
                                                )
                                        ) {
                                            if (faceThumb != null) {
                                                Image(
                                                    bitmap = faceThumb,
                                                    contentDescription = "Foto wajah ${stu.fullName}",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.Face,
                                                        contentDescription = "Belum ada foto wajah ${stu.fullName}",
                                                        tint = if (stu.hasEnrolledFace()) {
                                                            StatusPresentColor
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stu.fullName,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "NIS ${stu.nis} • ${stu.className}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { qrDialogStudent = stu }) {
                                            Icon(
                                                imageVector = Icons.Default.QrCode2,
                                                contentDescription = "Lihat QR Siswa",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = if (stu.rfidUid.isNotBlank()) StatusPresentBg else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .then(
                                                        if (isAdmin) {
                                                            Modifier.clickable {
                                                                quickRfidTargetStudentId = stu.id
                                                                showQuickRfidDialog = true
                                                            }
                                                        } else Modifier
                                                    )
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Nfc,
                                                        contentDescription = null,
                                                        tint = if (stu.rfidUid.isNotBlank()) StatusPresentColor else MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (stu.rfidUid.isNotBlank()) {
                                                            if (isAdmin) "${stu.rfidUid} • Ubah" else stu.rfidUid
                                                        } else {
                                                            if (isAdmin) "Tap isi RFID" else "RFID kosong"
                                                        },
                                                        fontFamily = JetBrainsMono,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (stu.rfidUid.isNotBlank()) StatusPresentColor else MaterialTheme.colorScheme.secondary,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }

                                            Surface(
                                                color = if (stu.hasEnrolledFace()) {
                                                    StatusPresentBg
                                                } else {
                                                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .then(
                                                        if (isAdmin) {
                                                            Modifier.clickable { faceEnrollTargetStudent = stu }
                                                        } else Modifier
                                                    )
                                                    .testTag("student_face_chip_${stu.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Face,
                                                        contentDescription = null,
                                                        tint = if (stu.hasEnrolledFace()) {
                                                            StatusPresentColor
                                                        } else {
                                                            MaterialTheme.colorScheme.onTertiaryContainer
                                                        },
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = when {
                                                            stu.hasEnrolledFace() && isAdmin -> "Face ID OK"
                                                            stu.hasEnrolledFace() -> "Face ID"
                                                            isAdmin -> "+ Foto Wajah"
                                                            else -> "Belum Face ID"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (stu.hasEnrolledFace()) {
                                                            StatusPresentColor
                                                        } else {
                                                            MaterialTheme.colorScheme.onTertiaryContainer
                                                        },
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                        if (isAdmin) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = {
                                                        editingStudent = stu
                                                        showStudentDialog = true
                                                    },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Edit,
                                                        contentDescription = "Edit siswa",
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.deleteStudent(stu.id) },
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = "Hapus siswa",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (data.classes.isEmpty()) {
                    EmptyDirectoryCard(
                        icon = Icons.Default.Class,
                        title = "Belum Ada Kelas",
                        subtitle = "Tambahkan kelas dan nomor WhatsApp Wali Kelas untuk pengiriman rekap harian otomatis."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 84.dp)
                    ) {
                        items(data.classes, key = { it.id }) { cls ->
                            val count = data.students.count { it.classId == cls.id }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${cls.name} (${count} siswa)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Wali Kelas: ${cls.homeroomTeacher}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "WA: ${cls.homeroomWhatsapp.ifBlank { "Belum diatur" }}",
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (isAdmin) {
                                        IconButton(onClick = {
                                            editingClass = cls
                                            showClassDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit kelas")
                                        }
                                        IconButton(onClick = { viewModel.deleteClass(cls.id) }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Hapus kelas",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            FloatingActionButton(
                onClick = {
                    if (selectedTab == 0) {
                        editingStudent = null
                        showStudentDialog = true
                    } else {
                        editingClass = null
                        showClassDialog = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("directory_add_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = if (selectedTab == 0) "Tambah Siswa" else "Tambah Kelas")
            }
        }
    }
}

@Composable
private fun DirectoryActionMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTagName: String,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val accent = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        isDestructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        isDestructive -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    Surface(
        color = container,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDestructive && enabled) {
                        MaterialTheme.colorScheme.error
                    } else if (!enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyDirectoryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentFormDialog(
    existing: Student?,
    classes: List<SchoolClass>,
    allExistingUids: List<String>,
    lastScannedRfidUid: String?,
    onConsumeRfidUid: () -> Unit,
    onSetRfidCaptureOnly: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Student, SchoolClass?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var nis by remember { mutableStateOf(existing?.nis ?: "") }
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var selectedClass by remember {
        mutableStateOf(classes.firstOrNull { it.id == existing?.classId } ?: classes.firstOrNull())
    }
    var useManualClass by remember(existing, classes) {
        mutableStateOf(classes.isEmpty())
    }
    var manualClassName by remember { mutableStateOf("") }
    var manualGradeLevel by remember { mutableStateOf("") }
    var manualHomeroomTeacher by remember { mutableStateOf("") }
    var manualHomeroomWhatsapp by remember { mutableStateOf("") }

    var rfidUid by remember { mutableStateOf(existing?.rfidUid ?: "") }
    var qrCode by remember { mutableStateOf(existing?.qrCode ?: "") }
    var parentPhone by remember { mutableStateOf(existing?.parentPhone ?: "") }
    var faceTemplate by remember { mutableStateOf(existing?.faceTemplate ?: "") }
    var facePhotoBase64 by remember { mutableStateOf(existing?.facePhotoBase64 ?: "") }
    var faceEnrolledAt by remember { mutableStateOf(existing?.faceEnrolledAt ?: "") }
    var showFaceCameraDialog by remember { mutableStateOf(false) }
    var facePhotoProcessing by remember { mutableStateOf(false) }
    var facePhotoError by remember { mutableStateOf<String?>(null) }
    var classMenuExpanded by remember { mutableStateOf(false) }

    val facePreviewBitmap = remember(facePhotoBase64) {
        FaceRecognitionHelper.decodeBase64Thumbnail(facePhotoBase64)?.asImageBitmap()
    }

    val galleryFaceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            facePhotoProcessing = true
            facePhotoError = null
            scope.launch {
                val extracted = withContext(Dispatchers.IO) {
                    val bmp = FaceRecognitionHelper.decodeBitmapFromUri(context, uri)
                        ?: return@withContext null
                    try {
                        FaceRecognitionHelper.extractFaceFromBitmap(bmp, tryRotationsIfNeeded = true)
                    } finally {
                        bmp.recycle()
                    }
                }
                facePhotoProcessing = false
                if (extracted == null) {
                    facePhotoError = "Gagal membaca file foto."
                } else if (!extracted.faceDetected) {
                    facePhotoError = extracted.message
                } else {
                    faceTemplate = extracted.template
                    facePhotoBase64 = extracted.thumbnailBase64
                    faceEnrolledAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
                    facePhotoError = null
                    Toast.makeText(context, "Foto wajah siswa berhasil dipetakan!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (showFaceCameraDialog) {
        FaceCameraCaptureDialog(
            studentName = fullName.ifBlank { "Siswa Baru" },
            onCaptured = { extracted ->
                faceTemplate = extracted.template
                facePhotoBase64 = extracted.thumbnailBase64
                faceEnrolledAt = "${DateTimeUtils.todayDateKey()} ${DateTimeUtils.currentTimeString()}"
                facePhotoError = null
                showFaceCameraDialog = false
            },
            onDismiss = { showFaceCameraDialog = false }
        )
    }

    DisposableEffect(Unit) {
        onSetRfidCaptureOnly(true)
        onDispose { onSetRfidCaptureOnly(false) }
    }

    // If user taps an NFC card while dialog is open, automatically bind its UID without marking attendance
    LaunchedEffect(lastScannedRfidUid) {
        if (!lastScannedRfidUid.isNullOrBlank()) {
            rfidUid = lastScannedRfidUid
            onConsumeRfidUid()
        }
    }

    val isClassValid = if (useManualClass) manualClassName.isNotBlank() else selectedClass != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Siswa Baru" else "Edit Data Siswa") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = StatusPresentBg.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = StatusPresentColor, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Tempelkan kartu RFID ke belakang HP (atau tekan Otomatis) untuk mengisi UID.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusPresentColor
                        )
                    }
                }
                OutlinedTextField(
                    value = nis,
                    onValueChange = { nis = it },
                    label = { Text("NIS (Nomor Induk Siswa)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nama Lengkap Siswa") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Class Mode Switcher: Existing dropdown vs Manual New Class
                if (classes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !useManualClass,
                            onClick = { useManualClass = false },
                            label = {
                                Text(
                                    text = "Pilih Kelas Ada",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("student_select_existing_class_chip")
                        )
                        FilterChip(
                            selected = useManualClass,
                            onClick = { useManualClass = true },
                            label = {
                                Text(
                                    text = "+ Kelas Manual",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("student_manual_class_chip")
                        )
                    }
                }

                if (!useManualClass && classes.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = classMenuExpanded,
                        onExpandedChange = { classMenuExpanded = !classMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedClass?.name ?: "Pilih Kelas",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Kelas") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = classMenuExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = classMenuExpanded,
                            onDismissRequest = { classMenuExpanded = false }
                        ) {
                            classes.forEach { cls ->
                                DropdownMenuItem(
                                    text = { Text("${cls.name} (${cls.homeroomTeacher})") },
                                    onClick = {
                                        selectedClass = cls
                                        classMenuExpanded = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "+ Tambah Kelas Baru Manual...",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    classMenuExpanded = false
                                    useManualClass = true
                                }
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Tambah Kelas Manual",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = manualClassName,
                                onValueChange = { manualClassName = it },
                                label = { Text("Nama Kelas Baru *") },
                                placeholder = { Text("Contoh: X IPA 1") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("student_manual_class_name_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = manualGradeLevel,
                                    onValueChange = { manualGradeLevel = it },
                                    label = { Text("Tingkat") },
                                    placeholder = { Text("X / XI") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = manualHomeroomTeacher,
                                    onValueChange = { manualHomeroomTeacher = it },
                                    label = { Text("Wali Kelas (Opsional)") },
                                    placeholder = { Text("Ibu/Bapak ...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                            }
                            OutlinedTextField(
                                value = manualHomeroomWhatsapp,
                                onValueChange = { manualHomeroomWhatsapp = it },
                                label = { Text("No. WA Wali Kelas (Opsional)") },
                                placeholder = { Text("0812...") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = rfidUid,
                    onValueChange = { rfidUid = it.uppercase() },
                    label = { Text("UID Kartu RFID (Tap NFC / Otomatis)") },
                    placeholder = { Text("Contoh: 04A1B2C3") },
                    singleLine = true,
                    trailingIcon = {
                        TextButton(onClick = {
                            rfidUid = RfidUidGenerator.generateUniqueUid(allExistingUids + rfidUid)
                        }) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Otomatis")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = qrCode,
                    onValueChange = { qrCode = it },
                    label = { Text("Kode QR (Kosongkan = Otomatis NIS)") },
                    placeholder = { Text("ABSENKU:${nis.ifBlank { "2026001" }}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = parentPhone,
                    onValueChange = { parentPhone = it },
                    label = { Text("No. HP Orang Tua (Opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Student Face ID Photo Input Section (Camera HP/USB & Gallery Photo)
                Surface(
                    color = if (faceTemplate.isNotBlank()) {
                        StatusPresentBg.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = if (faceTemplate.isNotBlank()) {
                                    StatusPresentBg
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(56.dp)
                            ) {
                                if (facePreviewBitmap != null) {
                                    Image(
                                        bitmap = facePreviewBitmap,
                                        contentDescription = "Preview foto wajah siswa",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Face,
                                            contentDescription = "Belum ada foto wajah",
                                            tint = if (faceTemplate.isNotBlank()) {
                                                StatusPresentColor
                                            } else {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            },
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Foto Wajah Siswa (Face ID)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (faceTemplate.isNotBlank()) {
                                        "Terdaftar ($faceEnrolledAt)".trim()
                                    } else {
                                        "Tambahkan via kamera HP/USB atau pilih foto siswa dari galeri."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (faceTemplate.isNotBlank()) {
                                        StatusPresentColor
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        if (facePhotoProcessing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("Mendeteksi wajah dari foto...", style = MaterialTheme.typography.bodySmall)
                            }
                        }

                        if (!facePhotoError.isNullOrBlank()) {
                            Text(
                                text = facePhotoError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { showFaceCameraDialog = true },
                                enabled = !facePhotoProcessing,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("student_face_camera_button")
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Kamera HP/USB",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    galleryFaceLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !facePhotoProcessing,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .testTag("student_face_gallery_button")
                            ) {
                                Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Foto Galeri",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        if (faceTemplate.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = {
                                        faceTemplate = ""
                                        facePhotoBase64 = ""
                                        faceEnrolledAt = ""
                                        facePhotoError = null
                                    },
                                    modifier = Modifier.testTag("student_face_clear_button")
                                ) {
                                    Text("Hapus Foto Wajah", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = nis.isNotBlank() && fullName.isNotBlank() && isClassValid && !facePhotoProcessing,
                onClick = {
                    val finalQr = qrCode.trim().ifEmpty { "ABSENKU:${nis.trim()}" }
                    if (useManualClass) {
                        val newClass = SchoolClass(
                            name = manualClassName.trim(),
                            gradeLevel = manualGradeLevel.trim(),
                            homeroomTeacher = manualHomeroomTeacher.trim(),
                            homeroomWhatsapp = manualHomeroomWhatsapp.trim()
                        )
                        onSave(
                            (existing ?: Student()).copy(
                                nis = nis.trim(),
                                fullName = fullName.trim(),
                                classId = "",
                                className = newClass.name,
                                rfidUid = rfidUid.trim(),
                                qrCode = finalQr,
                                parentPhone = parentPhone.trim(),
                                faceTemplate = faceTemplate,
                                facePhotoBase64 = facePhotoBase64,
                                faceEnrolledAt = faceEnrolledAt
                            ),
                            newClass
                        )
                    } else {
                        val cls = selectedClass ?: return@Button
                        onSave(
                            (existing ?: Student()).copy(
                                nis = nis.trim(),
                                fullName = fullName.trim(),
                                classId = cls.id,
                                className = cls.name,
                                rfidUid = rfidUid.trim(),
                                qrCode = finalQr,
                                parentPhone = parentPhone.trim(),
                                faceTemplate = faceTemplate,
                                facePhotoBase64 = facePhotoBase64,
                                faceEnrolledAt = faceEnrolledAt
                            ),
                            null
                        )
                    }
                },
                modifier = Modifier.testTag("student_save_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun QuickStudentFaceDialog(
    student: Student,
    onSaveFace: (template: String, photoBase64: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var template by remember(student.id) { mutableStateOf(student.faceTemplate) }
    var photoBase64 by remember(student.id) { mutableStateOf(student.facePhotoBase64) }
    var showCameraCapture by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val thumbBmp = remember(photoBase64) {
        FaceRecognitionHelper.decodeBase64Thumbnail(photoBase64)?.asImageBitmap()
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessing = true
            errorMessage = null
            scope.launch {
                val extracted = withContext(Dispatchers.IO) {
                    val bmp = FaceRecognitionHelper.decodeBitmapFromUri(context, uri)
                        ?: return@withContext null
                    try {
                        FaceRecognitionHelper.extractFaceFromBitmap(bmp, tryRotationsIfNeeded = true)
                    } finally {
                        bmp.recycle()
                    }
                }
                isProcessing = false
                if (extracted == null) {
                    errorMessage = "Gagal membuka foto dari galeri."
                } else if (!extracted.faceDetected) {
                    errorMessage = extracted.message
                } else {
                    template = extracted.template
                    photoBase64 = extracted.thumbnailBase64
                    errorMessage = null
                }
            }
        }
    }

    if (showCameraCapture) {
        FaceCameraCaptureDialog(
            studentName = student.fullName,
            onCaptured = { extracted ->
                template = extracted.template
                photoBase64 = extracted.thumbnailBase64
                errorMessage = null
                showCameraCapture = false
            },
            onDismiss = { showCameraCapture = false }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Foto Wajah Face ID") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${student.fullName} • ${student.className}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = if (template.isNotBlank()) StatusPresentBg else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(112.dp)
                ) {
                    if (thumbBmp != null) {
                        Image(
                            bitmap = thumbBmp,
                            contentDescription = "Foto wajah ${student.fullName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Face,
                                contentDescription = "Belum ada foto wajah",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (template.isNotBlank()) {
                        "Wajah siap digunakan untuk verifikasi absen Face ID."
                    } else {
                        "Belum ada foto wajah. Pilih foto siswa atau ambil langsung lewat kamera HP / USB."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (template.isNotBlank()) StatusPresentColor else MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isProcessing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("Memproses foto wajah...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showCameraCapture = true },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_face_camera_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kamera", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_face_gallery_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Galeri", maxLines = 1)
                    }
                }

                if (template.isNotBlank()) {
                    TextButton(
                        onClick = {
                            template = ""
                            photoBase64 = ""
                            errorMessage = null
                        },
                        modifier = Modifier.testTag("quick_face_clear_button")
                    ) {
                        Text("Hapus Data Wajah", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isProcessing,
                onClick = { onSaveFace(template, photoBase64) },
                modifier = Modifier.testTag("quick_face_save_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun ClassFormDialog(
    existing: SchoolClass?,
    onDismiss: () -> Unit,
    onSave: (SchoolClass) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var gradeLevel by remember { mutableStateOf(existing?.gradeLevel ?: "X") }
    var homeroomTeacher by remember { mutableStateOf(existing?.homeroomTeacher ?: "") }
    var homeroomWhatsapp by remember { mutableStateOf(existing?.homeroomWhatsapp ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Tambah Kelas & Wali Kelas" else "Edit Kelas") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Kelas") },
                    placeholder = { Text("Contoh: X IPA 1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gradeLevel,
                    onValueChange = { gradeLevel = it },
                    label = { Text("Tingkat") },
                    placeholder = { Text("Contoh: X / XI / XII / 7") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = homeroomTeacher,
                    onValueChange = { homeroomTeacher = it },
                    label = { Text("Nama Wali Kelas") },
                    placeholder = { Text("Contoh: Ibu Siti Rahayu, S.Pd") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = homeroomWhatsapp,
                    onValueChange = { homeroomWhatsapp = it },
                    label = { Text("Nomor WhatsApp Wali Kelas") },
                    placeholder = { Text("Contoh: 081234567890") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && homeroomTeacher.isNotBlank(),
                onClick = {
                    onSave(
                        (existing ?: SchoolClass()).copy(
                            name = name.trim(),
                            gradeLevel = gradeLevel.trim().ifEmpty { "-" },
                            homeroomTeacher = homeroomTeacher.trim(),
                            homeroomWhatsapp = homeroomWhatsapp.trim()
                        )
                    )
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

@Composable
private fun QuickRfidAssignDialog(
    students: List<Student>,
    initialStudentId: String?,
    lastScannedRfidUid: String?,
    onConsumeRfidUid: () -> Unit,
    onSetRfidCaptureOnly: (Boolean) -> Unit,
    onAssignUid: (Student, String) -> Unit,
    onAutoGenerateMissingAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeStudents = remember(students) { students.filter { it.active } }
    val missingOnlyDefault = initialStudentId == null && activeStudents.any { it.rfidUid.isBlank() }
    var onlyMissingFilter by remember { mutableStateOf(missingOnlyDefault) }

    val queueList = remember(activeStudents, onlyMissingFilter) {
        if (onlyMissingFilter) activeStudents.filter { it.rfidUid.isBlank() } else activeStudents
    }

    var currentStudentId by remember {
        mutableStateOf(
            initialStudentId
                ?: activeStudents.firstOrNull { it.rfidUid.isBlank() }?.id
                ?: activeStudents.firstOrNull()?.id
        )
    }

    val currentIndex = remember(queueList, currentStudentId) {
        val idx = queueList.indexOfFirst { it.id == currentStudentId }
        if (idx >= 0) idx else 0
    }
    val currentStudent = queueList.getOrNull(currentIndex)
    var uidInput by remember(currentStudent?.id) { mutableStateOf(currentStudent?.rfidUid ?: "") }
    var lastBoundInfo by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onSetRfidCaptureOnly(true)
        onDispose { onSetRfidCaptureOnly(false) }
    }

    fun advanceAfterBind(boundStudent: Student, boundUid: String) {
        lastBoundInfo = "${boundStudent.fullName} -> $boundUid"
        val nextMissing = activeStudents.firstOrNull {
            it.id != boundStudent.id && it.rfidUid.isBlank()
        }
        val nextInQueue = queueList.getOrNull(currentIndex + 1)
        currentStudentId = (nextMissing ?: nextInQueue)?.id ?: boundStudent.id
    }

    LaunchedEffect(lastScannedRfidUid, currentStudent?.id) {
        val scanned = lastScannedRfidUid
        val target = currentStudent
        if (!scanned.isNullOrBlank() && target != null) {
            uidInput = scanned
            onAssignUid(target, scanned)
            onConsumeRfidUid()
            advanceAfterBind(target, scanned)
        }
    }

    val missingTotal = activeStudents.count { it.rfidUid.isBlank() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Input Kartu RFID Cepat",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = onlyMissingFilter,
                        onClick = { onlyMissingFilter = true },
                        label = { Text("Belum Punya RFID ($missingTotal)") }
                    )
                    FilterChip(
                        selected = !onlyMissingFilter,
                        onClick = { onlyMissingFilter = false },
                        label = { Text("Semua (${activeStudents.size})") }
                    )
                }

                if (lastBoundInfo != null) {
                    Surface(
                        color = StatusPresentBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusPresentColor, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Tersimpan: $lastBoundInfo (lanjut otomatis)",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusPresentColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (currentStudent == null) {
                    Surface(
                        color = StatusPresentBg.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusPresentColor, modifier = Modifier.size(32.dp))
                            Text(
                                text = "Semua Siswa Sudah Mempunyai UID RFID!",
                                style = MaterialTheme.typography.titleSmall,
                                color = StatusPresentColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Pilih filter 'Semua' di atas jika ingin mengganti kartu siswa tertentu.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Siswa ${currentIndex + 1} dari ${queueList.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = currentStudent.fullName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "NIS ${currentStudent.nis} • ${currentStudent.className}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row {
                                    IconButton(
                                        enabled = currentIndex > 0,
                                        onClick = {
                                            queueList.getOrNull(currentIndex - 1)?.let { currentStudentId = it.id }
                                        }
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Siswa Sebelumnya")
                                    }
                                    IconButton(
                                        enabled = currentIndex < queueList.lastIndex,
                                        onClick = {
                                            queueList.getOrNull(currentIndex + 1)?.let { currentStudentId = it.id }
                                        }
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Siswa Berikutnya")
                                    }
                                }
                            }

                            Text(
                                text = "Tempelkan kartu RFID ke belakang HP (NFC) — langsung tersimpan & pindah ke siswa berikutnya!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            OutlinedTextField(
                                value = uidInput,
                                onValueChange = { uidInput = it.uppercase() },
                                label = { Text("UID Kartu (Tap NFC / Reader USB / Ketik)") },
                                placeholder = { Text("04A1B2C3") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val clean = RfidUidGenerator.normalizeUid(uidInput)
                                        if (clean.isNotEmpty()) {
                                            onAssignUid(currentStudent, clean)
                                            advanceAfterBind(currentStudent, clean)
                                        }
                                    }
                                ),
                                trailingIcon = {
                                    TextButton(onClick = {
                                        uidInput = RfidUidGenerator.generateUniqueUid(activeStudents.map { it.rfidUid })
                                    }) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Otomatis")
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_rfid_uid_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val autoUid = RfidUidGenerator.generateUniqueUid(activeStudents.map { it.rfidUid })
                                        uidInput = autoUid
                                        onAssignUid(currentStudent, autoUid)
                                        advanceAfterBind(currentStudent, autoUid)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("UID Auto", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Button(
                                    enabled = uidInput.isNotBlank(),
                                    onClick = {
                                        val clean = RfidUidGenerator.normalizeUid(uidInput)
                                        onAssignUid(currentStudent, clean)
                                        advanceAfterBind(currentStudent, clean)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1.1f)
                                        .heightIn(min = 44.dp)
                                ) {
                                    Text("Simpan & Lanjut", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                if (queueList.isNotEmpty()) {
                    Text(
                        text = "Atau ketuk siswa dari daftar (${queueList.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 90.dp, max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(queueList, key = { it.id }) { stu ->
                            val selected = stu.id == currentStudent?.id
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { currentStudentId = stu.id }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${stu.fullName} (${stu.className})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = stu.rfidUid.ifBlank { "Kosong" },
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (stu.rfidUid.isNotBlank()) StatusPresentColor else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (missingTotal > 0) {
                        FilledTonalButton(
                            onClick = onAutoGenerateMissingAll,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Auto Semua ($missingTotal)", maxLines = 1)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Button(onClick = onDismiss) {
                        Text("Selesai")
                    }
                }
            }
        }
    }
}

