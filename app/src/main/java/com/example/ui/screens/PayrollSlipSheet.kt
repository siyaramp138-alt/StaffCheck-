package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import kotlin.math.abs
import kotlin.math.roundToLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DateHelper
import com.example.data.PaymentMode
import com.example.data.PayrollPeriod
import com.example.data.PayrollStatus
import com.example.data.SalaryBasis
import com.example.ui.EmployeePayrollItem
import com.example.ui.components.DepartmentAvatar
import com.example.ui.components.SalaryBasisInputSection
import com.example.ui.theme.LocalAttendanceColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayrollSlipSheet(
    item: EmployeePayrollItem,
    period: PayrollPeriod,
    workspaceName: String,
    isSaving: Boolean,
    onSave: (
        updatedSalaryBasis: SalaryBasis,
        updatedSalaryAmount: Double?,
        overtimeBonus: Double,
        advanceDeduction: Double,
        status: PayrollStatus,
        paymentMode: PaymentMode?,
        note: String?
    ) -> Unit,
    onResetSlip: (payrollId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val semantic = LocalAttendanceColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var salaryBasis by remember(item) {
        mutableStateOf(item.employee.resolvedSalaryBasis())
    }
    var baseSalaryText by remember(item) {
        mutableStateOf(
            formatEditableAmount(item.employee.resolvedSalaryAmount() ?: item.baseSalary)
        )
    }
    var bonusText by remember(item) {
        mutableStateOf(formatEditableAmount(item.overtimeBonus))
    }
    var advanceText by remember(item) {
        mutableStateOf(formatEditableAmount(item.advanceDeduction))
    }
    var selectedMode by remember(item) {
        mutableStateOf(item.paymentMode ?: PaymentMode.UPI)
    }
    var noteText by remember(item) {
        mutableStateOf(item.note.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val liveEnteredAmount = baseSalaryText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val livePerDay = salaryBasis.toPerDayRate(liveEnteredAmount)
    val liveBaseSalary = salaryBasis.toMonthlyEquivalent(liveEnteredAmount)
    val stdDailyHours = item.employee.resolvedStandardDailyHours()
    val otMultiplier = item.employee.resolvedOvertimeMultiplier()
    val liveHourlyRate = if (stdDailyHours > 0.0) livePerDay / stdDailyHours else 0.0
    val liveOtHourlyRate = liveHourlyRate * otMultiplier
    val liveAutoOtPay = if (item.overtimeMinutes > 0L) {
        (liveOtHourlyRate * (item.overtimeMinutes / 60.0)).roundToLong().toDouble()
    } else {
        0.0
    }
    val liveBonus = bonusText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val liveAdvance = advanceText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val liveAttendanceEarned = livePerDay * item.report.paidDays
    val liveAbsenceCut = livePerDay * item.report.unpaidDays
    val liveNetPayable = (liveAttendanceEarned + liveBonus - liveAdvance).coerceAtLeast(0.0)

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DepartmentAvatar(
                    initials = item.employee.initials(),
                    department = item.employee.department,
                    size = 46.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.employee.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${item.employee.employeeCode} • ${period.displayTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = period.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(
                    onClick = {
                        sharePayrollSlipText(
                            context = context,
                            workspaceName = workspaceName,
                            period = period,
                            item = item,
                            baseSalary = liveBaseSalary,
                            attendanceEarned = liveAttendanceEarned,
                            overtimeBonus = liveBonus,
                            advanceDeduction = liveAdvance,
                            netPayable = liveNetPayable,
                            status = if (item.isPaid) PayrollStatus.PAID else PayrollStatus.PENDING,
                            paymentMode = selectedMode,
                            note = noteText.trim().ifBlank { null }
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("sheet_share_payslip_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_share_payslip))
                }
            }

            // Live Payslip Summary Breakdown Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PayslipLine(
                        label = "Paid Days (${DateHelper.formatDays(item.report.paidDays)} / ${period.periodDays} d @ ${DateHelper.formatInr(livePerDay)}/d)",
                        value = DateHelper.formatInr(liveAttendanceEarned)
                    )
                    if (liveAbsenceCut > 0.0) {
                        PayslipLine(
                            label = "Absent / Leave Cut (${DateHelper.formatDays(item.report.unpaidDays)} d)",
                            value = "-${DateHelper.formatInr(liveAbsenceCut)}",
                            valueColor = semantic.absent
                        )
                    }
                    if (liveBonus > 0.0) {
                        PayslipLine(
                            label = "Overtime / Bonus",
                            value = "+${DateHelper.formatInr(liveBonus)}",
                            valueColor = semantic.present
                        )
                    }
                    if (liveAdvance > 0.0) {
                        PayslipLine(
                            label = "Advance / Other Deduction",
                            value = "-${DateHelper.formatInr(liveAdvance)}",
                            valueColor = semantic.absent
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Net Payable (${period.cycle.label})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = DateHelper.formatInr(liveNetPayable),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = semantic.present,
                            modifier = Modifier.testTag("sheet_net_payable_text")
                        )
                    }
                }
            }

            // 7-Day / 15-Day / 30-Day Salary Basis + Amount input
            SalaryBasisInputSection(
                salaryBasis = salaryBasis,
                onSalaryBasisChange = { salaryBasis = it },
                salaryText = baseSalaryText,
                onSalaryTextChange = { baseSalaryText = it },
                inputTestTag = "payroll_base_salary_input",
                supportingHint = "Rate = ${DateHelper.formatInr(liveEnteredAmount)} ÷ ${salaryBasis.days}d (${DateHelper.formatInr(livePerDay)}/day)"
            )

            // Automatic Overtime Tracker Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (item.overtimeMinutes > 0L) {
                    semantic.presentContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (item.overtimeMinutes > 0L) {
                        semantic.present.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payroll_auto_ot_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                imageVector = Icons.Rounded.MoreTime,
                                contentDescription = null,
                                tint = if (item.overtimeMinutes > 0L) semantic.present else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(R.string.title_auto_overtime_tracker),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = item.employee.standardHoursBadge(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (item.overtimeMinutes > 0L) {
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
                                    text = "${DateHelper.formatDuration(item.overtimeMinutes)} across ${item.overtimeDaysCount} day(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "OT Rate: ${DateHelper.formatInr(liveOtHourlyRate)}/hr • Auto OT Pay: ${DateHelper.formatInr(liveAutoOtPay)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.present
                                )
                            }
                            if (liveAutoOtPay > 0.0 && abs(liveBonus - liveAutoOtPay) >= 1.0) {
                                OutlinedButton(
                                    onClick = { bonusText = formatEditableAmount(liveAutoOtPay) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("apply_auto_ot_button")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_apply_auto_ot),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No overtime hours logged in this cycle (standard ${DateHelper.formatHoursLabel(stdDailyHours)}/day). Overtime beyond ${DateHelper.formatHoursLabel(stdDailyHours)}/day auto-calculates here.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Bonus/OT and Advance/Cut inputs side by side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = bonusText,
                    onValueChange = { bonusText = filterDecimal(it) },
                    label = { Text("Bonus / OT (+₹)") },
                    placeholder = { Text("0") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.AddCircleOutline,
                            contentDescription = null,
                            tint = semantic.present
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("payroll_bonus_input")
                )
                OutlinedTextField(
                    value = advanceText,
                    onValueChange = { advanceText = filterDecimal(it) },
                    label = { Text("Advance / Cut (-₹)") },
                    placeholder = { Text("0") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.RemoveCircleOutline,
                            contentDescription = null,
                            tint = semantic.absent
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("payroll_advance_input")
                )
            }

            // Payment Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Payment Mode",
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
                            ),
                            modifier = Modifier.testTag("payment_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Remarks / UTR
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(240) },
                label = { Text("Note / UPI UTR / Reference (optional)") },
                placeholder = { Text("e.g. Paid via PhonePe / Advance adjusted") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payroll_note_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            fun validateAndSubmit(targetStatus: PayrollStatus) {
                val parsedBase = baseSalaryText.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() }
                val parsedBonus = bonusText.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() }
                val parsedAdvance = advanceText.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() }
                when {
                    parsedBase == null || parsedBase <= 0.0 || parsedBase > 100_000_000.0 ->
                        validationError = "Please enter a valid ${salaryBasis.label} salary greater than 0."
                    salaryBasis.toMonthlyEquivalent(parsedBase) > 100_000_000.0 ->
                        validationError = "Entered salary amount is too large."
                    parsedBonus == null || parsedBonus !in 0.0..100_000_000.0 ->
                        validationError = "Please enter a valid Bonus / Overtime amount."
                    parsedAdvance == null || parsedAdvance !in 0.0..100_000_000.0 ->
                        validationError = "Please enter a valid Advance / Deduction amount."
                    else -> {
                        validationError = null
                        onSave(
                            salaryBasis,
                            parsedBase,
                            parsedBonus,
                            parsedAdvance,
                            targetStatus,
                            selectedMode,
                            noteText.trim().ifBlank { null }
                        )
                    }
                }
            }

            // Primary Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { validateAndSubmit(PayrollStatus.PENDING) },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_payroll_pending_button")
                ) {
                    Text(if (item.isPaid) "Mark Pending" else "Save Draft")
                }

                Button(
                    onClick = { validateAndSubmit(PayrollStatus.PAID) },
                    enabled = !isSaving,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semantic.present,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                        .testTag("confirm_mark_paid_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (item.isPaid) "Update Paid" else "Pay ${DateHelper.formatInr(liveNetPayable)}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            val existingId = item.savedRecord?.id
            if (!existingId.isNullOrBlank()) {
                TextButton(
                    onClick = { onResetSlip(existingId) },
                    enabled = !isSaving,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("reset_payroll_slip_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Reset saved slip to live attendance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PayslipLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

private fun formatEditableAmount(amount: Double): String {
    if (amount <= 0.0) return ""
    return if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
}

private fun filterDecimal(raw: String): String {
    val cleaned = raw.filter { it.isDigit() || it == '.' }
    return if (cleaned.count { it == '.' } <= 1) cleaned.take(12) else cleaned.dropLast(1).take(12)
}

fun sharePayrollSlipText(
    context: Context,
    workspaceName: String,
    period: PayrollPeriod,
    item: EmployeePayrollItem,
    baseSalary: Double = item.baseSalary,
    attendanceEarned: Double = item.attendanceEarned,
    overtimeBonus: Double = item.overtimeBonus,
    advanceDeduction: Double = item.advanceDeduction,
    netPayable: Double = item.netPayable,
    status: PayrollStatus = if (item.isPaid) PayrollStatus.PAID else PayrollStatus.PENDING,
    paymentMode: PaymentMode? = item.paymentMode,
    note: String? = item.note
) {
    val rep = item.report
    val perDay = item.perDayRate(period.daysInReferenceMonth)
    val salaryBadge = item.employee.salarySummaryBadge() ?: "${DateHelper.formatInr(baseSalary)}/mo"
    val slipText = buildString {
        appendLine("==============================")
        appendLine("SALARY SLIP — $workspaceName")
        appendLine("Cycle: ${period.subtitle}")
        appendLine("Period: ${period.displayTitle}")
        appendLine("==============================")
        appendLine("Employee: ${item.employee.fullName} (${item.employee.employeeCode})")
        appendLine("Role: ${item.employee.role} • ${item.employee.department}")
        appendLine("------------------------------")
        appendLine("Attendance Summary:")
        appendLine("Present: ${rep.presentDays} | Late: ${rep.lateDays} | Half-Day: ${rep.halfDays} | Absent: ${rep.absentDays} | Leave: ${rep.leaveDays}")
        appendLine("Paid Days: ${DateHelper.formatDays(rep.paidDays)} / ${period.periodDays} days (@ ${DateHelper.formatInr(perDay)}/day)")
        if (item.overtimeMinutes > 0L) {
            appendLine("Overtime Tracked: ${DateHelper.formatDuration(item.overtimeMinutes)} (${item.overtimeDaysCount}d • ${item.employee.standardHoursBadge()})")
        }
        appendLine("------------------------------")
        appendLine("Salary Rate:         $salaryBadge")
        appendLine("Attendance Earned:   ${DateHelper.formatInr(attendanceEarned)}")
        if (overtimeBonus > 0.0) {
            appendLine("Bonus / Overtime:   +${DateHelper.formatInr(overtimeBonus)}")
        }
        if (advanceDeduction > 0.0) {
            appendLine("Advance / Cut:      -${DateHelper.formatInr(advanceDeduction)}")
        }
        appendLine("------------------------------")
        appendLine("NET PAYABLE:         ${DateHelper.formatInr(netPayable)}")
        appendLine("Status: ${status.label}${paymentMode?.let { " via ${it.label}" }.orEmpty()}")
        if (!item.paidDateKey.isNullOrBlank() && status == PayrollStatus.PAID) {
            appendLine("Paid On: ${DateHelper.formatDisplayDate(item.paidDateKey!!)}")
        }
        if (!note.isNullOrBlank()) {
            appendLine("Note: $note")
        }
        appendLine("==============================")
    }

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Salary Slip (${period.cycle.label}) - ${item.employee.fullName} (${period.displayTitle})")
        putExtra(Intent.EXTRA_TEXT, slipText)
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share Salary Slip"))
}
