const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const MANAGER_UID = "mgr_alice_101";
const OTHER_MGR_UID = "mgr_bob_202";
const EMP_UID = "emp_rahul_303";
const EMP_EMAIL = "rahul@gmail.com";
const OTHER_EMP_UID = "emp_neha_404";
const OTHER_EMP_EMAIL = "neha@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedEmployeeAndLink(managerUid = MANAGER_UID, empId = "emp_01", email = EMP_EMAIL) {
  const now = pastTime(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(managerUid)
      .collection("employees")
      .doc(empId)
      .set({
        userId: managerUid,
        employeeCode: "EMP-001",
        fullName: "Rahul Kumar",
        role: "Field Engineer",
        department: "Operations",
        shiftStart: "09:00",
        shiftEnd: "18:00",
        email,
        phone: "+91 9876543210",
        active: true,
        createdAt: now,
        updatedAt: now,
      });

    await db
      .collection("employee_links")
      .doc(`${managerUid}_${empId}`)
      .set({
        managerId: managerUid,
        employeeId: empId,
        employeeEmail: email,
        employeeCode: "EMP-001",
        employeeName: "Rahul Kumar",
        role: "Field Engineer",
        department: "Operations",
        shiftStart: "09:00",
        shiftEnd: "18:00",
        workspaceName: "Apex Solutions",
        officeLabel: "Sector 18, Noida",
        officeLatitude: 28.5706,
        officeLongitude: 77.3272,
        officeRadiusMeters: 250,
        requireWithinRadius: true,
        active: true,
        createdAt: now,
        updatedAt: now,
      });
  });
}

// 1. Unauthenticated access denied everywhere
test("Unauthenticated users are denied across all collections", async () => {
  await seedEmployeeAndLink();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(MANAGER_UID).collection("employees").get());
  await assertFails(unauthDb.collection("users").doc(MANAGER_UID).collection("office_settings").get());
  await assertFails(unauthDb.collection("employee_links").where("employeeEmail", "==", EMP_EMAIL).get());
  await assertFails(
    unauthDb.collection("users").doc(MANAGER_UID).collection("attendance_records").where("dateKey", "==", "2026-11-24").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(MANAGER_UID).collection("payroll_records").where("monthKey", "==", "2026-11").get()
  );
});

// 2. Manager full lifecycle: Employee + EmployeeLink + OfficeSettings
test("Manager can create/update Employee, OfficeSettings, and EmployeeLink; invalid writes fail", async () => {
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const created = pastTime(10000);

  // Create OfficeSettings
  await assertSucceeds(
    mgrDb.collection("users").doc(MANAGER_UID).collection("office_settings").doc("default").set({
      userId: MANAGER_UID,
      workspaceName: "Apex Solutions",
      officeLabel: "Main Branch, MG Road",
      latitude: 28.5706,
      longitude: 77.3272,
      radiusMeters: 300,
      requireWithinRadius: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject out-of-range geofence latitude
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("office_settings").doc("default").update({
      latitude: 120.0,
      updatedAt: pastTime(1000),
    })
  );

  // Create Employee with Gmail, 15-Day Salary Basis, and Standard Daily Hours + OT Multiplier
  await assertSucceeds(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").set({
      userId: MANAGER_UID,
      employeeCode: "EMP-001",
      fullName: "Rahul Kumar",
      role: "Technician",
      department: "Operations",
      shiftStart: "09:00",
      shiftEnd: "18:00",
      email: EMP_EMAIL,
      monthlySalary: 18000,
      salaryBasis: "BIWEEKLY_15",
      salaryAmount: 9000,
      standardDailyHours: 8,
      overtimeRateMultiplier: 1.5,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update Employee to 7-Day Weekly Salary Basis & 9h/day 2x OT
  await assertSucceeds(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      salaryBasis: "WEEKLY_7",
      salaryAmount: 3500,
      monthlySalary: 15000,
      standardDailyHours: 9,
      overtimeRateMultiplier: 2,
      updatedAt: pastTime(800),
    })
  );

  // Reject negative monthlySalary, invalid salaryBasis, negative salaryAmount, or out-of-range OT settings
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      monthlySalary: -500,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      salaryBasis: "YEARLY",
      updatedAt: pastTime(400),
    })
  );
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      salaryAmount: -100,
      updatedAt: pastTime(300),
    })
  );
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      standardDailyHours: 0,
      updatedAt: pastTime(250),
    })
  );
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      standardDailyHours: 30,
      updatedAt: pastTime(200),
    })
  );
  await assertFails(
    mgrDb.collection("users").doc(MANAGER_UID).collection("employees").doc("emp_01").update({
      overtimeRateMultiplier: 8,
      updatedAt: pastTime(150),
    })
  );

  // Create EmployeeLink matching managerId_employeeId with standardDailyHours
  await assertSucceeds(
    mgrDb.collection("employee_links").doc(`${MANAGER_UID}_emp_01`).set({
      managerId: MANAGER_UID,
      employeeId: "emp_01",
      employeeEmail: EMP_EMAIL,
      employeeCode: "EMP-001",
      employeeName: "Rahul Kumar",
      role: "Technician",
      department: "Operations",
      shiftStart: "09:00",
      shiftEnd: "18:00",
      standardDailyHours: 9,
      workspaceName: "Apex Solutions",
      officeLabel: "Main Branch, MG Road",
      officeLatitude: 28.5706,
      officeLongitude: 77.3272,
      officeRadiusMeters: 300,
      requireWithinRadius: true,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-manager cannot tamper with Alice's employee link
  const bobDb = testEnv.authenticatedContext(OTHER_MGR_UID, {
    email: "bob@gmail.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    bobDb.collection("employee_links").doc(`${MANAGER_UID}_emp_01`).update({
      workspaceName: "Hijacked Corp",
      updatedAt: pastTime(500),
    })
  );
});

// 3. Verified Gmail Employee discovers workspace and marks live camera + GPS self-attendance
test("Verified Gmail employee can query own link, self check-in with camera & GPS, and check-out; cannot delete or hijack", async () => {
  await seedEmployeeAndLink();

  const empDb = testEnv.authenticatedContext(EMP_UID, {
    email: "Rahul@Gmail.com", // mixed case tests .lower() matching
    email_verified: true,
  }).firestore();

  // Discover own workspace via employee_links query
  await assertSucceeds(
    empDb.collection("employee_links").where("employeeEmail", "==", EMP_EMAIL).get()
  );

  // Unfiltered employee_links query must fail
  await assertFails(empDb.collection("employee_links").get());

  const attCol = empDb.collection("users").doc(MANAGER_UID).collection("attendance_records");
  const created = pastTime(10000);

  // Self Check-In with live camera Base64 & GPS coordinates
  await assertSucceeds(
    attCol.doc("2026-11-24_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeEmail: EMP_EMAIL,
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      dateKey: "2026-11-24",
      monthKey: "2026-11",
      status: "PRESENT",
      checkInMinutes: 545,
      checkInLatitude: 28.5708,
      checkInLongitude: 77.3271,
      checkInAddress: "Sector 18, Noida",
      checkInDistanceMeters: 25,
      withinOfficeRadius: true,
      checkInPhotoBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/",
      markedByRole: "EMPLOYEE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Query own attendance records (matches EmployeeViewModel)
  await assertSucceeds(attCol.where("employeeEmail", "==", EMP_EMAIL).get());

  // Employee cannot run unfiltered workspace list query
  await assertFails(attCol.where("dateKey", "==", "2026-11-24").get());

  // Self Check-Out with camera & GPS
  await assertSucceeds(
    attCol.doc("2026-11-24_emp_01").update({
      checkOutMinutes: 1085,
      checkOutLatitude: 28.5707,
      checkOutLongitude: 77.3270,
      checkOutAddress: "Sector 18, Noida",
      checkOutDistanceMeters: 18,
      checkOutPhotoBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/",
      updatedAt: pastTime(1000),
    })
  );

  // Employee cannot escalate/change their own status to ABSENT or tamper with checkInMinutes
  await assertFails(
    attCol.doc("2026-11-24_emp_01").update({
      status: "ABSENT",
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    attCol.doc("2026-11-24_emp_01").update({
      checkInMinutes: 500,
      updatedAt: pastTime(500),
    })
  );

  // Employee cannot delete their attendance record
  await assertFails(attCol.doc("2026-11-24_emp_01").delete());
});

// 4. Red Team: Email Spoofing Test (email_verified: false) & Cross-Employee Isolation
test("Unverified email spoofing and cross-employee attendance spoofing are strictly rejected", async () => {
  await seedEmployeeAndLink(MANAGER_UID, "emp_01", EMP_EMAIL);
  await seedEmployeeAndLink(MANAGER_UID, "emp_02", OTHER_EMP_EMAIL);

  // Attacker with matching email string but email_verified: false
  const spoofDb = testEnv.authenticatedContext("spoof_uid", {
    email: EMP_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("employee_links").where("employeeEmail", "==", EMP_EMAIL).get()
  );
  await assertFails(
    spoofDb.collection("users").doc(MANAGER_UID).collection("attendance_records").doc("2026-11-24_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeEmail: EMP_EMAIL,
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      dateKey: "2026-11-24",
      monthKey: "2026-11",
      status: "PRESENT",
      markedByRole: "EMPLOYEE",
      createdAt: pastTime(5000),
      updatedAt: pastTime(5000),
    })
  );

  // Verified Neha cannot mark attendance for Rahul (emp_01)
  const nehaDb = testEnv.authenticatedContext(OTHER_EMP_UID, {
    email: OTHER_EMP_EMAIL,
    email_verified: true,
  }).firestore();

  await assertFails(
    nehaDb.collection("users").doc(MANAGER_UID).collection("attendance_records").doc("2026-11-24_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeEmail: OTHER_EMP_EMAIL,
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      dateKey: "2026-11-24",
      monthKey: "2026-11",
      status: "PRESENT",
      markedByRole: "EMPLOYEE",
      createdAt: pastTime(5000),
      updatedAt: pastTime(5000),
    })
  );
});

// 5. Manager Payroll lifecycle & strict isolation from employees/other managers
test("Manager can create, update, query, and delete monthly payroll_records; employees and other managers are denied", async () => {
  await seedEmployeeAndLink(MANAGER_UID, "emp_01", EMP_EMAIL);

  const mgrDb = testEnv.authenticatedContext(MANAGER_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const payrollCol = mgrDb.collection("users").doc(MANAGER_UID).collection("payroll_records");
  const created = pastTime(10000);

  // Create PENDING payroll slip with bonus & advance
  await assertSucceeds(
    payrollCol.doc("2026-11_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeCode: "EMP-001",
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      monthKey: "2026-11",
      daysInMonth: 30,
      monthlySalary: 18000,
      paidDays: 25.5,
      unpaidDays: 4.5,
      attendanceEarned: 15300,
      overtimeBonus: 1200,
      advanceDeduction: 500,
      netPayable: 16000,
      status: "PENDING",
      note: "Diwali overtime included",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Manager lists monthly payrolls
  await assertSucceeds(payrollCol.where("monthKey", "==", "2026-11").get());

  // Mark as PAID via UPI
  await assertSucceeds(
    payrollCol.doc("2026-11_emp_01").update({
      status: "PAID",
      paymentMode: "UPI",
      paidDateKey: "2026-11-24",
      updatedAt: pastTime(1000),
    })
  );

  // Reject negative netPayable or invalid status
  await assertFails(
    payrollCol.doc("2026-11_emp_01").update({
      netPayable: -100,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    payrollCol.doc("2026-11_emp_01").update({
      status: "CANCELLED",
      updatedAt: pastTime(500),
    })
  );

  // Employee cannot read or tamper with manager payroll_records
  const empDb = testEnv.authenticatedContext(EMP_UID, {
    email: EMP_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(
    empDb.collection("users").doc(MANAGER_UID).collection("payroll_records").doc("2026-11_emp_01").get()
  );
  await assertFails(
    empDb.collection("users").doc(MANAGER_UID).collection("payroll_records").where("monthKey", "==", "2026-11").get()
  );

  // Other manager cannot read or delete Alice's payroll_records
  const bobDb = testEnv.authenticatedContext(OTHER_MGR_UID, {
    email: "bob@gmail.com",
    email_verified: true,
  }).firestore();
  await assertFails(
    bobDb.collection("users").doc(MANAGER_UID).collection("payroll_records").doc("2026-11_emp_01").delete()
  );

  // Owner manager can delete slip
  await assertSucceeds(payrollCol.doc("2026-11_emp_01").delete());

  // Weekly payroll slip (W_2026-11-23_emp_01)
  await assertSucceeds(
    payrollCol.doc("W_2026-11-23_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeCode: "EMP-001",
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      monthKey: "2026-11",
      periodType: "WEEKLY",
      periodKey: "W_2026-11-23",
      periodDays: 7,
      startDateKey: "2026-11-23",
      endDateKey: "2026-11-29",
      daysInMonth: 30,
      monthlySalary: 18000,
      paidDays: 6,
      unpaidDays: 1,
      attendanceEarned: 3600,
      overtimeBonus: 300,
      advanceDeduction: 0,
      netPayable: 3900,
      status: "PAID",
      paymentMode: "CASH",
      paidDateKey: "2026-11-29",
      createdAt: created,
      updatedAt: created,
    })
  );

  // 15-Day payroll slip (2026-11_H2_emp_01)
  await assertSucceeds(
    payrollCol.doc("2026-11_H2_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeCode: "EMP-001",
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      monthKey: "2026-11",
      periodType: "BIWEEKLY_15",
      periodKey: "2026-11_H2",
      periodDays: 15,
      startDateKey: "2026-11-16",
      endDateKey: "2026-11-30",
      daysInMonth: 30,
      monthlySalary: 18000,
      paidDays: 14.5,
      unpaidDays: 0.5,
      attendanceEarned: 8700,
      overtimeBonus: 0,
      advanceDeduction: 200,
      netPayable: 8500,
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Query by periodKey & attendance date range query
  await assertSucceeds(payrollCol.where("periodKey", "==", "W_2026-11-23").get());
  await assertSucceeds(payrollCol.where("periodKey", "==", "2026-11_H2").get());
  await assertSucceeds(
    mgrDb
      .collection("users")
      .doc(MANAGER_UID)
      .collection("attendance_records")
      .where("dateKey", ">=", "2026-11-16")
      .where("dateKey", "<=", "2026-11-30")
      .get()
  );

  // Reject mismatched periodKey vs doc ID
  await assertFails(
    payrollCol.doc("2026-11_H1_emp_01").set({
      userId: MANAGER_UID,
      employeeId: "emp_01",
      employeeCode: "EMP-001",
      employeeName: "Rahul Kumar",
      employeeDepartment: "Operations",
      monthKey: "2026-11",
      periodType: "BIWEEKLY_15",
      periodKey: "2026-11_H2",
      periodDays: 15,
      daysInMonth: 30,
      monthlySalary: 18000,
      paidDays: 15,
      unpaidDays: 0,
      attendanceEarned: 9000,
      overtimeBonus: 0,
      advanceDeduction: 0,
      netPayable: 9000,
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );
});

// 6. Subscription Plans & Payment Links: Owner-only global config, strict HTTPS/UPI validation, workspace isolation
test("Subscription plans & payment links enforce owner-only global writes, HTTPS URL validation, and workspace isolation", async () => {
  const OWNER_UID = "owner_siyaram_999";
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: "siyaramp138@gmail.com",
    email_verified: true,
  }).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID, {
    email: "alice@gmail.com",
    email_verified: true,
  }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const created = pastTime(10000);

  // Unauthenticated read fails
  await assertFails(unauthDb.collection("app_config").doc("subscription_plans").get());

  // App owner creates global 1 Month (₹500) / 3 Month (₹1500) / 1 Year (₹4500) plans & Paytm QR UPI
  await assertSucceeds(
    ownerDb.collection("app_config").doc("subscription_plans").set({
      updatedBy: OWNER_UID,
      merchantName: "StaffCheck",
      monthlyPrice: 500,
      quarterlyPrice: 1500,
      yearlyPrice: 4500,
      defaultPaymentLink: "https://rzp.io/l/staffcheck-pro",
      monthlyPaymentLink: "https://rzp.io/l/staffcheck-1m",
      quarterlyPaymentLink: "https://rzp.io/l/staffcheck-3m",
      yearlyPaymentLink: "https://rzp.io/l/staffcheck-1y",
      upiId: "paytmqraepd520upb@paytm",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject unsafe non-HTTPS URLs (javascript:, http://) and invalid UPI IDs
  await assertFails(
    ownerDb.collection("app_config").doc("subscription_plans").update({
      defaultPaymentLink: "javascript:alert(1)",
      updatedAt: pastTime(1000),
    })
  );
  await assertFails(
    ownerDb.collection("app_config").doc("subscription_plans").update({
      defaultPaymentLink: "http://insecure.example.com/pay",
      updatedAt: pastTime(900),
    })
  );
  await assertFails(
    ownerDb.collection("app_config").doc("subscription_plans").update({
      upiId: "not-a-valid-upi",
      updatedAt: pastTime(800),
    })
  );

  // Any signed-in Admin can read global subscription_plans, but CANNOT modify or list collection
  await assertSucceeds(mgrDb.collection("app_config").doc("subscription_plans").get());
  await assertFails(mgrDb.collection("app_config").get());
  await assertFails(
    mgrDb.collection("app_config").doc("subscription_plans").update({
      defaultPaymentLink: "https://attacker.example.com/steal",
      updatedAt: pastTime(500),
    })
  );

  // Manager can start a 7-Day Free Demo and later submit a paid plan UTR reference
  await assertSucceeds(
    mgrDb.collection("users").doc(MANAGER_UID).collection("subscription_config").doc("default").set({
      userId: MANAGER_UID,
      activePlanTier: "DEMO_7D",
      paymentStatus: "ACTIVE",
      paymentReference: "7-DAY-FREE-DEMO",
      paidAmount: 0,
      activatedDateKey: "2026-11-27",
      expiresDateKey: "2026-12-04",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    mgrDb.collection("users").doc(MANAGER_UID).collection("subscription_config").doc("default").update({
      activePlanTier: "QUARTERLY_3M",
      paymentStatus: "PENDING_VERIFICATION",
      paymentReference: "UTR432198765432",
      paidAmount: 1500,
      activatedDateKey: "2026-11-27",
      expiresDateKey: "2027-02-25",
      updatedAt: pastTime(200),
    })
  );

  // Cross-user access to workspace subscription_config is denied
  await assertFails(
    ownerDb.collection("users").doc(MANAGER_UID).collection("subscription_config").doc("default").get()
  );
});

