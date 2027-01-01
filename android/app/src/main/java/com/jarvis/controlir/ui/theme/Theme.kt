package com.jarvis.controlir.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class ColorOsPalette(
    val canvas: Color,
    val card: Color,
    val cardAlt: Color,
    val border: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val warning: Color,
    val warningSoft: Color
)

val LightColorOs = ColorOsPalette(
    canvas = Color(0xFFF5F6FA),
    card = Color(0xFFFFFFFF),
    cardAlt = Color(0xFFEDF0F7),
    border = Color(0xFFE4E7F0),
    ink = Color(0xFF11141D),
    muted = Color(0xFF667085),
    accent = Color(0xFF1677FF),
    accentSoft = Color(0xFFEBF3FF),
    success = Color(0xFF10B981),
    successSoft = Color(0xFFE7F8F1),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0xFFFEECEC),
    warning = Color(0xFFF59E0B),
    warningSoft = Color(0xFFFEF6E4)
)

val DarkColorOs = ColorOsPalette(
    canvas = Color(0xFF0D0F14),
    card = Color(0xFF161A23),
    cardAlt = Color(0xFF202634),
    border = Color(0xFF262D3E),
    ink = Color(0xFFF3F5FA),
    muted = Color(0xFF8E98AE),
    accent = Color(0xFF4C96FF),
    accentSoft = Color(0xFF182842),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF122C24),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF331B1E),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF302614)
)

val LocalColorOs = staticCompositionLocalOf { LightColorOs }

private val ColorOsTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun JarvisControlIrTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkColorOs else LightColorOs
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.cardAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.canvas,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.cardAlt,
            onSurfaceVariant = palette.muted,
            outline = palette.border,
            error = palette.danger
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalColorOs provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ColorOsTypography,
            content = content
        )
    }
}
