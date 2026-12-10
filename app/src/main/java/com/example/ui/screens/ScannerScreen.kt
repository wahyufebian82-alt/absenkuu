package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.FaceLiveStatus
import com.example.data.model.ScanFeedback
import com.example.data.model.ScanMethod
import com.example.data.model.UsbReaderStatus
import com.example.ui.components.CameraDeviceOption
import com.example.ui.components.CameraDeviceSelectorRow
import com.example.ui.components.CameraFacingKind
import com.example.ui.components.HybridQrCameraPreview
import com.example.ui.components.QrBitmapDecoder
import com.example.ui.components.QrFeedbackHelper
import com.example.ui.components.StatusBadge
import com.example.ui.components.rememberAvailableCameras
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentColor
import com.example.ui.theme.StatusHolidayBg
import com.example.ui.theme.StatusHolidayColor
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLateColor
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.SchoolDashboardData
import com.example.util.DateTimeUtils
import com.example.util.UsbRfidParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ScannerScreen(
    data: SchoolDashboardData,
    scanFeedback: ScanFeedback,
    viewModel: AttendanceViewModel,
    isAdmin: Boolean = true,
    onRefreshUsbReader: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedMode by remember { mutableIntStateOf(0) } // 0 = QR, 1 = RFID/NFC, 2 = Manual
    val rawActiveSession by viewModel.activeScanSession.collectAsStateWithLifecycle()
    val liveFaceStatus by viewModel.liveFaceStatus.collectAsStateWithLifecycle()
    val selectedCameraId by viewModel.selectedCameraId.collectAsStateWithLifecycle()
    val liveStreamToPcEnabled by viewModel.liveStreamToPcEnabled.collectAsStateWithLifecycle()
    val usbReaderStatus by viewModel.usbReaderStatus.collectAsStateWithLifecycle()
    val (cameras, refreshCameras) = rememberAvailableCameras(context)

    val effectiveSession = if (data.settings.breakAttendanceEnabled) {
        rawActiveSession
    } else {
        AttendanceSession.MORNING
    }

    LaunchedEffect(data.settings.breakAttendanceEnabled) {
        if (!data.settings.breakAttendanceEnabled && rawActiveSession != AttendanceSession.MORNING) {
            viewModel.setActiveScanSession(AttendanceSession.MORNING)
        }
    }

    // Reset live face state when Face ID is disabled, on Manual tab, or leaving screen
    LaunchedEffect(selectedMode, data.settings.faceIdEnabled) {
        if (selectedMode == 2 || !data.settings.faceIdEnabled) {
            viewModel.updateLiveFaceStatus(FaceLiveStatus())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.updateLiveFaceStatus(FaceLiveStatus())
            viewModel.clearScanFeedback()
        }
    }

    // Audio, haptic feedback & auto-dismiss are handled globally in AbsenKuApp so USB scans work on any tab.

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf("QR Kamera", "RFID / NFC", "Manual")
            modes.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = selectedMode == index,
                    onClick = { selectedMode = index },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    modifier = Modifier.testTag("scanner_tab_$index")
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

        if (data.settings.breakAttendanceEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = effectiveSession == AttendanceSession.MORNING,
                    onClick = { viewModel.setActiveScanSession(AttendanceSession.MORNING) },
                    label = { Text("Masuk Pagi", maxLines = 1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("session_morning_chip")
                )
                FilterChip(
                    selected = effectiveSession == AttendanceSession.AFTER_BREAK,
                    onClick = { viewModel.setActiveScanSession(AttendanceSession.AFTER_BREAK) },
                    label = {
                        Text(
                            text = "Setelah Istirahat (${DateTimeUtils.formatBreakDeadlineTime(data.settings)})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .weight(1.35f)
                        .testTag("session_after_break_chip")
                )
            }
        }

        // Face ID + Live PC Camera Control Strip (visible on QR & RFID tabs)
        if (selectedMode != 2) {
            FaceIdControlStrip(
                faceIdEnabled = data.settings.faceIdEnabled,
                faceThreshold = data.settings.faceMatchThreshold,
                liveFaceStatus = liveFaceStatus,
                liveStreamToPcEnabled = liveStreamToPcEnabled,
                isAdmin = isAdmin,
                onToggleFaceId = { enabled ->
                    viewModel.saveSettings(data.settings.copy(faceIdEnabled = enabled))
                },
                onToggleLiveStreamPc = { enabled ->
                    viewModel.setLiveStreamToPcEnabled(enabled)
                }
            )
        }

        AnimatedVisibility(visible = scanFeedback !is ScanFeedback.Idle) {
            ScanFeedbackBanner(
                feedback = scanFeedback,
                onForceHolidayCheckIn = { holidayNotice ->
                    viewModel.processScan(
                        rawCode = holidayNotice.rawCode,
                        method = holidayNotice.method,
                        allowOnHoliday = true,
                        session = effectiveSession
                    )
                },
                onDismiss = { viewModel.clearScanFeedback() }
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            when (selectedMode) {
                0 -> QrCameraScannerPane(
                    faceIdEnabled = data.settings.faceIdEnabled,
                    liveStreamToPcEnabled = liveStreamToPcEnabled,
                    liveFaceStatus = liveFaceStatus,
                    usbReaderStatus = usbReaderStatus,
                    onRefreshUsbReader = onRefreshUsbReader,
                    cameras = cameras,
                    selectedCameraId = selectedCameraId,
                    onSelectCamera = { viewModel.setSelectedCameraId(it) },
                    onRefreshCameras = refreshCameras,
                    onFaceAnalyzed = { viewModel.updateLiveFaceStatus(it) },
                    onLiveFrameJpeg = { viewModel.publishLiveCameraFrame(it) },
                    onQrScanned = { code ->
                        viewModel.processScan(code, ScanMethod.QR, session = effectiveSession)
                    }
                )
                1 -> RfidNfcScannerPane(
                    faceIdEnabled = data.settings.faceIdEnabled,
                    liveStreamToPcEnabled = liveStreamToPcEnabled,
                    liveFaceStatus = liveFaceStatus,
                    usbReaderStatus = usbReaderStatus,
                    onRefreshUsbReader = onRefreshUsbReader,
                    cameras = cameras,
                    selectedCameraId = selectedCameraId,
                    onSelectCamera = { viewModel.setSelectedCameraId(it) },
                    onRefreshCameras = refreshCameras,
                    onFaceAnalyzed = { viewModel.updateLiveFaceStatus(it) },
                    onLiveFrameJpeg = { viewModel.publishLiveCameraFrame(it) },
                    onRfidSubmitted = { uid ->
                        viewModel.onUsbScanDetected(uid, isQrPayload = UsbRfidParser.isLikelyQrPayload(uid))
                    }
                )
                else -> ManualQuickAttendancePane(
                    data = data,
                    activeSession = effectiveSession,
                    onMarkStatus = { student, status ->
                        viewModel.recordManualStatus(
                            student = student,
                            dateKey = DateTimeUtils.todayDateKey(),
                            status = status,
                            session = effectiveSession
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun FaceIdControlStrip(
    faceIdEnabled: Boolean,
    faceThreshold: Int,
    liveFaceStatus: FaceLiveStatus,
    liveStreamToPcEnabled: Boolean,
    isAdmin: Boolean,
    onToggleFaceId: (Boolean) -> Unit,
    onToggleLiveStreamPc: (Boolean) -> Unit
) {
    Surface(
        color = if (faceIdEnabled) {
            if (liveFaceStatus.faceDetected) StatusPresentBg.copy(alpha = 0.72f)
            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Face,
                    contentDescription = "Status Face ID",
                    tint = if (faceIdEnabled) {
                        if (liveFaceStatus.faceDetected) StatusPresentColor else MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (faceIdEnabled) {
                            "Face ID Aktif (Min $faceThreshold%)"
                        } else {
                            "Face ID Nonaktif"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (faceIdEnabled && liveFaceStatus.faceDetected) {
                            StatusPresentColor
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (faceIdEnabled) {
                            "Verifikasi wajah wajib cocok saat scan"
                        } else {
                            "Aktifkan agar wajah non-pemilik kartu ditolak"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isAdmin) {
                    Switch(
                        checked = faceIdEnabled,
                        onCheckedChange = onToggleFaceId,
                        modifier = Modifier.testTag("scanner_face_id_switch")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = when {
                            faceIdEnabled && liveFaceStatus.faceDetected -> liveFaceStatus.statusText
                            faceIdEnabled -> "Arahkan wajah siswa ke kamera (HP/USB)"
                            liveStreamToPcEnabled -> "Live kamera dikirim ke Server PC"
                            else -> "Siap scan kartu RFID / QR"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (faceIdEnabled && liveFaceStatus.faceDetected) {
                            StatusPresentColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                FilterChip(
                    selected = liveStreamToPcEnabled,
                    onClick = { onToggleLiveStreamPc(!liveStreamToPcEnabled) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = { Text("Live PC", maxLines = 1, softWrap = false) },
                    modifier = Modifier.testTag("scanner_live_pc_chip")
                )
            }
        }
    }
}

@Composable
private fun QrCameraScannerPane(
    faceIdEnabled: Boolean,
    liveStreamToPcEnabled: Boolean,
    liveFaceStatus: FaceLiveStatus,
    usbReaderStatus: UsbReaderStatus,
    onRefreshUsbReader: () -> Unit,
    cameras: List<CameraDeviceOption>,
    selectedCameraId: String?,
    onSelectCamera: (String) -> Unit,
    onRefreshCameras: () -> Unit,
    onFaceAnalyzed: (FaceLiveStatus) -> Unit,
    onLiveFrameJpeg: (ByteArray) -> Unit,
    onQrScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    val scope = rememberCoroutineScope()
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraStatusHint by remember { mutableStateOf<String?>(null) }
    var manualQrInput by remember { mutableStateOf("") }
    var lastQrEditAtMs by remember { mutableStateOf(0L) }
    var rapidQrEditStreak by remember { mutableIntStateOf(0) }
    var consumeQrTerminatorUp by remember { mutableStateOf(false) }
    LaunchedEffect(usbReaderStatus.lastReadAtMs) {
        if (usbReaderStatus.lastReadAtMs > 0L && manualQrInput.isNotEmpty()) {
            manualQrInput = ""
            rapidQrEditStreak = 0
        }
    }
    LaunchedEffect(manualQrInput) {
        val trimmed = manualQrInput.trim()
        val isPrefixedQr = (trimmed.startsWith("ABSENKU:", ignoreCase = true) ||
            trimmed.startsWith("ABSENKU;", ignoreCase = true) ||
            trimmed.startsWith("ABSENKU_PC|", ignoreCase = true) ||
            trimmed.startsWith("ABSENKU_SERVER:", ignoreCase = true) ||
            trimmed.startsWith("]Q", ignoreCase = true) ||
            trimmed.startsWith("]C", ignoreCase = true)) && trimmed.length >= 10
        if (trimmed.length >= 4 && (rapidQrEditStreak >= 3 || isPrefixedQr)) {
            delay(320)
            val clean = UsbRfidParser.normalizeQrPayload(manualQrInput)
            if (clean.length >= 3) {
                onQrScanned(clean)
                manualQrInput = ""
                rapidQrEditStreak = 0
            }
        }
    }

    val activeCamera = remember(cameras, selectedCameraId) {
        cameras.firstOrNull { it.cameraId == selectedCameraId }
            ?: cameras.firstOrNull { it.kind == CameraFacingKind.BACK }
            ?: cameras.firstOrNull { it.kind == CameraFacingKind.EXTERNAL }
            ?: cameras.firstOrNull()
    }
    val useFrontCamera = activeCamera?.kind == CameraFacingKind.FRONT

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cameraStatusHint = "Membaca QR dari foto..."
            scope.launch {
                val decoded = QrBitmapDecoder.decodeUri(context, uri)
                cameraStatusHint = null
                if (!decoded.isNullOrBlank()) {
                    onQrScanned(decoded)
                } else {
                    Toast.makeText(
                        context,
                        "QR tidak ditemukan pada foto tersebut.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact USB QR Reader status strip (HC-P10, HID / USB-COM via OTG) — always visible even without camera
        Surface(
            color = when {
                usbReaderStatus.connected -> StatusPresentBg
                usbReaderStatus.awaitingPermission -> StatusLateBg
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            },
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Usb,
                    contentDescription = null,
                    tint = when {
                        usbReaderStatus.connected -> StatusPresentColor
                        usbReaderStatus.awaitingPermission -> StatusLateColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp)
                )
                val lastScanTag = usbReaderStatus.lastReadUid.takeIf { it.isNotBlank() }?.let { " • Terakhir: $it" }.orEmpty()
                Text(
                    text = when {
                        usbReaderStatus.connected -> "USB QR (${usbReaderStatus.modeLabel}): ${usbReaderStatus.deviceName.ifBlank { "Siap" }}$lastScanTag"
                        usbReaderStatus.awaitingPermission -> "Izinkan popup USB QR Reader di layar HP..."
                        else -> "USB QR Reader (HC-P10, 2D/1D) via OTG — ${usbReaderStatus.modeLabel}"
                    },
                    color = when {
                        usbReaderStatus.connected -> StatusPresentColor
                        usbReaderStatus.awaitingPermission -> StatusLateColor
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefreshUsbReader,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .focusProperties { canFocus = false }
                        .testTag("refresh_usb_qr_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Muat ulang koneksi USB QR Reader",
                        tint = when {
                            usbReaderStatus.connected -> StatusPresentColor
                            usbReaderStatus.awaitingPermission -> StatusLateColor
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (!hasCameraPermission) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(52.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Izin Kamera Diperlukan untuk Kamera QR",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (permissionDenied) {
                            "Anda tetap dapat langsung scan memakai USB QR Reader (HC-P10) via OTG di bawah ini, atau izinkan kamera untuk memindai lewat kamera HP."
                        } else {
                            "Izinkan kamera untuk scan QR lewat kamera HP, atau langsung gunakan USB QR Reader (HC-P10) via OTG."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { launcher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("grant_camera_button")
                    ) {
                        Text("Izinkan Kamera")
                    }
                }
            }
        } else {

        if (cameras.isNotEmpty()) {
            CameraDeviceSelectorRow(
                cameras = cameras,
                selectedCameraId = activeCamera?.cameraId,
                onSelectCamera = { onSelectCamera(it.cameraId) },
                onRefreshCameras = onRefreshCameras
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.Black)
        ) {
            HybridQrCameraPreview(
                lifecycleOwner = lifecycleOwner,
                useFrontCamera = useFrontCamera,
                selectedCameraId = activeCamera?.cameraId,
                torchEnabled = torchEnabled,
                qrOnly = false,
                qrEnabled = true,
                faceAnalysisEnabled = faceIdEnabled,
                liveStreamEnabled = liveStreamToPcEnabled,
                onQrDetected = onQrScanned,
                onFaceAnalyzed = onFaceAnalyzed,
                onLiveFrameJpeg = onLiveFrameJpeg,
                onCameraStatusMessage = { msg -> cameraStatusHint = msg },
                modifier = Modifier.fillMaxSize()
            )

            // Live Face ID bounding box overlay
            if (faceIdEnabled) {
                LiveFaceBoundingBoxOverlay(
                    liveFaceStatus = liveFaceStatus,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Viewfinder target frame
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(208.dp)
                    .background(Color.Transparent, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Surface(
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = 3.dp,
                        color = if (faceIdEnabled && !liveFaceStatus.faceDetected) StatusLateColor else StatusPresentColor
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxSize()
                ) {}
            }

            // Top focus + Face ID status pill
            val topColor = when {
                faceIdEnabled && liveFaceStatus.faceDetected -> StatusPresentColor.copy(alpha = 0.88f)
                faceIdEnabled -> Color.Black.copy(alpha = 0.72f)
                else -> Color.Black.copy(alpha = 0.56f)
            }
            Surface(
                color = topColor,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 12.dp, end = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (faceIdEnabled) {
                        Icon(
                            imageVector = Icons.Default.Face,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = when {
                            cameraStatusHint != null -> cameraStatusHint!!
                            faceIdEnabled -> "${liveFaceStatus.statusText} • Arahkan QR & Wajah"
                            else -> "Ketuk layar fokus • Kamera ${activeCamera?.label ?: "Utama"}"
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Camera controls overlay
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    TextButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Scan dari Foto QR",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Foto QR",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = { torchEnabled = !torchEnabled },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                contentDescription = "Lampu kilat",
                                tint = Color.White
                            )
                        }
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.6f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = {
                                if (cameras.size > 1) {
                                    val idx = cameras.indexOfFirst { it.cameraId == activeCamera?.cameraId }
                                    val next = cameras[(idx + 1) % cameras.size]
                                    onSelectCamera(next.cameraId)
                                }
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("qr_switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = "Ganti kamera HP / USB",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
        } // end hasCameraPermission

        // Quick fallback input for barcode scanner gun or testing
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = manualQrInput,
                onValueChange = { value ->
                    val now = System.currentTimeMillis()
                    if (value.contains('\n') || value.contains('\r') || value.contains('\t')) {
                        val clean = UsbRfidParser.normalizeQrPayload(
                            value.replace("\r", "").replace("\n", "").replace("\t", "")
                        )
                        if (clean.isNotEmpty()) onQrScanned(clean)
                        manualQrInput = ""
                        rapidQrEditStreak = 0
                    } else {
                        if (value.length > manualQrInput.length && now - lastQrEditAtMs <= 300L) {
                            rapidQrEditStreak += (value.length - manualQrInput.length)
                        } else if (value.isEmpty() || now - lastQrEditAtMs > 500L) {
                            rapidQrEditStreak = 0
                        }
                        lastQrEditAtMs = now
                        manualQrInput = value
                    }
                },
                label = { Text("Input Kode QR / NIS / Link PC") },
                placeholder = { Text("ABSENKU:2026001 atau scan via USB QR") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val clean = UsbRfidParser.normalizeQrPayload(manualQrInput)
                    if (clean.isNotBlank()) {
                        onQrScanned(clean)
                        manualQrInput = ""
                        rapidQrEditStreak = 0
                    }
                }),
                modifier = Modifier
                    .weight(1f)
                    .onKeyEvent { event ->
                        val nk = event.nativeKeyEvent
                        val code = nk.keyCode
                        val isTerminator = code == KeyEvent.KEYCODE_ENTER ||
                            code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                            code == KeyEvent.KEYCODE_TAB ||
                            nk.unicodeChar == 10 ||
                            nk.unicodeChar == 13 ||
                            (nk.isCtrlPressed && (code == KeyEvent.KEYCODE_J || code == KeyEvent.KEYCODE_M))
                        if (isTerminator && nk.action == KeyEvent.ACTION_DOWN) {
                            val clean = UsbRfidParser.normalizeQrPayload(manualQrInput)
                            if (clean.isNotBlank()) {
                                consumeQrTerminatorUp = true
                                onQrScanned(clean)
                                manualQrInput = ""
                                rapidQrEditStreak = 0
                                true
                            } else {
                                false
                            }
                        } else if (isTerminator && nk.action == KeyEvent.ACTION_UP) {
                            if (consumeQrTerminatorUp) {
                                consumeQrTerminatorUp = false
                                true
                            } else {
                                val clean = UsbRfidParser.normalizeQrPayload(manualQrInput)
                                if (clean.isNotBlank()) {
                                    onQrScanned(clean)
                                    manualQrInput = ""
                                    rapidQrEditStreak = 0
                                    true
                                } else {
                                    false
                                }
                            }
                        } else {
                            false
                        }
                    }
                    .testTag("qr_manual_input")
            )
            Button(
                onClick = {
                    val clean = UsbRfidParser.normalizeQrPayload(manualQrInput)
                    if (clean.isNotBlank()) {
                        onQrScanned(clean)
                        manualQrInput = ""
                        rapidQrEditStreak = 0
                    }
                },
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("qr_manual_submit")
            ) {
                Text("Proses", maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun RfidNfcScannerPane(
    faceIdEnabled: Boolean,
    liveStreamToPcEnabled: Boolean,
    liveFaceStatus: FaceLiveStatus,
    usbReaderStatus: UsbReaderStatus,
    onRefreshUsbReader: () -> Unit = {},
    cameras: List<CameraDeviceOption>,
    selectedCameraId: String?,
    onSelectCamera: (String) -> Unit,
    onRefreshCameras: () -> Unit,
    onFaceAnalyzed: (FaceLiveStatus) -> Unit,
    onLiveFrameJpeg: (ByteArray) -> Unit,
    onRfidSubmitted: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val nfcAdapter = remember(context) { NfcAdapter.getDefaultAdapter(context) }
    var readerInput by remember { mutableStateOf("") }
    var lastRfidEditAtMs by remember { mutableStateOf(0L) }
    var rapidRfidEditStreak by remember { mutableIntStateOf(0) }
    var consumeRfidTerminatorUp by remember { mutableStateOf(false) }
    LaunchedEffect(usbReaderStatus.lastReadAtMs) {
        if (usbReaderStatus.lastReadAtMs > 0L && readerInput.isNotEmpty()) {
            readerInput = ""
            rapidRfidEditStreak = 0
        }
    }
    LaunchedEffect(readerInput) {
        val trimmed = readerInput.trim()
        if (trimmed.length >= 4 && rapidRfidEditStreak >= 3) {
            delay(320)
            val clean = readerInput.trim()
            if (clean.length >= 3) {
                onRfidSubmitted(clean)
                readerInput = ""
                rapidRfidEditStreak = 0
            }
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val needsCamera = faceIdEnabled || liveStreamToPcEnabled
    LaunchedEffect(needsCamera) {
        if (needsCamera && !hasCameraPermission) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // In RFID mode, default camera prioritizes External USB -> Phone Front -> Phone Back
    val activeCamera = remember(cameras, selectedCameraId) {
        cameras.firstOrNull { it.cameraId == selectedCameraId }
            ?: cameras.firstOrNull { it.kind == CameraFacingKind.EXTERNAL }
            ?: cameras.firstOrNull { it.kind == CameraFacingKind.FRONT }
            ?: cameras.firstOrNull()
    }
    val useFrontCamera = activeCamera?.kind == CameraFacingKind.FRONT
    var cameraHint by remember { mutableStateOf<String?>(null) }

    val pulseTransition = rememberInfiniteTransition(label = "rfidPulse")
    val scale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // NFC + USB Reader status pill
            val usbActive = usbReaderStatus.connected
            val awaitingUsbPerm = usbReaderStatus.awaitingPermission
            val pillOk = usbActive || nfcAdapter?.isEnabled == true
            Surface(
                color = when {
                    usbActive -> StatusPresentBg
                    awaitingUsbPerm -> StatusLateBg
                    nfcAdapter?.isEnabled == true -> StatusPresentBg
                    else -> StatusLateBg
                },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (usbActive || awaitingUsbPerm) Icons.Default.Usb else Icons.Default.Nfc,
                        contentDescription = null,
                        tint = if (pillOk && !awaitingUsbPerm) StatusPresentColor else StatusLateColor,
                        modifier = Modifier.size(16.dp)
                    )
                    val lastRfidTag = usbReaderStatus.lastReadUid.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    Text(
                        text = when {
                            usbActive -> "USB RFID/QR (${usbReaderStatus.modeLabel}): ${usbReaderStatus.deviceName.ifBlank { "Siap" }}$lastRfidTag"
                            awaitingUsbPerm -> "Izinkan popup USB RFID/QR di layar HP..."
                            nfcAdapter == null -> "NFC Tidak Ada — Colok USB Reader / Input Manual"
                            nfcAdapter.isEnabled -> "NFC HP Aktif • USB Reader Auto-Siap"
                            else -> "NFC Nonaktif • Colok USB Reader OTG"
                        },
                        color = if (pillOk && !awaitingUsbPerm) StatusPresentColor else StatusLateColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRefreshUsbReader,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .focusProperties { canFocus = false }
                            .testTag("refresh_usb_rfid_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Muat ulang koneksi USB RFID",
                            tint = if (pillOk && !awaitingUsbPerm) StatusPresentColor else StatusLateColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (needsCamera) {
                // Live Camera Face ID section for RFID / NFC / USB Reader verification
                if (cameras.isNotEmpty()) {
                    CameraDeviceSelectorRow(
                        cameras = cameras,
                        selectedCameraId = activeCamera?.cameraId,
                        onSelectCamera = { onSelectCamera(it.cameraId) },
                        onRefreshCameras = onRefreshCameras
                    )
                }

                if (!hasCameraPermission) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Face,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Izin kamera diperlukan agar Face ID berjalan saat tap kartu RFID.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Izinkan Kamera")
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            width = 2.dp,
                            color = when {
                                faceIdEnabled && liveFaceStatus.faceDetected -> StatusPresentColor
                                faceIdEnabled -> StatusLateColor
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(248.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black)
                        ) {
                            HybridQrCameraPreview(
                                lifecycleOwner = lifecycleOwner,
                                useFrontCamera = useFrontCamera,
                                selectedCameraId = activeCamera?.cameraId,
                                qrEnabled = false,
                                faceAnalysisEnabled = faceIdEnabled,
                                liveStreamEnabled = liveStreamToPcEnabled,
                                onQrDetected = {},
                                onFaceAnalyzed = onFaceAnalyzed,
                                onLiveFrameJpeg = onLiveFrameJpeg,
                                onCameraStatusMessage = { cameraHint = it },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (faceIdEnabled) {
                                LiveFaceBoundingBoxOverlay(
                                    liveFaceStatus = liveFaceStatus,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Surface(
                                color = if (faceIdEnabled && liveFaceStatus.faceDetected) {
                                    StatusPresentColor.copy(alpha = 0.88f)
                                } else {
                                    Color.Black.copy(alpha = 0.68f)
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp, start = 10.dp, end = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Face,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = cameraHint ?: if (faceIdEnabled) {
                                            liveFaceStatus.statusText
                                        } else {
                                            "Live Kamera PC Aktif (${activeCamera?.label ?: "Kamera"})"
                                        },
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Compact tap-card indicator in bottom-right of live preview
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Nfc,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (faceIdEnabled) {
                                            "Hadapkan wajah lalu tap kartu RFID"
                                        } else {
                                            "Siap tap kartu RFID / NFC"
                                        },
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(136.dp)
                            .scale(scale)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape,
                                modifier = Modifier.size(88.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Nfc,
                                        contentDescription = "Area tap kartu RFID",
                                        tint = Color.White,
                                        modifier = Modifier.size(44.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Tempelkan Kartu RFID Siswa",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tempelkan kartu MIFARE/NTAG ke sensor NFC belakang HP, atau tap pada alat RFID Reader USB (otomatis terdeteksi).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = readerInput,
                    onValueChange = { value ->
                        val now = System.currentTimeMillis()
                        if (value.contains('\n') || value.contains('\r') || value.contains('\t')) {
                            val clean = value.replace("\r", "").replace("\n", "").replace("\t", "").trim()
                            if (clean.isNotEmpty()) onRfidSubmitted(clean)
                            readerInput = ""
                            rapidRfidEditStreak = 0
                        } else {
                            if (value.length > readerInput.length && now - lastRfidEditAtMs <= 300L) {
                                rapidRfidEditStreak += (value.length - readerInput.length)
                            } else if (value.isEmpty() || now - lastRfidEditAtMs > 500L) {
                                rapidRfidEditStreak = 0
                            }
                            lastRfidEditAtMs = now
                            readerInput = value
                        }
                    },
                    label = { Text("Input Reader RFID USB / UID Kartu") },
                    placeholder = { Text("Contoh: 04A1B2C301") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (readerInput.isNotBlank()) {
                            onRfidSubmitted(readerInput.trim())
                            readerInput = ""
                            rapidRfidEditStreak = 0
                        }
                    }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onKeyEvent { event ->
                            val nk = event.nativeKeyEvent
                            val code = nk.keyCode
                            val isTerminator = code == KeyEvent.KEYCODE_ENTER ||
                                code == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                                code == KeyEvent.KEYCODE_TAB ||
                                nk.unicodeChar == 10 ||
                                nk.unicodeChar == 13 ||
                                (nk.isCtrlPressed && (code == KeyEvent.KEYCODE_J || code == KeyEvent.KEYCODE_M))
                            if (isTerminator && nk.action == KeyEvent.ACTION_DOWN) {
                                if (readerInput.isNotBlank()) {
                                    consumeRfidTerminatorUp = true
                                    onRfidSubmitted(readerInput.trim())
                                    readerInput = ""
                                    rapidRfidEditStreak = 0
                                    true
                                } else {
                                    false
                                }
                            } else if (isTerminator && nk.action == KeyEvent.ACTION_UP) {
                                if (consumeRfidTerminatorUp) {
                                    consumeRfidTerminatorUp = false
                                    true
                                } else if (readerInput.isNotBlank()) {
                                    onRfidSubmitted(readerInput.trim())
                                    readerInput = ""
                                    rapidRfidEditStreak = 0
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                        .testTag("rfid_wedge_input")
                )
                Button(
                    onClick = {
                        if (readerInput.isNotBlank()) {
                            onRfidSubmitted(readerInput.trim())
                            readerInput = ""
                            rapidRfidEditStreak = 0
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("rfid_submit_button")
                ) {
                    Text("Catat Absen RFID", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun LiveFaceBoundingBoxOverlay(
    liveFaceStatus: FaceLiveStatus,
    modifier: Modifier = Modifier
) {
    val box = liveFaceStatus.boundingBox
    Canvas(modifier = modifier) {
        if (box != null && liveFaceStatus.faceDetected) {
            val l = box.left * size.width
            val t = box.top * size.height
            val w = (box.right - box.left) * size.width
            val h = (box.bottom - box.top) * size.height
            if (w > 4f && h > 4f) {
                drawRoundRect(
                    color = StatusPresentColor,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(24f, 24f),
                    style = Stroke(width = 6f)
                )
            }
        }
    }
}

@Composable
private fun ManualQuickAttendancePane(
    data: SchoolDashboardData,
    activeSession: AttendanceSession,
    onMarkStatus: (com.example.data.model.Student, AttendanceStatus) -> Unit
) {
    val today = remember { DateTimeUtils.todayDateKey() }
    val todayByStudent = remember(data.attendance, today) {
        data.attendance.filter { it.dateKey == today }.associateBy { it.studentId }
    }
    var query by remember { mutableStateOf("") }
    val filteredStudents = remember(data.students, query) {
        val q = query.trim().lowercase()
        data.students.filter { stu ->
            stu.active && (
                q.isEmpty() ||
                    stu.fullName.lowercase().contains(q) ||
                    stu.nis.lowercase().contains(q) ||
                    stu.className.lowercase().contains(q)
                )
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Cari nama, NIS, atau kelas...") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manual_search_input")
        )

        if (filteredStudents.isEmpty()) {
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
                    Icon(
                        imageVector = Icons.Default.PersonSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Tidak ada siswa ditemukan", style = MaterialTheme.typography.titleSmall)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredStudents, key = { it.id }) { student ->
                    val existing = todayByStudent[student.id]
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
                                    Text(
                                        text = student.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append("NIS ${student.nis} • ${student.className}")
                                            if (existing != null && existing.hasAfterBreakCheckIn()) {
                                                val brLabel = existing.afterBreakStatusEnum()?.label ?: "Hadir"
                                                append("\nIstirahat: ${existing.afterBreakCheckInTime} ($brLabel)")
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (existing != null) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val displayStatus = if (activeSession == AttendanceSession.AFTER_BREAK && existing.hasAfterBreakCheckIn()) {
                                        existing.afterBreakStatusEnum() ?: existing.statusEnum()
                                    } else {
                                        existing.statusEnum()
                                    }
                                    val displayLate = if (activeSession == AttendanceSession.AFTER_BREAK && existing.hasAfterBreakCheckIn()) {
                                        existing.afterBreakLateMinutes
                                    } else {
                                        existing.lateMinutes
                                    }
                                    StatusBadge(displayStatus, displayLate)
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val quickStatuses = if (activeSession == AttendanceSession.AFTER_BREAK) {
                                listOf(AttendanceStatus.HADIR, AttendanceStatus.TERLAMBAT)
                            } else {
                                listOf(
                                    AttendanceStatus.HADIR,
                                    AttendanceStatus.TERLAMBAT,
                                    AttendanceStatus.SAKIT,
                                    AttendanceStatus.IZIN
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                quickStatuses.chunked(2).forEach { rowStatuses ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowStatuses.forEach { st ->
                                            OutlinedButton(
                                                onClick = { onMarkStatus(student, st) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 44.dp)
                                            ) {
                                                Text(
                                                    text = st.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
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
        }
    }
}

@Composable
internal fun ScanFeedbackBanner(
    feedback: ScanFeedback,
    onForceHolidayCheckIn: (ScanFeedback.HolidayNotice) -> Unit,
    onDismiss: () -> Unit
) {
    val (bg, fg, icon, title, subtitle) = when (feedback) {
        is ScanFeedback.Success -> {
            val isLate = feedback.status == AttendanceStatus.TERLAMBAT
            val sessionTag = if (feedback.session == AttendanceSession.AFTER_BREAK) {
                "Absen Setelah Istirahat"
            } else {
                "Hadir Tepat Waktu"
            }
            val faceTag = feedback.faceMatchScore?.let { " • Face ID $it%" } ?: ""
            FeedbackVisual(
                bg = if (isLate) StatusLateBg else StatusPresentBg,
                fg = if (isLate) StatusLateColor else StatusPresentColor,
                icon = if (isLate) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                title = if (isLate) {
                    "${feedback.student.fullName} — Terlambat ${feedback.lateMinutes} mnt"
                } else {
                    "${feedback.student.fullName} — $sessionTag"
                },
                subtitle = "${feedback.student.className} • ${feedback.session.label} • ${feedback.method.label} • Jam ${feedback.checkInTime}$faceTag"
            )
        }
        is ScanFeedback.AlreadyCheckedIn -> {
            val isBreak = feedback.session == AttendanceSession.AFTER_BREAK
            val timeShown = if (isBreak) {
                feedback.existingRecord.afterBreakCheckInTime.ifBlank { "-" }
            } else {
                feedback.existingRecord.checkInTime.ifBlank { "-" }
            }
            val statusLabel = if (isBreak) {
                feedback.existingRecord.afterBreakStatusEnum()?.label ?: "Hadir"
            } else {
                feedback.existingRecord.statusEnum().label
            }
            val lateMnt = if (isBreak) feedback.existingRecord.afterBreakLateMinutes else feedback.existingRecord.lateMinutes
            val statusDetail = if (lateMnt > 0) "$statusLabel (+$lateMnt mnt)" else statusLabel
            FeedbackVisual(
                bg = MaterialTheme.colorScheme.secondaryContainer,
                fg = MaterialTheme.colorScheme.onSecondaryContainer,
                icon = Icons.Default.CheckCircle,
                title = if (isBreak) {
                    "${feedback.student.fullName} — Sudah Absen Istirahat"
                } else {
                    "${feedback.student.fullName} — Sudah Absen Hari Ini"
                },
                subtitle = "${feedback.student.className} • NIS ${feedback.student.nis} • Status: $statusDetail • Jam $timeShown"
            )
        }
        is ScanFeedback.FaceMismatch -> FeedbackVisual(
            bg = StatusAbsentBg,
            fg = StatusAbsentColor,
            icon = Icons.Default.WarningAmber,
            title = "Wajah Ditolak — ${feedback.student.fullName}",
            subtitle = "${feedback.reason} (Kecocokan ${feedback.scorePercent}% / Min ${feedback.thresholdPercent}%)"
        )
        is ScanFeedback.HolidayNotice -> FeedbackVisual(
            bg = StatusHolidayBg,
            fg = StatusHolidayColor,
            icon = Icons.Default.EventBusy,
            title = "Hari Libur: ${feedback.holidayTitle}",
            subtitle = "Siswa: ${feedback.student?.fullName ?: feedback.rawCode}"
        )
        is ScanFeedback.NotFound -> FeedbackVisual(
            bg = StatusAbsentBg,
            fg = StatusAbsentColor,
            icon = Icons.Default.ErrorOutline,
            title = "Kartu / QR Tidak Terdaftar",
            subtitle = "Kode: ${feedback.rawCode}"
        )
        is ScanFeedback.PairingNotice -> FeedbackVisual(
            bg = if (feedback.success) StatusPresentBg else StatusAbsentBg,
            fg = if (feedback.success) StatusPresentColor else StatusAbsentColor,
            icon = if (feedback.success) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
            title = feedback.title,
            subtitle = feedback.message
        )
        is ScanFeedback.Error -> FeedbackVisual(
            bg = StatusAbsentBg,
            fg = StatusAbsentColor,
            icon = Icons.Default.ErrorOutline,
            title = "Gagal Memproses Scan",
            subtitle = feedback.message
        )
        ScanFeedback.Idle -> return
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(26.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.Bold)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = if (feedback is ScanFeedback.NotFound) JetBrainsMono else MaterialTheme.typography.bodySmall.fontFamily,
                        color = fg.copy(alpha = 0.9f)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup info", tint = fg)
                }
            }
            if (feedback is ScanFeedback.HolidayNotice) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { onForceHolidayCheckIn(feedback) }) {
                        Text("Tetap Catat Hadir", color = fg, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private data class FeedbackVisual(
    val bg: Color,
    val fg: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val title: String,
    val subtitle: String
)
