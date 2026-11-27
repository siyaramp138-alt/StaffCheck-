package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DateHelper
import com.example.data.PaymentMode
import com.example.data.PayrollCycle
import com.example.data.PayrollPeriod
import com.example.data.UiState
import com.example.ui.AttendanceViewModel
import com.example.ui.EmployeePayrollItem
import com.example.ui.PayrollDashboardSummary
import com.example.ui.PayrollFilter
import com.example.ui.components.DepartmentAvatar
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.LoadingStateView
import com.example.ui.theme.LocalAttendanceColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollScreen(
    viewModel: AttendanceViewModel,
    userDisplayName: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedPeriod by viewModel.selectedPayrollPeriod.collectAsStateWithLifecycle()
    val payrollAttendanceState by viewModel.payrollAttendanceState.collectAsStateWithLifecycle()
    val periodPayrollsState by viewModel.periodPayrollsState.collectAsStateWithLifecycle()
    val officeSettingsState by viewModel.officeSettingsState.collectAsStateWithLifecycle()
    val summary by viewModel.payrollDashboard.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var activeFilter by remember { mutableStateOf(PayrollFilter.ALL) }
    var inspectingItem by remember { mutableStateOf<EmployeePayrollItem?>(null) }
    var showPayAllDialog by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val currentDefaultForCycle = remember(selectedPeriod.cycle) {
        DateHelper.currentPayrollPeriod(selectedPeriod.cycle)
    }
    val isCurrentPeriod = selectedPeriod.periodKey == currentDefaultForCycle.periodKey

    val workspaceName = (officeSettingsState as? UiState.Success)?.data?.workspaceName
        ?.takeIf { it.isNotBlank() }
        ?: userDisplayName?.takeIf { it.isNotBlank() }?.let { "$it's Team" }
        ?: "StaffCheck Workspace"

    val filteredItems = remember(summary.items, activeFilter) {
        when (activeFilter) {
            PayrollFilter.ALL -> summary.items
            PayrollFilter.PENDING -> summary.items.filter { it.hasSalary && !it.isPaid }
            PayrollFilter.PAID -> summary.items.filter { it.isPaid }
            PayrollFilter.NO_SALARY -> summary.items.filter { !it.hasSalary && !it.isPaid }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Cycle Switcher (Weekly / 15 Days / Monthly)
            item(key = "payroll_cycle_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Staff Payroll",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = selectedPeriod.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isCurrentPeriod) {
                                TextButton(
                                    onClick = { viewModel.jumpToCurrentPayrollPeriod() },
                                    modifier = Modifier.testTag("payroll_jump_current_button")
                                ) {
                                    Text("Current")
                                }
                            }
                            FilledTonalButton(
                                onClick = { showExportSheet = true },
                                enabled = summary.items.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("payroll_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileDownload,
                                    contentDescription = stringResource(R.string.cd_export_payroll_report),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_export_report),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // 3-Way Payroll Cycle Selector: Weekly | 15 Days | Monthly
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("payroll_cycle_selector")
                    ) {
                        PayrollCycle.entries.forEachIndexed { index, cycle ->
                            SegmentedButton(
                                selected = selectedPeriod.cycle == cycle,
                                onClick = { viewModel.selectPayrollCycle(cycle) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = PayrollCycle.entries.size
                                ),
                                modifier = Modifier.testTag("payroll_cycle_${cycle.name.lowercase()}")
                            ) {
                                Text(
                                    text = cycle.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selectedPeriod.cycle == cycle) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Period Range Navigator Bar
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { viewModel.shiftPayrollPeriod(-1) },
                                modifier = Modifier.testTag("payroll_prev_period_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = stringResource(R.string.cd_previous_period)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = selectedPeriod.displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("payroll_period_title")
                                )
                                Text(
                                    text = "${selectedPeriod.periodDays} days cycle • Auto-calculated by staff rate",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.shiftPayrollPeriod(1) },
                                modifier = Modifier.testTag("payroll_next_period_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = stringResource(R.string.cd_next_period)
                                )
                            }
                        }
                    }
                }
            }

            val streamError = (periodPayrollsState as? UiState.Error)?.message
                ?: (payrollAttendanceState as? UiState.Error)?.message
            if (streamError != null) {
                item(key = "payroll_error") {
                    ErrorBannerCard(
                        message = streamError,
                        onRetry = { viewModel.retryStreams() }
                    )
                }
            }

            if (payrollAttendanceState is UiState.Loading || periodPayrollsState is UiState.Loading) {
                item(key = "payroll_loading") {
                    LoadingStateView("Calculating ${selectedPeriod.cycle.label.lowercase()} payroll...")
                }
            } else {
                // Hero Payroll Summary Card
                item(key = "payroll_hero_summary") {
                    PayrollHeroSummaryCard(
                        summary = summary,
                        isSaving = isSaving,
                        onPayAllPending = { showPayAllDialog = true },
                        onExportClick = { showExportSheet = true }
                    )
                }

                // Filter Chips
                item(key = "payroll_filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PayrollFilter.entries) { filter ->
                            val count = when (filter) {
                                PayrollFilter.ALL -> summary.items.size
                                PayrollFilter.PENDING -> summary.pendingStaffCount
                                PayrollFilter.PAID -> summary.paidStaffCount
                                PayrollFilter.NO_SALARY -> summary.noSalaryStaffCount
                            }
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("payroll_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (summary.items.isEmpty()) {
                    item(key = "payroll_empty_roster") {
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
                                Icon(
                                    imageVector = Icons.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "No staff in payroll yet",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Add staff members in the Staff tab with their monthly salary to run Weekly, 15-Day, or Monthly payroll.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (filteredItems.isEmpty()) {
                    item(key = "payroll_empty_filter") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "No staff in '${activeFilter.label}'",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                TextButton(onClick = { activeFilter = PayrollFilter.ALL }) {
                                    Text("Show All Staff")
                                }
                            }
                        }
                    }
                } else {
                    items(
                        items = filteredItems,
                        key = { "${selectedPeriod.periodKey}_${it.employee.id}" }
                    ) { item ->
                        EmployeePayrollCard(
                            item = item,
                            period = selectedPeriod,
                            isSaving = isSaving,
                            onOpenSlip = { inspectingItem = item },
                            onMarkPaidQuick = { viewModel.markPayrollPaidQuick(item) },
                            onShareSlip = {
                                sharePayrollSlipText(
                                    context = context,
                                    workspaceName = workspaceName,
                                    period = selectedPeriod,
                                    item = item
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    inspectingItem?.let { target ->
        val liveItem = summary.items.firstOrNull { it.employee.id == target.employee.id } ?: target
        PayrollSlipSheet(
            item = liveItem,
            period = selectedPeriod,
            workspaceName = workspaceName,
            isSaving = isSaving,
            onSave = { updatedBasis, updatedAmount, bonus, advance, status, mode, note ->
                viewModel.savePayrollSlip(
                    item = liveItem,
                    updatedSalaryBasis = updatedBasis,
                    updatedSalaryAmount = updatedAmount,
                    overtimeBonus = bonus,
                    advanceDeduction = advance,
                    status = status,
                    paymentMode = mode,
                    note = note,
                    onSuccess = { inspectingItem = null }
                )
            },
            onResetSlip = { payrollId ->
                viewModel.deletePayrollSlip(
                    payrollId = payrollId,
                    employeeName = liveItem.employee.fullName,
                    onSuccess = { inspectingItem = null }
                )
            },
            onDismiss = { inspectingItem = null }
        )
    }

    if (showPayAllDialog) {
        PayAllPendingDialog(
            period = selectedPeriod,
            pendingCount = summary.pendingStaffCount,
            pendingAmount = summary.totalPendingAmount,
            isSaving = isSaving,
            onDismiss = { showPayAllDialog = false },
            onConfirm = { mode ->
                viewModel.markAllPendingPayrollsPaid(
                    paymentMode = mode,
                    onComplete = { showPayAllDialog = false }
                )
            }
        )
    }

    if (showExportSheet) {
        PayrollExportSheet(
            summary = summary,
            workspaceName = workspaceName,
            isLoadingPeriod = payrollAttendanceState is UiState.Loading || periodPayrollsState is UiState.Loading,
            onCycleChange = { cycle -> viewModel.selectPayrollCycle(cycle) },
            onShiftPeriod = { delta -> viewModel.shiftPayrollPeriod(delta) },
            onExportMessage = { msg -> viewModel.notifyMessage(msg) },
            onDismiss = { showExportSheet = false }
        )
    }
}

@Composable
private fun PayrollHeroSummaryCard(
    summary: PayrollDashboardSummary,
    isSaving: Boolean,
    onPayAllPending: () -> Unit,
    onExportClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val cycleUpper = summary.period.cycle.label.uppercase()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payroll_hero_card"),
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "$cycleUpper NET PAYROLL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        )
                        Text(
                            text = DateHelper.formatInr(summary.totalNetPayable),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("payroll_total_net_text")
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                ) {
                    Text(
                        text = "${summary.paidStaffCount}/${summary.totalEligibleCount} Paid",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.present,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { summary.paidProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = semantic.present,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "PAID OUT (${summary.paidStaffCount})",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.present
                        )
                        Text(
                            text = DateHelper.formatInr(summary.totalPaidAmount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "PENDING DUE (${summary.pendingStaffCount})",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.late
                        )
                        Text(
                            text = DateHelper.formatInr(summary.totalPendingAmount),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.late
                        )
                    }
                }
            }

            if (summary.totalOvertimeMinutes > 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payroll_hero_overtime_strip")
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
                                text = "Overtime: ${DateHelper.formatDuration(summary.totalOvertimeMinutes)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Auto OT: +${DateHelper.formatInr(summary.totalAutoOvertimePay)}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present
                        )
                    }
                }
            }

            if (summary.pendingStaffCount > 0) {
                Button(
                    onClick = onPayAllPending,
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pay_all_pending_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.action_pay_all_pending)} (${summary.pendingStaffCount} • ${DateHelper.formatInr(summary.totalPendingAmount)})",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (summary.items.isNotEmpty()) {
                OutlinedButton(
                    onClick = onExportClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("payroll_hero_export_button")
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
private fun EmployeePayrollCard(
    item: EmployeePayrollItem,
    period: PayrollPeriod,
    isSaving: Boolean,
    onOpenSlip: () -> Unit,
    onMarkPaidQuick: () -> Unit,
    onShareSlip: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val perDayRate = item.perDayRate(period.daysInReferenceMonth)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payroll_card_${item.employee.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (item.isPaid) semantic.present.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Employee identity + Status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DepartmentAvatar(
                    initials = item.employee.initials(),
                    department = item.employee.department
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.employee.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.employee.employeeCode} • ${item.employee.department}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                when {
                    item.isPaid -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = semantic.presentContainer
                    ) {
                        Text(
                            text = "PAID${item.paymentMode?.let { " • ${it.label}" }.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    item.hasSalary -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = semantic.lateContainer
                    ) {
                        Text(
                            text = "PENDING",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantic.late,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    else -> Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "NO SALARY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (item.hasSalary) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Paid ${DateHelper.formatDays(item.report.paidDays)}/${period.periodDays}d • ${DateHelper.formatInr(perDayRate)}/d",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Earned ${DateHelper.formatInr(item.attendanceEarned)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (item.overtimeMinutes > 0L) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Overtime: ${DateHelper.formatDuration(item.overtimeMinutes)} (${item.overtimeDaysCount}d • ${item.employee.standardHoursBadge()})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (item.autoOvertimePay > 0.0) {
                                    Text(
                                        text = "Auto ${DateHelper.formatInr(item.autoOvertimePay)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.present
                                    )
                                }
                            }
                        }
                        if (item.overtimeBonus > 0.0 || item.advanceDeduction > 0.0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (item.overtimeBonus > 0.0) {
                                    val bonusLabel = if (item.isAutoOvertimeApplied) {
                                        "Auto OT: +${DateHelper.formatInr(item.overtimeBonus)}"
                                    } else {
                                        "Bonus/OT: +${DateHelper.formatInr(item.overtimeBonus)}"
                                    }
                                    Text(
                                        text = bonusLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.present
                                    )
                                }
                                if (item.advanceDeduction > 0.0) {
                                    Text(
                                        text = "Advance/Cut: -${DateHelper.formatInr(item.advanceDeduction)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.absent
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (item.isPaid) "NET PAID (${period.cycle.shortLabel})" else "NET PAYABLE (${period.cycle.shortLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.isPaid && !item.paidDateKey.isNullOrBlank()) {
                                    Text(
                                        text = "Paid on ${DateHelper.formatShortDate(item.paidDateKey!!)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semantic.present
                                    )
                                }
                            }
                            Text(
                                text = DateHelper.formatInr(item.netPayable),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (item.isPaid) semantic.present else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenSlip,
                        enabled = !isSaving,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("open_payslip_button_${item.employee.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ReceiptLong,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_open_payslip))
                    }

                    if (item.isPaid) {
                        Button(
                            onClick = onShareSlip,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("share_payslip_button_${item.employee.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_share_payslip))
                        }
                    } else {
                        Button(
                            onClick = onMarkPaidQuick,
                            enabled = !isSaving,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semantic.present,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("mark_paid_button_${item.employee.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_mark_paid))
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
                        text = "Set monthly salary to generate payroll",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onOpenSlip,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("payroll_set_salary_button_${item.employee.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CurrencyRupee,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_set_salary))
                    }
                }
            }
        }
    }
}

@Composable
private fun PayAllPendingDialog(
    period: PayrollPeriod,
    pendingCount: Int,
    pendingAmount: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (PaymentMode) -> Unit
) {
    var selectedMode by remember { mutableStateOf(PaymentMode.UPI) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text("Settle $pendingCount Pending (${period.cycle.label})?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Total payout of ${DateHelper.formatInr(pendingAmount)} for ${period.displayTitle} will be marked as PAID for all $pendingCount pending staff members.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Select Payment Mode:",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMode) },
                enabled = !isSaving,
                modifier = Modifier.testTag("confirm_pay_all_button")
            ) {
                Text("Mark All Paid")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
