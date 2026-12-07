package com.ffanalyzer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class FFDesignTokens(
    val isDark: Boolean,
    val backgroundPrimary: Color,
    val backgroundSecondary: Color,
    val glassSurface: Color,
    val glassHighlight: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val dangerSoftBg: Color
)

val LightFFTokens = FFDesignTokens(
    isDark = false,
    backgroundPrimary = Color(0xFFF7F8FA),
    backgroundSecondary = Color(0xFFFFFFFF),
    glassSurface = Color(0xB8FFFFFF), // rgba(255,255,255,0.72)
    glassHighlight = Color(0xCCFFFFFF),
    border = Color(0x12141E32), // rgba(20,30,50,0.07)
    textPrimary = Color(0xFF17191D),
    textSecondary = Color(0xFF777E89),
    textMuted = Color(0xFFA0A6AF),
    accent = Color(0xFF2563EB),
    success = Color(0xFF16A36A),
    warning = Color(0xFFD99A32),
    error = Color(0xFFDC5252),
    dangerSoftBg = Color(0x1ADC5252)
)

val DarkFFTokens = FFDesignTokens(
    isDark = true,
    backgroundPrimary = Color(0xFF0E1116),
    backgroundSecondary = Color(0xFF151922),
    glassSurface = Color(0xBA1A202C),
    glassHighlight = Color(0x18FFFFFF),
    border = Color(0x1EFFFFFF),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF3B82F6),
    success = Color(0xFF22C55E),
    warning = Color(0xFFF59E0B),
    error = Color(0xFFEF4444),
    dangerSoftBg = Color(0x24EF4444)
)

val LocalFFTokens = staticCompositionLocalOf { LightFFTokens }

object FFColors {
    val tokens: FFDesignTokens
        @Composable get() = LocalFFTokens.current
}

private val LightMaterialScheme = lightColorScheme(
    primary = LightFFTokens.accent,
    onPrimary = Color.White,
    secondary = LightFFTokens.success,
    background = LightFFTokens.backgroundPrimary,
    onBackground = LightFFTokens.textPrimary,
    surface = LightFFTokens.backgroundSecondary,
    onSurface = LightFFTokens.textPrimary,
    surfaceVariant = LightFFTokens.backgroundPrimary,
    onSurfaceVariant = LightFFTokens.textSecondary,
    outline = LightFFTokens.border,
    error = LightFFTokens.error
)

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkFFTokens.accent,
    onPrimary = Color.White,
    secondary = DarkFFTokens.success,
    background = DarkFFTokens.backgroundPrimary,
    onBackground = DarkFFTokens.textPrimary,
    surface = DarkFFTokens.backgroundSecondary,
    onSurface = DarkFFTokens.textPrimary,
    surfaceVariant = DarkFFTokens.backgroundPrimary,
    onSurfaceVariant = DarkFFTokens.textSecondary,
    outline = DarkFFTokens.border,
    error = DarkFFTokens.error
)

private val FFTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun FFAnalyzerTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val tokens = if (darkTheme) DarkFFTokens else LightFFTokens
    val scheme = if (darkTheme) DarkMaterialScheme else LightMaterialScheme

    CompositionLocalProvider(LocalFFTokens provides tokens) {
        MaterialTheme(
            colorScheme = scheme,
            typography = FFTypography,
            content = content
        )
    }
}
