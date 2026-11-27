package com.example.notifications

import android.content.Context
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.DateHelper

data class ReminderSettings(
    val enabled: Boolean = false,
    val clockInEnabled: Boolean = true,
    val clockInMinutes: Int = DEFAULT_CLOCK_IN_MINUTES,
    val clockOutEnabled: Boolean = true,
    val clockOutMinutes: Int = DEFAULT_CLOCK_OUT_MINUTES,
    val skipSundays: Boolean = true
) {
    companion object {
        const val DEFAULT_CLOCK_IN_MINUTES = 9 * 60 + 15   // 09:15 AM
        const val DEFAULT_CLOCK_OUT_MINUTES = 18 * 60 + 15 // 06:15 PM
    }
}

data class TrackedAttendanceSession(
    val workspaceManagerId: String,
    val employeeId: String,
    val employeeName: String,
    val lastClockedInDateKey: String,
    val lastClockedOutDateKey: String,
    val lastLeaveOrAbsentDateKey: String
)

object AttendanceReminderPrefs {
    private const val PREFS_NAME = "staffcheck_attendance_reminders"

    private const val KEY_ENABLED = "reminders_enabled"
    private const val KEY_CLOCK_IN_ENABLED = "clock_in_enabled"
    private const val KEY_CLOCK_IN_MINUTES = "clock_in_minutes"
    private const val KEY_CLOCK_OUT_ENABLED = "clock_out_enabled"
    private const val KEY_CLOCK_OUT_MINUTES = "clock_out_minutes"
    private const val KEY_SKIP_SUNDAYS = "skip_sundays"

    private const val KEY_MANAGER_ID = "tracked_manager_id"
    private const val KEY_EMPLOYEE_ID = "tracked_employee_id"
    private const val KEY_EMPLOYEE_NAME = "tracked_employee_name"
    private const val KEY_LAST_CLOCKED_IN_DATE = "last_clocked_in_date"
    private const val KEY_LAST_CLOCKED_OUT_DATE = "last_clocked_out_date"
    private const val KEY_LAST_LEAVE_ABSENT_DATE = "last_leave_absent_date"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(context: Context): ReminderSettings {
        val p = prefs(context)
        return ReminderSettings(
            enabled = p.getBoolean(KEY_ENABLED, false),
            clockInEnabled = p.getBoolean(KEY_CLOCK_IN_ENABLED, true),
            clockInMinutes = p.getInt(KEY_CLOCK_IN_MINUTES, ReminderSettings.DEFAULT_CLOCK_IN_MINUTES)
                .coerceIn(0, 1439),
            clockOutEnabled = p.getBoolean(KEY_CLOCK_OUT_ENABLED, true),
            clockOutMinutes = p.getInt(KEY_CLOCK_OUT_MINUTES, ReminderSettings.DEFAULT_CLOCK_OUT_MINUTES)
                .coerceIn(0, 1439),
            skipSundays = p.getBoolean(KEY_SKIP_SUNDAYS, true)
        )
    }

    fun saveSettings(context: Context, settings: ReminderSettings) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putBoolean(KEY_CLOCK_IN_ENABLED, settings.clockInEnabled)
            .putInt(KEY_CLOCK_IN_MINUTES, settings.clockInMinutes.coerceIn(0, 1439))
            .putBoolean(KEY_CLOCK_OUT_ENABLED, settings.clockOutEnabled)
            .putInt(KEY_CLOCK_OUT_MINUTES, settings.clockOutMinutes.coerceIn(0, 1439))
            .putBoolean(KEY_SKIP_SUNDAYS, settings.skipSundays)
            .apply()
    }

    fun loadTrackedSession(context: Context): TrackedAttendanceSession {
        val p = prefs(context)
        return TrackedAttendanceSession(
            workspaceManagerId = p.getString(KEY_MANAGER_ID, "").orEmpty(),
            employeeId = p.getString(KEY_EMPLOYEE_ID, "").orEmpty(),
            employeeName = p.getString(KEY_EMPLOYEE_NAME, "").orEmpty(),
            lastClockedInDateKey = p.getString(KEY_LAST_CLOCKED_IN_DATE, "").orEmpty(),
            lastClockedOutDateKey = p.getString(KEY_LAST_CLOCKED_OUT_DATE, "").orEmpty(),
            lastLeaveOrAbsentDateKey = p.getString(KEY_LAST_LEAVE_ABSENT_DATE, "").orEmpty()
        )
    }

    fun syncTodayPunchStatus(
        context: Context,
        workspaceManagerId: String?,
        employeeId: String?,
        employeeName: String?,
        todayDateKey: String,
        todayRecord: AttendanceRecord?
    ) {
        val editor = prefs(context).edit()
        if (!workspaceManagerId.isNullOrBlank()) {
            editor.putString(KEY_MANAGER_ID, workspaceManagerId)
        }
        if (!employeeId.isNullOrBlank()) {
            editor.putString(KEY_EMPLOYEE_ID, employeeId)
        }
        if (!employeeName.isNullOrBlank()) {
            editor.putString(KEY_EMPLOYEE_NAME, employeeName)
        }

        if (todayRecord != null && todayRecord.dateKey == todayDateKey) {
            val status = todayRecord.parsedStatus()
            val isLeaveOrAbsent = status == AttendanceStatus.LEAVE || status == AttendanceStatus.ABSENT
            val hasClockIn = !isLeaveOrAbsent && todayRecord.checkInMinutes != null
            val hasClockOut = hasClockIn && todayRecord.checkOutMinutes != null

            if (isLeaveOrAbsent) {
                editor.putString(KEY_LAST_LEAVE_ABSENT_DATE, todayDateKey)
            } else {
                val prevLeave = prefs(context).getString(KEY_LAST_LEAVE_ABSENT_DATE, "")
                if (prevLeave == todayDateKey) editor.putString(KEY_LAST_LEAVE_ABSENT_DATE, "")
            }

            if (hasClockIn) {
                editor.putString(KEY_LAST_CLOCKED_IN_DATE, todayDateKey)
            } else {
                val prevIn = prefs(context).getString(KEY_LAST_CLOCKED_IN_DATE, "")
                if (prevIn == todayDateKey) editor.putString(KEY_LAST_CLOCKED_IN_DATE, "")
            }

            if (hasClockOut) {
                editor.putString(KEY_LAST_CLOCKED_OUT_DATE, todayDateKey)
            } else {
                val prevOut = prefs(context).getString(KEY_LAST_CLOCKED_OUT_DATE, "")
                if (prevOut == todayDateKey) editor.putString(KEY_LAST_CLOCKED_OUT_DATE, "")
            }
        }
        editor.apply()
    }

    fun markLocalClockIn(context: Context, dateKey: String = DateHelper.todayDateKey()) {
        prefs(context).edit()
            .putString(KEY_LAST_CLOCKED_IN_DATE, dateKey)
            .apply()
    }

    fun markLocalClockOut(context: Context, dateKey: String = DateHelper.todayDateKey()) {
        prefs(context).edit()
            .putString(KEY_LAST_CLOCKED_IN_DATE, dateKey)
            .putString(KEY_LAST_CLOCKED_OUT_DATE, dateKey)
            .apply()
    }

    fun markLocalLeaveOrAbsent(context: Context, dateKey: String = DateHelper.todayDateKey()) {
        prefs(context).edit()
            .putString(KEY_LAST_LEAVE_ABSENT_DATE, dateKey)
            .apply()
    }

    fun clearTrackedSession(context: Context) {
        prefs(context).edit()
            .remove(KEY_MANAGER_ID)
            .remove(KEY_EMPLOYEE_ID)
            .remove(KEY_EMPLOYEE_NAME)
            .remove(KEY_LAST_CLOCKED_IN_DATE)
            .remove(KEY_LAST_CLOCKED_OUT_DATE)
            .remove(KEY_LAST_LEAVE_ABSENT_DATE)
            .apply()
    }

    fun suggestedMinutesAfterShift(shiftTime24h: String?, offsetMinutes: Int = 15, fallback: Int): Int {
        val parsed = shiftTime24h?.let { DateHelper.parseTime24hToMinutes(it)?.toInt() } ?: return fallback
        return (parsed + offsetMinutes).coerceIn(0, 1439)
    }
}
