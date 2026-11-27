package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.example.data.DefaultDepartments
import com.example.data.Employee
import com.example.data.SalaryBasis
import com.example.data.UiState
import com.example.hardware.PhotoCodec
import com.example.ui.AttendanceViewModel
import com.example.ui.components.DepartmentAvatar
import com.example.ui.components.EmptyRosterCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.LoadingStateView
import com.example.ui.components.SalaryBasisInputSection
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalAttendanceColors

@Composable
fun StaffScreen(
    viewModel: AttendanceViewModel,
    openAddDialogTrigger: Int,
    onConsumeAddDialogTrigger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val employeesState by viewModel.employeesState.collectAsStateWithLifecycle()
    val monthlyRecordsState by viewModel.monthlyRecordsState.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val searchQuery by viewModel.staffSearchQuery.collectAsStateWithLifecycle()
    val selectedDepartment by viewModel.selectedDepartment.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    var showEmployeeForm by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<Employee?>(null) }
    var inspectingEmployee by remember { mutableStateOf<Employee?>(null) }
    var employeePendingDelete by remember { mutableStateOf<Employee?>(null) }

    LaunchedEffect(openAddDialogTrigger) {
        if (openAddDialogTrigger > 0) {
            editingEmployee = null
            showEmployeeForm = true
            onConsumeAddDialogTrigger()
        }
    }

    val allEmployees = (employeesState as? UiState.Success)?.data ?: emptyList()
    val monthlyRecords = (monthlyRecordsState as? UiState.Success)?.data ?: emptyList()

    val departments = remember(allEmployees) {
        listOf("All") + (DefaultDepartments + allEmployees.map { it.department }).distinct()
    }

    val filteredEmployees = remember(allEmployees, searchQuery, selectedDepartment) {
        allEmployees.filter { emp ->
            val matchesDept = selectedDepartment == "All" ||
                emp.department.equals(selectedDepartment, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesSearch = q.isBlank() ||
                emp.fullName.contains(q, ignoreCase = true) ||
                emp.employeeCode.contains(q, ignoreCase = true) ||
                emp.role.contains(q, ignoreCase = true)
            matchesDept && matchesSearch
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "staff_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Team Directory",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${allEmployees.count { it.active }} active • ${allEmployees.size} total staff",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.setStaffSearchQuery(it) },
                    placeholder = { Text("Search name, code, or role") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setStaffSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_clear_search)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_search_input")
                )
            }

            item(key = "dept_chips") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(departments) { dept ->
                        FilterChip(
                            selected = selectedDepartment == dept,
                            onClick = { viewModel.setSelectedDepartment(dept) },
                            label = { Text(dept) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                }
            }

            if (employeesState is UiState.Error) {
                item(key = "staff_error") {
                    ErrorBannerCard(
                        message = (employeesState as UiState.Error).message,
                        onRetry = { viewModel.retryStreams() }
                    )
                }
            }

            if (employeesState is UiState.Loading) {
                item(key = "staff_loading") { LoadingStateView("Loading staff directory...") }
            } else if (allEmployees.isEmpty()) {
                item(key = "staff_empty") {
                    EmptyRosterCard(
                        onAddEmployee = {
                            editingEmployee = null
                            showEmployeeForm = true
                        }
                    )
                }
            } else if (filteredEmployees.isEmpty()) {
                item(key = "no_matches") {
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
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No matching employees",
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(onClick = {
                                viewModel.setStaffSearchQuery("")
                                viewModel.setSelectedDepartment("All")
                            }) {
                                Text("Reset filters")
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredEmployees,
                    key = { it.id }
                ) { emp ->
                    val empMonthLogs = remember(monthlyRecords, emp.id) {
                        monthlyRecords.filter { it.employeeId == emp.id }
                    }
                    StaffDirectoryCard(
                        employee = emp,
                        monthLogsCount = empMonthLogs.size,
                        onInspect = { inspectingEmployee = emp },
                        onEdit = {
                            editingEmployee = emp
                            showEmployeeForm = true
                        }
                    )
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingEmployee = null
                showEmployeeForm = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_employee_fab")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.action_add_employee)
            )
        }
    }

    if (showEmployeeForm) {
        EmployeeFormSheet(
            existing = editingEmployee,
            suggestedCode = viewModel.suggestedNextEmployeeCode(),
            isSaving = isSaving,
            onDismiss = { showEmployeeForm = false },
            onSave = { code, name, role, dept, start, end, email, phone, salaryBasis, salaryAmount, stdDailyHours, otMultiplier, active ->
                val monthlyEquiv = salaryAmount?.takeIf { it > 0.0 }?.let { salaryBasis.toMonthlyEquivalent(it) }
                val target = editingEmployee
                if (target == null) {
                    viewModel.addEmployee(
                        employeeCode = code,
                        fullName = name,
                        role = role,
                        department = dept,
                        shiftStart = start,
                        shiftEnd = end,
                        email = email,
                        phone = phone,
                        monthlySalary = monthlyEquiv,
                        salaryBasis = salaryBasis,
                        salaryAmount = salaryAmount,
                        standardDailyHours = stdDailyHours,
                        overtimeRateMultiplier = otMultiplier,
                        onSuccess = { showEmployeeForm = false }
                    )
                } else {
                    viewModel.updateEmployee(
                        employeeId = target.id,
                        employeeCode = code,
                        fullName = name,
                        role = role,
                        department = dept,
                        shiftStart = start,
                        shiftEnd = end,
                        email = email,
                        phone = phone,
                        monthlySalary = monthlyEquiv,
                        salaryBasis = salaryBasis,
                        salaryAmount = salaryAmount,
                        standardDailyHours = stdDailyHours,
                        overtimeRateMultiplier = otMultiplier,
                        active = active,
                        onSuccess = { showEmployeeForm = false }
                    )
                }
            },
            onRequestDelete = { emp ->
                showEmployeeForm = false
                employeePendingDelete = emp
            }
        )
    }

    inspectingEmployee?.let { emp ->
        val empRecords = monthlyRecords.filter { it.employeeId == emp.id }
        EmployeeHistorySheet(
            employee = emp,
            monthKey = selectedMonthKey,
            records = empRecords,
            onEdit = {
                inspectingEmployee = null
                editingEmployee = emp
                showEmployeeForm = true
            },
            onDismiss = { inspectingEmployee = null }
        )
    }

    employeePendingDelete?.let { emp ->
        AlertDialog(
            onDismissRequest = { employeePendingDelete = null },
            title = { Text("Remove ${emp.fullName}?") },
            text = {
                Text("This removes ${emp.fullName} (${emp.employeeCode}) from your active staff directory.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEmployee(emp) {
                            employeePendingDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_employee_button")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { employeePendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun StaffDirectoryCard(
    employee: Employee,
    monthLogsCount: Int,
    onInspect: () -> Unit,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("staff_card_${employee.id}")
            .clickable(onClick = onInspect),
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
            DepartmentAvatar(
                initials = employee.initials(),
                department = employee.department,
                size = 48.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = employee.fullName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!employee.active) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "Inactive",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "${employee.role} • ${employee.department}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = employee.employeeCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${employee.shiftStart}–${employee.shiftEnd}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "$monthLogsCount logs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val salaryBadge = employee.salarySummaryBadge()
                val semantic = LocalAttendanceColors.current
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (salaryBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = semantic.presentContainer
                        ) {
                            Text(
                                text = salaryBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.present,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = employee.standardHoursBadge(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!employee.email.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${employee.email} • Self-login enabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_employee_button_${employee.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cd_edit_employee),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmployeeFormSheet(
    existing: Employee?,
    suggestedCode: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        code: String,
        name: String,
        role: String,
        department: String,
        shiftStart: String,
        shiftEnd: String,
        email: String?,
        phone: String?,
        salaryBasis: SalaryBasis,
        salaryAmount: Double?,
        standardDailyHours: Double,
        overtimeRateMultiplier: Double,
        active: Boolean
    ) -> Unit,
    onRequestDelete: (Employee) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fullName by remember(existing) { mutableStateOf(existing?.fullName.orEmpty()) }
    var employeeCode by remember(existing) {
        mutableStateOf(existing?.employeeCode ?: suggestedCode)
    }
    var role by remember(existing) { mutableStateOf(existing?.role.orEmpty()) }
    var department by remember(existing) { mutableStateOf(existing?.department ?: DefaultDepartments.first()) }
    var shiftStart by remember(existing) { mutableStateOf(existing?.shiftStart ?: "09:00") }
    var shiftEnd by remember(existing) { mutableStateOf(existing?.shiftEnd ?: "18:00") }
    var standardHoursText by remember(existing) {
        val defaultHrs = existing?.resolvedStandardDailyHours() ?: Employee.DEFAULT_STANDARD_DAILY_HOURS
        mutableStateOf(
            if (defaultHrs % 1.0 == 0.0) defaultHrs.toLong().toString() else defaultHrs.toString()
        )
    }
    var overtimeMultiplier by remember(existing) {
        mutableStateOf(existing?.resolvedOvertimeMultiplier() ?: Employee.DEFAULT_OVERTIME_MULTIPLIER)
    }
    var email by remember(existing) { mutableStateOf(existing?.email.orEmpty()) }
    var phone by remember(existing) { mutableStateOf(existing?.phone.orEmpty()) }
    var salaryBasis by remember(existing) {
        mutableStateOf(existing?.resolvedSalaryBasis() ?: SalaryBasis.MONTHLY_30)
    }
    var salaryText by remember(existing) {
        mutableStateOf(
            existing?.resolvedSalaryAmount()?.let { salary ->
                if (salary % 1.0 == 0.0) salary.toLong().toString() else salary.toString()
            }.orEmpty()
        )
    }
    var active by remember(existing) { mutableStateOf(existing?.active ?: true) }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "Add New Employee" else "Edit Employee",
                style = MaterialTheme.typography.headlineMedium
            )

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it.take(80) },
                label = { Text("Full Name *") },
                placeholder = { Text("e.g. Rohan Verma") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("employee_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = employeeCode,
                    onValueChange = { employeeCode = it.take(24) },
                    label = { Text("Staff ID *") },
                    placeholder = { Text("EMP-001") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.45f)
                        .testTag("employee_code_input")
                )
                OutlinedTextField(
                    value = role,
                    onValueChange = { role = it.take(60) },
                    label = { Text("Role / Title *") },
                    placeholder = { Text("Technician") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.55f)
                        .testTag("employee_role_input")
                )
            }

            Text(
                text = "Department",
                style = MaterialTheme.typography.titleSmall
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DefaultDepartments.forEach { dept ->
                    FilterChip(
                        selected = department == dept,
                        onClick = { department = dept },
                        label = { Text(dept) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = shiftStart,
                    onValueChange = { shiftStart = it.take(10) },
                    label = { Text("Shift Start") },
                    placeholder = { Text("09:00") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = shiftEnd,
                    onValueChange = { shiftEnd = it.take(10) },
                    label = { Text("Shift End") },
                    placeholder = { Text("18:00") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Standard Daily Working Hours & Overtime Rate Section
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.label_standard_daily_hours),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    val quickHourPresets = listOf(6.0, 7.0, 8.0, 8.5, 9.0, 10.0, 12.0)
                    val parsedStdHrsPreview = standardHoursText.trim().toDoubleOrNull()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickHourPresets.forEach { preset ->
                            val isSelected = parsedStdHrsPreview != null && kotlin.math.abs(parsedStdHrsPreview - preset) < 0.01
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    standardHoursText = if (preset % 1.0 == 0.0) preset.toLong().toString() else preset.toString()
                                },
                                label = { Text(DateHelper.formatHoursLabel(preset)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("std_hours_chip_${preset.toString().replace('.', '_')}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = standardHoursText,
                        onValueChange = { raw ->
                            val cleaned = raw.filter { it.isDigit() || it == '.' }
                            standardHoursText = if (cleaned.count { it == '.' } <= 1) cleaned.take(5) else cleaned.dropLast(1).take(5)
                        },
                        label = { Text("Standard Hours / Day (1–24)") },
                        placeholder = { Text("8") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("employee_std_hours_input")
                    )

                    Text(
                        text = stringResource(R.string.label_overtime_rate),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val multiplierPresets = listOf(1.0, 1.25, 1.5, 2.0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        multiplierPresets.forEach { mult ->
                            val isSelected = kotlin.math.abs(overtimeMultiplier - mult) < 0.01
                            FilterChip(
                                selected = isSelected,
                                onClick = { overtimeMultiplier = mult },
                                label = { Text("${DateHelper.formatMultiplier(mult)} OT") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("ot_multiplier_${mult.toString().replace('.', '_')}")
                            )
                        }
                    }

                    val previewHrsLabel = DateHelper.formatHoursLabel(
                        parsedStdHrsPreview?.coerceIn(1.0, 24.0) ?: Employee.DEFAULT_STANDARD_DAILY_HOURS
                    )
                    Text(
                        text = "Hours worked beyond $previewHrsLabel/day are auto-tracked as Overtime at ${DateHelper.formatMultiplier(overtimeMultiplier)} hourly rate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedTextField(
                value = email,
                onValueChange = { email = it.take(120) },
                label = { Text("Employee Gmail ID (for self-login)") },
                placeholder = { Text("e.g. rohan.verma@gmail.com") },
                supportingText = {
                    Text("Employee can sign in with this Gmail account to punch with live camera & GPS.")
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = null
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("employee_email_input")
            )

            SalaryBasisInputSection(
                salaryBasis = salaryBasis,
                onSalaryBasisChange = { salaryBasis = it },
                salaryText = salaryText,
                onSalaryTextChange = { salaryText = it },
                inputTestTag = "employee_salary_input",
                supportingHint = "Enter salary for 7, 15, or 30 days — daily, weekly, 15-day & monthly payroll auto-calculates."
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.take(24) },
                label = { Text("Phone (optional)") },
                placeholder = { Text("+91 98765 43210") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (existing != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Active on Daily Roll Call", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Inactive staff stay in reports but won't clutter Today",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        modifier = Modifier.testTag("employee_active_switch")
                    )
                }
            }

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
                if (existing != null) {
                    OutlinedButton(
                        onClick = { onRequestDelete(existing) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("delete_employee_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Button(
                    onClick = {
                        val normalizedEmail = DateHelper.normalizeEmail(email)
                        val trimmedSalary = salaryText.trim()
                        val parsedSalary = if (trimmedSalary.isEmpty()) null else trimmedSalary.toDoubleOrNull()
                        val parsedStdHours = standardHoursText.trim().toDoubleOrNull()
                        when {
                            fullName.trim().isEmpty() -> validationError = "Please enter the employee's full name."
                            employeeCode.trim().isEmpty() -> validationError = "Please enter an employee code."
                            role.trim().isEmpty() -> validationError = "Please enter a job role or designation."
                            shiftStart.trim().length < 4 || shiftEnd.trim().length < 4 ->
                                validationError = "Please enter valid shift hours (e.g. 09:00 and 18:00)."
                            parsedStdHours == null || parsedStdHours !in 1.0..24.0 ->
                                validationError = "Standard daily working hours must be between 1 and 24."
                            normalizedEmail != null && !DateHelper.isValidEmail(normalizedEmail) ->
                                validationError = "Please enter a valid Gmail / email address (e.g. name@gmail.com)."
                            trimmedSalary.isNotEmpty() && (parsedSalary == null || parsedSalary !in 0.0..100_000_000.0) ->
                                validationError = "Please enter a valid salary amount."
                            parsedSalary != null && salaryBasis.toMonthlyEquivalent(parsedSalary) > 100_000_000.0 ->
                                validationError = "Salary amount is too large."
                            else -> {
                                validationError = null
                                onSave(
                                    employeeCode.trim(),
                                    fullName.trim(),
                                    role.trim(),
                                    department,
                                    shiftStart.trim(),
                                    shiftEnd.trim(),
                                    normalizedEmail,
                                    phone.trim().ifBlank { null },
                                    salaryBasis,
                                    parsedSalary,
                                    parsedStdHours,
                                    overtimeMultiplier,
                                    active
                                )
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_employee_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (existing == null) stringResource(R.string.action_add_employee) else "Save Changes")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EmployeeHistorySheet(
    employee: Employee,
    monthKey: String,
    records: List<AttendanceRecord>,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DepartmentAvatar(
                    initials = employee.initials(),
                    department = employee.department,
                    size = 50.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(employee.fullName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${employee.employeeCode} • ${employee.role} (${employee.department})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!employee.email.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AlternateEmail,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = employee.email,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!employee.phone.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Phone,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = employee.phone,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp)) {
                    Text("Edit")
                }
            }

            val daysInMonth = DateHelper.daysInMonth(monthKey)
            val stdDailyMinutes = employee.resolvedStandardDailyMinutes()
            val totalOtMinutes = remember(records, stdDailyMinutes) {
                records.sumOf { it.overtimeMinutes(stdDailyMinutes) }
            }
            val perDay = employee.perDayRate(daysInMonth)
            val salaryBadge = employee.salarySummaryBadge()
            val semantic = LocalAttendanceColors.current
            if (perDay != null && salaryBadge != null) {
                val presentDays = records.count { it.parsedStatus() == AttendanceStatus.PRESENT }
                val lateDays = records.count { it.parsedStatus() == AttendanceStatus.LATE }
                val halfDays = records.count { it.parsedStatus() == AttendanceStatus.HALF_DAY }
                val paidDays = presentDays + lateDays + (halfDays * 0.5)
                val earned = perDay * paidDays
                val autoOtPay = (employee.overtimeHourlyRate(daysInMonth) ?: 0.0) * (totalOtMinutes / 60.0)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = semantic.presentContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Salary: $salaryBadge",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Paid ${DateHelper.formatDays(paidDays)} / $daysInMonth days • ${employee.standardHoursBadge()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (totalOtMinutes > 0L) {
                                Text(
                                    text = "Auto OT: ${DateHelper.formatDuration(totalOtMinutes)} (+${DateHelper.formatInr(autoOtPay)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = semantic.present
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Hisab Payable",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.present
                            )
                            Text(
                                text = DateHelper.formatInr(earned + autoOtPay),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = semantic.present
                            )
                        }
                    }
                }
            } else if (totalOtMinutes > 0L) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tracked Overtime (${employee.standardHoursBadge()})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "+${DateHelper.formatDuration(totalOtMinutes)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = "Attendance Log — ${DateHelper.formatDisplayMonth(monthKey)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (records.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No attendance records logged in ${DateHelper.formatDisplayMonth(monthKey)} yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(records, key = { it.id }) { rec ->
                        val selfieBitmap = remember(rec.checkInPhotoBase64) {
                            PhotoCodec.decodeBase64ToImageBitmap(rec.checkInPhotoBase64)
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (selfieBitmap != null) {
                                    Image(
                                        bitmap = selfieBitmap,
                                        contentDescription = stringResource(R.string.cd_selfie_photo),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val recOtMinutes = rec.overtimeMinutes(stdDailyMinutes)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = DateHelper.formatDisplayDate(rec.dateKey),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (recOtMinutes > 0L) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = semantic.presentContainer
                                            ) {
                                                Text(
                                                    text = "+${DateHelper.formatDuration(recOtMinutes)} OT",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = semantic.present,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    val sub = buildString {
                                        if (rec.checkInMinutes != null) {
                                            append("In ${DateHelper.formatMinutes12h(rec.checkInMinutes)}")
                                        }
                                        if (rec.checkOutMinutes != null) {
                                            append(" • Out ${DateHelper.formatMinutes12h(rec.checkOutMinutes)}")
                                        }
                                        val workedStr = DateHelper.formatDuration(rec.workedMinutes())
                                        if (workedStr.isNotBlank()) {
                                            append(" ($workedStr)")
                                        }
                                        if (!rec.note.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" — ")
                                            append(rec.note)
                                        }
                                    }
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!rec.checkInAddress.isNullOrBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                modifier = Modifier.size(12.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = rec.checkInAddress,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                StatusPill(status = rec.parsedStatus())
                            }
                        }
                    }
                }
            }
        }
    }
}
