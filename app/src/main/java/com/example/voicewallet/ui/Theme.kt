package com.example.voicewallet.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF0E9F6E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5F5E8),
    onPrimaryContainer = Color(0xFF053D2B),
    secondary = Color(0xFF4A6A5E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5E8),
    onSecondaryContainer = Color(0xFF053D2B),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFFF4F7F5),
    onBackground = Color(0xFF0F1713),
    surface = Color(0xFFF4F7F5),
    onSurface = Color(0xFF0F1713),
    surfaceVariant = Color(0xFFE4ECE8),
    onSurfaceVariant = Color(0xFF55635C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFECF2EF),
    surfaceContainerHigh = Color(0xFFE6EDE9),
    surfaceContainerHighest = Color(0xFFDDE6E1),
    outline = Color(0xFF8A9690),
    outlineVariant = Color(0xFFD7E0DB),
    error = Color(0xFFE5484D),
    onError = Color.White,
    errorContainer = Color(0xFFFFE3E4),
    onErrorContainer = Color(0xFF5A0A0D),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF0E3B2C),
    onPrimaryContainer = Color(0xFFB9F2DA),
    secondary = Color(0xFF9BC4B3),
    onSecondary = Color(0xFF0B2E22),
    secondaryContainer = Color(0xFF16382C),
    onSecondaryContainer = Color(0xFFC6EBDA),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF0A0F0D),
    onBackground = Color(0xFFE6EEEA),
    surface = Color(0xFF0A0F0D),
    onSurface = Color(0xFFE6EEEA),
    surfaceVariant = Color(0xFF1D2723),
    onSurfaceVariant = Color(0xFF9AA8A1),
    surfaceContainerLowest = Color(0xFF070B09),
    surfaceContainerLow = Color(0xFF111916),
    surfaceContainer = Color(0xFF151E1A),
    surfaceContainerHigh = Color(0xFF1B2521),
    surfaceContainerHighest = Color(0xFF222D28),
    outline = Color(0xFF6E7B75),
    outlineVariant = Color(0xFF26322D),
    error = Color(0xFFFF7A80),
    onError = Color(0xFF4A0A0D),
    errorContainer = Color(0xFF4A1519),
    onErrorContainer = Color(0xFFFFD9DA),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1).sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VoiceWalletTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
