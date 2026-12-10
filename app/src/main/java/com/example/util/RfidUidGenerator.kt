package com.example.util

import com.example.data.model.Student
import kotlin.random.Random

/**
 * Helper for normalizing RFID UIDs and generating collision-free automatic UIDs
 * compatible with MIFARE/NTAG 4-byte hex format (e.g. 04A1B2C3).
 */
object RfidUidGenerator {

    fun normalizeUid(raw: String): String =
        raw.trim().uppercase().replace(":", "").replace("-", "").replace(" ", "")

    fun generateUniqueUid(
        existingUids: Collection<String>,
        preferredPrefix: String = "04",
        random: Random = Random.Default
    ): String {
        val used = existingUids.map { normalizeUid(it) }.filter { it.isNotEmpty() }.toHashSet()
        val cleanPrefix = normalizeUid(preferredPrefix).take(2).padEnd(2, '0')
        val hexChars = "0123456789ABCDEF"

        repeat(1000) {
            val sb = StringBuilder(8)
            sb.append(cleanPrefix)
            repeat(6) {
                sb.append(hexChars[random.nextInt(16)])
            }
            val candidate = sb.toString()
            if (candidate !in used) return candidate
        }

        // Fallback to 10-char UID if 8-char space is saturated
        while (true) {
            val sb = StringBuilder(10)
            sb.append(cleanPrefix)
            repeat(8) {
                sb.append(hexChars[random.nextInt(16)])
            }
            val candidate = sb.toString()
            if (candidate !in used) return candidate
        }
    }

    fun generateMissingUidsForStudents(
        students: List<Student>,
        classIdFilter: String? = null,
        random: Random = Random.Default
    ): List<Pair<Student, String>> {
        val usedUids = students
            .map { normalizeUid(it.rfidUid) }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        val targets = students.filter { stu ->
            stu.active &&
                stu.rfidUid.isBlank() &&
                (classIdFilter == null || stu.classId == classIdFilter)
        }

        val assignments = mutableListOf<Pair<Student, String>>()
        for (stu in targets) {
            val newUid = generateUniqueUid(usedUids, random = random)
            usedUids.add(newUid)
            assignments.add(stu to newUid)
        }
        return assignments
    }

    fun fillMissingUidsInImportRows(
        rows: List<ImportedStudentRow>,
        existingUids: Collection<String>,
        random: Random = Random.Default
    ): List<ImportedStudentRow> {
        val usedUids = existingUids
            .map { normalizeUid(it) }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        rows.forEach { row ->
            val norm = normalizeUid(row.rfidUid)
            if (norm.isNotEmpty()) usedUids.add(norm)
        }

        return rows.map { row ->
            val clean = normalizeUid(row.rfidUid)
            if (clean.isNotEmpty()) {
                row.copy(rfidUid = clean)
            } else {
                val generated = generateUniqueUid(usedUids, random = random)
                usedUids.add(generated)
                row.copy(rfidUid = generated)
            }
        }
    }
}
