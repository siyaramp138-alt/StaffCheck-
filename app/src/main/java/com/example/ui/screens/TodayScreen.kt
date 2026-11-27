package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.foundation.Image
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.example.data.DayChipItem
import com.example.data.Employee
import com.example.data.OfficeSettings
import com.example.data.UiState
import com.example.hardware.LocationHelper
import com.example.hardware.PhotoCodec
import com.example.ui.AttendanceViewModel
import com.example.ui.DailyEmployeeRow
import com.example.ui.DailyFilter
import com.example.ui.DailySummary
import com.example.ui.components.CameraPunchMode
import com.example.ui.components.DepartmentAvatar
import com.example.ui.components.EmptyRosterCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.LiveCameraAttendanceDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColorsFor
import com.example.ui.theme.LocalAttendanceColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    viewModel: AttendanceViewModel,
    currentUserId: String,
    onNavigateToAddEmployee: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedDateKey by viewModel.selectedDateKey.collectAsStateWithLifecycle()
    val dailyFilter by viewModel.dailyFilter.collectAsStateWithLifecycle()
    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val dailyRecordsState by viewModel.dailyRecordsState.collectAsStateWithLifecycle()
    val officeSettingsState by viewModel.officeSettingsState.collectAsStateWithLifecycle()
    val summary by viewModel.dailySummary.collectAsStateWithLifecycle()
    val rows by viewModel.filteredDailyRows.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var editingRow by remember { mutableStateOf<DailyEmployeeRow?>(null) }
    var cameraTargetRow by remember { mutableStateOf<Pair<DailyEmployeeRow, CameraPunchMode>?>(null) }
    var showMarkAllDialog by remember { mutableStateOf(false) }

    val officeSettings: OfficeSettings? = (officeSettingsState as? UiState.Success)?.data
    val weekDays = remember(selectedDateKey) { DateHelper.recentWeekDaysAround(selectedDateKey) }
    val isToday = selectedDateKey == DateHelper.todayDateKey()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Date Header & Week Strip
            item(key = "date_navigator") {
                DateNavigatorHeader(
                    selectedDateKey = selectedDateKey,
                    isToday = isToday,
                    weekDays = weekDays,
                    onPreviousDate = { viewModel.shiftDate(-1) },
                    onNextDate = { viewModel.shiftDate(1) },
                    onSelectDate = { viewModel.selectDate(it) },
                    onJumpToToday = { viewModel.jumpToToday() }
                )
            }

            // Hero Summary Card
            item(key = "hero_summary") {
                DailySummaryHeroCard(
                    summary = summary,
                    onMarkAllPresentClick = { showMarkAllDialog = true },
                    isSaving = isSaving
                )
            }

            // Stream Errors if any
            val errorMsg = (employeesState as? UiState.Error)?.message
                ?: (dailyRecordsState as? UiState.Error)?.message
            if (errorMsg != null) {
                item(key = "error_banner") {
                    ErrorBannerCard(
                        message = errorMsg,
                        onRetry = { viewModel.retryStreams() }
                    )
                }
            }

            // Status Filter Chips
            item(key = "filter_chips") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(DailyFilter.entries) { filter ->
                        val selected = dailyFilter == filter
                        val count = when (filter) {
                            DailyFilter.ALL -> summary.totalActive
                            DailyFilter.UNMARKED -> summary.unmarkedCount
                            DailyFilter.PRESENT -> summary.presentCount
                            DailyFilter.LATE -> summary.lateCount
                            DailyFilter.HALF_DAY -> summary.halfDayCount
                            DailyFilter.ABSENT -> summary.absentCount
                            DailyFilter.LEAVE -> summary.leaveCount
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.setDailyFilter(filter) },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            // Loading / Empty / Attendance List
            if (employeesState is UiState.Loading || dailyRecordsState is UiState.Loading) {
                item(key = "loading") {
                    LoadingStateView()
                }
            } else if (summary.totalActive == 0) {
                item(key = "empty_roster") {
                    EmptyRosterCard(onAddEmployee = onNavigateToAddEmployee)
                }
            } else if (rows.isEmpty()) {
                item(key = "empty_filter") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No employees in \"${dailyFilter.label}\"",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(onClick = { viewModel.setDailyFilter(DailyFilter.ALL) }) {
                                Text("Show all active employees")
                            }
                        }
                    }
                }
            } else {
                items(
                    items = rows,
                    key = { it.employee.id }
                ) { row ->
                    DailyEmployeeAttendanceCard(
                        row = row,
                        isToday = isToday,
                        onQuickMark = { status ->
                            viewModel.quickMarkStatus(row.employee, status, row.record)
                        },
                        onQuickCheckOut = { rec -> viewModel.quickCheckOut(rec) },
                        onCameraPunch = { mode -> cameraTargetRow = row to mode },
                        onOpenDetails = { editingRow = row }
                    )
                }
            }
        }
    }

    if (showMarkAllDialog) {
        AlertDialog(
            onDismissRequest = { showMarkAllDialog = false },
            title = { Text("Mark All Unmarked Present?") },
            text = {
                Text(
                    "Mark ${summary.unmarkedCount} unmarked active employee(s) as Present for ${DateHelper.formatDisplayDate(selectedDateKey)} with check-in at ${DateHelper.formatMinutes12h(DateHelper.currentMinutesOfDay())}."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMarkAllDialog = false
                        viewModel.markAllUnmarkedPresent()
                    },
                    modifier = Modifier.testTag("confirm_mark_all_present")
                ) {
                    Text(stringResource(R.string.action_mark_all_present))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMarkAllDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    editingRow?.let { target ->
        AttendanceDetailSheet(
            row = target,
            dateKey = selectedDateKey,
            isSaving = isSaving,
            onDismiss = { editingRow = null },
            onSave = { status, checkIn, checkOut, note ->
                viewModel.saveDetailedAttendance(
                    employee = target.employee,
                    status = status,
                    checkInMinutes = checkIn,
                    checkOutMinutes = checkOut,
                    note = note,
                    existingRecord = target.record,
                    onSuccess = { editingRow = null }
                )
            },
            onClear = { rec ->
                viewModel.clearAttendanceRecord(rec) {
                    editingRow = null
                }
            }
        )
    }

    cameraTargetRow?.let { (targetRow, mode) ->
        LiveCameraAttendanceDialog(
            employeeName = targetRow.employee.fullName,
            employeeCode = targetRow.employee.employeeCode,
            shiftStart = targetRow.employee.shiftStart,
            mode = mode,
            officeLabel = officeSettings?.officeLabel,
            officeLatitude = officeSettings?.latitude,
            officeLongitude = officeSettings?.longitude,
            officeRadiusMeters = officeSettings?.radiusMeters,
            requireWithinRadius = false,
            isSaving = isSaving,
            onDismiss = { cameraTargetRow = null },
            onConfirmPunch = { status, location, photoBase64, note ->
                if (mode == CameraPunchMode.CHECK_IN) {
                    viewModel.submitCameraLocationCheckIn(
                        workspaceManagerId = currentUserId,
                        employee = targetRow.employee,
                        dateKey = selectedDateKey,
                        status = status,
                        location = location,
                        officeLatitude = officeSettings?.latitude,
                        officeLongitude = officeSettings?.longitude,
                        officeRadiusMeters = officeSettings?.radiusMeters,
                        photoBase64 = photoBase64,
                        note = note,
                        existingRecord = targetRow.record,
                        markedByRole = "MANAGER",
                        onSuccess = { cameraTargetRow = null }
                    )
                } else {
                    val rec = targetRow.record
                    if (rec != null) {
                        viewModel.submitCameraLocationCheckOut(
                            workspaceManagerId = currentUserId,
                            record = rec,
                            location = location,
                            officeLatitude = officeSettings?.latitude,
                            officeLongitude = officeSettings?.longitude,
                            photoBase64 = photoBase64,
                            onSuccess = { cameraTargetRow = null }
                        )
                    } else {
                        cameraTargetRow = null
                    }
                }
            }
        )
    }
}

@Composable
private fun DateNavigatorHeader(
    selectedDateKey: String,
    isToday: Boolean,
    weekDays: List<DayChipItem>,
    onPreviousDate: () -> Unit,
    onNextDate: () -> Unit,
    onSelectDate: (String) -> Unit,
    onJumpToToday: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onPreviousDate,
                    modifier = Modifier.testTag("prev_date_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.cd_previous_date)
                    )
                }
                Column {
                    Text(
                        text = DateHelper.formatDisplayDate(selectedDateKey),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (isToday) "TODAY'S REGISTER" else "ARCHIVE REGISTER",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onNextDate,
                    modifier = Modifier.testTag("next_date_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_date)
                    )
                }
            }
            if (!isToday) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onJumpToToday)
                        .testTag("jump_today_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Today,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Compact 7-day strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            weekDays.forEach { day ->
                val isSelected = day.dateKey == selectedDateKey
                val bg by animateColorAsState(
                    targetValue = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        day.isToday -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surface
                    },
                    label = "dayBg"
                )
                val fg = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    day.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectDate(day.dateKey) },
                    shape = RoundedCornerShape(14.dp),
                    color = bg,
                    border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = day.dayOfWeekShort,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.78f)
                        )
                        Text(
                            text = day.dayOfMonth,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = fg
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailySummaryHeroCard(
    summary: DailySummary,
    onMarkAllPresentClick: () -> Unit,
    isSaving: Boolean
) {
    val semantic = LocalAttendanceColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    colors = listOf(semantic.heroStart, semantic.heroEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "ATTENDANCE RATE",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${summary.attendancePercent}%",
                            style = MaterialTheme.typography.displayMedium,
                            color = Color.White
                        )
                        Text(
                            text = "${summary.attendedCount} of ${summary.totalActive} in",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }

                if (summary.unmarkedCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = semantic.heroAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !isSaving, onClick = onMarkAllPresentClick)
                            .testTag("mark_all_present_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = null,
                                tint = Color(0xFF1F1600),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Mark All",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F1600)
                            )
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = {
                    if (summary.totalActive == 0) 0f
                    else (summary.attendedCount.toFloat() / summary.totalActive.toFloat()).coerceIn(0f, 1f)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = semantic.heroAccent,
                trackColor = Color.White.copy(alpha = 0.18f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroStatChip("Present", summary.presentCount, Color(0xFF4ADE80), Modifier.weight(1f))
                HeroStatChip("Late/Half", summary.lateCount + summary.halfDayCount, Color(0xFFFBBF24), Modifier.weight(1f))
                HeroStatChip("Abs/Leave", summary.absentCount + summary.leaveCount, Color(0xFFFCA5A5), Modifier.weight(1f))
                HeroStatChip("Pending", summary.unmarkedCount, Color(0xFFCBD5E1), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    count: Int,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyEmployeeAttendanceCard(
    row: DailyEmployeeRow,
    isToday: Boolean,
    onQuickMark: (AttendanceStatus) -> Unit,
    onQuickCheckOut: (AttendanceRecord) -> Unit,
    onCameraPunch: (CameraPunchMode) -> Unit,
    onOpenDetails: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val employee = row.employee
    val record = row.record
    val currentStatus = record?.parsedStatus()
    val canQuickCheckOut = record != null &&
        (currentStatus == AttendanceStatus.PRESENT ||
            currentStatus == AttendanceStatus.LATE ||
            currentStatus == AttendanceStatus.HALF_DAY) &&
        record.checkInMinutes != null &&
        record.checkOutMinutes == null

    val stdDailyMinutes = employee.resolvedStandardDailyMinutes()
    val otMinutes = remember(record, stdDailyMinutes, isToday, canQuickCheckOut) {
        when {
            record == null -> 0L
            isToday && canQuickCheckOut -> record.liveOvertimeMinutes(stdDailyMinutes, DateHelper.currentMinutesOfDay())
            else -> record.overtimeMinutes(stdDailyMinutes)
        }
    }

    val checkInPhotoBitmap = remember(record?.checkInPhotoBase64) {
        PhotoCodec.decodeBase64ToImageBitmap(record?.checkInPhotoBase64)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_employee_card_${employee.id}")
            .clickable(onClick = onOpenDetails),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Avatar, Name/Role, Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (checkInPhotoBitmap != null) {
                    Image(
                        bitmap = checkInPhotoBitmap,
                        contentDescription = stringResource(R.string.cd_selfie_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                    )
                } else {
                    DepartmentAvatar(
                        initials = employee.initials(),
                        department = employee.department
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = employee.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (record?.markedByRole == "EMPLOYEE") {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "Self",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "${employee.employeeCode} • ${employee.role}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(status = currentStatus)
            }

            // Time Log + GPS Verification Strip
            if (record != null && (record.checkInMinutes != null || !record.note.isNullOrBlank() || !record.checkInAddress.isNullOrBlank())) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                val timeText = buildString {
                                    if (record.checkInMinutes != null) {
                                        append("In ")
                                        append(DateHelper.formatMinutes12h(record.checkInMinutes))
                                    }
                                    if (record.checkOutMinutes != null) {
                                        append(" • Out ")
                                        append(DateHelper.formatMinutes12h(record.checkOutMinutes))
                                    }
                                    val duration = DateHelper.formatDuration(record.workedMinutes())
                                    if (duration.isNotBlank()) {
                                        append(" ($duration)")
                                    }
                                }
                                Text(
                                    text = timeText.ifBlank { record.note.orEmpty() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (otMinutes > 0L && !canQuickCheckOut) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = semantic.presentContainer,
                                    modifier = Modifier.testTag("today_ot_badge_${employee.id}")
                                ) {
                                    Text(
                                        text = "+${DateHelper.formatDuration(otMinutes)} OT",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = semantic.present,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            if (canQuickCheckOut) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onCameraPunch(CameraPunchMode.CHECK_OUT) }
                                            .testTag("camera_checkout_button_${employee.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CameraAlt,
                                                contentDescription = stringResource(R.string.cd_capture_photo),
                                                modifier = Modifier.size(13.dp),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                            Text(
                                                text = "Out",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onQuickCheckOut(record) }
                                            .testTag("checkout_button_${employee.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            Text(
                                                text = stringResource(R.string.action_check_out),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (otMinutes > 0L && canQuickCheckOut) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = semantic.presentContainer,
                                modifier = Modifier.testTag("today_ot_badge_${employee.id}")
                            ) {
                                Text(
                                    text = "Live Overtime: +${DateHelper.formatDuration(otMinutes)} (Std ${DateHelper.formatHoursLabel(employee.resolvedStandardDailyHours())}/day)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semantic.present,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (!record.checkInAddress.isNullOrBlank() || record.checkInDistanceMeters != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = stringResource(R.string.cd_location_pin),
                                    modifier = Modifier.size(14.dp),
                                    tint = when (record.withinOfficeRadius) {
                                        true -> semantic.present
                                        false -> semantic.absent
                                        null -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Text(
                                    text = record.checkInAddress ?: "GPS Verified",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                record.checkInDistanceMeters?.let { dist ->
                                    val zoneLabel = when (record.withinOfficeRadius) {
                                        true -> "In Zone • ${LocationHelper.formatDistance(dist)}"
                                        false -> "Outside • ${LocationHelper.formatDistance(dist)}"
                                        null -> LocationHelper.formatDistance(dist)
                                    }
                                    val zoneColor = when (record.withinOfficeRadius) {
                                        true -> semantic.present
                                        false -> semantic.absent
                                        null -> MaterialTheme.colorScheme.primary
                                    }
                                    Text(
                                        text = zoneLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = zoneColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // One-Tap Status Segmented Row + Live Camera Punch Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AttendanceStatus.entries.forEach { status ->
                    val isSelected = currentStatus == status
                    val (fg, bg) = statusColorsFor(status)
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onQuickMark(status) }
                            .testTag("mark_${status.name.lowercase()}_${employee.id}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) fg else bg.copy(alpha = 0.55f),
                        border = if (isSelected) null else BorderStroke(1.dp, fg.copy(alpha = 0.25f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = status.shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else fg
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        val mode = if (canQuickCheckOut) CameraPunchMode.CHECK_OUT else CameraPunchMode.CHECK_IN
                        onCameraPunch(mode)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("camera_punch_${employee.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = stringResource(R.string.action_camera_punch),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onOpenDetails,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("edit_attendance_${employee.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = "Edit attendance details",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceDetailSheet(
    row: DailyEmployeeRow,
    dateKey: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, Long?, Long?, String?) -> Unit,
    onClear: (AttendanceRecord) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedStatus by remember(row) {
        mutableStateOf(row.record?.parsedStatus() ?: AttendanceStatus.PRESENT)
    }
    var checkInText by remember(row) {
        mutableStateOf(
            DateHelper.formatMinutes24h(
                row.record?.checkInMinutes ?: DateHelper.parseTime24hToMinutes(row.employee.shiftStart)
            )
        )
    }
    var checkOutText by remember(row) {
        mutableStateOf(DateHelper.formatMinutes24h(row.record?.checkOutMinutes))
    }
    var noteText by remember(row) {
        mutableStateOf(row.record?.note.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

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
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DepartmentAvatar(
                    initials = row.employee.initials(),
                    department = row.employee.department
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.employee.fullName,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${DateHelper.formatDisplayDate(dateKey)} • Shift ${row.employee.shiftStart}-${row.employee.shiftEnd}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Captured Live Photo & GPS Proof (if present)
            val rec = row.record
            val checkInPhoto = remember(rec?.checkInPhotoBase64) {
                PhotoCodec.decodeBase64ToImageBitmap(rec?.checkInPhotoBase64)
            }
            val checkOutPhoto = remember(rec?.checkOutPhotoBase64) {
                PhotoCodec.decodeBase64ToImageBitmap(rec?.checkOutPhotoBase64)
            }
            if (rec != null && (checkInPhoto != null || checkOutPhoto != null || !rec.checkInAddress.isNullOrBlank() || !rec.checkOutAddress.isNullOrBlank())) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (checkInPhoto != null) {
                            Image(
                                bitmap = checkInPhoto,
                                contentDescription = stringResource(R.string.cd_selfie_photo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        if (checkOutPhoto != null) {
                            Image(
                                bitmap = checkOutPhoto,
                                contentDescription = stringResource(R.string.cd_selfie_photo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (rec.markedByRole == "EMPLOYEE") "Employee Self-Punch Proof" else "Live Camera & GPS Proof",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!rec.checkInAddress.isNullOrBlank()) {
                                Text(
                                    text = "In: ${rec.checkInAddress}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!rec.checkOutAddress.isNullOrBlank()) {
                                Text(
                                    text = "Out: ${rec.checkOutAddress}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            rec.checkInDistanceMeters?.let { d ->
                                val zoneText = when (rec.withinOfficeRadius) {
                                    true -> "Inside office zone (${LocationHelper.formatDistance(d)})"
                                    false -> "Outside office zone (${LocationHelper.formatDistance(d)})"
                                    null -> "Distance: ${LocationHelper.formatDistance(d)}"
                                }
                                Text(
                                    text = zoneText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Attendance Status",
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AttendanceStatus.entries.forEach { status ->
                    val selected = selectedStatus == status
                    val (fg, bg) = statusColorsFor(status)
                    FilterChip(
                        selected = selected,
                        onClick = { selectedStatus = status },
                        label = { Text(status.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = fg,
                            selectedLabelColor = Color.White,
                            containerColor = bg.copy(alpha = 0.5f),
                            labelColor = fg
                        )
                    )
                }
            }

            if (selectedStatus == AttendanceStatus.PRESENT ||
                selectedStatus == AttendanceStatus.LATE ||
                selectedStatus == AttendanceStatus.HALF_DAY
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = checkInText,
                        onValueChange = { checkInText = it.take(5) },
                        label = { Text("Check-In (HH:mm)") },
                        placeholder = { Text("09:00") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_checkin_input")
                    )
                    OutlinedTextField(
                        value = checkOutText,
                        onValueChange = { checkOutText = it.take(5) },
                        label = { Text("Check-Out (HH:mm)") },
                        placeholder = { Text("18:00") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_checkout_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        checkInText = DateHelper.formatMinutes24h(DateHelper.currentMinutesOfDay())
                    }) {
                        Text("Set Check-In Now")
                    }
                    TextButton(onClick = {
                        checkOutText = DateHelper.formatMinutes24h(DateHelper.currentMinutesOfDay())
                    }) {
                        Text("Set Check-Out Now")
                    }
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(240) },
                label = { Text("Note / Remark (optional)") },
                placeholder = { Text("e.g. Client site visit, approved medical leave") },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_note_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (row.record != null) {
                    OutlinedButton(
                        onClick = { onClear(row.record) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("clear_attendance_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
                Button(
                    onClick = {
                        val needsTimes = selectedStatus == AttendanceStatus.PRESENT ||
                            selectedStatus == AttendanceStatus.LATE ||
                            selectedStatus == AttendanceStatus.HALF_DAY
                        val parsedIn = if (needsTimes && checkInText.isNotBlank()) {
                            DateHelper.parseTime24hToMinutes(checkInText).also {
                                if (it == null) {
                                    validationError = "Enter Check-In in 24h HH:mm format (e.g. 09:15)."
                                    return@Button
                                }
                            }
                        } else null
                        val parsedOut = if (needsTimes && checkOutText.isNotBlank()) {
                            DateHelper.parseTime24hToMinutes(checkOutText).also {
                                if (it == null) {
                                    validationError = "Enter Check-Out in 24h HH:mm format (e.g. 18:00)."
                                    return@Button
                                }
                            }
                        } else null
                        validationError = null
                        onSave(selectedStatus, parsedIn, parsedOut, noteText.ifBlank { null })
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_attendance_detail_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}
