package com.example.voicewallet.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import android.view.Surface
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.roundToInt
import kotlin.math.sin

/** Живая микроанимация поверх иллюстрации. */
enum class SkinFx { SHEEN, BREATHE, MIST, CONSOLE, BOKEH, STICKER }

/**
 * Дизайнерский скин: три слоя. 1) фон — градиент стиля и иллюстрация с акцентом справа;
 * 2) затемнение слева для контраста, контур, блик и микроанимация; 3) содержимое карточки.
 */
class Skin(
    @DrawableRes val art: Int,
    val accent: Color,
    val fx: SkinFx,
    /**
     * У иллюстрации есть своя рамка: показываем её целиком, с отступом от краёв карточки,
     * иначе скруглённые углы режут рамку. Значение — отступ содержимого, чтобы текст не лёг на рамку.
     */
    val framePadding: Dp? = null,
) {
    val framed: Boolean get() = framePadding != null
}

/** Отступ иллюстрации с рамкой. Не меньше 0,3 радиуса карточки: тогда её прямые углы остаются внутри. */
internal val ART_INSET = 9.dp

/** Какую долю ширины карточки занимают сумма и подпись: правее начинается иллюстрация. */
internal const val SKIN_TEXT_FRACTION = 0.6f

/** На мемах чуть уже: Noodle не должен оказаться под длинной суммой. */
internal const val MEME_TEXT_FRACTION = 0.55f

/** Мем чуть уменьшен и прижат к правому нижнему углу: кот не лезет под сумму и кнопки. */
private const val MEME_SCALE = 0.86f

/** Наклон до ±7°. */
internal const val TILT_DEGREES = 7f

/** Высота верхней части скина — не меньше половины ширины, чтобы иллюстрацию было видно. */
internal fun Modifier.minHeightForWidth(ratio: Float): Modifier = layout { measurable, constraints ->
    val min = if (constraints.hasBoundedWidth) (constraints.maxWidth / ratio).roundToInt() else 0
    val placeable = measurable.measure(
        constraints.copy(minHeight = min.coerceIn(constraints.minHeight, constraints.maxHeight)),
    )
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Высота верхней части под иллюстрацию с рамкой: картинка помещается целиком. [ratio] — ширина к высоте. */
internal fun Modifier.minHeightForArt(ratio: Float, inset: Dp): Modifier = layout { measurable, constraints ->
    val edge = inset.roundToPx()
    val min = if (constraints.hasBoundedWidth) {
        ((constraints.maxWidth - 2 * edge) / ratio).roundToInt() + 2 * edge
    } else 0
    val placeable = measurable.measure(
        constraints.copy(minHeight = min.coerceIn(constraints.minHeight, constraints.maxHeight)),
    )
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** Пользователь не отключал анимации в настройках телефона. */
@Composable
internal fun systemAnimationsOn(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** Наклон карточки: x и y от -1 до 1. */
internal class Tilt(val offset: MutableState<Offset>, val hasSensor: Boolean)

/**
 * Оси датчика привязаны к корпусу телефона; при повороте экрана переводим их в оси экрана.
 * [rotation] — значение Display.rotation.
 */
internal fun screenAxes(x: Float, y: Float, rotation: Int): Offset = when (rotation) {
    Surface.ROTATION_90 -> Offset(-y, x)
    Surface.ROTATION_180 -> Offset(-x, -y)
    Surface.ROTATION_270 -> Offset(y, -x)
    else -> Offset(x, y)
}

/** Есть ли датчик наклона: гироскоп не нужен, хватает акселерометра. */
internal fun SensorManager.tiltSensor(): Sensor? =
    getDefaultSensor(Sensor.TYPE_GRAVITY) ?: getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

/**
 * Наклон по датчику гравитации; слушаем его только пока экран активен. Нейтраль — то положение,
 * в котором телефон держат: она медленно подстраивается, и карточка сама выравнивается.
 */
@Composable
internal fun rememberTilt(enabled: Boolean): Tilt {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember { manager?.tiltSensor() }
    val view = LocalView.current
    val offset = remember { mutableStateOf(Offset.Zero) }
    LifecycleResumeEffect(enabled, sensor) {
        val listener = object : SensorEventListener {
            private var base: Offset? = null
            private var rotation = -1

            override fun onSensorChanged(event: SensorEvent) {
                val turned = view.display?.rotation ?: Surface.ROTATION_0
                if (turned != rotation) {
                    rotation = turned
                    base = null
                }
                val now = screenAxes(event.values[0], event.values[1], turned)
                val neutral = base?.let { it + (now - it) * 0.02f } ?: now
                base = neutral
                val target = Offset(
                    ((neutral.x - now.x) / 4f).coerceIn(-1f, 1f),
                    ((now.y - neutral.y) / 4f).coerceIn(-1f, 1f),
                )
                val next = offset.value + (target - offset.value) * 0.15f
                // Мелкую дрожь не перерисовываем.
                if ((next - offset.value).getDistance() > 0.004f) offset.value = next
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (enabled && sensor != null) manager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose {
            manager?.unregisterListener(listener)
            offset.value = Offset.Zero
        }
    }
    return Tilt(offset, sensor != null)
}

/**
 * Без датчика карточка наклоняется за пальцем. Жест только подсматриваем и не забираем:
 * прокрутка списка и свайп к достижениям работают как обычно.
 */
internal fun Modifier.fingerTilt(tilt: MutableState<Offset>): Modifier = pointerInput(tilt) {
    awaitPointerEventScope {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
            tilt.value = if (change.pressed && size.width > 0 && size.height > 0) {
                Offset(
                    (change.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f),
                    (change.position.y / size.height * 2f - 1f).coerceIn(-1f, 1f),
                )
            } else {
                Offset.Zero
            }
        }
    }
}

/** Иллюстрация, затемнение слева и эффекты. Всё это украшение: экранный диктор его не читает. */
@Composable
internal fun BoxScope.SkinArtLayers(
    skin: Skin,
    base: Color,
    animated: Boolean,
    tilt: State<Offset>,
    /** Подпрыгивание Noodle: 1 в покое. */
    bounce: () -> Float,
) {
    // Бесконечная анимация только на живой карточке; в миниатюрах и при отключённых анимациях её нет.
    val phase: State<Float> = if (animated) {
        rememberInfiniteTransition(label = "skin").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(if (skin.fx == SkinFx.CONSOLE) 1_200 else 8_000, easing = LinearEasing),
                RepeatMode.Restart,
            ),
            label = "phase",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val placement = if (skin.framed) {
        // Рамка должна остаться внутри карточки: без кадрирования, увеличения и параллакса.
        Modifier.padding(ART_INSET)
    } else {
        Modifier.graphicsLayer {
            if (skin.fx == SkinFx.STICKER) {
                scaleX = MEME_SCALE
                scaleY = MEME_SCALE
                transformOrigin = TransformOrigin(1f, 1f)
            }
        }.graphicsLayer {
            val drift = if (skin.fx == SkinFx.MIST) sin(phase.value * TWO_PI) * 0.01f else 0f
            val scale = bounce() * if (skin.fx == SkinFx.STICKER) 1f else 1.04f + drift
            scaleX = scale
            scaleY = scale
            // Мем прыгает вокруг самого кота, остальные скины чуть смещаются против наклона (параллакс).
            transformOrigin = if (skin.fx == SkinFx.STICKER) TransformOrigin(0.76f, 0.6f) else TransformOrigin.Center
            if (skin.fx != SkinFx.STICKER) translationX = -tilt.value.x * 5.dp.toPx() + drift * size.width
        }
    }
    Image(
        painterResource(skin.art),
        contentDescription = null,
        contentScale = if (skin.framed) ContentScale.Fit else ContentScale.Crop,
        alignment = if (skin.framed) Alignment.TopEnd else Alignment.CenterEnd,
        modifier = Modifier.matchParentSize().then(placement),
    )
    if (skin.fx == SkinFx.STICKER) {
        // Края уменьшенной картинки растворяются в фоне.
        val edge = 1f - MEME_SCALE
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(edge to base, edge + 0.18f to Color.Transparent)))
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(edge to base, edge + 0.18f to Color.Transparent)))
    }
    Box(
        Modifier.matchParentSize().background(
            Brush.horizontalGradient(
                0f to Color.Black.copy(alpha = 0.66f),
                0.55f to Color.Black.copy(alpha = 0.60f),
                0.68f to Color.Black.copy(alpha = 0.42f),
                0.92f to Color.Transparent,
            ),
        ),
    )
    // Нижний край плавно переходит в фон под плитками: без ровного среза и видимого шва.
    Canvas(Modifier.matchParentSize()) {
        // У картинки с рамкой гасим только поле под ней, саму рамку не трогаем.
        val top = if (skin.framed) size.height - ART_INSET.toPx() else size.height * 0.6f
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, base), startY = top, endY = size.height),
            topLeft = Offset(0f, top),
            size = Size(size.width, size.height - top),
        )
    }
    // Эффекты и блик к низу растворяются тоже, иначе на границе с плитками видна черта.
    // Маска действует только внутри своего слоя (saveLayer): саму карточку под ним она не стирает.
    Canvas(Modifier.matchParentSize()) {
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
        if (animated) effects(skin, phase.value)
        glare(tilt.value, phase.value, animated)
        drawRect(
            Brush.verticalGradient(0.7f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
        drawContext.canvas.restore()
    }
}

private const val TWO_PI = 6.2831855f

private fun DrawScope.glare(tilt: Offset, phase: Float, animated: Boolean) {
    if (!animated) return
    // Блик медленно дрейфует и уходит вслед за наклоном; за краями карточки его не видно.
    val center = size.width * (-0.4f + phase * 1.8f + tilt.x * 0.3f)
    val half = size.width * 0.22f
    drawRect(
        Brush.linearGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.09f), Color.Transparent),
            start = Offset(center - half, 0f),
            end = Offset(center + half, size.height * 0.5f),
        ),
    )
}

private fun DrawScope.effects(skin: Skin, phase: Float) {
    val wave = 0.5f + 0.5f * sin(phase * TWO_PI)
    when (skin.fx) {
        SkinFx.BREATHE -> {
            val center = Offset(size.width * 0.72f, size.height * 0.55f)
            val radius = size.width * 0.35f
            drawCircle(
                Brush.radialGradient(listOf(skin.accent.copy(alpha = 0.22f * wave), Color.Transparent), center, radius),
                radius,
                center,
            )
        }
        SkinFx.CONSOLE -> {
            var y = 0f
            while (y < size.height) {
                drawRect(Color.Black.copy(alpha = 0.16f), Offset(0f, y), Size(size.width, 1.dp.toPx()))
                y += 4.dp.toPx()
            }
            if (phase < 0.5f) {
                drawRect(
                    skin.accent,
                    Offset(size.width * 0.66f, size.height * 0.72f),
                    Size(8.dp.toPx(), 14.dp.toPx()),
                )
            }
        }
        SkinFx.BOKEH -> {
            val spots = listOf(Offset(0.68f, 0.30f), Offset(0.86f, 0.20f), Offset(0.94f, 0.52f))
            spots.forEachIndexed { i, spot ->
                val pulse = 0.5f + 0.5f * sin((phase + i / 3f) * TWO_PI)
                val color = if (i == 1) Color(0xFFFF8F5A) else skin.accent
                drawCircle(
                    color.copy(alpha = 0.08f + 0.16f * pulse),
                    (7 + 3 * i).dp.toPx(),
                    Offset(size.width * spot.x, size.height * spot.y),
                )
            }
        }
        SkinFx.SHEEN, SkinFx.MIST, SkinFx.STICKER -> Unit
    }
}
