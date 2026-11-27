package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.auth.LoginRole
import com.example.auth.LoginRolePrefs
import com.example.auth.performSignOut
import com.example.data.UiState
import com.example.notifications.AttendanceReminderPrefs
import com.example.notifications.AttendanceReminderScheduler
import com.example.ui.AttendanceViewModel
import com.example.ui.components.TopBarAccountLogoutAction
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EmployeePortalShell
import com.example.ui.screens.PayrollScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.StaffScreen
import com.example.ui.screens.SubscriptionPlansSheet
import com.example.ui.screens.TodayScreen
import com.example.ui.theme.StaffCheckTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DASHBOARD(R.string.nav_dashboard, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    TODAY(R.string.nav_today, Icons.AutoMirrored.Filled.FactCheck, Icons.AutoMirrored.Outlined.FactCheck, "nav_today"),
    STAFF(R.string.nav_staff, Icons.Filled.Groups, Icons.Outlined.Groups, "nav_staff"),
    PAYROLL(R.string.nav_payroll, Icons.Filled.Payments, Icons.Outlined.Payments, "nav_payroll"),
    REPORTS(R.string.nav_reports, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AttendanceReminderScheduler.ensureNotificationChannel(this)
        val reminderSettings = AttendanceReminderPrefs.loadSettings(this)
        if (reminderSettings.enabled) {
            AttendanceReminderScheduler.scheduleAll(this, reminderSettings)
        }
        setContent {
            StaffCheckTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var activeRole by remember { mutableStateOf<LoginRole?>(LoginRolePrefs.getRole(context)) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser == null) {
                activeRole = null
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    val resolvedRole = activeRole
    if (user == null || resolvedRole == null) {
        AuthScreen(
            onAuthSuccess = { chosenRole ->
                activeRole = chosenRole
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        val handleSignOut: () -> Unit = {
            LoginRolePrefs.clearRole(context)
            AttendanceReminderPrefs.clearTrackedSession(context)
            activeRole = null
            performSignOut(
                credentialManager = credentialManager,
                scope = scope
            )
        }

        key(uid, resolvedRole) {
            val viewModel: AttendanceViewModel = viewModel(
                key = "${uid}_${resolvedRole.name}",
                factory = AttendanceViewModel.factory(uid, user.email)
            )

            // Hard defense-in-depth guard: if a signed-in Gmail belongs to an external Admin's
            // employee roster, strictly enforce Employee-only mode so they can never view Admin UI or add staff.
            val linksState by viewModel.myEmployeeLinksState.collectAsStateWithLifecycle()
            val isExternalEmployee = (linksState as? UiState.Success)?.data
                ?.any { it.active && it.managerId.isNotBlank() && it.managerId != uid } == true

            LaunchedEffect(isExternalEmployee, resolvedRole) {
                if (resolvedRole == LoginRole.ADMIN && isExternalEmployee) {
                    LoginRolePrefs.saveRole(context, LoginRole.EMPLOYEE)
                    activeRole = LoginRole.EMPLOYEE
                }
            }

            when {
                resolvedRole == LoginRole.EMPLOYEE || isExternalEmployee -> EmployeePortalShell(
                    viewModel = viewModel,
                    userDisplayName = user.displayName,
                    userEmail = user.email,
                    onSignOutClick = handleSignOut
                )
                linksState is UiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    com.example.ui.components.LoadingStateView("Verifying account access...")
                }
                else -> AdminWorkspaceShell(
                    viewModel = viewModel,
                    currentUserId = uid,
                    userDisplayName = user.displayName,
                    userEmail = user.email,
                    onSignOutClick = handleSignOut
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminWorkspaceShell(
    viewModel: AttendanceViewModel,
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?,
    onSignOutClick: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var addEmployeeTrigger by remember { mutableIntStateOf(0) }
    var showPlansSheet by remember { mutableStateOf(false) }
    var openPlansSetupTab by remember { mutableStateOf(false) }
    val subscriptionPlans by viewModel.effectiveSubscriptionPlans.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    if (selectedTab != AppTab.DASHBOARD) {
        BackHandler {
            selectedTab = AppTab.DASHBOARD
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
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "ADMIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        FilledTonalButton(
                            onClick = {
                                openPlansSetupTab = false
                                showPlansSheet = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("topbar_plans_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = stringResource(R.string.cd_open_subscription_plans),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_plans_topbar),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TopBarAccountLogoutAction(
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            roleLabel = "ADMIN PORTAL",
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
                        AppTab.entries.forEach { tab ->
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
                        AppTab.entries.forEach { tab ->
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
                        AppTab.DASHBOARD -> DashboardScreen(
                            viewModel = viewModel,
                            currentUserId = currentUserId,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onOpenRollCall = { selectedTab = AppTab.TODAY },
                            onShowSnackbar = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                        AppTab.TODAY -> TodayScreen(
                            viewModel = viewModel,
                            currentUserId = currentUserId,
                            onNavigateToAddEmployee = {
                                selectedTab = AppTab.STAFF
                                addEmployeeTrigger += 1
                            }
                        )
                        AppTab.STAFF -> StaffScreen(
                            viewModel = viewModel,
                            openAddDialogTrigger = addEmployeeTrigger,
                            onConsumeAddDialogTrigger = { addEmployeeTrigger = 0 }
                        )
                        AppTab.PAYROLL -> PayrollScreen(
                            viewModel = viewModel,
                            userDisplayName = userDisplayName
                        )
                        AppTab.REPORTS -> ReportsScreen(
                            viewModel = viewModel,
                            userDisplayName = userDisplayName,
                            userEmail = userEmail,
                            onSignOutClick = onSignOutClick,
                            onOpenSubscriptionPlans = { startInSetupTab ->
                                openPlansSetupTab = startInSetupTab
                                showPlansSheet = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showPlansSheet) {
        SubscriptionPlansSheet(
            plans = subscriptionPlans,
            isAppOwner = viewModel.isAppOwner,
            isSaving = isSaving,
            initialSetupTab = openPlansSetupTab,
            onStartFreeDemo = { onSuccess ->
                viewModel.startSevenDayFreeDemo(onSuccess = onSuccess)
            },
            onSaveConfig = { merchant, p1m, p3m, p1y, defLink, mLink, qLink, yLink, upi, onSuccess ->
                viewModel.saveSubscriptionPlanConfig(
                    merchantName = merchant,
                    monthlyPrice = p1m,
                    quarterlyPrice = p3m,
                    yearlyPrice = p1y,
                    defaultPaymentLink = defLink,
                    monthlyPaymentLink = mLink,
                    quarterlyPaymentLink = qLink,
                    yearlyPaymentLink = yLink,
                    upiId = upi,
                    onSuccess = onSuccess
                )
            },
            onSubmitPaymentReference = { tier, amount, ref, onSuccess ->
                viewModel.submitSubscriptionPayment(
                    planTier = tier,
                    paidAmount = amount,
                    paymentReference = ref,
                    onSuccess = onSuccess
                )
            },
            onMessage = { msg -> viewModel.notifyMessage(msg) },
            onDismiss = { showPlansSheet = false }
        )
    }
}
