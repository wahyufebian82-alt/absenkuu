package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.LanServerStatus
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val FIREBASE_PROJECT_ID = "gen-lang-client-0331698379"

@Composable
fun TutorialGuideDialog(
    lanServerStatus: LanServerStatus,
    serverCode: String = "",
    isServerOwner: Boolean = true,
    isAdmin: Boolean = isServerOwner,
    joinedServerEmail: String = "",
    onlinePwaUrl: String = "",
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onOpenOnlinePwa: () -> Unit = {},
    onExportWebHostingZip: () -> Unit = {},
    onShareWebHostingZip: () -> Unit = {},
    onExportPcScript: () -> Unit,
    onExportPcZip: () -> Unit = {},
    onExportPcBat: () -> Unit = {},
    onExportPcSh: () -> Unit = {},
    onSharePcDesktopZip: () -> Unit = {},
    onSharePcAppInstaller: () -> Unit = {}
) {
    val context = LocalContext.current
    var tabIndex by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    val currentUser = remember { Firebase.auth.currentUser }
    val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }
    val consoleUrl = remember(databaseId) {
        "https://console.firebase.google.com/project/$FIREBASE_PROJECT_ID/firestore/databases/$databaseId/data"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Panduan Web Online, Hosting & Server PC",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ScrollableTabRow(
                    selectedTabIndex = tabIndex,
                    edgePadding = 0.dp
                ) {
                    Tab(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0 },
                        text = { Text("1. Web & Server PC") }
                    )
                    Tab(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1 },
                        text = { Text("2. Multi-HP & Guru") }
                    )
                    Tab(
                        selected = tabIndex == 2,
                        onClick = { tabIndex = 2 },
                        text = { Text("3. Cloud") }
                    )
                    Tab(
                        selected = tabIndex == 3,
                        onClick = { tabIndex = 3 },
                        text = { Text("4. Excel, Scan & WA") }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(370.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (tabIndex) {
                        0 -> EnterPcServerStepByStepTab(
                            lanServerStatus = lanServerStatus,
                            onlinePwaUrl = onlinePwaUrl,
                            onCopy = { label, value -> copyText(context, label, value) },
                            onOpenUrl = { url -> openBrowserUrl(context, url) },
                            onOpenOnlinePwa = onOpenOnlinePwa,
                            onExportWebHostingZip = onExportWebHostingZip,
                            onShareWebHostingZip = onShareWebHostingZip,
                            onExportPcScript = onExportPcScript,
                            onExportPcZip = onExportPcZip,
                            onExportPcBat = onExportPcBat,
                            onExportPcSh = onExportPcSh,
                            onSharePcDesktopZip = onSharePcDesktopZip,
                            onSharePcAppInstaller = onSharePcAppInstaller
                        )
                        1 -> MultiPhoneAndTeacherTab(
                            email = currentUser?.email ?: "-",
                            serverCode = serverCode,
                            isServerOwner = isServerOwner,
                            isAdmin = isAdmin,
                            joinedServerEmail = joinedServerEmail,
                            onCopy = { label, value -> copyText(context, label, value) }
                        )
                        2 -> CloudTutorialTab(
                            email = currentUser?.email ?: "-",
                            uid = currentUser?.uid ?: "-",
                            projectId = FIREBASE_PROJECT_ID,
                            databaseId = databaseId,
                            consoleUrl = consoleUrl,
                            onCopy = { label, value -> copyText(context, label, value) },
                            onOpenUrl = { url -> openBrowserUrl(context, url) }
                        )
                        else -> ScanExcelAndWhatsappTab()
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Mengerti")
            }
        }
    )
}

@Composable
private fun EnterPcServerStepByStepTab(
    lanServerStatus: LanServerStatus,
    onlinePwaUrl: String,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenOnlinePwa: () -> Unit,
    onExportWebHostingZip: () -> Unit,
    onShareWebHostingZip: () -> Unit,
    onExportPcScript: () -> Unit,
    onExportPcZip: () -> Unit,
    onExportPcBat: () -> Unit,
    onExportPcSh: () -> Unit,
    onSharePcDesktopZip: () -> Unit,
    onSharePcAppInstaller: () -> Unit
) {
    TutorialSectionCard(
        icon = Icons.Default.Language,
        title = "Cara Mudah Pakai Web Online (PWA) atau Hosting Sendiri",
        body = "Semua kode & data sekolah otomatis terbawa. Kode QR selalu langsung tampil di layar PC tanpa tunggu Wi-Fi!"
    )

    // BAGIAN 1: Web Online PWA (Langsung Buka Tanpa Hosting)
    Surface(
        color = StatusPresentBg.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CARA 1 — BUKA WEB ONLINE LANGSUNG (PALING SIMPEL)",
                style = MaterialTheme.typography.titleSmall,
                color = StatusPresentColor,
                fontWeight = FontWeight.Bold
            )
            StepLine(1, "Ketuk 'Buka Web Online Sekarang' di bawah (atau salin linknya lalu buka di Chrome / Edge PC mana saja).")
            StepLine(2, "Di pojok kanan atas Web, klik tombol 'Install Aplikasi PC (PWA)' (atau ikon komputer+ di Address Bar) agar terpasang jadi aplikasi Desktop di PC.")
            StepLine(3, "Klik 'Masuk Google Admin (Live Cloud)' di web agar sinkron real-time dengan HP Guru & Admin. QR siap scan selalu muncul di halaman!")

            Button(
                onClick = onOpenOnlinePwa,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buka Web Online Sekarang", maxLines = 1)
            }
            if (onlinePwaUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = { onCopy("Link Web Online PWA", onlinePwaUrl) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Salin Link Auto-Config Sekolah", maxLines = 1)
                }
            }
        }
    }

    // BAGIAN 2: Tutorial Upload Paket Hosting Sendiri (3 Langkah Simpel)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CARA 2 — UNDUH & UPLOAD PAKET HOSTING (.ZIP)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            StepLine(1, "Ketuk 'Unduh Paket Hosting (.zip)' di bawah. File ZIP sudah terisi otomatis nama sekolah, kode, & data awal siswa.")
            StepLine(2, "Ekstrak ZIP tersebut di PC, lalu upload isi foldernya ke salah satu hosting:\n• Paling Cepat (Tanpa Koding): buka app.netlify.com/drop lalu seret folder hasil ekstrak ke sana (10 detik langsung online!).\n• cPanel / Hosting Sekolah: upload semua file ke folder public_html.\n• Firebase Hosting: jalankan firebase deploy --only hosting.")
            StepLine(3, "Opsional: tempel alamat website baru Anda di Pengaturan -> 'Pakai Domain Hosting Sendiri' agar tombol Buka Web Online mengarah ke domain Anda.")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onExportWebHostingZip,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Unduh Hosting (.zip)", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onShareWebHostingZip,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.8f)
                ) {
                    Text("Kirim ZIP", maxLines = 1)
                }
            }
        }
    }

    HorizontalDivider()

    // BAGIAN 3: Aplikasi Desktop Windows (.exe) / Mac / Linux
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "CARA 3 — APLIKASI DESKTOP OFFLINE (.EXE PC)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
            StepLine(1, "Unduh 'Aplikasi Desktop (.zip)', ekstrak di Windows, lalu klik 2x 'Jalankan-AbsenKu-Desktop.bat'.")
            StepLine(2, "Aplikasi langsung terbuka membawa data sekolah & Kode QR di layar (otomatis bisa discan dari HP Admin tab Pengaturan -> Scan QR Server PC).")

            Button(
                onClick = onExportPcZip,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unduh Aplikasi Desktop (.zip — Siap Pakai)", maxLines = 1)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onSharePcDesktopZip,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Kirim ZIP ke WA", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportPcBat,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("1-File (.bat)", maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onSharePcAppInstaller,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Kirim .bat", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportPcSh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Mac/Linux (.sh)", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportPcScript,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(0.6f)
                ) {
                    Text(".js", maxLines = 1)
                }
            }
        }
    }

    val activeLanUrls = lanServerStatus.allUrls.filter { it.isNotBlank() }
        .ifEmpty { listOfNotNull(lanServerStatus.url.takeIf { it.isNotBlank() }) }
    if (lanServerStatus.running && activeLanUrls.isNotEmpty()) {
        activeLanUrls.forEach { targetUrl ->
            val label = if (targetUrl.startsWith("http://100.")) {
                "Alamat Server PC Aktif (Tailscale / Beda Jaringan)"
            } else {
                "Alamat Server PC Aktif (1 Wi-Fi / Hotspot)"
            }
            CopyableCodeBox(
                label = label,
                value = targetUrl,
                onCopy = { onCopy("URL Server PC", targetUrl) }
            )
        }
    } else {
        StepBox(
            step = "Info Alamat Browser PC",
            content = "Aktifkan Wi-Fi / Hotspot / Tailscale HP dan hidupkan switch 'Server Kontrol PC di HP' di tab Pengaturan agar alamat http://IP-HP:8088 muncul di sini (bukan localhost)."
        )
    }

    StepBox(
        step = "Tips Cepat & Fitur Lengkap",
        content = "• Tidak perlu install Node.js lagi di Windows — aplikasi desktop (.exe) otomatis dibuat dari .NET bawaan Windows dan langsung aktif lagi (Auto-Start) saat PC dinyalakan.\n" +
            "• Bisa dipasang di BANYAK PC sekaligus (TU, Gerbang, Ruang Guru) dan sudah mendukung Input Data Siswa & Kelas baru langsung dari Server PC!\n" +
            "• Atur hari libur mingguan (termasuk Hari Jumat Libur) dan sesi 'Absen Setelah Istirahat' di tab Pengaturan HP atau Pengaturan di Server PC."
    )
}

@Composable
private fun StepLine(number: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.size(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MultiPhoneAndTeacherTab(
    email: String,
    serverCode: String,
    isServerOwner: Boolean,
    isAdmin: Boolean,
    joinedServerEmail: String,
    onCopy: (String, String) -> Unit
) {
    TutorialSectionCard(
        icon = Icons.Default.Groups,
        title = "Tambah Akun Admin & Akun Google Guru (1 Rekapan)",
        body = "Setiap guru atau admin tambahan dapat login memakai Akun Google pribadi di HP masing-masing. Semua absen tetap masuk menjadi 1 rekapan real-time."
    )

    StepBox(
        step = "1. Pilih Peran: Akun Guru atau Akun Admin",
        content = "• Akun Guru: hanya scan RFID/QR, input absen manual, melihat rekap Excel/WA, tidak bisa ubah jadwal/siswa.\n" +
            "• Akun Admin: akses penuh mengelola siswa, kelas, Excel, jadwal masuk, hari libur, Server PC, serta menambah akun Guru/Admin lain."
    )

    StepBox(
        step = "2. Cara Menambah Akun Guru / Admin di Pengaturan",
        content = "Buka tab Pengaturan -> 'Tambah Akun Google Guru / Admin' -> masukkan email Google -> pilih chip 'Akun Guru' atau 'Akun Admin' -> ketuk Tambah. Anda juga dapat mengubah peran kapan saja lewat tombol Jadikan Admin / Jadikan Guru."
    )

    StepBox(
        step = "3. Banyak HP & Banyak PC Scan Bersamaan = 1 Rekapan",
        content = "HP Guru A di gerbang depan, HP Guru B di gerbang belakang, serta Server PC di beberapa komputer semuanya langsung menulis ke 1 database harian yang sama dengan sistem anti-dobel."
    )

    if (serverCode.isNotBlank()) {
        CopyableCodeBox(
            label = if (isAdmin) "Kode Server Sekolah Anda" else "Kode Server Sekolah Terhubung",
            value = serverCode,
            onCopy = { onCopy("Kode Server", serverCode) }
        )
    }

    if (!isServerOwner && joinedServerEmail.isNotBlank()) {
        CopyableCodeBox(
            label = "Email Akun Server Utama",
            value = joinedServerEmail,
            onCopy = { onCopy("Email Server", joinedServerEmail) }
        )
    } else {
        CopyableCodeBox(
            label = "Email Google Aktif di HP Ini",
            value = email,
            onCopy = { onCopy("Email Google", email) }
        )
    }
}

@Composable
private fun CloudTutorialTab(
    email: String,
    uid: String,
    projectId: String,
    databaseId: String,
    consoleUrl: String,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    TutorialSectionCard(
        icon = Icons.Default.CloudDone,
        title = "Cara Masuk & Cek Data di Cloud (Firebase)",
        body = "Semua data siswa, kelas, absen gabungan multi-HP real-time, hari libur, serta rekap harian & bulanan otomatis tersimpan di Cloud Firestore. Tidak harus satu Wi-Fi."
    )

    StepBox(
        step = "Langkah 1 — Masuk dari Perangkat Lain",
        content = "Untuk kontrol penuh (Server Utama), login di perangkat admin memakai Akun Google Server Utama. Untuk guru pengabsen, login memakai akun Google pribadi guru yang sudah diizinkan."
    )

    StepBox(
        step = "Langkah 2 — Lihat Database Cloud dari Browser PC",
        content = "Buka Firebase Console di browser PC dengan akun Google pengelola project, lalu pilih Cloud Firestore database berikut:"
    )

    CopyableCodeBox(label = "Email Akun Aktif", value = email, onCopy = { onCopy("Email", email) })
    CopyableCodeBox(label = "User ID (UID Path: users/<uid>)", value = uid, onCopy = { onCopy("UID", uid) })
    CopyableCodeBox(label = "Project ID", value = projectId, onCopy = { onCopy("Project ID", projectId) })
    CopyableCodeBox(label = "Firestore Database ID", value = databaseId, onCopy = { onCopy("Database ID", databaseId) })

    OutlinedButton(
        onClick = { onOpenUrl(consoleUrl) },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Buka Firebase Console Cloud")
    }

    StepBox(
        step = "Langkah 3 — Cek Arsip Rekap Cloud",
        content = "Di tab Rekap -> ketuk banner 'Rekap Gabungan Multi-HP', Anda bisa melihat arsip harian (daily_recaps) & bulanan (monthly_recaps)."
    )
}

@Composable
private fun ScanExcelAndWhatsappTab() {
    TutorialSectionCard(
        icon = Icons.Default.QrCodeScanner,
        title = "Panduan Cepat Excel, Scan & WhatsApp",
        body = "Alur harian penggunaan AbsenKu di sekolah:"
    )

    StepBox(
        step = "1. Impor Data Siswa Excel, Tambah via PC & Cetak QR",
        content = "Buka tab Data -> ketuk 'Excel / Massal' atau tambah siswa langsung lewat Server PC (bisa pilih/buat kelas manual). Ketuk 'Cetak QR Siswa' untuk mencetak kartu QR format A4 PDF."
    )
    StepBox(
        step = "2. Absensi Masuk Pagi & Setelah Istirahat",
        content = "Di tab Scan, pilih sesi 'Masuk Pagi' atau 'Setelah Istirahat'. Tap kartu e-KTP/MIFARE/RFID ke NFC HP, pakai Reader USB, atau scan QR siswa — jam masuk pagi dan istirahat tercatat terpisah."
    )
    StepBox(
        step = "3. Ekspor Rekapan Data Excel (.xlsx) Disertai Nama Siswa",
        content = "Di tab Rekap (Harian, Mingguan, atau Bulanan), ketuk tombol 'Excel (.xlsx)'. File Excel berisi NIS, Nama Siswa, Kelas, Status, Jam Masuk, Jam Setelah Istirahat, Menit Telat, Catatan, plus Sheet Ringkasan Kelas / Matriks Tanggal!"
    )
    StepBox(
        step = "4. Kirim Rekap WA Wali Kelas",
        content = "Di Beranda atau tab Rekap, ketuk 'WA Wali Kelas', pilih kelas, dan laporan harian rapi otomatis dikirim ke WhatsApp wali kelas."
    )
}

@Composable
private fun TutorialSectionCard(
    icon: ImageVector,
    title: String,
    body: String
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun StepBox(step: String, content: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = content,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun CopyableCodeBox(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.SemiBold
                )
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Salin $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label disalin", Toast.LENGTH_SHORT).show()
}

private fun openBrowserUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        Toast.makeText(context, "Tidak ada browser yang tersedia", Toast.LENGTH_SHORT).show()
    }
}
