package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class AttendanceSemanticColors(
    val present: Color,
    val presentContainer: Color,
    val late: Color,
    val lateContainer: Color,
    val halfDay: Color,
    val halfDayContainer: Color,
    val absent: Color,
    val absentContainer: Color,
    val leave: Color,
    val leaveContainer: Color,
    val unmarked: Color,
    val unmarkedContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroAccent: Color
)

private val LightSemanticColors = AttendanceSemanticColors(
    present = PresentGreen,
    presentContainer = PresentGreenContainer,
    late = LateAmber,
    lateContainer = LateAmberContainer,
    halfDay = HalfDayBlue,
    halfDayContainer = HalfDayBlueContainer,
    absent = AbsentRed,
    absentContainer = AbsentRedContainer,
    leave = LeaveIndigo,
    leaveContainer = LeaveIndigoContainer,
    unmarked = UnmarkedSlate,
    unmarkedContainer = UnmarkedSlateContainer,
    heroStart = ForestTeal900,
    heroEnd = ForestTeal700,
    heroAccent = WarmAmber500
)

private val DarkSemanticColors = AttendanceSemanticColors(
    present = PresentGreenDark,
    presentContainer = PresentGreenContainerDark,
    late = LateAmberDark,
    lateContainer = LateAmberContainerDark,
    halfDay = HalfDayBlueDark,
    halfDayContainer = HalfDayBlueContainerDark,
    absent = AbsentRedDark,
    absentContainer = AbsentRedContainerDark,
    leave = LeaveIndigoDark,
    leaveContainer = LeaveIndigoContainerDark,
    unmarked = UnmarkedSlateDark,
    unmarkedContainer = UnmarkedSlateContainerDark,
    heroStart = Color(0xFF0A2E2A),
    heroEnd = Color(0xFF134842),
    heroAccent = WarmAmber500
)

val LocalAttendanceColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = ForestTeal900,
    onPrimary = Color.White,
    primaryContainer = ForestTeal100,
    onPrimaryContainer = ForestTeal900,
    secondary = WarmAmber600,
    onSecondary = Color.White,
    secondaryContainer = WarmAmber100,
    onSecondaryContainer = WarmAmber900,
    tertiary = HalfDayBlue,
    onTertiary = Color.White,
    tertiaryContainer = HalfDayBlueContainer,
    onTertiaryContainer = HalfDayBlue,
    background = IvoryBackground,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SoftSurfaceVariant,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = Color(0xFFFAFBF9),
    surfaceContainer = Color(0xFFF2F5F1),
    surfaceContainerHigh = Color(0xFFEBEFE9),
    surfaceContainerHighest = Color(0xFFE2E8E1),
    outline = WarmOutline,
    outlineVariant = SubtleOutlineVariant,
    error = AbsentRed,
    onError = Color.White,
    errorContainer = AbsentRedContainer,
    onErrorContainer = AbsentRed
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = HalfDayBlueDark,
    onTertiary = Color(0xFF042233),
    tertiaryContainer = HalfDayBlueContainerDark,
    onTertiaryContainer = HalfDayBlueDark,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF08100E),
    surfaceContainerLow = Color(0xFF0F1B19),
    surfaceContainer = Color(0xFF142421),
    surfaceContainerHigh = Color(0xFF1C2F2B),
    surfaceContainerHighest = Color(0xFF243B36),
    outline = DarkOutline,
    outlineVariant = Color(0xFF203430),
    error = AbsentRedDark,
    onError = Color(0xFF3F0C0C),
    errorContainer = AbsentRedContainerDark,
    onErrorContainer = AbsentRedDark
)

val StaffCheckShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun StaffCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAttendanceColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = StaffCheckTypography,
            shapes = StaffCheckShapes,
            content = content
        )
    }
}
