package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DateHelper
import com.example.data.EffectiveSubscriptionPlans
import com.example.data.Employee
import com.example.data.OfficeSettings
import com.example.data.PayrollReportExporter
import com.example.data.SalaryBasis
import com.example.data.SubscriptionPlanTier
import com.example.data.UiState
import com.example.hardware.LocationHelper
import com.example.ui.AttendanceViewModel
import com.example.ui.DailyChartPoint
import com.example.ui.EmployeeMonthlyReport
import com.example.ui.MonthlyOverview
import com.example.ui.components.DepartmentAvatar
import com.example.ui.components.DeveloperCreditCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SalaryBasisInputSection
import com.example.ui.theme.LocalAttendanceColors
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ReportsScreen(
    viewModel: AttendanceViewModel,
    userDisplayName: String?,
    userEmail: String?,
    onSignOutClick: () -> Unit,
    onOpenSubscriptionPlans: (startInSetupTab: Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val monthlyRecordsState by viewModel.monthlyRecordsState.collectAsStateWithLifecycle()
    val officeSettingsState by viewModel.officeSettingsState.collectAsStateWithLifecycle()
    val subscriptionPlans by viewModel.effectiveSubscriptionPlans.collectAsStateWithLifecycle()
    val overview by viewModel.monthlyOverview.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val semantic = LocalAttendanceColors.current
    var salaryEditTarget by remember { mutableStateOf<Employee?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }

    val officeSettings = (officeSettingsState as? UiState.Success)?.data
    val workspaceName = officeSettings?.workspaceName?.takeIf { it.isNotBlank() }
        ?: userDisplayName?.takeIf { it.isNotBlank() }?.let { "$it's Team" }
        ?: "StaffCheck Workspace"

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
            // Month Navigator
            item(key = "month_nav") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Monthly Reports",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = DateHelper.formatDisplayMonth(selectedMonthKey),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.shiftMonth(-1) },
                            modifier = Modifier.testTag("prev_month_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.cd_previous_month)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.shiftMonth(1) },
                            modifier = Modifier.testTag("next_month_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.cd_next_month)
                            )
                        }
                    }
                }
            }

            if (monthlyRecordsState is UiState.Error) {
                item(key = "reports_error") {
                    ErrorBannerCard(
                        message = (monthlyRecordsState as UiState.Error).message,
                        onRetry = { viewModel.retryStreams() }
                    )
                }
            }

            if (monthlyRecordsState is UiState.Loading) {
                item(key = "reports_loading") {
                    LoadingStateView("Calculating monthly insights...")
                }
            } else {
                // Monthly Salary Hisab Hero Card
                item(key = "monthly_payroll_hisab") {
                    MonthlyPayrollSummaryCard(
                        monthKey = selectedMonthKey,
                        overview = overview,
                        onExportClick = { showExportSheet = true }
                    )
                }

                // KPI 2x2 Summary Grid
                item(key = "kpi_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiCard(
                                title = "AVG ATTENDANCE",
                                value = "${overview.averageAttendancePercent}%",
                                subtitle = "${overview.totalRecords} entries logged",
                                accentColor = semantic.present,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "ON-TIME PRESENT",
                                value = "${overview.presentCount}",
                                subtitle = "Full-day check-ins",
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            KpiCard(
                                title = "LATE & HALF-DAY",
                                value = "${overview.lateCount + overview.halfDayCount}",
                                subtitle = "${overview.lateCount} late • ${overview.halfDayCount} half",
                                accentColor = semantic.late,
                                modifier = Modifier.weight(1f)
                            )
                            KpiCard(
                                title = "ABSENT & LEAVE",
                                value = "${overview.absentCount + overview.leaveCount}",
                                subtitle = "${overview.absentCount} abs • ${overview.leaveCount} leave",
                                accentColor = semantic.absent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Daily Stacked Bar Chart
                item(key = "trend_chart") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent Logged Days",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ChartLegendDot("Present", semantic.present)
                                    ChartLegendDot("Late/Half", semantic.late)
                                    ChartLegendDot("Abs/Lv", semantic.absent)
                                }
                            }
                            if (overview.chartPoints.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(120.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Mark daily attendance to see trend bars for ${DateHelper.formatDisplayMonth(selectedMonthKey)}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                AttendanceBarChart(
                                    points = overview.chartPoints,
                                    presentColor = semantic.present,
                                    lateColor = semantic.late,
                                    absentColor = semantic.absent,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                            }
                        }
                    }
                }

                // Office Location & Geofence Setup Card
                item(key = "office_geofence_card") {
                    OfficeLocationSettingsCard(
                        existing = officeSettings,
                        defaultWorkspaceName = userDisplayName?.takeIf { it.isNotBlank() }?.let { "$it's Team" } ?: "My Team",
                        isSaving = isSaving,
                        onSave = { workspace, label, lat, lng, radius, requireInside ->
                            viewModel.saveOfficeSettings(
                                workspaceName = workspace,
                                officeLabel = label,
                                latitude = lat,
                                longitude = lng,
                                radiusMeters = radius,
                                requireWithinRadius = requireInside
                            )
                        }
                    )
                }

                // Subscription Plans & Payment Link Card
                item(key = "subscription_plans_card") {
                    SubscriptionPlansSummaryCard(
                        plans = subscriptionPlans,
                        onViewPlans = { onOpenSubscriptionPlans(false) },
                        onSetupPaymentLink = { onOpenSubscriptionPlans(true) }
                    )
                }

                // Employee Breakdown Heading
                item(key = "employee_breakdown_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Staff Monthly Hisab",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Attendance + salary calculation for ${DateHelper.formatDisplayMonth(selectedMonthKey)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (overview.employeeReports.isEmpty()) {
                    item(key = "no_employee_reports") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = "Add employees in the Staff tab to view monthly breakdowns and salary hisab.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(18.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = overview.employeeReports,
                        key = { it.employee.id }
                    ) { report ->
                        EmployeeReportCard(
                            report = report,
                            onEditSalary = { salaryEditTarget = report.employee }
                        )
                    }
                }
            }

            // Account & Workspace Card
            item(key = "account_card") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userDisplayName?.ifBlank { "Workspace Manager" } ?: "Workspace Manager",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = userEmail ?: "Google Account synced",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOutClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.sign_out))
                        }
                    }
                }
            }

            item(key = "developer_credit") {
                DeveloperCreditCard()
            }
        }
    }

    salaryEditTarget?.let { target ->
        QuickSalaryEditDialog(
            employee = target,
            isSaving = isSaving,
            onDismiss = { salaryEditTarget = null },
            onSave = { newBasis, newAmount ->
                viewModel.updateEmployeeSalary(
                    employee = target,
                    salaryBasis = newBasis,
                    salaryAmount = newAmount,
                    onSuccess = { salaryEditTarget = null }
                )
            }
        )
    }

    if (showExportSheet) {
        val monthlySummary = remember(selectedMonthKey, overview) {
            PayrollReportExporter.summaryFromMonthlyOverview(selectedMonthKey, overview)
        }
        PayrollExportSheet(
            summary = monthlySummary,
            workspaceName = workspaceName,
            onExportMessage = { msg -> viewModel.notifyMessage(msg) },
            onDismiss = { showExportSheet = false }
        )
    }
}

@Composable
private fun SubscriptionPlansSummaryCard(
    plans: EffectiveSubscriptionPlans,
    onViewPlans: () -> Unit,
    onSetupPaymentLink: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reports_subscription_plans_card"),
        shape = MaterialTheme.shapes.large,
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
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Subscription Plans & QR Pay",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "7-Day Demo • 1M (${DateHelper.formatInr(plans.monthlyPrice)}) • 3M (${DateHelper.formatInr(plans.quarterlyPrice)}) • 1Y (${DateHelper.formatInr(plans.yearlyPrice)})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = semantic.presentContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val statusLine = when {
                        plans.isDemoActive && !plans.expiresDateKey.isNullOrBlank() ->
                            "7-Day Free Demo Active till ${DateHelper.formatDisplayDate(plans.expiresDateKey)}"
                        plans.activePlanTier != SubscriptionPlanTier.FREE ->
                            "${plans.activePlanTier.displayName} (${plans.paymentStatus.label}) • UPI: ${plans.upiId}"
                        else ->
                            "Paytm QR & UPI Ready (${plans.upiId}) • 7-Day Free Demo Available"
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.present,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onViewPlans,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reports_view_plans_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Plans")
                }
                OutlinedButton(
                    onClick = onSetupPaymentLink,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reports_setup_payment_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Payment Link")
                }
            }
        }
    }
}

@Composable
private fun OfficeLocationSettingsCard(
    existing: OfficeSettings?,
    defaultWorkspaceName: String,
    isSaving: Boolean,
    onSave: (
        workspaceName: String,
        officeLabel: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Long,
        requireWithinRadius: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var workspaceName by remember { mutableStateOf(existing?.workspaceName ?: defaultWorkspaceName) }
    var officeLabel by remember { mutableStateOf(existing?.officeLabel.orEmpty()) }
    var latitudeText by remember {
        mutableStateOf(if (existing?.hasValidCoordinates() == true) String.format(Locale.US, "%.6f", existing.latitude) else "")
    }
    var longitudeText by remember {
        mutableStateOf(if (existing?.hasValidCoordinates() == true) String.format(Locale.US, "%.6f", existing.longitude) else "")
    }
    var radiusMeters by remember { mutableLongStateOf(existing?.radiusMeters ?: 250L) }
    var requireWithinRadius by remember { mutableStateOf(existing?.requireWithinRadius ?: false) }

    var isDetectingGps by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(existing?.updatedAt) {
        if (existing != null) {
            workspaceName = existing.workspaceName
            officeLabel = existing.officeLabel
            if (existing.hasValidCoordinates()) {
                latitudeText = String.format(Locale.US, "%.6f", existing.latitude)
                longitudeText = String.format(Locale.US, "%.6f", existing.longitude)
            }
            radiusMeters = existing.radiusMeters
            requireWithinRadius = existing.requireWithinRadius
        }
    }

    fun detectCurrentOfficeGps() {
        scope.launch {
            isDetectingGps = true
            statusMessage = null
            LocationHelper.fetchCurrentLocation(context)
                .onSuccess { loc ->
                    latitudeText = String.format(Locale.US, "%.6f", loc.latitude)
                    longitudeText = String.format(Locale.US, "%.6f", loc.longitude)
                    if (officeLabel.isBlank()) {
                        officeLabel = loc.address
                    }
                    statusMessage = "GPS locked: ${loc.address}"
                }
                .onFailure { err ->
                    statusMessage = err.localizedMessage ?: "Unable to read GPS location."
                }
            isDetectingGps = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            detectCurrentOfficeGps()
        } else {
            statusMessage = "Location permission denied. You can also type coordinates manually."
        }
    }

    val radiusOptions = listOf(100L, 250L, 500L, 1000L, 2000L)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = "Office Location & Geofence",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Used to verify location-wise employee check-ins",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = workspaceName,
                onValueChange = { workspaceName = it.take(60) },
                label = { Text("Company / Team Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("office_workspace_name_input")
            )

            OutlinedTextField(
                value = officeLabel,
                onValueChange = { officeLabel = it.take(160) },
                label = { Text("Office Address / Branch Label") },
                placeholder = { Text("e.g. Main Branch, Sector 18") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("office_label_input")
            )

            OutlinedButton(
                onClick = {
                    val hasPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                    if (hasPerm) {
                        detectCurrentOfficeGps()
                    } else {
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                },
                enabled = !isDetectingGps,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("detect_office_gps_button")
            ) {
                if (isDetectingGps) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Detecting GPS...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Use Current GPS as Office Location")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = latitudeText,
                    onValueChange = { latitudeText = it.take(16) },
                    label = { Text("Latitude") },
                    placeholder = { Text("28.6139") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = longitudeText,
                    onValueChange = { longitudeText = it.take(16) },
                    label = { Text("Longitude") },
                    placeholder = { Text("77.2090") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Allowed Geofence Radius",
                    style = MaterialTheme.typography.titleSmall
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(radiusOptions) { meters ->
                        FilterChip(
                            selected = radiusMeters == meters,
                            onClick = { radiusMeters = meters },
                            label = {
                                Text(if (meters >= 1000L) "${meters / 1000} km" else "${meters}m")
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Restrict Self Check-In to Office Zone",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Block employee punch when outside allowed radius",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = requireWithinRadius,
                    onCheckedChange = { requireWithinRadius = it },
                    modifier = Modifier.testTag("require_geofence_switch")
                )
            }

            if (statusMessage != null) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = {
                    val lat = latitudeText.trim().toDoubleOrNull()
                    val lng = longitudeText.trim().toDoubleOrNull()
                    when {
                        officeLabel.trim().isEmpty() -> statusMessage = "Enter an office address or branch name."
                        lat == null || lat !in -90.0..90.0 -> statusMessage = "Tap 'Use Current GPS' or enter a valid latitude."
                        lng == null || lng !in -180.0..180.0 -> statusMessage = "Tap 'Use Current GPS' or enter a valid longitude."
                        else -> {
                            statusMessage = null
                            onSave(
                                workspaceName.trim().ifBlank { defaultWorkspaceName },
                                officeLabel.trim(),
                                lat,
                                lng,
                                radiusMeters,
                                requireWithinRadius
                            )
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_office_settings_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save Office Location")
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AttendanceBarChart(
    points: List<DailyChartPoint>,
    presentColor: Color,
    lateColor: Color,
    absentColor: Color,
    trackColor: Color
) {
    val maxTotal = (points.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.44f).coerceIn(14.dp.toPx(), 34.dp.toPx())
            val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())

            points.forEachIndexed { index, pt ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius
                )

                val presentH = (pt.presentCount.toFloat() / maxTotal) * size.height
                val lateH = (pt.lateOrHalfCount.toFloat() / maxTotal) * size.height
                val absentH = (pt.absentOrLeaveCount.toFloat() / maxTotal) * size.height

                var currentBottom = size.height

                if (presentH > 0f) {
                    currentBottom -= presentH
                    drawRoundRect(
                        color = presentColor,
                        topLeft = Offset(left, currentBottom),
                        size = Size(barWidth, presentH),
                        cornerRadius = radius
                    )
                }
                if (lateH > 0f) {
                    currentBottom -= lateH
                    drawRoundRect(
                        color = lateColor,
                        topLeft = Offset(left, currentBottom),
                        size = Size(barWidth, lateH),
                        cornerRadius = radius
                    )
                }
                if (absentH > 0f) {
                    currentBottom -= absentH
                    drawRoundRect(
                        color = absentColor,
                        topLeft = Offset(left, currentBottom),
                        size = Size(barWidth, absentH),
                        cornerRadius = radius
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            points.forEach { pt ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = DateHelper.formatShortDate(pt.dateKey),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthlyPayrollSummaryCard(
    monthKey: String,
    overview: MonthlyOverview,
    onExportClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_payroll_hisab_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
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
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(7.dp)
                                .size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.title_monthly_payroll),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${DateHelper.formatDisplayMonth(monthKey)} • ${overview.daysInMonth} days",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = "${overview.employeesWithSalaryCount}/${overview.employeeReports.size} Staff",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "TOTAL PAYABLE (EARNED)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                )
                Text(
                    text = DateHelper.formatInr(overview.totalPayableSalary),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.testTag("total_payable_salary_text")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "MONTHLY BUDGET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = DateHelper.formatInr(overview.totalBaseSalary),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "ABSENT / LEAVE CUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (overview.totalDeductionAmount > 0.0) {
                                "-${DateHelper.formatInr(overview.totalDeductionAmount)}"
                            } else {
                                "₹0"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (overview.totalDeductionAmount > 0.0) semantic.absent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (overview.totalOvertimeMinutes > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reports_overtime_summary_strip")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreTime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Overtime: ${DateHelper.formatDuration(overview.totalOvertimeMinutes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Auto OT Pay: +${DateHelper.formatInr(overview.totalAutoOvertimePay)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                    }
                }
            }

            if (overview.employeesWithSalaryCount == 0 && overview.employeeReports.isNotEmpty()) {
                Text(
                    text = "Tap 'Set Salary' on any employee below (or in Staff tab) to auto-calculate their monthly hisab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }

            if (overview.employeeReports.isNotEmpty()) {
                OutlinedButton(
                    onClick = onExportClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reports_export_payroll_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_export_pdf_csv),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EmployeeReportCard(
    report: EmployeeMonthlyReport,
    onEditSalary: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("employee_report_card_${report.employee.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DepartmentAvatar(
                    initials = report.employee.initials(),
                    department = report.employee.department
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.employee.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${report.employee.employeeCode} • ${report.employee.department}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${report.attendanceScorePercent}%",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val hrsLabel = DateHelper.formatDuration(report.totalWorkedMinutes)
                    Text(
                        text = hrsLabel.ifBlank { "${report.totalMarkedDays}d" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (report.totalOvertimeMinutes > 0L) {
                        Text(
                            text = "+${DateHelper.formatDuration(report.totalOvertimeMinutes)} OT",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniCountTag("P", report.presentDays, semantic.present, semantic.presentContainer, Modifier.weight(1f))
                MiniCountTag("L", report.lateDays, semantic.late, semantic.lateContainer, Modifier.weight(1f))
                MiniCountTag("HD", report.halfDays, semantic.halfDay, semantic.halfDayContainer, Modifier.weight(1f))
                MiniCountTag("A", report.absentDays, semantic.absent, semantic.absentContainer, Modifier.weight(1f))
                MiniCountTag("LV", report.leaveDays, semantic.leave, semantic.leaveContainer, Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            val monthlySalary = report.monthlySalary
            val perDay = report.perDaySalary
            val earned = report.earnedSalary
            val deduction = report.deductionAmount ?: 0.0

            if (monthlySalary != null && perDay != null && earned != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val basisBadge = report.employee.salarySummaryBadge()
                                ?: "${DateHelper.formatInr(monthlySalary)}/mo • ${DateHelper.formatInr(perDay)}/day"
                            Text(
                                text = "Salary: $basisBadge",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onEditSalary,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("edit_salary_button_${report.employee.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.action_edit_salary),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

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
                                    text = "Paid: ${DateHelper.formatDays(report.paidDays)} / ${report.daysInMonth} days",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (report.totalOvertimeMinutes > 0L) {
                                    Text(
                                        text = "Auto OT (${DateHelper.formatDuration(report.totalOvertimeMinutes)} @ ${DateHelper.formatMultiplier(report.overtimeMultiplier)}): +${DateHelper.formatInr(report.autoOvertimePay)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.present
                                    )
                                }
                                if (deduction > 0.0) {
                                    Text(
                                        text = "Cut (${DateHelper.formatDays(report.unpaidDays)}d): -${DateHelper.formatInr(deduction)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.absent
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = semantic.presentContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "PAYABLE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.present
                                    )
                                    Text(
                                        text = DateHelper.formatInr(earned + report.autoOvertimePay),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = semantic.present,
                                        modifier = Modifier.testTag("payable_salary_${report.employee.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Monthly salary not set yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onEditSalary,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("set_salary_button_${report.employee.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CurrencyRupee,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_set_salary),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickSalaryEditDialog(
    employee: Employee,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (SalaryBasis, Double?) -> Unit
) {
    var salaryBasis by remember(employee) {
        mutableStateOf(employee.resolvedSalaryBasis())
    }
    var salaryText by remember(employee) {
        mutableStateOf(
            employee.resolvedSalaryAmount()?.let { salary ->
                if (salary % 1.0 == 0.0) salary.toLong().toString() else salary.toString()
            }.orEmpty()
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Set Salary — ${employee.fullName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SalaryBasisInputSection(
                    salaryBasis = salaryBasis,
                    onSalaryBasisChange = { salaryBasis = it },
                    salaryText = salaryText,
                    onSalaryTextChange = { salaryText = it },
                    inputTestTag = "quick_salary_input",
                    supportingHint = "Enter salary for 7, 15, or 30 days — per-day & cycle hisab auto-updates."
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = salaryText.trim()
                    val parsed = if (trimmed.isEmpty()) null else trimmed.toDoubleOrNull()
                    when {
                        trimmed.isNotEmpty() && (parsed == null || parsed !in 0.0..100_000_000.0) ->
                            errorText = "Enter a valid salary amount."
                        parsed != null && salaryBasis.toMonthlyEquivalent(parsed) > 100_000_000.0 ->
                            errorText = "Salary amount is too large."
                        else -> {
                            errorText = null
                            onSave(salaryBasis, parsed)
                        }
                    }
                },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_quick_salary_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
private fun MiniCountTag(
    short: String,
    count: Int,
    fg: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = bg.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$short:$count",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1
            )
        }
    }
}
