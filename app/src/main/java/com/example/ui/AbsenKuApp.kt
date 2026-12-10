package com.example.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.AttendanceRepository
import com.example.data.model.ScanFeedback
import com.example.data.model.ServerPreferences
import com.example.data.model.UiState
import com.example.data.model.UsbReaderStatus
import com.example.data.server.LocalLanServerManager
import com.example.data.server.PcWebhookSyncClient
import com.example.data.server.ServerPreferencesRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.components.QrFeedbackHelper
import com.example.ui.components.TutorialGuideDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DirectoryScreen
import com.example.ui.screens.RecapScreen
import com.example.ui.screens.ScanFeedbackBanner
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.util.PcPwaHtmlBuilder
import com.example.util.PcServerBundleGenerator
import com.example.util.UsbRfidParser
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first

enum class NavTab(
    val route: String,
    val label: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    BERANDA("beranda", "Beranda", "AbsenKu", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    SCAN("scan", "Scan", "Scanner RFID & QR", Icons.Filled.QrCodeScanner, Icons.Outlined.QrCodeScanner),
    REKAP("rekap", "Rekap", "Rekap Absensi", Icons.Filled.Assessment, Icons.Outlined.Assessment),
    DATA("data", "Data", "Siswa & Kelas", Icons.Filled.Groups, Icons.Outlined.Groups),
    PENGATURAN("pengaturan", "Setelan", "Jadwal, Libur & Server", Icons.Filled.Settings, Icons.Outlined.Settings)
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AbsenKuApp(
    nfcTagFlow: SharedFlow<String>,
    usbScanFlow: SharedFlow<UsbRfidParser.ParsedUsbScan>? = null,
    usbReaderStatus: UsbReaderStatus = UsbReaderStatus(),
    onRefreshUsbReader: () -> Unit = {},
    auth: FirebaseAuth = Firebase.auth
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates automatically */ })
    } else {
        val prefsRepo = remember(appContext) { ServerPreferencesRepository(appContext) }
        val repository = remember(appContext) { AttendanceRepository(appContext) }
        val serverPrefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = ServerPreferences())
        var resolvedForUid by remember(user.uid) { mutableStateOf<String?>(null) }

        LaunchedEffect(user.uid, user.email) {
            val email = user.email.orEmpty().trim().lowercase()
            val currentPrefs = prefsRepo.preferencesFlow.first()

            // Verify existing joined server access if saved locally (keep connection when offline)
            val savedOwner = currentPrefs.joinedServerOwnerUid
            if (savedOwner.isNotBlank() && savedOwner != user.uid) {
                val stillAllowed = repository.verifyTeacherAccess(savedOwner, email)
                if (stillAllowed == false) {
                    prefsRepo.clearJoinedServer()
                }
            }

            // Auto-discover if this teacher's Google email is invited to a Dedicated Server Account
            if (email.isNotBlank()) {
                val link = repository.lookupTeacherLink(email).getOrNull()
                if (link != null && link.ownerUid != user.uid && link.active) {
                    prefsRepo.setJoinedServer(
                        ownerUid = link.ownerUid,
                        ownerEmail = link.ownerEmail,
                        schoolName = link.schoolName,
                        serverCode = link.serverCode
                    )
                }
            }
            resolvedForUid = user.uid
        }

        if (resolvedForUid != user.uid) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(modifier = Modifier.size(38.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Menghubungkan akun ${user.email ?: ""} ke server...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val activeWorkspaceUid = serverPrefs.joinedServerOwnerUid
                .takeIf { it.isNotBlank() && it != user.uid }
                ?: user.uid

            key(user.uid, activeWorkspaceUid) {
                AuthenticatedShell(
                    signedInUserId = user.uid,
                    signedInEmail = user.email.orEmpty(),
                    workspaceOwnerId = activeWorkspaceUid,
                    nfcTagFlow = nfcTagFlow,
                    usbScanFlow = usbScanFlow,
                    usbReaderStatus = usbReaderStatus,
                    onRefreshUsbReader = onRefreshUsbReader
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    signedInUserId: String,
    signedInEmail: String,
    workspaceOwnerId: String,
    nfcTagFlow: SharedFlow<String>,
    usbScanFlow: SharedFlow<UsbRfidParser.ParsedUsbScan>?,
    usbReaderStatus: UsbReaderStatus,
    onRefreshUsbReader: () -> Unit
) {
    val viewModel: AttendanceViewModel = viewModel(
        key = "${signedInUserId}_$workspaceOwnerId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance(databaseId)
                AttendanceViewModel(
                    repository = AttendanceRepository(db),
                    serverPrefsRepo = ServerPreferencesRepository(app),
                    lanServerManager = LocalLanServerManager(),
                    pcWebhookClient = PcWebhookSyncClient(),
                    signedInUserId = signedInUserId,
                    signedInEmail = signedInEmail,
                    workspaceOwnerId = workspaceOwnerId
                )
            }
        }
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val serverPreferences by viewModel.serverPreferences.collectAsStateWithLifecycle()
    val authorizedTeachers by viewModel.authorizedTeachers.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val lanServerStatus by viewModel.lanServerStatus.collectAsStateWithLifecycle()
    val pcSyncStatus by viewModel.pcSyncStatus.collectAsStateWithLifecycle()
    val scanFeedback by viewModel.scanFeedback.collectAsStateWithLifecycle()
    val lastScannedRfidUid by viewModel.lastScannedRfidUid.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableStateOf(NavTab.BERANDA) }
    var showTutorialDialog by remember { mutableStateOf(false) }
    var tutorialInitialTab by remember { mutableStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val currentDashboardData = (dashboardState as? UiState.Success)?.data
    val currentSchoolName = currentDashboardData?.settings?.schoolName ?: "AbsenKu"
    val currentPreConfig = remember(
        currentDashboardData,
        serverPreferences,
        viewModel.serverCode,
        viewModel.workspaceOwnerId,
        signedInEmail
    ) {
        viewModel.buildPcPreConfig(currentDashboardData)
    }
    val onlinePwaUrl = remember(currentPreConfig) {
        PcPwaHtmlBuilder.buildOnlinePwaConfigUrl(currentPreConfig.hostedWebUrl, currentPreConfig)
    }

    val openOnlineWebPwa: () -> Unit = {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(onlinePwaUrl))
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Tidak ada browser yang tersedia di perangkat ini",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val saveWebHostingZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            try {
                val zipBytes = PcServerBundleGenerator.buildWebHostingZipBytes(currentPreConfig)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(zipBytes)
                }
                Toast.makeText(
                    context,
                    "Paket Web Hosting PWA disimpan (AbsenKu-Web-Hosting-PWA.zip)! Ekstrak & upload ke hosting pilihan Anda.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan paket hosting ZIP: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val shareWebHostingZip: () -> Unit = {
        val zipBytes = PcServerBundleGenerator.buildWebHostingZipBytes(currentPreConfig)
        PcServerBundleGenerator.shareInstallerBytes(
            context = context,
            fileName = "AbsenKu-Web-Hosting-PWA.zip",
            bytes = zipBytes,
            mimeType = "application/zip"
        ).onFailure { err ->
            Toast.makeText(
                context,
                "Gagal membagikan paket hosting: ${err.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val savePcScriptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/javascript")
    ) { uri ->
        if (uri != null) {
            try {
                val script = PcServerBundleGenerator.buildNodePcServerScript(serverPreferences.pcApiKey, currentPreConfig)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(script.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(
                    context,
                    "Script Server PC disimpan (absenku-pc-server.js)",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan script: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val savePcBatLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            try {
                val bat = PcServerBundleGenerator.buildWindowsAppInstallerBat(serverPreferences.pcApiKey, currentPreConfig)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bat.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(
                    context,
                    "Installer Aplikasi PC disimpan (AbsenKu-Server-PC-Setup.bat)! Kirim ke PC & klik 2x untuk install ke Desktop.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan installer PC: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val savePcShLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-sh")
    ) { uri ->
        if (uri != null) {
            try {
                val sh = PcServerBundleGenerator.buildMacLinuxAppInstallerSh(serverPreferences.pcApiKey, currentPreConfig)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(sh.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(
                    context,
                    "Installer Aplikasi Mac/Linux disimpan (AbsenKu-Server-PC-MacLinux.sh)!",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan installer Mac/Linux: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val savePcZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            try {
                val zipBytes = PcServerBundleGenerator.buildWindowsDesktopAppZipBytes(
                    defaultApiKey = serverPreferences.pcApiKey,
                    schoolName = currentSchoolName,
                    preConfig = currentPreConfig
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(zipBytes)
                }
                Toast.makeText(
                    context,
                    "Aplikasi Desktop PC disimpan (AbsenKu-Server-PC-Desktop.zip)! Ekstrak di PC & klik 2x Jalankan-AbsenKu-Desktop.bat.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gagal menyimpan paket ZIP PC: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val sharePcDesktopZip: () -> Unit = {
        val zipBytes = PcServerBundleGenerator.buildWindowsDesktopAppZipBytes(
            defaultApiKey = serverPreferences.pcApiKey,
            schoolName = currentSchoolName,
            preConfig = currentPreConfig
        )
        PcServerBundleGenerator.shareInstallerBytes(
            context = context,
            fileName = "AbsenKu-Server-PC-Desktop.zip",
            bytes = zipBytes,
            mimeType = "application/zip"
        ).onFailure { err ->
            Toast.makeText(
                context,
                "Gagal membagikan paket Desktop PC: ${err.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val sharePcAppInstaller: () -> Unit = {
        val bat = PcServerBundleGenerator.buildWindowsAppInstallerBat(serverPreferences.pcApiKey, currentPreConfig)
        PcServerBundleGenerator.shareInstallerFile(
            context = context,
            fileName = "AbsenKu-Server-PC-Setup.bat",
            content = bat
        ).onFailure { err ->
            Toast.makeText(
                context,
                "Gagal membagikan installer: ${err.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    if (showTutorialDialog) {
        TutorialGuideDialog(
            lanServerStatus = lanServerStatus,
            serverCode = viewModel.serverCode,
            isServerOwner = viewModel.isServerOwner,
            isAdmin = isAdmin,
            joinedServerEmail = serverPreferences.joinedServerOwnerEmail,
            onlinePwaUrl = onlinePwaUrl,
            initialTab = tutorialInitialTab,
            onDismiss = { showTutorialDialog = false },
            onOpenOnlinePwa = openOnlineWebPwa,
            onExportWebHostingZip = { saveWebHostingZipLauncher.launch("AbsenKu-Web-Hosting-PWA.zip") },
            onShareWebHostingZip = shareWebHostingZip,
            onExportPcScript = { savePcScriptLauncher.launch("absenku-pc-server.js") },
            onExportPcZip = { savePcZipLauncher.launch("AbsenKu-Server-PC-Desktop.zip") },
            onExportPcBat = { savePcBatLauncher.launch("AbsenKu-Server-PC-Setup.bat") },
            onExportPcSh = { savePcShLauncher.launch("AbsenKu-Server-PC-MacLinux.sh") },
            onSharePcDesktopZip = sharePcDesktopZip,
            onSharePcAppInstaller = sharePcAppInstaller
        )
    }

    LaunchedEffect(nfcTagFlow) {
        nfcTagFlow.collect { uidHex ->
            viewModel.onNfcTagDetected(uidHex)
        }
    }

    LaunchedEffect(usbScanFlow) {
        usbScanFlow?.collect { scan ->
            viewModel.onUsbScanDetected(scan.code, scan.isQrPayload)
        }
    }

    LaunchedEffect(usbReaderStatus) {
        viewModel.updateUsbReaderStatus(usbReaderStatus)
    }

    LaunchedEffect(scanFeedback) {
        val fb = scanFeedback
        when (fb) {
            is ScanFeedback.Success,
            is ScanFeedback.AlreadyCheckedIn -> QrFeedbackHelper.triggerBeepAndVibrate(context, errorTone = false)
            is ScanFeedback.PairingNotice -> QrFeedbackHelper.triggerBeepAndVibrate(context, errorTone = !fb.success)
            is ScanFeedback.FaceMismatch,
            is ScanFeedback.NotFound,
            is ScanFeedback.Error -> QrFeedbackHelper.triggerBeepAndVibrate(context, errorTone = true)
            ScanFeedback.Idle,
            is ScanFeedback.HolidayNotice -> Unit
        }
        if (fb !is ScanFeedback.Idle) {
            val autoHideMs = when (fb) {
                is ScanFeedback.HolidayNotice -> 7000L
                is ScanFeedback.FaceMismatch,
                is ScanFeedback.NotFound,
                is ScanFeedback.Error -> 4200L
                else -> 3800L
            }
            delay(autoHideMs)
            viewModel.clearScanFeedback()
        }
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    BackHandler(enabled = selectedTab != NavTab.BERANDA) {
        selectedTab = NavTab.BERANDA
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    navigationIcon = {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .padding(start = 12.dp)
                                .size(36.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_art),
                                contentDescription = "Logo Aplikasi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                    },
                    title = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = selectedTab.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val hostLabel = serverPreferences.joinedServerSchoolName.ifBlank {
                                viewModel.serverCode
                            }
                            Text(
                                text = when {
                                    viewModel.isServerOwner -> "Server Utama • Kode ${viewModel.serverCode}"
                                    isAdmin -> "Admin ($hostLabel) • Kode ${viewModel.serverCode}"
                                    else -> "HP Guru -> Server $hostLabel"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                tutorialInitialTab = 0
                                showTutorialDialog = true
                            },
                            modifier = Modifier
                                .focusProperties { canFocus = false }
                                .testTag("tutorial_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Tutorial Cloud, Multi-HP & Server PC"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NavTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        when (val state = dashboardState) {
                            is UiState.Loading -> {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(40.dp))
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Menghubungkan ke server Cloud...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is UiState.Error -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Gagal Memuat Data",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (!viewModel.isServerOwner) {
                                            Button(onClick = { viewModel.disconnectFromJoinedServer() }) {
                                                Text("Putuskan Server")
                                            }
                                        }
                                        Button(onClick = { selectedTab = NavTab.PENGATURAN }) {
                                            Text("Pengaturan Akun")
                                        }
                                    }
                                }
                            }
                            is UiState.Success -> {
                                val data = state.data
                                Column(modifier = Modifier.fillMaxSize()) {
                                    AnimatedVisibility(visible = selectedTab != NavTab.SCAN && scanFeedback !is ScanFeedback.Idle) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            ScanFeedbackBanner(
                                                feedback = scanFeedback,
                                                onForceHolidayCheckIn = { holidayNotice ->
                                                    viewModel.processScan(
                                                        rawCode = holidayNotice.rawCode,
                                                        method = holidayNotice.method,
                                                        allowOnHoliday = true
                                                    )
                                                },
                                                onDismiss = { viewModel.clearScanFeedback() }
                                            )
                                        }
                                    }
                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        when (selectedTab) {
                                    NavTab.BERANDA -> DashboardScreen(
                                        data = data,
                                        lanServerStatus = lanServerStatus,
                                        serverPreferences = serverPreferences,
                                        isAdmin = isAdmin,
                                        viewModel = viewModel,
                                        onNavigateToDirectory = { selectedTab = NavTab.DATA },
                                        onNavigateToSettings = { selectedTab = NavTab.PENGATURAN }
                                    )
                                    NavTab.SCAN -> ScannerScreen(
                                        data = data,
                                        scanFeedback = scanFeedback,
                                        viewModel = viewModel,
                                        isAdmin = isAdmin,
                                        onRefreshUsbReader = onRefreshUsbReader
                                    )
                                    NavTab.REKAP -> RecapScreen(
                                        data = data,
                                        isAdmin = isAdmin,
                                        viewModel = viewModel
                                    )
                                    NavTab.DATA -> DirectoryScreen(
                                        data = data,
                                        lastScannedRfidUid = lastScannedRfidUid,
                                        isAdmin = isAdmin,
                                        viewModel = viewModel
                                    )
                                    NavTab.PENGATURAN -> SettingsScreen(
                                        data = data,
                                        serverPreferences = serverPreferences,
                                        lanServerStatus = lanServerStatus,
                                        pcSyncStatus = pcSyncStatus,
                                        authorizedTeachers = authorizedTeachers,
                                        usbReaderStatus = usbReaderStatus,
                                        onRefreshUsbReader = onRefreshUsbReader,
                                        isAdmin = isAdmin,
                                        viewModel = viewModel,
                                        onOpenTutorial = {
                                            tutorialInitialTab = 0
                                            showTutorialDialog = true
                                        },
                                        onOpenHostingTutorial = {
                                            tutorialInitialTab = 0
                                            showTutorialDialog = true
                                        },
                                        onOpenOnlinePwa = openOnlineWebPwa,
                                        onExportWebHostingZip = { saveWebHostingZipLauncher.launch("AbsenKu-Web-Hosting-PWA.zip") },
                                        onShareWebHostingZip = shareWebHostingZip,
                                        onExportPcScript = { savePcScriptLauncher.launch("absenku-pc-server.js") },
                                        onExportPcZip = { savePcZipLauncher.launch("AbsenKu-Server-PC-Desktop.zip") },
                                        onExportPcBat = { savePcBatLauncher.launch("AbsenKu-Server-PC-Setup.bat") },
                                        onExportPcSh = { savePcShLauncher.launch("AbsenKu-Server-PC-MacLinux.sh") },
                                        onSharePcDesktopZip = sharePcDesktopZip,
                                            onSharePcAppInstaller = sharePcAppInstaller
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
