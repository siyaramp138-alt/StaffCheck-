package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateHelper
import com.example.notifications.AttendanceReminderPrefs
import com.example.notifications.AttendanceReminderScheduler
import com.example.notifications.ReminderSettings
import com.example.notifications.ReminderType
import com.example.ui.theme.LocalAttendanceColors

private enum class TimePickerTarget {
    CLOCK_IN,
    CLOCK_OUT
}

private enum class PendingNotificationAction {
    ENABLE_MASTER_SWITCH,
    SAVE_SHEET_SETTINGS,
    SEND_TEST_NOTIFICATION
}

@Composable
fun AttendanceReminderCard(
    employeeName: String?,
    shiftStart: String? = null,
    shiftEnd: String? = null,
    onFeedbackMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val semantic = LocalAttendanceColors.current

    var settings by remember { mutableStateOf(AttendanceReminderPrefs.loadSettings(context)) }
    var hasPermission by remember {
        mutableStateOf(AttendanceReminderScheduler.hasNotificationPermission(context))
    }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<PendingNotificationAction?>(null) }
    var pendingDraftToSave by remember { mutableStateOf<ReminderSettings?>(null) }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    fun applyAndSchedule(newSettings: ReminderSettings, message: String) {
        AttendanceReminderPrefs.saveSettings(context, newSettings)
        AttendanceReminderScheduler.scheduleAll(context, newSettings)
        settings = newSettings
        onFeedbackMessage(message)
    }

    fun sendTestNow(activeSettings: ReminderSettings) {
        val testType = if (activeSettings.clockInEnabled) ReminderType.CLOCK_IN else ReminderType.CLOCK_OUT
        val scheduledMinutes = if (testType == ReminderType.CLOCK_IN) {
            activeSettings.clockInMinutes
        } else {
            activeSettings.clockOutMinutes
        }
        val posted = AttendanceReminderScheduler.postReminderNotification(
            context = context,
            type = testType,
            employeeName = employeeName,
            scheduledMinutes = scheduledMinutes,
            isTest = true
        )
        if (posted) {
            onFeedbackMessage("Test reminder notification sent.")
        } else {
            onFeedbackMessage("Enable notifications in Android Settings to receive reminders.")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || AttendanceReminderScheduler.hasNotificationPermission(context)
        val action = pendingAction
        pendingAction = null

        if (hasPermission) {
            permissionDeniedOnce = false
            when (action) {
                PendingNotificationAction.ENABLE_MASTER_SWITCH -> {
                    val updated = settings.copy(
                        enabled = true,
                        clockInEnabled = if (!settings.clockInEnabled && !settings.clockOutEnabled) true else settings.clockInEnabled
                    )
                    applyAndSchedule(
                        updated,
                        "Daily reminders active (${formatCompactSchedule(updated)})."
                    )
                }
                PendingNotificationAction.SAVE_SHEET_SETTINGS -> {
                    val draft = pendingDraftToSave
                    pendingDraftToSave = null
                    if (draft != null) {
                        applyAndSchedule(
                            draft,
                            if (draft.enabled) {
                                "Daily reminders saved (${formatCompactSchedule(draft)})."
                            } else {
                                "Daily reminders paused."
                            }
                        )
                        showSettingsSheet = false
                    }
                }
                PendingNotificationAction.SEND_TEST_NOTIFICATION -> {
                    sendTestNow(pendingDraftToSave ?: settings)
                }
                null -> Unit
            }
        } else {
            permissionDeniedOnce = true
            pendingDraftToSave = null
            onFeedbackMessage("Notification permission is required for daily attendance reminders.")
        }
    }

    fun requestNotificationPermissionOrRun(
        action: PendingNotificationAction,
        onGranted: () -> Unit
    ) {
        val currentGranted = AttendanceReminderScheduler.hasNotificationPermission(context)
        hasPermission = currentGranted
        if (currentGranted || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onGranted()
        } else {
            pendingAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val isActive = settings.enabled && (settings.clockInEnabled || settings.clockOutEnabled) && hasPermission

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("attendance_reminder_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (isActive) semantic.present.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) semantic.presentContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = stringResource(R.string.cd_daily_reminders_icon),
                        tint = if (isActive) semantic.present else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.title_daily_reminders),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isActive -> formatCompactSchedule(settings)
                            settings.enabled && !hasPermission -> "Permission needed to send alerts"
                            else -> "Auto-remind if you forget to clock in or out"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isActive) semantic.present else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Switch(
                    checked = isActive,
                    onCheckedChange = { turnOn ->
                        if (turnOn) {
                            requestNotificationPermissionOrRun(
                                action = PendingNotificationAction.ENABLE_MASTER_SWITCH
                            ) {
                                val updated = settings.copy(
                                    enabled = true,
                                    clockInEnabled = if (!settings.clockInEnabled && !settings.clockOutEnabled) true else settings.clockInEnabled
                                )
                                applyAndSchedule(
                                    updated,
                                    "Daily reminders active (${formatCompactSchedule(updated)})."
                                )
                            }
                        } else {
                            applyAndSchedule(
                                settings.copy(enabled = false),
                                "Daily attendance reminders turned off."
                            )
                        }
                    },
                    modifier = Modifier.testTag("reminders_master_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isActive) {
                            val daysText = if (settings.skipSundays) "Mon–Sat" else "Every day"
                            "Smart check ($daysText) • Skips if already punched"
                        } else {
                            "Set custom Clock-In & Clock-Out alert times"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                FilledTonalButton(
                    onClick = { showSettingsSheet = true },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("configure_reminders_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_configure_reminders),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
        AttendanceReminderSettingsSheet(
            initialSettings = settings,
            hasNotificationPermission = hasPermission,
            permissionDeniedOnce = permissionDeniedOnce,
            shiftStart = shiftStart,
            shiftEnd = shiftEnd,
            onDismiss = { showSettingsSheet = false },
            onRequestPermission = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pendingAction = null
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenSystemSettings = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                val fallbackIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    context.startActivity(fallbackIntent)
                }
            },
            onSendTest = { draft ->
                pendingDraftToSave = draft
                requestNotificationPermissionOrRun(
                    action = PendingNotificationAction.SEND_TEST_NOTIFICATION
                ) {
                    sendTestNow(draft)
                }
            },
            onSave = { draft ->
                if (draft.enabled && (draft.clockInEnabled || draft.clockOutEnabled)) {
                    pendingDraftToSave = draft
                    requestNotificationPermissionOrRun(
                        action = PendingNotificationAction.SAVE_SHEET_SETTINGS
                    ) {
                        applyAndSchedule(
                            draft,
                            "Daily reminders saved (${formatCompactSchedule(draft)})."
                        )
                        showSettingsSheet = false
                    }
                } else {
                    applyAndSchedule(
                        draft.copy(enabled = false),
                        "Daily attendance reminders turned off."
                    )
                    showSettingsSheet = false
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceReminderSettingsSheet(
    initialSettings: ReminderSettings,
    hasNotificationPermission: Boolean,
    permissionDeniedOnce: Boolean,
    shiftStart: String?,
    shiftEnd: String?,
    onDismiss: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onSendTest: (ReminderSettings) -> Unit,
    onSave: (ReminderSettings) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val semantic = LocalAttendanceColors.current

    var enabled by remember(initialSettings) { mutableStateOf(initialSettings.enabled) }
    var clockInEnabled by remember(initialSettings) { mutableStateOf(initialSettings.clockInEnabled) }
    var clockInMinutes by remember(initialSettings) { mutableStateOf(initialSettings.clockInMinutes) }
    var clockOutEnabled by remember(initialSettings) { mutableStateOf(initialSettings.clockOutEnabled) }
    var clockOutMinutes by remember(initialSettings) { mutableStateOf(initialSettings.clockOutMinutes) }
    var skipSundays by remember(initialSettings) { mutableStateOf(initialSettings.skipSundays) }
    var activeTimePicker by remember { mutableStateOf<TimePickerTarget?>(null) }

    val currentDraft = ReminderSettings(
        enabled = enabled,
        clockInEnabled = clockInEnabled,
        clockInMinutes = clockInMinutes,
        clockOutEnabled = clockOutEnabled,
        clockOutMinutes = clockOutMinutes,
        skipSundays = skipSundays
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.title_daily_reminders),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Notifies only if you haven't clocked in or out yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { checked ->
                        enabled = checked
                        if (checked && !clockInEnabled && !clockOutEnabled) {
                            clockInEnabled = true
                            clockOutEnabled = true
                        }
                    },
                    modifier = Modifier.testTag("sheet_reminders_enabled_switch")
                )
            }

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Notifications are blocked",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = "Allow Android notifications so daily clock-in and clock-out alerts can reach you.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        TextButton(
                            onClick = if (permissionDeniedOnce) onOpenSystemSettings else onRequestPermission,
                            modifier = Modifier.testTag("allow_notifications_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (permissionDeniedOnce) "Settings" else stringResource(R.string.action_allow_notifications),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Quick Match Shift Button when shift times are known
            if (!shiftStart.isNullOrBlank() || !shiftEnd.isNullOrBlank()) {
                val suggestedIn = AttendanceReminderPrefs.suggestedMinutesAfterShift(
                    shiftTime24h = shiftStart,
                    offsetMinutes = 15,
                    fallback = ReminderSettings.DEFAULT_CLOCK_IN_MINUTES
                )
                val suggestedOut = AttendanceReminderPrefs.suggestedMinutesAfterShift(
                    shiftTime24h = shiftEnd,
                    offsetMinutes = 15,
                    fallback = ReminderSettings.DEFAULT_CLOCK_OUT_MINUTES
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            enabled = true
                            clockInEnabled = true
                            clockOutEnabled = true
                            clockInMinutes = suggestedIn
                            clockOutMinutes = suggestedOut
                        }
                        .testTag("match_shift_reminders_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Match my shift (+15m): In ${DateHelper.formatMinutes12h(suggestedIn.toLong())} • Out ${DateHelper.formatMinutes12h(suggestedOut.toLong())}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Clock-In Reminder Row
            ReminderTimeConfigRow(
                title = stringResource(R.string.label_clock_in_reminder),
                subtitle = "Alerts if you haven't clocked in by this time",
                icon = Icons.AutoMirrored.Rounded.Login,
                accentColor = semantic.present,
                accentContainer = semantic.presentContainer,
                enabled = enabled && clockInEnabled,
                masterEnabled = enabled,
                minutesOfDay = clockInMinutes,
                switchTag = "clock_in_reminder_switch",
                timeTag = "clock_in_reminder_time_button",
                onToggle = { checked ->
                    clockInEnabled = checked
                    if (checked) enabled = true
                },
                onPickTime = { activeTimePicker = TimePickerTarget.CLOCK_IN }
            )

            // Clock-Out Reminder Row
            ReminderTimeConfigRow(
                title = stringResource(R.string.label_clock_out_reminder),
                subtitle = "Alerts if you clocked in and haven't clocked out yet",
                icon = Icons.AutoMirrored.Rounded.Logout,
                accentColor = MaterialTheme.colorScheme.error,
                accentContainer = MaterialTheme.colorScheme.errorContainer,
                enabled = enabled && clockOutEnabled,
                masterEnabled = enabled,
                minutesOfDay = clockOutMinutes,
                switchTag = "clock_out_reminder_switch",
                timeTag = "clock_out_reminder_time_button",
                onToggle = { checked ->
                    clockOutEnabled = checked
                    if (checked) enabled = true
                },
                onPickTime = { activeTimePicker = TimePickerTarget.CLOCK_OUT }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Skip Sundays toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_skip_sundays),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (skipSundays) "Active Monday through Saturday" else "Active all 7 days of the week",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = skipSundays,
                    onCheckedChange = { skipSundays = it },
                    modifier = Modifier.testTag("skip_sundays_switch")
                )
            }

            // Action Buttons
            OutlinedButton(
                onClick = { onSendTest(currentDraft) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("send_test_reminder_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_send_test_notification),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = { onSave(currentDraft) },
                    modifier = Modifier
                        .weight(2f)
                        .height(48.dp)
                        .testTag("save_reminders_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_save_reminders),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    val target = activeTimePicker
    if (target != null) {
        val currentMinutes = if (target == TimePickerTarget.CLOCK_IN) clockInMinutes else clockOutMinutes
        val pickerState = rememberTimePickerState(
            initialHour = (currentMinutes / 60).coerceIn(0, 23),
            initialMinute = (currentMinutes % 60).coerceIn(0, 59),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = {
                Text(
                    text = if (target == TimePickerTarget.CLOCK_IN) {
                        "Set Clock-In Reminder Time"
                    } else {
                        "Set Clock-Out Reminder Time"
                    }
                )
            },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updatedMinutes = pickerState.hour * 60 + pickerState.minute
                        if (target == TimePickerTarget.CLOCK_IN) {
                            clockInMinutes = updatedMinutes
                            clockInEnabled = true
                        } else {
                            clockOutMinutes = updatedMinutes
                            clockOutEnabled = true
                        }
                        enabled = true
                        activeTimePicker = null
                    },
                    modifier = Modifier.testTag("confirm_reminder_time_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ReminderTimeConfigRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    accentContainer: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    masterEnabled: Boolean,
    minutesOfDay: Int,
    switchTag: String,
    timeTag: String,
    onToggle: (Boolean) -> Unit,
    onPickTime: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (enabled) accentColor.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (enabled) accentContainer else MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag(switchTag)
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = masterEnabled || !enabled, onClick = onPickTime)
                    .testTag(timeTag)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = stringResource(R.string.cd_edit_reminder_time),
                            tint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = DateHelper.formatMinutes12h(minutesOfDay.toLong()),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Change Time",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun formatCompactSchedule(settings: ReminderSettings): String {
    val parts = buildList {
        if (settings.clockInEnabled) {
            add("In ${DateHelper.formatMinutes12h(settings.clockInMinutes.toLong())}")
        }
        if (settings.clockOutEnabled) {
            add("Out ${DateHelper.formatMinutes12h(settings.clockOutMinutes.toLong())}")
        }
    }
    return if (parts.isEmpty()) {
        "Active"
    } else {
        "Active • ${parts.joinToString(" • ")}"
    }
}
