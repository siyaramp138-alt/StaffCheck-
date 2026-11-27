package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.LoginRole
import com.example.auth.LoginRolePrefs
import com.example.auth.attemptAutoSignIn
import com.example.auth.onGoogleSignInClicked
import com.example.auth.performSignOut
import com.example.data.AttendanceRepository
import com.example.ui.components.DeveloperCreditCard
import com.example.ui.theme.LocalAttendanceColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private enum class AuthPortalStep {
    CHOOSER,
    EMPLOYEE_LOGIN,
    ADMIN_LOGIN
}

@Composable
fun AuthScreen(
    onAuthSuccess: (LoginRole) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val repository = remember(context) { AttendanceRepository(context) }

    var portalStep by rememberSaveable { mutableStateOf(AuthPortalStep.CHOOSER) }
    var isLoading by remember { mutableStateOf(false) }
    var isCheckingSession by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var suggestEmployeeSwitch by remember { mutableStateOf(false) }

    // Only attempt silent auto-sign-in if a previously chosen role exists in prefs;
    // after explicit Sign Out, let the user choose Employee Login vs Admin Login cleanly.
    LaunchedEffect(Unit) {
        val savedRole = LoginRolePrefs.getRole(context)
        if (savedRole != null) {
            isCheckingSession = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {
                    scope.launch {
                        val user = Firebase.auth.currentUser
                        val finalRole = if (
                            savedRole == LoginRole.ADMIN &&
                            user != null &&
                            repository.isExternalEmployeeAccount(user.uid, user.email)
                        ) {
                            LoginRolePrefs.saveRole(context, LoginRole.EMPLOYEE)
                            LoginRole.EMPLOYEE
                        } else {
                            savedRole
                        }
                        isCheckingSession = false
                        onAuthSuccess(finalRole)
                    }
                },
                onUnauthenticated = {
                    isCheckingSession = false
                }
            )
        }
    }

    if (portalStep != AuthPortalStep.CHOOSER) {
        BackHandler {
            if (!isLoading) {
                errorMessage = null
                suggestEmployeeSwitch = false
                portalStep = AuthPortalStep.CHOOSER
            }
        }
    }

    fun startRoleGoogleSignIn(role: LoginRole) {
        errorMessage = null
        suggestEmployeeSwitch = false
        isLoading = true
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = {
                scope.launch {
                    val user = Firebase.auth.currentUser
                    if (role == LoginRole.ADMIN && user != null) {
                        val isEmployeeOnly = repository.isExternalEmployeeAccount(user.uid, user.email)
                        if (isEmployeeOnly) {
                            // Strictly block Employee Gmail IDs from entering Admin Portal
                            LoginRolePrefs.clearRole(context)
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                onSignOutComplete = {
                                    isLoading = false
                                    suggestEmployeeSwitch = true
                                    errorMessage = "This Gmail ID (${user.email ?: ""}) is registered as an Employee account. Employee IDs can only login from the Employee Login option."
                                }
                            )
                            return@launch
                        }
                    }
                    LoginRolePrefs.saveRole(context, role)
                    isLoading = false
                    onAuthSuccess(role)
                }
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            onAuthCancelled = {
                isLoading = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        when (portalStep) {
            AuthPortalStep.CHOOSER -> {
                PortalChooserContent(
                    isCheckingSession = isCheckingSession,
                    onSelectEmployee = {
                        errorMessage = null
                        portalStep = AuthPortalStep.EMPLOYEE_LOGIN
                    },
                    onSelectAdmin = {
                        errorMessage = null
                        portalStep = AuthPortalStep.ADMIN_LOGIN
                    }
                )
            }

            AuthPortalStep.EMPLOYEE_LOGIN -> {
                DedicatedRoleLoginPage(
                    role = LoginRole.EMPLOYEE,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    suggestEmployeeSwitch = false,
                    onBack = {
                        errorMessage = null
                        suggestEmployeeSwitch = false
                        portalStep = AuthPortalStep.CHOOSER
                    },
                    onSwitchRole = {
                        errorMessage = null
                        suggestEmployeeSwitch = false
                        portalStep = AuthPortalStep.ADMIN_LOGIN
                    },
                    onSignInClick = { startRoleGoogleSignIn(LoginRole.EMPLOYEE) }
                )
            }

            AuthPortalStep.ADMIN_LOGIN -> {
                DedicatedRoleLoginPage(
                    role = LoginRole.ADMIN,
                    isLoading = isLoading,
                    errorMessage = errorMessage,
                    suggestEmployeeSwitch = suggestEmployeeSwitch,
                    onBack = {
                        errorMessage = null
                        suggestEmployeeSwitch = false
                        portalStep = AuthPortalStep.CHOOSER
                    },
                    onSwitchRole = {
                        errorMessage = null
                        suggestEmployeeSwitch = false
                        portalStep = AuthPortalStep.EMPLOYEE_LOGIN
                    },
                    onSignInClick = { startRoleGoogleSignIn(LoginRole.ADMIN) }
                )
            }
        }
    }
}

@Composable
private fun PortalChooserContent(
    isCheckingSession: Boolean,
    onSelectEmployee: () -> Unit,
    onSelectAdmin: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = semantic.heroStart
            ) {
                Box(
                    modifier = Modifier.padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Badge,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "WORKFORCE ATTENDANCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(24.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_auth_hero_1795517333793),
                contentDescription = stringResource(R.string.cd_auth_hero),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                semantic.heroStart.copy(alpha = 0.86f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                Text(
                    text = "Choose how to sign in",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Separate portals for Employee self-attendance and Admin team management.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }

        if (isCheckingSession) {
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
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.4.dp)
                    Text(
                        text = "Restoring your previous session...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "SELECT LOGIN PORTAL",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Employee Portal Card
            PortalChoiceCard(
                icon = Icons.Rounded.Person,
                badgeText = "EMPLOYEE ONLY",
                title = stringResource(R.string.role_employee_login),
                subtitle = "Sign in with your Gmail ID to mark your own Clock In, Clock Out, GPS & live selfie attendance.",
                accentColor = semantic.present,
                accentBg = semantic.presentContainer,
                enabled = !isCheckingSession,
                tag = "open_employee_login_button",
                onClick = onSelectEmployee
            )

            // Admin / Manager Portal Card
            PortalChoiceCard(
                icon = Icons.Rounded.AdminPanelSettings,
                badgeText = "ADMIN & MANAGER",
                title = stringResource(R.string.role_admin_login),
                subtitle = "Manage staff roster, add employee Gmail IDs, set office geofence, and review daily roll call & reports.",
                accentColor = MaterialTheme.colorScheme.primary,
                accentBg = MaterialTheme.colorScheme.primaryContainer,
                enabled = !isCheckingSession,
                tag = "open_admin_login_button",
                onClick = onSelectAdmin
            )
        }

        DeveloperCreditCard()
    }
}

@Composable
private fun PortalChoiceCard(
    icon: ImageVector,
    badgeText: String,
    title: String,
    subtitle: String,
    accentColor: Color,
    accentBg: Color,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.35f))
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
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentBg
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DedicatedRoleLoginPage(
    role: LoginRole,
    isLoading: Boolean,
    errorMessage: String?,
    suggestEmployeeSwitch: Boolean,
    onBack: () -> Unit,
    onSwitchRole: () -> Unit,
    onSignInClick: () -> Unit
) {
    val semantic = LocalAttendanceColors.current
    val isEmployee = role == LoginRole.EMPLOYEE

    val heroStart = if (isEmployee) Color(0xFF065F46) else semantic.heroStart
    val heroEnd = if (isEmployee) Color(0xFF0F766E) else Color(0xFF1E293B)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            // Top Back Navigation Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        enabled = !isLoading,
                        modifier = Modifier.testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to role selection"
                        )
                    }
                    Text(
                        text = if (isEmployee) "Employee Portal" else "Admin Portal",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                TextButton(
                    onClick = onSwitchRole,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("switch_login_role_button")
                ) {
                    Text(if (isEmployee) "Admin Login?" else "Employee Login?")
                }
            }

            // Role-Specific Hero Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(heroStart, heroEnd)))
                    .padding(22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isEmployee) Icons.Rounded.Person else Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = semantic.heroAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isEmployee) "EMPLOYEE SELF-ATTENDANCE" else "ADMIN & MANAGER WORKSPACE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Text(
                        text = if (isEmployee) {
                            "Employee Attendance Login"
                        } else {
                            "Admin & Manager Login"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )

                    Text(
                        text = if (isEmployee) {
                            "Sign in with the Gmail ID registered by your Admin. You will only see your own attendance punch, GPS check-in, and personal history."
                        } else {
                            "Sign in with your Admin Google account to manage your team roster, link employee Gmail IDs, set office GPS geofence, and monitor reports."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            // Role-Specific Access Scope Card
            Card(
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
                    Text(
                        text = if (isEmployee) "YOUR EMPLOYEE ACCESS" else "ADMIN CAPABILITIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isEmployee) {
                        AuthFeatureRow(
                            icon = Icons.Rounded.Schedule,
                            title = "Personal Clock In & Clock Out",
                            subtitle = "One-tap attendance punch capturing your live GPS coordinates and exact timestamp."
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.CameraAlt,
                            title = "Live Selfie Camera Verification",
                            subtitle = "Verify your presence with a real-time camera selfie inside your office zone."
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "Employee-Only View",
                            subtitle = "Focused strictly on your own attendance & history — no admin panels or other staff data."
                        )
                    } else {
                        AuthFeatureRow(
                            icon = Icons.Rounded.Groups,
                            title = "Full Team Roll Call & Roster",
                            subtitle = "Add employees, assign Gmail IDs for self-login, and manage daily attendance."
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.LocationOn,
                            title = "Office GPS Geofence Rules",
                            subtitle = "Configure your office coordinates and allowed check-in radius."
                        )
                        AuthFeatureRow(
                            icon = Icons.Rounded.Assessment,
                            title = "Monthly Reports & Audit Proof",
                            subtitle = "Review employee selfies, GPS addresses, hours worked, and monthly summaries."
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (suggestEmployeeSwitch) {
                            Button(
                                onClick = onSwitchRole,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("redirect_to_employee_login_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = semantic.present,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = "Go to Employee Login",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onSignInClick,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag(if (isEmployee) "employee_google_sign_in_button" else "admin_google_sign_in_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isEmployee) semantic.present else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Signing in...",
                        style = MaterialTheme.typography.labelLarge
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AlternateEmail,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(
                            if (isEmployee) R.string.sign_in_employee_gmail else R.string.sign_in_admin_google
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(8.dp)
                    .size(18.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
