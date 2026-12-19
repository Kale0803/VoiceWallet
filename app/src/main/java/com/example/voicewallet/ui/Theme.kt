package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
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

// Палитра тёмной темы: фон #0B0F0E, карточки #151C19 с обводкой #242E2A, нижняя панель #111715,
// акцент #10B981 (доходы, активные элементы), расходы #F43F5E, текст #F8FAFC / #8B9A94.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF10B981),
    onPrimary = Color(0xFF03271B),
    primaryContainer = Color(0xFF12352B),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFF8B9A94),
    onSecondary = Color(0xFF0B0F0E),
    secondaryContainer = Color(0xFF1A2A24),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF0B0F0E),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0F0E),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF1B2420),
    onSurfaceVariant = Color(0xFF8B9A94),
    surfaceContainerLowest = Color(0xFF080B0A),
    surfaceContainerLow = Color(0xFF151C19),
    surfaceContainer = Color(0xFF111715),
    surfaceContainerHigh = Color(0xFF1B2420),
    surfaceContainerHighest = Color(0xFF222C28),
    outline = Color(0xFF5E6B65),
    outlineVariant = Color(0xFF242E2A),
    error = Color(0xFFF43F5E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF4A1522),
    onErrorContainer = Color(0xFFFFD9DF),
)

/** Табличные цифры ("tnum"): суммы в столбцах не «прыгают» по ширине. Шрифт — системный без засечек (Roboto). */
private fun TextStyle.tnum() = copy(fontFeatureSettings = "tnum")

private val base = Typography()

private val AppTypography = Typography(
    displayLarge = base.displayLarge.tnum(),
    displayMedium = base.displayMedium.tnum(),
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1).sp,
    ).tnum(),
    headlineLarge = base.headlineLarge.tnum(),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp,
    ).tnum(),
    headlineSmall = base.headlineSmall.tnum(),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp,
    ).tnum(),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp,
    ).tnum(),
    titleSmall = base.titleSmall.tnum(),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp).tnum(),
    bodyMedium = base.bodyMedium.tnum(),
    bodySmall = base.bodySmall.tnum(),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp,
    ).tnum(),
    labelMedium = base.labelMedium.tnum(),
    labelSmall = base.labelSmall.tnum(),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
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

/** Карточка по макету: фон поверхности и обводка 1dp. Крупные карточки 20–24dp, строки и чипы 12–16dp. */
@Composable
fun Modifier.appCard(shape: Shape = RoundedCornerShape(20.dp)): Modifier {
    val cs = MaterialTheme.colorScheme
    return this
        .background(cs.surfaceContainerLow, shape)
        .border(1.dp, cs.outlineVariant, shape)
}
