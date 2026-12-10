package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.model.AuthorizedTeacher
import com.example.data.model.Holiday
import com.example.data.model.HolidayCategory
import com.example.data.model.LanServerStatus
import com.example.data.model.PcServerEndpoint
import com.example.data.model.PcSyncStatus
import com.example.data.model.ServerPreferences
import com.example.data.model.UsbReaderStatus
import com.example.ui.auth.GoogleAuthHelper
import com.example.ui.components.CameraQrCaptureDialog
import com.example.ui.components.SimpleQrDisplayDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusHolidayBg
import com.example.ui.theme.StatusHolidayColor
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateColor
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.SchoolDashboardData
import com.example.util.DateTimeUtils
import com.example.util.PcPairingUtils
import com.example.util.PcPwaHtmlBuilder
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    data: SchoolDashboardData,
    serverPreferences: ServerPreferences,
    lanServerStatus: LanServerStatus,
    pcSyncStatus: PcSyncStatus,
    authorizedTeachers: List<AuthorizedTeacher>,
    usbReaderStatus: UsbReaderStatus = UsbReaderStatus(),
    onRefreshUsbReader: () -> Unit = {},
    isAdmin: Boolean = true,
    viewModel: AttendanceViewModel,
    onOpenTutorial: () -> Unit = {},
    onOpenHostingTutorial: () -> Unit = onOpenTutorial,
    onOpenOnlinePwa: () -> Unit = {},
    onExportWebHostingZip: () -> Unit = {},
    onShareWebHostingZip: () -> Unit = {},
    onExportPcScript: () -> Unit = {},
    onExportPcZip: () -> Unit = {},
    onExportPcBat: () -> Unit = {},
    onExportPcSh: () -> Unit = {},
    onSharePcDesktopZip: () -> Unit = {},
    onSharePcAppInstaller: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val userEmail = remember { Firebase.auth.currentUser?.email ?: viewModel.signedInEmail.ifBlank { "Akun Google Aktif" } }

    // Multi-HP & Teacher/Admin access state
    var teacherEmailInput by remember { mutableStateOf("") }
    var teacherNameInput by remember { mutableStateOf("") }
    var selectedMemberRole by remember { mutableStateOf("GURU") }
    var joinCodeInput by remember { mutableStateOf("") }
    var showServerQrDialog by remember { mutableStateOf(false) }
    var showScanJoinQrDialog by remember { mutableStateOf(false) }
    var qrUrlToShare by remember { mutableStateOf<String?>(null) }
    var showScanPcEndpointQr by remember { mutableStateOf(false) }

    // Schedule state
    var schoolName by remember(data.settings.schoolName) { mutableStateOf(data.settings.schoolName) }
    var startHourText by remember(data.settings.startHour) { mutableStateOf(data.settings.startHour.toString().padStart(2, '0')) }
    var startMinuteText by remember(data.settings.startMinute) { mutableStateOf(data.settings.startMinute.toString().padStart(2, '0')) }
    var toleranceText by remember(data.settings.lateToleranceMinutes) { mutableStateOf(data.settings.lateToleranceMinutes.toString()) }
    var fridayHoliday by remember(data.settings.fridayHoliday) { mutableStateOf(data.settings.fridayHoliday) }
    var saturdayHoliday by remember(data.settings.saturdayHoliday) { mutableStateOf(data.settings.saturdayHoliday) }
    var sundayHoliday by remember(data.settings.sundayHoliday) { mutableStateOf(data.settings.sundayHoliday) }
    var breakAttendanceEnabled by remember(data.settings.breakAttendanceEnabled) { mutableStateOf(data.settings.breakAttendanceEnabled) }
    var breakReturnHourText by remember(data.settings.breakReturnHour) { mutableStateOf(data.settings.breakReturnHour.toString().padStart(2, '0')) }
    var breakReturnMinuteText by remember(data.settings.breakReturnMinute) { mutableStateOf(data.settings.breakReturnMinute.toString().padStart(2, '0')) }
    var breakToleranceText by remember(data.settings.breakToleranceMinutes) { mutableStateOf(data.settings.breakToleranceMinutes.toString()) }
    var faceIdEnabled by remember(data.settings.faceIdEnabled) { mutableStateOf(data.settings.faceIdEnabled) }
    var faceMatchThreshold by remember(data.settings.faceMatchThreshold) {
        mutableIntStateOf(data.settings.faceMatchThreshold.coerceIn(30, 95))
    }

    // Server preferences state
    var lanPortText by remember(serverPreferences.lanServerPort) { mutableStateOf(serverPreferences.lanServerPort.toString()) }
    var pcUrl by remember(serverPreferences.pcServerUrl) { mutableStateOf(serverPreferences.pcServerUrl) }
    var pcApiKey by remember(serverPreferences.pcApiKey) { mutableStateOf(serverPreferences.pcApiKey) }
    var hostedUrlInput by remember(serverPreferences.hostedWebUrl) {
        mutableStateOf(serverPreferences.hostedWebUrl.ifBlank { PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL })
    }
    var showCustomHostingUrl by remember { mutableStateOf(false) }
    var showManualPcUrl by remember { mutableStateOf(false) }
    var showDisconnectPcDialog by remember { mutableStateOf(false) }
    var disconnectTargetPc by remember { mutableStateOf<PcServerEndpoint?>(null) }
    var showDisconnectSchoolDialog by remember { mutableStateOf(false) }

    // Add Holiday dialog state
    var showAddHolidayDialog by remember { mutableStateOf(false) }

    if (showServerQrDialog) {
        val schoolLabel = data.settings.schoolName.ifBlank { "Sekolah" }
        SimpleQrDisplayDialog(
            title = "Kode Server AbsenKu",
            subtitle = "Guru lain cukup scan QR ini atau masukkan kode di HP masing-masing (pastikan email Google guru sudah ditambahkan oleh Akun Server Utama).",
            payload = "ABSENKU_SERVER:${viewModel.serverCode}",
            displayCode = viewModel.serverCode,
            shareText = "Gabung ke Server AbsenKu ($schoolLabel) untuk 1 Rekapan Bersama!\nKode Server: ${viewModel.serverCode}\nAtau kirim email Google Anda agar diundang oleh Akun Server Utama.",
            onDismiss = { showServerQrDialog = false }
        )
    }

    qrUrlToShare?.let { url ->
        SimpleQrDisplayDialog(
            title = "QR Link Server PC",
            subtitle = "Scan atau kirim link ini untuk membuka Panel Kontrol PC AbsenKu.",
            payload = url,
            displayCode = url,
            shareText = "Buka Panel Kontrol PC AbsenKu di browser komputer:\n$url",
            onDismiss = { qrUrlToShare = null }
        )
    }

    if (showScanJoinQrDialog) {
        CameraQrCaptureDialog(
            title = "Scan QR Kode Server",
            hint = "Arahkan kamera ke QR Kode Server (format SRV-XXXXXX) di HP Akun Server Utama.",
            placeholderText = "Atau ketik Kode Server (SRV-XXXXXX)",
            onValidateError = { raw ->
                val t = raw.trim()
                when {
                    t.startsWith("ABSENKU_PC|", ignoreCase = true) ||
                        t.startsWith("http://", ignoreCase = true) ||
                        t.startsWith("https://", ignoreCase = true) ->
                        "Ini QR/URL Server PC. Untuk sambung PC, gunakan tombol Scan QR Server PC."
                    else -> null
                }
            },
            onResult = { raw ->
                showScanJoinQrDialog = false
                val cleaned = raw.trim()
                    .removePrefix("ABSENKU_SERVER:")
                    .removePrefix("absenku_server:")
                    .trim()
                    .uppercase()
                joinCodeInput = cleaned
                viewModel.joinServerByCode(cleaned)
            },
            onDismiss = { showScanJoinQrDialog = false }
        )
    }

    if (showScanPcEndpointQr) {
        CameraQrCaptureDialog(
            title = "Scan QR Server PC (1-Langkah)",
            hint = "Arahkan kamera ke Kode QR yang tampil di jendela Aplikasi Desktop AbsenKu Server PC atau Dashboard Browser.",
            onValidateError = { raw ->
                val parsed = PcPairingUtils.parseQrPayload(raw)
                if (parsed.errorMessage != null || parsed.endpointUrl.isBlank()) {
                    parsed.errorMessage ?: "QR Server PC tidak valid."
                } else {
                    null
                }
            },
            onResult = { raw ->
                showScanPcEndpointQr = false
                val (ok, msg) = viewModel.connectPcServerFromQr(raw)
                Toast.makeText(
                    context,
                    msg,
                    if (ok) Toast.LENGTH_SHORT else Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { showScanPcEndpointQr = false }
        )
    }

    if (showDisconnectPcDialog) {
        val activeCount = serverPreferences.activePcServers.size
        AlertDialog(
            onDismissRequest = { showDisconnectPcDialog = false },
            title = { Text("Putuskan Semua Server PC?") },
            text = {
                Text(
                    "Koneksi permanen ke $activeCount Server PC akan dihapus dari HP ini dan Cloud Admin. Anda dapat menambahkannya kembali kapan saja dengan 1x scan QR."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectPcDialog = false
                        viewModel.disconnectPcServer(serverId = null)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_disconnect_pc_button")
                ) {
                    Text("Putuskan Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectPcDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    disconnectTargetPc?.let { target ->
        AlertDialog(
            onDismissRequest = { disconnectTargetPc = null },
            title = { Text("Putuskan ${target.serverName.ifBlank { "Server PC" }}?") },
            text = {
                Text(
                    "Hanya PC ini (${target.endpointUrl}) yang akan diputuskan. PC lain yang terhubung tetap aktif dan sinkron."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        disconnectTargetPc = null
                        viewModel.disconnectPcServer(serverId = target.id)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Putuskan")
                }
            },
            dismissButton = {
                TextButton(onClick = { disconnectTargetPc = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showDisconnectSchoolDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectSchoolDialog = false },
            title = { Text("Putuskan dari Server Sekolah?") },
            text = {
                Text(
                    "Selama tidak diputuskan, HP ini selalu tersimpan permanen sebagai pengabsen di Server Sekolah. Yakin ingin keluar dari server saat ini?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDisconnectSchoolDialog = false
                        viewModel.disconnectFromJoinedServer()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Putuskan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectSchoolDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showAddHolidayDialog) {
        AddHolidayDialog(
            onDismiss = { showAddHolidayDialog = false },
            onSave = { holiday ->
                viewModel.saveHoliday(holiday)
                showAddHolidayDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Multi-HP & Dedicated Server Google Account
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isAdmin) Icons.Default.AdminPanelSettings else Icons.Default.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Akun Server, Admin & Multi-HP (1 Rekapan)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }

                    // Role & Active Workspace Summary
                    Surface(
                        color = if (isAdmin) StatusPresentBg.copy(alpha = 0.72f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (isAdmin) StatusPresentColor else MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = when {
                                            viewModel.isServerOwner -> "Akun Server Utama (Owner)"
                                            isAdmin -> "Akun Admin Tambahan (Akses Penuh)"
                                            else -> "Akun Google Guru (1 Rekapan)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = viewModel.serverCode,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Text(
                                text = "Akun Google HP ini: $userEmail",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )

                            val schoolTitle = serverPreferences.joinedServerSchoolName.ifBlank { data.settings.schoolName }
                            val ownerEmailLabel = serverPreferences.joinedServerOwnerEmail.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                            when {
                                viewModel.isServerOwner -> {
                                    Text(
                                        text = "HP ini mengelola penuh jadwal, data siswa, Server PC, akun Admin/Guru, dan menjadi pusat 1 rekapan bersama.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                isAdmin -> {
                                    Text(
                                        text = "Anda berstatus Admin di Server: $schoolTitle$ownerEmailLabel. Anda memiliki akses penuh mengelola siswa, jadwal, hari libur, Server PC, serta menambah akun Guru/Admin.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "Terhubung ke Server: $schoolTitle$ownerEmailLabel. Semua scan RFID/QR dari HP Anda & HP guru lain langsung masuk menjadi 1 rekapan real-time.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showServerQrDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .testTag("share_server_code_button")
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("QR & Kode", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        copyToClipboard(context, "Email Google", userEmail)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Salin Email", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    if (!viewModel.isServerOwner) {
                        OutlinedButton(
                            onClick = { showDisconnectSchoolDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("disconnect_server_button")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Putuskan dari Server Sekolah")
                        }
                    }

                    if (isAdmin) {
                        // Teacher & Co-Admin Whitelist Management
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Tambah Akun Google Guru / Admin",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Text(
                            text = "Tambahkan email Google Guru (scan & rekap) atau Admin Tambahan (akses penuh kelola siswa, jadwal, libur, Server PC & tambah akun).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = teacherEmailInput,
                            onValueChange = { teacherEmailInput = it },
                            label = { Text("Email Google Guru / Admin") },
                            placeholder = { Text("contoh: admin.kurikulum@gmail.com") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("teacher_email_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedMemberRole == "GURU",
                                onClick = { selectedMemberRole = "GURU" },
                                label = { Text("Akun Guru", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("role_chip_guru")
                            )
                            FilterChip(
                                selected = selectedMemberRole == "ADMIN",
                                onClick = { selectedMemberRole = "ADMIN" },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.AdminPanelSettings,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Akun Admin", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("role_chip_admin")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = teacherNameInput,
                                onValueChange = { teacherNameInput = it },
                                label = { Text("Nama Lengkap (Opsional)") },
                                placeholder = { Text("Pak Budi / Wakasek") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val cleanEmail = teacherEmailInput.trim()
                                    if (cleanEmail.isNotBlank()) {
                                        viewModel.addAuthorizedTeacher(
                                            email = cleanEmail,
                                            name = teacherNameInput.trim(),
                                            role = selectedMemberRole
                                        )
                                        teacherEmailInput = ""
                                        teacherNameInput = ""
                                    }
                                },
                                enabled = teacherEmailInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 52.dp)
                                    .testTag("add_teacher_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tambah", maxLines = 1, softWrap = false)
                            }
                        }

                        if (authorizedTeachers.isEmpty()) {
                            Text(
                                text = "Belum ada akun guru/admin tambahan. Saat mereka login dengan akun Google yang sudah didaftarkan, HP otomatis terhubung ke server ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                authorizedTeachers.forEach { teacher ->
                                    val memberIsAdmin = teacher.role.equals("ADMIN", ignoreCase = true)
                                    val isSelfMember = teacher.teacherEmail.equals(userEmail, ignoreCase = true)
                                    Surface(
                                        color = if (memberIsAdmin) StatusPresentBg.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = teacher.teacherName.ifBlank { teacher.teacherEmail.substringBefore('@') },
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Surface(
                                                        color = if (memberIsAdmin) StatusPresentColor else MaterialTheme.colorScheme.primary,
                                                        shape = RoundedCornerShape(999.dp)
                                                    ) {
                                                        Text(
                                                            text = if (memberIsAdmin) "ADMIN" else "GURU",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onPrimary,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = teacher.teacherEmail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (!isSelfMember) {
                                                TextButton(
                                                    onClick = { viewModel.toggleAuthorizedRole(teacher) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = if (memberIsAdmin) "Jadikan Guru" else "Jadikan Admin",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                                IconButton(onClick = { viewModel.removeAuthorizedTeacher(teacher.teacherEmail) }) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Cabut akses akun",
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

                    HorizontalDivider()

                    // Join Dedicated Server by Code / QR (available to any phone)
                    Text(
                        text = if (isAdmin) "Atau Hubungkan HP Ini ke Server Sekolah Lain" else "Pindah / Gabung ke Server Sekolah Lain",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase() },
                            label = { Text("Kode Server (SRV-XXXXXX)") },
                            placeholder = { Text("SRV-A1B2C3") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { showScanJoinQrDialog = true }) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR Kode Server")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("join_server_code_input")
                        )
                        Button(
                            onClick = {
                                if (joinCodeInput.isNotBlank()) {
                                    viewModel.joinServerByCode(joinCodeInput.trim())
                                }
                            },
                            enabled = joinCodeInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("join_server_code_button")
                        ) {
                            Text("Gabung", maxLines = 1, softWrap = false)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            GoogleAuthHelper.signOut(credentialManager, scope)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ganti Akun Google / Keluar")
                    }
                }
            }
        }

        // 2. Schedule & Late Tolerance
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Jam Masuk & Keterlambatan",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isAdmin) {
                            OwnerLockChip()
                        }
                    }

                    OutlinedTextField(
                        value = schoolName,
                        onValueChange = { schoolName = it },
                        enabled = isAdmin,
                        label = { Text("Nama Sekolah") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = startHourText,
                            onValueChange = { startHourText = it.filter { c -> c.isDigit() }.take(2) },
                            enabled = isAdmin,
                            label = { Text("Jam Masuk") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = startMinuteText,
                            onValueChange = { startMinuteText = it.filter { c -> c.isDigit() }.take(2) },
                            enabled = isAdmin,
                            label = { Text("Menit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toleranceText,
                            onValueChange = { toleranceText = it.filter { c -> c.isDigit() }.take(3) },
                            enabled = isAdmin,
                            label = { Text("Toleransi (mnt)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hari Jumat Libur", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Aktifkan jika sekolah libur setiap hari Jumat (bukan Minggu).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = fridayHoliday,
                            enabled = isAdmin,
                            onCheckedChange = { fridayHoliday = it },
                            modifier = Modifier.testTag("friday_holiday_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hari Sabtu Libur", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = saturdayHoliday,
                            enabled = isAdmin,
                            onCheckedChange = { saturdayHoliday = it },
                            modifier = Modifier.testTag("saturday_holiday_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hari Minggu Libur", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = sundayHoliday,
                            enabled = isAdmin,
                            onCheckedChange = { sundayHoliday = it },
                            modifier = Modifier.testTag("sunday_holiday_switch")
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Absen Setelah Istirahat", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Catat jam masuk sesi kedua setelah istirahat tanpa menimpa absen pagi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = breakAttendanceEnabled,
                            enabled = isAdmin,
                            onCheckedChange = { breakAttendanceEnabled = it },
                            modifier = Modifier.testTag("break_attendance_switch")
                        )
                    }

                    if (breakAttendanceEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = breakReturnHourText,
                                onValueChange = { breakReturnHourText = it.filter { c -> c.isDigit() }.take(2) },
                                enabled = isAdmin,
                                label = { Text("Jam Istirahat") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = breakReturnMinuteText,
                                onValueChange = { breakReturnMinuteText = it.filter { c -> c.isDigit() }.take(2) },
                                enabled = isAdmin,
                                label = { Text("Menit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = breakToleranceText,
                                onValueChange = { breakToleranceText = it.filter { c -> c.isDigit() }.take(3) },
                                enabled = isAdmin,
                                label = { Text("Toleransi (mnt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                        }
                        val previewBreakSettings = data.settings.copy(
                            breakReturnHour = (breakReturnHourText.toIntOrNull() ?: 10).coerceIn(0, 23),
                            breakReturnMinute = (breakReturnMinuteText.toIntOrNull() ?: 15).coerceIn(0, 59),
                            breakToleranceMinutes = (breakToleranceText.toIntOrNull() ?: 10).coerceIn(0, 180)
                        )
                        Text(
                            text = "Batas masuk tepat waktu setelah istirahat: pukul ${DateTimeUtils.formatBreakDeadlineTime(previewBreakSettings)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Face, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Verifikasi Face ID Saat Absen", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Cocokkan wajah langsung dengan foto siswa saat tap RFID / QR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = faceIdEnabled,
                            enabled = isAdmin,
                            onCheckedChange = { faceIdEnabled = it },
                            modifier = Modifier.testTag("settings_face_id_switch")
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Minimal Deteksi / Kemiripan Wajah",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$faceMatchThreshold%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = faceMatchThreshold.toFloat(),
                            onValueChange = { faceMatchThreshold = it.toInt().coerceIn(30, 95) },
                            valueRange = 30f..95f,
                            enabled = isAdmin,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("face_threshold_slider")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(30 to "30% (Peka)", 50 to "50% (Sedang)", 70 to "70% (Ketat)").forEach { (preset, label) ->
                                FilterChip(
                                    selected = faceMatchThreshold == preset,
                                    onClick = { if (isAdmin) faceMatchThreshold = preset },
                                    enabled = isAdmin,
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Surface(
                        color = if (usbReaderStatus.connected) StatusPresentBg else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Usb,
                                    contentDescription = "Status USB RFID Reader",
                                    tint = if (usbReaderStatus.connected) StatusPresentColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (usbReaderStatus.connected) {
                                            "USB QR & RFID: ${usbReaderStatus.deviceName.ifBlank { "Terhubung" }}"
                                        } else {
                                            "USB QR & RFID Reader (HC-P10 / HID / OTG)"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (usbReaderStatus.lastReadUid.isNotBlank()) {
                                            "${usbReaderStatus.modeLabel} • Terakhir: ${usbReaderStatus.lastReadUid}"
                                        } else {
                                            usbReaderStatus.modeLabel
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(
                                onClick = onRefreshUsbReader,
                                modifier = Modifier.testTag("refresh_usb_reader_button")
                            ) {
                                Text("Cek USB")
                            }
                        }
                    }

                    Button(
                        onClick = {
                            viewModel.saveSettings(
                                data.settings.copy(
                                    schoolName = schoolName,
                                    startHour = (startHourText.toIntOrNull() ?: 7).coerceIn(0, 23),
                                    startMinute = (startMinuteText.toIntOrNull() ?: 0).coerceIn(0, 59),
                                    lateToleranceMinutes = (toleranceText.toIntOrNull() ?: 15).coerceIn(0, 180),
                                    fridayHoliday = fridayHoliday,
                                    saturdayHoliday = saturdayHoliday,
                                    sundayHoliday = sundayHoliday,
                                    breakAttendanceEnabled = breakAttendanceEnabled,
                                    breakReturnHour = (breakReturnHourText.toIntOrNull() ?: 10).coerceIn(0, 23),
                                    breakReturnMinute = (breakReturnMinuteText.toIntOrNull() ?: 15).coerceIn(0, 59),
                                    breakToleranceMinutes = (breakToleranceText.toIntOrNull() ?: 10).coerceIn(0, 180),
                                    faceIdEnabled = faceIdEnabled,
                                    faceMatchThreshold = faceMatchThreshold.coerceIn(30, 95)
                                )
                            )
                        },
                        enabled = isAdmin,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_schedule_button")
                    ) {
                        Text(if (isAdmin) "Simpan Pengaturan Jadwal" else "Dikunci (Khusus Akun Admin)")
                    }
                }
            }
        }

        // 3. Holiday Management
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.EventBusy, contentDescription = null, tint = StatusHolidayColor)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Hari Libur Siswa",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isAdmin) {
                            OutlinedButton(
                                onClick = { showAddHolidayDialog = true },
                                modifier = Modifier.testTag("add_holiday_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tambah", maxLines = 1, softWrap = false)
                            }
                        } else {
                            OwnerLockChip()
                        }
                    }

                    if (data.holidays.isEmpty()) {
                        Text(
                            text = "Belum ada hari libur khusus yang ditambahkan. Akhir pekan diatur dari toggle di atas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        data.holidays.forEach { holiday ->
                            Surface(
                                color = StatusHolidayBg.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = holiday.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = StatusHolidayColor
                                        )
                                        Text(
                                            text = "${DateTimeUtils.formatDateLong(holiday.dateKey)} • ${holiday.categoryEnum().label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (isAdmin) {
                                        IconButton(onClick = { viewModel.deleteHoliday(holiday.id) }) {
                                            Icon(
                                                Icons.Default.DeleteOutline,
                                                contentDescription = "Hapus hari libur",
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

        // 4. Server Cloud & Komputer (PC) Sync
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Server Cloud & Komputer (PC)", style = MaterialTheme.typography.titleMedium)
                        }
                        TextButton(
                            onClick = onOpenTutorial,
                            modifier = Modifier.testTag("settings_tutorial_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tutorial PC")
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenTutorial,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lihat Panduan Step-by-Step Masuk Server PC")
                    }

                    // Cloud Firestore live banner
                    Surface(
                        color = StatusPresentBg,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Cloud Sync (Firebase Firestore): AKTIF",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusPresentColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Rekap gabungan semua HP tersimpan otomatis (${data.dailyRecaps.size} harian & ${data.monthlyRecaps.size} bulanan di Cloud).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedButton(
                                onClick = { viewModel.syncRecapToCloud() },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("settings_sync_cloud_recap_button")
                            ) {
                                Text("Sinkronkan Rekap ke Cloud Sekarang")
                            }
                        }
                    }

                    HorizontalDivider()

                    if (isAdmin) {
                        val onlineAutoConfigUrl = remember(
                            data,
                            serverPreferences,
                            viewModel.serverCode,
                            viewModel.workspaceOwnerId
                        ) {
                            viewModel.buildOnlinePwaLaunchUrl(data)
                        }

                        // Simplified Online Web PWA & Self-Hosting Card
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Language,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Web Online (PWA) & Hosting",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Surface(
                                        color = StatusPresentBg,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = "Siap ${viewModel.serverCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusPresentColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "Pilih cara paling nyaman: langsung buka versi Online (siap pakai & bisa diinstall di PC mana saja), atau unduh Paket ZIP untuk di-hosting sendiri.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                // Option 1: Direct Open Online PWA (Easiest)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "1. Buka Langsung Web Online (Paling Simpel)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Button(
                                            onClick = onOpenOnlinePwa,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("open_online_pwa_button")
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.OpenInNew,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Buka Web Online Sekarang",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    copyToClipboard(context, "Link Web Online PWA", onlineAutoConfigUrl)
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("copy_online_pwa_url_button")
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Salin Link PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = { qrUrlToShare = onlineAutoConfigUrl },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("qr_online_pwa_button")
                                            ) {
                                                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("QR Buka PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }

                                // Option 2: Download Hosting Package (.zip)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "2. Unduh Paket Hosting Sendiri (.zip)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.secondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Sudah berisi akun, kode sekolah, & panduan upload ke Netlify Drop / Firebase / cPanel.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = onExportWebHostingZip,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1.2f)
                                                    .testTag("export_web_hosting_zip_button")
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Unduh ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = onShareWebHostingZip,
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(0.9f)
                                                    .testTag("share_web_hosting_zip_button")
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Kirim ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = onOpenHostingTutorial,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_hosting_tutorial_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Tutorial Buka Web & Upload Hosting",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                TextButton(
                                    onClick = { showCustomHostingUrl = !showCustomHostingUrl },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = if (showCustomHostingUrl) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (showCustomHostingUrl) "Sembunyikan Domain Hosting" else "Pakai Domain Hosting Sendiri (Opsional)")
                                }

                                if (showCustomHostingUrl) {
                                    OutlinedTextField(
                                        value = hostedUrlInput,
                                        onValueChange = { hostedUrlInput = it },
                                        label = { Text("Domain Web Hosting Sekolah") },
                                        placeholder = { Text(PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.saveHostedWebUrl(hostedUrlInput) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Simpan Domain")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                hostedUrlInput = PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL
                                                viewModel.saveHostedWebUrl(PcPwaHtmlBuilder.DEFAULT_HOSTED_PWA_URL)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(0.75f)
                                        ) {
                                            Text("Default")
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // Embedded LAN / Tailscale Server (Host inside Android)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Lan, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Server Kontrol PC di HP (Wi-Fi / Tailscale)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Buka dari browser PC satu Wi-Fi atau beda jaringan via Tailscale (100.x.x.x)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = serverPreferences.lanServerEnabled,
                                onCheckedChange = { enabled ->
                                    val port = (lanPortText.toIntOrNull() ?: 8088).coerceIn(1024, 65535)
                                    viewModel.updateServerPreferences(
                                        serverPreferences.copy(lanServerEnabled = enabled, lanServerPort = port)
                                    )
                                },
                                modifier = Modifier.testTag("lan_server_switch")
                            )
                        }

                        if (serverPreferences.lanServerEnabled) {
                            val urlsToShow = lanServerStatus.allUrls.filter { it.isNotBlank() }
                                .ifEmpty { listOfNotNull(lanServerStatus.url.takeIf { it.isNotBlank() }) }
                            val primaryUrl = urlsToShow.firstOrNull { it.startsWith("http://100.") }
                                ?: urlsToShow.firstOrNull().orEmpty()
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            !lanServerStatus.running -> "Menyiapkan server..."
                                            urlsToShow.isEmpty() -> "Menunggu Wi-Fi / Hotspot / Tailscale HP"
                                            else -> "Panel Kontrol PC Aktif (${lanServerStatus.requestsServed} request)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (urlsToShow.isEmpty()) {
                                        Text(
                                            text = "Aktifkan Wi-Fi, Hotspot HP, atau Tailscale agar alamat IP LAN muncul (aplikasi tidak menggunakan localhost / 127.0.0.1).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        urlsToShow.forEach { targetUrl ->
                                            val tag = if (targetUrl.startsWith("http://100.")) " (Tailscale / Beda Jaringan)" else ""
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "$targetUrl$tag",
                                                    fontFamily = JetBrainsMono,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(onClick = {
                                                    copyToClipboard(context, "AbsenKu Server URL", targetUrl)
                                                }) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin URL Server", modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(onClick = { qrUrlToShare = targetUrl }) {
                                                    Icon(Icons.Default.QrCode2, contentDescription = "QR Link Server PC", modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(
                                                            Intent.EXTRA_TEXT,
                                                            "Buka Dashboard Kontrol PC AbsenKu di browser komputer:\n$primaryUrl\n(Cetak QR: $primaryUrl/print-qr)"
                                                        )
                                                    }
                                                    context.startActivity(Intent.createChooser(intent, "Kirim Link PC ke WA / Aplikasi"))
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(1.1f)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Kirim Link PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            OutlinedButton(
                                                onClick = { qrUrlToShare = primaryUrl },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                                modifier = Modifier.weight(0.85f)
                                            ) {
                                                Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("QR Link", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // 1-Step QR Pairing & Permanent Multi-PC Connection
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Hubungkan Banyak Server PC (Multi-PC)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Scan QR dari beberapa komputer sekaligus (Ruang TU, Gerbang, Ruang Guru). Semua tersimpan permanen & sinkron bersamaan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val activePcs = serverPreferences.activePcServers
                        if (activePcs.isNotEmpty()) {
                            Surface(
                                color = StatusPresentBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = StatusPresentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${activePcs.size} PC TERHUBUNG PERMANEN",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = StatusPresentColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        if (pcSyncStatus.lastPushAt != null) {
                                            Text(
                                                text = pcSyncStatus.lastPushAt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    activePcs.forEach { ep ->
                                        val perResult = pcSyncStatus.perServerResults[ep.id]
                                        Surface(
                                            color = MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = ep.serverName.ifBlank { "Aplikasi Desktop Server PC" },
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = ep.endpointUrl,
                                                            fontFamily = JetBrainsMono,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(
                                                            onClick = { viewModel.syncTwoWayWithPcNow(serverId = ep.id) },
                                                            enabled = !pcSyncStatus.testing
                                                        ) {
                                                            Icon(
                                                                Icons.Default.Sync,
                                                                contentDescription = "Sinkron ${ep.serverName}",
                                                                tint = MaterialTheme.colorScheme.primary
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = { disconnectTargetPc = ep }
                                                        ) {
                                                            Icon(
                                                                Icons.Default.LinkOff,
                                                                contentDescription = "Putuskan ${ep.serverName}",
                                                                tint = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                    }
                                                }
                                                if (perResult != null) {
                                                    Text(
                                                        text = perResult.second,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (perResult.first) StatusPresentColor else MaterialTheme.colorScheme.error
                                                    )
                                                } else if (ep.connectedAt.isNotBlank()) {
                                                    Text(
                                                        text = "Terhubung sejak: ${ep.connectedAt}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = "Setiap komputer di atas otomatis tersimpan di HP & Cloud Admin (sinkron 2 arah tiap 10 detik) selama tidak diputuskan.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (pcSyncStatus.lastResult != null) {
                                        val timeSuffix = pcSyncStatus.lastPushAt?.let { " ($it)" } ?: ""
                                        Text(
                                            text = "Ringkasan$timeSuffix: ${pcSyncStatus.lastResult}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (pcSyncStatus.lastSuccess == true) StatusPresentColor else MaterialTheme.colorScheme.error
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.syncTwoWayWithPcNow() },
                                            enabled = !pcSyncStatus.testing,
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("sync_pc_now_button")
                                        ) {
                                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (pcSyncStatus.testing) "Menyinkron..." else "Sinkron Semua",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { showScanPcEndpointQr = true },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("rescan_pc_qr_button")
                                        ) {
                                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("+ Tambah PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }

                                    TextButton(
                                        onClick = { showManualPcUrl = !showManualPcUrl },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = if (showManualPcUrl) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (showManualPcUrl) "Sembunyikan Tambah PC Manual" else "+ Tambah PC Lain via URL Manual")
                                    }

                                    if (showManualPcUrl) {
                                        OutlinedTextField(
                                            value = pcUrl,
                                            onValueChange = { pcUrl = it },
                                            label = { Text("URL Endpoint PC Tambahan (LAN / Tunnel)") },
                                            placeholder = { Text("http://192.168.1.50:8080/api/attendance") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = pcApiKey,
                                            onValueChange = { pcApiKey = it },
                                            label = { Text("Token / API Key (Opsional)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.testPcServerConnection(pcUrl, pcApiKey) },
                                                enabled = !pcSyncStatus.testing && pcUrl.isNotBlank(),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(if (pcSyncStatus.testing) "Menguji..." else "Tes Koneksi")
                                            }
                                            Button(
                                                onClick = { viewModel.connectPcServer(pcUrl, pcApiKey) },
                                                enabled = !pcSyncStatus.testing && pcUrl.isNotBlank(),
                                                modifier = Modifier.weight(1.25f)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Tambah PC", maxLines = 1)
                                            }
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = { showDisconnectPcDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("disconnect_pc_server_button")
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Putuskan Semua Server PC")
                                    }
                                }
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Belum ada Server PC Desktop yang dihubungkan.",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Pasang aplikasi AbsenKu Server PC di satu atau beberapa komputer, lalu scan QR-nya di sini. Setiap komputer otomatis hidup kembali saat dinyalakan dan tetap tersambung permanen!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Button(
                                        onClick = { showScanPcEndpointQr = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 50.dp)
                                            .testTag("scan_pc_qr_button")
                                    ) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Scan QR Server PC (1-Langkah)",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    TextButton(
                                        onClick = { showManualPcUrl = !showManualPcUrl },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = if (showManualPcUrl) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (showManualPcUrl) "Sembunyikan Input Manual" else "Atau Masukkan URL Manual")
                                    }

                                    if (showManualPcUrl) {
                                        OutlinedTextField(
                                            value = pcUrl,
                                            onValueChange = { pcUrl = it },
                                            label = { Text("URL Endpoint Server PC (LAN / Tunnel)") },
                                            placeholder = { Text("http://192.168.1.50:8080/api/attendance") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = pcApiKey,
                                            onValueChange = { pcApiKey = it },
                                            label = { Text("Token / API Key (Opsional)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.testPcServerConnection(pcUrl, pcApiKey) },
                                                enabled = !pcSyncStatus.testing && pcUrl.isNotBlank(),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(if (pcSyncStatus.testing) "Menguji..." else "Tes Koneksi")
                                            }
                                            Button(
                                                onClick = { viewModel.connectPcServer(pcUrl, pcApiKey) },
                                                enabled = !pcSyncStatus.testing && pcUrl.isNotBlank(),
                                                modifier = Modifier.weight(1.25f)
                                            ) {
                                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Hubungkan Permanen", maxLines = 1)
                                            }
                                        }
                                    }

                                    if (pcSyncStatus.lastResult != null) {
                                        Text(
                                            text = "Info PC: ${pcSyncStatus.lastResult}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (pcSyncStatus.lastSuccess == true) StatusPresentColor else MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }

                        // Prominent PC Desktop Application Installer card
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Unduh Aplikasi Desktop Server PC (Auto-Start & Multi-PC!)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Bisa dipasang di banyak komputer sekaligus! Otomatis menyala di latar belakang (System Tray) saat PC dihidupkan setelah dimatikan, tanpa install Node.js.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = onExportPcZip,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_pc_zip_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Unduh Aplikasi Desktop (.zip)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onSharePcDesktopZip,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("share_pc_zip_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Kirim ZIP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = onExportPcBat,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_pc_bat_button")
                                    ) {
                                        Text("Setup (.bat)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onSharePcAppInstaller,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("share_pc_app_installer_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Kirim .bat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = onExportPcSh,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("export_pc_sh_button")
                                    ) {
                                        Text("Mac/Linux", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = onExportPcScript,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                                        modifier = Modifier
                                            .weight(0.6f)
                                            .testTag("export_pc_script_button")
                                    ) {
                                        Text(".js", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            color = StatusLateBg.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = StatusLateColor, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Kontrol Server PC Khusus Akun Admin",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StatusLateColor,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Data absensi yang Anda scan otomatis mengalir ke Cloud dan tampil di PC Admin sekolah. Untuk mengatur atau mengunduh Server PC, masuk menggunakan Akun Admin / Server Utama.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = { GoogleAuthHelper.signOut(credentialManager, scope) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Ganti ke Akun Admin")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerLockChip() {
    Surface(
        color = StatusLateBg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = StatusLateColor, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Akun Admin",
                style = MaterialTheme.typography.labelSmall,
                color = StatusLateColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label disalin", Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddHolidayDialog(
    onDismiss: () -> Unit,
    onSave: (Holiday) -> Unit
) {
    var selectedDateKey by remember { mutableStateOf(DateTimeUtils.todayDateKey()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(HolidayCategory.SEKOLAH) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedDateKey = DateTimeUtils.millisToDateKey(millis)
                    }
                    showDatePicker = false
                }) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Hari Libur Siswa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tanggal: ${DateTimeUtils.formatDateLong(selectedDateKey)}")
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Keterangan Libur") },
                    placeholder = { Text("Contoh: Libur Semester / Hari Guru") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HolidayCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label.substringAfter(" "), maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        Holiday(
                            dateKey = selectedDateKey,
                            title = title.trim(),
                            category = selectedCategory.name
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
