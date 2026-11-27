package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.example.data.EmployeeLink
import com.example.data.OfficeSettings
import com.example.data.UiState
import com.example.hardware.CapturedLocation
import com.example.hardware.LocationHelper
import com.example.hardware.PhotoCodec
import com.example.notifications.AttendanceReminderPrefs
import com.example.ui.AttendanceViewModel
import com.example.ui.DailySummary
import com.example.ui.components.AttendanceReminderCard
import com.example.ui.components.CameraPunchMode
import com.example.ui.components.LiveCameraAttendanceDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAttendanceColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

private enum class ClockAction {
    CLOCK_IN,
    CLOCK_OUT
}

private data class SessionClockCapture(
    val epochMillis: Long,
    val location: CapturedLocation
)

@Composable
fun DashboardScreen(
    viewModel: AttendanceViewModel,
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    onOpenRollCall: () -> Unit,
    onShowSnackbar: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalAttendanceColors.current

    val linksState by viewModel.myEmployeeLinksState.collectAsStateWithLifecycle()
    val activeLink by viewModel.activeEmployeeLink.collectAsStateWithLifecycle()
    val myRecords by viewModel.myDashboardRecords.collectAsStateWithLifecycle()
    val officeSettingsState by viewModel.officeSettingsState.collectAsStateWithLifecycle()
    val teamSummary by viewModel.dailySummary.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val links = (linksState as? UiState.Success)?.data.orEmpty()
    val ownOffice: OfficeSettings? = (officeSettingsState as? UiState.Success)?.data

    // Live ticking clock updated every second
    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val todayKey = remember(currentTimeMillis / 60_000L) { DateHelper.todayDateKey() }
    val todayRecord = remember(myRecords, todayKey) {
        myRecords.firstOrNull { it.dateKey == todayKey }
    }

    LaunchedEffect(activeLink, todayRecord, todayKey, currentUserId, userDisplayName) {
        AttendanceReminderPrefs.syncTodayPunchStatus(
            context = context,
            workspaceManagerId = activeLink?.managerId ?: todayRecord?.userId ?: currentUserId,
            employeeId = activeLink?.employeeId ?: todayRecord?.employeeId,
            employeeName = activeLink?.employeeName ?: userDisplayName,
            todayDateKey = todayKey,
            todayRecord = todayRecord
        )
    }

    // Immediate in-session capture telemetry (with exact seconds & GPS accuracy)
    var sessionClockIn by remember { mutableStateOf<SessionClockCapture?>(null) }
    var sessionClockOut by remember { mutableStateOf<SessionClockCapture?>(null) }
    var capturingAction by remember { mutableStateOf<ClockAction?>(null) }
    var pendingPermissionAction by remember { mutableStateOf<ClockAction?>(null) }
    var gpsErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraPunchMode by remember { mutableStateOf<CameraPunchMode?>(null) }

    val hasLocationPermission = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun executeClockAction(action: ClockAction) {
        if (capturingAction != null || isSaving) return
        gpsErrorMessage = null
        capturingAction = action
        scope.launch {
            val capturedAt = System.currentTimeMillis()
            val locResult = LocationHelper.fetchCurrentLocation(context)
            locResult.onSuccess { location ->
                when (action) {
                    ClockAction.CLOCK_IN -> {
                        viewModel.clockInWithGps(
                            userDisplayName = userDisplayName,
                            location = location,
                            capturedAtMillis = capturedAt,
                            existingTodayRecord = todayRecord,
                            onResult = { res ->
                                capturingAction = null
                                res.onSuccess {
                                    sessionClockIn = SessionClockCapture(capturedAt, location)
                                    AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                                }.onFailure { err ->
                                    gpsErrorMessage = err.localizedMessage ?: "Unable to complete Clock In."
                                }
                            }
                        )
                    }
                    ClockAction.CLOCK_OUT -> {
                        val rec = todayRecord
                        if (rec == null) {
                            capturingAction = null
                            gpsErrorMessage = "Please Clock In first before clocking out."
                        } else {
                            viewModel.clockOutWithGps(
                                todayRecord = rec,
                                location = location,
                                capturedAtMillis = capturedAt,
                                onResult = { res ->
                                    capturingAction = null
                                    res.onSuccess {
                                        sessionClockOut = SessionClockCapture(capturedAt, location)
                                        AttendanceReminderPrefs.markLocalClockOut(context, todayKey)
                                    }.onFailure { err ->
                                        gpsErrorMessage = err.localizedMessage ?: "Unable to complete Clock Out."
                                    }
                                }
                            )
                        }
                    }
                }
            }.onFailure { err ->
                capturingAction = null
                gpsErrorMessage = err.localizedMessage
                    ?: "Could not capture GPS location. Enable Location services and try again."
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val pending = pendingPermissionAction
        pendingPermissionAction = null
        if (granted && pending != null) {
            executeClockAction(pending)
        } else if (!granted) {
            gpsErrorMessage = "Location permission is required to capture your GPS coordinates for Clock In & Clock Out."
        }
    }

    fun triggerClockAction(action: ClockAction) {
        if (hasLocationPermission()) {
            executeClockAction(action)
        } else {
            pendingPermissionAction = action
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val isClockedIn = todayRecord?.checkInMinutes != null &&
        todayRecord.parsedStatus() != AttendanceStatus.ABSENT &&
        todayRecord.parsedStatus() != AttendanceStatus.LEAVE
    val isClockedOut = isClockedIn && todayRecord?.checkOutMinutes != null
    val canClockIn = !isClockedIn && capturingAction == null && !isSaving
    val canClockOut = isClockedIn && !isClockedOut && capturingAction == null && !isSaving

    val greeting = remember(currentTimeMillis / 3_600_000L) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val firstName = remember(userDisplayName, userEmail, activeLink) {
        activeLink?.employeeName?.trim()?.substringBefore(" ")
            ?: userDisplayName?.trim()?.takeIf { it.isNotBlank() }?.substringBefore(" ")
            ?: userEmail?.substringBefore("@")
            ?: "there"
    }

    val activeOfficeLabel = activeLink?.officeLabel
        ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.officeLabel
    val activeOfficeRadius = activeLink?.officeRadiusMeters
        ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.radiusMeters
    val activeWorkspaceName = activeLink?.workspaceName
        ?: ownOffice?.workspaceName?.takeIf { it.isNotBlank() }
        ?: "Personal Attendance"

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
            // Greeting & Workspace Header
            item(key = "dashboard_greeting") {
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
                            text = "$greeting, $firstName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = DateHelper.formatDisplayDate(todayKey),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Badge,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = activeWorkspaceName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Multiple Workspace Switcher (if employee belongs to >1 company)
            if (links.size > 1) {
                item(key = "workspace_switcher") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(links, key = { it.id }) { itemLink ->
                            FilterChip(
                                selected = itemLink.id == activeLink?.id,
                                onClick = { viewModel.selectEmployeeLink(itemLink.id) },
                                label = { Text(itemLink.workspaceName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }
                }
            }

            // Live Clock & Shift Hero Card
            val activeStandardMinutes = activeLink?.resolvedStandardDailyMinutes() ?: 480L
            item(key = "live_clock_hero") {
                LiveClockHeroCard(
                    currentTimeMillis = currentTimeMillis,
                    isClockedIn = isClockedIn,
                    isClockedOut = isClockedOut,
                    todayRecord = todayRecord,
                    standardDailyMinutes = activeStandardMinutes,
                    shiftWindow = activeLink?.let { "${it.shiftStart}–${it.shiftEnd}" } ?: "09:00–18:00",
                    officeLabel = activeOfficeLabel,
                    officeRadiusMeters = activeOfficeRadius
                )
            }

            // Primary Clock In / Clock Out Action Deck
            item(key = "clock_action_deck") {
                ClockInOutActionDeck(
                    canClockIn = canClockIn,
                    canClockOut = canClockOut,
                    isClockedIn = isClockedIn,
                    isClockedOut = isClockedOut,
                    capturingAction = capturingAction,
                    isSaving = isSaving,
                    todayRecord = todayRecord,
                    sessionClockIn = sessionClockIn,
                    sessionClockOut = sessionClockOut,
                    onClockInClick = { triggerClockAction(ClockAction.CLOCK_IN) },
                    onClockOutClick = { triggerClockAction(ClockAction.CLOCK_OUT) },
                    onCameraPunchClick = {
                        cameraPunchMode = if (isClockedIn && !isClockedOut) {
                            CameraPunchMode.CHECK_OUT
                        } else {
                            CameraPunchMode.CHECK_IN
                        }
                    }
                )
            }

            // Inline GPS Permission / Location Error Banner
            if (gpsErrorMessage != null) {
                item(key = "gps_error_card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = gpsErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    val retryTarget = if (isClockedIn && !isClockedOut) {
                                        ClockAction.CLOCK_OUT
                                    } else {
                                        ClockAction.CLOCK_IN
                                    }
                                    triggerClockAction(retryTarget)
                                }
                            ) {
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Captured Today's GPS & Timestamp Log Card
            if (todayRecord != null || sessionClockIn != null || sessionClockOut != null) {
                item(key = "today_gps_telemetry") {
                    TodayGpsTimestampCard(
                        todayRecord = todayRecord,
                        sessionClockIn = sessionClockIn,
                        sessionClockOut = sessionClockOut
                    )
                }
            }

            // Daily Clock-In & Clock-Out Reminder Card
            item(key = "dashboard_daily_reminders") {
                AttendanceReminderCard(
                    employeeName = activeLink?.employeeName ?: userDisplayName,
                    shiftStart = activeLink?.shiftStart ?: "09:00",
                    shiftEnd = activeLink?.shiftEnd ?: "18:00",
                    onFeedbackMessage = onShowSnackbar
                )
            }

            // Manager Team Overview Quick Jump (shown if user has active staff)
            if (teamSummary.totalActive > 0) {
                item(key = "team_snapshot") {
                    TeamOverviewQuickCard(
                        summary = teamSummary,
                        onOpenRollCall = onOpenRollCall
                    )
                }
            }

            // Recent Clock History
            item(key = "recent_history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Clock-In Activity",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (myRecords.isNotEmpty()) {
                        Text(
                            text = "${myRecords.size} logged",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (myRecords.isEmpty()) {
                item(key = "empty_clock_history") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GpsFixed,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Ready for your first punch",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap Clock In above to record your live GPS coordinates and exact timestamp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(myRecords.take(14), key = { it.id }) { rec ->
                    DashboardHistoryRowCard(
                        record = rec,
                        standardDailyMinutes = activeStandardMinutes
                    )
                }
            }
        }
    }

    // Optional Live Camera + GPS Selfie Dialog triggered from Dashboard
    val activeCameraMode = cameraPunchMode
    if (activeCameraMode != null) {
        val targetLink: EmployeeLink? = activeLink
        val empName = targetLink?.employeeName ?: userDisplayName?.takeIf { it.isNotBlank() } ?: "Team Member"
        val empCode = targetLink?.employeeCode ?: "SELF-01"
        val empShiftStart = targetLink?.shiftStart ?: "09:00"
        LiveCameraAttendanceDialog(
            employeeName = empName,
            employeeCode = empCode,
            shiftStart = empShiftStart,
            mode = activeCameraMode,
            officeLabel = targetLink?.officeLabel ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.officeLabel,
            officeLatitude = targetLink?.officeLatitude ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.latitude,
            officeLongitude = targetLink?.officeLongitude ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.longitude,
            officeRadiusMeters = targetLink?.officeRadiusMeters ?: ownOffice?.takeIf { it.hasValidCoordinates() }?.radiusMeters,
            requireWithinRadius = targetLink?.requireWithinRadius == true && targetLink.managerId != currentUserId,
            isSaving = isSaving,
            onDismiss = { cameraPunchMode = null },
            onConfirmPunch = { status, location, photoBase64, note ->
                val capturedAt = System.currentTimeMillis()
                if (activeCameraMode == CameraPunchMode.CHECK_IN) {
                    if (targetLink != null) {
                        viewModel.submitCameraLocationCheckIn(
                            workspaceManagerId = targetLink.managerId,
                            employee = targetLink.toEmployee(),
                            dateKey = todayKey,
                            status = status,
                            location = location,
                            officeLatitude = targetLink.officeLatitude,
                            officeLongitude = targetLink.officeLongitude,
                            officeRadiusMeters = targetLink.officeRadiusMeters,
                            photoBase64 = photoBase64,
                            note = note,
                            existingRecord = todayRecord,
                            markedByRole = if (targetLink.managerId == currentUserId) "MANAGER" else "EMPLOYEE",
                            onSuccess = {
                                if (location != null) {
                                    sessionClockIn = SessionClockCapture(capturedAt, location)
                                }
                                AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                                cameraPunchMode = null
                            }
                        )
                    } else if (location != null) {
                        viewModel.clockInWithGps(
                            userDisplayName = userDisplayName,
                            location = location,
                            capturedAtMillis = capturedAt,
                            existingTodayRecord = todayRecord,
                            onResult = { res ->
                                res.onSuccess {
                                    sessionClockIn = SessionClockCapture(capturedAt, location)
                                    AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                                    cameraPunchMode = null
                                }
                            }
                        )
                    } else {
                        cameraPunchMode = null
                    }
                } else {
                    val rec = todayRecord
                    if (rec != null) {
                        viewModel.submitCameraLocationCheckOut(
                            workspaceManagerId = rec.userId.ifBlank { targetLink?.managerId ?: currentUserId },
                            record = rec,
                            location = location,
                            officeLatitude = targetLink?.officeLatitude ?: ownOffice?.latitude,
                            officeLongitude = targetLink?.officeLongitude ?: ownOffice?.longitude,
                            photoBase64 = photoBase64,
                            onSuccess = {
                                if (location != null) {
                                    sessionClockOut = SessionClockCapture(capturedAt, location)
                                }
                                AttendanceReminderPrefs.markLocalClockOut(context, todayKey)
                                cameraPunchMode = null
                            }
                        )
                    } else {
                        cameraPunchMode = null
                    }
                }
            }
        )
    }
}

@Composable
private fun LiveClockHeroCard(
    currentTimeMillis: Long,
    isClockedIn: Boolean,
    isClockedOut: Boolean,
    todayRecord: AttendanceRecord?,
    standardDailyMinutes: Long,
    shiftWindow: String,
    officeLabel: String?,
    officeRadiusMeters: Long?
) {
    val semantic = LocalAttendanceColors.current
    val formattedNow = remember(currentTimeMillis / 1000L) {
        DateHelper.formatEpochMillis12hWithSeconds(currentTimeMillis)
    }
    val elapsedMinutes = remember(currentTimeMillis / 60_000L, todayRecord) {
        val startMin = todayRecord?.checkInMinutes
        if (isClockedIn && !isClockedOut && startMin != null) {
            (DateHelper.currentMinutesOfDay() - startMin).coerceAtLeast(0L)
        } else {
            todayRecord?.workedMinutes()
        }
    }
    val todayOtMinutes = remember(currentTimeMillis / 60_000L, todayRecord, standardDailyMinutes, isClockedIn, isClockedOut) {
        when {
            todayRecord == null -> 0L
            isClockedIn && !isClockedOut -> todayRecord.liveOvertimeMinutes(standardDailyMinutes, DateHelper.currentMinutesOfDay())
            else -> todayRecord.overtimeMinutes(standardDailyMinutes)
        }
    }

    val (statusLabel, dotColor) = when {
        isClockedOut -> "SHIFT COMPLETE" to Color(0xFF38BDF8)
        isClockedIn -> "ON DUTY" to Color(0xFF4ADE80)
        else -> "NOT CLOCKED IN" to Color(0xFFFBBF24)
    }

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
            .testTag("dashboard_clock_hero")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Text(
                    text = "Shift $shiftWindow",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = formattedNow,
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    modifier = Modifier.testTag("live_clock_display")
                )
                val subline = when {
                    isClockedOut && elapsedMinutes != null && elapsedMinutes > 0L ->
                        "Total shift worked: ${DateHelper.formatDuration(elapsedMinutes)}"
                    isClockedIn && elapsedMinutes != null ->
                        "Active session: ${DateHelper.formatDuration(elapsedMinutes).ifBlank { "Just started" }}"
                    else -> "GPS location & timestamp captured automatically on tap"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                    if (todayOtMinutes > 0L) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = semantic.heroAccent,
                            modifier = Modifier.testTag("dashboard_today_ot_pill")
                        ) {
                            Text(
                                text = "+${DateHelper.formatDuration(todayOtMinutes)} OT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F1600),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // GPS / Office Zone Readiness Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.11f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = semantic.heroAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (!officeLabel.isNullOrBlank()) {
                            "$officeLabel • ${officeRadiusMeters ?: 250}m geofence"
                        } else {
                            "High-Accuracy GPS ready for Clock In & Clock Out"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockInOutActionDeck(
    canClockIn: Boolean,
    canClockOut: Boolean,
    isClockedIn: Boolean,
    isClockedOut: Boolean,
    capturingAction: ClockAction?,
    isSaving: Boolean,
    todayRecord: AttendanceRecord?,
    sessionClockIn: SessionClockCapture?,
    sessionClockOut: SessionClockCapture?,
    onClockInClick: () -> Unit,
    onClockOutClick: () -> Unit,
    onCameraPunchClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val clockInSub = when {
        capturingAction == ClockAction.CLOCK_IN -> "Capturing GPS..."
        isClockedIn -> sessionClockIn?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
            ?: DateHelper.formatTimestamp12hWithSeconds(todayRecord?.createdAt)
            ?: DateHelper.formatMinutes12h(todayRecord?.checkInMinutes)
        else -> "GPS + Timestamp"
    }
    val clockOutSub = when {
        capturingAction == ClockAction.CLOCK_OUT -> "Capturing GPS..."
        isClockedOut -> sessionClockOut?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
            ?: DateHelper.formatMinutes12h(todayRecord?.checkOutMinutes)
        isClockedIn -> "End shift now"
        else -> "Clock in first"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // CLOCK IN BUTTON
                Button(
                    onClick = onClockInClick,
                    enabled = canClockIn,
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .testTag("clock_in_button"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.present,
                        contentColor = Color.White,
                        disabledContainerColor = if (isClockedIn) {
                            semantic.presentContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        disabledContentColor = if (isClockedIn) {
                            semantic.present
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (capturingAction == ClockAction.CLOCK_IN) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = if (isClockedIn) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Login,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.action_clock_in),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = clockInSub,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // CLOCK OUT BUTTON
                Button(
                    onClick = onClockOutClick,
                    enabled = canClockOut,
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .testTag("clock_out_button"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        disabledContainerColor = if (isClockedOut) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        disabledContentColor = if (isClockedOut) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (capturingAction == ClockAction.CLOCK_OUT) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = MaterialTheme.colorScheme.onError
                                )
                            } else {
                                Icon(
                                    imageVector = if (isClockedOut) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.action_clock_out),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = clockOutSub,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!isClockedOut) {
                OutlinedButton(
                    onClick = onCameraPunchClick,
                    enabled = capturingAction == null && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("dashboard_camera_punch_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isClockedIn) {
                            "Clock Out with Live Camera Selfie + GPS"
                        } else {
                            "Clock In with Live Camera Selfie + GPS"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayGpsTimestampCard(
    todayRecord: AttendanceRecord?,
    sessionClockIn: SessionClockCapture?,
    sessionClockOut: SessionClockCapture?
) {
    val semantic = LocalAttendanceColors.current
    val checkInTime = sessionClockIn?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
        ?: DateHelper.formatTimestamp12hWithSeconds(todayRecord?.createdAt)
        ?: DateHelper.formatMinutes12h(todayRecord?.checkInMinutes)
    val checkInLat = sessionClockIn?.location?.latitude ?: todayRecord?.checkInLatitude
    val checkInLng = sessionClockIn?.location?.longitude ?: todayRecord?.checkInLongitude
    val checkInAddr = sessionClockIn?.location?.address ?: todayRecord?.checkInAddress
    val checkInAcc = sessionClockIn?.location?.accuracyMeters

    val hasCheckOut = sessionClockOut != null || todayRecord?.checkOutMinutes != null
    val checkOutTime = sessionClockOut?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
        ?: (if (todayRecord?.checkOutMinutes != null) {
            DateHelper.formatTimestamp12hWithSeconds(todayRecord.updatedAt)
                ?: DateHelper.formatMinutes12h(todayRecord.checkOutMinutes)
        } else null)
    val checkOutLat = sessionClockOut?.location?.latitude ?: todayRecord?.checkOutLatitude
    val checkOutLng = sessionClockOut?.location?.longitude ?: todayRecord?.checkOutLongitude
    val checkOutAddr = sessionClockOut?.location?.address ?: todayRecord?.checkOutAddress
    val checkOutAcc = sessionClockOut?.location?.accuracyMeters

    val selfieBitmap = remember(todayRecord?.checkInPhotoBase64) {
        PhotoCodec.decodeBase64ToImageBitmap(todayRecord?.checkInPhotoBase64)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_gps_log_card"),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GpsFixed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Today's Captured GPS & Timestamp",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(status = todayRecord?.parsedStatus())
            }

            // Clock-In Entry
            TelemetryPunchRow(
                title = "CLOCK IN",
                accentColor = semantic.present,
                timestampText = checkInTime,
                address = checkInAddr,
                coordinates = DateHelper.formatCoordinates(checkInLat, checkInLng),
                accuracyMeters = checkInAcc,
                distanceMeters = todayRecord?.checkInDistanceMeters,
                withinRadius = todayRecord?.withinOfficeRadius,
                thumbnail = selfieBitmap
            )

            // Clock-Out Entry
            if (hasCheckOut && checkOutTime != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TelemetryPunchRow(
                    title = "CLOCK OUT",
                    accentColor = MaterialTheme.colorScheme.error,
                    timestampText = checkOutTime,
                    address = checkOutAddr,
                    coordinates = DateHelper.formatCoordinates(checkOutLat, checkOutLng),
                    accuracyMeters = checkOutAcc,
                    distanceMeters = todayRecord?.checkOutDistanceMeters,
                    withinRadius = null,
                    thumbnail = null
                )
            }

            val worked = DateHelper.formatDuration(todayRecord?.workedMinutes())
            if (worked.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessTime,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Total Shift Duration",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = worked,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPunchRow(
    title: String,
    accentColor: Color,
    timestampText: String,
    address: String?,
    coordinates: String?,
    accuracyMeters: Float?,
    distanceMeters: Long?,
    withinRadius: Boolean?,
    thumbnail: androidx.compose.ui.graphics.ImageBitmap?
) {
    val semantic = LocalAttendanceColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = stringResource(R.string.cd_selfie_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = stringResource(R.string.cd_location_pin),
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
                Text(
                    text = timestampText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (!address.isNullOrBlank()) {
                Text(
                    text = address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (coordinates != null) {
                val accText = accuracyMeters?.let { " • ±${it.toInt()}m" }.orEmpty()
                Text(
                    text = "GPS: $coordinates$accText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (distanceMeters != null) {
                val distLabel = LocationHelper.formatDistance(distanceMeters)
                val zoneText = when (withinRadius) {
                    true -> "In Office Zone ($distLabel)"
                    false -> "Outside Office Zone ($distLabel)"
                    null -> "$distLabel from office"
                }
                val zoneColor = when (withinRadius) {
                    true -> semantic.present
                    false -> semantic.absent
                    null -> MaterialTheme.colorScheme.primary
                }
                Text(
                    text = zoneText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = zoneColor
                )
            }
        }
    }
}

@Composable
private fun TeamOverviewQuickCard(
    summary: DailySummary,
    onOpenRollCall: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenRollCall)
            .testTag("dashboard_team_summary_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Team Roll Call — ${summary.attendancePercent}% Present",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${summary.attendedCount} of ${summary.totalActive} checked in • ${summary.unmarkedCount} pending",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Open Roll Call",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun DashboardHistoryRowCard(
    record: AttendanceRecord,
    standardDailyMinutes: Long = 480L
) {
    val semantic = LocalAttendanceColors.current
    val thumb = remember(record.checkInPhotoBase64) {
        PhotoCodec.decodeBase64ToImageBitmap(record.checkInPhotoBase64)
    }
    val otMinutes = record.overtimeMinutes(standardDailyMinutes)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb,
                    contentDescription = stringResource(R.string.cd_selfie_thumbnail),
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = DateHelper.formatDisplayDate(record.dateKey),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (otMinutes > 0L) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = semantic.presentContainer
                        ) {
                            Text(
                                text = "+${DateHelper.formatDuration(otMinutes)} OT",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.present,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val timeLine = buildString {
                    if (record.checkInMinutes != null) {
                        append("In ${DateHelper.formatMinutes12h(record.checkInMinutes)}")
                    }
                    if (record.checkOutMinutes != null) {
                        append(" • Out ${DateHelper.formatMinutes12h(record.checkOutMinutes)}")
                    }
                    val dur = DateHelper.formatDuration(record.workedMinutes())
                    if (dur.isNotBlank()) append(" ($dur)")
                }
                if (timeLine.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = timeLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!record.checkInAddress.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = if (record.withinOfficeRadius == false) semantic.late else semantic.present
                        )
                        Text(
                            text = record.checkInAddress,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                DateHelper.formatCoordinates(record.checkInLatitude, record.checkInLongitude)?.let { coords ->
                    Text(
                        text = "GPS: $coords",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
            StatusPill(status = record.parsedStatus())
        }
    }
}
