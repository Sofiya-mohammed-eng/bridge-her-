package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SafeHerDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = PureWhite,
    primaryContainer = DeepViolet,
    onPrimaryContainer = SoftLavenderMist,
    secondary = SubtleLavender,
    onSecondary = MidnightNavy,
    secondaryContainer = HighNavyContainer,
    onSecondaryContainer = SoftLavenderMist,
    tertiary = ShieldGlowCyan,
    onTertiary = MidnightNavy,
    background = MidnightNavy,
    onBackground = PureWhite,
    surface = DeepNavySurface,
    onSurface = PureWhite,
    surfaceVariant = ElevatedNavyCard,
    onSurfaceVariant = MutedSlateLavender,
    outline = Color(0xFF344173),
    outlineVariant = Color(0xFF232D54),
    error = RiskHighColor,
    onError = PureWhite,
    errorContainer = RiskHighContainer,
    onErrorContainer = RiskHighOnContainer
)

private val SafeHerLightColorScheme = lightColorScheme(
    primary = DeepViolet,
    onPrimary = PureWhite,
    primaryContainer = SoftLavenderMist,
    onPrimaryContainer = MidnightNavy,
    secondary = ElectricViolet,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFE7DFFE),
    onSecondaryContainer = MidnightNavy,
    tertiary = Color(0xFF0284C7),
    onTertiary = PureWhite,
    background = SoftWhiteSurface,
    onBackground = MidnightNavy,
    surface = LightLavenderCard,
    onSurface = MidnightNavy,
    surfaceVariant = Color(0xFFEDE8FA),
    onSurfaceVariant = Color(0xFF475073),
    outline = LightLavenderBorder,
    outlineVariant = Color(0xFFE8E2FA),
    error = Color(0xFFDC2626),
    onError = PureWhite,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val SafeHerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SafeHerTheme(
    darkTheme: Boolean = true, // Cybersecurity dark navy primary aesthetic; light mode supported via toggle if needed
    useSystemTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = if (useSystemTheme) isSystemInDarkTheme() else darkTheme
    val colorScheme = if (isDark) SafeHerDarkColorScheme else SafeHerLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SafeHerTypography,
        shapes = SafeHerShapes,
        content = content
    )
}
