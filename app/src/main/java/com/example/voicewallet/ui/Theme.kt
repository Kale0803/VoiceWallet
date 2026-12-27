package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Дизайн-система VoiceWallet.
 * Индиго — фирменный цвет (кнопки, выбранное). Зелёный означает только доход, коралловый только расход.
 */

private val LightColors = lightColorScheme(
    primary = Color(0xFF4B45D6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E8FD),
    onPrimaryContainer = Color(0xFF221D8C),
    secondary = Color(0xFF5F6272),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9E8FD),
    onSecondaryContainer = Color(0xFF221D8C),
    tertiary = Color(0xFFB86E00),
    background = Color(0xFFF5F5F8),
    onBackground = Color(0xFF101118),
    surface = Color(0xFFF5F5F8),
    onSurface = Color(0xFF101118),
    surfaceVariant = Color(0xFFE9E9F0),
    onSurfaceVariant = Color(0xFF5F6272),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEDEDF2),
    surfaceContainerHigh = Color(0xFFE8E8EF),
    surfaceContainerHighest = Color(0xFFE2E2EA),
    inverseSurface = Color(0xFF1C1D26),
    inverseOnSurface = Color(0xFFF4F4F8),
    inversePrimary = Color(0xFFB7B4FF),
    outline = Color(0xFF8B8E9C),
    outlineVariant = Color(0xFFE5E5EC),
    error = Color(0xFFC9303A),
    onError = Color.White,
    errorContainer = Color(0xFFFDE5E6),
    onErrorContainer = Color(0xFF7A0F13),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9D99FF),
    onPrimary = Color(0xFF15113F),
    primaryContainer = Color(0xFF2B2866),
    onPrimaryContainer = Color(0xFFE4E2FF),
    secondary = Color(0xFF9B9EAE),
    onSecondary = Color(0xFF0C0D11),
    secondaryContainer = Color(0xFF2B2866),
    onSecondaryContainer = Color(0xFFE4E2FF),
    tertiary = Color(0xFFFFC24D),
    background = Color(0xFF0C0D11),
    onBackground = Color(0xFFF4F4F8),
    surface = Color(0xFF0C0D11),
    onSurface = Color(0xFFF4F4F8),
    surfaceVariant = Color(0xFF252732),
    onSurfaceVariant = Color(0xFF9B9EAE),
    surfaceContainerLowest = Color(0xFF08090C),
    surfaceContainerLow = Color(0xFF16171D),
    surfaceContainer = Color(0xFF1D1F27),
    surfaceContainerHigh = Color(0xFF252732),
    surfaceContainerHighest = Color(0xFF2E313D),
    inverseSurface = Color(0xFFE9E9F0),
    inverseOnSurface = Color(0xFF16171D),
    inversePrimary = Color(0xFF4B45D6),
    outline = Color(0xFF5C5F70),
    outlineVariant = Color(0xFF262833),
    error = Color(0xFFFF7A85),
    onError = Color(0xFF3D0006),
    errorContainer = Color(0xFF47161E),
    onErrorContainer = Color(0xFFFFDADD),
)

/** Цвета, которых нет в Material: деньги и «карта кошелька». income/expense — для текста, *Fill — для графиков. */
@Immutable
data class AppColors(
    val isDark: Boolean,
    val income: Color,
    val expense: Color,
    val incomeFill: Color,
    val expenseFill: Color,
    val incomeSoft: Color,
    val expenseSoft: Color,
    val hero: List<Color>,
    /** Градиент главной кнопки «Сказать»; белый текст на нём читается в обеих темах. */
    val accent: List<Color>,
)

private val LightAppColors = AppColors(
    isDark = false,
    income = Color(0xFF067A59),
    expense = Color(0xFFC9303A),
    incomeFill = Color(0xFF0B9E74),
    expenseFill = Color(0xFFE5484D),
    incomeSoft = Color(0xFFDDF5EC),
    expenseSoft = Color(0xFFFDE5E6),
    hero = listOf(Color(0xFF232058), Color(0xFF3F35B8), Color(0xFF6B4BE0)),
    accent = listOf(Color(0xFF4B45D6), Color(0xFF7248E0)),
)

private val DarkAppColors = AppColors(
    isDark = true,
    income = Color(0xFF3DD9A4),
    expense = Color(0xFFFF7A85),
    incomeFill = Color(0xFF1F9D74),
    expenseFill = Color(0xFFE8606E),
    incomeSoft = Color(0xFF10322A),
    expenseSoft = Color(0xFF3A1A20),
    hero = listOf(Color(0xFF1C1A45), Color(0xFF322A8C), Color(0xFF5139AE)),
    accent = listOf(Color(0xFF5B54E0), Color(0xFF8257E8)),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

val appColors: AppColors
    @Composable @ReadOnlyComposable get() = LocalAppColors.current

/** Табличные цифры ("tnum"): суммы в столбцах не «прыгают» по ширине. Шрифт — системный (Roboto, есть ң ө ү). */
private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
    fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp,
    fontFeatureSettings = "tnum",
)

private val AppTypography = Typography(
    displayLarge = style(52, 60, FontWeight.Bold, -1.5),
    displayMedium = style(44, 52, FontWeight.Bold, -1.2),
    displaySmall = style(38, 46, FontWeight.Bold, -1.0),
    headlineLarge = style(32, 40, FontWeight.Bold, -0.8),
    headlineMedium = style(28, 34, FontWeight.Bold, -0.6),
    headlineSmall = style(22, 28, FontWeight.Bold, -0.3),
    titleLarge = style(20, 26, FontWeight.SemiBold, -0.2),
    titleMedium = style(16, 22, FontWeight.SemiBold),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 23, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 17, FontWeight.Normal, 0.1),
    labelLarge = style(14, 20, FontWeight.SemiBold),
    labelMedium = style(12, 16, FontWeight.Medium, 0.2),
    labelSmall = style(11, 15, FontWeight.Medium, 0.2),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/* Радиусы и отступы кратны 4dp. */
val HeroShape = RoundedCornerShape(28.dp)
val CardShape: Shape = RoundedCornerShape(24.dp)
val TileShape = RoundedCornerShape(16.dp)
val SheetShape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Composable
fun VoiceWalletTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalAppColors provides if (dark) DarkAppColors else LightAppColors) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Поверхность карточки: в светлой теме мягкая тень без рамок, в тёмной тонкая обводка. */
@Composable
fun Modifier.appCard(shape: Shape = CardShape): Modifier {
    val cs = MaterialTheme.colorScheme
    return if (LocalAppColors.current.isDark) {
        background(cs.surfaceContainerLow, shape).border(1.dp, cs.outlineVariant, shape)
    } else {
        shadow(10.dp, shape, clip = false, ambientColor = Color(0x1A1B1C3A), spotColor = Color(0x261B1C3A))
            .background(cs.surfaceContainerLow, shape)
    }
}
