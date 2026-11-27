package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar

class AttendanceReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val type = ReminderType.fromRaw(
            intent?.getStringExtra(AttendanceReminderScheduler.EXTRA_REMINDER_TYPE)
        ) ?: return

        val appCtx = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handleReminderTrigger(appCtx, type)
            } finally {
                // Always schedule the next day's reminder before finishing
                AttendanceReminderScheduler.scheduleNextAfterFire(appCtx, type)
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleReminderTrigger(context: Context, type: ReminderType) {
        val settings = AttendanceReminderPrefs.loadSettings(context)
        if (!settings.enabled) return
        if (type == ReminderType.CLOCK_IN && !settings.clockInEnabled) return
        if (type == ReminderType.CLOCK_OUT && !settings.clockOutEnabled) return

        // Skip Sundays if user configured Mon–Sat reminders
        val todayCal = Calendar.getInstance()
        if (settings.skipSundays && todayCal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            return
        }

        // Only notify signed-in employees/users
        val currentUser = Firebase.auth.currentUser ?: return
        val session = AttendanceReminderPrefs.loadTrackedSession(context)
        val todayKey = DateHelper.todayDateKey()

        // Fast local check first
        when (type) {
            ReminderType.CLOCK_IN -> {
                if (session.lastClockedInDateKey == todayKey ||
                    session.lastLeaveOrAbsentDateKey == todayKey
                ) {
                    return
                }
            }
            ReminderType.CLOCK_OUT -> {
                if (session.lastClockedOutDateKey == todayKey ||
                    session.lastLeaveOrAbsentDateKey == todayKey
                ) {
                    return
                }
            }
        }

        // Live Firestore verification to catch punches logged from another device or by Admin
        val liveCheck = fetchLiveTodayPunchState(
            context = context,
            managerId = session.workspaceManagerId,
            employeeId = session.employeeId,
            todayKey = todayKey
        )

        val shouldNotify = when (type) {
            ReminderType.CLOCK_IN -> {
                when (liveCheck) {
                    LivePunchState.ALREADY_CLOCKED_IN,
                    LivePunchState.ALREADY_CLOCKED_OUT,
                    LivePunchState.ON_LEAVE_OR_ABSENT -> false
                    LivePunchState.NOT_CLOCKED_IN,
                    LivePunchState.UNAVAILABLE -> true
                }
            }
            ReminderType.CLOCK_OUT -> {
                when (liveCheck) {
                    // Only remind to clock out if currently clocked in and NOT yet clocked out
                    LivePunchState.ALREADY_CLOCKED_IN -> true
                    LivePunchState.ALREADY_CLOCKED_OUT,
                    LivePunchState.NOT_CLOCKED_IN,
                    LivePunchState.ON_LEAVE_OR_ABSENT -> false
                    // Offline fallback: notify only if local state shows clocked in today & not clocked out
                    LivePunchState.UNAVAILABLE ->
                        session.lastClockedInDateKey == todayKey &&
                            session.lastClockedOutDateKey != todayKey
                }
            }
        }

        if (shouldNotify) {
            val scheduledMinutes = when (type) {
                ReminderType.CLOCK_IN -> settings.clockInMinutes
                ReminderType.CLOCK_OUT -> settings.clockOutMinutes
            }
            val displayName = session.employeeName.ifBlank {
                currentUser.displayName.orEmpty()
            }
            AttendanceReminderScheduler.postReminderNotification(
                context = context,
                type = type,
                employeeName = displayName,
                scheduledMinutes = scheduledMinutes,
                isTest = false
            )
        }
    }

    private enum class LivePunchState {
        NOT_CLOCKED_IN,
        ALREADY_CLOCKED_IN,
        ALREADY_CLOCKED_OUT,
        ON_LEAVE_OR_ABSENT,
        UNAVAILABLE
    }

    private suspend fun fetchLiveTodayPunchState(
        context: Context,
        managerId: String,
        employeeId: String,
        todayKey: String
    ): LivePunchState {
        if (managerId.isBlank() || employeeId.isBlank()) {
            return LivePunchState.UNAVAILABLE
        }
        return withTimeoutOrNull(7_000L) {
            try {
                val db = FirebaseFirestore.getInstance(
                    context.getString(R.string.firestore_database_id)
                )
                val recordId = "${todayKey}_${employeeId}"
                val snap = db.collection("users")
                    .document(managerId)
                    .collection("attendance_records")
                    .document(recordId)
                    .get()
                    .await()

                if (!snap.exists()) {
                    LivePunchState.NOT_CLOCKED_IN
                } else {
                    val status = AttendanceStatus.fromRaw(snap.getString("status"))
                    val checkIn = snap.getLong("checkInMinutes")
                    val checkOut = snap.getLong("checkOutMinutes")
                    when {
                        status == AttendanceStatus.LEAVE || status == AttendanceStatus.ABSENT -> {
                            AttendanceReminderPrefs.markLocalLeaveOrAbsent(context, todayKey)
                            LivePunchState.ON_LEAVE_OR_ABSENT
                        }
                        checkIn != null && checkOut != null -> {
                            AttendanceReminderPrefs.markLocalClockOut(context, todayKey)
                            LivePunchState.ALREADY_CLOCKED_OUT
                        }
                        checkIn != null -> {
                            AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                            LivePunchState.ALREADY_CLOCKED_IN
                        }
                        else -> LivePunchState.NOT_CLOCKED_IN
                    }
                }
            } catch (_: Exception) {
                LivePunchState.UNAVAILABLE
            }
        } ?: LivePunchState.UNAVAILABLE
    }
}
