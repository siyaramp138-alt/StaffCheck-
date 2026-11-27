package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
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
import com.example.data.UiState
import com.example.hardware.CapturedLocation
import com.example.hardware.LocationHelper
import com.example.hardware.PhotoCodec
import com.example.notifications.AttendanceReminderPrefs
import com.example.ui.AttendanceViewModel
import com.example.ui.components.AttendanceReminderCard
import com.example.ui.components.CameraPunchMode
import com.example.ui.components.DeveloperCreditCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.LiveCameraAttendanceDialog
import com.example.ui.components.LoadingStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.TopBarAccountLogoutAction
import com.example.ui.theme.LocalAttendanceColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class EmployeeTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    PUNCH(R.string.nav_my_attendance, Icons.Filled.Fingerprint, Icons.Outlined.Fingerprint, "emp_nav_punch"),
    HISTORY(R.string.nav_my_history, Icons.Filled.History, Icons.Outlined.History, "emp_nav_history")
}

private enum class EmpClockAction {
    CLOCK_IN,
    CLOCK_OUT
}

private data class EmpSessionCapture(
    val epochMillis: Long,
    val location: CapturedLocation
)

/**
 * Strictly employee-scoped portal shell:
 * Shows ONLY personal Clock In / Clock Out (GPS + timestamp + live camera selfie),
 * Mark Leave, personal attendance history, and Sign Out — zero Admin/Manager UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeePortalShell(
    viewModel: AttendanceViewModel,
    userDisplayName: String?,
    userEmail: String?,
    onSignOutClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    var selectedTab by rememberSaveable { mutableStateOf(EmployeeTab.PUNCH) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (selectedTab != EmployeeTab.PUNCH) {
        BackHandler {
            selectedTab = EmployeeTab.PUNCH
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = semantic.presentContainer
                            ) {
                                Text(
                                    text = "EMPLOYEE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = semantic.present,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        TopBarAccountLogoutAction(
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            roleLabel = "EMPLOYEE PORTAL",
                            onLogoutConfirmed = onSignOutClick
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        EmployeeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        EmployeeTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        EmployeeTab.PUNCH -> EmployeePunchTab(
                            viewModel = viewModel,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onSignOutClick = onSignOutClick,
                            onShowSnackbar = { msg ->
                                snackbarHostState.showSnackbar(msg)
                            }
                        )
                        EmployeeTab.HISTORY -> EmployeeHistoryProfileTab(
                            viewModel = viewModel,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onSignOutClick = onSignOutClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeePunchTab(
    viewModel: AttendanceViewModel,
    userDisplayName: String?,
    userEmail: String?,
    onSignOutClick: () -> Unit,
    onShowSnackbar: suspend (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = LocalAttendanceColors.current

    val linksState by viewModel.myEmployeeLinksState.collectAsStateWithLifecycle()
    val activeLink by viewModel.activeEmployeeLink.collectAsStateWithLifecycle()
    val myRecordsState by viewModel.myEmployeeAttendanceState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var currentTimeMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTimeMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val todayKey = remember(currentTimeMillis / 60_000L) { DateHelper.todayDateKey() }
    val allMyRecords = (myRecordsState as? UiState.Success)?.data.orEmpty()
    val todayRecord = remember(allMyRecords, todayKey) {
        allMyRecords.firstOrNull { it.dateKey == todayKey }
    }

    LaunchedEffect(activeLink, todayRecord, todayKey, userDisplayName) {
        AttendanceReminderPrefs.syncTodayPunchStatus(
            context = context,
            workspaceManagerId = activeLink?.managerId ?: todayRecord?.userId,
            employeeId = activeLink?.employeeId ?: todayRecord?.employeeId,
            employeeName = activeLink?.employeeName ?: userDisplayName,
            todayDateKey = todayKey,
            todayRecord = todayRecord
        )
    }

    var sessionClockIn by remember { mutableStateOf<EmpSessionCapture?>(null) }
    var sessionClockOut by remember { mutableStateOf<EmpSessionCapture?>(null) }
    var capturingAction by remember { mutableStateOf<EmpClockAction?>(null) }
    var pendingPermissionAction by remember { mutableStateOf<EmpClockAction?>(null) }
    var gpsErrorMessage by remember { mutableStateOf<String?>(null) }
    var cameraPunchMode by remember { mutableStateOf<CameraPunchMode?>(null) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var leaveNote by remember { mutableStateOf("") }

    val hasLocationPermission = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun executeEmployeeClock(action: EmpClockAction) {
        if (capturingAction != null || isSaving) return
        gpsErrorMessage = null
        capturingAction = action
        scope.launch {
            val capturedAt = System.currentTimeMillis()
            val locResult = LocationHelper.fetchCurrentLocation(context)
            locResult.onSuccess { location ->
                when (action) {
                    EmpClockAction.CLOCK_IN -> {
                        viewModel.clockInWithGps(
                            userDisplayName = userDisplayName,
                            location = location,
                            capturedAtMillis = capturedAt,
                            existingTodayRecord = todayRecord,
                            allowAutoCreateSelfProfile = false,
                            onResult = { res ->
                                capturingAction = null
                                res.onSuccess {
                                    sessionClockIn = EmpSessionCapture(capturedAt, location)
                                    AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                                }.onFailure { err ->
                                    gpsErrorMessage = err.localizedMessage ?: "Clock In failed."
                                }
                            }
                        )
                    }
                    EmpClockAction.CLOCK_OUT -> {
                        val rec = todayRecord
                        if (rec == null) {
                            capturingAction = null
                            gpsErrorMessage = "Please Clock In first."
                        } else {
                            viewModel.clockOutWithGps(
                                todayRecord = rec,
                                location = location,
                                capturedAtMillis = capturedAt,
                                onResult = { res ->
                                    capturingAction = null
                                    res.onSuccess {
                                        sessionClockOut = EmpSessionCapture(capturedAt, location)
                                        AttendanceReminderPrefs.markLocalClockOut(context, todayKey)
                                    }.onFailure { err ->
                                        gpsErrorMessage = err.localizedMessage ?: "Clock Out failed."
                                    }
                                }
                            )
                        }
                    }
                }
            }.onFailure { err ->
                capturingAction = null
                gpsErrorMessage = err.localizedMessage
                    ?: "Could not detect GPS location. Enable Location services and retry."
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val pending = pendingPermissionAction
        pendingPermissionAction = null
        if (granted && pending != null) {
            executeEmployeeClock(pending)
        } else if (!granted) {
            gpsErrorMessage = "Location permission is required to mark GPS attendance."
        }
    }

    fun triggerClock(action: EmpClockAction) {
        if (hasLocationPermission()) {
            executeEmployeeClock(action)
        } else {
            pendingPermissionAction = action
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (linksState is UiState.Error) {
                item(key = "emp_links_err") {
                    ErrorBannerCard(
                        message = (linksState as UiState.Error).message,
                        onRetry = { viewModel.retryStreams() }
                    )
                }
            }

            if (linksState is UiState.Loading) {
                item(key = "emp_links_loading") {
                    LoadingStateView("Loading your employee profile...")
                }
            } else {
                val links = (linksState as? UiState.Success)?.data.orEmpty()
                val link = activeLink
                if (links.isEmpty() || link == null) {
                    item(key = "emp_not_linked") {
                        EmployeeAwaitingLinkCard(
                            userEmail = userEmail,
                            onRefresh = { viewModel.retryStreams() },
                            onCopyEmail = { email ->
                                scope.launch { onShowSnackbar("Copied $email") }
                            },
                            onSignOut = onSignOutClick
                        )
                    }
                } else {
                    // Company switcher if employee belongs to more than 1 employer
                    if (links.size > 1) {
                        item(key = "emp_company_switcher") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(links, key = { it.id }) { itemLink ->
                                    FilterChip(
                                        selected = itemLink.id == link.id,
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

                    val isClockedIn = todayRecord?.checkInMinutes != null &&
                        todayRecord.parsedStatus() != AttendanceStatus.ABSENT &&
                        todayRecord.parsedStatus() != AttendanceStatus.LEAVE
                    val isClockedOut = isClockedIn && todayRecord?.checkOutMinutes != null
                    val isOnLeave = todayRecord?.parsedStatus() == AttendanceStatus.LEAVE
                    val canClockIn = !isClockedIn && !isOnLeave && capturingAction == null && !isSaving
                    val canClockOut = isClockedIn && !isClockedOut && capturingAction == null && !isSaving

                    // Employee Hero Clock & Identity Card
                    item(key = "emp_hero_clock") {
                        EmployeeClockHeroCard(
                            link = link,
                            todayKey = todayKey,
                            currentTimeMillis = currentTimeMillis,
                            isClockedIn = isClockedIn,
                            isClockedOut = isClockedOut,
                            isOnLeave = isOnLeave,
                            todayRecord = todayRecord
                        )
                    }

                    // Primary Clock In & Clock Out Action Card
                    item(key = "emp_clock_actions") {
                        EmployeeClockActionCard(
                            canClockIn = canClockIn,
                            canClockOut = canClockOut,
                            isClockedIn = isClockedIn,
                            isClockedOut = isClockedOut,
                            isOnLeave = isOnLeave,
                            capturingAction = capturingAction,
                            isSaving = isSaving,
                            todayRecord = todayRecord,
                            sessionClockIn = sessionClockIn,
                            sessionClockOut = sessionClockOut,
                            onClockIn = { triggerClock(EmpClockAction.CLOCK_IN) },
                            onClockOut = { triggerClock(EmpClockAction.CLOCK_OUT) },
                            onCameraPunch = {
                                cameraPunchMode = if (isClockedIn && !isClockedOut) {
                                    CameraPunchMode.CHECK_OUT
                                } else {
                                    CameraPunchMode.CHECK_IN
                                }
                            },
                            onMarkLeave = {
                                leaveNote = ""
                                showLeaveDialog = true
                            }
                        )
                    }

                    // GPS Error Banner
                    if (gpsErrorMessage != null) {
                        item(key = "emp_gps_error") {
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
                                            val retryAction = if (isClockedIn && !isClockedOut) {
                                                EmpClockAction.CLOCK_OUT
                                            } else {
                                                EmpClockAction.CLOCK_IN
                                            }
                                            triggerClock(retryAction)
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

                    // Today's Captured GPS & Timestamp Proof
                    if (todayRecord != null || sessionClockIn != null || sessionClockOut != null) {
                        item(key = "emp_today_proof") {
                            EmployeeTodayProofCard(
                                todayRecord = todayRecord,
                                standardDailyMinutes = link.resolvedStandardDailyMinutes(),
                                sessionClockIn = sessionClockIn,
                                sessionClockOut = sessionClockOut
                            )
                        }
                    }

                    // Daily Clock-In / Clock-Out Push Reminder Settings
                    item(key = "emp_daily_reminders") {
                        AttendanceReminderCard(
                            employeeName = link.employeeName,
                            shiftStart = link.shiftStart,
                            shiftEnd = link.shiftEnd,
                            onFeedbackMessage = { msg ->
                                scope.launch { onShowSnackbar(msg) }
                            }
                        )
                    }

                    if (myRecordsState is UiState.Error) {
                        item(key = "emp_records_error") {
                            ErrorBannerCard(
                                message = (myRecordsState as UiState.Error).message,
                                onRetry = { viewModel.retryStreams() }
                            )
                        }
                    }
                }
            }
        }
    }

    // Live Camera + GPS Dialog for Employee Self Attendance
    val targetLink = activeLink
    val activeCameraMode = cameraPunchMode
    if (targetLink != null && activeCameraMode != null) {
        LiveCameraAttendanceDialog(
            employeeName = targetLink.employeeName,
            employeeCode = targetLink.employeeCode,
            shiftStart = targetLink.shiftStart,
            mode = activeCameraMode,
            officeLabel = targetLink.officeLabel,
            officeLatitude = targetLink.officeLatitude,
            officeLongitude = targetLink.officeLongitude,
            officeRadiusMeters = targetLink.officeRadiusMeters,
            requireWithinRadius = targetLink.requireWithinRadius,
            isSaving = isSaving,
            onDismiss = { cameraPunchMode = null },
            onConfirmPunch = { status, location, photoBase64, note ->
                val capturedAt = System.currentTimeMillis()
                if (activeCameraMode == CameraPunchMode.CHECK_IN) {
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
                        markedByRole = "EMPLOYEE",
                        onSuccess = {
                            if (location != null) {
                                sessionClockIn = EmpSessionCapture(capturedAt, location)
                            }
                            AttendanceReminderPrefs.markLocalClockIn(context, todayKey)
                            cameraPunchMode = null
                        }
                    )
                } else {
                    val rec = todayRecord
                    if (rec != null) {
                        viewModel.submitCameraLocationCheckOut(
                            workspaceManagerId = targetLink.managerId,
                            record = rec,
                            location = location,
                            officeLatitude = targetLink.officeLatitude,
                            officeLongitude = targetLink.officeLongitude,
                            photoBase64 = photoBase64,
                            onSuccess = {
                                if (location != null) {
                                    sessionClockOut = EmpSessionCapture(capturedAt, location)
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

    if (showLeaveDialog && targetLink != null) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text("Mark Today as Leave?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Submit a Leave entry for ${DateHelper.formatDisplayDate(todayKey)} to ${targetLink.workspaceName}.")
                    OutlinedTextField(
                        value = leaveNote,
                        onValueChange = { leaveNote = it.take(240) },
                        label = { Text("Reason (optional)") },
                        placeholder = { Text("e.g. Personal work, sick leave") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitEmployeeLeaveRequest(
                            link = targetLink,
                            note = leaveNote.trim().ifBlank { null },
                            onSuccess = {
                                AttendanceReminderPrefs.markLocalLeaveOrAbsent(context, todayKey)
                                showLeaveDialog = false
                            }
                        )
                    },
                    enabled = !isSaving
                ) {
                    Text("Submit Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EmployeeHistoryProfileTab(
    viewModel: AttendanceViewModel,
    userDisplayName: String?,
    userEmail: String?,
    onSignOutClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val activeLink by viewModel.activeEmployeeLink.collectAsStateWithLifecycle()
    val myRecordsState by viewModel.myEmployeeAttendanceState.collectAsStateWithLifecycle()
    val records = (myRecordsState as? UiState.Success)?.data.orEmpty()

    val presentCount = remember(records) { records.count { it.parsedStatus() == AttendanceStatus.PRESENT } }
    val lateHalfCount = remember(records) {
        records.count {
            val s = it.parsedStatus()
            s == AttendanceStatus.LATE || s == AttendanceStatus.HALF_DAY
        }
    }
    val leaveCount = remember(records) { records.count { it.parsedStatus() == AttendanceStatus.LEAVE } }
    val stdDailyMinutes = activeLink?.resolvedStandardDailyMinutes() ?: 480L
    val totalOtMinutes = remember(records, stdDailyMinutes) {
        records.sumOf { it.overtimeMinutes(stdDailyMinutes) }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Employee Account & Sign-Out Card
            item(key = "emp_profile_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(semantic.presentContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = semantic.present,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeLink?.employeeName ?: userDisplayName ?: "Employee",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = userEmail ?: activeLink?.employeeEmail.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (activeLink != null) {
                            val link = activeLink!!
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${link.workspaceName} • ${link.employeeCode}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${link.role} (${link.department}) • Shift ${link.shiftStart}–${link.shiftEnd}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("employee_sign_out_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.sign_out), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Personal Summary Strip
            if (records.isNotEmpty()) {
                item(key = "emp_stats_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EmpStatPill("Present", presentCount, semantic.present, semantic.presentContainer, Modifier.weight(1f))
                            EmpStatPill("Late/Half", lateHalfCount, semantic.late, semantic.lateContainer, Modifier.weight(1f))
                            EmpStatPill("Leave", leaveCount, semantic.leave, semantic.leaveContainer, Modifier.weight(1f))
                        }
                        if (totalOtMinutes > 0L) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = semantic.presentContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("emp_history_total_ot_strip")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Overtime Tracked (Std ${DateHelper.formatHoursLabel(activeLink?.resolvedStandardDailyHours() ?: 8.0)}/day)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.present
                                    )
                                    Text(
                                        text = "+${DateHelper.formatDuration(totalOtMinutes)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = semantic.present
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "emp_history_heading") {
                Text(
                    text = "My Attendance Records",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (myRecordsState is UiState.Loading) {
                item(key = "emp_hist_loading") {
                    LoadingStateView("Loading your attendance history...")
                }
            } else if (records.isEmpty()) {
                item(key = "emp_hist_empty") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = "No attendance logged yet. Your Clock In and Clock Out records will appear here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(records.take(30), key = { it.id }) { rec ->
                    EmployeeHistoryRow(
                        record = rec,
                        standardDailyMinutes = stdDailyMinutes
                    )
                }
            }

            item(key = "emp_developer_credit") {
                DeveloperCreditCard()
            }
        }
    }
}

@Composable
private fun EmployeeClockHeroCard(
    link: EmployeeLink,
    todayKey: String,
    currentTimeMillis: Long,
    isClockedIn: Boolean,
    isClockedOut: Boolean,
    isOnLeave: Boolean,
    todayRecord: AttendanceRecord?
) {
    val semantic = LocalAttendanceColors.current
    val formattedNow = remember(currentTimeMillis / 1000L) {
        DateHelper.formatEpochMillis12hWithSeconds(currentTimeMillis)
    }
    val (statusLabel, dotColor) = when {
        isOnLeave -> "ON LEAVE" to Color(0xFFC084FC)
        isClockedOut -> "SHIFT COMPLETE" to Color(0xFF38BDF8)
        isClockedIn -> "ON DUTY" to Color(0xFF4ADE80)
        else -> "NOT CLOCKED IN" to Color(0xFFFBBF24)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(Color(0xFF065F46), Color(0xFF0F766E))))
            .padding(20.dp)
            .testTag("employee_clock_hero")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White.copy(alpha = 0.16f)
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
                    text = "${link.employeeCode} • ${link.workspaceName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.heroAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = formattedNow,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White
            )

            val stdDailyMinutes = link.resolvedStandardDailyMinutes()
            val todayOtMinutes = remember(currentTimeMillis / 60_000L, todayRecord, stdDailyMinutes, isClockedIn, isClockedOut) {
                when {
                    todayRecord == null -> 0L
                    isClockedIn && !isClockedOut -> todayRecord.liveOvertimeMinutes(stdDailyMinutes, DateHelper.currentMinutesOfDay())
                    else -> todayRecord.overtimeMinutes(stdDailyMinutes)
                }
            }

            Text(
                text = "${link.employeeName} • ${DateHelper.formatDisplayDate(todayKey)}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${link.role} • Shift ${link.shiftStart}–${link.shiftEnd} (${DateHelper.formatHoursLabel(link.resolvedStandardDailyHours())}/d)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (todayOtMinutes > 0L) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = semantic.heroAccent,
                        modifier = Modifier.testTag("employee_today_ot_pill")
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

            if (link.hasOfficeGeofence()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            text = "${link.officeLabel ?: "Office"} • ${link.officeRadiusMeters}m zone" +
                                if (link.requireWithinRadius) " (Required)" else "",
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
}

@Composable
private fun EmployeeClockActionCard(
    canClockIn: Boolean,
    canClockOut: Boolean,
    isClockedIn: Boolean,
    isClockedOut: Boolean,
    isOnLeave: Boolean,
    capturingAction: EmpClockAction?,
    isSaving: Boolean,
    todayRecord: AttendanceRecord?,
    sessionClockIn: EmpSessionCapture?,
    sessionClockOut: EmpSessionCapture?,
    onClockIn: () -> Unit,
    onClockOut: () -> Unit,
    onCameraPunch: () -> Unit,
    onMarkLeave: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val clockInSub = when {
        capturingAction == EmpClockAction.CLOCK_IN -> "Capturing GPS..."
        isClockedIn -> sessionClockIn?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
            ?: DateHelper.formatTimestamp12hWithSeconds(todayRecord?.createdAt)
            ?: DateHelper.formatMinutes12h(todayRecord?.checkInMinutes)
        isOnLeave -> "On Leave"
        else -> "GPS + Timestamp"
    }
    val clockOutSub = when {
        capturingAction == EmpClockAction.CLOCK_OUT -> "Capturing GPS..."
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
                Button(
                    onClick = onClockIn,
                    enabled = canClockIn,
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .testTag("employee_clock_in_button"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.present,
                        contentColor = Color.White,
                        disabledContainerColor = if (isClockedIn) semantic.presentContainer else MaterialTheme.colorScheme.surfaceVariant,
                        disabledContentColor = if (isClockedIn) semantic.present else MaterialTheme.colorScheme.onSurfaceVariant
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
                            if (capturingAction == EmpClockAction.CLOCK_IN) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.2.dp,
                                    color = Color.White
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

                Button(
                    onClick = onClockOut,
                    enabled = canClockOut,
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .testTag("employee_clock_out_button"),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        disabledContainerColor = if (isClockedOut) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                        disabledContentColor = if (isClockedOut) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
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
                            if (capturingAction == EmpClockAction.CLOCK_OUT) {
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

            if (!isClockedOut && !isOnLeave) {
                OutlinedButton(
                    onClick = onCameraPunch,
                    enabled = capturingAction == null && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("employee_camera_punch_button"),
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
                            "Live Camera Selfie + GPS Clock Out"
                        } else {
                            "Live Camera Selfie + GPS Clock In"
                        }
                    )
                }
            }

            if (todayRecord == null) {
                TextButton(
                    onClick = onMarkLeave,
                    enabled = capturingAction == null && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("employee_leave_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventBusy,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Apply Leave for Today")
                }
            }
        }
    }
}

@Composable
private fun EmployeeTodayProofCard(
    todayRecord: AttendanceRecord?,
    standardDailyMinutes: Long,
    sessionClockIn: EmpSessionCapture?,
    sessionClockOut: EmpSessionCapture?
) {
    val semantic = LocalAttendanceColors.current
    val checkInTime = sessionClockIn?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
        ?: DateHelper.formatTimestamp12hWithSeconds(todayRecord?.createdAt)
        ?: DateHelper.formatMinutes12h(todayRecord?.checkInMinutes)
    val checkInCoords = DateHelper.formatCoordinates(
        sessionClockIn?.location?.latitude ?: todayRecord?.checkInLatitude,
        sessionClockIn?.location?.longitude ?: todayRecord?.checkInLongitude
    )
    val checkInAddr = sessionClockIn?.location?.address ?: todayRecord?.checkInAddress

    val hasOut = sessionClockOut != null || todayRecord?.checkOutMinutes != null
    val checkOutTime = sessionClockOut?.let { DateHelper.formatEpochMillis12hWithSeconds(it.epochMillis) }
        ?: (if (todayRecord?.checkOutMinutes != null) {
            DateHelper.formatTimestamp12hWithSeconds(todayRecord.updatedAt)
                ?: DateHelper.formatMinutes12h(todayRecord.checkOutMinutes)
        } else null)
    val checkOutCoords = DateHelper.formatCoordinates(
        sessionClockOut?.location?.latitude ?: todayRecord?.checkOutLatitude,
        sessionClockOut?.location?.longitude ?: todayRecord?.checkOutLongitude
    )
    val checkOutAddr = sessionClockOut?.location?.address ?: todayRecord?.checkOutAddress

    val selfieBitmap = remember(todayRecord?.checkInPhotoBase64) {
        PhotoCodec.decodeBase64ToImageBitmap(todayRecord?.checkInPhotoBase64)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GpsFixed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Today's Attendance Proof",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                StatusPill(status = todayRecord?.parsedStatus())
            }

            if (todayRecord?.parsedStatus() == AttendanceStatus.LEAVE) {
                Text(
                    text = todayRecord.note?.takeIf { it.isNotBlank() } ?: "Marked as Leave for today.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    if (selfieBitmap != null) {
                        Image(
                            bitmap = selfieBitmap,
                            contentDescription = stringResource(R.string.cd_selfie_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "CLOCK IN • $checkInTime",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                        if (!checkInAddr.isNullOrBlank()) {
                            Text(
                                text = checkInAddr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (checkInCoords != null) {
                            Text(
                                text = "GPS: $checkInCoords",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (hasOut && checkOutTime != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "CLOCK OUT • $checkOutTime",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        if (!checkOutAddr.isNullOrBlank()) {
                            Text(
                                text = checkOutAddr,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (checkOutCoords != null) {
                            Text(
                                text = "GPS: $checkOutCoords",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val worked = DateHelper.formatDuration(todayRecord?.workedMinutes())
                val otMinutes = todayRecord?.overtimeMinutes(standardDailyMinutes) ?: 0L
                if (worked.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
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
                                    text = "Total Worked",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = worked,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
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
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeeAwaitingLinkCard(
    userEmail: String?,
    onRefresh: () -> Unit,
    onCopyEmail: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val displayEmail = userEmail ?: "Your signed-in Gmail"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("employee_awaiting_link_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Badge,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "Waiting for Admin Approval",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = "This Employee Portal only shows attendance for Gmail accounts added by your Admin / Manager. Share your Gmail below with your Admin so they can add you to the Staff list.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = displayEmail,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!userEmail.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(userEmail))
                                onCopyEmail(userEmail)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy Gmail",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("employee_refresh_link_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Refresh")
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("employee_unlinked_sign_out_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.sign_out))
                }
            }
        }
    }
}

@Composable
private fun EmpStatPill(
    label: String,
    count: Int,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = bg
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun EmployeeHistoryRow(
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
            }
            StatusPill(status = record.parsedStatus())
        }
    }
}
