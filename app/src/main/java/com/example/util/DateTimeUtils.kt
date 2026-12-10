package com.example.util

import com.example.data.model.AttendanceStatus
import com.example.data.model.Holiday
import com.example.data.model.SchoolSettings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {
    private val indonesiaLocale = Locale("id", "ID")
    private val keyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val shortTimeFormatter = SimpleDateFormat("HH:mm", Locale.US)
    private val longDateFormatter = SimpleDateFormat("EEEE, dd MMM yyyy", indonesiaLocale)
    private val monthYearFormatter = SimpleDateFormat("MMMM yyyy", indonesiaLocale)
    private val shortDayFormatter = SimpleDateFormat("dd MMM", indonesiaLocale)

    fun todayDateKey(): String = synchronized(keyFormatter) { keyFormatter.format(Date()) }

    fun currentTimeString(): String = synchronized(timeFormatter) { timeFormatter.format(Date()) }

    fun currentHourMinute(): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }

    fun formatDateLong(dateKey: String): String {
        val date = parseDateKey(dateKey) ?: return dateKey
        return synchronized(longDateFormatter) { longDateFormatter.format(date) }
    }

    fun formatShortDay(dateKey: String): String {
        val date = parseDateKey(dateKey) ?: return dateKey
        return synchronized(shortDayFormatter) { shortDayFormatter.format(date) }
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return synchronized(monthYearFormatter) { monthYearFormatter.format(cal.time) }
    }

    fun parseDateKey(dateKey: String): Date? = try {
        synchronized(keyFormatter) { keyFormatter.parse(dateKey) }
    } catch (_: Exception) {
        null
    }

    fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val date = parseDateKey(dateKey) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = date
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        return synchronized(keyFormatter) { keyFormatter.format(cal.time) }
    }

    fun millisToDateKey(millis: Long): String = synchronized(keyFormatter) {
        keyFormatter.format(Date(millis))
    }

    fun weekDateKeys(anchorDateKey: String): List<String> {
        val date = parseDateKey(anchorDateKey) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = date
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        return (0 until 7).map { offset ->
            val dayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            synchronized(keyFormatter) { keyFormatter.format(dayCal.time) }
        }
    }

    fun monthDateKeys(year: Int, monthZeroBased: Int): List<String> {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return (1..maxDay).map { day ->
            val dayCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, day) }
            synchronized(keyFormatter) { keyFormatter.format(dayCal.time) }
        }
    }

    fun currentYearAndMonth(): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
    }

    fun findHolidayForDate(
        dateKey: String,
        holidays: List<Holiday>,
        settings: SchoolSettings
    ): String? {
        val explicit = holidays.firstOrNull { it.dateKey == dateKey }
        if (explicit != null) return "${explicit.title} (${explicit.categoryEnum().label})"
        val date = parseDateKey(dateKey) ?: return null
        val cal = Calendar.getInstance().apply { time = date }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        if (settings.fridayHoliday && dow == Calendar.FRIDAY) return "Libur Mingguan (Jumat)"
        if (settings.saturdayHoliday && dow == Calendar.SATURDAY) return "Libur Akhir Pekan (Sabtu)"
        if (settings.sundayHoliday && dow == Calendar.SUNDAY) return "Libur Akhir Pekan (Minggu)"
        return null
    }

    /**
     * Evaluates whether check-in at [nowHour]:[nowMinute] is on-time or late.
     * Returns Pair(AttendanceStatus, lateMinutesFromStart).
     */
    fun computeLateStatus(
        nowHour: Int,
        nowMinute: Int,
        settings: SchoolSettings
    ): Pair<AttendanceStatus, Int> {
        val startTotal = settings.startHour * 60 + settings.startMinute
        val deadlineTotal = startTotal + settings.lateToleranceMinutes
        val nowTotal = nowHour * 60 + nowMinute
        return if (nowTotal > deadlineTotal) {
            AttendanceStatus.TERLAMBAT to (nowTotal - startTotal).coerceAtLeast(1)
        } else {
            AttendanceStatus.HADIR to 0
        }
    }

    /**
     * Evaluates whether after-break check-in at [nowHour]:[nowMinute] is on-time or late.
     */
    fun computeBreakLateStatus(
        nowHour: Int,
        nowMinute: Int,
        settings: SchoolSettings
    ): Pair<AttendanceStatus, Int> {
        val startTotal = settings.breakReturnHour * 60 + settings.breakReturnMinute
        val deadlineTotal = startTotal + settings.breakToleranceMinutes
        val nowTotal = nowHour * 60 + nowMinute
        return if (nowTotal > deadlineTotal) {
            AttendanceStatus.TERLAMBAT to (nowTotal - startTotal).coerceAtLeast(1)
        } else {
            AttendanceStatus.HADIR to 0
        }
    }

    fun formatScheduleTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour, minute)

    fun formatDeadlineTime(settings: SchoolSettings): String {
        val total = settings.startHour * 60 + settings.startMinute + settings.lateToleranceMinutes
        val h = (total / 60) % 24
        val m = total % 60
        return formatScheduleTime(h, m)
    }

    fun formatBreakDeadlineTime(settings: SchoolSettings): String {
        val total = settings.breakReturnHour * 60 + settings.breakReturnMinute + settings.breakToleranceMinutes
        val h = (total / 60) % 24
        val m = total % 60
        return formatScheduleTime(h, m)
    }

    fun isPastEntryDeadline(
        nowHour: Int,
        nowMinute: Int,
        settings: SchoolSettings
    ): Boolean {
        val deadlineTotal = settings.startHour * 60 + settings.startMinute + settings.lateToleranceMinutes
        val nowTotal = nowHour * 60 + nowMinute
        return nowTotal > deadlineTotal
    }

    fun dateKeyToUtcMillis(dateKey: String): Long? {
        val date = parseDateKey(dateKey) ?: return null
        val localCal = Calendar.getInstance().apply { time = date }
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
        }
        return utcCal.timeInMillis
    }

    fun utcMillisToDateKey(utcMillis: Long): String {
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val localCal = Calendar.getInstance().apply {
            clear()
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
        }
        return synchronized(keyFormatter) { keyFormatter.format(localCal.time) }
    }
}
