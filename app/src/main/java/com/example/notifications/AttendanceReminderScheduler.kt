package com.example.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.DateHelper
import java.util.Calendar

enum class ReminderType(
    val requestCode: Int,
    val notificationId: Int
) {
    CLOCK_IN(requestCode = 4101, notificationId = 5101),
    CLOCK_OUT(requestCode = 4102, notificationId = 5102);

    companion object {
        fun fromRaw(raw: String?): ReminderType? =
            entries.firstOrNull { it.name == raw }
    }
}

object AttendanceReminderScheduler {
    const val CHANNEL_ID = "staffcheck_daily_attendance_reminders"
    const val EXTRA_REMINDER_TYPE = "extra_reminder_type"
    private const val ACTION_TRIGGER_REMINDER = "com.example.action.TRIGGER_ATTENDANCE_REMINDER"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appCtx = context.applicationContext
            val manager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                appCtx.getString(R.string.notification_channel_reminders_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = appCtx.getString(R.string.notification_channel_reminders_desc)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun scheduleAll(context: Context, settings: ReminderSettings = AttendanceReminderPrefs.loadSettings(context)) {
        val appCtx = context.applicationContext
        ensureNotificationChannel(appCtx)

        if (!settings.enabled) {
            cancelAll(appCtx)
            return
        }

        if (settings.clockInEnabled) {
            scheduleSingle(
                context = appCtx,
                type = ReminderType.CLOCK_IN,
                minutesOfDay = settings.clockInMinutes,
                skipSundays = settings.skipSundays,
                forceNextDay = false
            )
        } else {
            cancelSingle(appCtx, ReminderType.CLOCK_IN)
        }

        if (settings.clockOutEnabled) {
            scheduleSingle(
                context = appCtx,
                type = ReminderType.CLOCK_OUT,
                minutesOfDay = settings.clockOutMinutes,
                skipSundays = settings.skipSundays,
                forceNextDay = false
            )
        } else {
            cancelSingle(appCtx, ReminderType.CLOCK_OUT)
        }
    }

    fun scheduleNextAfterFire(context: Context, type: ReminderType) {
        val appCtx = context.applicationContext
        val settings = AttendanceReminderPrefs.loadSettings(appCtx)
        if (!settings.enabled) {
            cancelSingle(appCtx, type)
            return
        }
        val (enabled, minutes) = when (type) {
            ReminderType.CLOCK_IN -> settings.clockInEnabled to settings.clockInMinutes
            ReminderType.CLOCK_OUT -> settings.clockOutEnabled to settings.clockOutMinutes
        }
        if (!enabled) {
            cancelSingle(appCtx, type)
            return
        }
        scheduleSingle(
            context = appCtx,
            type = type,
            minutesOfDay = minutes,
            skipSundays = settings.skipSundays,
            forceNextDay = true
        )
    }

    fun cancelAll(context: Context) {
        val appCtx = context.applicationContext
        cancelSingle(appCtx, ReminderType.CLOCK_IN)
        cancelSingle(appCtx, ReminderType.CLOCK_OUT)
    }

    private fun scheduleSingle(
        context: Context,
        type: ReminderType,
        minutesOfDay: Int,
        skipSundays: Boolean,
        forceNextDay: Boolean
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAtMillis = computeNextTriggerMillis(
            minutesOfDay = minutesOfDay,
            skipSundays = skipSundays,
            forceNextDay = forceNextDay
        )
        val pendingIntent = buildAlarmPendingIntent(context, type)
        alarmManager.cancel(pendingIntent)
        // Uses Play-policy-compliant setAndAllowWhileIdle (no restricted SCHEDULE_EXACT_ALARM needed)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent
        )
    }

    private fun cancelSingle(context: Context, type: ReminderType) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildAlarmPendingIntent(context, type)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildAlarmPendingIntent(context: Context, type: ReminderType): PendingIntent {
        val intent = Intent(context, AttendanceReminderReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
            putExtra(EXTRA_REMINDER_TYPE, type.name)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, type.requestCode, intent, flags)
    }

    fun computeNextTriggerMillis(
        minutesOfDay: Int,
        skipSundays: Boolean,
        forceNextDay: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val clamped = minutesOfDay.coerceIn(0, 1439)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, clamped / 60)
            set(Calendar.MINUTE, clamped % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (forceNextDay || cal.timeInMillis <= nowMillis + 30_000L) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }

        if (skipSundays && cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun postReminderNotification(
        context: Context,
        type: ReminderType,
        employeeName: String? = null,
        scheduledMinutes: Int? = null,
        isTest: Boolean = false
    ): Boolean {
        val appCtx = context.applicationContext
        ensureNotificationChannel(appCtx)

        if (!hasNotificationPermission(appCtx)) {
            return false
        }

        val firstName = employeeName
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.substringBefore(" ")
        val timeText = scheduledMinutes?.let { DateHelper.formatMinutes12h(it.toLong()) }

        val (title, body) = when (type) {
            ReminderType.CLOCK_IN -> {
                val baseTitle = if (isTest) {
                    "Test: Time to Clock In"
                } else {
                    "Reminder: Please Clock In"
                }
                val greeting = if (firstName != null) "Hi $firstName, " else ""
                val scheduleHint = if (timeText != null && !isTest) " (scheduled $timeText)" else ""
                val msg = "${greeting}you haven't clocked in today$scheduleHint. Open StaffCheck to log your attendance."
                baseTitle to msg
            }
            ReminderType.CLOCK_OUT -> {
                val baseTitle = if (isTest) {
                    "Test: Time to Clock Out"
                } else {
                    "Reminder: Don't Forget to Clock Out"
                }
                val greeting = if (firstName != null) "Hi $firstName, " else ""
                val scheduleHint = if (timeText != null && !isTest) " (scheduled $timeText)" else ""
                val msg = "${greeting}your shift is still active$scheduleHint. Open StaffCheck to record your Clock Out."
                baseTitle to msg
            }
        }

        val launchIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REMINDER_TYPE, type.name)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appCtx,
            type.notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_clock)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appCtx).notify(type.notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
