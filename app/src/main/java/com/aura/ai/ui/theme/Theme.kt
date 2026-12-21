package com.aura.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ---- Brand palette ----------------------------------------------------------
object AuraColors {
    val Background = Color(0xFF060A14)
    val BackgroundElevated = Color(0xFF0A1020)
    val Surface = Color(0xFF0C1222)
    val SurfaceHigh = Color(0xFF121A2E)
    val Cyan = Color(0xFF22D3EE)
    val CyanSoft = Color(0xFF67E8F9)
    val Purple = Color(0xFFA855F7)
    val PurpleSoft = Color(0xFFC084FC)
    val TextPrimary = Color(0xFFE6F1FF)
    val TextSecondary = Color(0xFF93A7C8)
    val TextMuted = Color(0xFF5F7396)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFFF6B8A)
    val GlassBorder = Color(0x33FFFFFF)
    val GlassFill = Color(0x12FFFFFF)
}

private val AuraColorScheme = darkColorScheme(
    primary = AuraColors.Cyan,
    onPrimary = Color(0xFF00212B),
    primaryContainer = Color(0xFF00394A),
    onPrimaryContainer = Color(0xFFB8EAFF),
    secondary = AuraColors.Purple,
    onSecondary = Color(0xFF2B0A45),
    secondaryContainer = Color(0xFF3B1460),
    onSecondaryContainer = Color(0xFFEDD9FF),
    tertiary = AuraColors.CyanSoft,
    background = AuraColors.Background,
    onBackground = AuraColors.TextPrimary,
    surface = AuraColors.Surface,
    onSurface = AuraColors.TextPrimary,
    surfaceVariant = AuraColors.SurfaceHigh,
    onSurfaceVariant = AuraColors.TextSecondary,
    surfaceContainerLowest = Color(0xFF070B16),
    surfaceContainerLow = AuraColors.Surface,
    surfaceContainer = AuraColors.SurfaceHigh,
    surfaceContainerHigh = Color(0xFF16203A),
    surfaceContainerHighest = Color(0xFF1C2745),
    outline = Color(0xFF33415C),
    outlineVariant = Color(0xFF24304A),
    error = AuraColors.Danger,
    onError = Color(0xFF3A0010),
)

private val AuraTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.3.sp,
    ),
)

/**
 * AURA's always-dark, midnight + cyan/purple identity.
 * (The system dark flag is intentionally ignored — brand is fixed dark.)
 */
@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    @Suppress("UNUSED_EXPRESSION")
    isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = AuraColorScheme,
        typography = AuraTypography,
        content = content,
    )
}
