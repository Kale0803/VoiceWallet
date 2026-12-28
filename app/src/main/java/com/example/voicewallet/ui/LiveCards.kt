package com.example.voicewallet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.CardLiveRules
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.MonthPulse
import com.example.voicewallet.domain.NoodleMood
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Виды живых карточек: у каждой своя сцена, свои данные и своя реакция на нажатие. */
enum class LiveKind { NOODLE, SHIELD, VAULT, AQUARIUM, GARDEN, RADAR }

private val goodColor = Color(0xFF6EE7B7)
private val warnColor = Color(0xFFFCD34D)
private val badColor = Color(0xFFFCA5A5)

private class SceneText(val status: String, val detail: String)

/**
 * Полоса внутри живой карточки: слева сцена, справа что она означает.
 * Нажатие на сцену проигрывает её заново; новая операция — тоже.
 */
@Composable
internal fun LiveStage(kind: LiveKind, data: BalanceData, hidden: Boolean, ink: Color, interactive: Boolean) {
    val live = data.live
    val pulse = CardLiveRules.pulse(data.income, data.expense)
    var taps by rememberSaveable(kind) { mutableIntStateOf(0) }
    // Уже увиденная операция: пока номер не вырос, анимация сама не запускается.
    var seenTx by rememberSaveable { mutableStateOf(live.lastTxId) }
    var event by remember { mutableIntStateOf(0) }
    val play = remember { Animatable(1f) }
    val ripple = remember { Animatable(1f) }

    LaunchedEffect(taps) {
        if (taps > 0) {
            play.snapTo(0f)
            play.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(live.lastTxId) {
        // Первая загрузка базы (0 -> последняя запись) новой операцией не считается.
        if (live.lastTxId > seenTx && seenTx > 0) event++
        seenTx = live.lastTxId
    }
    LaunchedEffect(event) {
        if (event > 0) {
            play.snapTo(0f)
            ripple.snapTo(0f)
            launch { ripple.animateTo(1f, tween(900)) }
            play.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        }
    }

    val text = sceneText(kind, data, pulse, hidden, taps)
    val eventColor = if (live.lastTxIncome) goodColor else badColor
    Row(
        Modifier
            .fillMaxWidth()
            .clip(TileShape)
            .background(Color.Black.copy(alpha = 0.18f))
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = stringResource(R.string.live_tap),
                    ) { taps++ }
                } else Modifier
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 84.dp, height = 68.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                if (ripple.value < 1f) {
                    drawCircle(eventColor.copy(alpha = 1f - ripple.value), size.height * (0.2f + ripple.value * 0.55f), style = Stroke(2.dp.toPx()))
                }
                val p = play.value
                when (kind) {
                    LiveKind.NOODLE -> mug(p)
                    LiveKind.SHIELD -> shield(live.budgetPercent, p)
                    LiveKind.VAULT -> vault(live, p)
                    LiveKind.AQUARIUM -> aquarium(CardLiveRules.leftPercent(data.income, data.expense), p)
                    LiveKind.GARDEN -> garden(live.streakDays, p)
                    LiveKind.RADAR -> radar(live.weekExpenses, p)
                }
            }
            if (kind == LiveKind.NOODLE) {
                // Готовая картинка маскота, без изменений; подпрыгивает целиком.
                NoodleImage(
                    noodleMood(pulse, taps),
                    size = 66.dp,
                    modifier = Modifier.graphicsLayer { translationY = -sin(play.value * PI).toFloat() * 8.dp.toPx() },
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text.status, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(text.detail, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun noodleMood(pulse: MonthPulse, taps: Int): NoodleMood {
    val base = when (pulse) {
        MonthPulse.GOOD -> NoodleMood.JOY
        MonthPulse.BALANCED -> NoodleMood.CALM
        MonthPulse.OVERSPENT -> NoodleMood.SURPRISE
        MonthPulse.NO_DATA -> NoodleMood.SLEEP
    }
    // После нажатия Noodle по очереди отвечает и возвращается к настроению месяца.
    return when (taps % 4) {
        1 -> NoodleMood.SUCCESS
        2 -> NoodleMood.THINKING
        3 -> NoodleMood.JOY
        else -> base
    }
}

@Composable
private fun sceneText(kind: LiveKind, data: BalanceData, pulse: MonthPulse, hidden: Boolean, taps: Int): SceneText {
    val live = data.live
    val currency = stringResource(R.string.currency_symbol)
    fun money(minor: Long) = "${Money.masked(minor, hidden)} $currency"
    val tap = stringResource(R.string.live_tap)
    return when (kind) {
        LiveKind.NOODLE -> SceneText(
            stringResource(
                when (pulse) {
                    MonthPulse.GOOD -> R.string.live_noodle_good
                    MonthPulse.BALANCED -> R.string.live_noodle_even
                    MonthPulse.OVERSPENT -> R.string.live_noodle_over
                    MonthPulse.NO_DATA -> R.string.live_noodle_none
                }
            ),
            when (taps % 4) {
                1 -> stringResource(R.string.live_noodle_tap1)
                2 -> stringResource(R.string.live_noodle_tap2)
                3 -> stringResource(R.string.live_noodle_tap3)
                else -> tap
            },
        )
        LiveKind.SHIELD -> {
            val percent = live.budgetPercent
            if (percent == null) {
                SceneText(stringResource(R.string.live_shield_none), stringResource(R.string.live_shield_none_hint))
            } else {
                val status = when {
                    percent >= 100 -> R.string.live_shield_broken
                    percent >= 80 -> R.string.live_shield_cracked
                    else -> R.string.live_shield_ok
                }
                SceneText(stringResource(status, percent), stringResource(R.string.live_shield_detail, live.budgetName))
            }
        }
        LiveKind.VAULT -> when {
            live.goalsTarget <= 0 -> SceneText(stringResource(R.string.live_vault_none), stringResource(R.string.live_vault_none_hint))
            live.goalsSaved >= live.goalsTarget -> SceneText(stringResource(R.string.live_vault_full), money(live.goalsSaved))
            else -> SceneText(
                stringResource(R.string.live_vault_progress, live.goalsPercent),
                stringResource(R.string.live_vault_left, money(live.goalsTarget - live.goalsSaved)),
            )
        }
        LiveKind.AQUARIUM -> SceneText(
            when {
                pulse == MonthPulse.NO_DATA -> stringResource(R.string.live_aqua_none)
                data.expense > data.income -> stringResource(R.string.live_aqua_dry)
                else -> stringResource(R.string.live_aqua_left, CardLiveRules.leftPercent(data.income, data.expense))
            },
            tap,
        )
        LiveKind.GARDEN -> {
            val days = live.streakDays
            SceneText(
                if (days == 0) stringResource(R.string.live_garden_none) else stringResource(R.string.live_garden_days, days),
                if (days >= 7) stringResource(R.string.live_garden_bloom) else stringResource(R.string.live_garden_next, 7 - days),
            )
        }
        LiveKind.RADAR -> {
            val week = live.weekExpenses
            SceneText(
                if (week.isEmpty()) stringResource(R.string.live_radar_none) else stringResource(R.string.live_radar_count, week.size),
                if (week.isEmpty()) tap else stringResource(R.string.live_radar_max, money(week.max())),
            )
        }
    }
}

// Сцены. p идёт от 0 до 1 во время реакции и равен 1 в покое.

private fun DrawScope.mug(p: Float) {
    val line = Color.White.copy(alpha = 0.35f)
    val stroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
    val w = size.width
    val h = size.height
    drawRoundRect(line, Offset(w * 0.04f, h * 0.68f), Size(w * 0.16f, h * 0.24f), CornerRadius(3.dp.toPx()), style = stroke)
    val lift = (1f - p) * h * 0.12f
    for (i in 0..1) {
        val x = w * (0.08f + i * 0.07f)
        val steam = Path().apply {
            moveTo(x, h * 0.62f - lift)
            cubicTo(x - 3.dp.toPx(), h * 0.54f - lift, x + 3.dp.toPx(), h * 0.48f - lift, x, h * 0.40f - lift)
        }
        drawPath(steam, line, style = stroke)
    }
}

private fun DrawScope.shield(percent: Int?, p: Float) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.5f, h * 0.04f)
        lineTo(w * 0.80f, h * 0.18f)
        cubicTo(w * 0.80f, h * 0.62f, w * 0.68f, h * 0.84f, w * 0.5f, h * 0.97f)
        cubicTo(w * 0.32f, h * 0.84f, w * 0.20f, h * 0.62f, w * 0.20f, h * 0.18f)
        close()
    }
    val color = when {
        percent == null -> Color.White.copy(alpha = 0.3f)
        percent >= 100 -> badColor
        percent >= 80 -> warnColor
        else -> goodColor
    }
    scale(0.85f + 0.15f * p) {
        // Щит наполняется настолько, насколько израсходован лимит.
        val level = (percent ?: 0).coerceIn(0, 100) / 100f * p
        clipPath(path) { drawRect(color.copy(alpha = 0.35f), Offset(0f, h * (1f - level)), Size(w, h * level)) }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
        if (percent != null && percent >= 80) {
            val crack = Path().apply {
                moveTo(w * 0.54f, h * 0.10f)
                lineTo(w * 0.45f, h * 0.34f)
                lineTo(w * 0.56f, h * 0.48f)
                if (percent >= 100) {
                    lineTo(w * 0.44f, h * 0.68f)
                    lineTo(w * 0.52f, h * 0.90f)
                }
            }
            drawPath(crack, color, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
        } else if (percent != null) {
            val check = Path().apply {
                moveTo(w * 0.38f, h * 0.46f)
                lineTo(w * 0.47f, h * 0.58f)
                lineTo(w * 0.63f, h * 0.34f)
            }
            drawPath(check, Color.White, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.vault(live: CardLive, p: Float) {
    val r = size.height * 0.46f
    val arc = Size(r * 2, r * 2)
    val topLeft = Offset(center.x - r, center.y - r)
    val width = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(Color.White.copy(alpha = 0.18f), r, style = width)
    val done = if (live.goalsTarget > 0) (live.goalsSaved.toFloat() / live.goalsTarget).coerceIn(0f, 1f) else 0f
    if (done > 0f) drawArc(goodColor, -90f, 360f * done * p, false, topLeft, arc, style = width)
    // Штурвал крутится при нажатии и при новой операции.
    rotate(360f * p) {
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f
            val from = Offset(center.x + cos(a) * r * 0.22f, center.y + sin(a) * r * 0.22f)
            val to = Offset(center.x + cos(a) * r * 0.62f, center.y + sin(a) * r * 0.62f)
            drawLine(Color.White.copy(alpha = if (i == 0) 0.95f else 0.5f), from, to, 2.dp.toPx(), StrokeCap.Round)
        }
    }
    drawCircle(Color.White.copy(alpha = 0.8f), r * 0.2f)
}

private fun DrawScope.aquarium(leftPercent: Int, p: Float) {
    val w = size.width
    val h = size.height
    val corner = CornerRadius(10.dp.toPx())
    val level = h * (0.10f + 0.78f * leftPercent / 100f)
    val surface = h - level
    val swell = (1f - p) * 6.dp.toPx()
    val water = Path().apply {
        moveTo(0f, surface)
        cubicTo(w * 0.3f, surface - swell, w * 0.7f, surface + swell, w, surface)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    val glass = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, corner)) }
    clipPath(glass) { drawPath(water, Color(0xFF7DD3FC).copy(alpha = 0.45f)) }
    drawRoundRect(Color.White.copy(alpha = 0.35f), size = size, cornerRadius = corner, style = Stroke(1.5.dp.toPx()))
    // Рыбки плывут круг при нажатии; в пустом аквариуме лежат на дне.
    val depth = if (leftPercent == 0) h * 0.90f else surface + level * 0.5f
    for (i in 0..1) {
        val x = w * ((0.28f + i * 0.38f + p) % 1f)
        val y = (depth + (i * 2 - 1) * level * 0.18f).coerceAtMost(h * 0.92f)
        val color = if (i == 0) Color(0xFFFDBA74) else Color(0xFFFDE68A)
        drawOval(color, Offset(x - 7.dp.toPx(), y - 4.dp.toPx()), Size(13.dp.toPx(), 8.dp.toPx()))
        val tail = Path().apply {
            moveTo(x - 6.dp.toPx(), y)
            lineTo(x - 11.dp.toPx(), y - 4.dp.toPx())
            lineTo(x - 11.dp.toPx(), y + 4.dp.toPx())
            close()
        }
        drawPath(tail, color)
    }
}

private fun DrawScope.garden(days: Int, p: Float) {
    val w = size.width
    val h = size.height
    val soil = h * 0.78f
    val pot = Path().apply {
        moveTo(w * 0.34f, soil)
        lineTo(w * 0.66f, soil)
        lineTo(w * 0.61f, h)
        lineTo(w * 0.39f, h)
        close()
    }
    drawPath(pot, Color(0xFFD9895B))
    val leaves = days.coerceAtMost(6)
    val height = h * (0.12f + 0.09f * leaves) * (0.6f + 0.4f * p)
    val top = soil - height
    val stem = Color(0xFF86EFAC)
    drawLine(stem, Offset(w * 0.5f, soil), Offset(w * 0.5f, top), 2.5.dp.toPx(), StrokeCap.Round)
    val leaf = Size(13.dp.toPx(), 7.dp.toPx())
    for (i in 0 until leaves) {
        val y = soil - height * (i + 1) / (leaves + 1)
        val left = i % 2 == 0
        rotate(if (left) 25f else -25f, Offset(w * 0.5f, y)) {
            drawOval(stem, Offset(if (left) w * 0.5f - leaf.width else w * 0.5f, y - leaf.height / 2), leaf)
        }
    }
    if (days >= 7) {
        for (i in 0 until 5) {
            val a = i * 2f * PI.toFloat() / 5f + (1f - p) * PI.toFloat()
            drawCircle(Color(0xFFF9A8D4), 5.dp.toPx(), Offset(w * 0.5f + cos(a) * 6.dp.toPx(), top + sin(a) * 6.dp.toPx()))
        }
        drawCircle(warnColor, 4.dp.toPx(), Offset(w * 0.5f, top))
    } else {
        drawCircle(stem, 3.dp.toPx(), Offset(w * 0.5f, top))
    }
}

private fun DrawScope.radar(week: List<Long>, p: Float) {
    val r = size.height * 0.48f
    val line = Color.White.copy(alpha = 0.3f)
    for (ring in 1..3) drawCircle(line, r * ring / 3f, style = Stroke(1.dp.toPx()))
    // Луч делает оборот при нажатии и при новой трате.
    rotate(360f * p - 45f) {
        drawLine(goodColor, center, Offset(center.x + r, center.y), 2.dp.toPx(), StrokeCap.Round)
    }
    val max = week.maxOrNull() ?: return
    // Точка — трата: чем крупнее сумма, тем больше точка. Места постоянные, чтобы не «прыгали».
    week.take(10).forEachIndexed { i, amount ->
        val a = i * 2.4f
        val d = r * (0.25f + (i * 37 % 70) / 100f)
        val share = (amount * 100 / max.coerceAtLeast(1)) / 100f
        drawCircle(warnColor, (1.5f + 3f * share).dp.toPx(), Offset(center.x + cos(a) * d, center.y + sin(a) * d))
    }
}
