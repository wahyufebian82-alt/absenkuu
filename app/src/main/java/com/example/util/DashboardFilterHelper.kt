package com.example.util

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.Student

/**
 * Pure filtering and sorting helper for the HP Dashboard attendance list.
 * When [statusFilter] is null (default "Sudah Absen" view), only students who have an
 * attendance record for the selected date are displayed, regardless of status
 * (HADIR, TERLAMBAT, SAKIT, IZIN, or explicitly recorded ALFA).
 */
object DashboardFilterHelper {
    fun filterDashboardStudents(
        activeStudents: List<Student>,
        recordsByStudent: Map<String, AttendanceRecord>,
        statusFilter: AttendanceStatus?,
        holidayTitle: String?
    ): List<Student> {
        val base = when (statusFilter) {
            null -> activeStudents.filter { recordsByStudent[it.id] != null }
            AttendanceStatus.SAKIT -> activeStudents.filter { stu ->
                val st = recordsByStudent[stu.id]?.statusEnum()
                st == AttendanceStatus.SAKIT || st == AttendanceStatus.IZIN
            }
            AttendanceStatus.ALFA -> if (holidayTitle != null) {
                emptyList()
            } else {
                activeStudents.filter { stu ->
                    val st = recordsByStudent[stu.id]?.statusEnum()
                    st == null || st == AttendanceStatus.ALFA
                }
            }
            else -> activeStudents.filter { stu ->
                recordsByStudent[stu.id]?.statusEnum() == statusFilter
            }
        }
        return base.sortedWith(
            compareByDescending<Student> { recordsByStudent[it.id]?.checkInTime.orEmpty() }
                .thenBy { it.fullName.lowercase() }
        )
    }
}
