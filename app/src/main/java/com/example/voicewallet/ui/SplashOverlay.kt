package com.example.voicewallet.ui

import android.app.Activity
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.PI
import kotlin.math.sin

private val SplashBackground = Color(0xFF161513)
private val SplashMark = Color(0xFFF6F2E9)
private val SplashAmber = Color(0xFFFF8A3D)

/** Шкала времени анимации логотипа: в этих единицах заданы все её части. */
internal const val SPLASH_ANIMATION_MS = 1_100
private const val SPLASH_FADE_MS = 220
/** Сколько длится проигрывание этой шкалы: чуть медленнее, чтобы успеть рассмотреть. Всего около 1,9 с. */
private const val SPLASH_PLAY_MS = 1_700

// Те же контуры, что и в значке приложения (поле 512×512).
private const val BODY = "M129 172A21.25 21.25 0 0 1 150.25 150.75H327.75A20.75 20.75 0 0 1 348.5 171.5H336.5V171.25" +
    "A8.5 8.5 0 0 0 328 162.75H149.5A8.25 8.25 0 0 0 149.5 179.25H344.5A21.5 21.5 0 0 1 366 200.75V213.5H298.75" +
    "A42.5 42.5 0 0 0 298.75 298.5H366V339.75A21.5 21.5 0 0 1 344.5 361.25H150.5A21.5 21.5 0 0 1 129 339.75Z"
private const val STRAP = "M298.75 223H368.75A14 14 0 0 1 382.75 237V275A14 14 0 0 1 368.75 289H298.75A33 33 0 0 1 298.75 223Z"

/**
 * Заставка поверх уже собирающегося главного экрана: кошелёк, защёлкивающийся хлястик, волна и янтарная точка.
 * Касание пропускает её. Если анимации в системе выключены, не показывается вовсе.
 */
@Composable
fun SplashOverlay(onFinished: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val finish by rememberUpdatedState(onFinished)
    val time = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    var skipped by remember { mutableStateOf(false) }

    // На тёмной заставке значки системных панелей должны быть светлыми.
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        val status = bars?.isAppearanceLightStatusBars ?: false
        val navigation = bars?.isAppearanceLightNavigationBars ?: false
        bars?.isAppearanceLightStatusBars = false
        bars?.isAppearanceLightNavigationBars = false
        onDispose {
            bars?.isAppearanceLightStatusBars = status
            bars?.isAppearanceLightNavigationBars = navigation
        }
    }

    LaunchedEffect(skipped) {
        val animationsOff =
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        if (!animationsOff) {
            if (!skipped) {
                // Первый кадр приложения бывает долгим: отсчёт начинается после него, чтобы не проглотить начало.
                withFrameNanos { }
                time.animateTo(SPLASH_ANIMATION_MS.toFloat(), tween(SPLASH_PLAY_MS, easing = LinearEasing))
            }
            fade.animateTo(0f, tween(SPLASH_FADE_MS, easing = FastOutSlowInEasing))
        }
        finish()
    }

    // Лёгкий щелчок в момент, когда хлястик «защёлкнулся».
    LaunchedEffect(Unit) {
        var done = false
        while (!done && !skipped) {
            withFrameNanos { }
            if (time.value >= 500f) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                done = true
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(SplashBackground)
            .pointerInput(Unit) { detectTapGestures { skipped = true } }
            .testTag("splash"),
        contentAlignment = Alignment.Center,
    ) {
        SplashArt(time = { time.value })
    }
}

/** Кадр заставки в момент [time] (мс от начала). */
@Composable
internal fun SplashArt(time: () -> Float, modifier: Modifier = Modifier) {
    val body = remember { PathParser().parsePathString(BODY).toPath() }
    val strap = remember { PathParser().parsePathString(STRAP).toPath() }
    Canvas(modifier.size(288.dp)) {
        val t = time()
        val unit = size.width / 512f
        scale(unit, unit, pivot = Offset.Zero) {
            val appear = FastOutSlowInEasing.transform(phase(t, 0f, 350f))
            val grow = 0.94f + 0.06f * appear
            scale(grow, grow, pivot = Offset(256f, 256f)) {
                drawPath(body, SplashMark, alpha = appear)
                val slide = phase(t, 250f, 550f)
                if (slide > 0f) {
                    translate(left = 90f * (1f - overshoot(slide))) {
                        val visible = (slide * 3f).coerceAtMost(1f)
                        drawPath(strap, SplashMark, alpha = visible)
                        // Полоски волны: по очереди один мягкий импульс, средняя самая высокая.
                        bar(284.75f, 22f, pulse(t, 500f), 0.45f, visible)
                        bar(301.75f, 39.5f, pulse(t, 600f), 0.30f, visible)
                        bar(318.75f, 22f, pulse(t, 700f), 0.45f, visible)
                        dot(t)
                    }
                }
            }
        }
    }
}

private fun DrawScope.bar(x: Float, height: Float, pulse: Float, stretch: Float, alpha: Float) {
    val h = height * (1f + stretch * pulse)
    drawRoundRect(
        SplashBackground,
        topLeft = Offset(x, 256f - h / 2f),
        size = Size(9.5f, h),
        cornerRadius = CornerRadius(4.75f),
        alpha = alpha,
    )
}

private fun DrawScope.dot(t: Float) {
    val light = FastOutSlowInEasing.transform(phase(t, 600f, 1_050f))
    if (light <= 0f) return
    val center = Offset(353f, 256f)
    // Свечение вспыхивает и оседает до слабого ореола.
    val glow = 0.25f * light + 0.45f * sin(PI.toFloat() * light)
    drawCircle(
        Brush.radialGradient(listOf(SplashAmber.copy(alpha = glow), Color.Transparent), center = center, radius = 30f),
        radius = 30f,
        center = center,
    )
    drawCircle(SplashAmber, radius = 9.4f, center = center, alpha = light)
}

private fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun pulse(t: Float, start: Float): Float = sin(PI.toFloat() * phase(t, start, start + 200f))

/** Выезд с небольшим «перелётом» и возвратом — пружинный доводчик. */
private fun overshoot(x: Float): Float {
    val s = 1.4f
    val y = x - 1f
    return y * y * ((s + 1f) * y + s) + 1f
}
