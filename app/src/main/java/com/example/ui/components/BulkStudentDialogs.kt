package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.util.ExcelImportResult
import com.example.util.ExcelStudentImporter
import com.example.util.ImportedStudentRow
import com.example.util.QrPrintHelper
import com.example.util.RfidUidGenerator
import kotlin.math.ceil

private data class DraftRow(
    val nis: String = "",
    val fullName: String = "",
    val rfidUid: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkStudentImportDialog(
    classes: List<SchoolClass>,
    onDismiss: () -> Unit,
    onImportRows: (List<ImportedStudentRow>, Boolean) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(0) } // 0=File Excel/CSV, 1=Tabel Massal, 2=Tempel Teks
    var defaultClassName by remember(classes) {
        mutableStateOf(classes.firstOrNull()?.name ?: "X IPA 1")
    }
    var classDropdownExpanded by remember { mutableStateOf(false) }
    var autoGenerateEmptyRfid by remember { mutableStateOf(true) }

    // File mode state
    var fileResult by remember { mutableStateOf<ExcelImportResult?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }

    // Multi-row table mode state (start with 3 empty rows)
    val tableRows = remember {
        mutableStateListOf(DraftRow(), DraftRow(), DraftRow())
    }

    // Paste mode state
    var pastedText by remember { mutableStateOf("") }
    val pastedParsed = remember(pastedText, defaultClassName) {
        if (pastedText.isBlank()) null
        else ExcelStudentImporter.parseFromPastedText(pastedText, defaultClassName)
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            fileError = null
            ExcelStudentImporter.parseFromUri(context, uri, defaultClassName)
                .onSuccess { res ->
                    fileResult = res
                    if (res.rows.isEmpty()) {
                        fileError = "Tidak ada baris siswa valid ditemukan. Pastikan kolom NIS dan Nama terisi."
                    }
                }
                .onFailure { err ->
                    fileResult = null
                    fileError = err.localizedMessage ?: "Gagal membaca file Excel/CSV."
                }
        }
    }

    val saveTemplateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(ExcelStudentImporter.buildExcelTemplateCsv().toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Template CSV Excel berhasil disimpan", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Gagal menyimpan template: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val readyRows: List<ImportedStudentRow> = when (mode) {
        0 -> fileResult?.rows.orEmpty()
        1 -> tableRows.mapNotNull { r ->
            val nis = r.nis.trim()
            val name = r.fullName.trim()
            if (nis.isNotEmpty() && name.isNotEmpty()) {
                ImportedStudentRow(
                    nis = nis,
                    fullName = name,
                    className = defaultClassName.trim().ifEmpty { "Umum" },
                    rfidUid = r.rfidUid.trim(),
                    qrCode = "ABSENKU:$nis"
                )
            } else {
                null
            }
        }
        else -> pastedParsed?.rows.orEmpty()
    }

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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Input Siswa Excel & Massal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Tutup")
                    }
                }

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val tabs = listOf("Excel/CSV", "Tabel Massal", "Tempel")
                    tabs.forEachIndexed { idx, label ->
                        SegmentedButton(
                            selected = mode == idx,
                            onClick = { mode = idx },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                            modifier = Modifier.testTag("bulk_mode_tab_$idx")
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }

                // Default Class selector / input
                ExposedDropdownMenuBox(
                    expanded = classDropdownExpanded && classes.isNotEmpty(),
                    onExpandedChange = { if (classes.isNotEmpty()) classDropdownExpanded = !classDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = defaultClassName,
                        onValueChange = { defaultClassName = it },
                        label = { Text("Kelas Default (jika tidak ada di file/tabel)") },
                        trailingIcon = {
                            if (classes.isNotEmpty()) {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = classDropdownExpanded)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                    )
                    if (classes.isNotEmpty()) {
                        ExposedDropdownMenu(
                            expanded = classDropdownExpanded,
                            onDismissRequest = { classDropdownExpanded = false }
                        ) {
                            classes.forEach { cls ->
                                DropdownMenuItem(
                                    text = { Text(cls.name) },
                                    onClick = {
                                        defaultClassName = cls.name
                                        classDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Surface(
                    color = StatusPresentBg.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Buat UID RFID Otomatis jika Kosong",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusPresentColor,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Siswa tanpa UID RFID langsung dibuatkan UID unik siap pakai.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = autoGenerateEmptyRfid,
                            onCheckedChange = { autoGenerateEmptyRfid = it },
                            modifier = Modifier.testTag("bulk_auto_uid_switch")
                        )
                    }
                }

                when (mode) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Format Kolom Excel (.xlsx / .csv):",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = "NIS | Nama Lengkap | Kelas | UID RFID | Kode QR | No HP Ortu",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Kelas baru di Excel akan dibuat otomatis jika belum terdaftar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        openDocLauncher.launch(
                                            arrayOf(
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/csv",
                                                "text/plain",
                                                "*/*"
                                            )
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("pick_excel_file_button")
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pilih File Excel", maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = { saveTemplateLauncher.launch("template_siswa_absenku.csv") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_template_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Template", maxLines = 1)
                                }
                            }

                            TextButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Template Excel Siswa AbsenKu")
                                        putExtra(Intent.EXTRA_TEXT, ExcelStudentImporter.buildExcelTemplateCsv())
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan Template CSV"))
                                }
                            ) {
                                Text("Bagikan contoh format ke WhatsApp / Email")
                            }

                            if (fileError != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = fileError!!,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            fileResult?.let { res ->
                                if (res.rows.isNotEmpty()) {
                                    Surface(
                                        color = StatusPresentBg,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "${res.sourceLabel}: ${res.rows.size} siswa siap diimpor",
                                                color = StatusPresentColor,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (res.skippedCount > 0) {
                                                Text(
                                                    text = "${res.skippedCount} baris dilewati (NIS/Nama kosong)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            res.rows.take(6).forEach { row ->
                                                Text(
                                                    text = "• ${row.nis} — ${row.fullName} (${row.className})",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            if (res.rows.size > 6) {
                                                Text(
                                                    text = "...dan ${res.rows.size - 6} siswa lainnya",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${tableRows.size} baris input (${readyRows.size} siap)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = { tableRows.add(DraftRow()) }
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text("1 Baris")
                                    }
                                    OutlinedButton(
                                        onClick = { repeat(5) { tableRows.add(DraftRow()) } },
                                        modifier = Modifier.testTag("add_5_rows_button")
                                    ) {
                                        Text("+5 Baris")
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp, max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(tableRows) { idx, row ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Siswa #${idx + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                if (tableRows.size > 1) {
                                                    IconButton(
                                                        onClick = { tableRows.removeAt(idx) },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus baris", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedTextField(
                                                    value = row.nis,
                                                    onValueChange = { tableRows[idx] = row.copy(nis = it) },
                                                    label = { Text("NIS") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(0.9f)
                                                )
                                                OutlinedTextField(
                                                    value = row.fullName,
                                                    onValueChange = { tableRows[idx] = row.copy(fullName = it) },
                                                    label = { Text("Nama Lengkap") },
                                                    singleLine = true,
                                                    modifier = Modifier.weight(1.4f)
                                                )
                                            }
                                            OutlinedTextField(
                                                value = row.rfidUid,
                                                onValueChange = { tableRows[idx] = row.copy(rfidUid = it.uppercase()) },
                                                label = { Text("UID RFID (Kosong = Otomatis)") },
                                                singleLine = true,
                                                trailingIcon = {
                                                    TextButton(
                                                        onClick = {
                                                            val used = tableRows.map { it.rfidUid }
                                                            tableRows[idx] = row.copy(
                                                                rfidUid = RfidUidGenerator.generateUniqueUid(used)
                                                            )
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(3.dp))
                                                        Text("Auto")
                                                    }
                                                },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Column(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Salin baris dari Excel / Google Sheets lalu tempel di sini (format: NIS, Nama, Kelas, RFID):",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = pastedText,
                                onValueChange = { pastedText = it },
                                placeholder = {
                                    Text("2026101\tAndi Pratama\tX IPA 1\t04A1B2C3\n2026102\tSiti Nurhaliza\tX IPA 1")
                                },
                                minLines = 5,
                                maxLines = 8,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bulk_paste_input")
                            )
                            if (pastedParsed != null) {
                                Text(
                                    text = "${pastedParsed.rows.size} siswa terdeteksi siap disimpan",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (pastedParsed.rows.isNotEmpty()) StatusPresentColor else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Batal")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = readyRows.isNotEmpty(),
                        onClick = { onImportRows(readyRows, autoGenerateEmptyRfid) },
                        modifier = Modifier.testTag("confirm_bulk_import_button")
                    ) {
                        Text("Simpan ${readyRows.size} Siswa")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BulkPrintQrDialog(
    schoolName: String,
    classes: List<SchoolClass>,
    students: List<Student>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedClassId by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(false) }

    val targetStudents = remember(students, selectedClassId) {
        students.filter { it.active && (selectedClassId == null || it.classId == selectedClassId) }
    }
    val pageCount = ceil(targetStudents.size / 8.0).toInt().coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cetak Kartu QR Siswa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    val label = classes.firstOrNull { it.id == selectedClassId }?.name ?: "Semua Kelas"
                    OutlinedTextField(
                        value = label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Pilih Kelas yang Dicetak") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Semua Kelas (${students.count { it.active }} siswa)") },
                            onClick = {
                                selectedClassId = null
                                expanded = false
                            }
                        )
                        classes.forEach { cls ->
                            val count = students.count { it.active && it.classId == cls.id }
                            DropdownMenuItem(
                                text = { Text("${cls.name} ($count siswa)") },
                                onClick = {
                                    selectedClassId = cls.id
                                    expanded = false
                                }
                            )
                        }
                    }
                }

                Surface(
                    color = StatusPresentBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "${targetStudents.size} Kartu QR Siswa",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusPresentColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tata letak A4: $pageCount halaman (8 kartu per halaman). Bisa dicetak langsung atau disimpan sebagai PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetStudents.isNotEmpty(),
                onClick = {
                    val clsName = classes.firstOrNull { it.id == selectedClassId }?.name ?: "Semua Kelas"
                    QrPrintHelper.printStudentQrCards(
                        context = context,
                        schoolName = schoolName,
                        students = targetStudents,
                        jobTitle = "Kartu QR $clsName - $schoolName"
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("confirm_bulk_print_qr_button")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Cetak / PDF")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
