package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.AttendanceRepository
import com.example.data.AttendanceStatus
import com.example.data.DateHelper
import com.example.data.Employee
import com.example.data.EmployeeLink
import com.example.data.OfficeSettings
import com.example.data.PaymentMode
import com.example.data.PayrollCycle
import com.example.data.PayrollPeriod
import com.example.data.PayrollRecord
import com.example.data.PayrollStatus
import com.example.data.EffectiveSubscriptionPlans
import com.example.data.PaymentLinkValidator
import com.example.data.SalaryBasis
import com.example.data.SubscriptionPlanConfig
import com.example.data.SubscriptionPlanTier
import com.example.data.UiState
import com.example.data.WorkspaceSubscription
import com.example.hardware.CapturedLocation
import com.example.hardware.LocationHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

enum class DailyFilter(val label: String) {
    ALL("All"),
    UNMARKED("Unmarked"),
    PRESENT("Present"),
    LATE("Late"),
    HALF_DAY("Half-Day"),
    ABSENT("Absent"),
    LEAVE("Leave")
}

data class DailySummary(
    val totalActive: Int = 0,
    val presentCount: Int = 0,
    val lateCount: Int = 0,
    val halfDayCount: Int = 0,
    val absentCount: Int = 0,
    val leaveCount: Int = 0,
    val unmarkedCount: Int = 0
) {
    val attendedCount: Int get() = presentCount + lateCount + halfDayCount
    val attendancePercent: Int
        get() = if (totalActive == 0) 0 else ((attendedCount * 100f) / totalActive).toInt()
}

data class DailyEmployeeRow(
    val employee: Employee,
    val record: AttendanceRecord?
)

data class EmployeeMonthlyReport(
    val employee: Employee,
    val presentDays: Int,
    val lateDays: Int,
    val halfDays: Int,
    val absentDays: Int,
    val leaveDays: Int,
    val totalWorkedMinutes: Long,
    val totalOvertimeMinutes: Long = 0L,
    val overtimeDaysCount: Int = 0,
    val daysInMonth: Int = 30
) {
    val totalMarkedDays: Int get() = presentDays + lateDays + halfDays + absentDays + leaveDays
    val paidDays: Double get() = presentDays + lateDays + (halfDays * 0.5)
    val unpaidDays: Double get() = absentDays + leaveDays + (halfDays * 0.5)

    val standardDailyHours: Double get() = employee.resolvedStandardDailyHours()
    val overtimeMultiplier: Double get() = employee.resolvedOvertimeMultiplier()
    val overtimeHours: Double get() = totalOvertimeMinutes / 60.0

    val monthlySalary: Double?
        get() = employee.resolvedMonthlySalary()

    val perDaySalary: Double?
        get() = employee.perDayRate(daysInMonth)

    val hourlySalary: Double?
        get() = employee.hourlyRate(daysInMonth)

    val overtimeHourlyRate: Double?
        get() = employee.overtimeHourlyRate(daysInMonth)

    val autoOvertimePay: Double
        get() = if (totalOvertimeMinutes > 0L) {
            (overtimeHourlyRate ?: 0.0) * overtimeHours
        } else {
            0.0
        }

    val earnedSalary: Double?
        get() = perDaySalary?.let { it * paidDays }

    val deductionAmount: Double?
        get() = perDaySalary?.let { it * unpaidDays }

    val attendanceScorePercent: Int
        get() {
            if (totalMarkedDays == 0) return 0
            val effective = presentDays + lateDays + (halfDays * 0.5f)
            return ((effective / totalMarkedDays) * 100f).toInt().coerceIn(0, 100)
        }
}

data class DailyChartPoint(
    val dateKey: String,
    val label: String,
    val presentCount: Int,
    val lateOrHalfCount: Int,
    val absentOrLeaveCount: Int
) {
    val total: Int get() = presentCount + lateOrHalfCount + absentOrLeaveCount
}

data class MonthlyOverview(
    val daysInMonth: Int = 30,
    val totalRecords: Int = 0,
    val presentCount: Int = 0,
    val lateCount: Int = 0,
    val halfDayCount: Int = 0,
    val absentCount: Int = 0,
    val leaveCount: Int = 0,
    val averageAttendancePercent: Int = 0,
    val totalBaseSalary: Double = 0.0,
    val totalPayableSalary: Double = 0.0,
    val totalDeductionAmount: Double = 0.0,
    val totalOvertimeMinutes: Long = 0L,
    val totalAutoOvertimePay: Double = 0.0,
    val employeesWithSalaryCount: Int = 0,
    val chartPoints: List<DailyChartPoint> = emptyList(),
    val employeeReports: List<EmployeeMonthlyReport> = emptyList()
)

enum class PayrollFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    PAID("Paid"),
    NO_SALARY("No Salary")
}

data class EmployeePayrollItem(
    val report: EmployeeMonthlyReport,
    val savedRecord: PayrollRecord?
) {
    val employee: Employee get() = report.employee
    val isPaid: Boolean get() = savedRecord?.parsedStatus() == PayrollStatus.PAID
    val hasSalary: Boolean get() = (savedRecord?.monthlySalary ?: report.monthlySalary ?: 0.0) > 0.0

    val baseSalary: Double
        get() = if (isPaid && savedRecord != null) savedRecord.monthlySalary else (report.monthlySalary ?: 0.0)

    val attendanceEarned: Double
        get() = if (isPaid && savedRecord != null) savedRecord.attendanceEarned else (report.earnedSalary ?: 0.0)

    val overtimeMinutes: Long get() = report.totalOvertimeMinutes
    val overtimeDaysCount: Int get() = report.overtimeDaysCount
    val autoOvertimePay: Double get() = report.autoOvertimePay.roundToLong().toDouble()
    val isAutoOvertimeApplied: Boolean get() = savedRecord == null && autoOvertimePay > 0.0

    val overtimeBonus: Double
        get() = savedRecord?.overtimeBonus ?: autoOvertimePay

    val advanceDeduction: Double get() = savedRecord?.advanceDeduction ?: 0.0

    val netPayable: Double
        get() = if (isPaid && savedRecord != null) {
            savedRecord.netPayable
        } else {
            (attendanceEarned + overtimeBonus - advanceDeduction).coerceAtLeast(0.0)
        }

    val paymentMode: PaymentMode? get() = savedRecord?.parsedPaymentMode()
    val paidDateKey: String? get() = savedRecord?.paidDateKey
    val note: String? get() = savedRecord?.note

    fun perDayRate(daysInReferenceMonth: Int): Double {
        if (isPaid && savedRecord != null && savedRecord.paidDays > 0.0) {
            return savedRecord.attendanceEarned / savedRecord.paidDays
        }
        return employee.perDayRate(daysInReferenceMonth)
            ?: (baseSalary / daysInReferenceMonth.coerceAtLeast(28))
    }
}

data class PayrollDashboardSummary(
    val period: PayrollPeriod = DateHelper.currentPayrollPeriod(PayrollCycle.MONTHLY),
    val totalNetPayable: Double = 0.0,
    val totalPaidAmount: Double = 0.0,
    val totalPendingAmount: Double = 0.0,
    val totalOvertimeMinutes: Long = 0L,
    val totalAutoOvertimePay: Double = 0.0,
    val paidStaffCount: Int = 0,
    val pendingStaffCount: Int = 0,
    val noSalaryStaffCount: Int = 0,
    val items: List<EmployeePayrollItem> = emptyList()
) {
    val monthKey: String get() = period.monthKey
    val periodDays: Int get() = period.periodDays
    val daysInMonth: Int get() = period.daysInReferenceMonth
    val totalEligibleCount: Int get() = paidStaffCount + pendingStaffCount
    val paidProgress: Float
        get() = if (totalEligibleCount == 0) 0f else (paidStaffCount.toFloat() / totalEligibleCount).coerceIn(0f, 1f)
}

@OptIn(ExperimentalCoroutinesApi::class)
class AttendanceViewModel(
    private val repository: AttendanceRepository,
    private val currentUserId: String,
    val currentUserEmail: String?
) : ViewModel() {

    private val normalizedUserEmail: String? = DateHelper.normalizeEmail(currentUserEmail)
    val isAppOwner: Boolean = PaymentLinkValidator.isAppOwnerEmail(currentUserEmail)

    private val _selectedDateKey = MutableStateFlow(DateHelper.todayDateKey())
    val selectedDateKey: StateFlow<String> = _selectedDateKey.asStateFlow()

    private val _selectedMonthKey = MutableStateFlow(DateHelper.todayMonthKey())
    val selectedMonthKey: StateFlow<String> = _selectedMonthKey.asStateFlow()

    private val _selectedPayrollPeriod = MutableStateFlow(
        DateHelper.currentPayrollPeriod(PayrollCycle.MONTHLY)
    )
    val selectedPayrollPeriod: StateFlow<PayrollPeriod> = _selectedPayrollPeriod.asStateFlow()

    private val _dailyFilter = MutableStateFlow(DailyFilter.ALL)
    val dailyFilter: StateFlow<DailyFilter> = _dailyFilter.asStateFlow()

    private val _staffSearchQuery = MutableStateFlow("")
    val staffSearchQuery: StateFlow<String> = _staffSearchQuery.asStateFlow()

    private val _selectedDepartment = MutableStateFlow("All")
    val selectedDepartment: StateFlow<String> = _selectedDepartment.asStateFlow()

    private val _selectedEmployeeLinkId = MutableStateFlow<String?>(null)

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val retryTrigger = MutableStateFlow(0)

    val employeesState: StateFlow<UiState<List<Employee>>> = retryTrigger
        .flatMapLatest {
            repository.observeEmployees(currentUserId)
                .map<List<Employee>, UiState<List<Employee>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing employees", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load employees"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val officeSettingsState: StateFlow<UiState<OfficeSettings?>> = retryTrigger
        .flatMapLatest {
            repository.observeOfficeSettings(currentUserId)
                .map<OfficeSettings?, UiState<OfficeSettings?>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing office settings", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load office settings"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val globalSubscriptionPlanState: StateFlow<SubscriptionPlanConfig?> = retryTrigger
        .flatMapLatest {
            repository.observeGlobalSubscriptionPlanConfig()
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing global subscription plans", root)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    private val workspaceSubscriptionState: StateFlow<WorkspaceSubscription?> = retryTrigger
        .flatMapLatest {
            repository.observeWorkspaceSubscription(currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing workspace subscription", root)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val effectiveSubscriptionPlans: StateFlow<EffectiveSubscriptionPlans> = combine(
        globalSubscriptionPlanState,
        workspaceSubscriptionState
    ) { globalConfig, workspaceSub ->
        EffectiveSubscriptionPlans.merge(globalConfig, workspaceSub)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = EffectiveSubscriptionPlans()
    )

    val myEmployeeLinksState: StateFlow<UiState<List<EmployeeLink>>> = retryTrigger
        .flatMapLatest {
            val email = normalizedUserEmail
            if (email == null) {
                flowOf<UiState<List<EmployeeLink>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMyEmployeeLinks(email)
                    .map<List<EmployeeLink>, UiState<List<EmployeeLink>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = unwrapFirestoreErrorOrRethrow(error)
                        Log.w(TAG, "Error observing employee links", root)
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load employee profile"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val activeEmployeeLink: StateFlow<EmployeeLink?> = combine(
        myEmployeeLinksState,
        _selectedEmployeeLinkId
    ) { state, selectedId ->
        val links = (state as? UiState.Success)?.data.orEmpty()
        links.firstOrNull { it.id == selectedId } ?: links.firstOrNull()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val myEmployeeAttendanceState: StateFlow<UiState<List<AttendanceRecord>>> = combine(
        activeEmployeeLink,
        retryTrigger
    ) { link, _ -> link }
        .flatMapLatest { link ->
            val email = normalizedUserEmail
            if (link == null || email == null) {
                flowOf<UiState<List<AttendanceRecord>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMyEmployeeAttendance(link.managerId, email)
                    .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = unwrapFirestoreErrorOrRethrow(error)
                        Log.w(TAG, "Error observing self attendance", root)
                        emit(UiState.Error(root.localizedMessage ?: "Failed to load your attendance"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val dailyRecordsState: StateFlow<UiState<List<AttendanceRecord>>> = combine(
        _selectedDateKey,
        retryTrigger
    ) { dateKey, _ -> dateKey }
        .flatMapLatest { dateKey ->
            repository.observeAttendanceForDate(currentUserId, dateKey)
                .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing daily attendance", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load daily attendance"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val monthlyRecordsState: StateFlow<UiState<List<AttendanceRecord>>> = combine(
        _selectedMonthKey,
        retryTrigger
    ) { monthKey, _ -> monthKey }
        .flatMapLatest { monthKey ->
            repository.observeAttendanceForMonth(currentUserId, monthKey)
                .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing monthly attendance", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load monthly reports"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val payrollAttendanceState: StateFlow<UiState<List<AttendanceRecord>>> = combine(
        _selectedPayrollPeriod,
        retryTrigger
    ) { period, _ -> period }
        .flatMapLatest { period ->
            repository.observeAttendanceForDateRange(
                userId = currentUserId,
                startDateKey = period.startDateKey,
                endDateKey = period.endDateKey
            )
                .map<List<AttendanceRecord>, UiState<List<AttendanceRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing payroll attendance range", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load attendance for payroll period"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val periodPayrollsState: StateFlow<UiState<List<PayrollRecord>>> = combine(
        _selectedPayrollPeriod,
        retryTrigger
    ) { period, _ -> period }
        .flatMapLatest { period ->
            repository.observePayrollsForPeriod(currentUserId, period)
                .map<List<PayrollRecord>, UiState<List<PayrollRecord>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreErrorOrRethrow(error)
                    Log.w(TAG, "Error observing period payrolls", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load payroll records"))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    /**
     * Unified personal punch history for the Main Dashboard:
     * Uses the active linked employee workspace records when linked, or falls back
     * to the signed-in user's own 'self' / matching-email records in their workspace.
     */
    val myDashboardRecords: StateFlow<List<AttendanceRecord>> = combine(
        activeEmployeeLink,
        myEmployeeAttendanceState,
        monthlyRecordsState
    ) { link, linkedState, ownMonthState ->
        val linkedRecords = (linkedState as? UiState.Success)?.data.orEmpty()
        val ownRecords = (ownMonthState as? UiState.Success)?.data.orEmpty().filter { rec ->
            rec.employeeId == "self" ||
                (normalizedUserEmail != null && rec.employeeEmail == normalizedUserEmail)
        }
        if (link != null && linkedRecords.isNotEmpty()) {
            linkedRecords
        } else if (ownRecords.isNotEmpty()) {
            ownRecords
        } else {
            linkedRecords
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val dailySummary: StateFlow<DailySummary> = combine(
        employeesState,
        dailyRecordsState
    ) { empState, recState ->
        val activeEmployees = (empState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
        val recordsByEmp = (recState as? UiState.Success)?.data?.associateBy { it.employeeId } ?: emptyMap()
        var present = 0
        var late = 0
        var halfDay = 0
        var absent = 0
        var leave = 0
        var unmarked = 0
        for (emp in activeEmployees) {
            val rec = recordsByEmp[emp.id]
            if (rec == null) {
                unmarked++
            } else {
                when (rec.parsedStatus()) {
                    AttendanceStatus.PRESENT -> present++
                    AttendanceStatus.LATE -> late++
                    AttendanceStatus.HALF_DAY -> halfDay++
                    AttendanceStatus.ABSENT -> absent++
                    AttendanceStatus.LEAVE -> leave++
                }
            }
        }
        DailySummary(
            totalActive = activeEmployees.size,
            presentCount = present,
            lateCount = late,
            halfDayCount = halfDay,
            absentCount = absent,
            leaveCount = leave,
            unmarkedCount = unmarked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DailySummary()
    )

    val filteredDailyRows: StateFlow<List<DailyEmployeeRow>> = combine(
        employeesState,
        dailyRecordsState,
        _dailyFilter
    ) { empState, recState, filter ->
        val activeEmployees = (empState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
        val recordsByEmp = (recState as? UiState.Success)?.data?.associateBy { it.employeeId } ?: emptyMap()
        val rows = activeEmployees.map { emp -> DailyEmployeeRow(emp, recordsByEmp[emp.id]) }
        when (filter) {
            DailyFilter.ALL -> rows
            DailyFilter.UNMARKED -> rows.filter { it.record == null }
            DailyFilter.PRESENT -> rows.filter { it.record?.parsedStatus() == AttendanceStatus.PRESENT }
            DailyFilter.LATE -> rows.filter { it.record?.parsedStatus() == AttendanceStatus.LATE }
            DailyFilter.HALF_DAY -> rows.filter { it.record?.parsedStatus() == AttendanceStatus.HALF_DAY }
            DailyFilter.ABSENT -> rows.filter { it.record?.parsedStatus() == AttendanceStatus.ABSENT }
            DailyFilter.LEAVE -> rows.filter { it.record?.parsedStatus() == AttendanceStatus.LEAVE }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val monthlyOverview: StateFlow<MonthlyOverview> = combine(
        employeesState,
        monthlyRecordsState,
        _selectedMonthKey
    ) { empState, monthState, monthKey ->
        val employees = (empState as? UiState.Success)?.data ?: emptyList()
        val records = (monthState as? UiState.Success)?.data ?: emptyList()
        val daysInMonth = DateHelper.daysInMonth(monthKey)

        val present = records.count { it.parsedStatus() == AttendanceStatus.PRESENT }
        val late = records.count { it.parsedStatus() == AttendanceStatus.LATE }
        val half = records.count { it.parsedStatus() == AttendanceStatus.HALF_DAY }
        val absent = records.count { it.parsedStatus() == AttendanceStatus.ABSENT }
        val leave = records.count { it.parsedStatus() == AttendanceStatus.LEAVE }

        val effectiveTotal = present + late + (half * 0.5f)
        val avgPercent = if (records.isEmpty()) 0 else ((effectiveTotal / records.size) * 100f).toInt().coerceIn(0, 100)

        val recordsByDate = records.groupBy { it.dateKey }
        val sortedDates = recordsByDate.keys.sorted().takeLast(7)
        val chartPoints = sortedDates.map { dateKey ->
            val dayRecs = recordsByDate[dateKey].orEmpty()
            DailyChartPoint(
                dateKey = dateKey,
                label = dateKey.takeLast(2),
                presentCount = dayRecs.count { it.parsedStatus() == AttendanceStatus.PRESENT },
                lateOrHalfCount = dayRecs.count {
                    val s = it.parsedStatus()
                    s == AttendanceStatus.LATE || s == AttendanceStatus.HALF_DAY
                },
                absentOrLeaveCount = dayRecs.count {
                    val s = it.parsedStatus()
                    s == AttendanceStatus.ABSENT || s == AttendanceStatus.LEAVE
                }
            )
        }

        val recordsByEmp = records.groupBy { it.employeeId }
        val empReports = employees.map { emp ->
            val empRecs = recordsByEmp[emp.id].orEmpty()
            val stdDailyMinutes = emp.resolvedStandardDailyMinutes()
            var otMinutesSum = 0L
            var otDays = 0
            empRecs.forEach { rec ->
                val ot = rec.overtimeMinutes(stdDailyMinutes)
                if (ot > 0L) {
                    otMinutesSum += ot
                    otDays += 1
                }
            }
            EmployeeMonthlyReport(
                employee = emp,
                presentDays = empRecs.count { it.parsedStatus() == AttendanceStatus.PRESENT },
                lateDays = empRecs.count { it.parsedStatus() == AttendanceStatus.LATE },
                halfDays = empRecs.count { it.parsedStatus() == AttendanceStatus.HALF_DAY },
                absentDays = empRecs.count { it.parsedStatus() == AttendanceStatus.ABSENT },
                leaveDays = empRecs.count { it.parsedStatus() == AttendanceStatus.LEAVE },
                totalWorkedMinutes = empRecs.sumOf { it.workedMinutes() ?: 0L },
                totalOvertimeMinutes = otMinutesSum,
                overtimeDaysCount = otDays,
                daysInMonth = daysInMonth
            )
        }.sortedWith(
            compareByDescending<EmployeeMonthlyReport> { (it.earnedSalary ?: -1.0) + it.autoOvertimePay }
                .thenByDescending { it.totalMarkedDays }
        )

        val totalBaseSalary = empReports.sumOf { it.monthlySalary ?: 0.0 }
        val totalAutoOvertimePay = empReports.sumOf { it.autoOvertimePay }
        val totalPayableSalary = empReports.sumOf { (it.earnedSalary ?: 0.0) + it.autoOvertimePay }
        val totalDeductionAmount = empReports.sumOf { it.deductionAmount ?: 0.0 }
        val totalOvertimeMinutes = empReports.sumOf { it.totalOvertimeMinutes }
        val withSalaryCount = empReports.count { it.monthlySalary != null }

        MonthlyOverview(
            daysInMonth = daysInMonth,
            totalRecords = records.size,
            presentCount = present,
            lateCount = late,
            halfDayCount = half,
            absentCount = absent,
            leaveCount = leave,
            averageAttendancePercent = avgPercent,
            totalBaseSalary = totalBaseSalary,
            totalPayableSalary = totalPayableSalary,
            totalDeductionAmount = totalDeductionAmount,
            totalOvertimeMinutes = totalOvertimeMinutes,
            totalAutoOvertimePay = totalAutoOvertimePay,
            employeesWithSalaryCount = withSalaryCount,
            chartPoints = chartPoints,
            employeeReports = empReports
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = MonthlyOverview()
    )

    val payrollDashboard: StateFlow<PayrollDashboardSummary> = combine(
        employeesState,
        payrollAttendanceState,
        periodPayrollsState,
        _selectedPayrollPeriod
    ) { empState, attState, payrollState, period ->
        val employees = (empState as? UiState.Success)?.data ?: emptyList()
        val records = (attState as? UiState.Success)?.data ?: emptyList()
        val savedByEmp = (payrollState as? UiState.Success)?.data
            ?.associateBy { it.employeeId }
            ?: emptyMap()

        val recordsByEmp = records.groupBy { it.employeeId }
        val items = employees.map { emp ->
            val empRecs = recordsByEmp[emp.id].orEmpty()
            val stdDailyMinutes = emp.resolvedStandardDailyMinutes()
            var otMinutesSum = 0L
            var otDays = 0
            empRecs.forEach { rec ->
                val ot = rec.overtimeMinutes(stdDailyMinutes)
                if (ot > 0L) {
                    otMinutesSum += ot
                    otDays += 1
                }
            }
            val report = EmployeeMonthlyReport(
                employee = emp,
                presentDays = empRecs.count { it.parsedStatus() == AttendanceStatus.PRESENT },
                lateDays = empRecs.count { it.parsedStatus() == AttendanceStatus.LATE },
                halfDays = empRecs.count { it.parsedStatus() == AttendanceStatus.HALF_DAY },
                absentDays = empRecs.count { it.parsedStatus() == AttendanceStatus.ABSENT },
                leaveDays = empRecs.count { it.parsedStatus() == AttendanceStatus.LEAVE },
                totalWorkedMinutes = empRecs.sumOf { it.workedMinutes() ?: 0L },
                totalOvertimeMinutes = otMinutesSum,
                overtimeDaysCount = otDays,
                daysInMonth = period.daysInReferenceMonth
            )
            EmployeePayrollItem(
                report = report,
                savedRecord = savedByEmp[emp.id]
            )
        }.sortedWith(
            compareBy<EmployeePayrollItem> {
                when {
                    it.hasSalary && !it.isPaid -> 0 // Pending with salary first
                    it.isPaid -> 1                  // Paid second
                    else -> 2                       // Missing salary last
                }
            }.thenByDescending { it.netPayable }
        )

        val paidItems = items.filter { it.isPaid }
        val pendingItems = items.filter { it.hasSalary && !it.isPaid }
        val noSalaryItems = items.filter { !it.hasSalary && !it.isPaid }

        val paidTotal = paidItems.sumOf { it.netPayable }
        val pendingTotal = pendingItems.sumOf { it.netPayable }
        val totalOtMinutes = items.sumOf { it.overtimeMinutes }
        val totalAutoOtPay = items.sumOf { it.autoOvertimePay }

        PayrollDashboardSummary(
            period = period,
            totalNetPayable = paidTotal + pendingTotal,
            totalPaidAmount = paidTotal,
            totalPendingAmount = pendingTotal,
            totalOvertimeMinutes = totalOtMinutes,
            totalAutoOvertimePay = totalAutoOtPay,
            paidStaffCount = paidItems.size,
            pendingStaffCount = pendingItems.size,
            noSalaryStaffCount = noSalaryItems.size,
            items = items
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = PayrollDashboardSummary()
    )

    private fun unwrapFirestoreErrorOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    fun selectEmployeeLink(linkId: String) {
        _selectedEmployeeLinkId.value = linkId
    }

    fun selectDate(dateKey: String) {
        if (DateHelper.isValidDateKey(dateKey)) {
            _selectedDateKey.value = dateKey
            val month = DateHelper.monthKeyFromDateKey(dateKey)
            if (_selectedMonthKey.value != month) {
                _selectedMonthKey.value = month
            }
        }
    }

    fun shiftDate(daysDelta: Int) {
        selectDate(DateHelper.shiftDateKey(_selectedDateKey.value, daysDelta))
    }

    fun jumpToToday() {
        selectDate(DateHelper.todayDateKey())
    }

    fun shiftMonth(monthsDelta: Int) {
        _selectedMonthKey.value = DateHelper.shiftMonthKey(_selectedMonthKey.value, monthsDelta)
    }

    fun selectPayrollCycle(cycle: PayrollCycle) {
        if (_selectedPayrollPeriod.value.cycle != cycle) {
            _selectedPayrollPeriod.value = DateHelper.currentPayrollPeriod(cycle)
        }
    }

    fun shiftPayrollPeriod(delta: Int) {
        _selectedPayrollPeriod.value = DateHelper.shiftPayrollPeriod(_selectedPayrollPeriod.value, delta)
    }

    fun jumpToCurrentPayrollPeriod() {
        val currentCycle = _selectedPayrollPeriod.value.cycle
        _selectedPayrollPeriod.value = DateHelper.currentPayrollPeriod(currentCycle)
    }

    fun setDailyFilter(filter: DailyFilter) {
        _dailyFilter.value = filter
    }

    fun setStaffSearchQuery(query: String) {
        _staffSearchQuery.value = query
    }

    fun setSelectedDepartment(department: String) {
        _selectedDepartment.value = department
    }

    fun retryStreams() {
        retryTrigger.value += 1
    }

    fun notifyMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun suggestedNextEmployeeCode(): String {
        val current = (employeesState.value as? UiState.Success)?.data ?: emptyList()
        return "EMP-%03d".format(current.size + 1)
    }

    fun saveOfficeSettings(
        workspaceName: String,
        officeLabel: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Long,
        requireWithinRadius: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val existing = (officeSettingsState.value as? UiState.Success)?.data
        val employees = (employeesState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveOfficeSettings(
                workspaceName = workspaceName,
                officeLabel = officeLabel,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                requireWithinRadius = requireWithinRadius,
                existingSettings = existing,
                employees = employees
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Office location & geofence saved")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save office location")
            }
        }
    }

    fun saveSubscriptionPlanConfig(
        merchantName: String,
        monthlyPrice: Double,
        quarterlyPrice: Double,
        yearlyPrice: Double,
        defaultPaymentLink: String?,
        monthlyPaymentLink: String?,
        quarterlyPaymentLink: String?,
        yearlyPaymentLink: String?,
        upiId: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.saveSubscriptionPlanConfig(
                isAppOwner = isAppOwner,
                merchantName = merchantName,
                monthlyPrice = monthlyPrice,
                quarterlyPrice = quarterlyPrice,
                yearlyPrice = yearlyPrice,
                defaultPaymentLink = defaultPaymentLink,
                monthlyPaymentLink = monthlyPaymentLink,
                quarterlyPaymentLink = quarterlyPaymentLink,
                yearlyPaymentLink = yearlyPaymentLink,
                upiId = upiId
            )
            _isSaving.value = false
            result.onSuccess { publishedGlobally ->
                val msg = if (publishedGlobally) {
                    "Plans & Payment Link saved live for all StaffCheck users"
                } else {
                    "Plans & Payment Link saved to your workspace"
                }
                _snackbarMessages.tryEmit(msg)
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save payment link settings")
            }
        }
    }

    fun startSevenDayFreeDemo(onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.activateFreeSevenDayDemo()
            _isSaving.value = false
            result.onSuccess { expiresDateKey ->
                _snackbarMessages.tryEmit(
                    "7-Day Free Demo activated! Valid till ${DateHelper.formatDisplayDate(expiresDateKey)}"
                )
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not start 7-Day Free Demo")
            }
        }
    }

    fun submitSubscriptionPayment(
        planTier: SubscriptionPlanTier,
        paidAmount: Double,
        paymentReference: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.submitWorkspacePaymentReference(
                planTier = planTier,
                paidAmount = paidAmount,
                paymentReference = paymentReference
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit(
                    "Payment reference saved for ${planTier.displayName}"
                )
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save payment reference")
            }
        }
    }

    fun addEmployee(
        employeeCode: String,
        fullName: String,
        role: String,
        department: String,
        shiftStart: String,
        shiftEnd: String,
        email: String?,
        phone: String?,
        monthlySalary: Double?,
        salaryBasis: SalaryBasis = SalaryBasis.MONTHLY_30,
        salaryAmount: Double? = monthlySalary,
        standardDailyHours: Double? = null,
        overtimeRateMultiplier: Double? = null,
        onSuccess: () -> Unit = {}
    ) {
        val settings = (officeSettingsState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addEmployee(
                employeeCode = employeeCode,
                fullName = fullName,
                role = role,
                department = department,
                shiftStart = shiftStart,
                shiftEnd = shiftEnd,
                email = email,
                phone = phone,
                monthlySalary = monthlySalary,
                salaryBasis = salaryBasis,
                salaryAmount = salaryAmount,
                standardDailyHours = standardDailyHours,
                overtimeRateMultiplier = overtimeRateMultiplier,
                officeSettings = settings
            )
            _isSaving.value = false
            result.onSuccess {
                val msg = if (!email.isNullOrBlank()) {
                    "${fullName.trim()} added — can now sign in with Gmail"
                } else {
                    "${fullName.trim()} added to roster"
                }
                _snackbarMessages.tryEmit(msg)
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to add employee")
            }
        }
    }

    fun updateEmployee(
        employeeId: String,
        employeeCode: String,
        fullName: String,
        role: String,
        department: String,
        shiftStart: String,
        shiftEnd: String,
        email: String?,
        phone: String?,
        monthlySalary: Double?,
        salaryBasis: SalaryBasis = SalaryBasis.MONTHLY_30,
        salaryAmount: Double? = monthlySalary,
        standardDailyHours: Double? = null,
        overtimeRateMultiplier: Double? = null,
        active: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val settings = (officeSettingsState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.updateEmployee(
                employeeId = employeeId,
                employeeCode = employeeCode,
                fullName = fullName,
                role = role,
                department = department,
                shiftStart = shiftStart,
                shiftEnd = shiftEnd,
                email = email,
                phone = phone,
                monthlySalary = monthlySalary,
                salaryBasis = salaryBasis,
                salaryAmount = salaryAmount,
                standardDailyHours = standardDailyHours,
                overtimeRateMultiplier = overtimeRateMultiplier,
                active = active,
                officeSettings = settings
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("${fullName.trim()} updated")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to update employee")
            }
        }
    }

    fun updateEmployeeSalary(
        employee: Employee,
        salaryBasis: SalaryBasis,
        salaryAmount: Double?,
        onSuccess: () -> Unit = {}
    ) {
        val monthlyEquivalent = salaryAmount?.takeIf { it > 0.0 }?.let { salaryBasis.toMonthlyEquivalent(it) }
        updateEmployee(
            employeeId = employee.id,
            employeeCode = employee.employeeCode,
            fullName = employee.fullName,
            role = employee.role,
            department = employee.department,
            shiftStart = employee.shiftStart,
            shiftEnd = employee.shiftEnd,
            email = employee.email,
            phone = employee.phone,
            monthlySalary = monthlyEquivalent,
            salaryBasis = salaryBasis,
            salaryAmount = salaryAmount,
            standardDailyHours = employee.standardDailyHours,
            overtimeRateMultiplier = employee.overtimeRateMultiplier,
            active = employee.active,
            onSuccess = onSuccess
        )
    }

    fun savePayrollSlip(
        item: EmployeePayrollItem,
        updatedSalaryBasis: SalaryBasis? = null,
        updatedSalaryAmount: Double? = null,
        overtimeBonus: Double,
        advanceDeduction: Double,
        status: PayrollStatus,
        paymentMode: PaymentMode?,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        val period = _selectedPayrollPeriod.value
        val settings = (officeSettingsState.value as? UiState.Success)?.data
        viewModelScope.launch {
            _isSaving.value = true
            val employee = item.employee
            val effectiveBasis = updatedSalaryBasis ?: employee.resolvedSalaryBasis()
            val effectiveAmount = updatedSalaryAmount ?: employee.resolvedSalaryAmount()
            val finalBaseSalary = if (effectiveAmount != null && effectiveAmount > 0.0) {
                effectiveBasis.toMonthlyEquivalent(effectiveAmount)
            } else {
                item.baseSalary
            }

            // Keep employee profile salary basis & amount in sync if admin edited them from Payroll
            if (updatedSalaryAmount != null &&
                (updatedSalaryAmount != employee.salaryAmount || effectiveBasis != employee.resolvedSalaryBasis())
            ) {
                repository.updateEmployee(
                    employeeId = employee.id,
                    employeeCode = employee.employeeCode,
                    fullName = employee.fullName,
                    role = employee.role,
                    department = employee.department,
                    shiftStart = employee.shiftStart,
                    shiftEnd = employee.shiftEnd,
                    email = employee.email,
                    phone = employee.phone,
                    monthlySalary = finalBaseSalary,
                    salaryBasis = effectiveBasis,
                    salaryAmount = updatedSalaryAmount,
                    standardDailyHours = employee.standardDailyHours,
                    overtimeRateMultiplier = employee.overtimeRateMultiplier,
                    active = employee.active,
                    officeSettings = settings
                )
            }

            val perDayRate = if (effectiveAmount != null && effectiveAmount > 0.0) {
                effectiveBasis.toPerDayRate(effectiveAmount)
            } else {
                item.perDayRate(period.daysInReferenceMonth)
            }
            val attendanceEarned = perDayRate * item.report.paidDays

            val result = repository.savePayrollRecord(
                employee = employee,
                period = period,
                monthlySalary = finalBaseSalary,
                paidDays = item.report.paidDays,
                unpaidDays = item.report.unpaidDays,
                attendanceEarned = attendanceEarned,
                overtimeBonus = overtimeBonus,
                advanceDeduction = advanceDeduction,
                status = status,
                paymentMode = paymentMode,
                paidDateKey = if (status == PayrollStatus.PAID) {
                    item.savedRecord?.paidDateKey ?: DateHelper.todayDateKey()
                } else {
                    null
                },
                note = note,
                existingRecord = item.savedRecord
            )
            _isSaving.value = false
            result.onSuccess {
                val msg = if (status == PayrollStatus.PAID) {
                    "${employee.fullName} marked PAID (${period.cycle.label} • ${paymentMode?.label ?: "UPI"})"
                } else {
                    "${period.cycle.label} payroll saved for ${employee.fullName}"
                }
                _snackbarMessages.tryEmit(msg)
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save payroll slip")
            }
        }
    }

    fun markPayrollPaidQuick(
        item: EmployeePayrollItem,
        paymentMode: PaymentMode = PaymentMode.UPI
    ) {
        savePayrollSlip(
            item = item,
            updatedSalaryBasis = null,
            updatedSalaryAmount = null,
            overtimeBonus = item.overtimeBonus,
            advanceDeduction = item.advanceDeduction,
            status = PayrollStatus.PAID,
            paymentMode = paymentMode,
            note = item.note
        )
    }

    fun markAllPendingPayrollsPaid(
        paymentMode: PaymentMode,
        onComplete: () -> Unit = {}
    ) {
        val summary = payrollDashboard.value
        val pendingItems = summary.items.filter { it.hasSalary && !it.isPaid }
        if (pendingItems.isEmpty()) {
            _snackbarMessages.tryEmit("No pending staff payrolls to settle.")
            onComplete()
            return
        }
        val period = _selectedPayrollPeriod.value
        val todayKey = DateHelper.todayDateKey()
        viewModelScope.launch {
            _isSaving.value = true
            var settledCount = 0
            for (item in pendingItems) {
                val res = repository.savePayrollRecord(
                    employee = item.employee,
                    period = period,
                    monthlySalary = item.baseSalary,
                    paidDays = item.report.paidDays,
                    unpaidDays = item.report.unpaidDays,
                    attendanceEarned = item.attendanceEarned,
                    overtimeBonus = item.overtimeBonus,
                    advanceDeduction = item.advanceDeduction,
                    status = PayrollStatus.PAID,
                    paymentMode = paymentMode,
                    paidDateKey = todayKey,
                    note = item.note,
                    existingRecord = item.savedRecord
                )
                if (res.isSuccess) settledCount++
            }
            _isSaving.value = false
            _snackbarMessages.tryEmit("Marked $settledCount staff as PAID (${period.cycle.label} • ${paymentMode.label})")
            onComplete()
        }
    }

    fun deletePayrollSlip(payrollId: String, employeeName: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deletePayrollRecord(payrollId)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Payroll slip reset for $employeeName")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to reset payroll slip")
            }
        }
    }

    fun deleteEmployee(employee: Employee, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteEmployee(employee.id)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("${employee.fullName} removed")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to delete employee")
            }
        }
    }

    fun quickMarkStatus(
        employee: Employee,
        status: AttendanceStatus,
        existingRecord: AttendanceRecord?
    ) {
        viewModelScope.launch {
            val shouldHaveCheckIn = status == AttendanceStatus.PRESENT ||
                status == AttendanceStatus.LATE ||
                status == AttendanceStatus.HALF_DAY
            val checkIn = when {
                !shouldHaveCheckIn -> null
                existingRecord?.checkInMinutes != null -> existingRecord.checkInMinutes
                else -> DateHelper.currentMinutesOfDay()
            }
            val checkOut = if (shouldHaveCheckIn) existingRecord?.checkOutMinutes else null

            val result = repository.upsertAttendance(
                workspaceManagerId = currentUserId,
                employee = employee,
                dateKey = _selectedDateKey.value,
                status = status,
                checkInMinutes = checkIn,
                checkOutMinutes = checkOut,
                note = existingRecord?.note,
                existingRecord = existingRecord,
                markedByRole = "MANAGER"
            )
            result.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not save attendance")
            }
        }
    }

    fun quickCheckOut(record: AttendanceRecord) {
        viewModelScope.launch {
            val nowMinutes = DateHelper.currentMinutesOfDay()
            val result = repository.quickCheckOut(
                workspaceManagerId = currentUserId,
                recordId = record.id,
                checkOutMinutes = nowMinutes
            )
            result.onSuccess {
                _snackbarMessages.tryEmit(
                    "${record.employeeName} checked out at ${DateHelper.formatMinutes12h(nowMinutes)}"
                )
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Check-out failed")
            }
        }
    }

    fun submitCameraLocationCheckIn(
        workspaceManagerId: String,
        employee: Employee,
        dateKey: String,
        status: AttendanceStatus,
        location: CapturedLocation?,
        officeLatitude: Double?,
        officeLongitude: Double?,
        officeRadiusMeters: Long?,
        photoBase64: String?,
        note: String?,
        existingRecord: AttendanceRecord?,
        markedByRole: String,
        onSuccess: () -> Unit = {}
    ) {
        val nowMinutes = DateHelper.currentMinutesOfDay()
        val distanceMeters = if (location != null && officeLatitude != null && officeLongitude != null) {
            LocationHelper.distanceMetersBetween(
                location.latitude,
                location.longitude,
                officeLatitude,
                officeLongitude
            )
        } else null
        val withinRadius = if (distanceMeters != null && officeRadiusMeters != null && officeRadiusMeters >= 50L) {
            distanceMeters <= officeRadiusMeters
        } else null

        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.upsertAttendance(
                workspaceManagerId = workspaceManagerId,
                employee = employee,
                dateKey = dateKey,
                status = status,
                checkInMinutes = nowMinutes,
                checkOutMinutes = existingRecord?.checkOutMinutes,
                note = note,
                existingRecord = existingRecord,
                markedByRole = markedByRole,
                checkInLatitude = location?.latitude,
                checkInLongitude = location?.longitude,
                checkInAddress = location?.address,
                checkInDistanceMeters = distanceMeters,
                withinOfficeRadius = withinRadius,
                checkInPhotoBase64 = photoBase64
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit(
                    "Verified check-in saved at ${DateHelper.formatMinutes12h(nowMinutes)}"
                )
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save check-in")
            }
        }
    }

    fun submitCameraLocationCheckOut(
        workspaceManagerId: String,
        record: AttendanceRecord,
        location: CapturedLocation?,
        officeLatitude: Double?,
        officeLongitude: Double?,
        photoBase64: String?,
        onSuccess: () -> Unit = {}
    ) {
        val nowMinutes = DateHelper.currentMinutesOfDay()
        val distanceMeters = if (location != null && officeLatitude != null && officeLongitude != null) {
            LocationHelper.distanceMetersBetween(
                location.latitude,
                location.longitude,
                officeLatitude,
                officeLongitude
            )
        } else null

        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.quickCheckOut(
                workspaceManagerId = workspaceManagerId,
                recordId = record.id,
                checkOutMinutes = nowMinutes,
                checkOutLatitude = location?.latitude,
                checkOutLongitude = location?.longitude,
                checkOutAddress = location?.address,
                checkOutDistanceMeters = distanceMeters,
                checkOutPhotoBase64 = photoBase64
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit(
                    "Verified check-out saved at ${DateHelper.formatMinutes12h(nowMinutes)}"
                )
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save check-out")
            }
        }
    }

    /**
     * One-tap Main Dashboard Clock In that captures current GPS location and exact timestamp.
     */
    fun clockInWithGps(
        userDisplayName: String?,
        location: CapturedLocation,
        capturedAtMillis: Long,
        existingTodayRecord: AttendanceRecord?,
        allowAutoCreateSelfProfile: Boolean = true,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val todayKey = DateHelper.todayDateKey()
        val nowMinutes = DateHelper.currentMinutesOfDay()
        val formattedTime = DateHelper.formatEpochMillis12hWithSeconds(capturedAtMillis)
        val link = activeEmployeeLink.value
        val ownOffice = (officeSettingsState.value as? UiState.Success)?.data

        viewModelScope.launch {
            _isSaving.value = true
            try {
                val workspaceManagerId: String
                val employee: Employee
                val markedByRole: String
                val officeLat: Double?
                val officeLng: Double?
                val officeRadius: Long?
                val requireInside: Boolean

                if (link != null) {
                    workspaceManagerId = link.managerId
                    employee = link.toEmployee()
                    markedByRole = if (link.managerId == currentUserId && allowAutoCreateSelfProfile) "MANAGER" else "EMPLOYEE"
                    officeLat = link.officeLatitude
                    officeLng = link.officeLongitude
                    officeRadius = link.officeRadiusMeters
                    requireInside = link.requireWithinRadius && (!allowAutoCreateSelfProfile || link.managerId != currentUserId)
                } else if (!allowAutoCreateSelfProfile) {
                    val msg = "Your Gmail is not linked to an employer workspace yet. Ask your Admin to add your Gmail."
                    _isSaving.value = false
                    _snackbarMessages.tryEmit(msg)
                    onResult(Result.failure(IllegalStateException(msg)))
                    return@launch
                } else {
                    val ensured = repository.ensureSelfEmployeeProfile(
                        displayName = userDisplayName,
                        email = currentUserEmail,
                        officeSettings = ownOffice
                    )
                    val selfEmp = ensured.getOrElse { err ->
                        _isSaving.value = false
                        _snackbarMessages.tryEmit(err.localizedMessage ?: "Could not prepare profile")
                        onResult(Result.failure(err))
                        return@launch
                    }
                    workspaceManagerId = currentUserId
                    employee = selfEmp
                    markedByRole = "MANAGER"
                    officeLat = ownOffice?.takeIf { it.hasValidCoordinates() }?.latitude
                    officeLng = ownOffice?.takeIf { it.hasValidCoordinates() }?.longitude
                    officeRadius = ownOffice?.takeIf { it.hasValidCoordinates() }?.radiusMeters
                    requireInside = false
                }

                val distanceMeters = if (officeLat != null && officeLng != null) {
                    LocationHelper.distanceMetersBetween(
                        location.latitude,
                        location.longitude,
                        officeLat,
                        officeLng
                    )
                } else null
                val withinRadius = if (distanceMeters != null && officeRadius != null && officeRadius >= 50L) {
                    distanceMeters <= officeRadius
                } else null

                if (requireInside && withinRadius == false) {
                    val distStr = LocationHelper.formatDistance(distanceMeters)
                    val msg = "Outside office zone ($distStr away, allowed ${officeRadius}m). Move closer to clock in."
                    _isSaving.value = false
                    _snackbarMessages.tryEmit(msg)
                    onResult(Result.failure(IllegalStateException(msg)))
                    return@launch
                }

                val shiftStartMin = DateHelper.parseTime24hToMinutes(employee.shiftStart)
                val status = if (shiftStartMin != null && nowMinutes > shiftStartMin + 15L) {
                    AttendanceStatus.LATE
                } else {
                    AttendanceStatus.PRESENT
                }

                val result = repository.upsertAttendance(
                    workspaceManagerId = workspaceManagerId,
                    employee = employee,
                    dateKey = todayKey,
                    status = status,
                    checkInMinutes = nowMinutes,
                    checkOutMinutes = existingTodayRecord?.checkOutMinutes,
                    note = "Clock In: $formattedTime",
                    existingRecord = existingTodayRecord,
                    markedByRole = markedByRole,
                    checkInLatitude = location.latitude,
                    checkInLongitude = location.longitude,
                    checkInAddress = location.address,
                    checkInDistanceMeters = distanceMeters,
                    withinOfficeRadius = withinRadius,
                    checkInPhotoBase64 = existingTodayRecord?.checkInPhotoBase64
                )
                _isSaving.value = false
                result.onSuccess {
                    _snackbarMessages.tryEmit("Clocked In at $formattedTime • ${location.address}")
                }.onFailure { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save Clock In")
                }
                onResult(result)
            } catch (e: CancellationException) {
                _isSaving.value = false
                throw e
            } catch (e: Exception) {
                _isSaving.value = false
                _snackbarMessages.tryEmit(e.localizedMessage ?: "Clock In failed")
                onResult(Result.failure(e))
            }
        }
    }

    /**
     * One-tap Main Dashboard Clock Out that captures current GPS location and exact timestamp.
     */
    fun clockOutWithGps(
        todayRecord: AttendanceRecord,
        location: CapturedLocation,
        capturedAtMillis: Long,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val nowMinutes = DateHelper.currentMinutesOfDay()
        val formattedTime = DateHelper.formatEpochMillis12hWithSeconds(capturedAtMillis)
        val link = activeEmployeeLink.value
        val ownOffice = (officeSettingsState.value as? UiState.Success)?.data
        val workspaceManagerId = todayRecord.userId.ifBlank { link?.managerId ?: currentUserId }

        val officeLat = if (link != null && link.managerId == workspaceManagerId) {
            link.officeLatitude
        } else {
            ownOffice?.takeIf { it.hasValidCoordinates() }?.latitude
        }
        val officeLng = if (link != null && link.managerId == workspaceManagerId) {
            link.officeLongitude
        } else {
            ownOffice?.takeIf { it.hasValidCoordinates() }?.longitude
        }

        val distanceMeters = if (officeLat != null && officeLng != null) {
            LocationHelper.distanceMetersBetween(
                location.latitude,
                location.longitude,
                officeLat,
                officeLng
            )
        } else null

        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.quickCheckOut(
                workspaceManagerId = workspaceManagerId,
                recordId = todayRecord.id,
                checkOutMinutes = nowMinutes,
                checkOutLatitude = location.latitude,
                checkOutLongitude = location.longitude,
                checkOutAddress = location.address,
                checkOutDistanceMeters = distanceMeters,
                checkOutPhotoBase64 = null
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Clocked Out at $formattedTime • ${location.address}")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save Clock Out")
            }
            onResult(result)
        }
    }

    fun submitEmployeeLeaveRequest(
        link: EmployeeLink,
        note: String?,
        onSuccess: () -> Unit = {}
    ) {
        val today = DateHelper.todayDateKey()
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.upsertAttendance(
                workspaceManagerId = link.managerId,
                employee = link.toEmployee(),
                dateKey = today,
                status = AttendanceStatus.LEAVE,
                checkInMinutes = null,
                checkOutMinutes = null,
                note = note,
                existingRecord = null,
                markedByRole = "EMPLOYEE"
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Leave marked for today")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to mark leave")
            }
        }
    }

    fun saveDetailedAttendance(
        employee: Employee,
        status: AttendanceStatus,
        checkInMinutes: Long?,
        checkOutMinutes: Long?,
        note: String?,
        existingRecord: AttendanceRecord?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.upsertAttendance(
                workspaceManagerId = currentUserId,
                employee = employee,
                dateKey = _selectedDateKey.value,
                status = status,
                checkInMinutes = checkInMinutes,
                checkOutMinutes = checkOutMinutes,
                note = note,
                existingRecord = existingRecord,
                markedByRole = existingRecord?.markedByRole ?: "MANAGER"
            )
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Attendance saved for ${employee.fullName}")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to save attendance")
            }
        }
    }

    fun clearAttendanceRecord(record: AttendanceRecord, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.deleteAttendanceRecord(record.id)
            _isSaving.value = false
            result.onSuccess {
                _snackbarMessages.tryEmit("Attendance cleared for ${record.employeeName}")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Failed to clear record")
            }
        }
    }

    fun markAllUnmarkedPresent() {
        val activeEmployees = (employeesState.value as? UiState.Success)?.data
            ?.filter { it.active } ?: emptyList()
        val markedIds = (dailyRecordsState.value as? UiState.Success)?.data
            ?.map { it.employeeId }?.toSet() ?: emptySet()
        val unmarked = activeEmployees.filter { it.id !in markedIds }
        if (unmarked.isEmpty()) {
            _snackbarMessages.tryEmit("All active employees are already marked")
            return
        }
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.markEmployeesPresentBatch(
                unmarkedEmployees = unmarked,
                dateKey = _selectedDateKey.value,
                checkInMinutes = DateHelper.currentMinutesOfDay()
            )
            _isSaving.value = false
            result.onSuccess { count ->
                _snackbarMessages.tryEmit("Marked $count employee(s) Present")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.localizedMessage ?: "Batch update failed")
            }
        }
    }

    companion object {
        private const val TAG = "AttendanceVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L

        fun factory(
            currentUserId: String,
            currentUserEmail: String?
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AttendanceViewModel(AttendanceRepository(db), currentUserId, currentUserEmail)
            }
        }
    }
}
