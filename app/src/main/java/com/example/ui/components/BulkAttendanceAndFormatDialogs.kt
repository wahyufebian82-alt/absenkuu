package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.SchoolClass
import com.example.data.model.Student
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusAbsentColor
import com.example.ui.theme.StatusPermitBg
import com.example.ui.theme.StatusPermitColor
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusPresentColor
import com.example.ui.theme.StatusSickBg
import com.example.ui.theme.StatusSickColor
import com.example.util.DateTimeUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassBulkAttendanceDialog(
    dateKey: String,
    classes: List<SchoolClass>,
    students: List<Student>,
    initialClassId: String? = null,
    breakEnabled: Boolean = true,
    onConfirm: (classIdOrAll: String, status: AttendanceStatus, session: AttendanceSession) -> Unit,
    onDismiss: () -> Unit
) {
    val activeStudents = remember(students) { students.filter { it.active } }
    var selectedClassId by remember(initialClassId, classes) {
        mutableStateOf(initialClassId ?: classes.firstOrNull()?.id ?: "ALL")
    }
    var selectedSession by remember { mutableStateOf(AttendanceSession.MORNING) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val targetCount = remember(activeStudents, selectedClassId) {
        if (selectedClassId == "ALL") activeStudents.size
        else activeStudents.count { it.classId == selectedClassId || it.className == selectedClassId }
    }
    val selectedLabel = remember(classes, selectedClassId, activeStudents) {
        if (selectedClassId == "ALL") "Semua Kelas (${activeStudents.size} siswa)"
        else {
            val cls = classes.firstOrNull { it.id == selectedClassId }
            if (cls != null) "${cls.name} ($targetCount siswa)" else "Pilih Kelas"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Absen 1 Kelas Sekaligus") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Tanggal ${DateTimeUtils.formatShortDay(dateKey)} • Pilih kelas lalu ketuk status untuk menandai seluruh siswa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ExposedDropdownMenuBox(
                    expanded = dropdownExpanded,
                    onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Kelas Target") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        classes.forEach { cls ->
                            val cnt = activeStudents.count { it.classId == cls.id }
                            DropdownMenuItem(
                                text = { Text("${cls.name} ($cnt siswa)") },
                                onClick = {
                                    selectedClassId = cls.id
                                    dropdownExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Semua Kelas (${activeStudents.size} siswa)") },
                            onClick = {
                                selectedClassId = "ALL"
                                dropdownExpanded = false
                            }
                        )
                    }
                }

                if (breakEnabled) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val sessions = listOf(
                            AttendanceSession.MORNING to "Masuk Pagi",
                            AttendanceSession.AFTER_BREAK to "Stlh Istirahat"
                        )
                        sessions.forEachIndexed { idx, (ses, label) ->
                            SegmentedButton(
                                selected = selectedSession == ses,
                                onClick = { selectedSession = ses },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = sessions.size)
                            ) {
                                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BulkStatusTileButton(
                            label = "Hadir",
                            icon = Icons.Default.CheckCircle,
                            containerColor = StatusPresentBg,
                            contentColor = StatusPresentColor,
                            enabled = targetCount > 0,
                            onClick = { onConfirm(selectedClassId, AttendanceStatus.HADIR, selectedSession) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bulk_class_hadir_button")
                        )
                        BulkStatusTileButton(
                            label = "Sakit",
                            icon = Icons.Default.MedicalServices,
                            containerColor = StatusSickBg,
                            contentColor = StatusSickColor,
                            enabled = targetCount > 0,
                            onClick = { onConfirm(selectedClassId, AttendanceStatus.SAKIT, AttendanceSession.MORNING) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bulk_class_sakit_button")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BulkStatusTileButton(
                            label = "Izin",
                            icon = Icons.Default.EventNote,
                            containerColor = StatusPermitBg,
                            contentColor = StatusPermitColor,
                            enabled = targetCount > 0,
                            onClick = { onConfirm(selectedClassId, AttendanceStatus.IZIN, AttendanceSession.MORNING) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bulk_class_izin_button")
                        )
                        BulkStatusTileButton(
                            label = "Alfa",
                            icon = Icons.Default.PersonOff,
                            containerColor = StatusAbsentBg,
                            contentColor = StatusAbsentColor,
                            enabled = targetCount > 0,
                            onClick = { onConfirm(selectedClassId, AttendanceStatus.ALFA, AttendanceSession.MORNING) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bulk_class_alfa_button")
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun BulkStatusTileButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 50.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun FormatStudentsConfirmDialog(
    studentCount: Int,
    classCount: Int,
    onConfirm: (clearAttendanceToo: Boolean, clearClassesToo: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var clearAttendanceToo by remember { mutableStateOf(true) }
    var clearClassesToo by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = { Text("Format / Bersihkan Data Siswa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = StatusAbsentBg.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, StatusAbsentColor.copy(alpha = 0.25f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Semua data siswa aktif ($studentCount siswa) akan dihapus permanen dari Cloud & Server PC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusAbsentColor,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { clearAttendanceToo = !clearAttendanceToo }
                ) {
                    Checkbox(
                        checked = clearAttendanceToo,
                        onCheckedChange = { clearAttendanceToo = it }
                    )
                    Text(
                        text = "Hapus juga seluruh riwayat absensi & rekap",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { clearClassesToo = !clearClassesToo }
                ) {
                    Checkbox(
                        checked = clearClassesToo,
                        onCheckedChange = { clearClassesToo = it }
                    )
                    Text(
                        text = "Hapus juga daftar kelas ($classCount kelas)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(clearAttendanceToo, clearClassesToo) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_format_students_button")
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Format Data")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
