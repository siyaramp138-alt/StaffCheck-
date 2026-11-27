package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

enum class AttendanceStatus(val label: String, val shortLabel: String) {
    PRESENT("Present", "P"),
    LATE("Late", "L"),
    HALF_DAY("Half-Day", "HD"),
    ABSENT("Absent", "A"),
    LEAVE("Leave", "LV");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class PayrollStatus(val label: String) {
    PENDING("Pending"),
    PAID("Paid");

    companion object {
        fun fromRaw(raw: String?): PayrollStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PaymentMode(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    BANK_TRANSFER("Bank Transfer"),
    CHEQUE("Cheque");

    companion object {
        fun fromRaw(raw: String?): PaymentMode? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class PayrollCycle(val label: String, val shortLabel: String) {
    WEEKLY("Weekly", "7 Days"),
    BIWEEKLY_15("15 Days", "15 Days"),
    MONTHLY("Monthly", "Monthly");

    companion object {
        fun fromRaw(raw: String?): PayrollCycle =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class SalaryBasis(
    val days: Int,
    val label: String,
    val shortSuffix: String,
    val inputLabel: String,
    val placeholderExample: String
) {
    WEEKLY_7(7, "7 Days", "/7d", "7-Day Salary (₹)", "e.g. 3500"),
    BIWEEKLY_15(15, "15 Days", "/15d", "15-Day Salary (₹)", "e.g. 7500"),
    MONTHLY_30(30, "30 Days", "/30d", "30-Day Salary (₹)", "e.g. 15000");

    fun toPerDayRate(amount: Double): Double =
        if (amount > 0.0) amount / days else 0.0

    fun toMonthlyEquivalent(amount: Double): Double =
        toPerDayRate(amount) * 30.0

    companion object {
        fun fromRaw(raw: String?): SalaryBasis =
            entries.firstOrNull { it.name == raw } ?: MONTHLY_30
    }
}

data class PayrollPeriod(
    val cycle: PayrollCycle,
    val periodKey: String,
    val monthKey: String,
    val startDateKey: String,
    val endDateKey: String,
    val periodDays: Int,
    val daysInReferenceMonth: Int,
    val displayTitle: String,
    val subtitle: String
)

val DefaultDepartments = listOf(
    "Operations",
    "Engineering",
    "Sales",
    "HR & Admin",
    "Finance",
    "Design",
    "Support"
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val role: String = "",
    val department: String = "Operations",
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val email: String? = null,
    val phone: String? = null,
    val monthlySalary: Double? = null,
    val salaryBasis: String? = null,
    val salaryAmount: Double? = null,
    val standardDailyHours: Double? = null,
    val overtimeRateMultiplier: Double? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun initials(): String {
        val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.US)
        }
    }

    fun resolvedSalaryBasis(): SalaryBasis = SalaryBasis.fromRaw(salaryBasis)

    fun resolvedSalaryAmount(): Double? =
        (salaryAmount ?: monthlySalary)?.takeIf { it > 0.0 }

    fun perDayRate(fallbackDaysInMonth: Int = 30): Double? {
        val amt = salaryAmount?.takeIf { it > 0.0 }
        if (amt != null && !salaryBasis.isNullOrBlank()) {
            return resolvedSalaryBasis().toPerDayRate(amt)
        }
        val monthly = monthlySalary?.takeIf { it > 0.0 } ?: return null
        return monthly / fallbackDaysInMonth.coerceAtLeast(28)
    }

    fun resolvedMonthlySalary(): Double? {
        val amt = salaryAmount?.takeIf { it > 0.0 }
        if (amt != null && !salaryBasis.isNullOrBlank()) {
            return resolvedSalaryBasis().toMonthlyEquivalent(amt)
        }
        return monthlySalary?.takeIf { it > 0.0 }
    }

    fun resolvedStandardDailyHours(): Double {
        val explicit = standardDailyHours?.takeIf { !it.isNaN() && !it.isInfinite() && it in 1.0..24.0 }
        if (explicit != null) return explicit
        val startMin = DateHelper.parseTime24hToMinutes(shiftStart)
        val endMin = DateHelper.parseTime24hToMinutes(shiftEnd)
        if (startMin != null && endMin != null && endMin > startMin) {
            return ((endMin - startMin) / 60.0).coerceIn(1.0, 24.0)
        }
        return DEFAULT_STANDARD_DAILY_HOURS
    }

    fun resolvedStandardDailyMinutes(): Long =
        (resolvedStandardDailyHours() * 60.0).roundToLong().coerceAtLeast(60L)

    fun resolvedOvertimeMultiplier(): Double =
        overtimeRateMultiplier?.takeIf { !it.isNaN() && !it.isInfinite() && it in 0.5..5.0 }
            ?: DEFAULT_OVERTIME_MULTIPLIER

    fun hourlyRate(fallbackDaysInMonth: Int = 30): Double? {
        val perDay = perDayRate(fallbackDaysInMonth) ?: return null
        val stdHours = resolvedStandardDailyHours()
        return if (stdHours > 0.0) perDay / stdHours else null
    }

    fun overtimeHourlyRate(fallbackDaysInMonth: Int = 30): Double? =
        hourlyRate(fallbackDaysInMonth)?.let { it * resolvedOvertimeMultiplier() }

    fun standardHoursBadge(): String =
        "${DateHelper.formatHoursLabel(resolvedStandardDailyHours())}/day • ${DateHelper.formatMultiplier(resolvedOvertimeMultiplier())} OT"

    fun salarySummaryBadge(): String? {
        val amt = resolvedSalaryAmount() ?: return null
        val basis = resolvedSalaryBasis()
        val perDay = perDayRate(30) ?: return null
        return "${DateHelper.formatInr(amt)}${basis.shortSuffix} • ${DateHelper.formatInr(perDay)}/day"
    }

    companion object {
        const val DEFAULT_STANDARD_DAILY_HOURS = 8.0
        const val DEFAULT_OVERTIME_MULTIPLIER = 1.5
    }
}

@Keep
@IgnoreExtraProperties
data class OfficeSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val workspaceName: String = "My Team",
    val officeLabel: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Long = 250L,
    val requireWithinRadius: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasValidCoordinates(): Boolean =
        officeLabel.isNotBlank() && (latitude != 0.0 || longitude != 0.0)
}

@Keep
@IgnoreExtraProperties
data class EmployeeLink(
    @DocumentId val id: String = "",
    val managerId: String = "",
    val employeeId: String = "",
    val employeeEmail: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val role: String = "",
    val department: String = "Operations",
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val standardDailyHours: Double? = null,
    val workspaceName: String = "My Team",
    val officeLabel: String? = null,
    val officeLatitude: Double? = null,
    val officeLongitude: Double? = null,
    val officeRadiusMeters: Long? = null,
    val requireWithinRadius: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasOfficeGeofence(): Boolean =
        officeLatitude != null && officeLongitude != null && (officeRadiusMeters ?: 0L) >= 50L

    fun resolvedStandardDailyHours(): Double {
        val explicit = standardDailyHours?.takeIf { !it.isNaN() && !it.isInfinite() && it in 1.0..24.0 }
        if (explicit != null) return explicit
        val startMin = DateHelper.parseTime24hToMinutes(shiftStart)
        val endMin = DateHelper.parseTime24hToMinutes(shiftEnd)
        if (startMin != null && endMin != null && endMin > startMin) {
            return ((endMin - startMin) / 60.0).coerceIn(1.0, 24.0)
        }
        return Employee.DEFAULT_STANDARD_DAILY_HOURS
    }

    fun resolvedStandardDailyMinutes(): Long =
        (resolvedStandardDailyHours() * 60.0).roundToLong().coerceAtLeast(60L)

    fun toEmployee(): Employee = Employee(
        id = employeeId,
        userId = managerId,
        employeeCode = employeeCode,
        fullName = employeeName,
        role = role,
        department = department,
        shiftStart = shiftStart,
        shiftEnd = shiftEnd,
        email = employeeEmail,
        standardDailyHours = standardDailyHours,
        active = active
    )
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeEmail: String? = null,
    val employeeName: String = "",
    val employeeDepartment: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val status: String = AttendanceStatus.PRESENT.name,
    val checkInMinutes: Long? = null,
    val checkOutMinutes: Long? = null,
    val checkInLatitude: Double? = null,
    val checkInLongitude: Double? = null,
    val checkInAddress: String? = null,
    val checkInDistanceMeters: Long? = null,
    val withinOfficeRadius: Boolean? = null,
    val checkInPhotoBase64: String? = null,
    val checkOutLatitude: Double? = null,
    val checkOutLongitude: Double? = null,
    val checkOutAddress: String? = null,
    val checkOutDistanceMeters: Long? = null,
    val checkOutPhotoBase64: String? = null,
    val markedByRole: String? = null,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): AttendanceStatus = AttendanceStatus.fromRaw(status)

    fun workedMinutes(): Long? {
        val start = checkInMinutes ?: return null
        val end = checkOutMinutes ?: return null
        val diff = end - start
        return if (diff > 0) diff else null
    }

    fun overtimeMinutes(standardDailyMinutes: Long): Long {
        val st = parsedStatus()
        if (st == AttendanceStatus.ABSENT || st == AttendanceStatus.LEAVE) return 0L
        val worked = workedMinutes() ?: return 0L
        return (worked - standardDailyMinutes.coerceAtLeast(60L)).coerceAtLeast(0L)
    }

    fun liveOvertimeMinutes(standardDailyMinutes: Long, currentMinutesOfDay: Long): Long {
        val st = parsedStatus()
        if (st == AttendanceStatus.ABSENT || st == AttendanceStatus.LEAVE) return 0L
        val worked = workedMinutes() ?: run {
            val start = checkInMinutes ?: return 0L
            (currentMinutesOfDay - start).coerceAtLeast(0L)
        }
        return (worked - standardDailyMinutes.coerceAtLeast(60L)).coerceAtLeast(0L)
    }

    fun hasCheckInPhoto(): Boolean = !checkInPhotoBase64.isNullOrBlank()
    fun hasCheckInLocation(): Boolean = checkInLatitude != null && checkInLongitude != null
}

@Keep
@IgnoreExtraProperties
data class PayrollRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val employeeDepartment: String = "",
    val monthKey: String = "",
    val periodType: String? = null,
    val periodKey: String? = null,
    val periodDays: Long? = null,
    val startDateKey: String? = null,
    val endDateKey: String? = null,
    val daysInMonth: Long = 30L,
    val monthlySalary: Double = 0.0,
    val paidDays: Double = 0.0,
    val unpaidDays: Double = 0.0,
    val attendanceEarned: Double = 0.0,
    val overtimeBonus: Double = 0.0,
    val advanceDeduction: Double = 0.0,
    val netPayable: Double = 0.0,
    val status: String = PayrollStatus.PENDING.name,
    val paymentMode: String? = null,
    val paidDateKey: String? = null,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): PayrollStatus = PayrollStatus.fromRaw(status)
    fun parsedPaymentMode(): PaymentMode? = PaymentMode.fromRaw(paymentMode)
    fun parsedCycle(): PayrollCycle = PayrollCycle.fromRaw(periodType)
    fun effectivePeriodKey(): String = periodKey?.takeIf { it.isNotBlank() } ?: monthKey
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DayChipItem(
    val dateKey: String,
    val dayOfWeekShort: String,
    val dayOfMonth: String,
    val isToday: Boolean
)

object DateHelper {
    private val dateKeyRegex = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")
    private val monthKeyRegex = Regex("^[0-9]{4}-[0-9]{2}$")
    private val emailRegex = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun normalizeEmail(raw: String?): String? =
        raw?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }

    fun isValidEmail(email: String): Boolean =
        email.length in 5..120 && emailRegex.matches(email)

    fun todayDateKey(): String = formatCalendarAsDateKey(Calendar.getInstance())

    fun todayMonthKey(): String = todayDateKey().substring(0, 7)

    fun monthKeyFromDateKey(dateKey: String): String =
        if (dateKey.length >= 7) dateKey.substring(0, 7) else todayMonthKey()

    fun isValidDateKey(value: String): Boolean = dateKeyRegex.matches(value)

    fun isValidMonthKey(value: String): Boolean = monthKeyRegex.matches(value)

    fun currentMinutesOfDay(): Long {
        val cal = Calendar.getInstance()
        return (cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)).toLong()
            .coerceIn(0L, 1439L)
    }

    fun shiftDateKey(dateKey: String, daysDelta: Int): String {
        val cal = parseDateKeyToCalendar(dateKey)
        cal.add(Calendar.DAY_OF_MONTH, daysDelta)
        return formatCalendarAsDateKey(cal)
    }

    fun shiftMonthKey(monthKey: String, monthsDelta: Int): String {
        val cal = parseDateKeyToCalendar("$monthKey-01")
        cal.add(Calendar.MONTH, monthsDelta)
        return formatCalendarAsDateKey(cal).substring(0, 7)
    }

    fun formatDisplayDate(dateKey: String): String {
        val cal = parseDateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatShortDate(dateKey: String): String {
        val cal = parseDateKeyToCalendar(dateKey)
        val fmt = SimpleDateFormat("dd MMM", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun formatDisplayMonth(monthKey: String): String {
        val cal = parseDateKeyToCalendar("$monthKey-01")
        val fmt = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        return fmt.format(cal.time)
    }

    fun recentWeekDaysAround(centerDateKey: String): List<DayChipItem> {
        val today = todayDateKey()
        val dowFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val domFmt = SimpleDateFormat("dd", Locale.getDefault())
        return (-4..2).map { offset ->
            val cal = parseDateKeyToCalendar(centerDateKey)
            cal.add(Calendar.DAY_OF_MONTH, offset)
            val key = formatCalendarAsDateKey(cal)
            DayChipItem(
                dateKey = key,
                dayOfWeekShort = dowFmt.format(cal.time).take(3),
                dayOfMonth = domFmt.format(cal.time),
                isToday = key == today
            )
        }
    }

    fun formatMinutes12h(minutes: Long?): String {
        if (minutes == null || minutes !in 0L..1439L) return "--:--"
        val h24 = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%02d:%02d %s", h12, m, amPm)
    }

    fun formatMinutes24h(minutes: Long?): String {
        if (minutes == null || minutes !in 0L..1439L) return ""
        val h = (minutes / 60).toInt()
        val m = (minutes % 60).toInt()
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun parseTime24hToMinutes(raw: String): Long? {
        val trimmed = raw.trim()
        val parts = trimmed.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return (h * 60 + m).toLong()
    }

    fun formatDuration(totalMinutes: Long?): String {
        if (totalMinutes == null || totalMinutes <= 0L) return ""
        val hrs = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h"
            else -> "${mins}m"
        }
    }

    fun formatHoursLabel(hours: Double): String {
        val rounded = (hours * 10.0).roundToLong() / 10.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()}h"
        } else {
            String.format(Locale.US, "%.1fh", rounded)
        }
    }

    fun formatMultiplier(multiplier: Double): String {
        val rounded = (multiplier * 100.0).roundToLong() / 100.0
        return when {
            rounded % 1.0 == 0.0 -> "${rounded.toInt()}x"
            (rounded * 10.0) % 1.0 == 0.0 -> String.format(Locale.US, "%.1fx", rounded)
            else -> String.format(Locale.US, "%.2fx", rounded)
        }
    }

    fun formatEpochMillis12hWithSeconds(epochMillis: Long): String {
        val fmt = SimpleDateFormat("hh:mm:ss a", Locale.US)
        return fmt.format(java.util.Date(epochMillis))
    }

    fun formatTimestamp12hWithSeconds(timestamp: Timestamp?): String? {
        val date = timestamp?.toDate() ?: return null
        val fmt = SimpleDateFormat("hh:mm:ss a", Locale.US)
        return fmt.format(date)
    }

    fun formatCoordinates(latitude: Double?, longitude: Double?): String? {
        if (latitude == null || longitude == null) return null
        return String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
    }

    fun daysInMonth(monthKey: String): Int {
        val cal = parseDateKeyToCalendar("$monthKey-01")
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH).coerceIn(28, 31)
    }

    fun formatInr(amount: Double): String {
        val rounded = amount.coerceAtLeast(0.0).roundToLong()
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN"))
        formatter.maximumFractionDigits = 0
        return "₹${formatter.format(rounded)}"
    }

    fun formatDays(days: Double): String {
        return if (days % 1.0 == 0.0) {
            days.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", days)
        }
    }

    fun currentPayrollPeriod(cycle: PayrollCycle): PayrollPeriod {
        val today = todayDateKey()
        return when (cycle) {
            PayrollCycle.WEEKLY -> weeklyPayrollPeriodContaining(today)
            PayrollCycle.BIWEEKLY_15 -> {
                val monthKey = monthKeyFromDateKey(today)
                val dayOfMonth = today.takeLast(2).toIntOrNull() ?: 1
                biweeklyPayrollPeriod(monthKey = monthKey, isFirstHalf = dayOfMonth <= 15)
            }
            PayrollCycle.MONTHLY -> monthlyPayrollPeriod(monthKeyFromDateKey(today))
        }
    }

    fun shiftPayrollPeriod(period: PayrollPeriod, delta: Int): PayrollPeriod {
        if (delta == 0) return period
        return when (period.cycle) {
            PayrollCycle.WEEKLY -> {
                val shiftedStart = shiftDateKey(period.startDateKey, delta * 7)
                weeklyPayrollPeriodFromMonday(shiftedStart)
            }
            PayrollCycle.BIWEEKLY_15 -> {
                var month = period.monthKey
                var isFirstHalf = period.periodKey.endsWith("_H1")
                val steps = kotlin.math.abs(delta)
                val forward = delta > 0
                repeat(steps) {
                    if (forward) {
                        if (isFirstHalf) {
                            isFirstHalf = false
                        } else {
                            month = shiftMonthKey(month, 1)
                            isFirstHalf = true
                        }
                    } else {
                        if (!isFirstHalf) {
                            isFirstHalf = true
                        } else {
                            month = shiftMonthKey(month, -1)
                            isFirstHalf = false
                        }
                    }
                }
                biweeklyPayrollPeriod(month, isFirstHalf)
            }
            PayrollCycle.MONTHLY -> monthlyPayrollPeriod(shiftMonthKey(period.monthKey, delta))
        }
    }

    fun weeklyPayrollPeriodContaining(dateKey: String): PayrollPeriod {
        val cal = parseDateKeyToCalendar(dateKey)
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val daysSinceMonday = (dow - Calendar.MONDAY + 7) % 7
        cal.add(Calendar.DAY_OF_MONTH, -daysSinceMonday)
        return weeklyPayrollPeriodFromMonday(formatCalendarAsDateKey(cal))
    }

    private fun weeklyPayrollPeriodFromMonday(mondayDateKey: String): PayrollPeriod {
        val endDateKey = shiftDateKey(mondayDateKey, 6)
        val monthKey = monthKeyFromDateKey(mondayDateKey)
        val refDays = daysInMonth(monthKey)
        val startYear = mondayDateKey.take(4)
        val endYear = endDateKey.take(4)
        val title = if (startYear == endYear) {
            "${formatShortDate(mondayDateKey)} – ${formatShortDate(endDateKey)} $endYear"
        } else {
            "${formatShortDate(mondayDateKey)} $startYear – ${formatShortDate(endDateKey)} $endYear"
        }
        return PayrollPeriod(
            cycle = PayrollCycle.WEEKLY,
            periodKey = "W_$mondayDateKey",
            monthKey = monthKey,
            startDateKey = mondayDateKey,
            endDateKey = endDateKey,
            periodDays = 7,
            daysInReferenceMonth = refDays,
            displayTitle = title,
            subtitle = "Weekly • 7 days"
        )
    }

    fun biweeklyPayrollPeriod(monthKey: String, isFirstHalf: Boolean): PayrollPeriod {
        val totalDaysInMonth = daysInMonth(monthKey)
        val cal = parseDateKeyToCalendar("$monthKey-01")
        val shortMonthYear = SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
        return if (isFirstHalf) {
            PayrollPeriod(
                cycle = PayrollCycle.BIWEEKLY_15,
                periodKey = "${monthKey}_H1",
                monthKey = monthKey,
                startDateKey = "$monthKey-01",
                endDateKey = "$monthKey-15",
                periodDays = 15,
                daysInReferenceMonth = totalDaysInMonth,
                displayTitle = "01 – 15 $shortMonthYear",
                subtitle = "15 Days (1st Half) • 15 days"
            )
        } else {
            val secondHalfDays = (totalDaysInMonth - 15).coerceAtLeast(13)
            PayrollPeriod(
                cycle = PayrollCycle.BIWEEKLY_15,
                periodKey = "${monthKey}_H2",
                monthKey = monthKey,
                startDateKey = "$monthKey-16",
                endDateKey = String.format(Locale.US, "%s-%02d", monthKey, totalDaysInMonth),
                periodDays = secondHalfDays,
                daysInReferenceMonth = totalDaysInMonth,
                displayTitle = "16 – $totalDaysInMonth $shortMonthYear",
                subtitle = "15 Days (2nd Half) • $secondHalfDays days"
            )
        }
    }

    fun monthlyPayrollPeriod(monthKey: String): PayrollPeriod {
        val totalDaysInMonth = daysInMonth(monthKey)
        return PayrollPeriod(
            cycle = PayrollCycle.MONTHLY,
            periodKey = monthKey,
            monthKey = monthKey,
            startDateKey = "$monthKey-01",
            endDateKey = String.format(Locale.US, "%s-%02d", monthKey, totalDaysInMonth),
            periodDays = totalDaysInMonth,
            daysInReferenceMonth = totalDaysInMonth,
            displayTitle = formatDisplayMonth(monthKey),
            subtitle = "Monthly • $totalDaysInMonth days"
        )
    }

    private fun parseDateKeyToCalendar(dateKey: String): Calendar {
        val cal = Calendar.getInstance()
        val parts = dateKey.split("-")
        if (parts.size == 3) {
            val y = parts[0].toIntOrNull()
            val m = parts[1].toIntOrNull()
            val d = parts[2].toIntOrNull()
            if (y != null && m != null && d != null) {
                cal.set(Calendar.YEAR, y)
                cal.set(Calendar.MONTH, (m - 1).coerceIn(0, 11))
                cal.set(Calendar.DAY_OF_MONTH, d.coerceIn(1, 31))
                cal.set(Calendar.HOUR_OF_DAY, 12)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
        }
        return cal
    }

    private fun formatCalendarAsDateKey(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }
}
