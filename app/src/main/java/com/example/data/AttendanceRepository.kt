package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access attendance records.")
    }

    private fun employeesCollection(uid: String) =
        db.collection("users").document(uid).collection("employees")

    private fun officeSettingsDoc(uid: String) =
        db.collection("users").document(uid).collection("office_settings").document("default")

    private fun attendanceCollection(uid: String) =
        db.collection("users").document(uid).collection("attendance_records")

    private fun payrollCollection(uid: String) =
        db.collection("users").document(uid).collection("payroll_records")

    private fun globalSubscriptionPlanDoc() =
        db.collection("app_config").document("subscription_plans")

    private fun workspaceSubscriptionDoc(uid: String) =
        db.collection("users").document(uid).collection("subscription_config").document("default")

    private fun employeeLinksCollection() = db.collection("employee_links")

    fun observeEmployees(userId: String): Flow<List<Employee>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "users/$userId/employees"
        emitAll(
            employeesCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Employee::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<Employee> { it.active }
                            .thenBy { it.fullName.lowercase() }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeOfficeSettings(userId: String): Flow<OfficeSettings?> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "users/$userId/office_settings/default"
        emitAll(
            officeSettingsDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            OfficeSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeMyEmployeeLinks(normalizedEmail: String): Flow<List<EmployeeLink>> = flow {
        val uid = requireUserId()
        val cleanEmail = DateHelper.normalizeEmail(normalizedEmail)
        if (cleanEmail == null || !DateHelper.isValidEmail(cleanEmail)) {
            emit(emptyList())
            return@flow
        }
        val path = "employee_links"
        emitAll(
            employeeLinksCollection()
                .whereEqualTo("employeeEmail", cleanEmail)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EmployeeLink::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.active }
                        .sortedBy { if (it.managerId != uid) 0 else 1 }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    /**
     * Checks whether the authenticated Gmail belongs to an Employee registered under
     * another Admin's workspace (managerId != currentUid). Used to enforce that
     * Employee Gmail IDs can ONLY log in via the Employee Login portal.
     */
    suspend fun isExternalEmployeeAccount(currentUid: String, rawEmail: String?): Boolean {
        val cleanEmail = DateHelper.normalizeEmail(rawEmail) ?: return false
        if (!DateHelper.isValidEmail(cleanEmail)) return false
        return try {
            val snapshot = employeeLinksCollection()
                .whereEqualTo("employeeEmail", cleanEmail)
                .get()
                .await()
            snapshot.toObjects(
                EmployeeLink::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).any { it.active && it.managerId.isNotBlank() && it.managerId != currentUid }
        } catch (_: Exception) {
            false
        }
    }

    fun observeAttendanceForDate(userId: String, dateKey: String): Flow<List<AttendanceRecord>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "users/$userId/attendance_records"
        emitAll(
            attendanceCollection(userId)
                .whereEqualTo("dateKey", dateKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeAttendanceForMonth(userId: String, monthKey: String): Flow<List<AttendanceRecord>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "users/$userId/attendance_records"
        emitAll(
            attendanceCollection(userId)
                .whereEqualTo("monthKey", monthKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeAttendanceForDateRange(
        userId: String,
        startDateKey: String,
        endDateKey: String
    ): Flow<List<AttendanceRecord>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        require(DateHelper.isValidDateKey(startDateKey) && DateHelper.isValidDateKey(endDateKey)) {
            "Invalid attendance date range."
        }
        val path = "users/$userId/attendance_records"
        emitAll(
            attendanceCollection(userId)
                .whereGreaterThanOrEqualTo("dateKey", startDateKey)
                .whereLessThanOrEqualTo("dateKey", endDateKey)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    /**
     * Observes an employee's own attendance records in their manager's workspace.
     * Filtered by employeeEmail to strictly match Firestore allow list rule.
     */
    fun observeMyEmployeeAttendance(
        managerId: String,
        normalizedEmail: String
    ): Flow<List<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val cleanEmail = DateHelper.normalizeEmail(normalizedEmail)
        if (managerId.isBlank() || cleanEmail == null) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$managerId/attendance_records"
        emitAll(
            attendanceCollection(managerId)
                .whereEqualTo("employeeEmail", cleanEmail)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.dateKey }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    throw error
                }
        )
    }

    suspend fun saveOfficeSettings(
        workspaceName: String,
        officeLabel: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Long,
        requireWithinRadius: Boolean,
        existingSettings: OfficeSettings?,
        employees: List<Employee>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/office_settings/default"
        return try {
            val uid = requireUserId()
            val cleanWorkspace = workspaceName.trim().ifBlank { "My Team" }.take(60)
            val cleanLabel = officeLabel.trim().take(160)
            require(cleanLabel.isNotEmpty()) { "Office address label is required." }
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Invalid GPS coordinates." }
            val clampedRadius = radiusMeters.coerceIn(50L, 10000L)

            val docRef = officeSettingsDoc(uid)
            docPath = docRef.path

            if (existingSettings == null) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "workspaceName" to cleanWorkspace,
                        "officeLabel" to cleanLabel,
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "radiusMeters" to clampedRadius,
                        "requireWithinRadius" to requireWithinRadius,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "workspaceName" to cleanWorkspace,
                        "officeLabel" to cleanLabel,
                        "latitude" to latitude,
                        "longitude" to longitude,
                        "radiusMeters" to clampedRadius,
                        "requireWithinRadius" to requireWithinRadius,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Sync office geofence to all linked Gmail employees so self check-in updates live
            val updatedSettings = OfficeSettings(
                id = "default",
                userId = uid,
                workspaceName = cleanWorkspace,
                officeLabel = cleanLabel,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = clampedRadius,
                requireWithinRadius = requireWithinRadius
            )
            employees.filter { !it.email.isNullOrBlank() && it.id.isNotBlank() }.forEach { emp ->
                syncEmployeeLinkInternal(
                    managerId = uid,
                    employeeId = emp.id,
                    employeeEmail = emp.email,
                    employeeCode = emp.employeeCode,
                    fullName = emp.fullName,
                    role = emp.role,
                    department = emp.department,
                    shiftStart = emp.shiftStart,
                    shiftEnd = emp.shiftEnd,
                    active = emp.active,
                    officeSettings = updatedSettings
                )
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingSettings == null) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun addEmployee(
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
        officeSettings: OfficeSettings?
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees"
        return try {
            val uid = requireUserId()
            val cleanCode = employeeCode.trim()
            val cleanName = fullName.trim()
            val cleanRole = role.trim()
            val cleanDept = department.trim()
            val cleanStart = shiftStart.trim()
            val cleanEnd = shiftEnd.trim()
            val cleanEmail = DateHelper.normalizeEmail(email)
            val cleanPhone = phone?.trim()?.takeIf { it.isNotBlank() }
            val cleanSalaryAmount = salaryAmount?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
            val cleanStdHours = standardDailyHours?.takeIf { !it.isNaN() && !it.isInfinite() }
            val cleanOtMultiplier = overtimeRateMultiplier?.takeIf { !it.isNaN() && !it.isInfinite() }
            val computedMonthlySalary = when {
                cleanSalaryAmount != null -> salaryBasis.toMonthlyEquivalent(cleanSalaryAmount)
                else -> monthlySalary?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
            }

            require(cleanCode.length in 1..24) { "Employee code must be 1 to 24 characters." }
            require(cleanName.length in 1..80) { "Full name must be 1 to 80 characters." }
            require(cleanRole.length in 1..60) { "Role must be 1 to 60 characters." }
            require(cleanDept.length in 1..40) { "Department must be 1 to 40 characters." }
            require(cleanStart.length in 4..10) { "Shift start must be valid (e.g. 09:00)." }
            require(cleanEnd.length in 4..10) { "Shift end must be valid (e.g. 18:00)." }
            if (cleanEmail != null) {
                require(DateHelper.isValidEmail(cleanEmail)) { "Enter a valid Gmail / email address." }
            }
            if (cleanPhone != null) {
                require(cleanPhone.length <= 24) { "Phone must be 24 characters or fewer." }
            }
            if (cleanSalaryAmount != null) {
                require(cleanSalaryAmount in 0.0..100_000_000.0) { "Salary amount must be between 0 and 10,00,00,000." }
            }
            if (computedMonthlySalary != null) {
                require(computedMonthlySalary in 0.0..100_000_000.0) { "Monthly equivalent salary exceeds maximum limit." }
            }
            if (cleanStdHours != null) {
                require(cleanStdHours in 1.0..24.0) { "Standard daily working hours must be between 1 and 24." }
            }
            if (cleanOtMultiplier != null) {
                require(cleanOtMultiplier in 0.5..5.0) { "Overtime multiplier must be between 0.5x and 5.0x." }
            }

            val docRef = employeesCollection(uid).document()
            docPath = docRef.path

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "employeeCode" to cleanCode,
                "fullName" to cleanName,
                "role" to cleanRole,
                "department" to cleanDept,
                "shiftStart" to cleanStart,
                "shiftEnd" to cleanEnd,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail != null) payload["email"] = cleanEmail
            if (cleanPhone != null) payload["phone"] = cleanPhone
            if (computedMonthlySalary != null) payload["monthlySalary"] = computedMonthlySalary
            if (cleanSalaryAmount != null) {
                payload["salaryBasis"] = salaryBasis.name
                payload["salaryAmount"] = cleanSalaryAmount
            }
            if (cleanStdHours != null) payload["standardDailyHours"] = cleanStdHours
            if (cleanOtMultiplier != null) payload["overtimeRateMultiplier"] = cleanOtMultiplier

            docRef.set(payload).await()

            if (cleanEmail != null) {
                syncEmployeeLinkInternal(
                    managerId = uid,
                    employeeId = docRef.id,
                    employeeEmail = cleanEmail,
                    employeeCode = cleanCode,
                    fullName = cleanName,
                    role = cleanRole,
                    department = cleanDept,
                    shiftStart = cleanStart,
                    shiftEnd = cleanEnd,
                    standardDailyHours = cleanStdHours,
                    active = true,
                    officeSettings = officeSettings
                )
            }

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateEmployee(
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
        officeSettings: OfficeSettings?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees/$employeeId"
        return try {
            val uid = requireUserId()
            require(employeeId.isNotBlank()) { "Employee ID is required." }

            val cleanCode = employeeCode.trim()
            val cleanName = fullName.trim()
            val cleanRole = role.trim()
            val cleanDept = department.trim()
            val cleanStart = shiftStart.trim()
            val cleanEnd = shiftEnd.trim()
            val cleanEmail = DateHelper.normalizeEmail(email)
            val cleanPhone = phone?.trim()?.takeIf { it.isNotBlank() }
            val cleanSalaryAmount = salaryAmount?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
            val cleanStdHours = standardDailyHours?.takeIf { !it.isNaN() && !it.isInfinite() }
            val cleanOtMultiplier = overtimeRateMultiplier?.takeIf { !it.isNaN() && !it.isInfinite() }
            val computedMonthlySalary = when {
                cleanSalaryAmount != null -> salaryBasis.toMonthlyEquivalent(cleanSalaryAmount)
                else -> monthlySalary?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
            }

            require(cleanCode.length in 1..24) { "Employee code must be 1 to 24 characters." }
            require(cleanName.length in 1..80) { "Full name must be 1 to 80 characters." }
            require(cleanRole.length in 1..60) { "Role must be 1 to 60 characters." }
            require(cleanDept.length in 1..40) { "Department must be 1 to 40 characters." }
            require(cleanStart.length in 4..10) { "Shift start must be valid (e.g. 09:00)." }
            require(cleanEnd.length in 4..10) { "Shift end must be valid (e.g. 18:00)." }
            if (cleanEmail != null) {
                require(DateHelper.isValidEmail(cleanEmail)) { "Enter a valid Gmail / email address." }
            }
            if (cleanPhone != null) {
                require(cleanPhone.length <= 24) { "Phone must be 24 characters or fewer." }
            }
            if (cleanSalaryAmount != null) {
                require(cleanSalaryAmount in 0.0..100_000_000.0) { "Salary amount must be between 0 and 10,00,00,000." }
            }
            if (computedMonthlySalary != null) {
                require(computedMonthlySalary in 0.0..100_000_000.0) { "Monthly equivalent salary exceeds maximum limit." }
            }
            if (cleanStdHours != null) {
                require(cleanStdHours in 1.0..24.0) { "Standard daily working hours must be between 1 and 24." }
            }
            if (cleanOtMultiplier != null) {
                require(cleanOtMultiplier in 0.5..5.0) { "Overtime multiplier must be between 0.5x and 5.0x." }
            }

            val docRef = employeesCollection(uid).document(employeeId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "employeeCode" to cleanCode,
                "fullName" to cleanName,
                "role" to cleanRole,
                "department" to cleanDept,
                "shiftStart" to cleanStart,
                "shiftEnd" to cleanEnd,
                "active" to active,
                "email" to (cleanEmail ?: FieldValue.delete()),
                "phone" to (cleanPhone ?: FieldValue.delete()),
                "monthlySalary" to (computedMonthlySalary ?: FieldValue.delete()),
                "salaryBasis" to (if (cleanSalaryAmount != null) salaryBasis.name else FieldValue.delete()),
                "salaryAmount" to (cleanSalaryAmount ?: FieldValue.delete()),
                "standardDailyHours" to (cleanStdHours ?: FieldValue.delete()),
                "overtimeRateMultiplier" to (cleanOtMultiplier ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.update(updates).await()

            syncEmployeeLinkInternal(
                managerId = uid,
                employeeId = employeeId,
                employeeEmail = cleanEmail,
                employeeCode = cleanCode,
                fullName = cleanName,
                role = cleanRole,
                department = cleanDept,
                shiftStart = cleanStart,
                shiftEnd = cleanEnd,
                standardDailyHours = cleanStdHours,
                active = active,
                officeSettings = officeSettings
            )

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(employeeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees/$employeeId"
        return try {
            val uid = requireUserId()
            require(employeeId.isNotBlank()) { "Employee ID is required." }
            val docRef = employeesCollection(uid).document(employeeId)
            docPath = docRef.path
            docRef.delete().await()

            val linkId = "${uid}_${employeeId}"
            try {
                employeeLinksCollection().document(linkId).delete().await()
            } catch (_: Exception) {
                // Ignore if link doc did not exist
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Ensures a personal 'self' employee profile exists under the signed-in user's workspace
     * so any user can immediately Clock In / Clock Out with GPS from the Main Dashboard.
     */
    suspend fun ensureSelfEmployeeProfile(
        displayName: String?,
        email: String?,
        officeSettings: OfficeSettings?
    ): Result<Employee> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees/self"
        return try {
            val uid = requireUserId()
            val docRef = employeesCollection(uid).document("self")
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existingEmp = existingSnap.toObject(
                    Employee::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existingEmp != null) {
                    return Result.success(existingEmp)
                }
            }

            val cleanEmail = DateHelper.normalizeEmail(email)?.takeIf { DateHelper.isValidEmail(it) }
            val resolvedName = displayName?.trim()?.takeIf { it.isNotBlank() }?.take(80)
                ?: cleanEmail?.substringBefore("@")?.take(80)
                ?: "Team Member"

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "employeeCode" to "SELF-01",
                "fullName" to resolvedName,
                "role" to "Staff Member",
                "department" to "Operations",
                "shiftStart" to "09:00",
                "shiftEnd" to "18:00",
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanEmail != null) {
                payload["email"] = cleanEmail
            }
            docRef.set(payload).await()

            if (cleanEmail != null) {
                syncEmployeeLinkInternal(
                    managerId = uid,
                    employeeId = "self",
                    employeeEmail = cleanEmail,
                    employeeCode = "SELF-01",
                    fullName = resolvedName,
                    role = "Staff Member",
                    department = "Operations",
                    shiftStart = "09:00",
                    shiftEnd = "18:00",
                    active = true,
                    officeSettings = officeSettings
                )
            }

            Result.success(
                Employee(
                    id = "self",
                    userId = uid,
                    employeeCode = "SELF-01",
                    fullName = resolvedName,
                    role = "Staff Member",
                    department = "Operations",
                    shiftStart = "09:00",
                    shiftEnd = "18:00",
                    email = cleanEmail,
                    active = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncEmployeeLinkInternal(
        managerId: String,
        employeeId: String,
        employeeEmail: String?,
        employeeCode: String,
        fullName: String,
        role: String,
        department: String,
        shiftStart: String,
        shiftEnd: String,
        standardDailyHours: Double? = null,
        active: Boolean,
        officeSettings: OfficeSettings?
    ) {
        val linkId = "${managerId}_${employeeId}"
        val linkRef = employeeLinksCollection().document(linkId)
        val cleanEmail = DateHelper.normalizeEmail(employeeEmail)
        if (cleanEmail == null || !DateHelper.isValidEmail(cleanEmail)) {
            try {
                linkRef.delete().await()
            } catch (_: Exception) {
                // No existing link to remove
            }
            return
        }

        val existingSnap = try {
            linkRef.get().await()
        } catch (_: Exception) {
            null
        }
        val workspaceName = officeSettings?.workspaceName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.let { "$it's Team" }?.take(60)
            ?: "StaffCheck Team"

        val hasOffice = officeSettings?.hasValidCoordinates() == true
        val cleanStdHours = standardDailyHours?.takeIf { !it.isNaN() && !it.isInfinite() && it in 1.0..24.0 }

        if (existingSnap == null || !existingSnap.exists()) {
            val createMap = mutableMapOf<String, Any>(
                "managerId" to managerId,
                "employeeId" to employeeId,
                "employeeEmail" to cleanEmail,
                "employeeCode" to employeeCode.take(24),
                "employeeName" to fullName.take(80),
                "role" to role.take(60),
                "department" to department.take(40),
                "shiftStart" to shiftStart.take(10),
                "shiftEnd" to shiftEnd.take(10),
                "workspaceName" to workspaceName,
                "requireWithinRadius" to (officeSettings?.requireWithinRadius ?: false),
                "active" to active,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanStdHours != null) {
                createMap["standardDailyHours"] = cleanStdHours
            }
            if (hasOffice && officeSettings != null) {
                createMap["officeLabel"] = officeSettings.officeLabel.take(160)
                createMap["officeLatitude"] = officeSettings.latitude
                createMap["officeLongitude"] = officeSettings.longitude
                createMap["officeRadiusMeters"] = officeSettings.radiusMeters.coerceIn(50L, 10000L)
            }
            linkRef.set(createMap).await()
        } else {
            val updateMap = mutableMapOf<String, Any>(
                "employeeEmail" to cleanEmail,
                "employeeCode" to employeeCode.take(24),
                "employeeName" to fullName.take(80),
                "role" to role.take(60),
                "department" to department.take(40),
                "shiftStart" to shiftStart.take(10),
                "shiftEnd" to shiftEnd.take(10),
                "standardDailyHours" to (cleanStdHours ?: FieldValue.delete()),
                "workspaceName" to workspaceName,
                "officeLabel" to (if (hasOffice && officeSettings != null) officeSettings.officeLabel.take(160) else FieldValue.delete()),
                "officeLatitude" to (if (hasOffice && officeSettings != null) officeSettings.latitude else FieldValue.delete()),
                "officeLongitude" to (if (hasOffice && officeSettings != null) officeSettings.longitude else FieldValue.delete()),
                "officeRadiusMeters" to (if (hasOffice && officeSettings != null) officeSettings.radiusMeters.coerceIn(50L, 10000L) else FieldValue.delete()),
                "requireWithinRadius" to (officeSettings?.requireWithinRadius ?: false),
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            linkRef.update(updateMap).await()
        }
    }

    suspend fun upsertAttendance(
        workspaceManagerId: String,
        employee: Employee,
        dateKey: String,
        status: AttendanceStatus,
        checkInMinutes: Long?,
        checkOutMinutes: Long?,
        note: String?,
        existingRecord: AttendanceRecord?,
        markedByRole: String = "MANAGER",
        checkInLatitude: Double? = existingRecord?.checkInLatitude,
        checkInLongitude: Double? = existingRecord?.checkInLongitude,
        checkInAddress: String? = existingRecord?.checkInAddress,
        checkInDistanceMeters: Long? = existingRecord?.checkInDistanceMeters,
        withinOfficeRadius: Boolean? = existingRecord?.withinOfficeRadius,
        checkInPhotoBase64: String? = existingRecord?.checkInPhotoBase64
    ): Result<Unit> {
        val recordId = "${dateKey}_${employee.id}"
        var docPath = "users/$workspaceManagerId/attendance_records/$recordId"
        val isUpdate = existingRecord != null
        return try {
            requireUserId()
            require(workspaceManagerId.isNotBlank()) { "Workspace ID is required." }
            require(employee.id.isNotBlank()) { "Employee ID is required." }
            require(DateHelper.isValidDateKey(dateKey)) { "Date must be in YYYY-MM-DD format." }
            val monthKey = DateHelper.monthKeyFromDateKey(dateKey)
            require(DateHelper.isValidMonthKey(monthKey)) { "Month key is invalid." }

            if (checkInMinutes != null) require(checkInMinutes in 0L..1439L) { "Check-in time out of range." }
            if (checkOutMinutes != null) require(checkOutMinutes in 0L..1439L) { "Check-out time out of range." }
            val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }?.take(240)
            val cleanEmail = DateHelper.normalizeEmail(employee.email)
            val cleanAddr = checkInAddress?.trim()?.takeIf { it.isNotBlank() }?.take(160)
            val cleanPhoto = checkInPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 65000 }

            val docRef = attendanceCollection(workspaceManagerId).document(recordId)
            docPath = docRef.path

            if (!isUpdate) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to workspaceManagerId,
                    "employeeId" to employee.id,
                    "employeeName" to employee.fullName.trim().take(80),
                    "employeeDepartment" to employee.department.trim().take(40),
                    "dateKey" to dateKey,
                    "monthKey" to monthKey,
                    "status" to status.name,
                    "markedByRole" to markedByRole,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail != null) createPayload["employeeEmail"] = cleanEmail
                if (checkInMinutes != null) createPayload["checkInMinutes"] = checkInMinutes
                if (checkOutMinutes != null) createPayload["checkOutMinutes"] = checkOutMinutes
                if (checkInLatitude != null) createPayload["checkInLatitude"] = checkInLatitude
                if (checkInLongitude != null) createPayload["checkInLongitude"] = checkInLongitude
                if (cleanAddr != null) createPayload["checkInAddress"] = cleanAddr
                if (checkInDistanceMeters != null) createPayload["checkInDistanceMeters"] = checkInDistanceMeters.coerceAtLeast(0L)
                if (withinOfficeRadius != null) createPayload["withinOfficeRadius"] = withinOfficeRadius
                if (cleanPhoto != null) createPayload["checkInPhotoBase64"] = cleanPhoto
                if (cleanNote != null) createPayload["note"] = cleanNote

                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "employeeEmail" to (cleanEmail ?: FieldValue.delete()),
                    "employeeName" to employee.fullName.trim().take(80),
                    "employeeDepartment" to employee.department.trim().take(40),
                    "status" to status.name,
                    "checkInMinutes" to (checkInMinutes ?: FieldValue.delete()),
                    "checkOutMinutes" to (checkOutMinutes ?: FieldValue.delete()),
                    "checkInLatitude" to (checkInLatitude ?: FieldValue.delete()),
                    "checkInLongitude" to (checkInLongitude ?: FieldValue.delete()),
                    "checkInAddress" to (cleanAddr ?: FieldValue.delete()),
                    "checkInDistanceMeters" to (checkInDistanceMeters?.coerceAtLeast(0L) ?: FieldValue.delete()),
                    "withinOfficeRadius" to (withinOfficeRadius ?: FieldValue.delete()),
                    "checkInPhotoBase64" to (cleanPhoto ?: FieldValue.delete()),
                    "markedByRole" to markedByRole,
                    "note" to (cleanNote ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isUpdate) OperationType.UPDATE else OperationType.CREATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun quickCheckOut(
        workspaceManagerId: String,
        recordId: String,
        checkOutMinutes: Long,
        checkOutLatitude: Double? = null,
        checkOutLongitude: Double? = null,
        checkOutAddress: String? = null,
        checkOutDistanceMeters: Long? = null,
        checkOutPhotoBase64: String? = null
    ): Result<Unit> {
        var docPath = "users/$workspaceManagerId/attendance_records/$recordId"
        return try {
            requireUserId()
            require(workspaceManagerId.isNotBlank()) { "Workspace ID is required." }
            require(recordId.isNotBlank()) { "Record ID is required." }
            require(checkOutMinutes in 0L..1439L) { "Check-out time is out of range." }
            val docRef = attendanceCollection(workspaceManagerId).document(recordId)
            docPath = docRef.path

            val updates = mutableMapOf<String, Any>(
                "checkOutMinutes" to checkOutMinutes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (checkOutLatitude != null) updates["checkOutLatitude"] = checkOutLatitude
            if (checkOutLongitude != null) updates["checkOutLongitude"] = checkOutLongitude
            checkOutAddress?.trim()?.takeIf { it.isNotBlank() }?.take(160)?.let {
                updates["checkOutAddress"] = it
            }
            if (checkOutDistanceMeters != null) {
                updates["checkOutDistanceMeters"] = checkOutDistanceMeters.coerceAtLeast(0L)
            }
            checkOutPhotoBase64?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
                updates["checkOutPhotoBase64"] = it
            }

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markEmployeesPresentBatch(
        unmarkedEmployees: List<Employee>,
        dateKey: String,
        checkInMinutes: Long
    ): Result<Int> {
        var batchPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance_records"
        return try {
            val uid = requireUserId()
            require(DateHelper.isValidDateKey(dateKey)) { "Invalid date format." }
            val monthKey = DateHelper.monthKeyFromDateKey(dateKey)
            if (unmarkedEmployees.isEmpty()) return Result.success(0)

            var writtenCount = 0
            for (chunk in unmarkedEmployees.chunked(400)) {
                val batch = db.batch()
                for (employee in chunk) {
                    if (employee.id.isBlank()) continue
                    val recordId = "${dateKey}_${employee.id}"
                    val docRef = attendanceCollection(uid).document(recordId)
                    batchPath = docRef.path
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "employeeId" to employee.id,
                        "employeeName" to employee.fullName.trim().take(80),
                        "employeeDepartment" to employee.department.trim().take(40),
                        "dateKey" to dateKey,
                        "monthKey" to monthKey,
                        "status" to AttendanceStatus.PRESENT.name,
                        "checkInMinutes" to checkInMinutes.coerceIn(0L, 1439L),
                        "markedByRole" to "MANAGER",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    DateHelper.normalizeEmail(employee.email)?.let { payload["employeeEmail"] = it }
                    batch.set(docRef, payload)
                    writtenCount++
                }
                batch.commit().await()
            }
            Result.success(writtenCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, batchPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendanceRecord(recordId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance_records/$recordId"
        return try {
            val uid = requireUserId()
            require(recordId.isNotBlank()) { "Record ID is required." }
            val docRef = attendanceCollection(uid).document(recordId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observePayrollsForPeriod(userId: String, period: PayrollPeriod): Flow<List<PayrollRecord>> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        require(DateHelper.isValidMonthKey(period.monthKey)) { "Invalid month format." }
        val path = "users/$userId/payroll_records"
        val query = if (period.cycle == PayrollCycle.MONTHLY) {
            // Query by monthKey so legacy monthly records (without periodKey) remain visible
            payrollCollection(userId).whereEqualTo("monthKey", period.monthKey)
        } else {
            payrollCollection(userId).whereEqualTo("periodKey", period.periodKey)
        }
        emitAll(
            query
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PayrollRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { rec ->
                        if (period.cycle == PayrollCycle.MONTHLY) {
                            rec.parsedCycle() == PayrollCycle.MONTHLY &&
                                rec.effectivePeriodKey() == period.periodKey
                        } else {
                            rec.effectivePeriodKey() == period.periodKey
                        }
                    }.sortedBy { it.employeeName.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun savePayrollRecord(
        employee: Employee,
        period: PayrollPeriod,
        monthlySalary: Double,
        paidDays: Double,
        unpaidDays: Double,
        attendanceEarned: Double,
        overtimeBonus: Double,
        advanceDeduction: Double,
        status: PayrollStatus,
        paymentMode: PaymentMode?,
        paidDateKey: String?,
        note: String?,
        existingRecord: PayrollRecord?
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/payroll_records"
        return try {
            val uid = requireUserId()
            require(employee.id.isNotBlank()) { "Employee ID is required." }
            require(DateHelper.isValidMonthKey(period.monthKey)) { "Invalid month format." }

            val safeDaysInMonth = period.daysInReferenceMonth.coerceIn(28, 31).toLong()
            val safePeriodDays = period.periodDays.coerceIn(1, 31).toLong()
            val safeSalary = monthlySalary.coerceIn(0.0, 100_000_000.0)
            val safePaidDays = paidDays.coerceIn(0.0, 31.0)
            val safeUnpaidDays = unpaidDays.coerceIn(0.0, 31.0)
            val safeEarned = attendanceEarned.coerceIn(0.0, 100_000_000.0)
            val safeBonus = overtimeBonus.coerceIn(0.0, 100_000_000.0)
            val safeAdvance = advanceDeduction.coerceIn(0.0, 100_000_000.0)
            val safeNet = (safeEarned + safeBonus - safeAdvance).coerceIn(0.0, 200_000_000.0)
            val cleanCode = employee.employeeCode.trim().take(24).ifBlank { "EMP" }
            val cleanName = employee.fullName.trim().take(80).ifBlank { "Employee" }
            val cleanDept = employee.department.trim().take(40).ifBlank { "Operations" }
            val cleanNote = note?.trim()?.takeIf { it.isNotBlank() }?.take(240)
            val cleanPaidDate = if (status == PayrollStatus.PAID) {
                paidDateKey?.takeIf { DateHelper.isValidDateKey(it) } ?: DateHelper.todayDateKey()
            } else {
                null
            }
            val cleanMode = if (status == PayrollStatus.PAID) {
                (paymentMode ?: PaymentMode.UPI).name
            } else {
                paymentMode?.name
            }

            val payrollId = "${period.periodKey}_${employee.id}"
            val docRef = payrollCollection(uid).document(payrollId)
            docPath = docRef.path

            if (existingRecord == null) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "employeeId" to employee.id,
                    "employeeCode" to cleanCode,
                    "employeeName" to cleanName,
                    "employeeDepartment" to cleanDept,
                    "monthKey" to period.monthKey,
                    "periodType" to period.cycle.name,
                    "periodKey" to period.periodKey,
                    "periodDays" to safePeriodDays,
                    "startDateKey" to period.startDateKey,
                    "endDateKey" to period.endDateKey,
                    "daysInMonth" to safeDaysInMonth,
                    "monthlySalary" to safeSalary,
                    "paidDays" to safePaidDays,
                    "unpaidDays" to safeUnpaidDays,
                    "attendanceEarned" to safeEarned,
                    "overtimeBonus" to safeBonus,
                    "advanceDeduction" to safeAdvance,
                    "netPayable" to safeNet,
                    "status" to status.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanMode != null) payload["paymentMode"] = cleanMode
                if (cleanPaidDate != null) payload["paidDateKey"] = cleanPaidDate
                if (cleanNote != null) payload["note"] = cleanNote

                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "employeeCode" to cleanCode,
                    "employeeName" to cleanName,
                    "employeeDepartment" to cleanDept,
                    "periodType" to period.cycle.name,
                    "periodKey" to period.periodKey,
                    "periodDays" to safePeriodDays,
                    "startDateKey" to period.startDateKey,
                    "endDateKey" to period.endDateKey,
                    "daysInMonth" to safeDaysInMonth,
                    "monthlySalary" to safeSalary,
                    "paidDays" to safePaidDays,
                    "unpaidDays" to safeUnpaidDays,
                    "attendanceEarned" to safeEarned,
                    "overtimeBonus" to safeBonus,
                    "advanceDeduction" to safeAdvance,
                    "netPayable" to safeNet,
                    "status" to status.name,
                    "paymentMode" to (cleanMode ?: FieldValue.delete()),
                    "paidDateKey" to (cleanPaidDate ?: FieldValue.delete()),
                    "note" to (cleanNote ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }

            Result.success(payrollId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingRecord == null) OperationType.CREATE else OperationType.UPDATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deletePayrollRecord(payrollId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/payroll_records/$payrollId"
        return try {
            val uid = requireUserId()
            require(payrollId.isNotBlank()) { "Payroll ID is required." }
            val docRef = payrollCollection(uid).document(payrollId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeGlobalSubscriptionPlanConfig(): Flow<SubscriptionPlanConfig?> = flow {
        val uid = requireUserId()
        val path = "app_config/subscription_plans"
        emitAll(
            globalSubscriptionPlanDoc()
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            SubscriptionPlanConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, path)
                    emit(null)
                }
        )
    }

    fun observeWorkspaceSubscription(userId: String): Flow<WorkspaceSubscription?> = flow {
        require(userId.isNotBlank()) { "Authenticated user ID is required." }
        val path = "users/$userId/subscription_config/default"
        emitAll(
            workspaceSubscriptionDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            WorkspaceSubscription::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    suspend fun saveSubscriptionPlanConfig(
        isAppOwner: Boolean,
        merchantName: String,
        monthlyPrice: Double,
        quarterlyPrice: Double,
        yearlyPrice: Double,
        defaultPaymentLink: String?,
        monthlyPaymentLink: String?,
        quarterlyPaymentLink: String?,
        yearlyPaymentLink: String?,
        upiId: String?
    ): Result<Boolean> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/subscription_config/default"
        return try {
            val uid = requireUserId()
            val cleanMerchant = merchantName.trim().ifBlank { SubscriptionPlanConfig.DEFAULT_MERCHANT_NAME }.take(60)
            require(monthlyPrice in 1.0..10_000_000.0 && !monthlyPrice.isNaN() && !monthlyPrice.isInfinite()) {
                "1 Month plan price must be between ₹1 and ₹1,00,00,000."
            }
            require(quarterlyPrice in 1.0..10_000_000.0 && !quarterlyPrice.isNaN() && !quarterlyPrice.isInfinite()) {
                "3 Month plan price must be between ₹1 and ₹1,00,00,000."
            }
            require(yearlyPrice in 1.0..10_000_000.0 && !yearlyPrice.isNaN() && !yearlyPrice.isInfinite()) {
                "1 Year plan price must be between ₹1 and ₹1,00,00,000."
            }

            val rawDefaultLink = defaultPaymentLink?.trim()?.takeIf { it.isNotBlank() }
            val rawMonthlyLink = monthlyPaymentLink?.trim()?.takeIf { it.isNotBlank() }
            val rawQuarterlyLink = quarterlyPaymentLink?.trim()?.takeIf { it.isNotBlank() }
            val rawYearlyLink = yearlyPaymentLink?.trim()?.takeIf { it.isNotBlank() }
            val rawUpi = upiId?.trim()?.takeIf { it.isNotBlank() }

            if (rawDefaultLink != null) {
                require(PaymentLinkValidator.isValidHttpsPaymentLink(rawDefaultLink)) {
                    "Default Payment Link must start with https:// and use a valid public domain."
                }
            }
            if (rawMonthlyLink != null) {
                require(PaymentLinkValidator.isValidHttpsPaymentLink(rawMonthlyLink)) {
                    "1 Month Payment Link must start with https:// and use a valid public domain."
                }
            }
            if (rawQuarterlyLink != null) {
                require(PaymentLinkValidator.isValidHttpsPaymentLink(rawQuarterlyLink)) {
                    "3 Month Payment Link must start with https:// and use a valid public domain."
                }
            }
            if (rawYearlyLink != null) {
                require(PaymentLinkValidator.isValidHttpsPaymentLink(rawYearlyLink)) {
                    "1 Year Payment Link must start with https:// and use a valid public domain."
                }
            }
            if (rawUpi != null) {
                require(PaymentLinkValidator.isValidUpiId(rawUpi)) {
                    "Enter a valid UPI ID (for example: paytmqraepd520upb@paytm)."
                }
            }

            // 1) Save to workspace-scoped subscription_config/default
            val workspaceRef = workspaceSubscriptionDoc(uid)
            docPath = workspaceRef.path
            val workspaceSnap = workspaceRef.get().await()
            if (!workspaceSnap.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "activePlanTier" to SubscriptionPlanTier.FREE.name,
                    "paymentStatus" to SubscriptionPaymentStatus.TRIAL.name,
                    "merchantName" to cleanMerchant,
                    "monthlyPrice" to monthlyPrice,
                    "quarterlyPrice" to quarterlyPrice,
                    "yearlyPrice" to yearlyPrice,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (rawDefaultLink != null) createPayload["defaultPaymentLink"] = rawDefaultLink
                if (rawMonthlyLink != null) createPayload["monthlyPaymentLink"] = rawMonthlyLink
                if (rawQuarterlyLink != null) createPayload["quarterlyPaymentLink"] = rawQuarterlyLink
                if (rawYearlyLink != null) createPayload["yearlyPaymentLink"] = rawYearlyLink
                if (rawUpi != null) createPayload["upiId"] = rawUpi
                workspaceRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "merchantName" to cleanMerchant,
                    "monthlyPrice" to monthlyPrice,
                    "quarterlyPrice" to quarterlyPrice,
                    "yearlyPrice" to yearlyPrice,
                    "defaultPaymentLink" to (rawDefaultLink ?: FieldValue.delete()),
                    "monthlyPaymentLink" to (rawMonthlyLink ?: FieldValue.delete()),
                    "quarterlyPaymentLink" to (rawQuarterlyLink ?: FieldValue.delete()),
                    "yearlyPaymentLink" to (rawYearlyLink ?: FieldValue.delete()),
                    "upiId" to (rawUpi ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                workspaceRef.update(updatePayload).await()
            }

            // 2) If signed-in user is the verified app owner, also publish globally to app_config/subscription_plans
            var publishedGlobally = false
            if (isAppOwner) {
                val globalRef = globalSubscriptionPlanDoc()
                docPath = globalRef.path
                val globalSnap = try {
                    globalRef.get().await()
                } catch (_: Exception) {
                    null
                }
                if (globalSnap == null || !globalSnap.exists()) {
                    val globalCreate = mutableMapOf<String, Any>(
                        "updatedBy" to uid,
                        "merchantName" to cleanMerchant,
                        "monthlyPrice" to monthlyPrice,
                        "quarterlyPrice" to quarterlyPrice,
                        "yearlyPrice" to yearlyPrice,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (rawDefaultLink != null) globalCreate["defaultPaymentLink"] = rawDefaultLink
                    if (rawMonthlyLink != null) globalCreate["monthlyPaymentLink"] = rawMonthlyLink
                    if (rawQuarterlyLink != null) globalCreate["quarterlyPaymentLink"] = rawQuarterlyLink
                    if (rawYearlyLink != null) globalCreate["yearlyPaymentLink"] = rawYearlyLink
                    if (rawUpi != null) globalCreate["upiId"] = rawUpi
                    globalRef.set(globalCreate).await()
                } else {
                    val globalUpdate = mutableMapOf<String, Any>(
                        "updatedBy" to uid,
                        "merchantName" to cleanMerchant,
                        "monthlyPrice" to monthlyPrice,
                        "quarterlyPrice" to quarterlyPrice,
                        "yearlyPrice" to yearlyPrice,
                        "defaultPaymentLink" to (rawDefaultLink ?: FieldValue.delete()),
                        "monthlyPaymentLink" to (rawMonthlyLink ?: FieldValue.delete()),
                        "quarterlyPaymentLink" to (rawQuarterlyLink ?: FieldValue.delete()),
                        "yearlyPaymentLink" to (rawYearlyLink ?: FieldValue.delete()),
                        "upiId" to (rawUpi ?: FieldValue.delete()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    globalRef.update(globalUpdate).await()
                }
                publishedGlobally = true
            }

            Result.success(publishedGlobally)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun activateFreeSevenDayDemo(): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/subscription_config/default"
        return try {
            val uid = requireUserId()
            val activatedDateKey = DateHelper.todayDateKey()
            val expiresDateKey = DateHelper.shiftDateKey(activatedDateKey, SubscriptionPlanTier.DEMO_7D.durationDays)

            val docRef = workspaceSubscriptionDoc(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "activePlanTier" to SubscriptionPlanTier.DEMO_7D.name,
                        "paymentStatus" to SubscriptionPaymentStatus.ACTIVE.name,
                        "paymentReference" to "7-DAY-FREE-DEMO",
                        "paidAmount" to 0.0,
                        "activatedDateKey" to activatedDateKey,
                        "expiresDateKey" to expiresDateKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "activePlanTier" to SubscriptionPlanTier.DEMO_7D.name,
                        "paymentStatus" to SubscriptionPaymentStatus.ACTIVE.name,
                        "paymentReference" to "7-DAY-FREE-DEMO",
                        "paidAmount" to 0.0,
                        "activatedDateKey" to activatedDateKey,
                        "expiresDateKey" to expiresDateKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(expiresDateKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitWorkspacePaymentReference(
        planTier: SubscriptionPlanTier,
        paidAmount: Double,
        paymentReference: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/subscription_config/default"
        return try {
            val uid = requireUserId()
            require(planTier != SubscriptionPlanTier.FREE && planTier != SubscriptionPlanTier.DEMO_7D) {
                "Please select a 1 Month, 3 Month, or 1 Year plan."
            }
            val cleanRef = paymentReference.trim().take(120)
            require(cleanRef.length >= 4) { "Enter a valid UTR / Transaction Reference ID (at least 4 characters)." }
            val safeAmount = paidAmount.coerceIn(0.0, 10_000_000.0)
            val activatedDateKey = DateHelper.todayDateKey()
            val expiresDateKey = DateHelper.shiftDateKey(activatedDateKey, planTier.durationDays)

            val docRef = workspaceSubscriptionDoc(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "activePlanTier" to planTier.name,
                        "paymentStatus" to SubscriptionPaymentStatus.PENDING_VERIFICATION.name,
                        "paymentReference" to cleanRef,
                        "paidAmount" to safeAmount,
                        "activatedDateKey" to activatedDateKey,
                        "expiresDateKey" to expiresDateKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "activePlanTier" to planTier.name,
                        "paymentStatus" to SubscriptionPaymentStatus.PENDING_VERIFICATION.name,
                        "paymentReference" to cleanRef,
                        "paidAmount" to safeAmount,
                        "activatedDateKey" to activatedDateKey,
                        "expiresDateKey" to expiresDateKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(error: Throwable, uid: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }
}
